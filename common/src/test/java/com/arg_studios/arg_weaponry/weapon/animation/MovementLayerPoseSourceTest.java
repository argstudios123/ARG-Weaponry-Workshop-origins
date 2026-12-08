package com.arg_studios.arg_weaponry.weapon.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;

/**
 * {@link MovementLayer#poseSource()} and {@link MovementLayer#contributingStates()}: which pose does the layer actually
 * contribute, and which states make it up.
 *
 * <p>The action-versus-locomotion permissions must classify the pose, not the label: {@code STANDING} renders no clip of its
 * own, so it keeps the pose of the state the player just left, and a permission that read the label instead would classify
 * that run pose as "idle" - which {@code DRAW_WITH_IDLE} permits.</p>
 */
class MovementLayerPoseSourceTest {

    private static final double TICK = 0.05;

    @Test
    void aStandingPlayerWithoutAGaitContributesNoLocomotionPose() {
        MovementLayer layer = layer();
        for (int tick = 0; tick < 5; tick++) {
            layer.update(MovementState.STILL, TICK);
        }
        assertEquals(LocomotionState.STANDING, layer.state());
        assertNull(layer.poseSource(), "nothing was ever carried, so there is no locomotion pose to classify");
        assertTrue(layer.contributingStates().isEmpty(), "and no state contributes");
    }

    @Test
    void standingAfterAWalkStillContributesTheWalk() {
        MovementLayer layer = layer();
        for (int tick = 0; tick < 10; tick++) {
            layer.update(walking(), TICK);
        }
        assertEquals(LocomotionState.WALKING, layer.state());

        layer.update(MovementState.STILL, TICK);
        assertEquals(LocomotionState.STANDING, layer.state(), "the player stopped");
        assertEquals(LocomotionState.WALKING, layer.poseSource(),
                "but the pose on screen is still the walk's, so the walk's category is the one that governs it");
        assertTrue(layer.contributingStates().contains(LocomotionState.WALKING),
                "and the walk is named as a contributor (" + layer.contributingStates() + ")");
    }

    @Test
    void standingAfterASprintCarriesTheRunNotTheIdlePose() {
        MovementLayer layer = layer();
        for (int tick = 0; tick < 40; tick++) {
            layer.update(sprinting(), TICK);
        }
        assertEquals(LocomotionState.RUNNING, layer.state());

        layer.update(MovementState.STILL, TICK);
        for (int tick = 0; tick < 20 && layer.state() != LocomotionState.STANDING; tick++) {
            assertTrue(layer.state().isRunningSequence(), "the sprint winds down through run_end first");
            layer.update(MovementState.STILL, TICK);
        }
        assertEquals(LocomotionState.STANDING, layer.state(), "the sprint sequence was left");
        assertTrue(layer.poseSource() != null && layer.poseSource().isRunningSequence(),
                "the carry is a sprint clip (run_end), so it must be classified as the sprint category, never as idle ("
                        + layer.state() + " -> " + layer.poseSource() + ")");
        assertTrue(layer.contributingStates().stream().anyMatch(LocomotionState::isRunningSequence),
                "the outgoing sprint clip is named too (" + layer.contributingStates() + ")");
    }

    @Test
    void aLandingTailCarriesTheWeaponsOwnRootAndNoLocomotionState() {
        MovementLayer layer = layer();
        for (int tick = 0; tick < 10; tick++) {
            layer.update(walking(), TICK);
        }
        for (int tick = 0; tick < 6; tick++) {
            layer.update(airborne(), TICK);
        }
        assertTrue(layer.state().isOffGround(), "the player is in the air");

        layer.update(MovementState.STILL, TICK);
        assertEquals(LocomotionState.STANDING, layer.state(), "and lands into the idle stand");
        assertNull(layer.poseSource(),
                "the frozen pose is the weapon's own idle root, not a locomotion pose, so nothing is classified");
    }

    @Test
    void aRunningStateNamesItself() {
        MovementLayer layer = layer();
        for (int tick = 0; tick < 40; tick++) {
            layer.update(sprinting(), TICK);
        }
        assertEquals(LocomotionState.RUNNING, layer.state());
        assertEquals(LocomotionState.RUNNING, layer.poseSource());
        assertEquals(List.of(LocomotionState.RUNNING), layer.contributingStates());
    }

    // ---------------------------------------------------------------- helpers

    private static MovementState sprinting() {
        return MovementState.of(1.0, 0.0, true, false,
                new LocomotionIntent(true, true, true, false, false, false, false, true, 1.0), 0.0);
    }

    private static MovementState walking() {
        return MovementState.of(1.0, 0.0, false, false,
                new LocomotionIntent(true, false, true, false, false, false, false, true, 1.0), 0.0);
    }

    private static MovementState airborne() {
        return MovementState.of(0.0, 0.0, false, true, LocomotionIntent.NONE, 0.42);
    }

    private static MovementLayer layer() {
        Map<String, BedrockAnimation> clips = new LinkedHashMap<>();
        clips.put(MovementLayer.WALK_FORWARD, constant(MovementLayer.WALK_FORWARD, 1.0, LoopMode.LOOP, 5.0F));
        clips.put(MovementLayer.RUN_START, constant(MovementLayer.RUN_START, 0.2, LoopMode.ONCE, 2.0F));
        clips.put(MovementLayer.RUN, constant(MovementLayer.RUN, 0.62, LoopMode.LOOP, 3.0F));
        clips.put(MovementLayer.RUN_END, constant(MovementLayer.RUN_END, 0.42, LoopMode.ONCE, 6.0F));
        clips.put(MovementLayer.OFF_GROUND, constant(MovementLayer.OFF_GROUND, 0.8, LoopMode.LOOP, 7.0F));
        MovementLayer layer = new MovementLayer();
        layer.bind(new AnimationFile(new ResourceId("arg_pack", "pose_source"), "", clips));
        return layer;
    }

    private static BedrockAnimation constant(String suffix, double length, LoopMode loop, float y) {
        return new BedrockAnimation("anim.model." + suffix, length, loop,
                Map.of("base", new BoneAnimation("base", null,
                        AnimationChannel.Constant.ofVector(new Vec3(0.0F, y, 0.0F)), null)));
    }
}
