package com.arg_studios.arg_weaponry.weapon.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;

/**
 * Issue 1: an inspection on a sprinting player stays smooth in every direction and through a direction change.
 *
 * <h2>The defect these tests pin</h2>
 * <p>A grounded inspection renders the directional walk in place of the run, and that walk was sampled with the layer's
 * <em>tick-resolved</em> direction weights instead of the frame's interpolated ones. The weights only move at 20 Hz, so a
 * direction change reached the screen as one jump per tick followed by four untouched frames - the reported jitter when
 * sprinting diagonally or changing between left and right under an inspection. Every other walking state already used the
 * interpolated pair, which is why only the inspection branch showed it.</p>
 *
 * <h2>What is measured</h2>
 * <p>The clips are authored so the root's {@code y} is the forward walk and its {@code x} is the lateral walk, which makes
 * "which direction is on screen" a number. Every test samples five frames per client tick: a visible jitter is a step
 * between two of those frames, so the tests assert that the largest step during a direction change stays within
 * {@link #MAX_FRAME_STEP} - a bound the un-interpolated sampling exceeded by a factor of two to three.</p>
 */
class MovementLayerInspectSprintDirectionTest {

    private static final double TICK = 0.05;

    /** Frames sampled per client tick. */
    private static final int FRAMES = 5;

    /**
     * The largest root movement one rendered frame may show while the direction ramp runs.
     *
     * <p>The authored amplitude is 8 model units on the lateral axis and the blend covers it in
     * {@link MovementLayer#DIRECTION_BLEND_SECONDS} = 0.2 s, so the ramp itself is a fast, deliberate motion; what must
     * not happen is a <em>discontinuity</em>. The defect produced 3.1 - 4.6 units in a single frame at every direction
     * change, while the fixed path stays at or below 1.2.</p>
     */
    private static final double MAX_FRAME_STEP = 1.5;

    @Test
    void anInspectionWhileSprintingForwardKeepsTheWalkUnderTheClip() {
        MovementLayer layer = runLayer();
        runToRunning(layer, sprinting(1.0, 0.0, true, false, false));
        layer.setInspectGroundedWalk(true);

        for (int tick = 0; tick < 20; tick++) {
            layer.update(sprinting(1.0, 0.0, true, false, false), TICK, true, 1.0, false, false, null);

            assertEquals(LocomotionState.RUNNING, layer.state(),
                    "the inspection keeps the sprint branch, so a jump still leaves for the airborne sprint (tick " + tick
                            + ")");
            assertEquals(1.0F, layer.weight(), 1.0E-3, "the walk is composed at full weight under the inspection");
            WeaponPose pose = layer.pose(0.0);
            assertNotNull(pose, "the layer must contribute a pose");
            if (tick == 0) {
                // The engagement is a cross-fade from the pose the player is looking at - the sprint - into the walk, which is
                // what removes the snap when an inspection starts out of a sprint. Its first frame is exactly that pose; the
                // walk takes over from the next tick on as the mix goes over.
                assertEquals("anim.model.run", pose.animationName(),
                        "the engagement starts on the sprint pose that was on screen (tick " + tick + ")");
                continue;
            }
            assertEquals("anim.model.walk_forward", pose.animationName(),
                    "a forward sprint under an inspection shows the forward walk, never the run (tick " + tick + ")");
        }
    }

    @Test
    void anInspectionWhileSprintingLeftShowsTheLeftWalk() {
        MovementLayer layer = runLayer();
        runToRunning(layer, sprinting(1.0, -1.0, true, true, false));
        layer.setInspectGroundedWalk(true);

        for (int tick = 0; tick < 20; tick++) {
            layer.update(sprinting(1.0, -1.0, true, true, false), TICK, true, 1.0, false, false, null);
            assertEquals(LocomotionState.RUNNING, layer.state(), "sprinting diagonally keeps the sprint branch");
        }
        WeaponPose pose = layer.pose(0.0);
        assertNotNull(pose);
        assertEquals("anim.model.walk_left", pose.animationName(),
                "a left diagonal shows the left walk under the inspection, not the run");
        assertTrue(pose.bone("base").position().x() < 0.0,
                "and the lateral channel leans to the player's left (" + pose.bone("base").position().x() + ")");
    }

    @Test
    void anInspectionWhileSprintingRightShowsTheRightWalk() {
        MovementLayer layer = runLayer();
        runToRunning(layer, sprinting(1.0, 1.0, true, false, true));
        layer.setInspectGroundedWalk(true);

        for (int tick = 0; tick < 20; tick++) {
            layer.update(sprinting(1.0, 1.0, true, false, true), TICK, true, 1.0, false, false, null);
            assertEquals(LocomotionState.RUNNING, layer.state(), "sprinting diagonally keeps the sprint branch");
        }
        WeaponPose pose = layer.pose(0.0);
        assertNotNull(pose);
        assertEquals("anim.model.walk_right", pose.animationName(),
                "a right diagonal shows the right walk under the inspection, not the run");
        assertTrue(pose.bone("base").position().x() > 0.0,
                "and the lateral channel leans to the player's right (" + pose.bone("base").position().x() + ")");
    }

