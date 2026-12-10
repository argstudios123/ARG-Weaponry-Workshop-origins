package com.arg_studios.arg_weaponry.client.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
 * Issue 2 at the animation controller: switching weapons while sprint-jumping ends in {@code run_start}, not in the run loop.
 *
 * <p>The whole client path is exercised here - the draw clip owning the pose, the movement layer's release of the sprint
 * under it, the touch-down and the sprint re-prime - because the reported defect was a <em>state transition</em> problem: the
 * draw's end must leave the pose at {@code run_start} and only then at the continuous run animation, and the airborne pose
 * must not be replaced by a grounded one while the player is still in the air.</p>
 *
 * <p>The clips are authored so the root {@code y} names what is drawn: idle {@code 0}, the draw {@code 1}, the run
 * {@code 3}, the walk under an inspection {@code 5}, the sprint-jump hold {@code 7} and {@code run_start} a {@code 0 -> 3}
 * ramp.</p>
 */
class WeaponViewControllerDrawSprintTest {

    private static final String NS = "testpack";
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
        write("assets/" + NS + "/display/test/weapon.json", """
                { "animations": "testpack:test/anim", "model": "testpack:test/model", "texture": "testpack:test/texture" }
                """);
        write("assets/" + NS + "/animations/test/anim.animation.json", animations());
        pack = new ContentPack(NS, ContentPackSource.BUNDLED,
                new PackMetadata(null, null, null, NS, null, null), root, List.of(NS));
        definition = definition();
    }

    @Test
    void aDrawDuringASprintJumpOwnsThePoseAndReprimesOnLanding() {
        WeaponViewController controller = activated();
        for (int tick = 0; tick < 20; tick++) {
            controller.tick(pack, definition, 10, TICK, sprinting(false));
        }
        assertEquals(LocomotionState.RUNNING, controller.locomotionTimeline().state(), "the player is sprinting");

        for (int tick = 0; tick < 8; tick++) {
            controller.tick(pack, definition, 10, TICK, sprinting(true));
        }
        assertEquals(LocomotionState.OFF_GROUND_SPRINTING, controller.locomotionTimeline().state(),
                "the player is sprint-jumping");

        // The switch. The draw owns the pose for its whole duration: neither the sprint-jump nor the run may compose into
        // it (DRAW_WITH_JUMPING and DRAW_WITH_RUNNING are off), and the state machine must stay on the airborne branch.
        assertTrue(controller.playEquip(pack, definition, "anim.test.draw", 0.5), "the draw clip starts");
        for (int tick = 0; tick < 8; tick++) {
            controller.tick(pack, definition, 10, TICK, sprinting(true));
            assertEquals(LocomotionState.OFF_GROUND_SPRINTING, controller.locomotionTimeline().state(),
                    "no ground state may be entered while the player is airborne (tick " + tick + ")");
            assertEquals(1.0, y(controller), 1.0E-4,
                    "the draw owns the pose - the jump pose is not blended into it (tick " + tick + ")");
        }

        // The draw ends while the player is still airborne: same rule.
        controller.finishEquip(pack, definition);
        for (int tick = 0; tick < 6; tick++) {
            controller.tick(pack, definition, 10, TICK, sprinting(true));
            assertEquals(LocomotionState.OFF_GROUND_SPRINTING, controller.locomotionTimeline().state(),
                    "the draw's end must not force a grounded run in the air (tick " + tick + ")");
        }

        // The touch-down re-primes the sprint through run_start, exactly like the ground path, and the loop only follows it.
        controller.tick(pack, definition, 10, TICK, sprinting(false));
        assertEquals(LocomotionState.PREPARE_RUNNING, controller.locomotionTimeline().state(),
                "the touch-down after the draw enters through RUNNING_START");

        boolean reachedLoop = false;
        for (int tick = 0; tick < 24; tick++) {
            controller.tick(pack, definition, 10, TICK, sprinting(false));
            LocomotionState state = controller.locomotionTimeline().state();
            if (state == LocomotionState.RUNNING) {
                reachedLoop = true;
            } else {
                assertTrue(!reachedLoop, "the loop is never left again once run_start has handed over (tick " + tick
                        + ": " + state + ")");
            }
        }
        assertTrue(reachedLoop, "run_start hands over to the continuous running animation");
        assertEquals(SPRINT_ROOT, y(controller), 1.0E-3, "and the run loop is what is left on screen");
    }

    // ---------------------------------------------------------------- helpers

    private WeaponViewController activated() {
        WeaponViewController controller = new WeaponViewController();
        controller.activate(OWNER, pack, definition, 10);
        return controller;
    }

    private double y(WeaponViewController controller) {
        WeaponPose pose = controller.poseFor(pack, definition, 10, 0.0F);
        assertNotNull(pose, "the controller must compose a pose");
        assertNotNull(pose.bone("base"), "the composed pose must own the root");
        return pose.bone("base").position().y();
    }

    private static MovementState sprinting(boolean airborne) {
        return MovementState.of(1.0, 0.0, true, airborne,
                new LocomotionIntent(true, true, true, false, false, false, false, true, 1.0),
                airborne ? 0.42 : 0.0);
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
                    "anim.test.draw": { "animation_length": 2.0,
                      "bones": { "base": { "position": [0, 1, 0] } } },
                    "anim.model.walk_forward": { "loop": true, "animation_length": 0.7917,
                      "bones": { "base": { "position": [0, 5, 0] } } },
                    "anim.model.run_start": { "animation_length": 0.5,
                      "bones": { "base": { "position": { "0.0": [0, 0, 0], "0.5": [0, 3, 0] } } } },
                    "anim.model.run": { "loop": true, "animation_length": 0.62,
                      "bones": { "base": { "position": [0, 3, 0] } } },
                    "anim.model.run_end": { "animation_length": 0.56,
                      "bones": { "base": { "position": [0, 3, 0] } } },
                    "anim.model.off_ground_sprinting": { "loop": true, "animation_length": 0.8,
                      "bones": { "base": { "position": [0, 7, 0] } } }
                  }
                }
                """;
    }

    private static WeaponDefinition definition() {
        return new WeaponDefinition(
                new ResourceId(NS, "test/weapon"), new ResourceId(NS, "test_weapon"), "testpack:test_weapon",
                "test_weapon", WeaponType.GUN,
                new ResourceId(NS, "test/weapon"), List.of(), 1.0, null, List.of(), 1, false,
                WeaponDefinition.DEFAULT_TIME_BETWEEN_BURSTS, 600, null, null, null, null,
                new WeaponDefinition.Aiming(true, false, false, 1.5, "linear", "smooth", 1.0, 1.0, null, null),
                List.of(), List.of(), null, Map.of(), Map.of(), null, null,
                List.of(new WeaponDefinition.AnimationSelection("anim.test.idle", 2.0, null)),
                List.of(), List.of(), List.of(), List.of(), List.of(), null, null, null);
    }
}
