package com.arg_studios.arg_weaponry.weapon.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.animation.AnimationBlendSettings;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;

/**
 * Issue 1: an inspection's release is continuous while sprinting or flying.
 *
 * <h2>The defects these tests pin</h2>
 * <ol>
 *     <li><strong>The override was withdrawn before the fade source was taken.</strong> A grounded inspection renders the
 *     directional walk in place of the run, and the transition machinery re-samples the outgoing state on every frame. When
 *     the override was cleared, the outgoing {@code RUNNING} therefore became the <em>run</em> instead of the walk that was on
 *     screen, so the weapon cut to the lowered run pose. The layer freezes the walk it was rendering as the source of the
 *     release cross-fade.</li>
 *     <li><strong>The release blended straight into the run loop.</strong> The end of a sprinting inspection must be
 *     {@code Inspect -> Run Start -> Running}: the running start is what raises the weapon into the sprint, and skipping it
 *     left the walk cross-fading into the lowered loop - the reported "unwanted blend between the running animation and the
 *     weapon pose". The release is now the ordinary hold edge (rule 1c), so run_start is entered exactly once and the run
 *     loop only follows it.</li>
 * </ol>
 *
 * <p>The clips are authored so the root {@code y} names what is drawn: the walk is {@code 5}, the run is {@code 3},
 * {@code run_start} ramps {@code 0 -> 3} and the airborne pose is {@code 6}.</p>
 */
class MovementLayerInspectReleaseTest {

    private static final double TICK = 0.05;

    /** The root the fixture's {@code run} clip holds, and the one its {@code walk_forward} holds. */
    private static final double RUN_ROOT = 3.0;
    private static final double WALK_ROOT = 5.0;

    /** Frames sampled per client tick, so a step between two frames is visible at 100 FPS. */
    private static final int FRAMES = 6;

    /**
     * The largest movement one rendered frame may show during the release cross-fade.
     *
     * <p>The release covers {@code 5 -> 3} over two ticks, so a frame moves well under a unit when it is interpolated. The
     * defect moved the whole way in a single frame at the tick boundary.</p>
     */
    private static final double MAX_FRAME_STEP = 0.8;

    @Test
    void anInspectionReleasingWhileSprintingStartsFromTheWalkOnScreen() {
        MovementLayer layer = runLayer();
        runToRunning(layer);
        layer.setInspectGroundedWalk(true);
        for (int tick = 0; tick < 6; tick++) {
            layer.update(sprinting(), TICK, true, 1.0, false, false, null, false, true);
        }
        double displayedWalk = value(layer, TICK - 1.0E-9);
        assertEquals(5.0, displayedWalk, 1.0E-3, "the walk is what the inspection is rendering");

        // The controller clears the override before the tick's update (it drives it from `inspectPlaying`), which is the
        // exact order that used to discard the pose before the release transition captured it.
        layer.setInspectGroundedWalk(false);
        layer.update(sprinting(), TICK, false, 1.0, false, false, null, false, false);

        assertEquals(displayedWalk, value(layer, 0.0), 1.0E-3,
                "the first frame of the release is the pose that was on screen, not the run it falls back to");
    }

    @Test
    void anInspectionReleasingWhileSprintingCrossFadesThroughTheRunningStartInsteadOfCutting() {
        MovementLayer layer = runLayer();
        runToRunning(layer);
        layer.setInspectGroundedWalk(true);
        for (int tick = 0; tick < 6; tick++) {
            layer.update(sprinting(), TICK, true, 1.0, false, false, null, false, true);
        }
        double previous = value(layer, TICK - 1.0E-9);
        assertEquals(5.0, previous, 1.0E-3, "the walk is on screen before the release");
        layer.setInspectGroundedWalk(false);

        for (int tick = 0; tick < 8; tick++) {
            layer.update(sprinting(), TICK, false, 1.0, false, false, null, false, false);
            assertEquals(LocomotionState.PREPARE_RUNNING, layer.state(),
                    "the held sprint is re-primed through run_start (tick " + tick + ")");
            for (int frame = 0; frame <= FRAMES; frame++) {
                double offset = frame == FRAMES ? TICK - 1.0E-9 : frame * TICK / FRAMES;
                double current = value(layer, offset);
                assertTrue(Math.abs(current - previous) <= MAX_FRAME_STEP,
                        "no frame may jump from the walk into the sprint start (tick " + tick + ", frame " + frame
                                + ": " + previous + " -> " + current + ")");
                previous = current;
            }
        }
        for (int tick = 0; tick < 12; tick++) {
            layer.update(sprinting(), TICK, false, 1.0, false, false, null, false, false);
        }
        assertEquals(LocomotionState.RUNNING, layer.state(), "run_start hands over to the run loop");
        // The sprint pose is the authored run mixed with the directional walk (WALKING_WITH_SPRINTING), so the loop settles on
        // that mix rather than on the bare run clip.
        assertEquals(AnimationBlendSettings.WALKING_WITH_SPRINTING
                        ? RUN_ROOT + (WALK_ROOT - RUN_ROOT) * MovementLayer.RUN_STATE_WALK_SHARE : RUN_ROOT,
                value(layer, 0.0), 1.0E-3, "and the loop is what is left on screen");
    }

