package com.arg_studios.arg_weaponry.weapon.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;

/**
 * The landing replay: after a standing jump lands, the movement layer must hand the pose back to the idle base.
 *
 * <h2>The bug</h2>
 * <p>A touch-down enters {@link LocomotionState#STANDING}, where the idle clip owns the pose. The layer used to keep the
 * <em>airborne</em> pose as {@code frozenPose} for that state. The landing reaction's release blends into the current ground
 * pose, so it blended back into the jump pose: after the reaction the weapon visibly rose into {@code jump_start}/{@code
 * jump_loop} again before the overlay faded out. The fix uses the idle base pose for a touch-down, so the release settles
 * on idle; a take-off still starts from the same base through the normal jump path.</p>
 *
 * <p>The synthetic landing clip is deliberately long and ends at the airborne hold, which is the worst case for the old
 * release. If the layer keeps the jump pose, the end of the clip returns to that hold; with the fix it must be idle.</p>
 */
class MovementLayerLandingReplayTest {

    private static final double TICK = 0.05;
    private static final double IDLE_Y = 0.6;

    @Test
    void theLandingReleaseSettlesOnIdleInsteadOfTheAirbornePose() {
        MovementLayer layer = layerWithLongLanding();
        WeaponPose base = basePose(IDLE_Y);
        feedStanding(layer, base, 6);
        feedJump(layer, 10, 0.42);

        assertEquals(LocomotionState.OFF_GROUND, layer.state());
        assertEquals(2.0, rootY(layer), 0.02, "the jump loop is holding the authored airborne height before the fall");

        // Touch down and let the whole landing reaction play. The release is the last 0.12 s of the clip. One extra tick
        // past the clip length is the tick the reaction is cleared on; the overlay's own fade follows after it.
        feedStanding(layer, base, 21);

        assertEquals(LocomotionState.STANDING, layer.state());
        assertNull(layer.activeLandingClip(), "the landing reaction has finished");
        // The reaction contributes only a delta now, so the pose the player sees is base + layer. It must settle on the idle
        // height, never on the airborne hold the clip was authored to end at.
        assertEquals(IDLE_Y, composedRootY(layer, base), 0.15,
                "the release must return to the idle base, not to the airborne pose the jump ended on");
    }

    @Test
    void aNewJumpStillStartsWithJumpStartAfterALanding() {
        MovementLayer layer = layerWithLongLanding();
        WeaponPose base = basePose(IDLE_Y);
        feedStanding(layer, base, 6);
        feedJump(layer, 10, 0.42);
        feedStanding(layer, base, 28);

        // The next genuine take-off is a fresh airborne period: its clock starts at zero again and the first pose is
        // jump_start, not a resumed or replayed landing tail.
        layer.update(standingJump(0.42), TICK, true, false, false, base);

        assertEquals(LocomotionState.OFF_GROUND, layer.state(), "a real jump still leaves the ground");
        WeaponPose pose = layer.pose(0.0);
        assertEquals("anim.model.jump_start", pose.animationName(),
                "the new take-off plays jump_start once more");
        assertTrue(rootY(layer) < 1.0, "the first take-off frame is not the old landing/jump hold; got " + rootY(layer));
    }

    @Test
    void theMovementLayerHandsThePoseBackToIdleAfterTheLanding() {
        MovementLayer layer = layerWithLongLanding();
        WeaponPose base = basePose(IDLE_Y);
        feedStanding(layer, base, 6);
        feedJump(layer, 10, 0.42);
        feedStanding(layer, base, 24);

        // The landing clip is over and the overlay's fade-out is over: standing contributes no movement pose at all, so
        // the idle base clip is the only thing drawing the weapon.
        assertEquals(LocomotionState.STANDING, layer.state());
        assertNull(layer.pose(0.0), "no landing or jump pose survives the return to idle");
    }

    private static void feedStanding(MovementLayer layer, WeaponPose base, int ticks) {
        for (int tick = 0; tick < ticks; tick++) {
            layer.update(MovementState.STILL, TICK, true, false, false, base);
        }
    }

    private static void feedJump(MovementLayer layer, int ticks, double verticalVelocity) {
        MovementState jump = standingJump(verticalVelocity);
        for (int tick = 0; tick < ticks; tick++) {
            layer.update(jump, TICK, true, false, false, basePose(IDLE_Y));
        }
    }

    private static MovementState standingJump(double verticalVelocity) {
        return MovementState.of(0.0, 0.0, false, true, LocomotionIntent.NONE, verticalVelocity);
    }

    private static double rootY(MovementLayer layer) {
        WeaponPose pose = layer.pose(0.0);
        return pose == null ? Double.NaN : pose.bone("base").position().y();
    }

    /** The pose a renderer composes: the layer delta over the idle base, or the base alone when the layer is done. */
    private static double composedRootY(MovementLayer layer, WeaponPose base) {
        WeaponPose pose = layer.pose(0.0);
        double baseY = base.bone("base").position().y();
        return pose == null ? baseY : pose.bone("base").position().y() + baseY;
    }

    private static WeaponPose basePose(double rootY) {
        return new WeaponPose("anim.model.idle", 0.0,
                Map.of("base", new SampledBone("base", Vec3.ZERO, new Vec3(0.0F, (float) rootY, 0.0F), null)),
                List.of());
    }

    private static MovementLayer layerWithLongLanding() {
        Map<String, BedrockAnimation> clips = new LinkedHashMap<>();
        clips.put(MovementLayer.JUMP_START, ramp("jump_start", 0.4, LoopMode.ONCE,
                Map.of(0.0, 0.0F, 0.4, 2.0F)));
        clips.put(MovementLayer.JUMP_LOOP, ramp("jump_loop", 0.4, LoopMode.LOOP,
                Map.of(0.0, 2.0F, 0.4, 2.0F)));
        // A long reaction whose final frame is the airborne hold. The old release therefore went back to y=2; the fixed
        // release must blend it down to the idle y=0.6 over the last LAND_RELEASE_SECONDS.
        clips.put(MovementLayer.LAND, ramp("land", 1.0, LoopMode.ONCE,
                Map.of(0.0, 2.0F, 0.2, -1.0F, 0.85, 2.0F, 1.0, 2.0F)));
        MovementLayer layer = new MovementLayer();
        layer.bind(new AnimationFile(new ResourceId("arg_pack", "landing_replay"), "", clips));
        return layer;
    }

    private static BedrockAnimation ramp(String suffix, double length, LoopMode loop, Map<Double, Float> keys) {
        List<Keyframe> frames = keys.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> Keyframe.plain(entry.getKey(), new Vec3(0.0F, entry.getValue(), 0.0F)))
                .toList();
        return new BedrockAnimation("anim.model." + suffix, length, loop,
                Map.of("base", new BoneAnimation("base", null,
                        new AnimationChannel.Keyframed(frames), null)));
    }
}
