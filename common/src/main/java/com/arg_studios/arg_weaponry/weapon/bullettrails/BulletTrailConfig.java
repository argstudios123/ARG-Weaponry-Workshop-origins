package com.arg_studios.arg_weaponry.weapon.bullettrails;

import com.arg_studios.arg_weaponry.json.JsonValues;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Locale;
import java.util.Set;
import java.util.function.BiConsumer;


public record BulletTrailConfig(boolean enabled, String type, int lifetime, String texture, float size, float length,
                                float startDistance, float haloWidthScale, float haloAlpha) {

    /** The {@code feature_type} this configuration belongs to. */
    public static final String FEATURE_TYPE = "bullet_trails";

    /** The style this version renders: a thin, bright, short-lived streak. */
    public static final String TYPE_TRACER = BulletTrailDefaults.TYPE;

    /** Every property the entry understands, so the parser can report the ones it does not. */
    public static final Set<String> KNOWN_KEYS = Set.of("feature_type", "enabled", "type", "lifetime", "texture",
            "size", "length", "start_distance", "halo_width_scale", "halo_alpha");

    /** Shortest accepted lifetime; a streak shorter than two ticks could not fade. */
    public static final int MIN_LIFETIME = 2;

    /** Longest accepted lifetime; longer than two seconds would leave a beam behind. */
    public static final int MAX_LIFETIME = 40;

    /** The smallest and largest accepted width and length multipliers. */
    public static final float MIN_MULTIPLIER = 0.25F;
    public static final float MAX_MULTIPLIER = 3.0F;

    /** The smallest and largest accepted start distance, in blocks. */
    public static final float MIN_START_DISTANCE = 0.0F;
    public static final float MAX_START_DISTANCE = 32.0F;

    /**
     * The smallest and largest accepted halo width multiplier, relative to the core.
     *
     * <p>{@code 1.0} is a halo no wider than the core, which the renderer treats as "no halo"; {@code 5.0} is the widest
     * accepted, so a pack cannot turn the tracer into a broad beam.</p>
     */
    public static final float MIN_HALO_WIDTH_SCALE = 1.0F;
    public static final float MAX_HALO_WIDTH_SCALE = 5.0F;

    /** The smallest and largest accepted halo opacity; {@code 0} hides the halo layer and {@code 1} matches the core. */
    public static final float MIN_HALO_ALPHA = 0.0F;
    public static final float MAX_HALO_ALPHA = 1.0F;

    public BulletTrailConfig {
        String style = type == null || type.isBlank() ? TYPE_TRACER : type.trim().toLowerCase(Locale.ROOT);
        type = style;
        lifetime = Math.max(MIN_LIFETIME, Math.min(MAX_LIFETIME, lifetime));
        texture = texture == null || texture.isBlank() ? BulletTrailDefaults.TEXTURE : texture.trim();
        size = Float.isFinite(size)
                ? Math.max(MIN_MULTIPLIER, Math.min(MAX_MULTIPLIER, size))
                : BulletTrailDefaults.SIZE;
        length = Float.isFinite(length)
                ? Math.max(MIN_MULTIPLIER, Math.min(MAX_MULTIPLIER, length))
                : BulletTrailDefaults.LENGTH;
        startDistance = Float.isFinite(startDistance)
                ? Math.max(MIN_START_DISTANCE, Math.min(MAX_START_DISTANCE, startDistance))
                : BulletTrailDefaults.START_DISTANCE;
        haloWidthScale = Float.isFinite(haloWidthScale)
                ? Math.max(MIN_HALO_WIDTH_SCALE, Math.min(MAX_HALO_WIDTH_SCALE, haloWidthScale))
                : BulletTrailDefaults.HALO_WIDTH_SCALE;
        haloAlpha = Float.isFinite(haloAlpha)
                ? Math.max(MIN_HALO_ALPHA, Math.min(MAX_HALO_ALPHA, haloAlpha))
                : BulletTrailDefaults.HALO_ALPHA;
    }

    /**
     * The documented configuration, for callers that only need the four original properties.
     *
     * @param enabled  whether trails are drawn
     * @param type     the trail style
     * @param lifetime the lifetime in ticks
     * @param texture  the texture identifier
     * <p>The configuration produced keeps the default multipliers, starts with no start offset and uses the default halo.</p>
     */
    public BulletTrailConfig(boolean enabled, String type, int lifetime, String texture) {
        this(enabled, type, lifetime, texture, BulletTrailDefaults.SIZE, BulletTrailDefaults.LENGTH,
                BulletTrailDefaults.START_DISTANCE, BulletTrailDefaults.HALO_WIDTH_SCALE,
                BulletTrailDefaults.HALO_ALPHA);
    }

    /** @return the Java default configuration, taken from {@link BulletTrailDefaults}. */
    public static BulletTrailConfig defaults() {
        return new BulletTrailConfig(BulletTrailDefaults.ENABLED, TYPE_TRACER, BulletTrailDefaults.LIFETIME,
                BulletTrailDefaults.TEXTURE, BulletTrailDefaults.SIZE, BulletTrailDefaults.LENGTH,
                BulletTrailDefaults.START_DISTANCE, BulletTrailDefaults.HALO_WIDTH_SCALE,
                BulletTrailDefaults.HALO_ALPHA);
    }

    /**
     * Reads one {@code bullet_trails} entry. Its properties sit next to {@code feature_type}, as in the other inline
     * advanced features.
     *
     * @param entry        the advanced-feature object
     * @param entryPointer the JSON pointer of the entry, used for diagnostics
     * @param warning      sink for a rejected value; it receives the path and the message
     * @return the configuration, never {@code null}
     */
    public static BulletTrailConfig fromJson(JsonObject entry, String entryPointer, BiConsumer<String, String> warning) {
        BulletTrailConfig defaults = defaults();

        boolean enabled = defaults.enabled();
        JsonElement enabledElement = entry.get("enabled");
        if (enabledElement != null && !enabledElement.isJsonNull()) {
            if (JsonValues.isBoolean(enabledElement)) {
                enabled = enabledElement.getAsBoolean();
            } else {
                warning.accept(entryPointer + ".enabled", "Expected true or false but found "
                        + JsonValues.describeType(enabledElement) + "; trails stay "
                        + (defaults.enabled() ? "enabled" : "disabled"));
            }
        }

        String type = TYPE_TRACER;
        JsonElement typeElement = entry.get("type");
        if (typeElement != null && !typeElement.isJsonNull()) {
            if (!JsonValues.isString(typeElement)) {
                warning.accept(entryPointer + ".type", "Expected a trail-type string but found "
                        + JsonValues.describeType(typeElement) + "; '" + TYPE_TRACER + "' is used");
            } else if (!TYPE_TRACER.equals(typeElement.getAsString().trim().toLowerCase(Locale.ROOT))) {
                warning.accept(entryPointer + ".type", "Unknown trail type '" + typeElement.getAsString().trim()
                        + "'; '" + TYPE_TRACER + "' is used");
            }
        }

        int lifetime = defaults.lifetime();
        JsonElement lifetimeElement = entry.get("lifetime");
        if (lifetimeElement != null && !lifetimeElement.isJsonNull()) {
            Integer parsed = JsonValues.asInt(lifetimeElement);
            if (parsed == null || parsed < MIN_LIFETIME || parsed > MAX_LIFETIME) {
                warning.accept(entryPointer + ".lifetime", "Expected a whole number of ticks from " + MIN_LIFETIME
                        + " to " + MAX_LIFETIME + " but found " + describeValue(lifetimeElement)
                        + "; " + defaults.lifetime() + " is used");
            } else {
                lifetime = parsed;
            }
        }

        String texture = defaults.texture();
        JsonElement textureElement = entry.get("texture");
        if (textureElement != null && !textureElement.isJsonNull()) {
            if (!JsonValues.isString(textureElement) || textureElement.getAsString().isBlank()) {
                warning.accept(entryPointer + ".texture", "Expected a texture identifier but found "
                        + describeValue(textureElement) + "; the built-in tracer is used");
            } else if (!ResourceId.tryParse(textureElement.getAsString().trim()).isValid()) {
                warning.accept(entryPointer + ".texture", "'" + textureElement.getAsString().trim()
                        + "' is not a texture identifier; the built-in tracer is used");
            } else {
                texture = textureElement.getAsString().trim();
            }
        }

        float size = multiplier(entry, "size", entryPointer, defaults.size(), warning);
        float length = multiplier(entry, "length", entryPointer, defaults.length(), warning);
        float startDistance = startDistance(entry, entryPointer, defaults.startDistance(), warning);
        float haloWidthScale = bounded(entry, "halo_width_scale", entryPointer, defaults.haloWidthScale(),
                MIN_HALO_WIDTH_SCALE, MAX_HALO_WIDTH_SCALE, warning);
        float haloAlpha = bounded(entry, "halo_alpha", entryPointer, defaults.haloAlpha(), MIN_HALO_ALPHA,
                MAX_HALO_ALPHA, warning);
        return new BulletTrailConfig(enabled, type, lifetime, texture, size, length, startDistance, haloWidthScale,
                haloAlpha);
    }

    /**
     * @param element the rejected value
     * @return the description used in a diagnostic, matching the weapon parser's wording
     */
    private static String describeValue(JsonElement element) {
        if (JsonValues.isNumber(element)) {
            return "the non-integral number " + element.getAsString();
        }
        return JsonValues.describeType(element);
    }

    /**
     * Reads one of the two optional multipliers.
     *
     * <p>Kept separate from the other properties because both share the same rule: any finite value inside
     * {@value #MIN_MULTIPLIER}..{@value #MAX_MULTIPLIER}, otherwise the documented default with one diagnostic.</p>
     *
     * @param entry    the advanced-feature object
     * @param key      {@code size} or {@code length}
     * @param pointer  the JSON pointer of the entry
     * @param fallback the documented default
     * @param warning  the diagnostic sink
     * @return the multiplier to use
     */
    private static float multiplier(JsonObject entry, String key, String pointer, float fallback,
                                    BiConsumer<String, String> warning) {
        JsonElement element = entry.get(key);
        if (element == null || element.isJsonNull()) {
            return fallback;
        }
        Double value = JsonValues.asDouble(element);
        if (value == null || !Double.isFinite(value) || value < MIN_MULTIPLIER || value > MAX_MULTIPLIER) {
            warning.accept(pointer + "." + key, "Expected a number from " + MIN_MULTIPLIER + " to " + MAX_MULTIPLIER
                    + " but found " + describeValue(element) + "; " + fallback + " is used");
            return fallback;
        }
        return value.floatValue();
    }

    /**
     * Reads the optional {@code start_distance}.
     *
     * <p>It is a distance in Minecraft world blocks - {@code 0} at the muzzle, {@code 1} one block out, {@code 10} ten
     * blocks out - so it has its own range rather than the multiplier range: any finite value inside
     * {@value #MIN_START_DISTANCE}..{@value #MAX_START_DISTANCE} blocks, otherwise the documented default with one
     * diagnostic. The value is stored as written; nothing converts it to pixels or percentages.</p>
     *
     * @param entry    the advanced-feature object
     * @param pointer  the JSON pointer of the entry
     * @param fallback the documented default
     * @param warning  the diagnostic sink
     * @return the start distance to use, in blocks
     */
    private static float startDistance(JsonObject entry, String pointer, float fallback,
                                       BiConsumer<String, String> warning) {
        JsonElement element = entry.get("start_distance");
        if (element == null || element.isJsonNull()) {
            return fallback;
        }
        Double value = JsonValues.asDouble(element);
        if (value == null || !Double.isFinite(value) || value < MIN_START_DISTANCE || value > MAX_START_DISTANCE) {
            warning.accept(pointer + ".start_distance", "Expected a number of blocks from " + MIN_START_DISTANCE
                    + " to " + MAX_START_DISTANCE + " but found " + describeValue(element) + "; " + fallback
                    + " is used");
            return fallback;
        }
        return value.floatValue();
    }

    /**
     * Reads one optional bounded float, the rule the halo properties follow: any finite value inside the given range,
     * otherwise the documented default with one diagnostic at the property's path.
     *
     * @param entry    the advanced-feature object
     * @param key      the JSON property name, for example {@code halo_alpha}
     * @param pointer  the JSON pointer of the entry
     * @param fallback the documented default
     * @param min      the smallest accepted value
     * @param max      the largest accepted value
     * @param warning  the diagnostic sink
     * @return the value to use
     */
    private static float bounded(JsonObject entry, String key, String pointer, float fallback, float min, float max,
                                 BiConsumer<String, String> warning) {
        JsonElement element = entry.get(key);
        if (element == null || element.isJsonNull()) {
            return fallback;
        }
        Double value = JsonValues.asDouble(element);
        if (value == null || !Double.isFinite(value) || value < min || value > max) {
            warning.accept(pointer + "." + key, "Expected a number from " + min + " to " + max + " but found "
                    + describeValue(element) + "; " + fallback + " is used");
            return fallback;
        }
        return value.floatValue();
    }
}

