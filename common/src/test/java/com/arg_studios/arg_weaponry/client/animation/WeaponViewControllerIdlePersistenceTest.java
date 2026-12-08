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
import com.arg_studios.arg_weaponry.weapon.animation.MovementState;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponAnimationCache;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;

/**
 * Idle must behave as a persistent underlying contribution across the whole animation system, not just while standing.
 *
 * <p>The idle clip owns {@code left_hand} and sways {@code base}; every movement clip and action clip here animates
 * {@code base} only (except {@code reload_hand}, which deliberately also animates {@code left_hand}). So the tests can
 * read, from the actually composed pose, whether idle still reaches the channel a higher layer does not touch, and whether
 * a layer that <em>does</em> touch a channel owns it.</p>
 */
class WeaponViewControllerIdlePersistenceTest {

    private static final String NAMESPACE = "testpack";
    private static final ResourceId DISPLAY = new ResourceId(NAMESPACE, "test/weapon");
    private static final WeaponViewController.Owner OWNER = new WeaponViewController.Owner(3, "testpack:test_weapon");
    private static final double TICK = 0.05;
    private static final double EPSILON = 1.0E-3;

    @TempDir
    Path root;

    private ContentPack pack;
    private WeaponDefinition definition;

    @BeforeEach
    void setUp() throws Exception {
        WeaponDisplayCache.instance().clear();
        WeaponAnimationCache.instance().clear();
        write("assets/" + NAMESPACE + "/display/test/weapon.json", """
                { "animations": "testpack:test/anim", "model": "testpack:test/model", "texture": "testpack:test/texture" }
                """);
        write("assets/" + NAMESPACE + "/animations/test/anim.animation.json", animations());
        pack = new ContentPack(NAMESPACE, ContentPackSource.BUNDLED,
                new PackMetadata(null, null, null, NAMESPACE, null, null), root, List.of(NAMESPACE));
        definition = definition();
    }

    @Test
    void idleReachesTheChannelMovementClipsDoNotAnimate() {
        MovementState[] states = {
                MovementState.of(1.0, 0.0, false, false),
                MovementState.of(0.0, 1.0, false, false),
                MovementState.of(1.0, 0.0, true, false),
                MovementState.of(0.0, 0.0, false, true),
                MovementState.of(0.0, 0.0, false, true, com.arg_studios.arg_weaponry.weapon.animation
                        .LocomotionIntent.NONE, -0.6),
                MovementState.of(0.0, 0.0, false, true).withFlying(true),
        };
        String[] names = {"walk forward", "strafe right", "sprint", "jump", "falling", "flying"};
        for (int i = 0; i < states.length; i++) {
            WeaponViewController controller = activated(10);
            for (int tick = 0; tick < 12; tick++) {
                step(controller, 10, states[i]);
            }
            assertEquals(-2.0, leftHandY(controller, 10), EPSILON,
                    names[i] + ": the movement clip only animates the root, so idle must keep left_hand");
        }
    }

    @Test
    void idleSurvivesAiming() {
        WeaponViewController controller = activated(10);
        for (int tick = 0; tick < 10; tick++) {
            step(controller, 10);
        }
        for (int tick = 0; tick < 10; tick++) {
            controller.tick(pack, definition, 10, TICK, MovementState.STILL, true);
            controller.poseFor(pack, definition, 10, 0.0F);
        }
        assertEquals(-2.0, leftHandY(controller, 10), EPSILON,
                "aiming does not remove idle from a channel it does not own");
    }

    @Test
    void idleReachesTheChannelActionsDoNotAnimate() {
        WeaponViewController reload = activated(10);
        settle(reload);
        assertTrue(reload.playReload(pack, definition, "anim.test.reload", 4.0));
        for (int tick = 0; tick < 8; tick++) {
            step(reload, 10);
        }
        assertEquals(-2.0, leftHandY(reload, 10), EPSILON,
                "a reload that does not animate left_hand keeps idle's value on it");

        WeaponViewController inspect = activated(10);
        settle(inspect);
        assertTrue(inspect.playInspect(pack, definition, "anim.test.inspect", 3.0));
        for (int tick = 0; tick < 8; tick++) {
            step(inspect, 10);
        }
        assertEquals(-2.0, leftHandY(inspect, 10), EPSILON,
                "an inspection that does not animate left_hand keeps idle's value on it");

        WeaponViewController equip = activated(10);
        settle(equip);
        assertTrue(equip.playEquip(pack, definition, "anim.test.equip", 1.0));
        for (int tick = 0; tick < 4; tick++) {
            step(equip, 10);
        }
        assertEquals(-2.0, leftHandY(equip, 10), EPSILON,
                "a draw that does not animate left_hand keeps idle's value on it");
    }

    @Test
    void anActionThatAnimatesAChannelOwnsIt() {
        WeaponViewController controller = activated(10);
        settle(controller);
        assertTrue(controller.playReload(pack, definition, "anim.test.reload_hand", 4.0));
        for (int tick = 0; tick < 12; tick++) {
            step(controller, 10);
        }
        assertEquals(-9.0, leftHandY(controller, 10), 0.2,
                "a reload that animates left_hand owns it - idle is not added on top and does not win");
    }

