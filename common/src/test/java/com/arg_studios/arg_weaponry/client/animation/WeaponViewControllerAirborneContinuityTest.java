package com.arg_studios.arg_weaponry.client.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.arg_studios.arg_weaponry.client.render.WeaponDisplayCache;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.pack.ContentPackSource;
import com.arg_studios.arg_weaponry.pack.PackMetadata;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.arg_studios.arg_weaponry.weapon.WeaponType;
import com.arg_studios.arg_weaponry.weapon.animation.LocomotionIntent;
import com.arg_studios.arg_weaponry.weapon.animation.LocomotionState;
import com.arg_studios.arg_weaponry.weapon.animation.AnimationBlendSettings;
import com.arg_studios.arg_weaponry.weapon.animation.MovementLayer;
import com.arg_studios.arg_weaponry.weapon.animation.MovementState;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponAnimationCache;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;

/**
 * Issue 1/2 regression: every airborne hand-over is continuous, from every ground state and back.
 *
 * <h2>What these tests measure</h2>
 * <p>Every clip in this pack holds a distinct constant root {@code y}, so the composed value identifies which animation the
 * renderer is drawing without depending on timing: the idle base is {@code 0}, the directional walks are {@code 5}/{@code 8}
 * (forward/backward), the sprint sequence is {@code 3}, the jumping ladder is {@code 2}, and the inspection and reload clips are
 * {@code 4} and {@code 1}.</p>
 *
 * <p>The property under test is <em>frame continuity</em>: the composed pose at the <em>last</em> frame of one client tick and
 * at the <em>first</em> frame of the next must be the same pose, because a visible snap is exactly a step between those two
 * frames. A cross-fade is allowed to be quick, but it must not be a replacement, and the airborne hand-over must finish inside
 * {@link com.arg_studios.arg_weaponry.weapon.animation.MovementLayer#AIRBORNE_TRANSITION_SECONDS}.</p>
 */
class WeaponViewControllerAirborneContinuityTest {

    private static final String NAMESPACE = "testpack";
    private static final ResourceId DISPLAY = new ResourceId(NAMESPACE, "test/weapon");
    private static final WeaponViewController.Owner OWNER = new WeaponViewController.Owner(3, "testpack:test_weapon");
    private static final double TICK = 0.05;

    /**
     * The root a steady sprint renders: the authored run loop mixed with the directional walk, because
     * {@code WALKING_WITH_SPRINTING} lets the walk contribute to the sprint pose. The airborne sprint carries the same pose,
     * so the take-off and the touch-down are continuous.
     */
    private static final double SPRINT_ROOT = AnimationBlendSettings.WALKING_WITH_SPRINTING
            ? 3.0 + (5.0 - 3.0) * MovementLayer.RUN_STATE_WALK_SHARE : 3.0;

    /** No single rendered frame may step the root by more than this between two ticks. */
    private static final double CONTINUITY_EPSILON = 0.02;

    /** The ticks the airborne hand-over is allowed to take before the airborne pose must own the pose. */
    private static final int AIRBORNE_FADE_TICKS =
            (int) Math.ceil(com.arg_studios.arg_weaponry.weapon.animation.MovementLayer.AIRBORNE_TRANSITION_SECONDS / TICK) + 1;

    @TempDir
    Path root;

    private ContentPack pack;
    private WeaponDefinition definition;

    @BeforeEach
    void setUp() throws Exception {
        WeaponDisplayCache.instance().clear();
        WeaponAnimationCache.instance().clear();
        write("assets/" + NAMESPACE + "/display/test/weapon.json", """
                {
                  "animations": "testpack:test/anim",
                  "model": "testpack:test/model",
                  "texture": "testpack:test/texture"
                }
                """);
        write("assets/" + NAMESPACE + "/animations/test/anim.animation.json", animations());
        pack = new ContentPack(NAMESPACE, ContentPackSource.BUNDLED,
                new PackMetadata(null, null, null, NAMESPACE, null, null), root, List.of(NAMESPACE));
        definition = definition();
    }

    // ------------------------------------------------------------------ issue 1: take-off

    @Test
    void idleToAirborneIsAFadeAndNotAReplacement() {
        assertTakeOffIsContinuous(idle(), 0.0, 2.0, "idle");
    }

