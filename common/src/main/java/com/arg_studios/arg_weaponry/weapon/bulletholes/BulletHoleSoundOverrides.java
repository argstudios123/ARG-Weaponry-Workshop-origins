package com.arg_studios.arg_weaponry.weapon.bulletholes;

import com.google.gson.JsonObject;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

/**
 * The optional per-weapon overrides of the impact-sound block.
 *
 * <p>Every component is nullable: {@code null} means "not configured" and inherits the corresponding Java default. The
 * maps are additive overrides, not replacements, so a pack can remap one block sound without re-listing every default
 * mapping.</p>
 *
 * @param enabled       {@code sound_play_on_block_hit.enabled}; {@code null} inherits the default
 * @param defaultSound  {@code sound_play_on_block_hit.default}
 * @param impactVolume  {@code sound_play_on_block_hit.impact_volume}
 * @param surfaceSounds {@code sound_play_on_block_hit.surface_sounds}
 * @param tagSounds     {@code sound_play_on_block_hit.tag_sounds}
 */
public record BulletHoleSoundOverrides(Boolean enabled, String defaultSound, Float impactVolume,
                                       Map<String, String> surfaceSounds, Map<String, String> tagSounds) {

    /** The key of the sound block inside {@code bullet_holes}. */
    public static final String SETTINGS_KEY = "sound_play_on_block_hit";

    /** Every property the sound block recognises. */
    public static final Set<String> KEYS = Set.of("enabled", "default", "impact_volume", "surface_sounds", "tag_sounds");

    /** The override that configures nothing. */
    public static final BulletHoleSoundOverrides NONE =
            new BulletHoleSoundOverrides(null, null, null, Map.of(), Map.of());

    public BulletHoleSoundOverrides {
        surfaceSounds = immutable(surfaceSounds);
        tagSounds = immutable(tagSounds);
    }

    /**
     * Parses the optional {@code sound_play_on_block_hit} object.
     *
     * @param root    the sound object, may be {@code null}
     * @param scope   the JSON pointer used for diagnostics
     * @param warning the diagnostic sink
     * @return the overrides, never {@code null}
     */
    public static BulletHoleSoundOverrides fromJson(JsonObject root, String scope,
                                                    BiConsumer<String, String> warning) {
        if (root == null) {
            return NONE;
        }
        BulletHoleJson.warnUnknownKeys(root, KEYS, scope, warning);

        Boolean enabled = BulletHoleJson.readBoolean(root, "enabled", scope, warning);
        String defaultSound = BulletHoleJson.readString(root, "default", scope, warning);
        if (defaultSound != null && !BulletHoleDefaults.isValidIdentifier(defaultSound)) {
            warning.accept(scope + ".default", "'" + defaultSound
                    + "' is not a 'namespace:path' identifier; the default sound is used");
            defaultSound = null;
        }
        Float volume = BulletHoleJson.readFloat(root, "impact_volume", scope, warning);
        if (volume != null && (volume < BulletHoleDefaults.MIN_IMPACT_VOLUME
                || volume > BulletHoleDefaults.MAX_IMPACT_VOLUME)) {
            warning.accept(scope + ".impact_volume", "The volume " + volume + " is outside "
                    + BulletHoleDefaults.MIN_IMPACT_VOLUME + ".." + BulletHoleDefaults.MAX_IMPACT_VOLUME
                    + "; the default is used");
            volume = null;
        }
        return new BulletHoleSoundOverrides(enabled, defaultSound, volume,
                BulletHoleJson.readIdentifierMap(root, "surface_sounds", scope, warning),
                BulletHoleJson.readIdentifierMap(root, "tag_sounds", scope, warning));
    }

    /** @return whether this override configures nothing at all. */
    public boolean isEmpty() {
        return enabled == null && defaultSound == null && impactVolume == null
                && surfaceSounds.isEmpty() && tagSounds.isEmpty();
    }

    private static Map<String, String> immutable(Map<String, String> source) {
        return source == null || source.isEmpty() ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(source));
    }
}
