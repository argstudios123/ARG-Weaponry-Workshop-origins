package com.arg_studios.arg_weaponry.weapon.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;

/**
 * The standing jump: the airborne vertical response must settle onto the idle base pose, not onto the authored jump hold.
 *
 * <h2>Why standing was different</h2>
 * <p>The movement layer deliberately contributes no pose in {@link LocomotionState#STANDING} - the weapon's idle base clip
 * owns it. A jump from a standstill therefore had no carry pose: the layer's own {@code frozenPose} was null on first entry,
 * or a stale walk pose from before the player stopped. With no carry the vertical response was skipped and the authored
 * {@code jump_loop} hold lifted the weapon for the whole jump. The controller now supplies the base pose for the tick, and a
 * jump that leaves {@code STANDING} uses it as the carry.</p>
 *
 * <p>The clips are synthetic so the values are unambiguous: the idle base is at {@code y = 0.6}, the walk pose at
 * {@code y = 5}, and the authored airborne hold at {@code y = 2}. A correct standing jump ends at {@code 0.6}; the old path
 * ends at {@code 2.0} (no carry) or {@code 5.0} (stale walk carry).</p>
 */
class MovementLayerStandingJumpTest {

    private static final double TICK = 0.05;
    private static final double IDLE_Y = 0.6;
    private static final double WALK_Y = 5.0;

    @Test
    void aStandingJumpSettlesOntoTheIdlePoseInsteadOfTheAuthoredHold() {
        MovementLayer layer = standingLayer();
        WeaponPose base = basePose(IDLE_Y);
        for (int tick = 0; tick < 6; tick++) {
            layer.update(MovementState.STILL, TICK, true, false, false, base);
        }
        assertEquals(LocomotionState.STANDING, layer.state());

        for (int tick = 0; tick < 3; tick++) {
            layer.update(standingJump(0.42), TICK, true, false, false, base);
        }
        for (int tick = 0; tick < 6; tick++) {
            layer.update(standingJump(0.0), TICK, true, false, false, base);
        }

        assertEquals(LocomotionState.OFF_GROUND, layer.state());
        assertEquals(IDLE_Y, rootY(layer), 0.02,
                "at the apex the weapon must sit on the idle base pose, not on the authored jump hold");
        assertEquals(0.0, layer.verticalResponse(), 0.02);
    }

    @Test
    void aStandingJumpDoesNotInheritAStaleWalkCarry() {
        MovementLayer layer = walkingJumpLayer();
        WeaponPose base = basePose(IDLE_Y);

        // Walk, then stop: entering STANDING leaves the last walk pose in the layer's frozenPose.
        for (int tick = 0; tick < 8; tick++) {
            layer.update(walking(), TICK);
        }
        for (int tick = 0; tick < 6; tick++) {
            layer.update(MovementState.STILL, TICK, true, false, false, base);
        }
        assertEquals(LocomotionState.STANDING, layer.state());

        for (int tick = 0; tick < 3; tick++) {
            layer.update(standingJump(0.42), TICK, true, false, false, base);
        }
        for (int tick = 0; tick < 6; tick++) {
            layer.update(standingJump(0.0), TICK, true, false, false, base);
        }

        assertEquals(IDLE_Y, rootY(layer), 0.02,
                "the stale walk pose must not become the standing-jump carry (" + rootY(layer) + ")");
        assertTrue(rootY(layer) < WALK_Y - 1.0,
                "the walk pose is far above the idle and must not survive the stop");
    }

    private static double rootY(MovementLayer layer) {
        WeaponPose pose = layer.pose(0.0);
        return pose == null ? Double.NaN : pose.bone("base").position().y();
    }

    private static MovementState standingJump(double verticalVelocity) {
        return MovementState.of(0.0, 0.0, false, true, LocomotionIntent.NONE, verticalVelocity);
    }

    private static MovementState walking() {
        return MovementState.of(1.0, 0.0, false, false,
                new LocomotionIntent(true, false, true, false, false, false, false, true, 1.0), 0.0);
    }

    private static WeaponPose basePose(double rootY) {
        return new WeaponPose("anim.model.idle", 0.0,
                Map.of("base", new SampledBone("base", new Vec3(0.0F, 0.0F, 0.0F),
                        new Vec3(0.0F, (float) rootY, 0.0F), null)),
                List.of());
    }

    private static MovementLayer standingLayer() {
        Map<String, BedrockAnimation> clips = new LinkedHashMap<>();
        clips.put(MovementLayer.JUMP_START, ramp("jump_start", 0.4, 0.0F, 2.0F));
        clips.put(MovementLayer.JUMP_LOOP, ramp("jump_loop", 0.4, 2.0F, 2.0F));
        clips.put(MovementLayer.LAND, ramp("land", 0.4, 0.0F, 0.0F));
        return bind(clips);
    }

    private static MovementLayer walkingJumpLayer() {
        Map<String, BedrockAnimation> clips = new LinkedHashMap<>();
        clips.put(MovementLayer.WALK_FORWARD, ramp("walk_forward", 0.8, (float) WALK_Y, (float) WALK_Y));
        clips.put(MovementLayer.JUMP_START, ramp("jump_start", 0.4, 0.0F, 2.0F));
        clips.put(MovementLayer.JUMP_LOOP, ramp("jump_loop", 0.4, 2.0F, 2.0F));
        clips.put(MovementLayer.LAND, ramp("land", 0.4, 0.0F, 0.0F));
        return bind(clips);
    }

    private static MovementLayer bind(Map<String, BedrockAnimation> clips) {
        MovementLayer layer = new MovementLayer();
        layer.bind(new AnimationFile(new ResourceId("arg_pack", "standing_jump"), "", clips));
        return layer;
    }

    private static BedrockAnimation ramp(String suffix, double length, float startY, float endY) {
        return new BedrockAnimation("anim.model." + suffix, length, LoopMode.LOOP,
                Map.of("base", new BoneAnimation("base", null, new AnimationChannel.Keyframed(List.of(
                        Keyframe.plain(0.0, new Vec3(0.0F, startY, 0.0F)),
                        Keyframe.plain(length, new Vec3(0.0F, endY, 0.0F)))), null)));
    }
}
