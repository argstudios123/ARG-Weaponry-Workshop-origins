package com.arg_studios.arg_weaponry.weapon.effects;

/**
 * The outcome of resolving one block impact against {@link ImpactEffectSet}.
 *
 * <p>Two different "nothing happens" outcomes are kept apart on purpose:</p>
 * <ul>
 *     <li>{@code suppressed()} means a matching override explicitly wrote {@code "enabled": false}. That is an
 *     intentional suppression and the resolver must not fall through to a lower-priority layer.</li>
 *     <li>{@code NONE} means nothing was configured at all (no default recipe, or the default recipe is disabled).</li>
 * </ul>
 *
 * @param spec     the resolved recipe; {@link ParticleSpec#NONE} when nothing should spawn
 * @param source   which layer produced the result
 * @param detail   the block id, tag or category that matched, for diagnostics; may be {@code null}
 */
public record ImpactResolution(ParticleSpec spec, Source source, String detail) {

    /** A resolution that produces nothing because nothing was configured. */
    public static final ImpactResolution NONE = new ImpactResolution(ParticleSpec.NONE, Source.NONE, null);

    public ImpactResolution {
        spec = spec == null ? ParticleSpec.NONE : spec;
        source = source == null ? Source.NONE : source;
    }

    /**
     * @param spec   the recipe
     * @param source the layer
     * @param detail the matching key
     * @return the resolution
     */
    public static ImpactResolution of(ParticleSpec spec, Source source, String detail) {
        return new ImpactResolution(spec, source, detail);
    }

    /**
     * @param source the layer whose override suppressed the effect
     * @param detail the matching key
     * @return an intentional suppression
     */
    public static ImpactResolution suppressed(Source source, String detail) {
        return new ImpactResolution(ParticleSpec.NONE, source, detail);
    }

    /** @return whether a matching override intentionally disabled the effect. */
    public boolean isSuppressed() {
        return source == Source.SUPPRESSED;
    }

    /** @return whether a particle recipe should be dispatched. */
    public boolean hasSpec() {
        return spec != null && spec.isUsable();
    }

    /** Which layer decided the outcome, in the order the resolver consults them. */
    public enum Source {
        /** Priority 1: an exact block-id override. */
        BLOCK,
        /** Priority 2: the first matching block-tag override. */
        TAG,
        /** Priority 3: the surface/material-family override. */
        SURFACE,
        /** Priority 4: the default recipe. */
        DEFAULT,
        /** A matching override explicitly disabled the effect. */
        SUPPRESSED,
        /** Nothing was configured. */
        NONE
    }
}
