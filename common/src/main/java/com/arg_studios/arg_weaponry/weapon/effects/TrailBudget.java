package com.arg_studios.arg_weaponry.weapon.effects;

/**
 * The two per-shot limits of a trail: total sampled length and total particles.
 *
 * <p>A hitscan ray can cross more than one underwater segment (a pool, an air gap and a second pool). The length limit is a
 * property of the <em>shot</em>, not of one segment, so it has to be shared by the segments. This small object carries the
 * shared state and keeps the arithmetic in one place instead of scattering mutable counters through the adapter.</p>
 *
 * <p>It is used on the server thread only and is not thread-safe by design.</p>
 */
public final class TrailBudget {

    private final EffectBudget particles;
    private double remainingLength;

    /**
     * @param maxParticles  the particle budget of the shot
     * @param maxTrailLength the total sampled length of the shot, in blocks
     */
    public TrailBudget(int maxParticles, double maxTrailLength) {
        this.particles = new EffectBudget(maxParticles);
        this.remainingLength = Double.isFinite(maxTrailLength) ? Math.max(0.0D, maxTrailLength) : 0.0D;
    }

    /** @return the remaining particle budget. */
    public int remainingParticles() {
        return particles.remaining();
    }

    /** @return the remaining sampled length, in blocks. */
    public double remainingLength() {
        return remainingLength;
    }

    /**
     * @param length the segment length
     * @return how much of the segment may still be sampled
     */
    public double clampLength(double length) {
        if (!(length > 0.0D)) {
            return 0.0D;
        }
        return Math.min(length, remainingLength);
    }

    /**
     * Records that a segment of the given length was sampled.
     *
     * @param length the sampled length
     */
    public void consumeLength(double length) {
        if (length > 0.0D) {
            remainingLength = Math.max(0.0D, remainingLength - length);
        }
    }

    /**
     * @param requested the number of particles a spawn point needs
     * @return how many particles may be used
     */
    public int consumeParticles(int requested) {
        return particles.consumeUpTo(requested);
    }

    /** @return whether nothing else can be spawned for this shot. */
    public boolean exhausted() {
        return particles.exhausted() || remainingLength <= 0.0D;
    }
}
