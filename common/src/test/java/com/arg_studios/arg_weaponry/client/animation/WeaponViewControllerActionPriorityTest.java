package com.arg_studios.arg_weaponry.client.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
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
import com.arg_studios.arg_weaponry.weapon.animation.LocomotionState;
import com.arg_studios.arg_weaponry.weapon.animation.AnimationBlendSettings;
import com.arg_studios.arg_weaponry.weapon.animation.MovementLayer;
import com.arg_studios.arg_weaponry.weapon.animation.MovementState;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponAnimationCache;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;

/**
 * The animation-category permissions, as the renderer sees them.
 *
 * <p>The controller is driven through a real (temporary) content pack here, so every assertion is about the pose a caller
 * renders rather than about a flag. The settings are compile-time constants, so these tests pin the shipped defaults:
 * a permitted combination composes the locomotion overlay into the action's final pose, and a combination with no
 * permission (a reload while airborne, an aim overlay over an inspection) stays suppressed.</p>
 *
 * <p>The four draw and four holster permissions are exercised through {@link WeaponViewController#playEquip} and
 * {@link WeaponViewController#playHolster}, which is also what verifies that the controller knows which of the two it is
 * playing instead of inferring it from a clip name.</p>
 */
class WeaponViewControllerActionPriorityTest {

    private static final String NAMESPACE = "testpack";
    private static final ResourceId DISPLAY = new ResourceId(NAMESPACE, "test/weapon");
    private static final WeaponViewController.Owner OWNER = new WeaponViewController.Owner(3, "testpack:test_weapon");
    private static final double TICK = 0.05;

