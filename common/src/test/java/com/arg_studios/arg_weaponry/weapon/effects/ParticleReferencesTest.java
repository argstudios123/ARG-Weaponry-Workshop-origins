package com.arg_studios.arg_weaponry.weapon.effects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.SortedSet;

import org.junit.jupiter.api.Test;

/** Collecting every referenced particle identifier before the registry freezes. */
class ParticleReferencesTest {

    private static ParticleSpec spec(String particle) {
        return new ParticleSpec(true, particle, 1, 0.1D, 0.1D, 1.0D, 0, 0.0D, 0.98D, ParticleSpec.Animation.AGE);
    }

    @Test
    void everyRecipeAndOverrideIsCollected() {
        Map<String, ParticleSpecOverride> blocks = new LinkedHashMap<>();
        blocks.put("mymod:titanium_block",
                new ParticleSpecOverride(true, "my_pack:titanium_sparks", 8, null, null, null, null, null, null, null));
        Map<String, ParticleSpecOverride> tags = new LinkedHashMap<>();
        tags.put("c:ores", new ParticleSpecOverride(true, "my_pack:ore_impact", 4, null, null, null, null, null,
                null, null));
        ImpactEffectSet set = new ImpactEffectSet(spec("minecraft:block"), spec("arg_pack:bullet_impact"), Map.of(),
                blocks, tags);
        WaterEffects water = new WaterEffects(true,
                new WaterEffects.SurfaceImpact(true, spec("arg_pack:water_foam"), spec("arg_pack:water_splash"),
                        spec("arg_pack:water_droplet")),
                new WaterEffects.UnderwaterTrail(true, spec("arg_pack:underwater_bubble"), 64, 32.0D, 2.0D));
        LavaEffects lava = new LavaEffects(true,
                new LavaEffects.SurfaceImpact(true, spec("arg_pack:lava_foam"), spec("arg_pack:lava_splash"),
                        spec("arg_pack:lava_droplet"), spec("minecraft:smoke")));
        EnvironmentalEffectsData data = new EnvironmentalEffectsData(
                new EnvironmentalEffectsData.DefaultEffects(true, set), water, lava);

        SortedSet<String> references = ParticleReferences.collect(data);

        assertTrue(references.contains("minecraft:block"));
        assertTrue(references.contains("arg_pack:bullet_impact"));
        assertTrue(references.contains("my_pack:titanium_sparks"));
        assertTrue(references.contains("my_pack:ore_impact"));
        assertTrue(references.contains("arg_pack:water_foam"));
        assertTrue(references.contains("arg_pack:water_splash"));
        assertTrue(references.contains("arg_pack:water_droplet"));
        assertTrue(references.contains("arg_pack:underwater_bubble"));
        assertTrue(references.contains("arg_pack:lava_foam"));
        assertTrue(references.contains("arg_pack:lava_splash"));
        assertTrue(references.contains("arg_pack:lava_droplet"));
        assertTrue(references.contains("minecraft:smoke"));
    }

    @Test
    void theCollectionIsSortedSoRegistrationOrderIsDeterministic() {
        SortedSet<String> references = ParticleReferences.collect(EnvironmentalEffectsData.defaults());

        assertEquals(references.stream().sorted().toList(), references.stream().toList());
    }

    @Test
    void aNullConfigurationCollectsNothing() {
        assertTrue(ParticleReferences.collect(null).isEmpty());
    }

    @Test
    void aRecipeWithoutAParticleContributesNothing() {
        EnvironmentalEffectsData data = new EnvironmentalEffectsData(
                new EnvironmentalEffectsData.DefaultEffects(true,
                        new ImpactEffectSet(ParticleSpec.NONE, ParticleSpec.NONE, Map.of(), Map.of(), Map.of())),
                new WaterEffects(false, WaterEffects.SurfaceImpact.DISABLED, WaterEffects.UnderwaterTrail.DISABLED),
                new LavaEffects(false, LavaEffects.SurfaceImpact.DISABLED));

        assertTrue(ParticleReferences.collect(data).isEmpty());
    }

    @Test
    void theDefaultConfigurationReferencesTheShippedParticles() {
        SortedSet<String> references = ParticleReferences.collect(EnvironmentalEffectsData.defaults());

        assertTrue(references.contains("arg_pack:bullet_impact"));
        assertTrue(references.contains("arg_pack:water_splash"));
        assertTrue(references.contains("arg_pack:lava_splash"));
        assertTrue(references.contains("arg_pack:underwater_bubble"));
        assertFalse(references.isEmpty());
    }
}
