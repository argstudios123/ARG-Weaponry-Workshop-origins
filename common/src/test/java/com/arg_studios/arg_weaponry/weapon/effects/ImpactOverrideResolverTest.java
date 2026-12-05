package com.arg_studios.arg_weaponry.weapon.effects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import org.junit.jupiter.api.Test;

/** The fixed override priority and the no-fall-through rule for explicit suppression. */
class ImpactOverrideResolverTest {

    private static ParticleSpec spec(String particle, int count) {
        return new ParticleSpec(true, particle, count, 0.1D, 0.1D, 1.0D, 0, 0.0D, 0.98D,
                ParticleSpec.Animation.AGE);
    }

    private static ParticleSpecOverride override(String particle, int count) {
        return new ParticleSpecOverride(true, particle, count, null, null, null, null, null, null, null);
    }

    private static ParticleSpecOverride disabled() {
        return new ParticleSpecOverride(false, null, null, null, null, null, null, null, null, null);
    }

    private static ImpactEffectSet set() {
        Map<String, ParticleSpecOverride> surfaces = new LinkedHashMap<>();
        surfaces.put("stone", override("arg_pack:stone_impact", 5));
        Map<String, ParticleSpecOverride> blocks = new LinkedHashMap<>();
        blocks.put("mymod:titanium_block", override("my_pack:titanium_sparks", 8));
        Map<String, ParticleSpecOverride> tags = new LinkedHashMap<>();
        tags.put("c:ores", override("arg_pack:ore_impact", 6));
        tags.put("minecraft:stone_bricks", override("arg_pack:brick_impact", 3));
        return new ImpactEffectSet(spec("minecraft:block", 4), spec("arg_pack:bullet_impact", 2), surfaces, blocks,
                tags);
    }

    private static Predicate<String> tags(String... matching) {
        Set<String> set = Set.of(matching);
        return set::contains;
    }

    @Test
    void anExactBlockOverrideWinsOverTagsAndSurface() {
        ImpactResolution resolution = ImpactOverrideResolver.resolve(set(), "mymod:titanium_block",
                tags("c:ores"), SurfaceCategory.STONE);

        assertEquals("my_pack:titanium_sparks", resolution.spec().particle());
        assertEquals(8, resolution.spec().count());
        assertEquals(ImpactResolution.Source.BLOCK, resolution.source());
    }

    @Test
    void aTagOverrideWinsOverSurfaceWhenNoBlockMatches() {
        ImpactResolution resolution = ImpactOverrideResolver.resolve(set(), "mymod:ore",
                tags("c:ores"), SurfaceCategory.STONE);

        assertEquals("arg_pack:ore_impact", resolution.spec().particle());
        assertEquals(ImpactResolution.Source.TAG, resolution.source());
    }

    @Test
    void theFirstMatchingTagInDeclarationOrderWins() {
        ImpactResolution resolution = ImpactOverrideResolver.resolve(set(), "minecraft:stone_bricks",
                tags("c:ores", "minecraft:stone_bricks"), SurfaceCategory.STONE);

        assertEquals("arg_pack:ore_impact", resolution.spec().particle(),
                "the tag declared first must win deterministically");
    }

    @Test
    void theSurfaceOverrideWinsOverTheDefault() {
        ImpactResolution resolution = ImpactOverrideResolver.resolve(set(), "minecraft:stone",
                tags(), SurfaceCategory.STONE);

        assertEquals("arg_pack:stone_impact", resolution.spec().particle());
        assertEquals(ImpactResolution.Source.SURFACE, resolution.source());
    }

    @Test
    void theDefaultAppliesWhenNothingMatches() {
        ImpactResolution resolution = ImpactOverrideResolver.resolve(set(), "minecraft:dirt",
                tags(), SurfaceCategory.DEFAULT);

        assertEquals("arg_pack:bullet_impact", resolution.spec().particle());
        assertEquals(ImpactResolution.Source.DEFAULT, resolution.source());
    }

    @Test
    void aDisabledBlockOverrideSuppressesInsteadOfFallingThrough() {
        ImpactEffectSet configured = set().withAdditionalOverrides(Map.of("mymod:titanium_block", disabled()),
                Map.of());

        ImpactResolution resolution = ImpactOverrideResolver.resolve(configured, "mymod:titanium_block",
                tags("c:ores"), SurfaceCategory.STONE);

        assertTrue(resolution.isSuppressed());
        assertFalse(resolution.hasSpec(), "a disabled match must not fall through to the tag or surface effect");
        assertEquals(ImpactResolution.Source.SUPPRESSED, resolution.source());
    }

    @Test
    void aDisabledTagOverrideSuppresses() {
        Map<String, ParticleSpecOverride> tags = new LinkedHashMap<>();
        tags.put("c:ores", disabled());
        ImpactEffectSet configured = new ImpactEffectSet(spec("minecraft:block", 4),
                spec("arg_pack:bullet_impact", 2), Map.of("stone", override("arg_pack:stone_impact", 5)), Map.of(),
                tags);

        ImpactResolution resolution = ImpactOverrideResolver.resolve(configured, "mymod:ore", tags("c:ores"),
                SurfaceCategory.STONE);

        assertTrue(resolution.isSuppressed());
    }

    @Test
    void aDisabledSurfaceOverrideSuppresses() {
        ImpactEffectSet configured = new ImpactEffectSet(spec("minecraft:block", 4),
                spec("arg_pack:bullet_impact", 2), Map.of("stone", disabled()), Map.of(), Map.of());

        ImpactResolution resolution = ImpactOverrideResolver.resolve(configured, "minecraft:stone", tags(),
                SurfaceCategory.STONE);

        assertTrue(resolution.isSuppressed());
    }

    @Test
    void anEmptyTagOverrideDoesNotStopTheNextMatchingTag() {
        Map<String, ParticleSpecOverride> tags = new LinkedHashMap<>();
        tags.put("c:ores", ParticleSpecOverride.EMPTY);
        tags.put("minecraft:stone_bricks", override("arg_pack:brick_impact", 3));
        ImpactEffectSet configured = new ImpactEffectSet(spec("minecraft:block", 4),
                spec("arg_pack:bullet_impact", 2), Map.of(), Map.of(), tags);

        ImpactResolution resolution = ImpactOverrideResolver.resolve(configured, "minecraft:stone_bricks",
                tags("c:ores", "minecraft:stone_bricks"), SurfaceCategory.DEFAULT);

        assertEquals("arg_pack:brick_impact", resolution.spec().particle());
    }

    @Test
    void aNullConfigurationResolvesToNothing() {
        assertEquals(ImpactResolution.Source.NONE, ImpactOverrideResolver.resolve(null, "minecraft:stone", null,
                SurfaceCategory.STONE).source());
    }

    @Test
    void aDisabledDefaultProducesNothing() {
        ImpactEffectSet configured = new ImpactEffectSet(ParticleSpec.NONE, ParticleSpec.NONE, Map.of(), Map.of(),
                Map.of());

        assertFalse(ImpactOverrideResolver.resolve(configured, "minecraft:dirt", null, SurfaceCategory.DEFAULT)
                .hasSpec());
    }
}