    /**
     * The root a steady sprint renders: the authored run loop mixed with the directional walk, because
     * {@code WALKING_WITH_SPRINTING} lets the walk contribute to the sprint pose.
     */
    private static final double SPRINT_ROOT = AnimationBlendSettings.WALKING_WITH_SPRINTING
            ? 3.0 + (5.0 - 3.0) * MovementLayer.RUN_STATE_WALK_SHARE : 3.0;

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
        write("assets/" + NAMESPACE + "/animations/test/anim.animation.json", """
                {
                  "format_version": "1.8.0",
                  "animations": {
                    "anim.test.idle": {
                      "loop": true,
                      "animation_length": 2.0,
                      "bones": { "base": { "position": [0, 0, 0] } }
                    },
                    "anim.test.reload": {
                      "animation_length": 1.0,
                      "bones": { "base": { "position": [0, 1, 0] } }
                    },
                    "anim.test.inspect": {
                      "animation_length": 1.0,
                      "bones": { "base": { "position": [0, 2, 0] } }
                    },
                    "anim.test.fire": {
                      "animation_length": 0.6,
                      "bones": { "base": { "position": [0, 8, 0] } }
                    },
                    "anim.test.aim_in": {
                      "animation_length": 0.3,
                      "bones": { "base": { "position": [0, 4, 0] } }
                    },
                    "anim.model.walk_forward": {
                      "loop": true,
                      "animation_length": 0.8,
                      "bones": { "base": { "position": [0, 5, 0] } }
                    },
                    "anim.model.walk_aiming": {
                      "loop": true,
                      "animation_length": 0.8,
                      "bones": { "base": { "position": [0, 9, 0] } }
                    },
                    "anim.model.off_ground": {
                      "loop": true,
                      "animation_length": 0.8,
                      "bones": { "base": { "position": [0, 6, 0] } }
                    },
                    "anim.model.run_start": {
                      "animation_length": 0.3333,
                      "bones": { "base": { "position": [0, 3, 0] } }
                    },
                    "anim.model.run": {
                      "loop": true,
                      "animation_length": 0.62,
                      "bones": { "base": { "position": [0, 3, 0] } }
                    },
                    "anim.model.run_end": {
                      "animation_length": 0.42,
                      "bones": { "base": { "position": [0, 3, 0] } }
                    }
                  }
                }
                """);
        pack = new ContentPack(NAMESPACE, ContentPackSource.BUNDLED,
                new PackMetadata(null, null, null, NAMESPACE, null, null), root, List.of(NAMESPACE));
        definition = definition();
    }

    @Test
    void aReloadComposesThePermittedWalkOverItsAuthoredPose() {
        WeaponViewController walking = activated();
        WeaponViewController standing = activated();
        MovementState moving = new MovementState(1.0, 0.0, false);
        // Settle the walk blend first, so the number read below is exactly one gait amplitude.
        for (int tick = 0; tick < 20; tick++) {
            walking.tick(pack, definition, 10, TICK, moving);
        }
        assertTrue(walking.playReload(pack, definition, "anim.test.reload", 2.0));
        assertTrue(standing.playReload(pack, definition, "anim.test.reload", 2.0));

        for (int tick = 0; tick < 5; tick++) {
            walking.tick(pack, definition, 10, TICK, moving);
            standing.tick(pack, definition, 10, TICK, MovementState.STILL);
        }

        // RELOADING_WITH_WALKING is enabled, so the walk clip drives the root under the reload's own authored root.
        assertEquals(1.0, rootY(standing), 1.0E-6, "a standing player sees the authored reload");
        assertEquals(6.0, rootY(walking), 1.0E-4,
                "a permitted walk is composed into the reload instead of being ignored");
    }

    @Test
    void anInspectionComposesThePermittedWalkButNeverTheAimOverlay() {
        WeaponViewController walking = activated();
        WeaponViewController standing = activated();
        MovementState moving = new MovementState(1.0, 0.0, false);
        for (int tick = 0; tick < 20; tick++) {
            walking.tick(pack, definition, 10, TICK, moving, true);
        }
        assertTrue(walking.playInspect(pack, definition, "anim.test.inspect", 2.0));
        assertTrue(standing.playInspect(pack, definition, "anim.test.inspect", 2.0));

        for (int tick = 0; tick < 5; tick++) {
            walking.tick(pack, definition, 10, TICK, moving, true);
            standing.tick(pack, definition, 10, TICK, MovementState.STILL, true);
        }

        assertEquals(2.0, rootY(standing), 1.0E-6,
                "the inspection owns the pose of a standing player, aim or no aim");
        // The aim overlay contributes 4.0 on its own (see theAimingOverlayReturnsAfterTheActionEnds); the aim-walk clip adds
        // 9.0. INSPECT_WITH_WALKING composes the gait, inspection has no aiming permission and keeps the aim layer out.
        assertEquals(11.0, rootY(walking), 1.0E-4,
                "a permitted walk is composed into the inspection while the aim layer stays suppressed");
    }

    @Test
    void aReloadIgnoresTheJumpPoseWhenReloadingWithJumpingIsOff() {
        WeaponViewController jumping = activated();
        WeaponViewController standing = activated();
        MovementState airborne = MovementState.of(0.0, 0.0, false, true);
        for (int tick = 0; tick < 10; tick++) {
            jumping.tick(pack, definition, 10, TICK, airborne);
        }
        assertTrue(rootY(jumping) > 1.0, "the jump pose is visible before the reload");

        assertTrue(jumping.playReload(pack, definition, "anim.test.reload", 2.0));
        assertTrue(standing.playReload(pack, definition, "anim.test.reload", 2.0));
        for (int tick = 0; tick < 5; tick++) {
            jumping.tick(pack, definition, 10, TICK, airborne);
            standing.tick(pack, definition, 10, TICK, MovementState.STILL);
        }

        assertEquals(1.0, rootY(standing), 1.0E-6, "the reload clip owns the standing pose");
        assertEquals(1.0, rootY(jumping), 1.0E-6,
                "RELOADING_WITH_JUMPING = false keeps the airborne pose out of the reload");
    }

    @Test
    void anInspectAndAReloadDoNotBlendWithAnActiveSprint() {
        MovementState sprinting = new MovementState(1.0, 0.0, true);

        WeaponViewController inspecting = activated();
        for (int tick = 0; tick < 20; tick++) {
            inspecting.tick(pack, definition, 10, TICK, sprinting);
        }
        assertTrue(rootY(inspecting) > 1.0, "the run clip owns the pose before the inspection");
        assertTrue(inspecting.playInspect(pack, definition, "anim.test.inspect", 2.0));
        for (int tick = 0; tick < 6; tick++) {
            inspecting.tick(pack, definition, 10, TICK, sprinting);
        }
        // INSPECT_WITH_SPRINTING = false keeps the *run* out of the inspection - no run, run_start or run_end pose is
        // composed under it. A grounded inspection still shows the directional walk instead (the movement layer's
        // inspectGroundedWalk override, 5.0 here), which is what keeps a sprinting player's movement readable while the
        // clip plays and what makes a direction change under it continuous.
        assertEquals(7.0, rootY(inspecting), 1.0E-4,
                "INSPECT_WITH_SPRINTING = false suppresses the run; the directional walk is the inspection's movement");

        WeaponViewController reloading = activated();
        for (int tick = 0; tick < 20; tick++) {
            reloading.tick(pack, definition, 10, TICK, sprinting);
        }
        assertTrue(rootY(reloading) > 1.0, "the run clip owns the pose before the reload");
        assertTrue(reloading.playReload(pack, definition, "anim.test.reload", 2.0, 0.15));
        for (int tick = 0; tick < 6; tick++) {
            reloading.tick(pack, definition, 10, TICK, sprinting);
        }
        assertEquals(1.0, rootY(reloading), 1.0E-4,
                "RELOADING_WITH_SPRINTING = false leaves the reload alone while sprinting");
    }

    @Test
    void anInspectionIgnoresTheJumpPoseWhenInspectWithJumpingIsOff() {
        WeaponViewController controller = activated();
        MovementState airborne = MovementState.of(0.0, 0.0, false, true);
        for (int tick = 0; tick < 10; tick++) {
            controller.tick(pack, definition, 10, TICK, airborne);
        }
        assertTrue(controller.playInspect(pack, definition, "anim.test.inspect", 2.0));
        for (int tick = 0; tick < 6; tick++) {
            controller.tick(pack, definition, 10, TICK, airborne);
        }
        assertEquals(2.0, rootY(controller), 1.0E-6,
                "INSPECT_WITH_JUMPING = false keeps the airborne pose out of the inspection");
    }

    @Test
    void theAimingOverlayReturnsAfterTheActionEnds() {
        WeaponViewController controller = activated();
        assertTrue(controller.playInspect(pack, definition, "anim.test.inspect", 2.0));
        controller.tick(pack, definition, 10, TICK, MovementState.STILL, true);
        assertEquals(2.0, rootY(controller), 1.0E-6, "the inspection still owns the pose");

        controller.finishInspect(pack, definition);
        for (int tick = 0; tick < 6; tick++) {
            controller.tick(pack, definition, 10, TICK, MovementState.STILL, true);
        }

        assertEquals(4.0, rootY(controller), 1.0E-4,
                "once the inspection ends, the aim overlay is applied again - it was hidden, not forgotten");
    }

    // ---------------------------------------------------------------- aim interruption

    @Test
    void anInspectionEndsOnTheCallThatInterruptsItAndTheAimTakesThePoseOver() {
        WeaponViewController controller = activated();
        assertTrue(controller.playInspect(pack, definition, "anim.test.inspect", 4.0));
        controller.tick(pack, definition, 10, TICK, MovementState.STILL, true);
        assertEquals(2.0, rootY(controller), 1.0E-6,
                "the inspection owns the pose and the aim overlay is suppressed under it");
        assertTrue(controller.isInspectPlaying());

        // Exactly what the aim input does on the tick the aim button goes down: the inspection is ended, not waited out.
        controller.finishInspect(pack, definition);
        assertFalse(controller.isInspectPlaying(),
                "the clip stops on the interrupting call - the authored 4 s duration is never waited for");
        assertNull(controller.inspectAnimation(), "and playback is handed back at the same instant");

        // The aim overlay takes the pose over within its own short fade - far inside the inspection's remaining duration.
        int framesStillInspecting = 0;
        for (int tick = 0; tick < 4; tick++) {
            controller.tick(pack, definition, 10, TICK, MovementState.STILL, true);
            for (float frame : new float[]{0.0F, 0.5F, 0.999F}) {
                if (Math.abs(rootY(controller, frame) - 2.0) < 1.0E-4) {
                    framesStillInspecting++;
                }
            }
        }
        assertEquals(0, framesStillInspecting,
                "no frame after the interruption is still the inspection pose - the aim owns the pose");
        assertEquals(4.0, rootY(controller), 1.0E-4,
                "the aim overlay is what is left on screen (its own authored offset)");
    }

    @Test
    void interruptingAnInspectionLeavesTheReloadAlone() {
        WeaponViewController controller = activated();
        assertTrue(controller.playReload(pack, definition, "anim.test.reload", 2.0, 0.15));
        controller.tick(pack, definition, 10, TICK, MovementState.STILL, true);
        assertEquals(1.0, rootY(controller), 1.0E-6, "the reload owns the pose");

        // The aim input only ever ends an *inspection*; a reload is not interrupted by aiming, so nothing changes here.
        assertFalse(controller.isInspectPlaying(), "a reload is not an inspection");
        assertTrue(controller.isReloadPlaying(), "and the reload keeps playing");
        controller.tick(pack, definition, 10, TICK, MovementState.STILL, true);
        assertEquals(1.0, rootY(controller), 1.0E-6, "the reload pose is untouched");
    }

    // ---------------------------------------------------------------- category permissions

    @Test
    void aShotOnTheMoveKeepsTheGait() {
        WeaponViewController controller = activated();
        MovementState walking = new MovementState(1.0, 0.0, false);
        for (int tick = 0; tick < 10; tick++) {
            controller.tick(pack, definition, 10, TICK, walking);
        }
        assertTrue(rootY(controller) > 1.0, "the walk pose is visible before the shot");

        assertTrue(controller.playFire(pack, definition, 10));
        for (int tick = 0; tick < 6; tick++) {
            controller.tick(pack, definition, 10, TICK, walking);
        }

        // The shot authors 8.0 on the root and the walk clip adds 5.0: the recoil and the gait are both there.
        assertEquals(13.0, rootY(controller), 1.0E-4,
                "FIRING_WITH_WALKING keeps the gait composed under the recoil");
    }

    @Test
    void aShotInTheAirInheritsThePermittedJumpPose() {
        WeaponViewController controller = activated();
        MovementState airborne = MovementState.of(0.0, 0.0, false, true);
        for (int tick = 0; tick < 10; tick++) {
            controller.tick(pack, definition, 10, TICK, airborne);
        }
        assertTrue(rootY(controller) > 1.0, "the jump pose is visible before the shot");

        assertTrue(controller.playFire(pack, definition, 10));
        for (int tick = 0; tick < 6; tick++) {
            controller.tick(pack, definition, 10, TICK, airborne);
        }

        // The shot authors 8.0 and the airborne clip adds 6.0: FIRING_WITH_JUMPING is enabled, so both are composed.
        assertEquals(14.0, rootY(controller), 1.0E-4,
                "FIRING_WITH_JUMPING keeps the airborne pose composed under the recoil");
    }

    @Test
    void aReloadStartedWhileAimingBlendsFromTheAimedPose() {
        WeaponViewController controller = activated();
        for (int tick = 0; tick < 10; tick++) {
            controller.tick(pack, definition, 10, TICK, MovementState.STILL, true);
        }
        assertEquals(4.0, rootY(controller), 1.0E-4, "the aim overlay owns the pose");

        assertTrue(controller.playReload(pack, definition, "anim.test.reload", 2.0, 0.15));
        assertEquals(4.0, rootY(controller), 1.0E-4,
                "an aimed hand-off keeps its cross-fade; the walk-aiming permission governs the walk_aiming clip only");

        for (int tick = 0; tick < 10; tick++) {
            controller.tick(pack, definition, 10, TICK, MovementState.STILL, true);
        }
        assertEquals(1.0, rootY(controller), 1.0E-4, "and the reload settles on its own authored pose");
    }

    @Test
    void aReloadStartedDuringTheRunEndRecoveryNeverDisplaysARunningPose() {
        WeaponViewController controller = activated();
        MovementState sprinting = new MovementState(1.0, 0.0, true);
        for (int tick = 0; tick < 20; tick++) {
            controller.tick(pack, definition, 10, TICK, sprinting);
        }
        assertEquals(SPRINT_ROOT, rootY(controller), 1.0E-4, "the run owns the pose");

        // The sprint is released: the run-end recovery (COMPLETE_RUNNING) owns the pose - exactly the window a reload can
        // be started in, and the one where the recovery used to be classified as a *walking* pose and composed on top of the
        // reload for its whole duration.
        MovementState walked = new MovementState(1.0, 0.0, false);
        controller.tick(pack, definition, 10, TICK, walked);
        assertEquals(LocomotionState.COMPLETE_RUNNING, controller.locomotionTimeline().state(),
                "the run-end recovery is playing");
        assertEquals(SPRINT_ROOT, rootY(controller), 1.0E-4,
                "and it is on screen (run_end is mixed with the directional walk the same way the loop is)");

        assertTrue(controller.playReload(pack, definition, "anim.test.reload", 2.0, 0.15));
        for (int tick = 0; tick < 8; tick++) {
            controller.tick(pack, definition, 10, TICK, walked);
            double value = rootY(controller);
            if (tick < 4) {
                // The reload's entry starts on the pose that is on screen - the recovery - so the weapon moves out of it
                // instead of jumping, and its authored transition takes it down onto the reload pose. What matters is that
                // the value never leaves the span between the two, and that the recovery is gone once the fade is over.
                assertTrue(value >= 1.0 - 1.0E-4 && value <= SPRINT_ROOT + 1.0E-4,
                        "the reload entry may only fade from the pose on screen into the reload (tick " + tick + ": " + value
                                + ")");
            } else {
                assertEquals(1.0, value, 1.0E-4,
                        "RELOADING_WITH_SPRINTING keeps every clip of the running sequence - run_end included - out of "
                                + "the reload (tick " + tick + ")");
            }
        }
    }

    @Test
    void aDrawBlendsWithAllFourPermittedMovementStates() {
        assertEquals(1.0, drawRootY(MovementState.STILL, false), 1.0E-4, "draw + idle composes no gait");
        assertEquals(6.0, drawRootY(new MovementState(1.0, 0.0, false), false), 1.0E-4,
                "DRAW_WITH_WALKING composes the walk under the draw");
        assertEquals(1.0, drawRootY(new MovementState(1.0, 0.0, true), false), 1.0E-4,
                "DRAW_WITH_RUNNING = false leaves the run pose out of the draw");
        assertEquals(1.0, drawRootY(MovementState.of(0.0, 0.0, false, true), false), 1.0E-4,
                "DRAW_WITH_JUMPING = false leaves the airborne pose out of the draw: the draw owns the pose in the air");
    }

    @Test
    void aHolsterBlendsWithAllFourPermittedMovementStates() {
        assertEquals(1.0, drawRootY(MovementState.STILL, true), 1.0E-4, "holster + idle composes no gait");
        assertEquals(6.0, drawRootY(new MovementState(1.0, 0.0, false), true), 1.0E-4,
                "HOLSTER_WITH_WALKING composes the walk under the holster");
        assertEquals(1.0 + SPRINT_ROOT, drawRootY(new MovementState(1.0, 0.0, true), true), 1.0E-4,
                "HOLSTER_WITH_RUNNING composes the sprint pose under the holster");
        assertEquals(7.0, drawRootY(MovementState.of(0.0, 0.0, false, true), true), 1.0E-4,
                "HOLSTER_WITH_JUMPING composes the airborne pose under the holster");
    }

    @Test
    void aReloadComposesTheActualWalkAimingClip() {
        WeaponViewController controller = activated();
        MovementState aimingWalk = new MovementState(1.0, 0.0, false);
        for (int tick = 0; tick < 20; tick++) {
            controller.tick(pack, definition, 10, TICK, aimingWalk, true);
        }
        assertEquals(4.0, rootY(controller), 1.0E-4, "the aim overlay owns the pose before the reload");

        assertTrue(controller.playReload(pack, definition, "anim.test.reload", 2.0, 0.15));
        for (int tick = 0; tick < 5; tick++) {
            controller.tick(pack, definition, 10, TICK, aimingWalk, true);
        }

        // RELOADING_WITH_WALK_AIMING governs the dedicated walk_aiming clip, not a generic aiming flag: the reload's
        // authored 1.0 and the aim-walk clip's 9.0 are both composed (the aim overlay itself stays suppressed).
        assertEquals(10.0, rootY(controller), 1.0E-4,
                "the dedicated walk_aiming animation is composed into the reload");
    }

    @Test
    void anInspectionAndAReloadStartedWhileWalkingBlendFromTheWalkPose() {
        MovementState walking = new MovementState(1.0, 0.0, false);

        WeaponViewController inspecting = activated();
        for (int tick = 0; tick < 10; tick++) {
            inspecting.tick(pack, definition, 10, TICK, walking);
        }
        assertEquals(5.0, rootY(inspecting), 1.0E-4, "the walk pose is on screen");
        assertTrue(inspecting.playInspect(pack, definition, "anim.test.inspect", 2.0));
        assertEquals(5.0, rootY(inspecting), 1.0E-4,
                "INSPECT_WITH_WALKING keeps the cross-fade from the displayed walk pose");

        WeaponViewController reloading = activated();
        for (int tick = 0; tick < 10; tick++) {
            reloading.tick(pack, definition, 10, TICK, walking);
        }
        assertEquals(5.0, rootY(reloading), 1.0E-4, "the walk pose is on screen");
        assertTrue(reloading.playReload(pack, definition, "anim.test.reload", 2.0, 0.15));
        assertEquals(5.0, rootY(reloading), 1.0E-4,
                "RELOADING_WITH_WALKING keeps the cross-fade from the displayed walk pose");
    }

    // ---------------------------------------------------------------- helpers

    /**
     * Draws or holsters while the player is in one movement state and returns the composed root offset.
     *
     * @param movement the movement to settle into before the clip starts
     * @param holster  {@code true} to start a holster clip, {@code false} for a draw
     * @return the evaluated root {@code y} of the composed pose
     */
    private double drawRootY(MovementState movement, boolean holster) {
        WeaponViewController controller = activated();
        for (int tick = 0; tick < 20; tick++) {
            controller.tick(pack, definition, 10, TICK, movement);
        }
        boolean started = holster
                ? controller.playHolster(pack, definition, "anim.test.reload", 2.0)
                : controller.playEquip(pack, definition, "anim.test.reload", 2.0);
        assertTrue(started, (holster ? "the holster" : "the draw") + " clip starts");
        for (int tick = 0; tick < 6; tick++) {
            controller.tick(pack, definition, 10, TICK, movement);
        }
        return rootY(controller);
    }

    private double rootY(WeaponViewController controller) {
        return rootY(controller, 0.0F);
    }

    private double rootY(WeaponViewController controller, float partialTick) {
        WeaponPose pose = controller.poseFor(pack, definition, 10, partialTick);
        return pose == null || pose.bone("base") == null ? Double.NaN : pose.bone("base").position().y();
    }

    private WeaponViewController activated() {
        WeaponViewController controller = new WeaponViewController();
        controller.activate(OWNER, pack, definition, 10);
        assertEquals("anim.test.idle", controller.idleAnimation());
        return controller;
    }

    private void write(String path, String content) throws Exception {
        Path file = root.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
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
                new WeaponDefinition.Aiming(true, false, false, 1.5, "linear", "smooth", 1.0, 1.0,
                        "anim.test.aim_in", null),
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
                List.of(),
                List.of(),
                List.of(new WeaponDefinition.AnimationSelection("anim.test.fire", 0.6, null)),
                null,
                null,
                null);
    }
}
