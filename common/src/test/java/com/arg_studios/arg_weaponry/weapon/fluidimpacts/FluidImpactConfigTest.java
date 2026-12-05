package com.arg_studios.arg_weaponry.weapon.fluidimpacts;

import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Parsing, defaults and matching for {@code advanced_features → fluid_impacts}. */
class FluidImpactConfigTest {

    @Test
    void anEmptyEntryKeepsEveryJavaDefault() {
        FluidImpactConfig config = parse("{ \"feature_type\": \"fluid_impacts\" }");

        assertEquals(FluidImpactConfig.defaults(), config);
        assertTrue(warnings.isEmpty());
        assertTrue(config.enabled());
        assertEquals(new FluidImpactSound(FluidImpactDefaults.WATER_SOUND, FluidImpactDefaults.VOLUME,
                FluidImpactDefaults.PITCH), config.fluids().get(FluidImpactDefaults.WATER_FLUID));
        assertEquals(new FluidImpactSound(FluidImpactDefaults.LAVA_SOUND, FluidImpactDefaults.VOLUME,
                FluidImpactDefaults.PITCH), config.fluids().get(FluidImpactDefaults.LAVA_FLUID));
        assertTrue(config.tags().isEmpty());
    }

    @Test
    void theDocumentedExampleParsesExactly() {
        FluidImpactConfig config = parse("""
                {
                  "feature_type": "fluid_impacts",
                  "enabled": true,
                  "fluids": {
                    "minecraft:water": { "sound": "minecraft:entity.generic.splash", "volume": 1.0, "pitch": 1.0 },
                    "minecraft:lava": { "sound": "minecraft:block.lava.extinguish", "volume": 1.0, "pitch": 1.0 },
                    "examplemod:oil": { "sound": "examplemod:oil_splash", "volume": 1.0, "pitch": 0.8 }
                  },
                  "tags": {
                    "c:some_custom_fluid_tag": {
                      "sound": "examplemod:generic_fluid_impact", "volume": 1.0, "pitch": 1.0
                    }
                  }
                }
                """);

        assertTrue(config.enabled());
        assertEquals(3, config.fluids().size());
        assertEquals(new FluidImpactSound("examplemod:oil_splash", 1.0F, 0.8F), config.fluids().get("examplemod:oil"));
        assertEquals(new FluidImpactSound("examplemod:generic_fluid_impact", 1.0F, 1.0F),
                config.tags().get("c:some_custom_fluid_tag"));
        assertTrue(warnings.isEmpty(), "the documented example must not report anything");
    }

    @Test
    void aSoundObjectWithoutVolumeOrPitchUsesTheJavaDefaults() {
        FluidImpactConfig config = parse("""
                { "feature_type": "fluid_impacts", "fluids": { "examplemod:oil": { "sound": "examplemod:oil_splash" } } }
                """);

        FluidImpactSound oil = config.fluids().get("examplemod:oil");
        assertEquals(FluidImpactDefaults.VOLUME, oil.volume(), 1.0E-6F);
        assertEquals(FluidImpactDefaults.PITCH, oil.pitch(), 1.0E-6F);
        assertTrue(warnings.isEmpty());
    }

    @Test
    void anExactFluidIdentifierMatches() {
        FluidImpactConfig config = parse("""
                { "feature_type": "fluid_impacts", "fluids": { "examplemod:oil": { "sound": "examplemod:oil_splash" } } }
                """);

        assertEquals("examplemod:oil_splash",
                config.match("examplemod:oil", tag -> false).orElseThrow().sound());
    }

    @Test
    void aFluidTagMatchesFluidsWithoutAnExactEntry() {
        FluidImpactConfig config = parse("""
                { "feature_type": "fluid_impacts", "tags": {
                    "c:oil": { "sound": "examplemod:generic_fluid_impact" } } }
                """);

        assertEquals("examplemod:generic_fluid_impact",
                config.match("examplemod:oil", "c:oil"::equals).orElseThrow().sound());
        assertTrue(config.match("examplemod:oil", tag -> false).isEmpty(), "an unrelated tag must not match");
    }

