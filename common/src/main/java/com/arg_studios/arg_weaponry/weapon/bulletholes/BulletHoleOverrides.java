package com.arg_studios.arg_weaponry.weapon.bulletholes;

import com.google.gson.JsonObject;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

/**
 * The optional per-weapon Bullet Holes overrides.
 *
 * <p>This record is what a weapon's {@code advanced_features → bullet_holes} object becomes. It stores only what the
 * weapon actually declares; a {@code null} component means "inherit the Java default". That is what lets a creator
 * change a single property without duplicating the entire configuration.</p>
 *
 * <p>An absent {@code bullet_holes} feature is represented by {@code null} on the weapon definition and resolves to the
 * Java defaults. The global master switch is not part of this record: it is read separately and always wins.</p>
 */
public record BulletHoleOverrides(Boolean enabled, String defaultTexture, Float size, Integer lifetime,
                                  Integer maxPerChunk, Integer maxBlockParticles, Double maxDistance,
                                  BulletHoleSoundOverrides sounds, Map<String, String> surfaceTextures,
                                  Map<String, String> tagTextures) {

    /** The feature type this record is parsed from. */
    public static final String FEATURE_TYPE = "bullet_holes";

    /** The key of the settings object inside one {@code advanced_features} entry. */
    public static final String SETTINGS_KEY = "bullet_holes";

    /** Every property the settings object recognises. */
    public static final Set<String> KEYS = Set.of("enabled", "default_texture", "size", "lifetime", "max_per_chunk",
            "max_block_particles", "max_distance", BulletHoleSoundOverrides.SETTINGS_KEY, "surface_textures",
            "tag_textures");

    /** The override that configures nothing, i.e. the Java defaults apply in full. */
    public static final BulletHoleOverrides NONE =
            new BulletHoleOverrides(null, null, null, null, null, null, null,
                    BulletHoleSoundOverrides.NONE, Map.of(), Map.of());

    public BulletHoleOverrides {
        surfaceTextures = immutable(surfaceTextures);
        tagTextures = immutable(tagTextures);
        sounds = sounds == null ? BulletHoleSoundOverrides.NONE : sounds;
    }

    /**
     * Parses one {@code bullet_holes} object.
     *
     * @param root    the settings object, may be {@code null}
     * @param scope   the JSON pointer used for diagnostics
     * @param warning the diagnostic sink
     * @return the overrides, never {@code null}
     */
    public static BulletHoleOverrides fromJson(JsonObject root, String scope, BiConsumer<String, String> warning) {
        if (root == null) {
            return NONE;
        }
        BulletHoleJson.warnUnknownKeys(root, KEYS, scope, warning);

        Boolean enabled = BulletHoleJson.readBoolean(root, "enabled", scope, warning);

        String defaultTexture = BulletHoleJson.readString(root, "default_texture", scope, warning);
        if (defaultTexture != null && !BulletHoleDefaults.isValidIdentifier(defaultTexture)) {
            warning.accept(scope + ".default_texture", "'" + defaultTexture
                    + "' is not a 'namespace:path' identifier; the default texture is used");
            defaultTexture = null;
        }

        Float size = BulletHoleJson.readFloat(root, "size", scope, warning);
        if (size != null && (size < BulletHoleDefaults.MIN_SIZE || size > BulletHoleDefaults.MAX_SIZE)) {
            warning.accept(scope + ".size", "The size " + size + " is outside " + BulletHoleDefaults.MIN_SIZE + ".."
                    + BulletHoleDefaults.MAX_SIZE + " blocks; the default is used");
            size = null;
        }

        Integer lifetime = BulletHoleJson.readInt(root, "lifetime", scope, warning);
        if (lifetime != null && (lifetime < BulletHoleDefaults.MIN_LIFETIME_TICKS
                || lifetime > BulletHoleDefaults.MAX_LIFETIME_TICKS)) {
            warning.accept(scope + ".lifetime", "The lifetime " + lifetime + " is outside "
                    + BulletHoleDefaults.MIN_LIFETIME_TICKS + ".." + BulletHoleDefaults.MAX_LIFETIME_TICKS
                    + " ticks; the default is used");
            lifetime = null;
        }

        Integer maxPerChunk = BulletHoleJson.readInt(root, "max_per_chunk", scope, warning);
        if (maxPerChunk != null && (maxPerChunk < BulletHoleDefaults.MIN_MAX_PER_CHUNK
                || maxPerChunk > BulletHoleDefaults.MAX_MAX_PER_CHUNK)) {
            warning.accept(scope + ".max_per_chunk", "The limit " + maxPerChunk + " is outside "
                    + BulletHoleDefaults.MIN_MAX_PER_CHUNK + ".." + BulletHoleDefaults.MAX_MAX_PER_CHUNK
                    + "; the default is used");
            maxPerChunk = null;
        }

        Integer maxBlockParticles = BulletHoleJson.readInt(root, "max_block_particles", scope, warning);
        if (maxBlockParticles != null && (maxBlockParticles < BulletHoleDefaults.MIN_MAX_BLOCK_PARTICLES
                || maxBlockParticles > BulletHoleDefaults.MAX_MAX_BLOCK_PARTICLES)) {
            warning.accept(scope + ".max_block_particles", "The particle limit " + maxBlockParticles + " is outside "
                    + BulletHoleDefaults.MIN_MAX_BLOCK_PARTICLES + ".." + BulletHoleDefaults.MAX_MAX_BLOCK_PARTICLES
                    + "; the default is used");
            maxBlockParticles = null;
        }

        Double maxDistance = BulletHoleJson.readDouble(root, "max_distance", scope, warning);
        if (maxDistance != null && (maxDistance < BulletHoleDefaults.MIN_MAX_DISTANCE
                || maxDistance > BulletHoleDefaults.MAX_MAX_DISTANCE)) {
            warning.accept(scope + ".max_distance", "The distance " + maxDistance + " is outside "
                    + BulletHoleDefaults.MIN_MAX_DISTANCE + ".." + BulletHoleDefaults.MAX_MAX_DISTANCE
                    + " blocks; the default is used");
            maxDistance = null;
        }

        JsonObject soundObject = BulletHoleJson.object(root, BulletHoleSoundOverrides.SETTINGS_KEY, scope, warning);
        BulletHoleSoundOverrides sounds = BulletHoleSoundOverrides.fromJson(soundObject,
                scope + "." + BulletHoleSoundOverrides.SETTINGS_KEY, warning);

        return new BulletHoleOverrides(enabled, defaultTexture, size, lifetime, maxPerChunk, maxBlockParticles,
                maxDistance, sounds,
                BulletHoleJson.readIdentifierMap(root, "surface_textures", scope, warning),
                BulletHoleJson.readIdentifierMap(root, "tag_textures", scope, warning));
    }

    /** @return whether this override configures nothing at all. */
    public boolean isEmpty() {
        return enabled == null && defaultTexture == null && size == null && lifetime == null && maxPerChunk == null
                && maxBlockParticles == null && maxDistance == null && sounds.isEmpty()
                && surfaceTextures.isEmpty() && tagTextures.isEmpty();
    }

    /**
     * Creates an immutable map that keeps the document's order, which tag resolution depends on.
     */
    private static Map<String, String> immutable(Map<String, String> source) {
        return source == null || source.isEmpty() ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(source));
    }
}
