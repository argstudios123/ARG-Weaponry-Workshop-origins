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
 * Issue 2: a directional-walk landing must hand back to the walk with no rotation step.
 *
 * <h2>The jitter</h2>
 * <p>For a <em>walking</em> landing the reaction keeps the walk's own rotation and adds the landing clip's authored rotation
 * delta on top. That delta used to be held to the clip's last frame, so the tick the reaction cleared the composed rotation
 * dropped straight from walk + delta back to walk - a small visible jitter. The release now eases the delta out exactly like
 * the vertical, so the last frame's composed rotation is the walk's own again.</p>
 */
class MovementLayerLandingRotationHandoffTest {

    private static final double TICK = 0.05;

    @Test
    void aWalkingLandingEasesItsRotationDeltaOutBeforeReturningToTheWalk() {
        MovementLayer layer = new MovementLayer();
        layer.bind(clips());
        WeaponPose base = base();
        for (int tick = 0; tick < 20; tick++) {
            layer.update(walking(), TICK, true, 1.0, false, false, base);
        }
        assertEquals(LocomotionState.WALKING, layer.state());
        for (int tick = 0; tick < 6; tick++) {
            layer.update(airborne(0.42), TICK, true, 1.0, false, false, base);
        }
        assertEquals(LocomotionState.OFF_GROUND, layer.state(), "the player is in the air");

        double lastLandingRotation = Double.NaN;
        double peakLandingRotation = 0.0;
        for (int tick = 0; tick < 24; tick++) {
            layer.update(walking(), TICK, true, 1.0, false, false, base);
            assertEquals(LocomotionState.WALKING, layer.state(), "the landing returns to the walking state (tick " + tick + ")");
            WeaponPose pose = layer.pose(0.0);
            double rotY = pose == null || pose.bone("base") == null || pose.bone("base").rotation() == null
                    ? 0.0 : pose.bone("base").rotation().y();
            if (layer.activeLandingClip() != null) {
                lastLandingRotation = rotY;
                peakLandingRotation = Math.max(peakLandingRotation, Math.abs(rotY));
            }
        }
        assertTrue(peakLandingRotation > 10.0,
                "the landing clip's authored rotation delta still plays during the reaction (peak " + peakLandingRotation
                        + ")");
        assertTrue(Math.abs(lastLandingRotation) < 5.0,
                "the reaction's rotation delta is eased back to the walk's own rotation on its last frame, so the hand-off "
                        + "has no step (last frame " + lastLandingRotation + ")");
    }

    private static WeaponPose base() {
        return new WeaponPose("anim.model.idle", 0.0,
                Map.of("base", new SampledBone("base", Vec3.ZERO, Vec3.ZERO, null)), List.of());
    }

    private static MovementState walking() {
        return MovementState.of(1.0, 0.0, false, false,
                new LocomotionIntent(true, false, true, false, false, false, false, true, 1.0));
    }

    private static MovementState airborne(double verticalVelocity) {
        return MovementState.of(0.0, 0.0, false, true, LocomotionIntent.NONE, verticalVelocity);
    }

    private static AnimationFile clips() {
        Map<String, BedrockAnimation> clips = new LinkedHashMap<>();
        // The walk holds a flat rotation, so any non-zero composed rotation during the reaction is the landing delta.
        clips.put(MovementLayer.WALK_FORWARD, new BedrockAnimation(MovementLayer.WALK_FORWARD, 0.8, LoopMode.LOOP,
                Map.of("base", new BoneAnimation("base",
                        AnimationChannel.Constant.ofVector(Vec3.ZERO),
                        AnimationChannel.Constant.ofVector(Vec3.ZERO), null))));
        // A long reaction whose authored rotation ramps from 0 up to 40 degrees - a large delta so the eased end is obvious.
        clips.put(MovementLayer.LAND, new BedrockAnimation(MovementLayer.LAND, 0.4, LoopMode.ONCE,
                Map.of("base", new BoneAnimation("base",
                        new AnimationChannel.Keyframed(List.of(
                                Keyframe.plain(0.0, new Vec3(0.0F, 0.0F, 0.0F)),
                                Keyframe.plain(0.4, new Vec3(0.0F, 40.0F, 0.0F)))),
                        new AnimationChannel.Keyframed(List.of(
                                Keyframe.plain(0.0, new Vec3(0.0F, 2.0F, 0.0F)),
                                Keyframe.plain(0.2, new Vec3(0.0F, -1.0F, 0.0F)),
                                Keyframe.plain(0.4, new Vec3(0.0F, 0.0F, 0.0F)))),
                        null))));
        return new AnimationFile(new ResourceId("arg_pack", "landing_rot"), "", clips);
    }
}
