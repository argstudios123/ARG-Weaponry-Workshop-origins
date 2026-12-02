package com.arg_studios.arg_weaponry.weapon.bulletholes;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The Java-side defaults of the Bullet Holes feature.
 *
 * <p>These values are authoritative. A content pack that does not mention Bullet Holes at all still gets exactly this
 * configuration, and a pack that overrides one property inherits every other value from here. Nothing in this class is a
 * guess made at render time: the numbers, the texture identifiers, the block mappings and the sound mappings are the
 * documented defaults of the feature.</p>
 *
 * <p>The class deliberately uses strings rather than Minecraft types. The configuration is parsed and merged on both
 * sides (and in headless tests) before any game object exists, so it must not depend on client or registry classes.</p>
 */
public final class BulletHoleDefaults {

    /** Whether bullet holes are on when neither the global switch nor a weapon says otherwise. */
    public static final boolean ENABLED = true;

    /** The texture used when neither the block nor one of its tags is mapped. */
    public static final String DEFAULT_TEXTURE = "arg_weaponry:textures/bullet_holes/default.png";
    public static final String WOOD_TEXTURE = "arg_weaponry:textures/bullet_holes/wood.png";
    public static final String STONE_TEXTURE = "arg_weaponry:textures/bullet_holes/stone.png";
    public static final String METAL_TEXTURE = "arg_weaponry:textures/bullet_holes/metal.png";
    public static final String GLASS_TEXTURE = "arg_weaponry:textures/bullet_holes/glass.png";
    public static final String DIRT_TEXTURE = "arg_weaponry:textures/bullet_holes/dirt.png";
    public static final String SAND_TEXTURE = "arg_weaponry:textures/bullet_holes/sand.png";

    /** Decal edge length in blocks. */
    public static final float SIZE = 0.12F;

    /** How long a decal lives, in ticks. */
    public static final int LIFETIME_TICKS = 1200;

    /** How many decals one chunk may hold; the oldest is evicted first. */
    public static final int MAX_PER_CHUNK = 128;

    /**
     * How many block-break particles one impact spawns.
     *
     * <p>Small on purpose: automatic fire can produce a large number of impacts per second, and one packet per shot must
     * not turn into hundreds of particles per second.</p>
     */
    public static final int MAX_BLOCK_PARTICLES = 4;

    /** The farthest distance at which a bullet-hole decal is rendered, in blocks. */
    public static final double MAX_DISTANCE = 16.0;

    /**
     * A safety bound for receiving an impact at all, in blocks.
     *
     * <p>It is not a player-facing setting: it only rejects a packet that belongs to a different chunk of the world, so
     * a stale or malicious impact cannot allocate a decal. Rendering still uses {@link #MAX_DISTANCE} or the weapon's own
     * {@code max_distance}.</p>
     */
    public static final double MAX_IMPACT_DISTANCE = 512.0;

    /** Whether the impact sound plays when a weapon does not configure the sound block. */
    public static final boolean SOUNDS_ENABLED = true;

    /** The sound used when neither the block nor one of its tags is mapped. */
    public static final String DEFAULT_SOUND = "arg_weaponry:bullet_holes.default";
    public static final String WOOD_SOUND = "arg_weaponry:bullet_holes.wood";
    public static final String GLASS_SOUND = "arg_weaponry:bullet_holes.glass";
    public static final String DIRT_SOUND = "arg_weaponry:bullet_holes.dirt";
    public static final String METAL_SOUND = "arg_weaponry:bullet_holes.metal";
    public static final String STONE_SOUND = "minecraft:block.stone.hit";
    public static final String SAND_SOUND = "minecraft:block.sand.hit";

    /** The volume of one impact sound. */
    public static final float IMPACT_VOLUME = 1.5F;

    public static final float MIN_SIZE = 0.01F;
    public static final float MAX_SIZE = 1.0F;
    public static final int MIN_LIFETIME_TICKS = 20;
    public static final int MAX_LIFETIME_TICKS = 72_000;
    public static final int MIN_MAX_PER_CHUNK = 1;
    public static final int MAX_MAX_PER_CHUNK = 512;
    public static final int MIN_MAX_BLOCK_PARTICLES = 0;
    public static final int MAX_MAX_BLOCK_PARTICLES = 128;
    public static final double MIN_MAX_DISTANCE = 4.0;
    public static final double MAX_MAX_DISTANCE = 128.0;
    public static final float MIN_IMPACT_VOLUME = 0.0F;
    public static final float MAX_IMPACT_VOLUME = 16.0F;

    /**
     * The identifier shape accepted for block ids, block tags, textures and sounds.
     *
     * <p>It mirrors Minecraft's own namespace/path rules closely enough that a value accepted here can be handed to
     * {@code Identifier.parse} without a second validation step: one lowercase namespace, one non-empty path, no empty
     * path segment.</p>
     */
    private static final Pattern NAMESPACE = Pattern.compile("[a-z0-9_.-]{1,64}");
    private static final Pattern PATH = Pattern.compile("[a-z0-9/._-]{1,255}");

    private static final Map<String, String> SURFACE_TEXTURES = buildSurfaceTextures();
    private static final Map<String, String> TAG_TEXTURES = buildTagTextures();
    private static final Map<String, String> SURFACE_SOUNDS = buildSurfaceSounds();
    private static final Map<String, String> TAG_SOUNDS = buildTagSounds();

    private BulletHoleDefaults() {
    }

    /** @return the default exact-block texture mappings, in resolution order. */
    public static Map<String, String> surfaceTextures() {
        return SURFACE_TEXTURES;
    }

    /** @return the default block-tag texture mappings, in resolution order. */
    public static Map<String, String> tagTextures() {
        return TAG_TEXTURES;
    }

