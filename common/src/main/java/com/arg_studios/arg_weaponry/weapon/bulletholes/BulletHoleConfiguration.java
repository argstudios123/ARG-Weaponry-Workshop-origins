package com.arg_studios.arg_weaponry.weapon.bulletholes;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Predicate;

/**
 * The complete, resolved Bullet Holes configuration of one weapon.
 *
 * <p>Resolution always starts from {@link BulletHoleDefaults}; a weapon only supplies the properties it wants to
 * change. The record therefore has no nullable fields and no "not configured" state, which keeps the renderer, the
 * sound engine and the packet builder free of fallback logic.</p>
 *
 * @param enabled           whether this weapon creates bullet holes
 * @param defaultTexture    the fallback decal texture
 * @param size              decal edge length in blocks
 * @param lifetime          decal lifetime in ticks
 * @param maxPerChunk       maximum decals per chunk
 * @param maxBlockParticles maximum block particles per impact
 * @param maxDistance       maximum decal render distance in blocks
 * @param surfaceTextures   exact block id to texture
 * @param tagTextures       block tag to texture
 * @param sounds            the resolved impact-sound configuration
 */
public record BulletHoleConfiguration(boolean enabled, String defaultTexture, float size, int lifetime,
                                      int maxPerChunk, int maxBlockParticles, double maxDistance,
                                      Map<String, String> surfaceTextures, Map<String, String> tagTextures,
                                      BulletHoleSoundConfiguration sounds) {

    private static final BulletHoleConfiguration DEFAULTS = new BulletHoleConfiguration(
            BulletHoleDefaults.ENABLED, BulletHoleDefaults.DEFAULT_TEXTURE, BulletHoleDefaults.SIZE,
            BulletHoleDefaults.LIFETIME_TICKS, BulletHoleDefaults.MAX_PER_CHUNK,
            BulletHoleDefaults.MAX_BLOCK_PARTICLES, BulletHoleDefaults.MAX_DISTANCE,
            BulletHoleDefaults.surfaceTextures(), BulletHoleDefaults.tagTextures(),
            BulletHoleSoundConfiguration.defaults());

    public BulletHoleConfiguration {
        defaultTexture = defaultTexture == null || defaultTexture.isBlank()
                ? BulletHoleDefaults.DEFAULT_TEXTURE : defaultTexture;
        size = clamp(size, BulletHoleDefaults.MIN_SIZE, BulletHoleDefaults.MAX_SIZE, BulletHoleDefaults.SIZE);
        lifetime = clamp(lifetime, BulletHoleDefaults.MIN_LIFETIME_TICKS, BulletHoleDefaults.MAX_LIFETIME_TICKS,
                BulletHoleDefaults.LIFETIME_TICKS);
        maxPerChunk = clamp(maxPerChunk, BulletHoleDefaults.MIN_MAX_PER_CHUNK, BulletHoleDefaults.MAX_MAX_PER_CHUNK,
                BulletHoleDefaults.MAX_PER_CHUNK);
        maxBlockParticles = clamp(maxBlockParticles, BulletHoleDefaults.MIN_MAX_BLOCK_PARTICLES,
                BulletHoleDefaults.MAX_MAX_BLOCK_PARTICLES, BulletHoleDefaults.MAX_BLOCK_PARTICLES);
        maxDistance = clamp(maxDistance, BulletHoleDefaults.MIN_MAX_DISTANCE, BulletHoleDefaults.MAX_MAX_DISTANCE,
                BulletHoleDefaults.MAX_DISTANCE);
        surfaceTextures = surfaceTextures == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(surfaceTextures));
        tagTextures = tagTextures == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(tagTextures));
        sounds = sounds == null ? BulletHoleSoundConfiguration.defaults() : sounds;
    }

    /** @return the complete Java default configuration. */
    public static BulletHoleConfiguration defaults() {
        return DEFAULTS;
    }

    /**
     * Applies a weapon's overrides on top of the Java defaults.
     *
     * @param overrides the parsed overrides, may be {@code null} when the weapon does not configure Bullet Holes
     * @return the complete configuration, never {@code null}
     */
    public static BulletHoleConfiguration resolve(BulletHoleOverrides overrides) {
        BulletHoleConfiguration defaults = defaults();
        if (overrides == null || overrides.isEmpty()) {
            return defaults;
        }
        Map<String, String> surfaces = new LinkedHashMap<>(overrides.surfaceTextures());
        defaults.surfaceTextures.forEach(surfaces::putIfAbsent);
        Map<String, String> tags = new LinkedHashMap<>(overrides.tagTextures());
        defaults.tagTextures.forEach(tags::putIfAbsent);
        return new BulletHoleConfiguration(
                overrides.enabled() == null ? defaults.enabled : overrides.enabled(),
                overrides.defaultTexture() == null ? defaults.defaultTexture : overrides.defaultTexture(),
                overrides.size() == null ? defaults.size : overrides.size(),
                overrides.lifetime() == null ? defaults.lifetime : overrides.lifetime(),
                overrides.maxPerChunk() == null ? defaults.maxPerChunk : overrides.maxPerChunk(),
                overrides.maxBlockParticles() == null ? defaults.maxBlockParticles : overrides.maxBlockParticles(),
                overrides.maxDistance() == null ? defaults.maxDistance : overrides.maxDistance(),
                surfaces, tags, BulletHoleSoundConfiguration.resolve(overrides.sounds()));
    }

    /**
     * Resolves the decal texture for one block.
     *
     * <p>Priority is fixed: an exact block mapping wins, then the first matching block tag in declared order, then the
     * configured default texture. The mappings are unbounded and may use any namespace.</p>
     *
     * @param blockId the block's registry id, for example {@code minecraft:oak_planks}
     * @param tagTest tests whether the hit block belongs to a tag, may be {@code null}
     * @return the texture identifier, never {@code null}
     */
    public String textureFor(String blockId, Predicate<String> tagTest) {
        if (blockId != null) {
            String exact = surfaceTextures.get(blockId);
            if (exact != null) {
                return exact;
            }
            if (tagTest != null) {
                for (Map.Entry<String, String> entry : tagTextures.entrySet()) {
                    if (tagTest.test(entry.getKey())) {
                        return entry.getValue();
                    }
                }
            }
        }
        return defaultTexture;
    }

    /**
     * Resolves the decal texture for one block without tag access.
     *
     * @param blockId the block's registry id
     * @return the texture identifier, never {@code null}
     */
    public String textureFor(String blockId) {
        return textureFor(blockId, null);
    }

    /**
     * Resolves the impact sound for one block.
     *
     * @param blockId the block's registry id
     * @param tagTest tests whether the hit block belongs to a tag, may be {@code null}
     * @return the sound identifier, or {@code null} when sounds are disabled
     */
    public String soundFor(String blockId, Predicate<String> tagTest) {
        return sounds.soundFor(blockId, tagTest);
    }

    /**
     * Resolves the impact sound for one block without tag access.
     *
     * @param blockId the block's registry id
     * @return the sound identifier, or {@code null} when sounds are disabled
     */
    public String soundFor(String blockId) {
        return soundFor(blockId, null);
    }

    /** @return whether the impact sound is enabled independently of decal rendering. */
    public boolean soundsEnabled() {
        return sounds.enabled();
    }

    private static float clamp(float value, float min, float max, float fallback) {
        return Float.isFinite(value) && value >= min && value <= max ? value : fallback;
    }

    private static int clamp(int value, int min, int max, int fallback) {
        return value >= min && value <= max ? value : fallback;
    }

    private static double clamp(double value, double min, double max, double fallback) {
        return Double.isFinite(value) && value >= min && value <= max ? value : fallback;
    }
}
