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
 * Issue 1 at the animation controller: an inspection that completes while the player is sprinting releases the pose
 * continuously.
 *
 * <p>The controller's injected movement overlay and its own base cross-fade meet at the release, and both used to step. The
 * base fade was created and then advanced by the same tick, so its very first rendered frame was already a quarter of the way
 * into the blend and the inspect pose the player was looking at was never drawn (see {@code beginBlend}). This test samples
 * every frame of the release, so it fails on either a step at the start or a bounce afterwards.</p>
 *
 * <p>The clips are authored so the root {@code y} names what is drawn: idle {@code 0}, the walk under the inspection
 * {@code 5}, the inspect clip {@code 4}, the run {@code 3} and {@code run_start} a {@code 0 -> 3} ramp.</p>
 */
class WeaponViewControllerInspectReleaseTest {

    private static final String NS = "testpack";
    private static final WeaponViewController.Owner OWNER = new WeaponViewController.Owner(3, "testpack:test_weapon");
    private static final double TICK = 0.05;

    /**
     * The root a steady sprint renders: the authored run loop mixed with the directional walk, because
     * {@code WALKING_WITH_SPRINTING} lets the walk contribute to the sprint pose.
     */
    private static final double SPRINT_ROOT = AnimationBlendSettings.WALKING_WITH_SPRINTING
            ? 3.0 + (5.0 - 3.0) * MovementLayer.RUN_STATE_WALK_SHARE : 3.0;

    /** Frames sampled per client tick, so a step between two frames is visible at 100 FPS. */
    private static final int FRAMES = 4;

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
    void anInspectionCompletingWhileSprintingStartsFromThePoseThatWasOnScreen() {
        WeaponViewController controller = activated();
        for (int tick = 0; tick < 20; tick++) {
            controller.tick(pack, definition, 10, TICK, sprinting());
        }
        assertTrue(controller.playInspect(pack, definition, "anim.test.inspect", 0.6));
        while (controller.isInspectPlaying()) {
            controller.tick(pack, definition, 10, TICK, sprinting());
            // The client renders a frame every tick; the release blend's source is the pose that frame drew.
            y(controller, 0.999F);
        }
        assertEquals(9.0, y(controller, 0.0F), 1.0E-3,
                "the first frame of the release is the inspect pose that was on screen (4 + 5)");
    }

    @Test
    void anInspectionCompletingWhileSprintingReprimesTheRunThroughRunningStart() {
        WeaponViewController controller = activated();
        for (int tick = 0; tick < 20; tick++) {
            controller.tick(pack, definition, 10, TICK, sprinting());
        }
        assertTrue(controller.playInspect(pack, definition, "anim.test.inspect", 0.6));
        while (controller.isInspectPlaying()) {
            controller.tick(pack, definition, 10, TICK, sprinting());
            y(controller, 0.999F);
        }

        double previous = y(controller, 0.999F);
        boolean reprimed = false;
        for (int tick = 0; tick < 24; tick++) {
            controller.tick(pack, definition, 10, TICK, sprinting());
            assertFalse(controller.isInspectPlaying());
            LocomotionState state = controller.locomotionTimeline().state();
            if (state == LocomotionState.PREPARE_RUNNING) {
                reprimed = true;
            } else if (reprimed) {
                // run_start is entered exactly once for this release: it either finishes into the run loop or is still
                // playing. It is never restarted, and the loop is never resumed without it.
                assertTrue(state == LocomotionState.RUNNING,
                        "run_start is entered once and hands over to the run loop (tick " + tick + ": " + state + ")");
            }
            for (int frame = 0; frame <= FRAMES; frame++) {
                float partial = frame == FRAMES ? 0.999F : frame / (float) FRAMES;
                double value = y(controller, partial);
                // The release covers ~6 units (inspect pose 4 + walk 5 -> running start / loop) over the two faded clocks -
                // the inspect's own 0.16 s hand-back and the movement layer's 0.10 s walk-to-run_start cross-fade - so at
                // four frames per tick the steepest frame is ~1.2 units. A cut would move all six in a single frame.
                assertTrue(Math.abs(value - previous) <= 2.0,
                        "every frame of the hand-over is continuous (tick " + tick + ", frame " + frame + ": "
                                + previous + " -> " + value + ")");
                previous = value;
            }
        }
        assertTrue(reprimed, "the held sprint is re-primed through RUNNING_START (run_start)");
        assertEquals(LocomotionState.RUNNING, controller.locomotionTimeline().state(),
                "and the loop owns the state afterwards");
        assertEquals(SPRINT_ROOT, y(controller, 0.0F), 1.0E-3, "the pose settles on the run loop");
    }

    @Test
    void anInterruptedInspectionWhileSprintingStillReprimesThroughRunningStart() {
        WeaponViewController controller = activated();
        for (int tick = 0; tick < 20; tick++) {
            controller.tick(pack, definition, 10, TICK, sprinting());
        }
        assertTrue(controller.playInspect(pack, definition, "anim.test.inspect", 4.0));
        for (int tick = 0; tick < 6; tick++) {
            controller.tick(pack, definition, 10, TICK, sprinting());
        }
        assertEquals(LocomotionState.RUNNING, controller.locomotionTimeline().state(),
                "the inspection holds the sprint branch");

        // The server cancels the inspection (a shot, another action, an item change): the same release the natural
        // completion uses has to run, so the sprint still comes back through run_start.
        controller.finishInspect(pack, definition);
        assertFalse(controller.isInspectPlaying());

        boolean reprimed = false;
        for (int tick = 0; tick < 16; tick++) {
            controller.tick(pack, definition, 10, TICK, sprinting());
            if (controller.locomotionTimeline().state() == LocomotionState.PREPARE_RUNNING) {
                reprimed = true;
                break;
            }
        }
        assertTrue(reprimed, "an interrupted inspection re-primes the held sprint through run_start as well");
    }

    // ---------------------------------------------------------------- helpers

    private WeaponViewController activated() {
        WeaponViewController controller = new WeaponViewController();
        controller.activate(OWNER, pack, definition, 10);
        return controller;
    }

    private double y(WeaponViewController controller, float partialTick) {
        WeaponPose pose = controller.poseFor(pack, definition, 10, partialTick);
        assertNotNull(pose, "the controller must compose a pose");
        assertNotNull(pose.bone("base"), "the composed pose must own the root");
        return pose.bone("base").position().y();
    }

    private static MovementState sprinting() {
        return MovementState.of(1.0, 0.0, true, false,
                new LocomotionIntent(true, true, true, false, false, false, false, true, 1.0), 0.0);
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
                    "anim.model.walk_forward": { "loop": true, "animation_length": 0.7917,
                      "bones": { "base": { "position": [0, 5, 0] } } },
                    "anim.model.run_start": { "animation_length": 0.5,
                      "bones": { "base": { "position": { "0.0": [0, 0, 0], "0.5": [0, 3, 0] } } } },
                    "anim.model.run": { "loop": true, "animation_length": 0.62,
                      "bones": { "base": { "position": [0, 3, 0] } } },
                    "anim.model.run_end": { "animation_length": 0.56,
                      "bones": { "base": { "position": [0, 3, 0] } } }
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
                List.of(), List.of(),
                List.of(new WeaponDefinition.AnimationSelection("anim.test.inspect", 4.0, null)),
                List.of(), List.of(), null, null, null);
    }
}