    @Test
    void walkingToAirborneIsAFadeAndNotAReplacement() {
        assertTakeOffIsContinuous(walking(), 5.0, 2.0, "walking");
    }

    @Test
    void runningToAirborneIsAFadeAndNotAReplacement() {
        assertTakeOffIsContinuous(sprinting(), SPRINT_ROOT, 3.0, "sprinting");
    }

    // ------------------------------------------------------------------ issue 1: touch-down

    @Test
    void airborneToIdleHandsBackContinuously() {
        assertLandingIsContinuous(idle(), 2.0, 0.0, "idle");
    }

    @Test
    void airborneToWalkingHandsBackContinuously() {
        assertLandingIsContinuous(walking(), 2.0, 5.0, "walking");
    }

    @Test
    void airborneSprintToRunningHandsBackContinuously() {
        assertLandingIsContinuous(sprinting(), 3.0, SPRINT_ROOT, "sprinting");
    }

    // ------------------------------------------------------------------ issue 2: inspect

    @Test
    void anInspectionOnTheMoveKeepsEveryDirectionUnderIt() {
        for (MovementState direction : List.of(walking(), walkingBackward(), walkingLeft(), walkingRight())) {
            WeaponViewController controller = activated();
            for (int tick = 0; tick < 20; tick++) {
                controller.tick(pack, definition, 10, TICK, direction);
            }
            double gait = lastFrame(controller);
            assertTrue(controller.playInspect(pack, definition, "anim.test.inspect", 4.0));
            for (int tick = 0; tick < 8; tick++) {
                controller.tick(pack, definition, 10, TICK, direction);
            }
            assertEquals(4.0 + gait, firstFrame(controller), 1.0E-4,
                    "the inspection owns the pose with the directional walk under it (" + direction.moving() + ")");
            assertTrue(controller.isInspectPlaying(), "and the movement never cancels it");
        }
    }

    @Test
    void jumpingDuringAnInspectionRemovesTheWalkAtOnceBecauseJumpingIsForbidden() {
        WeaponViewController controller = activated();
        for (int tick = 0; tick < 20; tick++) {
            controller.tick(pack, definition, 10, TICK, sprinting());
        }
        assertTrue(controller.playInspect(pack, definition, "anim.test.inspect", 6.0));
        for (int tick = 0; tick < 8; tick++) {
            controller.tick(pack, definition, 10, TICK, sprinting());
        }
        assertEquals(4.0 + 5.0, firstFrame(controller), 1.0E-4,
                "the grounded inspection renders the directional walk under the clip");

        // INSPECT_WITH_JUMPING is false, so the moment the player leaves the ground the walk may not be on screen any more -
        // not even as a cross-fade tail: keeping it for the hand-over would be the airborne contribution the setting forbids.
        // The inspection pose is what is left, on the first frame of the take-off.
        for (int tick = 0; tick < AIRBORNE_FADE_TICKS; tick++) {
            controller.tick(pack, definition, 10, TICK, airborne(sprinting(), Math.max(0.0, 0.42 - tick * 0.06)));
            assertEquals(4.0, firstFrame(controller), 1.0E-4,
                    "INSPECT_WITH_JUMPING = false: no walk and no airborne pose may remain (tick " + tick + ")");
        }
        assertEquals(4.0, firstFrame(controller), 1.0E-4,
                "the inspection owns the pose exactly while the player is in the air");
        assertTrue(controller.isInspectPlaying(), "the jump never restarts or cancels the inspection");
        assertEquals("anim.test.inspect", controller.inspectAnimation(), "and the same clip keeps playing");
    }

