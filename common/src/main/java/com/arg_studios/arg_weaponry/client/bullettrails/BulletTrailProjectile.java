package com.arg_studios.arg_weaponry.client.bullettrails;

import net.minecraft.world.phys.Vec3;

/**
 * The virtual projectile that feeds a {@link BulletTrail}: the ARG counterpart of the client half of Point Blank's
 * {@code SlowProjectile}.
 *
 * <p>Point Blank drives a trail from a real projectile entity, which calls {@code launchNext(position, getDeltaMovement())}
 * once per client tick for every active trail effect. ARG has no projectile, so this class replays the authoritative
 * hitscan ray as a straight flight at a constant speed and makes exactly that call each tick: the same position semantics
 * (the sample at the start of the step) and the same velocity semantics (this tick's displacement, in blocks).</p>
 *
 * <p>The flight ends at the authoritative endpoint, never beyond it: the last step is shortened to the remaining distance,
 * which is the counterpart of the reference's projectile being stopped by the collision it hit. The segments that already
 * exist are not touched - they finish their own lifetimes after the projectile is gone, exactly as in the reference.</p>
 *
 * <p>The flight starts at the barrel rather than at the eye. The payload carries the eye-origin ray the server resolved,
 * while a Point Blank projectile is spawned at the muzzle; ARG has no viewmodel-space muzzle in the payload, so a fixed
 * barrel offset is applied to the origin and the flight is aimed at the authoritative endpoint. The trajectory therefore
 * ends exactly on the hit, and a first-person shot is not collapsed onto the crosshair axis.</p>
 *
 * <p>The weapon's {@code start_distance} is applied here, as a purely visual cut: the projectile still samples the whole
 * flight, but a step that lies entirely inside the start distance is not turned into a visible segment, and the step that
 * straddles the boundary hands the effect the boundary point so the segment is clipped rather than dropped. Nothing about
 * the ray, its origin or its endpoint changes.</p>
 */
final class BulletTrailProjectile {

    /**
     * The sampled speed of the visual projectile, in blocks per tick.
     *
     * <p>The reference takes this from the projectile's own velocity, which ARG's weapon definitions do not carry because
     * their shots are hitscan. One documented value is used for every weapon so that the trail's emission rate - one
     * segment per tick - and its flight time match the reference's behaviour.</p>
     */
    static final double BLOCKS_PER_TICK = 4.0D;

    /** The distance below which a step counts as complete, in blocks. */
    private static final double EPSILON = 1.0E-4D;

    /** Where the visual origin sits relative to the eye: to the right, below and in front of it, in blocks. */
    private static final double MUZZLE_RIGHT = 0.28D;
    private static final double MUZZLE_DOWN = 0.20D;
    private static final double MUZZLE_FORWARD = 0.45D;

    private static final Vec3 WORLD_UP = new Vec3(0.0D, 1.0D, 0.0D);

    private final BulletTrail effect;
    private final Vec3 origin;
    private final Vec3 direction;
    private final double length;
    private final double startDistance;

    private Vec3 position;
    private double travelled;
    private boolean finished;

    /**
     * @param effect        the trail effect this projectile feeds
     * @param start         the authoritative ray start, in world coordinates
     * @param end           the authoritative ray end, in world coordinates
     * @param startDistance how far from the muzzle the visible trail begins, in blocks
     */
    BulletTrailProjectile(BulletTrail effect, Vec3 start, Vec3 end, float startDistance) {
        this.effect = effect;
        Vec3 ray = end.subtract(start);
        Vec3 unit = ray.lengthSqr() < 1.0E-8D ? new Vec3(0.0D, 0.0D, 1.0D) : ray.normalize();
        Vec3 muzzle = start.add(lateralOffset(unit));
        Vec3 flight = end.subtract(muzzle);
        double distance = flight.length();
        this.direction = distance < 1.0E-4D ? unit : flight.scale(1.0D / distance);
        this.length = Math.max(EPSILON, distance);
        this.origin = muzzle;
        this.startDistance = Math.max(0.0D, startDistance);
        this.position = this.origin;
        // The sample before the shot, so that the first step of the flight is drawn as a segment of its own.
        Vec3 firstStep = this.direction.scale(Math.min(BLOCKS_PER_TICK, this.length));
        this.effect.prime(this.origin.subtract(firstStep), firstStep);
    }

    /**
     * Advances the projectile by one tick and asks the effect for the segment of that step, which is the order the
     * reference uses: it launches the step, then the projectile moves.
     *
     * <p>Every step still reaches the effect, so its previous sample advances exactly like the reference's; only the
     * result is filtered by the start distance. A step that lies entirely inside it yields no segment, and the step that
     * crosses the boundary yields a segment clipped to the boundary point.</p>
     *
     * @return the segment to draw, or {@code null} when the flight is over or the step is still inside the start distance
     */
    BulletTrailParticle tick() {
        if (this.finished) {
            return null;
        }
        double remaining = this.length - this.travelled;
        if (remaining <= EPSILON) {
            this.finished = true;
            return null;
        }
        double stepStart = this.travelled;
        double stepLength = Math.min(BLOCKS_PER_TICK, remaining);
        double stepEnd = stepStart + stepLength;
        Vec3 step = this.direction.scale(stepLength);
        BulletTrailParticle particle = this.effect.launchNext(this.position, step);
        this.position = this.position.add(step);
        this.travelled = stepEnd;
        if (this.length - this.travelled <= EPSILON) {
            this.finished = true;
        }
        if (particle == null) {
            return null;
        }
        if (stepEnd <= this.startDistance + EPSILON) {
            // Entirely inside the start distance: sampled, but not visible.
            return null;
        }
        if (stepStart < this.startDistance - EPSILON) {
            // Straddles the boundary: clip the previous end onto it instead of dropping the whole segment.
            particle.clipStart(this.origin.add(this.direction.scale(this.startDistance)));
        }
        return particle;
    }

    /** @return whether the flight has reached the authoritative endpoint */
    boolean isFinished() {
        return this.finished;
    }

    /**
     * @param unit the unit direction of the shot
     * @return the barrel offset added to the flight's origin, in blocks
     */
    private static Vec3 lateralOffset(Vec3 unit) {
        Vec3 right = unit.cross(WORLD_UP);
        right = right.lengthSqr() < 1.0E-6D ? new Vec3(1.0D, 0.0D, 0.0D) : right.normalize();
        return right.scale(MUZZLE_RIGHT).add(WORLD_UP.scale(-MUZZLE_DOWN)).add(unit.scale(MUZZLE_FORWARD));
    }
}
