package com.arg_studios.arg_weaponry.client.bullettrails;

import com.arg_studios.arg_weaponry.weapon.bullettrails.BulletTrailConfig;
import com.arg_studios.arg_weaponry.weapon.bullettrails.BulletTrailDefaults;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * One shot's trail effect: a direct port of Point Blank's {@code TrailEffect}.
 *
 * <p>The reference owns no geometry of its own. {@code launchNext} is called once per tick with the projectile's position
 * and its per-tick velocity; the first call only records the previous sample, every later call creates a
 * {@code TrailParticle} for the step that was just taken. Each particle then draws the ribbon between the previous sample
 * and its own interpolated position, which is why consecutive particles share an edge and the trail is continuous.</p>
 *
 * <p>The same structure is reproduced here: {@link #launchNext(Vec3, Vec3)} keeps {@code previousPosition} and
 * {@code previousVelocity} and returns one {@link BulletTrailParticle} per step, and {@link #render} emits Point Blank's
 * exact quad - the corners come from {@code position + velocity * segmentProgress + side * offset}, the side vector from
 * {@code viewDirection x velocity} with the camera right axis as the reference's own fallback, the width from
 * {@code widthProvider(progress) * 0.5}, the alpha from {@code alphaProvider(progress)} and the texture cell from
 * {@code spriteUVProvider(progress)}.</p>
 *
 * <p>Like the reference, this effect has no colour of its own: the vertices are neutral white, so the texture supplies the
 * tracer's core, gradient, colours and transparency exactly as it was authored, and the per-vertex alpha - the particle's
 * own fade - is the only modulation. A second, wider quad of the same texture and the same UVs is drawn underneath at a low
 * opacity, which restores a restrained glow without a single hardcoded colour: the halo is the texture's own authored
 * falloff, sized and faded by the weapon's {@code halo_width_scale} and {@code halo_alpha} properties
 * ({@link BulletTrailDefaults#HALO_WIDTH_SCALE} and {@link BulletTrailDefaults#HALO_ALPHA} when it declares neither).</p>
 *
 * <p>The width, alpha and UV providers are the reference's {@code FloatInterpolator} and {@code SpriteUVProvider}
 * abstractions. ARG's weapon configuration exposes a width multiplier, a length multiplier and a lifetime, so the providers
 * are built from those: a constant width, a linear fade and the static whole-texture cell, which is what Point Blank's
 * trail effects are configured with.</p>
 */
final class BulletTrail {

    /** The width of a segment at {@code size: 1.0}, in blocks; Point Blank's trail widths are of this order. */
    private static final float BASE_WIDTH = 0.06F;

    /**
     * How the width grows with the distance to the camera.
     *
     * <p>Point Blank samples {@code widthProvider} straight into blocks, which is correct because its trails belong to
     * projectiles seen at short range. An ARG trail is a ray resolved up to a hundred blocks away, where the same world
     * width would shrink below a pixel. The sampled width is therefore multiplied by the distance in reference steps,
     * which keeps the reference's width curve and only maps it onto the screen; no other part of the geometry is touched.
     * </p>
     */
    private static final double WIDTH_REFERENCE_DISTANCE = 3.5D;
    private static final double MAX_WIDTH_SCALE = 16.0D;

    /** The neutral vertex colour: white leaves the texture's own RGBA untouched. */
    private static final int NEUTRAL_COLOR = 0xFFFFFF;

    private static final Vec3 CAMERA_UP = new Vec3(0.0D, 1.0D, 0.0D);

    private final Identifier texture;
    private final TrailInterpolator widthProvider;
    private final TrailInterpolator alphaProvider;
    private final TrailSpriteUVProvider spriteUVProvider;
    private final float durationTicks;
    private final float haloWidthScale;
    private final float haloAlpha;

    private Vec3 previousPosition;
    private Vec3 previousVelocity;

    /**
     * @param texture          the resolved, existing texture; the only source of the trail's appearance
     * @param widthProvider    the width curve, in blocks
     * @param alphaProvider    the alpha curve
     * @param spriteUVProvider the texture cell curve
     * @param durationTicks    how long each segment lives, in ticks; Point Blank's {@code duration}
     * @param haloWidthScale   how wide the halo layer is, as a multiple of the core width
     * @param haloAlpha        the halo layer's opacity, relative to the core's
     */
    BulletTrail(Identifier texture, TrailInterpolator widthProvider, TrailInterpolator alphaProvider,
                TrailSpriteUVProvider spriteUVProvider, float durationTicks, float haloWidthScale, float haloAlpha) {
        this.texture = texture;
        this.widthProvider = widthProvider;
        this.alphaProvider = alphaProvider;
        this.spriteUVProvider = spriteUVProvider;
        this.durationTicks = Math.max(1.0F, durationTicks);
        this.haloWidthScale = haloWidthScale;
        this.haloAlpha = haloAlpha;
    }

    /**
     * Builds the effect a weapon's configuration describes.
     *
     * @param configuration the resolved {@code bullet_trails} entry
     * @param texture       the texture resolved for it
     * @return the effect
     */
    static BulletTrail of(BulletTrailConfig configuration, Identifier texture) {
        return new BulletTrail(texture,
                TrailInterpolator.constant(BASE_WIDTH * configuration.size()),
                TrailInterpolator.linear(1.0F, 0.0F),
                progress -> TrailSpriteUVProvider.STATIC,
                configuration.lifetime() * configuration.length(),
                configuration.haloWidthScale(),
                configuration.haloAlpha());
    }

    /** @return the texture every segment of this effect is drawn with, used to group the draw calls */
    Identifier texture() {
        return this.texture;
    }

    /** @return how long each segment lives, in ticks */
    float durationTicks() {
        return this.durationTicks;
    }

    /**
     * Seeds the previous sample before the first step.
     *
     * <p>Point Blank's projectile exists before its first tick, so its first {@code launchNext} only records a sample and
     * the segment for the first tick of travel is never drawn - at a bullet speed of a few blocks per tick that leaves a
     * gap right in front of the muzzle, and a shot that ends inside the first tick would draw nothing at all. ARG replays a
     * ray that is already resolved, so the sample before the shot is seeded here and the first segment then covers exactly
     * the shot's first step.</p>
     *
     * @param position the point one step behind the shot origin
     * @param velocity the shot's per-tick velocity
     */
    void prime(Vec3 position, Vec3 velocity) {
        this.previousPosition = position;
        this.previousVelocity = velocity;
    }

    /**
     * Point Blank's {@code launchNext}: the first sample only initialises the previous position and velocity, every later
     * sample creates one segment for the step between them.
     *
     * @param position the projectile position at the start of this step
     * @param velocity the step's velocity, in blocks per tick
     * @return the segment to add, or {@code null} while the effect only had its first sample
     */
    BulletTrailParticle launchNext(Vec3 position, Vec3 velocity) {
        BulletTrailParticle particle = null;
        if (this.previousPosition != null) {
            particle = new BulletTrailParticle(this, position, velocity, this.previousPosition,
                    this.previousVelocity);
        }
        this.previousVelocity = velocity;
        this.previousPosition = position;
        return particle;
    }

    /**
     * Point Blank's {@code TrailEffect.render}: one ribbon between the previous sample and this segment's interpolated
     * position, textured and faded, with no tint and no additional layer.
     *
     * @param particle        the segment being drawn
     * @param pose            the current transform
     * @param consumer        the vertex sink
     * @param cameraPos       the camera position
     * @param viewDirection   the camera's forward axis, as the reference takes it from the camera rotation
     * @param progress        the particle's progress, {@code 0..1} over its life
     * @param segmentProgress how far into its own step the segment has grown, {@code 0..1}
     */
    void render(BulletTrailParticle particle, PoseStack.Pose pose, VertexConsumer consumer, Vec3 cameraPos,
                Vec3 viewDirection, float progress, float segmentProgress) {
        float[] uv = this.spriteUVProvider.getSpriteUV(progress);
        float alpha = Mth.clamp(this.alphaProvider.getValue(progress), 0.0F, 1.0F);
        if (alpha <= 0.01F) {
            return;
        }
        double halfWidth = this.widthProvider.getValue(progress) * 0.5D
                * perspectiveScale(cameraPos.distanceTo(widthAnchor(particle)));
        if (halfWidth <= 0.0D) {
            return;
        }
        emit(particle, pose, consumer, cameraPos, viewDirection, segmentProgress, halfWidth, alpha, uv);
    }

    /**
     * @param particle one live segment
     * @return the point the width is measured from: the visible end when the segment is clipped, otherwise its sample
     */
    private static Vec3 widthAnchor(BulletTrailParticle particle) {
        Vec3 clippedStart = particle.clippedStart();
        return clippedStart != null ? clippedStart : particle.position();
    }

    /**
     * Emits the segment: the four corners of the reference's quad, in its order and with its texture mapping, translated
     * into camera-relative space and drawn with neutral white vertices so the texture's own colours and alpha survive.
     *
     * <p>A segment clipped by the weapon's {@code start_distance} carries the boundary point. Its previous end is that
     * boundary, its interpolated head is clamped to it, and every emitted corner is finally projected onto the boundary
     * plane if it fell behind it. The vertex positions themselves therefore respect the configured start distance - the
     * excluded part of the trajectory can never be drawn, whatever the sampling or interpolation state is.</p>
     */
    private void emit(BulletTrailParticle particle, PoseStack.Pose pose, VertexConsumer consumer, Vec3 cameraPos,
                      Vec3 viewDirection, float segmentProgress, double halfWidth, float alpha, float[] uv) {
        Vec3 position = particle.position();
        Vec3 velocity = particle.velocity();
        Vec3 prevPos = particle.prevPos();
        Vec3 prevVelocity = particle.prevVelocity();
        Vec3 clippedStart = particle.clippedStart();
        Vec3 cameraRight = viewDirection.cross(CAMERA_UP);
        Vec3 side = sideVector(viewDirection, velocity, cameraRight);
        Vec3 prevSide = sideVector(viewDirection, prevVelocity, cameraRight);

        // Point Blank's getVerticePos, split into the two centres the quad is built around: the previous end is its
        // sample plus the step it had covered, the head is this sample plus the step covered so far in this tick.
        Vec3 tailCenter;
        if (clippedStart != null) {
            tailCenter = clippedStart;
        } else if (prevPos != null) {
            tailCenter = prevPos.add(prevVelocity == null ? Vec3.ZERO : prevVelocity);
        } else {
            tailCenter = position;
        }
        Vec3 headCenter = position.add(velocity.scale(segmentProgress));

        Vec3 clipUnit = null;
        if (clippedStart != null) {
            clipUnit = unitOrNull(velocity);
            if (clipUnit == null) {
                return;
            }
            // Nothing is visible until the interpolated head has crossed the boundary; before that the quad would be
            // built backwards into the excluded region.
            if (headCenter.subtract(clippedStart).dot(clipUnit) <= 1.0E-6D) {
                return;
            }
        }

        Vec3 bottomLeft = tailCenter.subtract(prevSide.scale(halfWidth));
        Vec3 topLeft = tailCenter.add(prevSide.scale(halfWidth));
        Vec3 bottomRight = headCenter.subtract(side.scale(halfWidth));
        Vec3 topRight = headCenter.add(side.scale(halfWidth));

        if (clippedStart != null) {
            // Final guarantee, independent of the interpolation: no submitted corner may sit before the boundary.
            bottomLeft = notBefore(bottomLeft, clippedStart, clipUnit);
            topLeft = notBefore(topLeft, clippedStart, clipUnit);
            bottomRight = notBefore(bottomRight, clippedStart, clipUnit);
            topRight = notBefore(topRight, clippedStart, clipUnit);
        }

        float u0 = uv[0];
        float v0 = uv[1];
        float u1 = uv[2];
        float v1 = uv[3];
        int red = (NEUTRAL_COLOR >> 16) & 0xFF;
        int green = (NEUTRAL_COLOR >> 8) & 0xFF;
        int blue = NEUTRAL_COLOR & 0xFF;
        int packedAlpha = Mth.clamp(Math.round(alpha * 255.0F), 0, 255);

        // The halo first, so the sharp core is drawn over it. It is the very same texture, sampled with the very same
        // UVs and drawn with the same neutral white vertices - only its width and its opacity differ - so the glow is
        // the texture's own authored colour and alpha falloff, never a tint added in Java. Both come from the weapon's
        // own bullet_trails entry.
        float haloAlpha = alpha * this.haloAlpha;
        if (this.haloAlpha > 0.0F && this.haloWidthScale > 1.0F && haloAlpha > 0.004F) {
            double haloHalfWidth = halfWidth * this.haloWidthScale;
            int packedHalo = Mth.clamp(Math.round(haloAlpha * 255.0F), 0, 255);
            Vec3 haloBottomLeft = tailCenter.subtract(prevSide.scale(haloHalfWidth));
            Vec3 haloTopLeft = tailCenter.add(prevSide.scale(haloHalfWidth));
            Vec3 haloBottomRight = headCenter.subtract(side.scale(haloHalfWidth));
            Vec3 haloTopRight = headCenter.add(side.scale(haloHalfWidth));
            if (clippedStart != null) {
                haloBottomLeft = notBefore(haloBottomLeft, clippedStart, clipUnit);
                haloTopLeft = notBefore(haloTopLeft, clippedStart, clipUnit);
                haloBottomRight = notBefore(haloBottomRight, clippedStart, clipUnit);
                haloTopRight = notBefore(haloTopRight, clippedStart, clipUnit);
            }
            quad(consumer, pose, cameraPos, haloTopRight, haloBottomRight, haloBottomLeft, haloTopLeft, u0, v0, u1, v1,
                    red, green, blue, packedHalo);
        }

        quad(consumer, pose, cameraPos, topRight, bottomRight, bottomLeft, topLeft, u0, v0, u1, v1, red, green, blue,
                packedAlpha);
    }

    /**
     * Emits one quad in Point Blank's vertex order: top right, bottom right, bottom left, top left.
     */
    private static void quad(VertexConsumer consumer, PoseStack.Pose pose, Vec3 cameraPos, Vec3 topRight,
                             Vec3 bottomRight, Vec3 bottomLeft, Vec3 topLeft, float u0, float v0, float u1, float v1,
                             int red, int green, int blue, int alpha) {
        vertex(consumer, pose, topRight, cameraPos, u1, v1, red, green, blue, alpha);
        vertex(consumer, pose, bottomRight, cameraPos, u1, v0, red, green, blue, alpha);
        vertex(consumer, pose, bottomLeft, cameraPos, u0, v0, red, green, blue, alpha);
        vertex(consumer, pose, topLeft, cameraPos, u0, v1, red, green, blue, alpha);
    }

    /**
     * @param vertex   one corner of the quad
     * @param boundary the start-distance boundary point
     * @param unit     the shot direction
     * @return the corner, moved onto the boundary plane when it lies before it
     */
    private static Vec3 notBefore(Vec3 vertex, Vec3 boundary, Vec3 unit) {
        double behind = vertex.subtract(boundary).dot(unit);
        return behind >= 0.0D ? vertex : vertex.subtract(unit.scale(behind));
    }

    /**
     * @param vector a direction that may be degenerate
     * @return the unit vector, or {@code null} when it has no usable direction
     */
    private static Vec3 unitOrNull(Vec3 vector) {
        if (vector == null) {
            return null;
        }
        double lengthSqr = vector.lengthSqr();
        return lengthSqr < 1.0E-8D ? null : vector.scale(1.0D / Math.sqrt(lengthSqr));
    }

    /**
     * The reference's side vector: perpendicular to the view and to the motion, so the quad faces the camera while it
     * follows the bullet. When a shot flies straight away from the viewer that cross product collapses and Point Blank
     * falls back to the camera right axis; its own {@code 1.0E-5} test is applied to the cross product itself here, so the
     * fallback also triggers for near-aligned shots and never yields a non-finite vector.
     *
     * @param viewDirection the camera's forward axis
     * @param velocity      the velocity of the end being placed
     * @param cameraRight   the camera right axis, the reference's fallback
     * @return the unit side vector
     */
    private static Vec3 sideVector(Vec3 viewDirection, Vec3 velocity, Vec3 cameraRight) {
        if (velocity == null) {
            return cameraRight;
        }
        Vec3 side = viewDirection.cross(velocity);
        double lengthSqr = side.lengthSqr();
        if (!(lengthSqr > 1.0E-5D) || !isFinite(side)) {
            return cameraRight;
        }
        return side.scale(1.0D / Math.sqrt(lengthSqr));
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, Vec3 point, Vec3 cameraPos, float u,
                               float v, int red, int green, int blue, int alpha) {
        consumer.addVertex(pose,
                        (float) (point.x - cameraPos.x),
                        (float) (point.y - cameraPos.y),
                        (float) (point.z - cameraPos.z))
                .setUv(u, v)
                .setColor(red, green, blue, alpha)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setNormal(pose, 0.0F, 1.0F, 0.0F)
                .setLight(LightCoordsUtil.FULL_BRIGHT);
    }

    /**
     * @param distance the distance from the camera to the segment, in blocks
     * @return the factor that maps the reference's world width onto the screen at that distance
     */
    private static double perspectiveScale(double distance) {
        return Mth.clamp(distance / WIDTH_REFERENCE_DISTANCE, 1.0D, MAX_WIDTH_SCALE);
    }

    private static boolean isFinite(Vec3 vector) {
        return Double.isFinite(vector.x) && Double.isFinite(vector.y) && Double.isFinite(vector.z);
    }
}
