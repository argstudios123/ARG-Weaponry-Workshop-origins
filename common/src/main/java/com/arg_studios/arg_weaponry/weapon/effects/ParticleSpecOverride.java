package com.arg_studios.arg_weaponry.weapon.effects;

/**
 * A partially specified particle recipe, used by every override layer.
 *
 * <p>The schema lets a surface, block or tag override state only what it changes: the shipped documents write
 * {@code particle} and {@code count} and leave the rest to the default recipe. Every property is therefore nullable;
 * {@link #applyTo(ParticleSpec)} copies the base recipe and replaces only the properties that were written.</p>
 *
 * <p>{@code "enabled": false} is <strong>not</strong> "keep the base value": it is an intentional suppression of the
 * matching effect, and the resolver must not fall through to a lower-priority layer. {@link #disables()} names that
 * distinction so no caller has to re-derive it from a nullable Boolean.</p>
 *
 * @param enabled   whether this override explicitly enables or disables the effect
 * @param particle  the particle identifier, when overridden
 * @param count     the particle count, when overridden
 * @param spread    the positional jitter, when overridden
 * @param velocity  the initial speed, when overridden
 * @param scale     the quad scale, when overridden
 * @param lifetime  the lifetime, when overridden
 * @param gravity   the gravity factor, when overridden
 * @param friction  the friction factor, when overridden
 * @param animation the sprite animation mode, when overridden
 */
public record ParticleSpecOverride(Boolean enabled, String particle, Integer count, Double spread, Double velocity,
                                   Double scale, Integer lifetime, Double gravity, Double friction,
                                   ParticleSpec.Animation animation) {

    /** An override that changes nothing. */
    public static final ParticleSpecOverride EMPTY =
            new ParticleSpecOverride(null, null, null, null, null, null, null, null, null, null);

    public ParticleSpecOverride {
        particle = particle == null || particle.isBlank() ? null : particle;
    }

    /** @return whether this override explicitly disables the matching effect. */
    public boolean disables() {
        return Boolean.FALSE.equals(enabled);
    }

    /** @return whether this override changes any property at all. */
    public boolean isEmpty() {
        return enabled == null && particle == null && count == null && spread == null && velocity == null
                && scale == null && lifetime == null && gravity == null && friction == null && animation == null;
    }

    /**
     * Applies this override on top of a base recipe.
     *
     * <p>Every unspecified property keeps the base value, and the result passes through {@link ParticleSpec}'s
     * clamping exactly like a fully written recipe. A {@code null} base is treated as {@link ParticleSpec#NONE}.</p>
     *
     * @param base the recipe to start from, may be {@code null}
     * @return the resolved recipe, never {@code null}
     */
    public ParticleSpec applyTo(ParticleSpec base) {
        ParticleSpec source = base == null ? ParticleSpec.NONE : base;
        return new ParticleSpec(
                enabled == null ? source.enabled() : enabled,
                particle == null ? source.particle() : particle,
                count == null ? source.count() : count,
                spread == null ? source.spread() : spread,
                velocity == null ? source.velocity() : velocity,
                scale == null ? source.scale() : scale,
                lifetime == null ? source.lifetime() : lifetime,
                gravity == null ? source.gravity() : gravity,
                friction == null ? source.friction() : friction,
                animation == null ? source.animation() : animation);
    }
}
