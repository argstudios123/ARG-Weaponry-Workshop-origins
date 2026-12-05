package com.arg_studios.arg_weaponry.weapon.effects;

import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsonValues;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Parses the three environmental-effects documents.
 *
 * <p>Parsing is defensive and never throws: a wrongly typed property falls back to its documented default and produces
 * one diagnostic naming the exact JSON path. Unknown properties are ignored so a newer document still loads, exactly like
 * the global configuration. The established schema is never changed: the recognised keys are the documented ones, and the
 * optional {@code lifetime}, {@code gravity}, {@code friction} and {@code animation} keys are additive (a document that
 * omits them keeps the historical behaviour).</p>
 */
public final class EffectDefinitionParser {

    /** The default count for a recipe that is present but omits {@code count}. */
    private static final int DEFAULT_COUNT = 1;

    private EffectDefinitionParser() {
    }

    /**
     * Parses a {@code default_effects.json} (or {@code block_impact_effects.json}) document.
     *
     * @param packId the owning pack, for diagnostics
     * @param source the file path inside the pack, for diagnostics
     * @param root   the document
     * @param report the report to collect diagnostics in
     * @return the parsed block-impact document, never {@code null}
     */
    public static EnvironmentalEffectsData.DefaultEffects parseDefault(String packId, String source, JsonObject root,
                                                                        ValidationReport report) {
        if (root == null) {
            return EnvironmentalEffectsData.DefaultEffects.disabled();
        }
        boolean documentEnabled = flag(root, "enabled", true, "$.enabled", packId, source, report);

        JsonObject defaults = object(root, "default", "$.default", packId, source, report);
        boolean defaultEnabled = defaults != null
                && flag(defaults, "enabled", true, "$.default.enabled", packId, source, report);
        JsonObject particles = defaults == null ? null
                : object(defaults, "particles", "$.default.particles", packId, source, report);

        ParticleSpec debris = specOrNone(particles, "block_debris", "$.default.particles.block_debris",
                packId, source, report);
        ParticleSpec impact = specOrNone(particles, "impact", "$.default.particles.impact",
                packId, source, report);
        boolean gate = documentEnabled && defaultEnabled;
        debris = debris.withEnabled(debris.enabled() && gate);
        impact = impact.withEnabled(impact.enabled() && gate);

        Map<String, ParticleSpecOverride> surfaces = surfaceOverlays(root, packId, source, report);
        Map<String, ParticleSpecOverride> blocks = overlays(root, "block_overrides", "$.block_overrides",
                packId, source, report);
        Map<String, ParticleSpecOverride> tags = overlays(root, "tag_overrides", "$.tag_overrides",
                packId, source, report);

        return new EnvironmentalEffectsData.DefaultEffects(documentEnabled,
                new ImpactEffectSet(debris, impact, surfaces, blocks, tags));
    }

