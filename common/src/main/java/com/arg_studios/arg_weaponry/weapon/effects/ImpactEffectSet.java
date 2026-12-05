package com.arg_studios.arg_weaponry.weapon.effects;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The complete block-impact effect configuration: the two always-considered default recipes and the three override
 * layers.
 *
 * <p>The maps are {@link LinkedHashMap}s because the schema's tag order is meaningful: when several tags match the same
 * block, the first one <em>as declared</em> wins. A plain {@link java.util.HashMap} would make that order depend on hash
 * values, so the same document could resolve differently between runs.</p>
 *
 * @param blockDebris      the default block-break debris recipe; it is spawned with the actual impacted block state
 * @param defaultImpact    the default impact particle recipe
 * @param surfaceOverrides the material-family overrides, keyed by {@link SurfaceCategory#jsonName()}
 * @param blockOverrides   the exact block-id overrides, keyed by {@code namespace:path}
 * @param tagOverrides     the block-tag overrides, keyed by {@code namespace:path}, in declaration order
 */
public record ImpactEffectSet(ParticleSpec blockDebris, ParticleSpec defaultImpact,
                              Map<String, ParticleSpecOverride> surfaceOverrides,
                              Map<String, ParticleSpecOverride> blockOverrides,
                              Map<String, ParticleSpecOverride> tagOverrides) {

    /** A configuration that produces no block particles at all. */
    public static final ImpactEffectSet EMPTY = new ImpactEffectSet(ParticleSpec.NONE, ParticleSpec.NONE, Map.of(),
            Map.of(), Map.of());

    public ImpactEffectSet {
        blockDebris = blockDebris == null ? ParticleSpec.NONE : blockDebris;
        defaultImpact = defaultImpact == null ? ParticleSpec.NONE : defaultImpact;
        surfaceOverrides = immutable(surfaceOverrides);
        blockOverrides = immutable(blockOverrides);
        tagOverrides = immutable(tagOverrides);
    }

    /**
     * @param additionalBlockOverrides the block overrides to merge in; a later layer replaces the same key
     * @param additionalTagOverrides   the tag overrides to merge in; a later layer replaces the same key
     * @return a new set with the additional block and tag overrides
     */
    public ImpactEffectSet withAdditionalOverrides(Map<String, ParticleSpecOverride> additionalBlockOverrides,
                                                   Map<String, ParticleSpecOverride> additionalTagOverrides) {
        Map<String, ParticleSpecOverride> blocks = new LinkedHashMap<>(blockOverrides);
        if (additionalBlockOverrides != null) {
            blocks.putAll(additionalBlockOverrides);
        }
        Map<String, ParticleSpecOverride> tags = new LinkedHashMap<>(tagOverrides);
        if (additionalTagOverrides != null) {
            tags.putAll(additionalTagOverrides);
        }
        return new ImpactEffectSet(blockDebris, defaultImpact, surfaceOverrides, blocks, tags);
    }

    private static Map<String, ParticleSpecOverride> immutable(Map<String, ParticleSpecOverride> source) {
        if (source == null || source.isEmpty()) {
            return Map.of();
        }
        return Collections.unmodifiableMap(new LinkedHashMap<>(source));
    }
}