    @Test
    void anInspectionCompletesOnceAndReleasesThePoseToTheRunningState() {
        WeaponViewController controller = activated();
        for (int tick = 0; tick < 20; tick++) {
            controller.tick(pack, definition, 10, TICK, sprinting());
        }
        assertTrue(controller.playInspect(pack, definition, "anim.test.inspect", 0.4));
        for (int tick = 0; tick < 24 && controller.isInspectPlaying(); tick++) {
            controller.tick(pack, definition, 10, TICK, sprinting());
            if (controller.isInspectPlaying()) {
                // The entry hands over from the pose that was on screen - the sprint, which already carries the walk - so the
                // first frames travel between SPRINT_ROOT and inspect + walk and settle on the latter.
                double value = firstFrame(controller);
                assertTrue(value >= Math.min(SPRINT_ROOT, 4.0 + 5.0) - 1.0E-4
                                && value <= Math.max(SPRINT_ROOT, 4.0 + 5.0) + 1.0E-4,
                        "the inspection plus the walk owns the pose while it plays (tick " + tick + ": " + value + ")");
                if (tick >= 3) {
                    assertEquals(4.0 + 5.0, value, 1.0E-4,
                            "and the entry has finished by then (tick " + tick + ")");
                }
            }
        }
        assertFalse(controller.isInspectPlaying(), "the completion is detected");

        // The release hands the pose back to the locomotion - which is the sprint the player is still holding - inside the
        // inspection's own blend. The completed clip must never be seen again, and the finished inspect+walk value must not
        // stay on screen underneath the running start.
        for (int tick = 0; tick < 12; tick++) {
            controller.tick(pack, definition, 10, TICK, sprinting());
            double y = firstFrame(controller);
            assertTrue(y <= 4.0 + 5.0 - 0.5,
                    "the completed inspection releases its pose instead of lingering under the sprint (tick " + tick
                            + ": " + y + ")");
            assertTrue(controller.locomotionTimeline().state().isRunningSequence(),
                    "and the locomotion returned to the sprint (tick " + tick + ": "
                            + controller.locomotionTimeline().state() + ")");
        }
        assertEquals(SPRINT_ROOT, firstFrame(controller), 1.0E-4, "the sprint owns the pose again");
    }

    @Test
    void aReloadStaysExactThroughAJumpAndLandingWhenTheJumpOverlayIsOff() {
        // RELOADING_WITH_JUMPING is off in the shipped settings: the reload owns the pose for its whole duration, so no frame
        // of the take-off, the airborne phase or the landing may move it.
        WeaponViewController controller = activated();
        for (int tick = 0; tick < 20; tick++) {
            controller.tick(pack, definition, 10, TICK, idle());
        }
        assertTrue(controller.playReload(pack, definition, "anim.test.reload", 6.0, 0.15));
        for (int tick = 0; tick < 6; tick++) {
            controller.tick(pack, definition, 10, TICK, idle());
        }
        assertEveryFrame(controller, "the reload owns the pose", 1.0);

        for (int tick = 0; tick < 14; tick++) {
            controller.tick(pack, definition, 10, TICK, airborne(idle(), Math.max(0.0, 0.42 - tick * 0.05)));
            assertTrue(controller.isReloadPlaying(), "the jump keeps the reload");
            assertEveryFrame(controller, "airborne reload (RELOADING_WITH_JUMPING off)", 1.0);
        }
        for (int tick = 0; tick < 12; tick++) {
            controller.tick(pack, definition, 10, TICK, idle());
            assertEveryFrame(controller, "landed reload", 1.0);
        }
    }

    // ------------------------------------------------------------------ helpers

    /**
     * Settles onto a ground state, leaves the ground and asserts that the airborne hand-over is a continuous fade: no frame
     * steps, the value never leaves the interval spanned by the two poses, and the airborne pose owns the pose once
     * {@link #AIRBORNE_FADE_TICKS} have passed.
     */
    private void assertTakeOffIsContinuous(MovementState ground, double groundValue, double airborneValue, String label) {
        WeaponViewController controller = activated();
        for (int tick = 0; tick < 20; tick++) {
            controller.tick(pack, definition, 10, TICK, ground);
        }
        assertEquals(groundValue, firstFrame(controller), 1.0E-4, label + ": the ground pose owns the pose");

        double lowest = Math.min(groundValue, airborneValue);
        double highest = Math.max(groundValue, airborneValue);
        double previous = lastFrame(controller);
        for (int tick = 0; tick < AIRBORNE_FADE_TICKS; tick++) {
            // A constant upward velocity keeps the authored take-off displacement fully applied, which is what makes the
            // destination value of the fade predictable.
            controller.tick(pack, definition, 10, TICK, airborne(ground, 0.42));
            double current = firstFrame(controller);
            assertTrue(Math.abs(current - previous) <= CONTINUITY_EPSILON,
                    label + ": the hand-over must not step between two frames (tick " + tick + ": " + previous + " -> "
                            + current + ")");
            assertTrue(current >= lowest - CONTINUITY_EPSILON && current <= highest + CONTINUITY_EPSILON,
                    label + ": every frame of the fade stays between the two poses (tick " + tick + ": " + current + ")");
            previous = lastFrame(controller);
        }
        assertEquals(airborneValue, firstFrame(controller), 0.02,
                label + ": the airborne pose owns the pose once the hand-over has run");
    }