    /**
     * Parses a {@code water_effects.json} document.
     *
     * @param packId the owning pack, for diagnostics
     * @param source the file path inside the pack, for diagnostics
     * @param root   the document
     * @param report the report to collect diagnostics in
     * @return the parsed water document, never {@code null}
     */
    public static WaterEffects parseWater(String packId, String source, JsonObject root, ValidationReport report) {
        if (root == null) {
            return WaterEffects.defaults();
        }
        boolean documentEnabled = flag(root, "enabled", true, "$.enabled", packId, source, report);

        JsonObject surface = object(root, "surface_impact", "$.surface_impact", packId, source, report);
        boolean surfaceEnabled = surface != null
                && flag(surface, "enabled", true, "$.surface_impact.enabled", packId, source, report);
        ParticleSpec foam = specOrNone(surface, "foam", "$.surface_impact.foam", packId, source, report);
        ParticleSpec splash = specOrNone(surface, "splash", "$.surface_impact.splash", packId, source, report);
        ParticleSpec droplets = specOrNone(surface, "droplets", "$.surface_impact.droplets", packId, source, report);
        boolean surfaceGate = documentEnabled && surfaceEnabled;
        foam = foam.withEnabled(foam.enabled() && surfaceGate);
        splash = splash.withEnabled(splash.enabled() && surfaceGate);
        droplets = droplets.withEnabled(droplets.enabled() && surfaceGate);

        JsonObject trail = object(root, "underwater_trail", "$.underwater_trail", packId, source, report);
        boolean trailEnabled = trail != null
                && flag(trail, "enabled", true, "$.underwater_trail.enabled", packId, source, report);
        JsonObject bubbleObject = trail == null ? null
                : object(trail, "bubble", "$.underwater_trail.bubble", packId, source, report);
        ParticleSpec bubble = specOrNone(trail, "bubble", "$.underwater_trail.bubble", packId, source, report);
        bubble = bubble.withEnabled(bubble.enabled() && trailEnabled && documentEnabled);
        JsonObject limits = trail == null ? null
                : object(trail, "limits", "$.underwater_trail.limits", packId, source, report);
        int maxParticles = integer(limits, "max_particles_per_shot",
                WaterEffects.DEFAULT_MAX_PARTICLES_PER_SHOT, "$.underwater_trail.limits.max_particles_per_shot",
                packId, source, report);
        double maxLength = decimal(limits, "max_trail_length", WaterEffects.DEFAULT_MAX_TRAIL_LENGTH,
                "$.underwater_trail.limits.max_trail_length", packId, source, report);
        // spawn_interval is a distance in blocks, never a tick interval. It sits on the bubble recipe, as documented.
        double interval = decimal(bubbleObject, "spawn_interval", WaterEffects.DEFAULT_SPAWN_INTERVAL,
                "$.underwater_trail.bubble.spawn_interval", packId, source, report);

        return new WaterEffects(documentEnabled,
                new WaterEffects.SurfaceImpact(surfaceGate, foam, splash, droplets),
                new WaterEffects.UnderwaterTrail(trailEnabled && documentEnabled, bubble, maxParticles, maxLength,
                        interval));
    }

    /**
     * Parses a {@code lava_effects.json} document.
     *
     * @param packId the owning pack, for diagnostics
     * @param source the file path inside the pack, for diagnostics
     * @param root   the document
     * @param report the report to collect diagnostics in
     * @return the parsed lava document, never {@code null}
     */
    public static LavaEffects parseLava(String packId, String source, JsonObject root, ValidationReport report) {
        if (root == null) {
            return LavaEffects.defaults();
        }
        boolean documentEnabled = flag(root, "enabled", true, "$.enabled", packId, source, report);
        JsonObject surface = object(root, "surface_impact", "$.surface_impact", packId, source, report);
        boolean surfaceEnabled = surface != null
                && flag(surface, "enabled", true, "$.surface_impact.enabled", packId, source, report);
        boolean gate = documentEnabled && surfaceEnabled;
        ParticleSpec foam = specOrNone(surface, "foam", "$.surface_impact.foam", packId, source, report);
        ParticleSpec splash = specOrNone(surface, "splash", "$.surface_impact.splash", packId, source, report);
        ParticleSpec droplets = specOrNone(surface, "droplets", "$.surface_impact.droplets", packId, source, report);
        ParticleSpec smoke = specOrNone(surface, "smoke", "$.surface_impact.smoke", packId, source, report);
        foam = foam.withEnabled(foam.enabled() && gate);
        splash = splash.withEnabled(splash.enabled() && gate);
        droplets = droplets.withEnabled(droplets.enabled() && gate);
        smoke = smoke.withEnabled(smoke.enabled() && gate);
        return new LavaEffects(documentEnabled, new LavaEffects.SurfaceImpact(gate, foam, splash, droplets, smoke));
    }

    // --- typed property readers ---

