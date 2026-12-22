package com.arg_studios.arg_weaponry.attachment.definition.feature;

import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.features.model_part_visibility.ModelPartVisibilityFeature;
import com.arg_studios.arg_weaponry.features.model_part_visibility.ModelPartVisibilityParser;
import com.arg_studios.arg_weaponry.features.sounds.SoundFeature;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The {@code feature_type} registry and the one place an {@code advanced_features} array is read.
 *
 * <p>Dispatch is a map, not a switch: {@link #register(String, AttachmentFeatureParser)} adds a type, and the built-in
 * ones ({@link AimingFeature#TYPE}, {@link ScopeViewFeature#TYPE}, {@link ReticleOverlayFeature#TYPE}) are registered in
 * the static initialiser. A future feature - a handling modifier, an attachment animation - adds one class and one
 * registration line, and no existing code changes.</p>
 *
 * <h2>Failure policy</h2>
 * <ul>
 *   <li>An entry without a usable {@code feature_type} is reported and skipped; the attachment stays usable.</li>
 *   <li>An <em>unknown</em> type is reported as a warning and skipped. That is deliberate: it lets a pack target a
 *   newer build without becoming unloadable, and it is never silently treated as one of the known features.</li>
 *   <li>A known type whose own validation fails is reported by that feature and skipped.</li>
 *   <li>Two features of the same type: the first wins and the duplicate is reported.</li>
 * </ul>
 */
public final class AttachmentFeatures {

    /** {@code feature_type} values that are documented for this build, in documentation order. */
    public static final List<String> DOCUMENTED_TYPES = List.of(AimingFeature.TYPE, ScopeViewFeature.TYPE,
            ReticleOverlayFeature.TYPE, MuzzleFeature.TYPE, GripPoseFeature.TYPE, WeaponModifierFeature.TYPE,
            ModelPartVisibilityFeature.TYPE, SoundFeature.TYPE);

    /**
     * Alternate spellings of a canonical type, mapped onto the canonical key.
     *
     * <p>A creator who writes a zoom feature as {@code scope_zooming} means the same thing as {@code Aiming}: the same
     * object shape, the same validation and the same magnification. Accepting the spelling here - one map, no second
     * parser - keeps such a pack working instead of silently dropping the feature (an unknown type is reported and
     * skipped). Nothing in the rendering or aiming path ever sees the spelling: the feature it produces is an
     * {@link AimingFeature}.</p>
     */
    private static final Map<String, String> SPELLING_ALIASES = Map.of("scope_zooming", AimingFeature.TYPE);

    private static final Map<String, AttachmentFeatureParser> PARSERS = new LinkedHashMap<>();
    private static final Map<String, String> CANONICAL = new LinkedHashMap<>();

    static {
        register(AimingFeature.TYPE, AimingFeature::parse);
        register(ScopeViewFeature.TYPE, ScopeViewFeature::parse);
        register(ReticleOverlayFeature.TYPE, ReticleOverlayFeature::parse);
        register(MuzzleFeature.TYPE, MuzzleFeature::parse);
        // [weapon_modifiers] The generic per-statistic modifiers, so a grip, a stock or any future category changes the
        // weapon without a Java branch of its own.
        register(WeaponModifierFeature.TYPE, WeaponModifierFeature::parse);
        register(GripPoseFeature.TYPE, GripPoseFeature::parse);
        // [model_part_visibility] The first feature that lives in the generic 'features' package: it is read here, for
        // attachments, exactly like the ones above, and by the ammunition and weapon parsers through the same entry point.
        register(ModelPartVisibilityFeature.TYPE, ModelPartVisibilityParser::parse);
        // [sound] The attachment half of the 'sound' feature: a fitted attachment (a magazine, a barrel, ...) can replace
        // the weapon's reload, inspect, draw, holster, hit or firing sound with the same <key>_sounds arrays the weapon
        // itself declares, so both go through the one parser in features.sounds.
        register(SoundFeature.TYPE, SoundFeature::parse);
    }

    private AttachmentFeatures() {
    }

    /**
     * Registers one feature type. Registering an existing type (in any letter case) replaces its parser; the
     * canonical spelling of the first registration is kept.
     *
     * @param type   the {@code feature_type} value
     * @param parser the parser for that type
     */
    public static void register(String type, AttachmentFeatureParser parser) {
        if (type == null || type.isBlank() || parser == null) {
            throw new IllegalArgumentException("A feature registration needs a type and a parser");
        }
        // Registrations and lookups share one resolution, so an accepted spelling can never register a parser that no
        // declaration would ever reach.
        String key = keyOf(type);
        CANONICAL.putIfAbsent(key, type.trim());
        PARSERS.put(key, parser);
    }

    /** @return every registered type, in registration order. */
    public static Set<String> registeredTypes() {
        return Set.copyOf(CANONICAL.values());
    }

    /**
     * Resolves a written {@code feature_type} to the key its parser is registered under.
     *
     * @param type a declared {@code feature_type}, never {@code null}
     * @return the lookup key, with alternate spellings folded onto their canonical type
     */
    private static String keyOf(String type) {
        String lower = type.trim().toLowerCase(Locale.ROOT);
        return SPELLING_ALIASES.getOrDefault(lower, lower).toLowerCase(Locale.ROOT);
    }

    /**
     * @param type a declared {@code feature_type}, may be {@code null}
     * @return whether a parser is registered for it
     */
    public static boolean isKnown(String type) {
        return type != null && PARSERS.containsKey(keyOf(type));
    }

    /**
     * Parses every entry of an {@code advanced_features} array.
     *
     * @param array    the authored array, may be {@code null}
     * @param context  where the array came from; its pointer is extended per entry
     * @param report   the report to collect findings in
     * @param property the property name used in diagnostics, for example {@code advanced_features}
     * @return the parsed features in declaration order, never {@code null}
     */
    public static List<AttachmentFeature> parseAll(JsonArray array, FeatureContext context, ValidationReport report,
                                                   String property) {
        if (array == null || array.isEmpty()) {
            return List.of();
        }
        List<AttachmentFeature> features = new ArrayList<>(array.size());
        Set<String> seen = new LinkedHashSet<>();
        for (int index = 0; index < array.size(); index++) {
            JsonElement element = array.get(index);
            String pointer = context.pointer() + "." + property + "[" + index + "]";
            FeatureContext entryContext = new FeatureContext(context.packId(), context.sourceName(), pointer,
                    context.attachmentId());
            if (!element.isJsonObject()) {
                entryContext.error(report, "feature_type", "Every entry of '" + property + "' must be an object; this"
                        + " entry is ignored");
                continue;
            }
            JsonObject json = element.getAsJsonObject();
            JsonElement declared = json.get("feature_type");
            if (declared == null || !declared.isJsonPrimitive() || !declared.getAsJsonPrimitive().isString()
                    || declared.getAsString().isBlank()) {
                entryContext.error(report, "feature_type", "The entry declares no 'feature_type' string and is"
                        + " ignored");
                continue;
            }
            String type = declared.getAsString().trim();
            AttachmentFeatureParser parser = PARSERS.get(keyOf(type));
            if (parser == null) {
                entryContext.warn(report, "feature_type", "The feature type '" + type + "' is not known to this build"
                        + " and is ignored; known types are " + registeredTypes());
                continue;
            }
            AttachmentFeature feature = parser.parse(json, entryContext, report);
            if (feature == null) {
                continue;
            }
            if (!seen.add(feature.type().toLowerCase(Locale.ROOT))) {
                entryContext.warn(report, "feature_type", "The feature type '" + feature.type() + "' is declared more"
                        + " than once; this duplicate is ignored");
                continue;
            }
            features.add(feature);
        }
        return List.copyOf(features);
    }
}
