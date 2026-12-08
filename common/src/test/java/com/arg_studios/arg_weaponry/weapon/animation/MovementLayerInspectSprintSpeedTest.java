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
 * Issue 1, special case: the directional movement animation under a sprinting inspection plays at a configurable rate.
 *
 * <h2>What is measured</h2>
 * <p>The walk phase is the shared clock of the directional blend, and it is advanced in real time, so one tick's worth of
 * phase is a direct read-out of the playback rate: {@code delta = tick * speedScale * WALK_PLAYBACK_RATE * multiplier}.
 * The multiplier is only allowed to reach the <em>inspection's grounded-walk override</em>, which is what these tests
 * pin: the sprint inspection runs exactly {@link InspectAnimationConfig#SPRINT_MOVEMENT_ANIMATION_SPEED} times the
 * ordinary walking rate, while a plain walk, an inspecting walk and the run loop keep the rates they had.</p>
 */
class MovementLayerInspectSprintSpeedTest {

    private static final double TICK = 0.05;

    @Test
    void anInspectionWhileSprintingPlaysTheWalkFasterThanAnOrdinaryWalk() {
        double walking = settledWalkPhaseStep(walkingLayer());
        double inspecting = settledWalkPhaseStep(inspectingSprintLayer());

        assertEquals(InspectAnimationConfig.SPRINT_MOVEMENT_ANIMATION_SPEED, inspecting / walking, 1.0E-6,
                "the sprint inspection's walk plays exactly the configured factor faster than the ordinary walk ("
                        + walking + " -> " + inspecting + ")");
        assertEquals(TICK * MovementLayer.WALK_PLAYBACK_RATE, walking, 1.0E-6,
                "and the ordinary walk keeps its existing rate");
    }

    @Test
    void anInspectionWhileWalkingIsNotAccelerated() {
        MovementLayer layer = walkingLayer();
        for (int tick = 0; tick < 10; tick++) {
            layer.update(walking(), TICK, true, 1.0, false, false, null, false, true);
        }
        assertEquals(LocomotionState.WALKING, layer.state(),
                "a walking player stays in the walking state under an inspection");
        double before = layer.walkPhase();
        layer.update(walking(), TICK, true, 1.0, false, false, null, false, true);
        assertEquals(TICK * MovementLayer.WALK_PLAYBACK_RATE, layer.walkPhase() - before, 1.0E-6,
                "the sprint multiplier never reaches the ordinary walking gait");
    }

    @Test
    void theRunLoopItselfIsNotAccelerated() {
        MovementLayer layer = runLayer();
        for (int tick = 0; tick < 40; tick++) {
            layer.update(sprinting(), TICK);
        }
        assertEquals(LocomotionState.RUNNING, layer.state(), "the player is sprinting without an inspection");
        double before = layer.runTime();
        layer.update(sprinting(), TICK);
        assertEquals(TICK, layer.runTime() - before, 1.0E-6,
                "the run loop advances at the player's speed only - the inspection multiplier is not global");
    }

    // ---------------------------------------------------------------- helpers

    /** One tick's walk-phase advance once the speed scale has settled. */
    private static double settledWalkPhaseStep(MovementLayer layer) {
        boolean walking = layer.state().isWalking();
        double previous = layer.walkPhase();
        layer.update(walking ? walking() : sprinting(), TICK, true, 1.0, false, false, null, false, true);
        assertTrue(layer.isInspectGroundedWalkActive() || layer.state().isWalking(),
                "the state the step is measured in (" + layer.state() + ")");
        return layer.walkPhase() - previous;
    }

    private static MovementLayer walkingLayer() {
        MovementLayer layer = runLayer();
        for (int tick = 0; tick < 10; tick++) {
            layer.update(walking(), TICK);
        }
        assertEquals(LocomotionState.WALKING, layer.state(), "the player is walking");
        return layer;
    }

    private static MovementLayer inspectingSprintLayer() {
        MovementLayer layer = runLayer();
        for (int tick = 0; tick < 40; tick++) {
            layer.update(sprinting(), TICK);
        }
        assertEquals(LocomotionState.RUNNING, layer.state(), "the player is sprinting");
        layer.setInspectGroundedWalk(true);
        for (int tick = 0; tick < 3; tick++) {
            layer.update(sprinting(), TICK, true, 1.0, false, false, null, false, true);
        }
        assertTrue(layer.isInspectGroundedWalkActive(), "the inspection renders the directional walk");
        return layer;
    }

    private static MovementState sprinting() {
        return MovementState.of(1.0, 0.0, true, false, intent(true));
    }

    private static MovementState walking() {
        return MovementState.of(1.0, 0.0, false, false, intent(false));
    }

    /** The same playback-rate multiplier in both cases, so the ratio is the configured multiplier and nothing else. */
    private static LocomotionIntent intent(boolean sprint) {
        return new LocomotionIntent(true, sprint, true, false, false, false, false, true, 1.0);
    }

    private static MovementLayer runLayer() {
        Map<String, BedrockAnimation> clips = new LinkedHashMap<>();
        clips.put(MovementLayer.WALK_FORWARD, loop(MovementLayer.WALK_FORWARD));
        clips.put(MovementLayer.RUN_START, constant(MovementLayer.RUN_START, 0.2, LoopMode.ONCE, 2.0F));
        clips.put(MovementLayer.RUN, loop(MovementLayer.RUN));
        clips.put(MovementLayer.RUN_END, constant(MovementLayer.RUN_END, 0.42, LoopMode.ONCE, 3.0F));
        MovementLayer layer = new MovementLayer();
        layer.bind(new AnimationFile(new ResourceId("arg_pack", "inspect_sprint_speed"), "", clips));
        return layer;
    }

    private static BedrockAnimation constant(String suffix, double length, LoopMode loop, float y) {
        return new BedrockAnimation("anim.model." + suffix, length, loop,
                Map.of("base", new BoneAnimation("base", null,
                        AnimationChannel.Constant.ofVector(new Vec3(0.0F, y, 0.0F)), null)));
    }

    /** A looping ramp that starts and ends at the same value, so the loop itself is continuous. */
    private static BedrockAnimation loop(String suffix) {
        return new BedrockAnimation("anim.model." + suffix, 1.0, LoopMode.LOOP,
                Map.of("base", new BoneAnimation("base", null, new AnimationChannel.Keyframed(List.of(
                        Keyframe.plain(0.0, new Vec3(0.0F, 0.0F, 0.0F)),
                        Keyframe.plain(0.5, new Vec3(0.0F, 6.0F, 0.0F)),
                        Keyframe.plain(1.0, new Vec3(0.0F, 0.0F, 0.0F)))), null)));
    }
}