    /** @return the default exact-block sound mappings, in resolution order. */
    public static Map<String, String> surfaceSounds() {
        return SURFACE_SOUNDS;
    }

    /** @return the default block-tag sound mappings, in resolution order. */
    public static Map<String, String> tagSounds() {
        return TAG_SOUNDS;
    }

    /**
     * @param value a candidate identifier
     * @return whether the value is a well-formed {@code namespace:path} identifier
     */
    public static boolean isValidIdentifier(String value) {
        if (value == null) {
            return false;
        }
        int separator = value.indexOf(':');
        if (separator <= 0 || separator != value.lastIndexOf(':')) {
            return false;
        }
        String namespace = value.substring(0, separator);
        String path = value.substring(separator + 1);
        return NAMESPACE.matcher(namespace).matches() && PATH.matcher(path).matches()
                && !path.startsWith("/") && !path.endsWith("/") && !path.contains("//");
    }

    private static Map<String, String> buildSurfaceTextures() {
        Map<String, String> textures = new LinkedHashMap<>();
        texture(textures, "minecraft:oak_planks", WOOD_TEXTURE);
        texture(textures, "minecraft:iron_block", METAL_TEXTURE);
        texture(textures, "minecraft:gold_block", METAL_TEXTURE);
        texture(textures, "minecraft:copper_block", METAL_TEXTURE);
        texture(textures, "minecraft:netherite_block", METAL_TEXTURE);
        texture(textures, "minecraft:iron_bars", METAL_TEXTURE);
        texture(textures, "minecraft:stone", STONE_TEXTURE);
        texture(textures, "minecraft:cobblestone", STONE_TEXTURE);
        texture(textures, "minecraft:deepslate", STONE_TEXTURE);
        texture(textures, "minecraft:stone_bricks", STONE_TEXTURE);
        texture(textures, "minecraft:glass", GLASS_TEXTURE);
        texture(textures, "minecraft:dirt", DIRT_TEXTURE);
        texture(textures, "minecraft:sand", SAND_TEXTURE);
        return Collections.unmodifiableMap(textures);
    }

    private static Map<String, String> buildTagTextures() {
        Map<String, String> textures = new LinkedHashMap<>();
        texture(textures, "minecraft:logs", WOOD_TEXTURE);
        texture(textures, "minecraft:planks", WOOD_TEXTURE);
        texture(textures, "minecraft:bamboo_blocks", WOOD_TEXTURE);
        texture(textures, "minecraft:stone_bricks", STONE_TEXTURE);
        texture(textures, "minecraft:base_stone_overworld", STONE_TEXTURE);
        texture(textures, "c:glass_blocks", GLASS_TEXTURE);
        texture(textures, "c:glass_panes", GLASS_TEXTURE);
        texture(textures, "c:metal_blocks", METAL_TEXTURE);
        texture(textures, "minecraft:dirt", DIRT_TEXTURE);
        texture(textures, "minecraft:sand", SAND_TEXTURE);
        return Collections.unmodifiableMap(textures);
    }

    private static Map<String, String> buildSurfaceSounds() {
        Map<String, String> sounds = new LinkedHashMap<>();
        sound(sounds, "minecraft:stone", STONE_SOUND);
        sound(sounds, "minecraft:cobblestone", STONE_SOUND);
        sound(sounds, "minecraft:deepslate", STONE_SOUND);
        sound(sounds, "minecraft:stone_bricks", STONE_SOUND);
        sound(sounds, "minecraft:iron_block", METAL_SOUND);
        sound(sounds, "minecraft:gold_block", METAL_SOUND);
        sound(sounds, "minecraft:copper_block", METAL_SOUND);
        sound(sounds, "minecraft:netherite_block", METAL_SOUND);
        sound(sounds, "minecraft:iron_bars", METAL_SOUND);
        sound(sounds, "minecraft:iron_door", METAL_SOUND);
        sound(sounds, "minecraft:iron_trapdoor", METAL_SOUND);
        sound(sounds, "minecraft:anvil", METAL_SOUND);
        sound(sounds, "minecraft:chain", METAL_SOUND);
        sound(sounds, "minecraft:oak_planks", WOOD_SOUND);
        sound(sounds, "minecraft:glass", GLASS_SOUND);
        sound(sounds, "minecraft:dirt", "minecraft:block.gravel.hit");
        sound(sounds, "minecraft:sand", SAND_SOUND);
        return Collections.unmodifiableMap(sounds);
    }

    private static Map<String, String> buildTagSounds() {
        Map<String, String> sounds = new LinkedHashMap<>();
        sound(sounds, "minecraft:logs", WOOD_SOUND);
        sound(sounds, "minecraft:planks", WOOD_SOUND);
        sound(sounds, "minecraft:bamboo_blocks", WOOD_SOUND);
        sound(sounds, "minecraft:stone_bricks", STONE_SOUND);
        sound(sounds, "minecraft:base_stone_overworld", STONE_SOUND);
        sound(sounds, "c:glass_blocks", GLASS_SOUND);
        sound(sounds, "c:glass_panes", GLASS_SOUND);
        sound(sounds, "c:metal_blocks", METAL_SOUND);
        sound(sounds, "minecraft:dirt", DIRT_SOUND);
        sound(sounds, "minecraft:sand", SAND_SOUND);
        return Collections.unmodifiableMap(sounds);
    }

    private static void texture(Map<String, String> target, String blockId, String texture) {
        if (isValidIdentifier(blockId) && isValidIdentifier(texture)) {
            target.put(blockId, texture);
        }
    }

    private static void sound(Map<String, String> target, String blockId, String soundId) {
        if (isValidIdentifier(blockId) && isValidIdentifier(soundId)) {
            target.put(blockId, soundId);
        }
    }
}
