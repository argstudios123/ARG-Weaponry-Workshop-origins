package com.arg_studios.arg_weaponry.weapon.effects;

import java.util.Map;
import java.util.function.Predicate;

/**
 * Resolves the effect of one block impact.
 *
 * <h2>Priority</h2>
 * <p>The order is fixed and must not be reordered:</p>
 * <ol>
 *     <li>an exact block-id override;</li>
 *     <li>the first matching block-tag override, in declaration order;</li>
 *     <li>the surface/material-family override;</li>
 *     <li>the default recipe.</li>
 * </ol>
 *
 * <h2>Suppression never falls through</h2>
 * <p>A matching override that writes {@code "enabled": false} produces {@link ImpactResolution#isSuppressed()} and the
 * resolver stops there. Falling through would make an explicit "no effect for this block" quietly produce the effect of a
 * lower-priority layer, which is exactly the behaviour the schema forbids.</p>
 *
 * <p>The class is pure: it takes the block id, a tag predicate supplied by the caller and an already classified
 * {@link SurfaceCategory}. It never touches the world, so it can be exercised headlessly and cannot accidentally become
 * part of the collision or damage path.</p>
 */
public final class ImpactOverrideResolver {

    private ImpactOverrideResolver() {
    }

    /**
     * Resolves the impact effect.
     *
     * @param set         the configuration; {@code null} resolves to {@link ImpactResolution#NONE}
     * @param blockId     the hit block's registry id, for example {@code minecraft:stone}; may be {@code null}
     * @param tagTest     tests whether the block belongs to a tag; may be {@code null}, in which case tag overrides are
     *                    skipped
     * @param category    the classified surface category; {@code null} is treated as {@link SurfaceCategory#DEFAULT}
     * @return the resolution, never {@code null}
     */
    public static ImpactResolution resolve(ImpactEffectSet set, String blockId, Predicate<String> tagTest,
                                           SurfaceCategory category) {
        if (set == null) {
            return ImpactResolution.NONE;
        }

        // Priority 1: the exact block id.
        if (blockId != null) {
            ParticleSpecOverride exact = set.blockOverrides().get(blockId);
            ImpactResolution exactResolution = apply(exact, set, ImpactResolution.Source.BLOCK, blockId);
            if (exactResolution != null) {
                return exactResolution;
            }
        }

        // Priority 2: the first matching tag, in the order the document declared them.
        if (tagTest != null && !set.tagOverrides().isEmpty()) {
            for (Map.Entry<String, ParticleSpecOverride> entry : set.tagOverrides().entrySet()) {
                if (tagTest.test(entry.getKey())) {
                    ImpactResolution tagResolution = apply(entry.getValue(), set, ImpactResolution.Source.TAG,
                            entry.getKey());
                    if (tagResolution != null) {
                        // The first matching tag with an applicable override decides the outcome. An empty override is a
                        // no-op, so the next matching tag may still contribute.
                        return tagResolution;
                    }
                }
            }
        }

        // Priority 3: the surface family. DEFAULT has no surface override by design.
        SurfaceCategory safeCategory = category == null ? SurfaceCategory.DEFAULT : category;
        if (safeCategory != SurfaceCategory.DEFAULT) {
            ParticleSpecOverride surface = set.surfaceOverrides().get(safeCategory.jsonName());
            ImpactResolution surfaceResolution = apply(surface, set, ImpactResolution.Source.SURFACE,
                    safeCategory.jsonName());
            if (surfaceResolution != null) {
                return surfaceResolution;
            }
        }

        // Priority 4: the default recipe.
        if (set.defaultImpact().isUsable()) {
            return ImpactResolution.of(set.defaultImpact(), ImpactResolution.Source.DEFAULT, null);
        }
        return ImpactResolution.NONE;
    }

    /**
     * Applies one override layer.
     *
     * @param override the override, possibly {@code null} when the layer has no entry for this key
     * @param set      the configuration the default recipe comes from
     * @param source   the layer's source tag
     * @param detail   the matching key
     * @return the resolution, or {@code null} when the layer has no applicable entry and the next layer must run
     */
    private static ImpactResolution apply(ParticleSpecOverride override, ImpactEffectSet set,
                                          ImpactResolution.Source source, String detail) {
        if (override == null || override.isEmpty()) {
            return null;
        }
        if (override.disables()) {
            return ImpactResolution.suppressed(ImpactResolution.Source.SUPPRESSED, detail);
        }
        return ImpactResolution.of(override.applyTo(set.defaultImpact()), source, detail);
    }
}
