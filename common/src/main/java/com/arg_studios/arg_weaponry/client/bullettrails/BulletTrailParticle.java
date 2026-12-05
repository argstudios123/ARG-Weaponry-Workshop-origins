package com.arg_studios.arg_weaponry.client.bullettrails;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * One step of a trail: a direct port of Point Blank's {@code TrailEffect.TrailParticle}, which itself extends the
 * {@code EffectParticles.EffectParticle} base.
 *
 * <p>It stores the sample the step started from ({@code prevPos}, {@code prevVelocity}) and the sample it started at
 * ({@code position}, {@code velocity}), then ages exactly as the reference does: {@code age} advances once per tick,
 * {@code progress} is {@code (age + partialTick) / lifetime} clamped like the reference clamps it, and the particle is
 * removed once {@code age} reaches its lifetime, which is Point Blank's {@code ticks(duration) + delay} with ARG's zero
 * delay.</p>
 *
 * <p>The one piece of per-particle state the reference keeps is {@code segmentProgress}: on every frame it either grows to
 * the render partial tick or pins to {@code 1}, so the segment sweeps out its own step during the tick it was created in and
 * stays complete afterwards. That is the reference's moving head, and it is reproduced verbatim.</p>
 */
final class BulletTrailParticle {

    private final BulletTrail effect;
    private final Vec3 position;
    private final Vec3 velocity;
    private final Vec3 prevPos;
    private final Vec3 prevVelocity;
    private final int lifetime;

    private Vec3 clippedStart;
    private float segmentProgress;
    private int age;

    /**
     * @param effect       the effect that created this step, which owns the providers and the duration
     * @param position     where the step starts, in world coordinates
     * @param velocity     the step's velocity, in blocks per tick
     * @param prevPos      where the previous step started, in world coordinates
     * @param prevVelocity the previous step's velocity, in blocks per tick
     */
    BulletTrailParticle(BulletTrail effect, Vec3 position, Vec3 velocity, Vec3 prevPos, Vec3 prevVelocity) {
        this.effect = effect;
        this.position = position;
        this.velocity = velocity;
        this.prevPos = prevPos;
        this.prevVelocity = prevVelocity;
        // The reference truncates its millisecond duration into ticks; ARG's duration is already in ticks.
        this.lifetime = Math.max(1, (int) effect.durationTicks());
    }

    /** @return the texture this step is drawn with, used to group the draw calls */
    Identifier texture() {
        return this.effect.texture();
    }

    /** @return where this step starts, in world coordinates */
    Vec3 position() {
        return this.position;
    }

    /** @return this step's velocity, in blocks per tick */
    Vec3 velocity() {
        return this.velocity;
    }

    /** @return where the previous step started, in world coordinates */
    Vec3 prevPos() {
        return this.prevPos;
    }

    /** @return the previous step's velocity, in blocks per tick */
    Vec3 prevVelocity() {
        return this.prevVelocity;
    }

    /**
     * Records where the visible part of this segment starts, when the trail's start distance falls inside it.
     *
     * <p>The reference always draws a segment from the previous sample; ARG clips that end onto the {@code start_distance}
     * boundary instead of discarding the segment, so the first visible piece begins exactly where the configuration asks
     * and still joins the next segment.</p>
     *
     * @param point the boundary point, in world coordinates
     */
    void clipStart(Vec3 point) {
        this.clippedStart = point;
    }

    /** @return where the visible part of this segment starts, or {@code null} when it starts at its own sample */
    Vec3 clippedStart() {
        return this.clippedStart;
    }

    /** Ages the particle by one tick; the store calls this once per client tick. */
    void tick() {
        this.age++;
    }

    /**
     * @return whether the particle still exists; vanilla removes a particle once its age reaches its lifetime, which is
     *         what the reference relies on
     */
    boolean isAlive() {
        return this.age < this.lifetime;
    }

    /**
     * The reference's {@code getProgress}.
     *
     * @param partialTick the render partial tick, {@code 0..1}
     * @return the particle's progress, clamped to {@code -1..1} exactly as the reference clamps it
     */
    float progress(float partialTick) {
        return Mth.clamp((this.age + partialTick) / (float) this.lifetime, -1.0F, 1.0F);
    }

    /**
     * The reference's {@code TrailParticle.renderEffect}: it advances the monotonic segment progress and hands the
     * particle's geometry and progress to the effect.
     *
     * @param pose          the current transform
     * @param consumer      the vertex sink
     * @param cameraPos     the camera position
     * @param viewDirection the camera's forward axis
     * @param partialTick   the render partial tick, {@code 0..1}
     */
    void render(PoseStack.Pose pose, VertexConsumer consumer, Vec3 cameraPos, Vec3 viewDirection, float partialTick) {
        float progress = this.progress(partialTick);
        if (this.segmentProgress < partialTick) {
            this.segmentProgress = partialTick;
        } else {
            this.segmentProgress = 1.0F;
        }
        this.effect.render(this, pose, consumer, cameraPos, viewDirection, progress, this.segmentProgress);
    }
}