    @Test
    void anExactFluidIdentifierTakesPriorityOverATag() {
        FluidImpactConfig config = parse("""
                { "feature_type": "fluid_impacts",
                  "fluids": { "minecraft:water": { "sound": "examplemod:custom_water" } },
                  "tags": { "minecraft:water": { "sound": "examplemod:tag_water" } } }
                """);

        assertEquals("examplemod:custom_water", config.match("minecraft:water", tag -> true).orElseThrow().sound());
    }

    @Test
    void tagPrecedenceFollowsDeclarationOrder() {
        FluidImpactConfig config = parse("""
                { "feature_type": "fluid_impacts", "tags": {
                    "c:first": { "sound": "examplemod:first" },
                    "c:second": { "sound": "examplemod:second" } } }
                """);

        assertEquals("examplemod:first", config.match("examplemod:oil", tag -> true).orElseThrow().sound());
    }

    @Test
    void anUnknownFluidHasNoSound() {
        FluidImpactConfig config = FluidImpactConfig.defaults();

        assertTrue(config.match("examplemod:unlisted", tag -> false).isEmpty());
        assertTrue(config.match(null, tag -> false).isEmpty());
        assertTrue(config.match("  ", tag -> false).isEmpty());
    }

    @Test
    void aDisabledFeatureNeverMatches() {
        FluidImpactConfig config = parse("""
                { "feature_type": "fluid_impacts", "enabled": false,
                  "fluids": { "minecraft:water": { "sound": "minecraft:entity.generic.splash" } } }
                """);

        assertFalse(config.enabled());
        assertTrue(config.match("minecraft:water", tag -> true).isEmpty());
        assertTrue(warnings.isEmpty());
    }

