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
import com.arg_studios.arg_weaponry.weapon.animation.AnimationBlendSettings;
import com.arg_studios.arg_weaponry.weapon.animation.MovementLayer;
import com.arg_studios.arg_weaponry.weapon.animation.MovementState;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponAnimationCache;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;

/**
 * Issue 3, at the animation controller: an item change cancels the inspection or the reload <em>on that transition</em>.
 *
 * <p>Pressing Q, selecting another hotbar slot or switching to another weapon replaces the held item. The old weapon's
 * animation must end with that change - not later, and never by being drawn over the new item - so the controller exposes a
 * cancellation that releases the clip through the same hand-back a natural completion uses and leaves nothing armed for the
 * next owner.</p>
 *
 * <p>The clips are authored as ramps so "is the old clip still playing" is measurable: the inspection climbs from {@code 4}
 * to {@code 8} and the reload from {@code 1} to {@code 2} over their four seconds, while the idle base is {@code 0}, the
 * directional walk is {@code 5} and the run is {@code 3}. A cancelled clip therefore cannot keep climbing, and a replayed
 * final frame would show up as the ramp's endpoint.</p>
 */
class WeaponViewControllerCancelActionTest {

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
        write("assets/" + NAMESPACE + "/animations/test/anim.animation.json", animations());
        pack = new ContentPack(NAMESPACE, ContentPackSource.BUNDLED,
                new PackMetadata(null, null, null, NAMESPACE, null, null), root, List.of(NAMESPACE));
        definition = definition();
    }

    @Test
    void cancellingAnInspectionReleasesItOnTheSameCall() {
        WeaponViewController controller = activated();
        for (int tick = 0; tick < 20; tick++) {
            controller.tick(pack, definition, 10, TICK, sprinting());
        }
        assertTrue(controller.playInspect(pack, definition, "anim.test.inspect", 4.0));
        for (int tick = 0; tick < 10; tick++) {
            controller.tick(pack, definition, 10, TICK, sprinting());
        }
        assertTrue(controller.isInspectPlaying(), "the inspection is running");
        double atCancel = rootY(controller);

        assertTrue(controller.cancelAction(pack, definition), "the cancellation reports that it ended an inspection");
        assertFalse(controller.isInspectPlaying(), "and the flag is cleared on the same call, not on the next tick");

        // The cancelled clip is not advanced, restarted or replayed: the ramp never climbs again and the endpoint of the
        // authored clip (8 plus the 5 of the walk) is never shown.
        double previous = atCancel;
        for (int tick = 0; tick < 8; tick++) {
            controller.tick(pack, definition, 10, TICK, sprinting());
            double value = firstFrame(controller);
            assertTrue(value <= previous + 1.0E-4,
                    "a cancelled inspection must not keep playing (tick " + tick + ": " + previous + " -> " + value + ")");
            assertTrue(value < 13.0 - 1.0E-4,
                    "and its final frame is never replayed (tick " + tick + ": " + value + ")");
            previous = value;
        }
        assertEquals(SPRINT_ROOT, rootY(controller), 1.0E-3,
                "the pose belongs to the sprint the player is still holding, not to the cancelled inspection");
    }

    @Test
    void cancellingAReloadReleasesItOnTheSameCall() {
        WeaponViewController controller = activated();
        for (int tick = 0; tick < 20; tick++) {
            controller.tick(pack, definition, 10, TICK, sprinting());
        }
        assertTrue(controller.playReload(pack, definition, "anim.test.reload", 4.0, 0.15));
        for (int tick = 0; tick < 10; tick++) {
            controller.tick(pack, definition, 10, TICK, sprinting());
        }
        assertTrue(controller.isReloadPlaying());
        double reloadValue = rootY(controller);
        assertTrue(reloadValue >= 1.0 && reloadValue < 1.5,
                "RELOADING_WITH_SPRINTING is off, so the reload owns the pose (" + reloadValue + ")");

        assertTrue(controller.cancelAction(pack, definition), "the cancellation reports that it ended a reload");
        assertFalse(controller.isReloadPlaying(), "and the flag is cleared on the same call");

        for (int tick = 0; tick < 8; tick++) {
            controller.tick(pack, definition, 10, TICK, sprinting());
        }
        assertEquals(SPRINT_ROOT, rootY(controller), 1.0E-3,
                "the reload is gone and the sprint owns the pose again - no reload pose lingers");
    }

    @Test
    void cancellingNothingChangesNothing() {
        WeaponViewController controller = activated();
        for (int tick = 0; tick < 20; tick++) {
            controller.tick(pack, definition, 10, TICK, sprinting());
        }
        assertFalse(controller.cancelAction(pack, definition),
                "a weapon with nothing inspecting or reloading has nothing to cancel");
        assertEquals(SPRINT_ROOT, rootY(controller), 1.0E-3, "and the run is untouched");
    }

    @Test
    void anActionCompletionArrivingAfterTheCancellationChangesNothing() {
        WeaponViewController controller = activated();
        for (int tick = 0; tick < 20; tick++) {
            controller.tick(pack, definition, 10, TICK, sprinting());
        }
        assertTrue(controller.playInspect(pack, definition, "anim.test.inspect", 4.0));
        for (int tick = 0; tick < 6; tick++) {
            controller.tick(pack, definition, 10, TICK, sprinting());
        }
        assertTrue(controller.cancelAction(pack, definition));
        for (int tick = 0; tick < 6; tick++) {
            controller.tick(pack, definition, 10, TICK, sprinting());
        }
        double settled = rootY(controller);

        // A late payload for the old weapon - its session ended, its clip completed - must not restart, resume or re-blend
        // anything on the controller that now draws the player's new item.
        controller.finishInspect(pack, definition);
        controller.finishReload(pack, definition);
        assertFalse(controller.isInspectPlaying(), "a late inspection completion cannot resurrect the cancelled clip");
        assertFalse(controller.isReloadPlaying(), "and neither can a late reload completion");
        controller.tick(pack, definition, 10, TICK, sprinting());
        assertEquals(settled, rootY(controller), 1.0E-4, "the pose is unchanged");
    }

    // ---------------------------------------------------------------- helpers

    private WeaponViewController activated() {
        WeaponViewController controller = new WeaponViewController();
        controller.activate(OWNER, pack, definition, 10);
        return controller;
    }

    private double firstFrame(WeaponViewController controller) {
        return rootY(controller.poseFor(pack, definition, 10, 0.0F));
    }

    private double rootY(WeaponViewController controller) {
        return rootY(controller.poseFor(pack, definition, 10, 0.0F));
    }

    private static double rootY(WeaponPose pose) {
        assertNotNull(pose, "the controller must compose a pose");
        assertNotNull(pose.bone("base"), "the composed pose must own the root");
        return pose.bone("base").position().y();
    }

    private static MovementState sprinting() {
        return MovementState.of(1.0, 0.0, true, false,
                new LocomotionIntent(true, true, true, false, false, false, false, true, 1.5), 0.0);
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
                      "bones": { "base": { "position": { "0.0": [0, 4, 0], "4.0": [0, 8, 0] } } } },
                    "anim.test.reload": { "animation_length": 4.0,
                      "bones": { "base": { "position": { "0.0": [0, 1, 0], "4.0": [0, 2, 0] } } } },
                    "anim.model.walk_forward": { "loop": true, "animation_length": 0.7917,
                      "bones": { "base": { "position": [0, 5, 0] } } },
                    "anim.model.run_start": { "animation_length": 0.5,
                      "bones": { "base": { "position": [0, 3, 0] } } },
                    "anim.model.run": { "loop": true, "animation_length": 0.62,
                      "bones": { "base": { "position": [0, 3, 0] } } },
                    "anim.model.run_hold": { "loop": true, "animation_length": 0.62,
                      "bones": { "base": { "position": [0, 3, 0] } } },
                    "anim.model.run_end": { "animation_length": 0.56,
                      "bones": { "base": { "position": [0, 3, 0] } } }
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
