package com.arg_studios.arg_weaponry.weapon.animation;

import com.arg_studios.arg_weaponry.weapon.molang.MolangScript;

/**
 * What one particle keyframe asks to spawn, after its {@code pre_effect_script} has been evaluated.
 *
 * <h2>How a script affects a particle</h2>
 * <p>Bedrock's {@code pre_effect_script} runs Molang before the particle is created and sets {@code variable.*} values
 * the particle then reads. This engine has no Molang interpreter inside a particle's own definition, so the values the
 * script sets affect the spawn itself, which is the part of a particle an emitter can influence here:</p>
 * <table border="1">
 *   <caption>Variables a particle keyframe's script may set</caption>
 *   <tr><th>variable</th><th>default</th><th>effect</th></tr>
 *   <tr><td>{@code count}</td><td>1</td><td>how many particles are spawned, clamped to {@code 1..}{@value #MAX_COUNT}</td></tr>
 *   <tr><td>{@code ox}, {@code oy}, {@code oz}</td><td>0</td><td>offset from the locator, in blocks, turned by the
 *       locator's animated rotation and scaled by its animated scale</td></tr>
 *   <tr><td>{@code vx}, {@code vy}, {@code vz}</td><td>0</td><td>the particle's initial velocity, in blocks per tick,
 *       turned and scaled the same way</td></tr>
 * </table>
 *
 * <p>Every value is clamped to a sane range, so a script that sets {@code count = 100000} or a velocity of a million
 * blocks per tick spawns a bounded number of ordinary particles instead. A keyframe with no script, or whose script
 * does not evaluate, uses {@link #DEFAULT}.</p>
 *
 * @param count     how many particles to spawn
 * @param offsetX   the offset from the locator along its local X, in blocks
 * @param offsetY   the offset from the locator along its local Y, in blocks
 * @param offsetZ   the offset from the locator along its local Z, in blocks
 * @param velocityX the initial velocity along the locator's local X, in blocks per tick
 * @param velocityY the initial velocity along the locator's local Y, in blocks per tick
 * @param velocityZ the initial velocity along the locator's local Z, in blocks per tick
 */
public record ParticleKeyframeSpawn(int count, double offsetX, double offsetY, double offsetZ, double velocityX,
                                    double velocityY, double velocityZ) {

    /** The most particles one keyframe may spawn. */
    public static final int MAX_COUNT = 32;

    /** The largest offset or velocity a script may ask for, in blocks. */
    public static final double MAX_OFFSET = 8.0;

    /** The largest velocity a script may ask for, in blocks per tick. */
    public static final double MAX_VELOCITY = 8.0;

    /** What a keyframe with no script (or an unusable one) spawns: one particle, no offset, no velocity. */
    public static final ParticleKeyframeSpawn DEFAULT = new ParticleKeyframeSpawn(1, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);

    public ParticleKeyframeSpawn {
        count = Math.max(1, Math.min(MAX_COUNT, count));
    }

    /**
     * Reads the spawn parameters out of an evaluated script.
     *
     * @param script the evaluation result, may be {@code null} or invalid
     * @return the parameters; {@link #DEFAULT} when nothing usable was assigned
     */
    public static ParticleKeyframeSpawn from(MolangScript.Result script) {
        if (script == null || !script.isValid() || script.variables().isEmpty()) {
            return DEFAULT;
        }
        int count = (int) Math.round(clamp(script.number("count", 1.0), 1.0, MAX_COUNT));
        return new ParticleKeyframeSpawn(count,
                clamp(script.number("ox", 0.0), -MAX_OFFSET, MAX_OFFSET),
                clamp(script.number("oy", 0.0), -MAX_OFFSET, MAX_OFFSET),
                clamp(script.number("oz", 0.0), -MAX_OFFSET, MAX_OFFSET),
                clamp(script.number("vx", 0.0), -MAX_VELOCITY, MAX_VELOCITY),
                clamp(script.number("vy", 0.0), -MAX_VELOCITY, MAX_VELOCITY),
                clamp(script.number("vz", 0.0), -MAX_VELOCITY, MAX_VELOCITY));
    }

    private static double clamp(double value, double minimum, double maximum) {
        if (!Double.isFinite(value)) {
            return 0.0;
        }
        return Math.max(minimum, Math.min(maximum, value));
    }
}
