package com.arg_studios.arg_weaponry.weapon.effects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.google.gson.JsonObject;

import org.junit.jupiter.api.Test;

/** The three shipped documents and the defensive property readers. */
class EffectDefinitionParserTest {

    private static JsonObject json(String text) throws JsoncReader.JsoncException {
        return JsoncReader.parse(text).getAsJsonObject();
    }

    private static ValidationReport report() {
        return new ValidationReport();
    }

    @Test
    void theShippedDefaultDocumentParsesItsDocumentedShape() throws Exception {
        JsonObject root = json("""
                {
                  "enabled": true,
                  "default": {
                    "enabled": true,
                    "particles": {
                      "block_debris": {"enabled": true, "particle": "minecraft:block", "count": 4,
                                       "spread": 0.15, "velocity": 0.12},
                      "impact": {"enabled": true, "particle": "arg_pack:bullet_impact", "count": 2,
                                 "spread": 0.1, "scale": 1.0}
                    }
                  },
                  "surface_overrides": {"stone": {"enabled": true, "particle": "arg_pack:stone_impact",
                                                   "count": 5}},
                  "block_overrides": {"mymod:titanium_block": {"enabled": true,
                                                               "particle": "my_pack:titanium_sparks",
                                                               "count": 8}},
                  "tag_overrides": {"c:ores": {"enabled": true, "particle": "minecraft:block", "count": 6}}
                }
                """);

        EnvironmentalEffectsData.DefaultEffects parsed =
                EffectDefinitionParser.parseDefault("arg_default_pack", "$", root, report());
        ImpactEffectSet effects = parsed.effects();

        assertTrue(parsed.enabled());
        assertEquals("minecraft:block", effects.blockDebris().particle());
        assertEquals(4, effects.blockDebris().count());
        assertEquals(0.15D, effects.blockDebris().spread());
        assertEquals("arg_pack:bullet_impact", effects.defaultImpact().particle());
        assertEquals(2, effects.defaultImpact().count());
        assertEquals("arg_pack:stone_impact", effects.surfaceOverrides().get("stone").particle());
        assertEquals("my_pack:titanium_sparks", effects.blockOverrides().get("mymod:titanium_block").particle());
        assertEquals("minecraft:block", effects.tagOverrides().get("c:ores").particle());
    }

    @Test
    void anInvalidParticleIdentifierIsReportedAndDropped() throws Exception {
        ValidationReport report = report();
        JsonObject root = json("""
                {"default": {"particles": {"impact": {"particle": "not an id!", "count": 3}}}}
                """);

        EnvironmentalEffectsData.DefaultEffects parsed =
                EffectDefinitionParser.parseDefault("pack", "$", root, report);

        assertFalse(parsed.effects().defaultImpact().isUsable());
        assertFalse(report.diagnostics().isEmpty(), "the problem must be reported");
    }

    @Test
    void aWronglyTypedPropertyFallsBackAndIsReported() throws Exception {
        ValidationReport report = report();
        JsonObject root = json("""
                {"default": {"particles": {"impact": {"particle": "arg_pack:x", "count": "many"}}}}
                """);

        EnvironmentalEffectsData.DefaultEffects parsed =
                EffectDefinitionParser.parseDefault("pack", "$", root, report);

        assertEquals(1, parsed.effects().defaultImpact().count(), "the documented default count is used");
        assertTrue(report.diagnostics().stream().anyMatch(diagnostic -> diagnostic.message().contains("count")));
    }

    @Test
    void anUnknownSurfaceCategoryIsIgnoredAndReported() throws Exception {
        ValidationReport report = report();
        JsonObject root = json("""
                {"surface_overrides": {"obsidian": {"particle": "arg_pack:x", "count": 2}}}
                """);

        EnvironmentalEffectsData.DefaultEffects parsed =
                EffectDefinitionParser.parseDefault("pack", "$", root, report);

        assertTrue(parsed.effects().surfaceOverrides().isEmpty());
        assertTrue(report.diagnostics().stream().anyMatch(diagnostic -> diagnostic.message().contains("obsidian")));
    }

    @Test
    void aDisabledMatchingOverrideIsRecordedAsSuch() throws Exception {
        JsonObject root = json("""
                {"surface_overrides": {"stone": {"enabled": false}}}
                """);

        EnvironmentalEffectsData.DefaultEffects parsed =
                EffectDefinitionParser.parseDefault("pack", "$", root, report());

        assertTrue(parsed.effects().surfaceOverrides().get("stone").disables());
    }

