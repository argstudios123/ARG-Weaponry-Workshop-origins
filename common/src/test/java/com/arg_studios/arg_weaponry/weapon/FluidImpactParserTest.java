package com.arg_studios.arg_weaponry.weapon;

import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.fluidimpacts.FluidImpactConfig;
import com.arg_studios.arg_weaponry.weapon.fluidimpacts.FluidImpactDefaults;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The {@code fluid_impacts} advanced feature as the weapon parser reads it. */
class FluidImpactParserTest {

    @Test
    void anAbsentFeatureKeepsTheJavaDefaults() throws Exception {
        ValidationReport report = new ValidationReport();
        JsonObject root = parse("{ \"name\": \"arg_pack:test\" }");

        FluidImpactConfig config = parser(report).readFluidImpacts(root);

        assertEquals(FluidImpactConfig.defaults(), config);
        assertTrue(report.diagnostics().isEmpty(), report.diagnostics().toString());
    }

    @Test
    void theEntryIsReadFromTheAdvancedFeaturesArray() throws Exception {
        ValidationReport report = new ValidationReport();
        JsonObject root = parse("""
                {
                  "advanced_features": [
                    { "feature_type": "bullet_trails", "enabled": false },
                    { "feature_type": "fluid_impacts",
                      "fluids": { "examplemod:oil": { "sound": "examplemod:oil_splash", "pitch": 0.8 } } },
                    { "feature_type": "bullet_holes", "bullet_holes": { "enabled": false } }
                  ]
                }
                """);

        FluidImpactConfig config = parser(report).readFluidImpacts(root);

        assertFalse(config.fluids().isEmpty());
        assertEquals("examplemod:oil_splash", config.fluids().get("examplemod:oil").sound());
        assertEquals(0.8F, config.fluids().get("examplemod:oil").pitch(), 1.0E-6F);
        assertTrue(config.tags().isEmpty());
        assertTrue(report.diagnostics().isEmpty(), report.diagnostics().toString());
    }

    @Test
    void aSecondFluidEntryIsIgnoredAndReported() throws Exception {
        ValidationReport report = new ValidationReport();
        JsonObject root = parse("""
                {
                  "advanced_features": [
                    { "feature_type": "fluid_impacts", "fluids": { "examplemod:first": { "sound": "examplemod:a" } } },
                    { "feature_type": "fluid_impacts", "fluids": { "examplemod:second": { "sound": "examplemod:b" } } }
                  ]
                }
                """);

        FluidImpactConfig config = parser(report).readFluidImpacts(root);

        assertTrue(config.fluids().containsKey("examplemod:first"));
        assertFalse(config.fluids().containsKey("examplemod:second"));
        assertEquals(1, report.diagnostics().size());
    }

    @Test
    void anUnknownPropertyIsReported() throws Exception {
        ValidationReport report = new ValidationReport();
        JsonObject root = parse("""
                { "advanced_features": [ { "feature_type": "fluid_impacts", "colour": "red" } ] }
                """);

        parser(report).readFluidImpacts(root);

        assertEquals(1, report.diagnostics().size(),
                "the unknown key must be reported once, by the fluid-impact reader only");
    }

    @Test
    void aDocumentWithoutAnAdvancedFeaturesArrayKeepsTheDefaults() throws Exception {
        ValidationReport report = new ValidationReport();
        JsonObject root = parse("{ \"advanced_features\": 5 }");

        FluidImpactConfig config = parser(report).readFluidImpacts(root);

        assertEquals(FluidImpactConfig.defaults(), config);
        assertFalse(report.diagnostics().isEmpty());
    }

    @Test
    void theDefaultFluidEntriesAreTheDocumentedVanillaOnes() {
        FluidImpactConfig defaults = FluidImpactConfig.defaults();

        assertTrue(defaults.enabled());
        assertEquals(FluidImpactDefaults.WATER_SOUND,
                defaults.fluids().get(FluidImpactDefaults.WATER_FLUID).sound());
        assertEquals(FluidImpactDefaults.LAVA_SOUND,
                defaults.fluids().get(FluidImpactDefaults.LAVA_FLUID).sound());
        assertEquals(FluidImpactDefaults.VOLUME,
                defaults.fluids().get(FluidImpactDefaults.WATER_FLUID).volume(), 1.0E-6F);
        assertEquals(FluidImpactDefaults.PITCH,
                defaults.fluids().get(FluidImpactDefaults.LAVA_FLUID).pitch(), 1.0E-6F);
    }

    private static JsonObject parse(String json) throws Exception {
        return JsoncReader.parse(json).getAsJsonObject();
    }

    private static WeaponDefinitionParser parser(ValidationReport report) {
        return new WeaponDefinitionParser("arg_pack", "weapons/test.json",
                new ResourceId("arg_pack", "weapons/test"), report);
    }
}
