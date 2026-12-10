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
 * Issue 1: a running player reloading must not have the run oscillate as the sprint key is tapped.
 *
 * <h2>The oscillation</h2>
 * <p>{@code RELOADING_WITH_SPRINTING = false} suppresses the run under a reload, but if the sprint key is released the state
 * machine used to drop the run ({@code RUNNING -> COMPLETE_RUNNING -> WALKING}) and re-enter it on the next press
 * ({@code WALKING -> PREPARE_RUNNING -> RUNNING}). The reload-owned gait therefore flickered. The layer now latches the
 * sprint intent for a run held under an action, so the state stays {@code RUNNING} until the action ends, where rule 1c
 * re-primes it through {@code run_start}.</p>
 */
class MovementLayerReloadSprintStabilityTest {

    private static final double TICK = 0.05;

    @Test
    void aRunHeldUnderAReloadDoesNotOscillateAsSprintIsTapped() {
        MovementLayer layer = runLayer();
        for (int tick = 0; tick < 20; tick++) {
            layer.update(sprinting(), TICK);
        }
        assertEquals(LocomotionState.RUNNING, layer.state(), "the player is sprinting");

        // Reload owns the pose (holdsPose = true, weight 0 - the run is suppressed). Toggle the sprint key off and on; the
        // run must stay held in RUNNING every tick instead of collapsing to COMPLETE/WALKING and back.
        for (int tick = 0; tick < 12; tick++) {
            MovementState fed = tick % 2 == 0 ? sprintReleased() : sprinting();
            layer.update(fed, TICK, true, 0.0, false, false, null, false, true);
            assertEquals(LocomotionState.RUNNING, layer.state(),
                    "the run is held under the reload as the sprint key is tapped (tick " + tick + ")");
        }

        // The reload ends with the sprint key still held: the run re-primes through run_start (rule 1c).
        layer.update(sprinting(), TICK, false, 1.0, false, false, null, false, false);
        assertEquals(LocomotionState.PREPARE_RUNNING, layer.state(),
                "the reload end re-primes the run through running start");
    }

    @Test
    void aRunHeldUnderAReloadWhoseSprintIsReleasedRestoresTheWalk() {
        MovementLayer layer = runLayer();
        for (int tick = 0; tick < 20; tick++) {
            layer.update(sprinting(), TICK);
        }
        assertEquals(LocomotionState.RUNNING, layer.state());

        // While the reload holds, the run stays RUNNING even when sprint is released ...
        for (int tick = 0; tick < 6; tick++) {
            layer.update(sprintReleased(), TICK, true, 0.0, false, false, null, false, true);
            assertEquals(LocomotionState.RUNNING, layer.state());
        }
        // ... and when the reload ends with no sprint intent, it hands the pose straight back to the walk instead of playing
        // the sprint's run_end recovery: the run was never displayed under the reload (RELOADING_WITH_SPRINTING = false), so
        // there is no visible sprint to wind down. That recovery would drop the weapon into a sprint pose the player has not
        // seen for the whole reload and then pick it up again, and it must never be resumed automatically.
        layer.update(sprintReleased(), TICK, false, 1.0, false, false, null, false, false);
        assertTrue(layer.state().isWalking(),
                "with no sprint intent the run is released straight to the walk (" + layer.state() + ")");
        assertEquals("anim.model.walk_forward", layer.pose(0.0).animationName(),
                "no run clip - not even the run_end recovery - is displayed after the reload");
    }

    // ---------------------------------------------------------------- helpers

    private static MovementState sprinting() {
        return MovementState.of(1.0, 0.0, true, false,
                new LocomotionIntent(true, true, true, false, false, false, false, true, 1.0));
    }

    /** Sprint key released, still moving forward (so the direction is live), no sprint intent. */
    private static MovementState sprintReleased() {
        return MovementState.of(1.0, 0.0, false, false,
                new LocomotionIntent(true, false, true, false, false, false, false, true, 1.0));
    }

    private static MovementLayer runLayer() {
        Map<String, BedrockAnimation> clips = new LinkedHashMap<>();
        clips.put(MovementLayer.WALK_FORWARD, ramp(MovementLayer.WALK_FORWARD, 60.0, 0.0F, 6.0F));
        clips.put(MovementLayer.RUN_START, constant(MovementLayer.RUN_START, 0.2, LoopMode.ONCE, 2.0F));
        clips.put(MovementLayer.RUN, ramp(MovementLayer.RUN, 60.0, 2.0F, 6.02F));
        clips.put(MovementLayer.RUN_END, ramp(MovementLayer.RUN_END, 0.42, 0.0F, 8.4F));
        MovementLayer layer = new MovementLayer();
        layer.bind(new AnimationFile(new ResourceId("arg_pack", "reload_sprint"), "", clips));
        return layer;
    }

    private static BedrockAnimation constant(String suffix, double length, LoopMode loop, float y) {
        return new BedrockAnimation("anim.model." + suffix, length, loop,
                Map.of("base", new BoneAnimation("base", null,
                        AnimationChannel.Constant.ofVector(new Vec3(0.0F, y, 0.0F)), null)));
    }

    private static BedrockAnimation ramp(String suffix, double length, float startY, float endY) {
        return new BedrockAnimation("anim.model." + suffix, length, LoopMode.LOOP,
                Map.of("base", new BoneAnimation("base", null, new AnimationChannel.Keyframed(List.of(
                        Keyframe.plain(0.0, new Vec3(0.0F, startY, 0.0F)),
                        Keyframe.plain(length, new Vec3(0.0F, endY, 0.0F)))), null)));
    }
}