    /**
     * Jumps, then touches down and asserts the reverse hand-over: continuous frames, and the ground pose back at the end.
     */
    private void assertLandingIsContinuous(MovementState ground, double airborneValue, double groundValue, String label) {
        WeaponViewController controller = activated();
        for (int tick = 0; tick < 20; tick++) {
            controller.tick(pack, definition, 10, TICK, ground);
        }
        for (int tick = 0; tick < AIRBORNE_FADE_TICKS; tick++) {
            controller.tick(pack, definition, 10, TICK, airborne(ground, 0.42));
        }
        assertEquals(airborneValue, firstFrame(controller), 0.02, label + ": the airborne pose owns the pose");

        double previous = lastFrame(controller);
        for (int tick = 0; tick < 30; tick++) {
            controller.tick(pack, definition, 10, TICK, ground);
            double current = firstFrame(controller);
            // The landing reaction is allowed to dip and settle, so only the tick the player touches down has to be
            // frame-continuous with the airborne pose; afterwards the reaction must still move continuously.
            assertTrue(Math.abs(current - previous) <= (tick == 0 ? CONTINUITY_EPSILON : 1.2),
                    label + ": the touch-down must not step between two frames (tick " + tick + ": " + previous + " -> "
                            + current + ")");
            previous = lastFrame(controller);
        }
        assertEquals(groundValue, firstFrame(controller), 1.0E-3,
                label + ": the ground pose is back after the landing reaction");
    }

    private WeaponViewController activated() {
        WeaponViewController controller = new WeaponViewController();
        controller.activate(OWNER, pack, definition, 10);
        return controller;
    }

    private double firstFrame(WeaponViewController controller) {
        return rootY(controller.poseFor(pack, definition, 10, 0.0F));
    }

    private double lastFrame(WeaponViewController controller) {
        return rootY(controller.poseFor(pack, definition, 10, 0.999F));
    }

    private void assertEveryFrame(WeaponViewController controller, String phase, double expected) {
        for (float frame : new float[]{0.0F, 0.25F, 0.5F, 0.75F, 0.999F}) {
            assertEquals(expected, rootY(controller.poseFor(pack, definition, 10, frame)), 1.0E-4,
                    phase + " at partial tick " + frame);
        }
    }

    private static double rootY(WeaponPose pose) {
        assertNotNull(pose, "the controller must compose a pose");
        assertNotNull(pose.bone("base"), "the composed pose must own the root");
        return pose.bone("base").position().y();
    }

    private static MovementState idle() {
        return MovementState.of(0.0, 0.0, false, false, LocomotionIntent.NONE, 0.0);
    }

    private static MovementState walking() {
        return MovementState.of(1.0, 0.0, false, false,
                new LocomotionIntent(true, false, true, false, false, false, false, true, 1.0), 0.0);
    }

    private static MovementState walkingBackward() {
        return MovementState.of(-1.0, 0.0, false, false,
                new LocomotionIntent(true, false, false, true, false, false, false, true, 1.0), 0.0);
    }

    private static MovementState walkingLeft() {
        return MovementState.of(0.0, -1.0, false, false,
                new LocomotionIntent(true, false, false, false, true, false, false, true, 1.0), 0.0);
    }

    private static MovementState walkingRight() {
        return MovementState.of(0.0, 1.0, false, false,
                new LocomotionIntent(true, false, false, false, false, true, false, true, 1.0), 0.0);
    }

    private static MovementState sprinting() {
        return MovementState.of(1.0, 0.0, true, false,
                new LocomotionIntent(true, true, true, false, false, false, false, true, 1.5), 0.0);
    }