    @Test
    void aWronglyTypedEnabledFlagKeepsTheDefaultAndIsReported() {
        FluidImpactConfig config = parse("{ \"feature_type\": \"fluid_impacts\", \"enabled\": \"yes\" }");

        assertTrue(config.enabled());
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).startsWith("$.enabled"));
    }

    @Test
    void anInvalidFluidIdentifierIsReportedAndSkipped() {
        FluidImpactConfig config = parse("""
                { "feature_type": "fluid_impacts", "fluids": {
                    "Not A Fluid": { "sound": "minecraft:entity.generic.splash" } } }
                """);

        assertTrue(config.fluids().isEmpty());
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).startsWith("$.fluids."));
    }

    @Test
    void aMalformedSoundIdentifierIsReportedAndSkipped() {
        FluidImpactConfig config = parse("""
                { "feature_type": "fluid_impacts", "fluids": {
                    "minecraft:water": { "sound": "not a sound" } } }
                """);

        assertTrue(config.fluids().isEmpty());
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).startsWith("$.fluids.minecraft:water.sound"));
    }

    @Test
    void aMissingSoundIsReportedAndSkipped() {
        FluidImpactConfig config = parse("""
                { "feature_type": "fluid_impacts", "fluids": { "minecraft:water": { "volume": 1.0 } } }
                """);

        assertTrue(config.fluids().isEmpty());
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).startsWith("$.fluids.minecraft:water.sound"));
    }

    @Test
    void aNonObjectSoundEntryIsReportedAndSkipped() {
        FluidImpactConfig config = parse("""
                { "feature_type": "fluid_impacts", "fluids": { "minecraft:water": 3 } }
                """);

        assertTrue(config.fluids().isEmpty());
        assertEquals(1, warnings.size());
    }

    @Test
    void anOutOfRangeVolumeFallsBackToTheDefaultAndIsReported() {
        FluidImpactConfig tooLoud = parse("""
                { "feature_type": "fluid_impacts", "fluids": {
                    "minecraft:water": { "sound": "minecraft:entity.generic.splash", "volume": 99 } } }
                """);
        assertEquals(FluidImpactDefaults.VOLUME, tooLoud.fluids().get("minecraft:water").volume(), 1.0E-6F);
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).startsWith("$.fluids.minecraft:water.volume"));

        FluidImpactConfig negative = parse("""
                { "feature_type": "fluid_impacts", "fluids": {
                    "minecraft:water": { "sound": "minecraft:entity.generic.splash", "volume": -1 } } }
                """);
        assertEquals(FluidImpactDefaults.VOLUME, negative.fluids().get("minecraft:water").volume(), 1.0E-6F);
        assertEquals(1, warnings.size());
    }

    @Test
    void anOutOfRangePitchFallsBackToTheDefaultAndIsReported() {
        FluidImpactConfig tooHigh = parse("""
                { "feature_type": "fluid_impacts", "fluids": {
                    "minecraft:water": { "sound": "minecraft:entity.generic.splash", "pitch": 9 } } }
                """);
        assertEquals(FluidImpactDefaults.PITCH, tooHigh.fluids().get("minecraft:water").pitch(), 1.0E-6F);
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).startsWith("$.fluids.minecraft:water.pitch"));

        FluidImpactConfig tooLow = parse("""
                { "feature_type": "fluid_impacts", "fluids": {
                    "minecraft:water": { "sound": "minecraft:entity.generic.splash", "pitch": 0.1 } } }
                """);
        assertEquals(FluidImpactDefaults.PITCH, tooLow.fluids().get("minecraft:water").pitch(), 1.0E-6F);
        assertEquals(1, warnings.size());
    }

    @Test
    void aWronglyTypedVolumeFallsBackToTheDefaultAndIsReported() {
        FluidImpactConfig config = parse("""
                { "feature_type": "fluid_impacts", "fluids": {
                    "minecraft:water": { "sound": "minecraft:entity.generic.splash", "volume": "loud" } } }
                """);

        assertEquals(FluidImpactDefaults.VOLUME, config.fluids().get("minecraft:water").volume(), 1.0E-6F);
        assertEquals(1, warnings.size());
    }

    @Test
    void theVolumeAndPitchBoundariesAreAccepted() {
        FluidImpactConfig config = parse("""
                { "feature_type": "fluid_impacts", "fluids": {
                    "minecraft:water": { "sound": "minecraft:entity.generic.splash", "volume": 16.0, "pitch": 2.0 },
                    "minecraft:lava": { "sound": "minecraft:block.lava.extinguish", "volume": 0.0, "pitch": 0.5 } } }
                """);

        assertEquals(FluidImpactConfig.MAX_VOLUME, config.fluids().get("minecraft:water").volume(), 1.0E-6F);
        assertEquals(FluidImpactConfig.MAX_PITCH, config.fluids().get("minecraft:water").pitch(), 1.0E-6F);
        assertEquals(FluidImpactConfig.MIN_VOLUME, config.fluids().get("minecraft:lava").volume(), 1.0E-6F);
        assertEquals(FluidImpactConfig.MIN_PITCH, config.fluids().get("minecraft:lava").pitch(), 1.0E-6F);
        assertTrue(warnings.isEmpty());
    }

    @Test
    void anUnknownSoundPropertyIsReportedButTheEntryStillWorks() {
        FluidImpactConfig config = parse("""
                { "feature_type": "fluid_impacts", "fluids": {
                    "minecraft:water": { "sound": "minecraft:entity.generic.splash", "colour": "red" } } }
                """);

        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).startsWith("$.fluids.minecraft:water.colour"));
        assertEquals("minecraft:entity.generic.splash", config.fluids().get("minecraft:water").sound());
    }

    @Test
    void declaringFluidsReplacesTheDefaultSet() {
        FluidImpactConfig config = parse("""
                { "feature_type": "fluid_impacts", "fluids": { "examplemod:oil": { "sound": "examplemod:oil_splash" } } }
                """);

        assertEquals(1, config.fluids().size());
        assertNull(config.fluids().get(FluidImpactDefaults.WATER_FLUID),
                "a pack that lists its own fluids does not inherit the vanilla defaults");
    }

    @Test
    void aFluidsPropertyThatIsNotAnObjectKeepsTheDefaultsAndIsReported() {
        FluidImpactConfig config = parse("{ \"feature_type\": \"fluid_impacts\", \"fluids\": [] }");

        assertEquals(FluidImpactConfig.defaults().fluids(), config.fluids());
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).startsWith("$.fluids"));
    }

    // --- medium-transition regression: a weapon fired while submerged must not splash against its own medium ---

    @Test
    void aShotFiredWhileSubmergedInWaterDoesNotSplashWater() {
        assertFalse(FluidImpactConfig.entersFromDifferentMedium("minecraft:water", "minecraft:water", false));
        assertFalse(playsSound(FluidImpactConfig.defaults(), "minecraft:water", "minecraft:water", false, tag -> false));
    }

    @Test
    void aShotFiredFromAirIntoWaterSplashes() {
        assertTrue(FluidImpactConfig.entersFromDifferentMedium("minecraft:water", null, false));
        assertTrue(playsSound(FluidImpactConfig.defaults(), "minecraft:water", null, false, tag -> false));
        // A blank starting identifier is air as well.
        assertTrue(playsSound(FluidImpactConfig.defaults(), "minecraft:water", "  ", false, tag -> false));
    }

    @Test
    void aShotThatLeavesOneFluidForAnotherSplashes() {
        assertTrue(FluidImpactConfig.entersFromDifferentMedium("minecraft:lava", "minecraft:water", false));
        assertTrue(playsSound(FluidImpactConfig.defaults(), "minecraft:lava", "minecraft:water", false, tag -> false));
    }

    @Test
    void aShotFiredInsideTheSameModdedFluidDoesNotSplash() {
        FluidImpactConfig config = parse("""
                { "feature_type": "fluid_impacts", "fluids": {
                    "examplemod:oil": { "sound": "examplemod:oil_splash" } } }
                """);

        assertFalse(playsSound(config, "examplemod:oil", "examplemod:oil", false, tag -> false));
        // The same configuration still plays when the round comes from a different medium.
        assertTrue(playsSound(config, "examplemod:oil", "examplemod:water_like", false, tag -> false));
    }

    @Test
    void aFluidAndItsFlowingFormAreTheSameMedium() {
        // Source and flowing water are separate registry entries, so the runtime reports the equivalence it already
        // resolved through the fluid itself instead of relying on the identifiers matching.
        assertFalse(FluidImpactConfig.entersFromDifferentMedium("minecraft:flowing_water", "minecraft:water", true));
        // Without that hint the identifiers differ, which is exactly why the caller reports it.
        assertTrue(FluidImpactConfig.entersFromDifferentMedium("minecraft:flowing_water", "minecraft:water", false));
    }

    @Test
    void anImpactThatIsNotInAFluidNeverPlays() {
        assertFalse(FluidImpactConfig.entersFromDifferentMedium(null, null, false));
        assertFalse(FluidImpactConfig.entersFromDifferentMedium("  ", "minecraft:water", false));
    }

    @Test
    void theMediumRuleKeepsTagAndExactIdResolutionIntact() {
        FluidImpactConfig config = parse("""
                { "feature_type": "fluid_impacts",
                  "fluids": { "minecraft:water": { "sound": "examplemod:custom_water" } },
                  "tags": { "c:any_fluid": { "sound": "examplemod:tagged" } } }
                """);

        // Exact identifier still wins over the tag.
        assertEquals("examplemod:custom_water", config.match("minecraft:water", tag -> true).orElseThrow().sound());
        // A tag still covers a fluid without an exact entry.
        assertEquals("examplemod:tagged", config.match("examplemod:oil", "c:any_fluid"::equals).orElseThrow().sound());
        // The transition rule only suppresses; it never changes which sound the match resolves to.
        assertFalse(playsSound(config, "examplemod:oil", "examplemod:oil", false, "c:any_fluid"::equals));
        assertTrue(playsSound(config, "examplemod:oil", null, false, "c:any_fluid"::equals));
    }

    /**
     * Mirrors the decision order of the impact handler: the medium transition decides first, then the configuration
     * resolves the sound.
     */
    private static boolean playsSound(FluidImpactConfig config, String impactFluidId, String shooterFluidId,
                                      boolean sameFluid, java.util.function.Predicate<String> tagTest) {
        return FluidImpactConfig.entersFromDifferentMedium(impactFluidId, shooterFluidId, sameFluid)
                && config.match(impactFluidId, tagTest).isPresent();
    }

    private static final List<String> warnings = new ArrayList<>();

    private static FluidImpactConfig parse(String json) {
        warnings.clear();
        try {
            JsonObject entry = JsoncReader.parse(json).getAsJsonObject();
            return FluidImpactConfig.fromJson(entry, "$", (path, message) -> warnings.add(path));
        } catch (JsoncReader.JsoncException exception) {
            throw new AssertionError("test JSONC must parse", exception);
        }
    }
}
