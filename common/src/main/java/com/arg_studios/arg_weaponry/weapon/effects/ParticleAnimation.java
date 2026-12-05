package com.arg_studios.arg_weaponry.weapon.effects;

/**
 * Maps a particle's age onto a sprite-sequence position.
 *
 * <p>Minecraft's {@code SpriteSet#get(index, max)} maps an index onto the sequence with
 * {@code index * (size - 1) / max}. The vanilla {@code setSpriteFromAge(sprites)} helper passes the lifetime as
 * {@code max}, so an age of {@code lifetime - 1} only reaches {@code (size - 1) * (lifetime - 1) / lifetime} and the last
 * frame is never displayed. Passing {@code lifetime - 1} as {@code max} makes the final age map exactly onto the final
 * frame.</p>
 *
 * <p>The mapping is strictly monotonic and never wraps, so a particle walks its sequence once and is then removed by its
 * lifetime. This class is pure, which lets the frame coverage be verified without a game client.</p>
 */
public final class ParticleAnimation {

    private ParticleAnimation() {
    }

    /**
     * @param index the index to pass to {@code SpriteSet#get(int, int)}
     * @param max   the modulus to pass to {@code SpriteSet#get(int, int)}
     */
    public record Step(int index, int max) {
    }

    /**
     * @param age      the particle's current age
     * @param lifetime its lifetime in ticks
     * @return the arguments for {@code SpriteSet#get(int, int)}
     */
    public static Step step(int age, int lifetime) {
        int last = Math.max(1, lifetime - 1);
        return new Step(Math.max(0, Math.min(age, last)), last);
    }

    /**
     * Mirrors the sprite-set mapping, for tests and diagnostics.
     *
     * @param age        the particle's current age
     * @param lifetime   its lifetime in ticks
     * @param frameCount how many sprites the sequence contains
     * @return the frame index in {@code [0, frameCount - 1]}
     */
    public static int frame(int age, int lifetime, int frameCount) {
        if (frameCount <= 1) {
            return 0;
        }
        Step step = step(age, lifetime);
        return Math.min(frameCount - 1, step.index() * (frameCount - 1) / step.max());
    }
}