    @Test
    void aDirectionChangeDuringAnInspectionNeverStepsThePose() {
        MovementLayer layer = runLayer();
        runToRunning(layer, sprinting(1.0, -1.0, true, true, false));
        layer.setInspectGroundedWalk(true);

        double previousX = Double.NaN;
        double previousY = Double.NaN;
        double worst = 0.0;
        for (int tick = 0; tick < 40; tick++) {
            boolean left = (tick / 5) % 2 == 0;
            MovementState fed = sprinting(1.0, left ? -1.0 : 1.0, true, left, !left);
            layer.update(fed, TICK, true, 1.0, false, false, null);
            assertEquals(LocomotionState.RUNNING, layer.state(),
                    "a direction change is a weight change, never a state change (tick " + tick + ")");
            for (int frame = 0; frame <= FRAMES; frame++) {
                double offset = frame == FRAMES ? TICK - 1.0E-9 : frame * TICK / FRAMES;
                WeaponPose pose = layer.pose(offset);
                assertNotNull(pose, "the layer contributes on every frame");
                Vec3 position = pose.bone("base").position();
                if (Double.isNaN(previousX)) {
                    previousX = position.x();
                    previousY = position.y();
                    continue;
                }
                double step = Math.hypot(position.x() - previousX, position.y() - previousY);
                worst = Math.max(worst, step);
                assertTrue(step <= MAX_FRAME_STEP,
                        "no frame may jump while the direction ramps (tick " + tick + ", frame " + frame + ": "
                                + previousX + "," + previousY + " -> " + position.x() + "," + position.y() + ")");
                previousX = position.x();
                previousY = position.y();
            }
        }
        assertTrue(worst > 0.0, "the direction change really did move the pose, so the bound above is meaningful");
    }

    @Test
    void aDirectionChangeDuringAnInspectionDoesNotRestartTheWalkCycle() {
        MovementLayer layer = runLayer();
        runToRunning(layer, sprinting(1.0, -1.0, true, true, false));
        layer.setInspectGroundedWalk(true);

        double previousPhase = layer.walkPhase();
        for (int tick = 0; tick < 20; tick++) {
            boolean left = (tick / 5) % 2 == 0;
            layer.update(sprinting(1.0, left ? -1.0 : 1.0, true, left, !left), TICK, true, 1.0, false, false, null);
            assertTrue(layer.walkPhase() > previousPhase,
                    "the walk keeps advancing through the direction change instead of restarting (tick " + tick + ")");
            previousPhase = layer.walkPhase();
        }
        assertEquals(LocomotionState.RUNNING, layer.state(),
                "the inspection never restarts and never leaves the sprint branch");
    }

    // ---------------------------------------------------------------- helpers

    private static void runToRunning(MovementLayer layer, MovementState sprinting) {
        for (int tick = 0; tick < 40; tick++) {
            layer.update(sprinting, TICK);
        }
        assertEquals(LocomotionState.RUNNING, layer.state(), "the player is sprinting before the inspection starts");
    }

    /**
     * A sprinting player. The lateral component is normalised by {@link MovementState#of}, so a diagonal arrives as
     * {@code 0.707} on both axes - exactly what a real W+A / W+D input produces.
     */
    private static MovementState sprinting(double forward, double right, boolean forwardKey, boolean leftKey,
                                           boolean rightKey) {
        return MovementState.of(forward, right, true, false,
                new LocomotionIntent(true, true, forwardKey, false, leftKey, rightKey, false, true, 1.0));
    }

    private static MovementLayer runLayer() {
        Map<String, BedrockAnimation> clips = new LinkedHashMap<>();
        clips.put(MovementLayer.WALK_FORWARD, loop(MovementLayer.WALK_FORWARD, new Vec3(0.0F, 0.0F, 0.0F),
                new Vec3(0.0F, 6.0F, 0.0F)));
        clips.put(MovementLayer.WALK_BACKWARD, loop(MovementLayer.WALK_BACKWARD, new Vec3(0.0F, 0.0F, 0.0F),
                new Vec3(0.0F, -6.0F, 0.0F)));
        clips.put(MovementLayer.WALK_LEFT, loop(MovementLayer.WALK_LEFT, new Vec3(0.0F, 0.0F, 0.0F),
                new Vec3(-8.0F, 0.0F, 0.0F)));
        clips.put(MovementLayer.WALK_RIGHT, loop(MovementLayer.WALK_RIGHT, new Vec3(0.0F, 0.0F, 0.0F),
                new Vec3(8.0F, 0.0F, 0.0F)));
        clips.put(MovementLayer.RUN_START, new BedrockAnimation(MovementLayer.RUN_START, 0.2, LoopMode.ONCE,
                Map.of("base", new BoneAnimation("base", null,
                        AnimationChannel.Constant.ofVector(new Vec3(0.0F, 2.0F, 0.0F)), null))));
        clips.put(MovementLayer.RUN, loop(MovementLayer.RUN, new Vec3(0.0F, 2.0F, 0.0F),
                new Vec3(0.0F, 8.0F, 0.0F)));
        MovementLayer layer = new MovementLayer();
        layer.bind(new AnimationFile(new ResourceId("arg_pack", "inspect_sprint_direction"), "", clips));
        return layer;
    }

    /** A looping ramp that starts and ends at the same value, so the loop itself is continuous. */
    private static BedrockAnimation loop(String suffix, Vec3 start, Vec3 peak) {
        return new BedrockAnimation("anim.model." + suffix, 1.0, LoopMode.LOOP,
                Map.of("base", new BoneAnimation("base", null, new AnimationChannel.Keyframed(List.of(
                        Keyframe.plain(0.0, start),
                        Keyframe.plain(0.5, peak),
                        Keyframe.plain(1.0, start))), null)));
    }
}