    private static JsonObject object(JsonObject parent, String key, String path, String packId, String source,
                                     ValidationReport report) {
        if (parent == null) {
            return null;
        }
        JsonElement value = parent.get(key);
        if (value == null || value.isJsonNull()) {
            return null;
        }
        if (!value.isJsonObject()) {
            report.warning(packId, source, path, "Expected an object but found " + JsonValues.describeType(value)
                    + "; the property is ignored");
            return null;
        }
        return value.getAsJsonObject();
    }

    private static boolean flag(JsonObject parent, String key, boolean fallback, String path, String packId,
                                String source, ValidationReport report) {
        if (parent == null) {
            return fallback;
        }
        JsonElement value = parent.get(key);
        if (value == null || value.isJsonNull()) {
            return fallback;
        }
        if (!JsonValues.isBoolean(value)) {
            report.warning(packId, source, path, "'" + key + "' must be true or false, but the document declares "
                    + JsonValues.describeType(value) + "; the default (" + fallback + ") is used");
            return fallback;
        }
        return value.getAsBoolean();
    }

    /**
     * Reads a particle identifier, validating that it is a namespaced resource id.
     *
     * <p>An invalid id is reported and dropped instead of reaching the client, where it could only produce a diagnostic
     * per spawn attempt. The namespace is never restricted here: a gunpack is expected to name particles in its own
     * namespace.</p>
     */
    private static String particle(JsonObject parent, String key, String fallback, String path, String packId,
                                   String source, ValidationReport report) {
        if (parent == null) {
            return fallback;
        }
        JsonElement value = parent.get(key);
        if (value == null || value.isJsonNull()) {
            return fallback;
        }
        if (!JsonValues.isString(value)) {
            report.warning(packId, source, path, "'" + key + "' must be a particle identifier string, but the document "
                    + "declares " + JsonValues.describeType(value) + "; the default is used");
            return fallback;
        }
        String raw = value.getAsString();
        ResourceId.Result parsed = ResourceId.tryParse(raw);
        if (!parsed.isValid()) {
            report.warning(packId, source, path, "'" + raw + "' is not a particle identifier: " + parsed.error()
                    + ". The default is used");
            return fallback;
        }
        return raw;
    }

    private static int integer(JsonObject parent, String key, int fallback, String path, String packId,
                               String source, ValidationReport report) {
        if (parent == null) {
            return fallback;
        }
        JsonElement value = parent.get(key);
        if (value == null || value.isJsonNull()) {
            return fallback;
        }
        Integer parsed = JsonValues.asInt(value);
        if (parsed == null) {
            report.warning(packId, source, path, "'" + key + "' must be a whole number, but the document declares "
                    + JsonValues.describeType(value) + "; the default (" + fallback + ") is used");
            return fallback;
        }
        return parsed;
    }

    private static double decimal(JsonObject parent, String key, double fallback, String path, String packId,
                                  String source, ValidationReport report) {
        if (parent == null) {
            return fallback;
        }
        JsonElement value = parent.get(key);
        if (value == null || value.isJsonNull()) {
            return fallback;
        }
        Double parsed = JsonValues.asDouble(value);
        if (parsed == null || !Double.isFinite(parsed)) {
            report.warning(packId, source, path, "'" + key + "' must be a number, but the document declares "
                    + JsonValues.describeType(value) + "; the default (" + fallback + ") is used");
            return fallback;
        }
        return parsed;
    }

    // --- recipes and overrides ---

    /**
     * Reads a nested recipe, or {@link ParticleSpec#NONE} when the object or the key is absent.
     *
     * <p>An absent recipe means "this document does not spawn this effect", which is different from a recipe that names no
     * particle. Both end up unusable, so no caller needs to distinguish them.</p>
     */
    private static ParticleSpec specOrNone(JsonObject parent, String key, String path, String packId, String source,
                                           ValidationReport report) {
        JsonObject object = object(parent, key, path, packId, source, report);
        if (object == null) {
            return ParticleSpec.NONE.withEnabled(false);
        }
        return spec(object, path, packId, source, report);
    }

