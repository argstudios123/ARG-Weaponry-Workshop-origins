package com.arg_studios.arg_weaponry.weapon;

import com.arg_studios.arg_weaponry.core.PackDiagnostic;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.dynamiccrosshair.DynamicCrosshairConfig;
import com.arg_studios.arg_weaponry.weapon.dynamiccrosshair.DynamicCrosshairDefaults;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The {@code dynamic_crosshair} advanced feature as the weapon parser reads it. */
class DynamicCrosshairParserTest {

    @Test
    void anAbsentFeatureKeepsTheJavaDefaults() throws Exception {
        ValidationReport report = new ValidationReport();
        JsonObject root = parse("{ \"name\": \"arg_pack:test\" }");

        DynamicCrosshairConfig config = parser(report).readDynamicCrosshair(root);

        assertEquals(DynamicCrosshairConfig.defaults(), config);
        assertTrue(report.diagnostics().isEmpty(), report.diagnostics().toString());
    }

    @Test
    void theEntryIsReadFromTheAdvancedFeaturesArray() throws Exception {
        ValidationReport report = new ValidationReport();
        JsonObject root = parse("""
                {
                  "advanced_features": [
                    { "feature_type": "bullet_trails", "enabled": false },
                    { "feature_type": "dynamic_crosshair", "crosshair_type": "static_image",
                      "static_crosshair_size": 4,
                      "static_crosshair_texture": "arg_pack:textures/gui/crosshairs/ring.png" },
                    { "feature_type": "fluid_impacts", "enabled": false }
                  ]
                }
                """);

        DynamicCrosshairConfig config = parser(report).readDynamicCrosshair(root);

        assertTrue(config.isStaticImage());
        assertEquals(4.0F, config.staticSize(), 1.0E-6F);
        assertEquals("arg_pack:textures/gui/crosshairs/ring.png", config.selectedTexture());
        assertTrue(report.diagnostics().isEmpty(), report.diagnostics().toString());
    }

    @Test
    void aSecondFeatureEntryIsIgnoredAndReported() throws Exception {
        ValidationReport report = new ValidationReport();
        JsonObject root = parse("""
                {
                  "advanced_features": [
                    { "feature_type": "dynamic_crosshair",
                      "dynamic_crosshair_texture": "arg_pack:textures/gui/crosshairs/first.png" },
                    { "feature_type": "dynamic_crosshair",
                      "dynamic_crosshair_texture": "arg_pack:textures/gui/crosshairs/second.png" }
                  ]
                }
                """);

        DynamicCrosshairConfig config = parser(report).readDynamicCrosshair(root);

        assertEquals("arg_pack:textures/gui/crosshairs/first.png", config.selectedTexture());
        assertEquals(1, report.diagnostics().size());
    }

    @Test
    void anUnknownPropertyIsReported() throws Exception {
        ValidationReport report = new ValidationReport();
        JsonObject root = parse("""
                { "advanced_features": [ { "feature_type": "dynamic_crosshair", "recoil_expansion": 2 } ] }
                """);

        parser(report).readDynamicCrosshair(root);

        assertEquals(1, report.diagnostics().size(),
                "the unknown key must be reported once, by the crosshair reader only");
    }

    @Test
    void aDocumentWithoutAnAdvancedFeaturesArrayKeepsTheDefaults() throws Exception {
        ValidationReport report = new ValidationReport();
        JsonObject root = parse("{ \"advanced_features\": 5 }");

        DynamicCrosshairConfig config = parser(report).readDynamicCrosshair(root);

        assertEquals(DynamicCrosshairConfig.defaults(), config);
        assertFalse(report.diagnostics().isEmpty());
    }

    @Test
    void theDefaultsAreTheDocumentedShippedAssets() {
        DynamicCrosshairConfig defaults = DynamicCrosshairConfig.defaults();

        assertTrue(defaults.enabled());
        assertEquals(DynamicCrosshairDefaults.CROSSHAIR_TYPE, defaults.crosshairType());
        assertEquals("arg_weaponry:textures/gui/crosshairs/dynamic_crosshair.png", defaults.dynamicTexture());
        assertEquals("arg_weaponry:textures/gui/crosshairs/static_crosshair.png", defaults.staticTexture());
        assertEquals(DynamicCrosshairDefaults.STATIC_SIZE, defaults.staticSize(), 1.0E-6F);
    }