    @Test
    void anInspectionReleasingWhileSprintingPlaysTheRunningStartExactlyOnce() {
        MovementLayer layer = runLayer();
        runToRunning(layer);
        layer.setInspectGroundedWalk(true);
        for (int tick = 0; tick < 6; tick++) {
            layer.update(sprinting(), TICK, true, 1.0, false, false, null, false, true);
        }
        layer.setInspectGroundedWalk(false);

        int entries = 0;
        LocomotionState previous = layer.state();
        boolean reachedLoop = false;
        for (int tick = 0; tick < 24; tick++) {
            layer.update(sprinting(), TICK, false, 1.0, false, false, null, false, false);
            LocomotionState state = layer.state();
            if (state == LocomotionState.PREPARE_RUNNING && previous != LocomotionState.PREPARE_RUNNING) {
                entries++;
                WeaponPose pose = layer.pose(0.0);
                assertNotNull(pose);
                if (tick > 1) {
                    assertEquals("anim.model.run_start", pose.animationName(),
                            "run_start is what is sampled from the first hand-over frame on (tick " + tick + ")");
                }
            }
            if (state == LocomotionState.RUNNING) {
                reachedLoop = true;
            } else {
                assertTrue(!reachedLoop, "the run loop is never left again after run_start (tick " + tick + ": "
                        + state + ")");
            }
            previous = state;
        }
        assertEquals(1, entries, "run_start is entered exactly once for the release, never restarted");
        assertTrue(reachedLoop, "and it hands over to the continuous run animation");
    }

    @Test
    void anInspectionReleasingWhileFlyingKeepsTheAirbornePose() {
        MovementLayer layer = runLayer();
        for (int tick = 0; tick < 20; tick++) {
            layer.update(flying(), TICK);
        }
        assertEquals(LocomotionState.OFF_GROUND, layer.state());
        layer.setInspectGroundedWalk(true);
        for (int tick = 0; tick < 6; tick++) {
            layer.update(flying(), TICK, true, 1.0, false, false, null, false, true);
        }
        double airborne = value(layer, TICK - 1.0E-9);

        layer.setInspectGroundedWalk(false);
        double previous = airborne;
        for (int tick = 0; tick < 6; tick++) {
            layer.update(flying(), TICK, false, 1.0, false, false, null, false, false);
            assertEquals(LocomotionState.OFF_GROUND, layer.state(),
                    "a flying player stays on the airborne branch under and after an inspection (tick " + tick + ")");
            for (int frame = 0; frame <= FRAMES; frame++) {
                double offset = frame == FRAMES ? TICK - 1.0E-9 : frame * TICK / FRAMES;
                double current = value(layer, offset);
                assertTrue(Math.abs(current - previous) <= MAX_FRAME_STEP,
                        "the airborne pose is continuous through the release (tick " + tick + ", frame " + frame
                                + ": " + previous + " -> " + current + ")");
                previous = current;
            }
        }
        assertEquals(6.0, value(layer, 0.0), 1.0E-3, "and the dedicated off-ground clip still owns the pose");
    }

    // ---------------------------------------------------------------- helpers

    private static double value(MovementLayer layer, double offset) {
        WeaponPose pose = layer.pose(offset);
        assertNotNull(pose, "the layer must contribute a pose");
        assertNotNull(pose.bone("base"), "the pose must own the root");
        return pose.bone("base").position().y();
    }

    private static void runToRunning(MovementLayer layer) {
        for (int tick = 0; tick < 40; tick++) {
            layer.update(sprinting(), TICK);
        }
        assertEquals(LocomotionState.RUNNING, layer.state(), "the player is sprinting");
    }

    private static MovementState sprinting() {
        return MovementState.of(1.0, 0.0, true, false,
                new LocomotionIntent(true, true, true, false, false, false, false, true, 1.0));
    }

    private static MovementState flying() {
        return MovementState.of(0.0, 0.0, false, true, LocomotionIntent.NONE, 0.0).withFlying(true);
    }

    private static MovementLayer runLayer() {
        Map<String, BedrockAnimation> clips = new LinkedHashMap<>();
        clips.put(MovementLayer.WALK_FORWARD, constant(MovementLayer.WALK_FORWARD, 0.8, LoopMode.LOOP, 5.0F));
        clips.put(MovementLayer.RUN_START, ramp(MovementLayer.RUN_START, 0.5, 0.0F, 3.0F));
        clips.put(MovementLayer.RUN, constant(MovementLayer.RUN, 0.62, LoopMode.LOOP, 3.0F));
        clips.put(MovementLayer.RUN_END, constant(MovementLayer.RUN_END, 0.56, LoopMode.ONCE, 3.0F));
        clips.put(MovementLayer.OFF_GROUND, constant(MovementLayer.OFF_GROUND, 0.8, LoopMode.LOOP, 6.0F));
        MovementLayer layer = new MovementLayer();
        layer.bind(new AnimationFile(new ResourceId("arg_pack", "inspect_release"), "", clips));
        return layer;
    }

    private static BedrockAnimation constant(String suffix, double length, LoopMode loop, float y) {
        return new BedrockAnimation("anim.model." + suffix, length, loop,
                Map.of("base", new BoneAnimation("base", null,
                        AnimationChannel.Constant.ofVector(new Vec3(0.0F, y, 0.0F)), null)));
    }

    private static BedrockAnimation ramp(String suffix, double length, float from, float to) {
        return new BedrockAnimation("anim.model." + suffix, length, LoopMode.ONCE,
                Map.of("base", new BoneAnimation("base", null, new AnimationChannel.Keyframed(List.of(
                        Keyframe.plain(0.0, new Vec3(0.0F, from, 0.0F)),
                        Keyframe.plain(length, new Vec3(0.0F, to, 0.0F)))), null)));
    }
}