    private static MovementState airborne(MovementState ground, double verticalVelocity) {
        return MovementState.of(ground.forward(), ground.right(), ground.sprinting(), true, ground.intent(),
                verticalVelocity);
    }

    private void write(String path, String content) throws Exception {
        Path file = root.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
    }

    private static String animations() {
        return """
                {
                  "format_version": "1.8.0",
                  "animations": {
                    "anim.test.idle": { "loop": true, "animation_length": 2.0,
                      "bones": { "base": { "position": [0, 0, 0] } } },
                    "anim.test.inspect": { "animation_length": 4.0,
                      "bones": { "base": { "position": [0, 4, 0] } } },
                    "anim.test.reload": { "animation_length": 4.0,
                      "bones": { "base": { "position": [0, 1, 0] } } },
                    "anim.model.walk_forward": { "loop": true, "animation_length": 0.7917,
                      "bones": { "base": { "position": [0, 5, 0] } } },
                    "anim.model.walk_backward": { "loop": true, "animation_length": 0.7917,
                      "bones": { "base": { "position": [0, 8, 0] } } },
                    "anim.model.walk_left": { "loop": true, "animation_length": 0.7917,
                      "bones": { "base": { "position": [0, 6, 0] } } },
                    "anim.model.walk_right": { "loop": true, "animation_length": 0.7917,
                      "bones": { "base": { "position": [0, 7, 0] } } },
                    "anim.model.walk_aiming": { "loop": true, "animation_length": 0.7917,
                      "bones": { "base": { "position": [0, 9, 0] } } },
                    "anim.model.run_start": { "animation_length": 0.5,
                      "bones": { "base": { "position": [0, 3, 0] } } },
                    "anim.model.run": { "loop": true, "animation_length": 0.62,
                      "bones": { "base": { "position": [0, 3, 0] } } },
                    "anim.model.run_hold": { "loop": true, "animation_length": 0.62,
                      "bones": { "base": { "position": [0, 3, 0] } } },
                    "anim.model.run_end": { "animation_length": 0.56,
                      "bones": { "base": { "position": [0, 3, 0] } } },
                    "anim.model.off_ground": { "animation_length": 0.3333,
                      "bones": { "base": { "position": [0, 1, 0] } } },
                    "anim.model.jump_start": { "animation_length": 0.4167,
                      "bones": { "base": { "position": [0, 2, 0] } } },
                    "anim.model.jump_loop": { "loop": true, "animation_length": 0.4167,
                      "bones": { "base": { "position": [0, 2, 0] } } },
                    "anim.model.sprint_jump_start": { "animation_length": 0.5,
                      "bones": { "base": { "position": [0, 3, 0] } } },
                    "anim.model.sprint_jump_loop": { "loop": true, "animation_length": 1.5,
                      "bones": { "base": { "position": [0, 3, 0] } } },
                    "anim.model.land": { "loop": false, "animation_length": 0.6333,
                      "bones": { "base": { "position": { "0.0": [0, 2, 0], "0.15": [0, -1, 0],
                        "0.45": [0, 0, 0], "0.6333": [0, 0, 0] } } } }
                  }
                }
                """;
    }

    private WeaponDefinition definition() {
        return new WeaponDefinition(
                new ResourceId(NAMESPACE, "test/weapon"),
                new ResourceId(NAMESPACE, "test_weapon"),
                "testpack:test_weapon",
                "test_weapon",
                WeaponType.GUN,
                DISPLAY,
                List.of(),
                1.0,
                null,
                List.of(),
                1,
                false,
                WeaponDefinition.DEFAULT_TIME_BETWEEN_BURSTS,
                600,
                null,
                null,
                null,
                null,
                new WeaponDefinition.Aiming(true, false, false, 1.5, "linear", "smooth", 1.0, 1.0, null, null),
                List.of(),
                List.of(),
                null,
                Map.of(),
                Map.of(),
                null,
                null,
                List.of(new WeaponDefinition.AnimationSelection("anim.test.idle", 2.0, null)),
                List.of(),
                List.of(),
                List.of(new WeaponDefinition.AnimationSelection("anim.test.inspect", 4.0, null)),
                List.of(),
                List.of(),
                null,
                null,
                null);
    }
}
