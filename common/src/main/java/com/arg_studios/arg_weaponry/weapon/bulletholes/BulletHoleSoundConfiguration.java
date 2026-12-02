package com.arg_studios.arg_weaponry.weapon.bulletholes;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * The resolved impact-sound configuration of one weapon.
 *
 * <p>It is always complete: every value comes either from the weapon's own override or from
 * {@link BulletHoleDefaults}. Resolution order is exact block, then matching block tag in declared order, then the
 * default sound.</p>
 *
 * @param enabled       whether this weapon plays an impact sound at all
 * @param defaultSound  the fallback sound
 * @param impactVolume  the playback volume
 * @param surfaceSounds exact block id to sound
 * @param tagSounds     block tag to sound
 */
public record BulletHoleSoundConfiguration(boolean enabled, String defaultSound, float impactVolume,
                                           Map<String, String> surfaceSounds, Map<String, String> tagSounds) {

    private static final BulletHoleSoundConfiguration DEFAULTS = new BulletHoleSoundConfiguration(
            BulletHoleDefaults.SOUNDS_ENABLED, BulletHoleDefaults.DEFAULT_SOUND, BulletHoleDefaults.IMPACT_VOLUME,
            BulletHoleDefaults.surfaceSounds(), BulletHoleDefaults.tagSounds());

    public BulletHoleSoundConfiguration {
        defaultSound = defaultSound == null ? BulletHoleDefaults.DEFAULT_SOUND : defaultSound;
        surfaceSounds = surfaceSounds == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(surfaceSounds));
        tagSounds = tagSounds == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(tagSounds));
    }

    /** @return the complete Java default sound configuration. */
    public static BulletHoleSoundConfiguration defaults() {
        return DEFAULTS;
    }

    /**
     * Applies the weapon's overrides on top of the Java defaults.
     *
     * <p>A {@code null} override component inherits the default. Maps are merged entry by entry, so a weapon that
     * remaps one block keeps every other default mapping.</p>
     *
     * @param overrides the parsed overrides, may be {@code null}
     * @return the complete configuration, never {@code null}
     */
    public static BulletHoleSoundConfiguration resolve(BulletHoleSoundOverrides overrides) {
        BulletHoleSoundConfiguration defaults = defaults();
        if (overrides == null || overrides.isEmpty()) {
            return defaults;
        }
        Map<String, String> surfaces = new LinkedHashMap<>(overrides.surfaceSounds());
        defaults.surfaceSounds.forEach(surfaces::putIfAbsent);
        Map<String, String> tags = new LinkedHashMap<>(overrides.tagSounds());
        defaults.tagSounds.forEach(tags::putIfAbsent);
        return new BulletHoleSoundConfiguration(
                overrides.enabled() == null ? defaults.enabled : overrides.enabled(),
                overrides.defaultSound() == null ? defaults.defaultSound : overrides.defaultSound(),
                overrides.impactVolume() == null ? defaults.impactVolume : overrides.impactVolume(),
                surfaces, tags);
    }

    /**
     * Resolves the sound for one block.
     *
     * @param blockId the block's registry id, for example {@code minecraft:oak_planks}
     * @param tagTest tests whether the hit block belongs to a tag, may be {@code null}
     * @return the sound identifier, or {@code null} when sounds are disabled
     */
    public String soundFor(String blockId, Predicate<String> tagTest) {
        if (!enabled) {
            return null;
        }
        if (blockId != null) {
            String exact = surfaceSounds.get(blockId);
            if (exact != null) {
                return exact;
            }
            if (tagTest != null) {
                for (Map.Entry<String, String> entry : tagSounds.entrySet()) {
                    if (tagTest.test(entry.getKey())) {
                        return entry.getValue();
                    }
                }
            }
        }
        return defaultSound;
    }

    /**
     * Resolves the sound for one block without tag access.
     *
     * @param blockId the block's registry id
     * @return the sound identifier, or {@code null} when sounds are disabled
     */
    public String soundFor(String blockId) {
        return soundFor(blockId, null);
    }

    /**
     * @param other another configuration
     * @return whether both configurations resolve sounds the same way
     */
    public boolean sameAs(BulletHoleSoundConfiguration other) {
        return other != null && enabled == other.enabled && impactVolume == other.impactVolume
                && Objects.equals(defaultSound, other.defaultSound)
                && surfaceSounds.equals(other.surfaceSounds) && tagSounds.equals(other.tagSounds);
    }
}