    private static ParticleSpec spec(JsonObject object, String path, String packId, String source,
                                     ValidationReport report) {
        boolean enabled = flag(object, "enabled", true, path + ".enabled", packId, source, report);
        String particleId = particle(object, "particle", null, path + ".particle", packId, source, report);
        int count = integer(object, "count", DEFAULT_COUNT, path + ".count", packId, source, report);
        double spread = decimal(object, "spread", ParticleSpec.DEFAULT_SPREAD, path + ".spread", packId, source, report);
        double velocity = decimal(object, "velocity", ParticleSpec.DEFAULT_VELOCITY, path + ".velocity",
                packId, source, report);
        double scale = decimal(object, "scale", ParticleSpec.DEFAULT_SCALE, path + ".scale", packId, source, report);
        int lifetime = integer(object, "lifetime", 0, path + ".lifetime", packId, source, report);
        double gravity = decimal(object, "gravity", ParticleSpec.DEFAULT_GRAVITY, path + ".gravity",
                packId, source, report);
        double friction = decimal(object, "friction", ParticleSpec.DEFAULT_FRICTION, path + ".friction",
                packId, source, report);
        ParticleSpec.Animation animation = animation(object, "animation", ParticleSpec.Animation.AGE,
                path + ".animation", packId, source, report);
        return new ParticleSpec(enabled, particleId, count, spread, velocity, scale, lifetime, gravity, friction,
                animation);
    }

    private static ParticleSpecOverride overlay(JsonObject object, String path, String packId, String source,
                                                ValidationReport report) {
        Boolean enabled = booleanOrNull(object, "enabled", path + ".enabled", packId, source, report);
        String particleId = particle(object, "particle", null, path + ".particle", packId, source, report);
        Integer count = integerOrNull(object, "count", path + ".count", packId, source, report);
        Double spread = decimalOrNull(object, "spread", path + ".spread", packId, source, report);
        Double velocity = decimalOrNull(object, "velocity", path + ".velocity", packId, source, report);
        Double scale = decimalOrNull(object, "scale", path + ".scale", packId, source, report);
        Integer lifetime = integerOrNull(object, "lifetime", path + ".lifetime", packId, source, report);
        Double gravity = decimalOrNull(object, "gravity", path + ".gravity", packId, source, report);
        Double friction = decimalOrNull(object, "friction", path + ".friction", packId, source, report);
        ParticleSpec.Animation animation = animationOrNull(object, "animation", path + ".animation",
                packId, source, report);
        return new ParticleSpecOverride(enabled, particleId, count, spread, velocity, scale, lifetime, gravity,
                friction, animation);
    }

    private static Boolean booleanOrNull(JsonObject object, String key, String path, String packId, String source,
                                         ValidationReport report) {
        JsonElement value = object.get(key);
        if (value == null || value.isJsonNull()) {
            return null;
        }
        if (!JsonValues.isBoolean(value)) {
            report.warning(packId, source, path, "'" + key + "' must be true or false, but the document declares "
                    + JsonValues.describeType(value) + "; the property is ignored");
            return null;
        }
        return value.getAsBoolean();
    }

    private static Integer integerOrNull(JsonObject object, String key, String path, String packId, String source,
                                         ValidationReport report) {
        JsonElement value = object.get(key);
        if (value == null || value.isJsonNull()) {
            return null;
        }
        Integer parsed = JsonValues.asInt(value);
        if (parsed == null) {
            report.warning(packId, source, path, "'" + key + "' must be a whole number, but the document declares "
                    + JsonValues.describeType(value) + "; the property is ignored");
        }
        return parsed;
    }

    private static Double decimalOrNull(JsonObject object, String key, String path, String packId, String source,
                                        ValidationReport report) {
        JsonElement value = object.get(key);
        if (value == null || value.isJsonNull()) {
            return null;
        }
        Double parsed = JsonValues.asDouble(value);
        if (parsed == null || !Double.isFinite(parsed)) {
            report.warning(packId, source, path, "'" + key + "' must be a number, but the document declares "
                    + JsonValues.describeType(value) + "; the property is ignored");
            return null;
        }
        return parsed;
    }

