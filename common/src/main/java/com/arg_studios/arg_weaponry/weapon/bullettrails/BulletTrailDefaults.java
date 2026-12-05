package com.arg_studios.arg_weaponry.weapon.bullettrails;

/**
 * The Java defaults of the bullet-trail feature.
 *
 * <p>Every value a weapon may leave out of its {@code advanced_features → bullet_trails} entry lives here, and
 * {@link BulletTrailConfig} reads them from this one place, so changing a default is a one-line edit that never touches
 * the JSON parser. These are defaults, not limits: a content pack overrides each of them per weapon, and the accepted
 * ranges stay with the validation in {@link BulletTrailConfig}.</p>
 */
public final class BulletTrailDefaults {

    public static final boolean ENABLED = true;
    public static final String TYPE = "tracer";
    public static final int LIFETIME = 3;
    public static final String TEXTURE = "arg_weaponry:textures/effects/tracers/default_tracer.png";
    public static final float SIZE = 1.0F;

    public static final float LENGTH = 1.0F;

    /**
     * How far from the muzzle the visible trail begins, in Minecraft world blocks.
     *
     * <p>It is a distance along the shot measured in blocks and nothing else: {@code 0} starts the trail at the muzzle,
     * {@code 1} one block out, {@code 10} ten blocks out and {@code 25} twenty-five blocks out. There is no conversion to
     * pixels, screen percentages or normalised units anywhere in the renderer, and the value only hides the first part of
     * the trail - the shot, its hit point and its damage are never touched.</p>
     */
    public static final float START_DISTANCE = 7.0F;

    /**
     * The width of the halo layer, as a multiple of the core width; the default of the {@code halo_width_scale} property.
     *
     * <p>The halo is a second quad of the same texture, wider and fainter, so the glow is shaped entirely by the
     * texture's own alpha falloff. {@code 1.0} disables the layer; the default stays narrow enough that the tracer reads
     * as a sharp core with a soft edge rather than a wide beam. A weapon overrides it with {@code halo_width_scale}.</p>
     */
    public static final float HALO_WIDTH_SCALE = 2.2F;

    /**
     * The halo's opacity relative to the core's, in {@code 0..1}; the default of the {@code halo_alpha} property.
     *
     * <p>It is deliberately low and multiplies the particle's own fade, so the halo disappears with the segment. {@code 0}
     * turns the layer off without touching the core. A weapon overrides it with {@code halo_alpha}.</p>
     */
    public static final float HALO_ALPHA = 0.30F;

    private BulletTrailDefaults() {
    }
}
