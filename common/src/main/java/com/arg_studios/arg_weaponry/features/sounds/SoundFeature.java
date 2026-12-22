package com.arg_studios.arg_weaponry.features.sounds;

import com.arg_studios.arg_weaponry.attachment.definition.feature.AttachmentFeature;
import com.arg_studios.arg_weaponry.attachment.definition.feature.FeatureContext;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.google.gson.JsonObject;

/**
 * The {@code sound} feature as an attachment declares it: the sounds this attachment replaces on the weapon it is fitted
 * to.
 *
 * <p>Authored exactly like the weapon's own {@code sound} feature, one {@code <key>_sounds} array per weapon sound:</p>
 * <pre>
 * {
 *   "feature_type": "sound",
 *   "reload_sounds": [
 *     { "sounds": ["arg_pack:extended_mag.reload_a", "arg_pack:extended_mag.reload_b"], "volume": 1.0 }
 *   ],
 *   "reload_empty_sounds": [
 *     { "sound": "arg_pack:extended_mag.reload_empty", "randomized_pitch": 2.0 }
 *   ]
 * }
 * </pre>
 *
 * <p>Nothing here knows an attachment category: a magazine, a barrel, a stock or any category a pack invents replaces
 * sounds by declaring this feature. The rules are read by {@link SoundRules#of(AttachmentDefinition)} and applied by
 * {@link SoundOverrides}, which puts the fitted attachments ahead of the weapon's own rules.</p>
 *
 * <p>Pure data: the parsing lives in {@link SoundRules#parse(JsonObject, SoundRules.Reporter)} so the attachment and the
 * weapon path can never drift apart, and a malformed entry is reported through this feature's context and dropped
 * instead of failing the attachment.</p>
 *
 * @param rules   the parsed rules, never {@code null}
 * @param source  the authored object
 */
public record SoundFeature(SoundRules rules, JsonObject source) implements AttachmentFeature {

    /** The documented {@code feature_type} value. */
    public static final String TYPE = SoundRules.FEATURE_TYPE;

    public SoundFeature {
        rules = rules == null ? SoundRules.none() : rules;
        if (source == null) {
            throw new IllegalArgumentException("A sound feature must keep its authored object");
        }
    }

    @Override
    public String type() {
        return TYPE;
    }

    /** @return whether the feature declares no usable sound at all. */
    public boolean isEmpty() {
        return rules.isEmpty();
    }

    /**
     * Parses one {@code sound} feature object.
     *
     * <p>Every rule problem is reported through the context, so it appears in the pack's validation report against the
     * exact property that caused it; the feature itself is always returned, an empty one when nothing usable was
     * declared.</p>
     *
     * @param json    the authored object
     * @param context where it came from
     * @param report  the report to collect findings in
     * @return the feature, never {@code null}
     */
    public static SoundFeature parse(JsonObject json, FeatureContext context, ValidationReport report) {
        SoundRules parsed = SoundRules.parse(json, (property, message) -> context.warn(report, property, message));
        if (parsed.isEmpty()) {
            context.warn(report, "feature_type", "The '" + TYPE + "' feature declares no usable"
                    + " '<sound key>" + SoundRules.SUFFIX + "' array, for example '"
                    + SoundRules.propertyFor(com.arg_studios.arg_weaponry.weapon.audio.WeaponSoundKey.FIRE)
                    + "'; it contributes nothing");
        }
        return new SoundFeature(parsed, json);
    }
}