    private static ParticleSpec.Animation animation(JsonObject object, String key,
                                                     ParticleSpec.Animation fallback, String path, String packId,
                                                     String source, ValidationReport report) {
        ParticleSpec.Animation parsed = animationOrNull(object, key, path, packId, source, report);
        return parsed == null ? fallback : parsed;
    }

    private static ParticleSpec.Animation animationOrNull(JsonObject object, String key, String path, String packId,
                                                           String source, ValidationReport report) {
        JsonElement value = object.get(key);
        if (value == null || value.isJsonNull()) {
            return null;
        }
        if (!JsonValues.isString(value)) {
            report.warning(packId, source, path, "'" + key + "' must be a string, but the document declares "
                    + JsonValues.describeType(value) + "; the property is ignored");
            return null;
        }
        ParticleSpec.Animation parsed = ParticleSpec.Animation.fromJson(value.getAsString());
        if (parsed == null) {
            report.warning(packId, source, path, "Unknown animation mode '" + value.getAsString()
                    + "'; expected age, random or first. The property is ignored");
        }
        return parsed;
    }

    // --- override maps ---

    /**
     * Reads one override map ({@code block_overrides} or {@code tag_overrides}).
     *
     * <p>The insertion order of the JSON object is preserved, which is what makes "the first matching tag wins"
     * deterministic. Every key must be a valid {@code namespace:path} identifier; an invalid key is reported and skipped
     * rather than being handed to the game, where it could only fail later.</p>
     */
    private static Map<String, ParticleSpecOverride> overlays(JsonObject root, String key, String path,
                                                              String packId, String source, ValidationReport report) {
        JsonObject parent = object(root, key, path, packId, source, report);
        if (parent == null) {
            return Map.of();
        }
        Map<String, ParticleSpecOverride> overrides = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : parent.entrySet()) {
            String id = entry.getKey();
            String entryPath = path + "." + id;
            ResourceId.Result parsed = ResourceId.tryParse(id);
            if (!parsed.isValid()) {
                report.warning(packId, source, entryPath, "'" + id + "' is not a valid identifier: " + parsed.error()
                        + ". The override is ignored");
                continue;
            }
            if (!entry.getValue().isJsonObject()) {
                report.warning(packId, source, entryPath, "Expected an object but found "
                        + JsonValues.describeType(entry.getValue()) + "; the override is ignored");
                continue;
            }
            overrides.put(id, overlay(entry.getValue().getAsJsonObject(), entryPath, packId, source, report));
        }
        return overrides;
    }

    /**
     * Reads {@code surface_overrides}.
     *
     * <p>Only the four documented material families are accepted. A creator cannot invent a category, because the same
     * document would then behave differently depending on which generator produced the block.
     */
    private static Map<String, ParticleSpecOverride> surfaceOverlays(JsonObject root, String packId, String source,
                                                                     ValidationReport report) {
        String path = "$.surface_overrides";
        JsonObject parent = object(root, "surface_overrides", path, packId, source, report);
        if (parent == null) {
            return Map.of();
        }
        Map<String, ParticleSpecOverride> overrides = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : parent.entrySet()) {
            String key = entry.getKey();
            String entryPath = path + "." + key;
            if (SurfaceCategory.fromJson(key) == null) {
                report.warning(packId, source, entryPath, "Unknown surface category '" + key
                        + "'; expected stone, wood, metal or glass. The override is ignored");
                continue;
            }
            if (!entry.getValue().isJsonObject()) {
                report.warning(packId, source, entryPath, "Expected an object but found "
                        + JsonValues.describeType(entry.getValue()) + "; the override is ignored");
                continue;
            }
            overrides.put(key, overlay(entry.getValue().getAsJsonObject(), entryPath, packId, source, report));
        }
        return overrides;
    }
}





