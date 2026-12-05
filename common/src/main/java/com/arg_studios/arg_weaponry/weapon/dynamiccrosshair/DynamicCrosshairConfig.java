package com.arg_studios.arg_weaponry.weapon.dynamiccrosshair;

import com.arg_studios.arg_weaponry.json.JsonValues;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Locale;
import java.util.Set;
import java.util.function.BiConsumer;

/**
 * One weapon's {@code advanced_features → dynamic_crosshair} configuration.
 *
 * <p>The record is the complete, already-resolved recipe: the renderer never reads JSON, and Java owns the defaults
 * ({@link DynamicCrosshairDefaults}), so a weapon that declares nothing still draws a crosshair.</p>
 *
 * <p>Two modes exist and each only uses its own properties:</p>
 * <ul>
 *   <li>{@value #CROSSHAIR_TYPE_DYNAMIC} - {@code dynamic_crosshair_texture}, drawn as four independently animated arms plus a
 *   fixed centre dot. The texture is an atlas: the shipped one is 256 by 256 and
 *   {@link DynamicCrosshairAtlas} documents the cells a pack must use;</li>
 *   <li>{@value #CROSSHAIR_TYPE_STATIC_IMAGE} - {@code static_crosshair_texture} at {@code static_crosshair_size}, drawn as one
 *   whole image and never animated, so any single crosshair picture works.</li>
 * </ul>
 *
 * <p>Every property is optional and parsed independently. A malformed value is reported at its own path and replaced by the
 * Java default, which is the same leniency every other advanced feature uses: the weapon still loads and still draws a
 * crosshair.</p>
 *
 * <h2>Expansion fallback</h2>
 * <p>The four expansion properties share one hierarchy, applied per action and resolved here so the animation only ever sees
 * numbers:</p>
 * <ol>
 *   <li>the action's own property ({@code movement_expansion}, {@code sprint_expansion}, {@code airborne_expansion},
 *   {@code firing_expansion});</li>
 *   <li>otherwise the global {@code default_expansion};</li>
 *   <li>otherwise the Java default of that action in {@link DynamicCrosshairDefaults}.</li>
 * </ol>
 * <p>{@code max_firing_expansion} is an independent cap and takes no part in that hierarchy: it never inherits
 * {@code default_expansion}, so raising the global fallback cannot silently uncap a burst.</p>
 *
 * <h2>Inertia</h2>
 * <p>{@code dynamic_crosshair_inertia} and {@code static_crosshair_inertia} are bounded to {@code 0..5} and only change how
 * quickly the crosshair follows the player, never how far it opens; {@link DynamicCrosshairSpread#inertiaFactor} documents the
 * mapping. Inertia never changes a distance, an accuracy value or a firing rate.</p>
 *
 * <p>{@code camera_inertia} is a third, independent setting: it displaces the crosshair opposite to the camera's own rotation
 * (see {@link DynamicCrosshairCameraInertia}) and shares nothing with the two above except its accepted range. It defaults to
 * {@code 0}, which disables it, so a weapon that never mentions it behaves exactly as before.</p>
 *
 * <p>The values only describe presentation. Nothing here can change how a weapon fires, what it hits or how much damage it
 * deals.</p>
 *
 * @param enabled            whether the weapon draws its own crosshair instead of the vanilla one
 * @param crosshairType      the selected mode, {@value #CROSSHAIR_TYPE_DYNAMIC} or {@value #CROSSHAIR_TYPE_STATIC_IMAGE}
 * @param dynamicTexture     the texture used in {@value #CROSSHAIR_TYPE_DYNAMIC} mode
 * @param staticSize         the size multiplier used in {@value #CROSSHAIR_TYPE_STATIC_IMAGE} mode
 * @param staticTexture      the texture used in {@value #CROSSHAIR_TYPE_STATIC_IMAGE} mode
 * @param dynamicInertia     how heavily the animated arms follow the player, {@code 0..5}
 * @param staticInertia      how far and how slowly the static image lags behind the player's movement, {@code 0..5}
 * @param cameraInertia      how far the crosshair is displaced opposite to the camera's rotation, {@code 0..5}; {@code 0}
 *                           disables the effect
 * @param defaultExpansion   the declared global expansion, or {@link Double#NaN} when the weapon declares none
 * @param movementExpansion  the resolved movement expansion, in GUI pixels
 * @param sprintExpansion    the resolved sprint expansion, in GUI pixels
 * @param airborneExpansion  the resolved airborne expansion, in GUI pixels
 * @param firingExpansion    the resolved firing impulse, in GUI pixels
 * @param maxFiringExpansion the resolved cap a burst may build up to, in GUI pixels
 */