    @Test
    void aDisabledDocumentGatesEveryDefaultRecipe() throws Exception {
        JsonObject root = json("""
                {"enabled": false,
                 "default": {"particles": {"impact": {"particle": "arg_pack:x", "count": 2}}}}
                """);

        EnvironmentalEffectsData.DefaultEffects parsed =
                EffectDefinitionParser.parseDefault("pack", "$", root, report());

        assertFalse(parsed.enabled());
        assertFalse(parsed.effects().defaultImpact().isUsable());
    }

    @Test
    void theShippedWaterDocumentParsesItsDocumentedShape() throws Exception {
        JsonObject root = json("""
                {
                  "enabled": true,
                  "surface_impact": {
                    "enabled": true,
                    "foam": {"enabled": true, "particle": "arg_pack:water_foam", "count": 1},
                    "splash": {"enabled": true, "particle": "arg_pack:water_splash", "count": 6,
                               "spread": 0.4, "scale": 1.0},
                    "droplets": {"enabled": true, "particle": "arg_pack:water_droplet", "count": 4,
                                 "velocity": 0.15, "spread": 0.3}
                  },
                  "underwater_trail": {
                    "enabled": true,
                    "bubble": {"particle": "arg_pack:underwater_bubble", "spawn_interval": 2, "count": 2,
                               "scale": 1.0},
                    "limits": {"max_particles_per_shot": 64, "max_trail_length": 32.0}
                  }
                }
                """);

        WaterEffects water = EffectDefinitionParser.parseWater("pack", "$", root, report());

        assertTrue(water.enabled());
        assertEquals("arg_pack:water_foam", water.surfaceImpact().foam().particle());
        assertEquals("arg_pack:water_splash", water.surfaceImpact().splash().particle());
        assertEquals("arg_pack:water_droplet", water.surfaceImpact().droplets().particle());
        assertEquals("arg_pack:underwater_bubble", water.underwaterTrail().bubble().particle());
        assertEquals(2.0D, water.underwaterTrail().spawnInterval());
        assertEquals(64, water.underwaterTrail().maxParticlesPerShot());
        assertEquals(32.0D, water.underwaterTrail().maxTrailLength());
    }

    @Test
    void theShippedLavaDocumentParsesItsDocumentedShape() throws Exception {
        JsonObject root = json("""
                {
                  "enabled": true,
                  "surface_impact": {
                    "enabled": true,
                    "foam": {"enabled": true, "particle": "arg_pack:lava_foam", "count": 1},
                    "splash": {"enabled": true, "particle": "arg_pack:lava_splash", "count": 6,
                               "spread": 0.4, "scale": 1.0},
                    "droplets": {"enabled": true, "particle": "arg_pack:lava_droplet", "count": 4,
                                 "velocity": 0.15, "spread": 0.3},
                    "smoke": {"enabled": true, "particle": "minecraft:smoke", "count": 2}
                  }
                }
                """);

        LavaEffects lava = EffectDefinitionParser.parseLava("pack", "$", root, report());

        assertTrue(lava.enabled());
        assertEquals("arg_pack:lava_foam", lava.surfaceImpact().foam().particle());
        assertEquals("arg_pack:lava_splash", lava.surfaceImpact().splash().particle());
        assertEquals("arg_pack:lava_droplet", lava.surfaceImpact().droplets().particle());
        assertEquals("minecraft:smoke", lava.surfaceImpact().smoke().particle());
        assertEquals(2, lava.surfaceImpact().smoke().count());
    }

    @Test
    void anAbsentDocumentYieldsTheJavaDefaultsRatherThanSilence() {
        WaterEffects defaults = EffectDefinitionParser.parseWater("pack", "$", null, report());
        LavaEffects lavaDefaults = EffectDefinitionParser.parseLava("pack", "$", null, report());

        assertTrue(defaults.enabled());
        assertTrue(lavaDefaults.enabled());
    }

    @Test
    void theOptionalExtraKeysAreAccepted() throws Exception {
        JsonObject root = json("""
                {"default": {"particles": {"impact": {"particle": "arg_pack:x", "count": 2, "lifetime": 20,
                                                     "gravity": -0.1, "friction": 0.5,
                                                     "animation": "random"}}}}
                """);

        ParticleSpec spec = EffectDefinitionParser.parseDefault("pack", "$", root, report())
                .effects().defaultImpact();

        assertEquals(20, spec.lifetime());
        assertEquals(-0.1D, spec.gravity());
        assertEquals(0.5D, spec.friction());
        assertEquals(ParticleSpec.Animation.RANDOM, spec.animation());
    }
}