    @Test
    void idleKeepsAdvancingDuringAHeldClipTail() {
        WeaponViewController controller = activated(10);
        for (int tick = 0; tick < 10; tick++) {
            step(controller, 10);
        }
        // The clip is 4 s long but the reload is only 1 s, so it finishes at 1 s and holds its last frame for the rest.
        assertTrue(controller.playReload(pack, definition, "anim.test.reload", 1.0));
        for (int tick = 0; tick < 25; tick++) {
            step(controller, 10);
        }
        assertTrue(controller.isReloadPlaying(), "the reload still owns playback while it holds its last frame");

        double early = rootY(controller, 10);
        for (int tick = 0; tick < 6; tick++) {
            step(controller, 10);
        }
        double later = rootY(controller, 10);
        assertTrue(Math.abs(later - early) > 0.02,
                "the idle sway keeps advancing during a held clip tail instead of freezing with it ("
                        + early + " -> " + later + ")");
    }

    // ---------------------------------------------------------------- helpers

    private void settle(WeaponViewController controller) {
        for (int tick = 0; tick < 10; tick++) {
            step(controller, 10);
        }
    }

    private WeaponPose step(WeaponViewController controller, int ammoCount) {
        controller.tick(pack, definition, ammoCount, TICK);
        return controller.poseFor(pack, definition, ammoCount, 0.0F);
    }

    private WeaponPose step(WeaponViewController controller, int ammoCount, MovementState state) {
        controller.tick(pack, definition, ammoCount, TICK, state);
        return controller.poseFor(pack, definition, ammoCount, 0.0F);
    }

    private WeaponViewController activated(int ammoCount) {
        WeaponViewController controller = new WeaponViewController();
        controller.activate(OWNER, pack, definition, ammoCount);
        return controller;
    }

    private double leftHandY(WeaponViewController controller, int ammoCount) {
        WeaponPose pose = controller.poseFor(pack, definition, ammoCount, 0.0F);
        assertNotNull(pose);
        assertNotNull(pose.bone("left_hand"), "the composed pose must still carry the idle-owned hand bone");
        return pose.bone("left_hand").position().y();
    }

    private double rootY(WeaponViewController controller, int ammoCount) {
        WeaponPose pose = controller.poseFor(pack, definition, ammoCount, 0.0F);
        return pose == null || pose.bone("base") == null ? Double.NaN : pose.bone("base").position().y();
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
                      "bones": { "base": { "position": { "0.0": [0, 0, 0], "1.0": [0, 0.4, 0], "2.0": [0, 0, 0] } },
                                 "left_hand": { "position": [1, -2, 0] } } },
                    "anim.test.idle_empty": { "loop": true, "animation_length": 2.0,
                      "bones": { "base": { "position": { "0.0": [0, 0, 0], "1.0": [0, -0.4, 0], "2.0": [0, 0, 0] } },
                                 "left_hand": { "position": [1, -2, 0] } } },
                    "anim.test.reload": { "animation_length": 4.0,
                      "bones": { "base": { "position": [0, 1, 0] } } },
                    "anim.test.reload_hand": { "animation_length": 4.0,
                      "bones": { "base": { "position": [0, 1, 0] },
                                 "left_hand": { "position": [9, -9, 0] } } },
                    "anim.test.inspect": { "animation_length": 3.0,
                      "bones": { "base": { "position": [0, 2, 0] } } },
                    "anim.test.equip": { "animation_length": 1.0,
                      "bones": { "base": { "position": [0, 3, 0] } } },
                    "anim.model.walk_forward": { "loop": true, "animation_length": 1.0,
                      "bones": { "base": { "position": [0, 5, 0] } } },
                    "anim.model.run_start": { "animation_length": 0.2,
                      "bones": { "base": { "position": [0, 5, 0] } } },
                    "anim.model.run": { "loop": true, "animation_length": 1.0,
                      "bones": { "base": { "position": [0, 5, 0] } } },
                    "anim.model.run_end": { "animation_length": 0.2,
                      "bones": { "base": { "position": [0, 5, 0] } } },
                    "anim.model.jump_loop": { "loop": true, "animation_length": 1.0,
                      "bones": { "base": { "position": [0, 50, 0] } } },
                    "anim.model.off_ground": { "loop": true, "animation_length": 1.0,
                      "bones": { "base": { "position": [0, 50, 0] } } }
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
                new WeaponDefinition.Aiming(true, false, false, 1.5, "linear", "smooth", 1.0, 1.0, null, null),
                List.of(),
                List.of(),
                null,
                Map.of(),
                Map.of(),
                null,
                null,
                List.of(new WeaponDefinition.AnimationSelection("anim.test.idle_empty", 2.0, "ammoCount == 0"),
                        new WeaponDefinition.AnimationSelection("anim.test.idle", 2.0, null)),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                null,
                null,
                null);
    }
}