public record DynamicCrosshairConfig(boolean enabled, String crosshairType, String dynamicTexture, float staticSize,
                                     String staticTexture, float dynamicInertia, float staticInertia,
                                     float cameraInertia, float defaultExpansion, float movementExpansion,
                                     float sprintExpansion, float airborneExpansion, float firingExpansion,
                                     float maxFiringExpansion) {

    /** The {@code feature_type} this configuration belongs to. */
    public static final String FEATURE_TYPE = "dynamic_crosshair";

    /** The mode that draws a crosshair texture at the fixed dynamic size. */
    public static final String CROSSHAIR_TYPE_DYNAMIC = DynamicCrosshairDefaults.CROSSHAIR_TYPE;

    /** The mode that draws a crosshair texture at {@code static_crosshair_size}. */
    public static final String CROSSHAIR_TYPE_STATIC_IMAGE = "static_image";

    /** Every property the entry understands, so the parser can report the ones it does not. */
    public static final Set<String> KNOWN_KEYS = Set.of("feature_type", "enabled", "crosshair_type",
            "dynamic_crosshair_texture", "static_crosshair_size", "static_crosshair_texture",
            "dynamic_crosshair_inertia", "static_crosshair_inertia", "camera_inertia", "default_expansion",
            "movement_expansion", "sprint_expansion", "airborne_expansion", "firing_expansion", "max_firing_expansion");

    /** The smallest and largest accepted {@code static_crosshair_size} multiplier. */
    public static final float MIN_STATIC_SIZE = 0.25F;
    public static final float MAX_STATIC_SIZE = 8.0F;

    /** The accepted inertia range; every step is one documented change of the response speed. */
    public static final float MIN_INERTIA = 0.0F;
    public static final float MAX_INERTIA = 5.0F;

    /**
     * The accepted expansion range, in GUI pixels.
     *
     * <p>Zero is meaningful: an action can be told to open nothing. The upper bound is generous but finite, so a typo such as
     * {@code 1000000} cannot push the arms off the screen.</p>
     */
    public static final float MIN_EXPANSION = 0.0F;
    public static final float MAX_EXPANSION = 64.0F;

    public DynamicCrosshairConfig {
        crosshairType = normaliseType(crosshairType);
        dynamicTexture = texture(dynamicTexture, DynamicCrosshairDefaults.DYNAMIC_TEXTURE);
        staticTexture = texture(staticTexture, DynamicCrosshairDefaults.STATIC_TEXTURE);
        staticSize = Float.isFinite(staticSize)
                ? Math.max(MIN_STATIC_SIZE, Math.min(MAX_STATIC_SIZE, staticSize))
                : DynamicCrosshairDefaults.STATIC_SIZE;
        dynamicInertia = inertia(dynamicInertia, DynamicCrosshairDefaults.DYNAMIC_INERTIA);
        staticInertia = inertia(staticInertia, DynamicCrosshairDefaults.STATIC_INERTIA);
        cameraInertia = inertia(cameraInertia, DynamicCrosshairDefaults.CAMERA_INERTIA);
        // A non-finite global stays non-finite: it means "declared nothing", which the readers have already resolved.
        defaultExpansion = Float.isFinite(defaultExpansion) ? expansionValue(defaultExpansion,
                DynamicCrosshairDefaults.DEFAULT_EXPANSION) : Float.NaN;
        movementExpansion = expansionValue(movementExpansion, DynamicCrosshairDefaults.MOVEMENT_EXPANSION);
        sprintExpansion = expansionValue(sprintExpansion, DynamicCrosshairDefaults.SPRINT_EXPANSION);
        airborneExpansion = expansionValue(airborneExpansion, DynamicCrosshairDefaults.AIRBORNE_EXPANSION);
        firingExpansion = expansionValue(firingExpansion, DynamicCrosshairDefaults.FIRING_IMPULSE);
        maxFiringExpansion = expansionValue(maxFiringExpansion, DynamicCrosshairDefaults.MAX_FIRING_EXPANSION);
    }

    /**
     * The Java default configuration, taken from {@link DynamicCrosshairDefaults}: enabled, dynamic mode, the shipped
     * textures, the default static size, both inertias, no global expansion and the per-action Java defaults.
     *
     * @return the default configuration
     */
    public static DynamicCrosshairConfig defaults() {
        return new DynamicCrosshairConfig(DynamicCrosshairDefaults.ENABLED, DynamicCrosshairDefaults.CROSSHAIR_TYPE,
                DynamicCrosshairDefaults.DYNAMIC_TEXTURE, DynamicCrosshairDefaults.STATIC_SIZE,
                DynamicCrosshairDefaults.STATIC_TEXTURE, DynamicCrosshairDefaults.DYNAMIC_INERTIA,
                DynamicCrosshairDefaults.STATIC_INERTIA, DynamicCrosshairDefaults.CAMERA_INERTIA,
                (float) DynamicCrosshairDefaults.DEFAULT_EXPANSION,
                DynamicCrosshairDefaults.MOVEMENT_EXPANSION, DynamicCrosshairDefaults.SPRINT_EXPANSION,
                DynamicCrosshairDefaults.AIRBORNE_EXPANSION, DynamicCrosshairDefaults.FIRING_IMPULSE,
                DynamicCrosshairDefaults.MAX_FIRING_EXPANSION);
    }

    /** @return whether the weapon declared a usable global {@code default_expansion} */
    public boolean hasDefaultExpansion() {
        return Float.isFinite(this.defaultExpansion);
    }

    /** @return whether the dynamic mode is selected */
    public boolean isDynamic() {
        return CROSSHAIR_TYPE_DYNAMIC.equals(this.crosshairType);
    }

    /** @return whether the static-image mode is selected */
    public boolean isStaticImage() {
        return CROSSHAIR_TYPE_STATIC_IMAGE.equals(this.crosshairType);
    }

    /** @return the texture the selected mode draws */
    public String selectedTexture() {
        return isStaticImage() ? this.staticTexture : this.dynamicTexture;
    }

    /** @return the shipped texture of the selected mode, used when a pack's own texture cannot be loaded */
    public String defaultTexture() {
        return isStaticImage() ? DynamicCrosshairDefaults.STATIC_TEXTURE : DynamicCrosshairDefaults.DYNAMIC_TEXTURE;
    }

    /**
     * @return the drawn size in GUI pixels for the selected mode: the base size times the mode's multiplier
     */
    public float drawnSize() {
        float multiplier = isStaticImage() ? this.staticSize : DynamicCrosshairDefaults.DYNAMIC_SIZE;
        return DynamicCrosshairDefaults.BASE_PIXELS * multiplier;
    }

    /**
     * Reads one {@code dynamic_crosshair} entry. Its properties sit beside {@code feature_type}, like the other inline
     * advanced features.
     *
     * <p>Both textures and both sizes are validated when they are present, so a malformed value is never accepted silently,
     * but only the selected mode's values are used for drawing.</p>
     *
     * @param entry        the advanced-feature object
     * @param entryPointer the JSON pointer of the entry, used for diagnostics
     * @param warning      sink for a rejected value; it receives the path and the message
     * @return the configuration, never {@code null}
     */
    public static DynamicCrosshairConfig fromJson(JsonObject entry, String entryPointer,
                                                  BiConsumer<String, String> warning) {
        DynamicCrosshairConfig defaults = defaults();

        boolean enabled = defaults.enabled();
        JsonElement enabledElement = entry.get("enabled");
        if (enabledElement != null && !enabledElement.isJsonNull()) {
            if (JsonValues.isBoolean(enabledElement)) {
                enabled = enabledElement.getAsBoolean();
            } else {
                warning.accept(entryPointer + ".enabled", "Expected true or false but found "
                        + JsonValues.describeType(enabledElement) + "; the crosshair stays "
                        + (defaults.enabled() ? "enabled" : "disabled"));
            }
        }

        String crosshairType = defaults.crosshairType();
        JsonElement typeElement = entry.get("crosshair_type");
        if (typeElement != null && !typeElement.isJsonNull()) {
            if (!JsonValues.isString(typeElement)) {
                warning.accept(entryPointer + ".crosshair_type", "Expected a crosshair type but found "
                        + JsonValues.describeType(typeElement) + "; '" + defaults.crosshairType() + "' is used");
            } else {
                String candidate = typeElement.getAsString().trim().toLowerCase(Locale.ROOT);
                if (CROSSHAIR_TYPE_DYNAMIC.equals(candidate) || CROSSHAIR_TYPE_STATIC_IMAGE.equals(candidate)) {
                    crosshairType = candidate;
                } else {
                    warning.accept(entryPointer + ".crosshair_type", "Unknown crosshair type '" + candidate
                            + "'; expected '" + CROSSHAIR_TYPE_DYNAMIC + "' or '" + CROSSHAIR_TYPE_STATIC_IMAGE
                            + "', so '" + defaults.crosshairType() + "' is used");
                }
            }
        }

        String dynamicTexture = readTexture(entry, "dynamic_crosshair_texture", entryPointer,
                defaults.dynamicTexture(), warning);
        String staticTexture = readTexture(entry, "static_crosshair_texture", entryPointer,
                defaults.staticTexture(), warning);
        float staticSize = bounded(entry, "static_crosshair_size", entryPointer, defaults.staticSize(),
                MIN_STATIC_SIZE, MAX_STATIC_SIZE, warning);
        float dynamicInertia = inertia(entry, "dynamic_crosshair_inertia", entryPointer, defaults.dynamicInertia(),
                warning);
        float staticInertia = inertia(entry, "static_crosshair_inertia", entryPointer, defaults.staticInertia(), warning);
        float cameraInertia = inertia(entry, "camera_inertia", entryPointer, defaults.cameraInertia(), warning);
        float defaultExpansion = optionalExpansion(entry, "default_expansion", entryPointer, warning);
        float movementExpansion = expansion(entry, "movement_expansion", defaultExpansion, entryPointer,
                defaults.movementExpansion(), warning);
        float sprintExpansion = expansion(entry, "sprint_expansion", defaultExpansion, entryPointer,
                defaults.sprintExpansion(), warning);
        float airborneExpansion = expansion(entry, "airborne_expansion", defaultExpansion, entryPointer,
                defaults.airborneExpansion(), warning);
        float firingExpansion = expansion(entry, "firing_expansion", defaultExpansion, entryPointer,
                defaults.firingExpansion(), warning);
        // The cap is independent: passing a non-finite global makes it ignore default_expansion entirely.
        float maxFiringExpansion = expansion(entry, "max_firing_expansion", Float.NaN, entryPointer,
                defaults.maxFiringExpansion(), warning);
        return new DynamicCrosshairConfig(enabled, crosshairType, dynamicTexture, staticSize, staticTexture,
                dynamicInertia, staticInertia, cameraInertia, defaultExpansion, movementExpansion, sprintExpansion,
                airborneExpansion, firingExpansion, maxFiringExpansion);
    }

    /**
     * Reads one optional texture identifier.
     *
     * <p>Only the identifier's syntax is validated here: whether the texture exists is a client question, asked when the
     * crosshair is drawn, because a resource pack can supply it after the pack was parsed.</p>
     *
     * @param entry    the advanced-feature object
     * @param key      the property name
     * @param pointer  the JSON pointer of the entry
     * @param fallback the documented default
     * @param warning  the diagnostic sink
     * @return the texture identifier to use
     */
    private static String readTexture(JsonObject entry, String key, String pointer, String fallback,
                                      BiConsumer<String, String> warning) {
        JsonElement element = entry.get(key);
        if (element == null || element.isJsonNull()) {
            return fallback;
        }
        if (!JsonValues.isString(element) || element.getAsString().isBlank()) {
            warning.accept(pointer + "." + key, "Expected a texture identifier but found "
                    + JsonValues.describeType(element) + "; the built-in crosshair is used");
            return fallback;
        }
        String candidate = element.getAsString().trim();
        if (!ResourceId.tryParse(candidate).isValid()) {
            warning.accept(pointer + "." + key, "'" + candidate
                    + "' is not a texture identifier; the built-in crosshair is used");
            return fallback;
        }
        return candidate;
    }

    /**
     * Reads one optional bounded number: any finite value inside the range, otherwise the documented default with one
     * diagnostic at the property's path.
     *
     * @param entry    the advanced-feature object
     * @param key      the property name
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
                    + JsonValues.describeType(element) + "; " + fallback + " is used");
            return fallback;
        }
        return value.floatValue();
    }

    /**
     * Reads one optional inertia, bounded to {@link #MIN_INERTIA}..{@link #MAX_INERTIA}.
     *
     * @param entry    the advanced-feature object
     * @param key      the property name
     * @param pointer  the JSON pointer of the entry
     * @param fallback the documented default
     * @param warning  the diagnostic sink
     * @return the inertia to use
     */
    private static float inertia(JsonObject entry, String key, String pointer, float fallback,
                                 BiConsumer<String, String> warning) {
        JsonElement element = entry.get(key);
        if (element == null || element.isJsonNull()) {
            return fallback;
        }
        Double value = JsonValues.asDouble(element);
        if (value == null || !Double.isFinite(value) || value < MIN_INERTIA || value > MAX_INERTIA) {
            warning.accept(pointer + "." + key, "Expected an inertia from " + MIN_INERTIA + " to " + MAX_INERTIA
                    + " (0 responds fastest, " + MAX_INERTIA + " is the heaviest) but found "
                    + JsonValues.describeType(element) + "; " + fallback + " is used");
            return fallback;
        }
        return value.floatValue();
    }

    /**
     * Reads the optional global {@code default_expansion}.
     *
     * <p>The property is the second level of the expansion hierarchy, so "not declared" and "declared but unusable" are both
     * reported as "no global fallback": a malformed value must not silently replace the per-action Java defaults with a number
     * the weapon did not ask for.</p>
     *
     * @param entry   the advanced-feature object
     * @param key     the property name
     * @param pointer the JSON pointer of the entry
     * @param warning the diagnostic sink
     * @return the declared value, or {@link Float#NaN} when there is none
     */
    private static float optionalExpansion(JsonObject entry, String key, String pointer,
                                           BiConsumer<String, String> warning) {
        JsonElement element = entry.get(key);
        if (element == null || element.isJsonNull()) {
            return Float.NaN;
        }
        Double value = JsonValues.asDouble(element);
        if (value == null || !Double.isFinite(value) || value < MIN_EXPANSION || value > MAX_EXPANSION) {
            warning.accept(pointer + "." + key, "Expected a number from " + MIN_EXPANSION + " to " + MAX_EXPANSION
                    + " but found " + JsonValues.describeType(element)
                    + "; each action falls back to its own Java default");
            return Float.NaN;
        }
        return value.floatValue();
    }

    /**
     * Reads one expansion, applying the hierarchy: the declared value, else the declared global, else the Java default.
     *
     * @param entry          the advanced-feature object
     * @param key            the property name
     * @param declaredGlobal the accepted {@code default_expansion}, or a non-finite value when there is none
     * @param pointer        the JSON pointer of the entry
     * @param fallback       the Java default of this action
     * @param warning        the diagnostic sink
     * @return the resolved expansion, in GUI pixels
     */
    private static float expansion(JsonObject entry, String key, float declaredGlobal, String pointer, float fallback,
                                   BiConsumer<String, String> warning) {
        boolean inherits = Float.isFinite(declaredGlobal);
        float resolved = inherits ? declaredGlobal : fallback;
        JsonElement element = entry.get(key);
        if (element == null || element.isJsonNull()) {
            return resolved;
        }
        Double value = JsonValues.asDouble(element);
        if (value == null || !Double.isFinite(value) || value < MIN_EXPANSION || value > MAX_EXPANSION) {
            warning.accept(pointer + "." + key, "Expected a number from " + MIN_EXPANSION + " to " + MAX_EXPANSION
                    + " but found " + JsonValues.describeType(element) + "; "
                    + (inherits ? "the declared default_expansion (" + resolved + ") is used"
                    : "the Java default " + resolved + " is used"));
            return resolved;
        }
        return value.floatValue();
    }

    /**
     * @param value    the declared inertia
     * @param fallback the documented default
     * @return the inertia, clamped to the accepted range
     */
    private static float inertia(float value, float fallback) {
        return Float.isFinite(value) ? Math.max(MIN_INERTIA, Math.min(MAX_INERTIA, value)) : fallback;
    }

    /**
     * @param value    the declared expansion
     * @param fallback the documented default, which may itself be {@link Double#NaN}
     * @return the expansion, clamped to the accepted range, or {@code NaN} when there is neither a value nor a fallback
     */
    private static float expansionValue(float value, double fallback) {
        if (Float.isFinite(value)) {
            return Math.max(MIN_EXPANSION, Math.min(MAX_EXPANSION, value));
        }
        return Double.isFinite(fallback) ? (float) fallback : Float.NaN;
    }

    /**
     * @param type the declared crosshair type, may be {@code null}
     * @return the normalised type, or the Java default when nothing usable was declared
     */
    private static String normaliseType(String type) {
        String candidate = type == null ? "" : type.trim().toLowerCase(Locale.ROOT);
        if (CROSSHAIR_TYPE_DYNAMIC.equals(candidate) || CROSSHAIR_TYPE_STATIC_IMAGE.equals(candidate)) {
            return candidate;
        }
        return DynamicCrosshairDefaults.CROSSHAIR_TYPE;
    }

    /**
     * @param texture  the declared texture, may be {@code null} or blank
     * @param fallback the documented default for that property
     * @return the texture to use
     */
    private static String texture(String texture, String fallback) {
        return texture == null || texture.isBlank() ? fallback : texture.trim();
    }
}
