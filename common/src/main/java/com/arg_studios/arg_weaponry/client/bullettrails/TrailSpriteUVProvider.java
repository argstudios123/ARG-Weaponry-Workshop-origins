package com.arg_studios.arg_weaponry.client.bullettrails;

/**
 * The texture cell a trail segment samples: the ARG counterpart of Point Blank's {@code SpriteUVProvider}.
 *
 * <p>Point Blank resolves a {@code float[]{uMin, vMin, uMax, vMax}} per particle progress, which lets one texture animate
 * through a sprite sheet over the particle's life. ARG's tracer textures are single cells, so the provider is the
 * reference's own {@code StaticSpriteUVProvider}: every progress maps to the whole texture.</p>
 */
@FunctionalInterface
interface TrailSpriteUVProvider {

    /** The whole texture, exactly what {@code SpriteUVProvider.getSpriteUV(0, 1, 1)} returns. */
    float[] STATIC = {0.0F, 0.0F, 1.0F, 1.0F};

    /**
     * @param progress the particle's progress, {@code 0..1} over its life
     * @return {@code {uMin, vMin, uMax, vMax}}
     */
    float[] getSpriteUV(float progress);
}