    @Test
    void theShippedWeaponCrosshairBlockParsesWithWhateverItAuthors() throws Exception {
        ValidationReport report = new ValidationReport();
        JsonObject root = JsoncReader.parse(Files.readString(shippedDefinition(), StandardCharsets.UTF_8))
                .getAsJsonObject();
        JsonObject entry = firstCrosshairEntry(root);

        DynamicCrosshairConfig config = parser(report).readDynamicCrosshair(root);

        assertTrue(config.enabled());
        assertTrue(config.isDynamic());
        assertEquals(0, report.count(PackDiagnostic.Severity.WARNING), report.diagnostics().toString());
        assertTrue(report.diagnostics().stream()
                        .noneMatch(diagnostic -> diagnostic.message().contains("Unknown property")),
                "every property of the shipped block must be part of the schema: " + report.diagnostics());

        // The values the block authors must be the values the renderer will see, and the rest the Java defaults.
        assertEquals(authored(entry, "camera_inertia", DynamicCrosshairDefaults.CAMERA_INERTIA),
                config.cameraInertia(), 1.0E-6F);
        assertEquals(authored(entry, "dynamic_crosshair_inertia", DynamicCrosshairDefaults.DYNAMIC_INERTIA),
                config.dynamicInertia(), 1.0E-6F);
        assertTrue(config.movementExpansion() >= DynamicCrosshairConfig.MIN_EXPANSION
                && config.movementExpansion() <= DynamicCrosshairConfig.MAX_EXPANSION);
        assertTrue(config.maxFiringExpansion() >= DynamicCrosshairConfig.MIN_EXPANSION
                && config.maxFiringExpansion() <= DynamicCrosshairConfig.MAX_EXPANSION);
        assertTrue(config.cameraInertia() >= DynamicCrosshairConfig.MIN_INERTIA
                && config.cameraInertia() <= DynamicCrosshairConfig.MAX_INERTIA);
    }

    /** @return the value the block authors for a property, or the Java default when it does not mention it */
    private static float authored(JsonObject entry, String key, float fallback) {
        JsonElement element = entry.get(key);
        return element == null || element.isJsonNull() ? fallback : element.getAsFloat();
    }

    /** @return the first {@code dynamic_crosshair} entry of a decoded weapon document */
    private static JsonObject firstCrosshairEntry(JsonObject root) {
        for (JsonElement element : root.getAsJsonArray("advanced_features")) {
            if (element.isJsonObject()) {
                JsonObject candidate = element.getAsJsonObject();
                JsonElement type = candidate.get("feature_type");
                if (type != null && DynamicCrosshairConfig.FEATURE_TYPE.equals(type.getAsString().trim())) {
                    return candidate;
                }
            }
        }
        throw new AssertionError("the shipped definition must declare the dynamic_crosshair feature");
    }

    @Test
    void aCrosshairEntryAnActionValueOverridesItsGlobalFallbackThroughTheParser() throws Exception {
        ValidationReport report = new ValidationReport();
        JsonObject root = parse("""
                {
                  "advanced_features": [
                    { "feature_type": "dynamic_crosshair", "default_expansion": 6,
                      "movement_expansion": 2.5, "max_firing_expansion": 3 }
                  ]
                }
                """);

        DynamicCrosshairConfig config = parser(report).readDynamicCrosshair(root);

        assertEquals(2.5F, config.movementExpansion(), 1.0E-6F);
        assertEquals(6.0F, config.sprintExpansion(), 1.0E-6F);
        assertEquals(3.0F, config.maxFiringExpansion(), 1.0E-6F, "the cap never inherits the global value");
        assertTrue(report.diagnostics().isEmpty(), report.diagnostics().toString());
    }

    /** @return the shipped assault rifle that declares the feature, wherever the test classpath exposes it */
    private static Path shippedDefinition() throws Exception {
        String relative = "assets/arg_weaponry/weapon_packs/arg_default_pack/assets/arg_pack/weapons_registry"
                + "/weapons/assault_rifles/ak74m.json";
        URL url = DynamicCrosshairParserTest.class.getClassLoader().getResource(relative);
        if (url != null && "file".equals(url.getProtocol())) {
            return Path.of(url.toURI());
        }
        Path fallback = Path.of("src/main/resources").resolve(relative);
        assertTrue(Files.exists(fallback), "the shipped definition must be reachable from the test");
        return fallback;
    }

    private static JsonObject parse(String json) throws Exception {
        return JsoncReader.parse(json).getAsJsonObject();
    }

    private static WeaponDefinitionParser parser(ValidationReport report) {
        return new WeaponDefinitionParser("arg_pack", "weapons/test.json",
                new ResourceId("arg_pack", "weapons/test"), report);
    }
}
