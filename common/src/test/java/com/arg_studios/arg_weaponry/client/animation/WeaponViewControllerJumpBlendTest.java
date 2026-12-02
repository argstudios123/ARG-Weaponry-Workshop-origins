package com.arg_studios.arg_weaponry.client.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import com.arg_studios.arg_weaponry.weapon.animation.MovementState;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponAnimationCache;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;

/**
 * Jumping during a reload or an inspection, and the actual {@code walk_aiming} clip: what the renderer composes.
 *
 * <h2>The twitch these tests pin</h2>
 * <p>With {@code RELOADING_WITH_JUMPING} / {@code INSPECT_WITH_JUMPING} off, the airborne overlay is suppressed while the
 * player is in the air - but on touch-down the landing reaction used to start from the authored airborne hold (the shipped
 * landing clips open on the jump's height) and its release settled onto the weapon's <em>action</em> pose. The action
 * composition is additive, so the weapon dove into the landing dip and then overshot by the action's own root before
 * settling - the reported random twitching. The reaction is now skipped when the airborne overlay was suppressed: there was
 * no airborne pose on screen to continue. The pack here authors the whole jump ladder ({@code jump_start},
 * {@code jump_loop}, {@code land}) so the old path is reproducible: the jumped action must be **exactly** its own value on
 * every frame, take-off, airborne, landing and settle included.</p>
 *
 * <p>The same pack proves that a reload still blends with the actual {@code walk_aiming} clip (9.0, not the 5.0 walk) while
 * the player moves and aims.</p>
 */
class WeaponViewControllerJumpBlendTest {

    private static final String NAMESPACE = "testpack";
    private static final ResourceId DISPLAY = new ResourceId(NAMESPACE, "test/weapon");
    private static final WeaponViewController.Owner OWNER = new WeaponViewController.Owner(3, "testpack:test_weapon");
    private static final double TICK = 0.05;
    private static final double EPSILON = 1.0E-6;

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
    void aReloadIsNeverTouchedByAJumpWhenReloadingWithJumpingIsOff() {
        WeaponViewController controller = activated();
        for (int tick = 0; tick < 10; tick++) {
            controller.tick(pack, definition, 10, TICK);
        }
        assertTrue(controller.playReload(pack, definition, "anim.test.reload", 4.0));

        assertEveryFrame(controller, "reload before the jump", 1.0);
        for (int tick = 0; tick < 3; tick++) {
            controller.tick(pack, definition, 10, TICK, airborne(0.42));
            assertEveryFrame(controller, "reload, take-off", 1.0);
        }
        for (int tick = 0; tick < 5; tick++) {
            controller.tick(pack, definition, 10, TICK, airborne(0.0));
            assertEveryFrame(controller, "reload, airborne", 1.0);
        }
        for (int tick = 0; tick < 24; tick++) {
            controller.tick(pack, definition, 10, TICK);
            assertEveryFrame(controller, "reload, landing", 1.0);
        }
    }

    @Test
    void anInspectionIsNeverTouchedByAJumpWhenInspectWithJumpingIsOff() {
        WeaponViewController controller = activated();
        for (int tick = 0; tick < 10; tick++) {
            controller.tick(pack, definition, 10, TICK);
        }
        assertTrue(controller.playInspect(pack, definition, "anim.test.inspect", 4.0));

        for (int tick = 0; tick < 3; tick++) {
            controller.tick(pack, definition, 10, TICK, airborne(0.42));
            assertEveryFrame(controller, "inspection, take-off", 2.0);
        }
        for (int tick = 0; tick < 5; tick++) {
            controller.tick(pack, definition, 10, TICK, airborne(0.0));
            assertEveryFrame(controller, "inspection, airborne", 2.0);
        }
        for (int tick = 0; tick < 24; tick++) {
            controller.tick(pack, definition, 10, TICK);
            assertEveryFrame(controller, "inspection, landing", 2.0);
        }
    }

    @Test
    void aReloadBlendsWithTheActualWalkAimingClip() {
        WeaponViewController controller = activated();
        MovementState aimingWalk = new MovementState(1.0, 0.0, false);
        for (int tick = 0; tick < 20; tick++) {
            controller.tick(pack, definition, 10, TICK, aimingWalk, true);
        }
        // The aim-walk clip is 9.0, the directional walk is 5.0: the value proves which clip is blended.
        assertEquals(9.0, rootY(controller), 1.0E-4, "the walk_aiming clip owns the pose before the reload");

        assertTrue(controller.playReload(pack, definition, "anim.test.reload", 4.0, 0.15));
        for (int tick = 0; tick < 6; tick++) {
            controller.tick(pack, definition, 10, TICK, aimingWalk, true);
        }
        assertEquals(10.0, rootY(controller), 1.0E-4,
                "RELOADING_WITH_WALK_AIMING keeps the walk_aiming clip blended under the reload (1.0 + 9.0)");
    }

    @Test
    void aReloadAndAnInspectionIgnoreAnActiveSprint() {
        MovementState sprinting = new MovementState(1.0, 0.0, true);

        WeaponViewController reloading = activated();
        for (int tick = 0; tick < 20; tick++) {
            reloading.tick(pack, definition, 10, TICK, sprinting);
        }
        assertEquals(3.0, rootY(reloading), 1.0E-4, "the sprint loop clip owns the pose (run_start/run = 3.0)");
        assertTrue(reloading.playReload(pack, definition, "anim.test.reload", 4.0, 0.15));
        for (int tick = 0; tick < 8; tick++) {
            reloading.tick(pack, definition, 10, TICK, sprinting);
            assertEveryFrame(reloading, "reload while sprinting", 1.0);
        }

        WeaponViewController inspecting = activated();
        for (int tick = 0; tick < 20; tick++) {
            inspecting.tick(pack, definition, 10, TICK, sprinting);
        }
        assertTrue(inspecting.playInspect(pack, definition, "anim.test.inspect", 4.0));
        for (int tick = 0; tick < 8; tick++) {
            inspecting.tick(pack, definition, 10, TICK, sprinting);
            assertEveryFrame(inspecting, "inspection while sprinting", 2.0);
        }
    }

    @Test
    void aReloadStartedInMidAirNeverBlendsTheJumpPose() {
        WeaponViewController controller = activated();
        for (int tick = 0; tick < 4; tick++) {
            controller.tick(pack, definition, 10, TICK, airborne(0.42));
        }
        assertTrue(controller.playReload(pack, definition, "anim.test.reload", 4.0, 0.15));
        for (int tick = 0; tick < 4; tick++) {
            controller.tick(pack, definition, 10, TICK, airborne(0.0));
            assertEveryFrame(controller, "reload started in mid-air", 1.0);
        }
        for (int tick = 0; tick < 24; tick++) {
            controller.tick(pack, definition, 10, TICK);
            assertEveryFrame(controller, "reload started in mid-air, landing", 1.0);
        }
    }

    @Test
    void aRunSequenceWithoutTheSprintingFlagIsStillASprint() {
        // The sprint <em>intent</em> is what drives run_start/run, and vanilla's isSprinting() is false in several of the
        // situations in which those clips still play (low hunger, a held sprint key, the stabiliser's grace). The permission
        // keys on the clip that is playing, so the reload must still be left alone.
        MovementState runIntent = MovementState.of(1.0, 0.0, false, false,
                new LocomotionIntent(true, true, true, false, false, false, false, true, 1.0));

        WeaponViewController controller = activated();
        for (int tick = 0; tick < 20; tick++) {
            controller.tick(pack, definition, 10, TICK, runIntent);
        }
        assertEquals(3.0, rootY(controller), 1.0E-4,
                "the sprint sequence (run_start/run) is playing even though isSprinting() is false");

        assertTrue(controller.playReload(pack, definition, "anim.test.reload", 4.0, 0.15));
        for (int tick = 0; tick < 8; tick++) {
            controller.tick(pack, definition, 10, TICK, runIntent);
            assertEveryFrame(controller, "reload while the run clips play", 1.0);
        }
    }

    @Test
    void aReloadStartedWhileWalkingIsNeverDippedByAJumpEither() {
        WeaponViewController controller = activated();
        MovementState walking = new MovementState(1.0, 0.0, false);
        for (int tick = 0; tick < 20; tick++) {
            controller.tick(pack, definition, 10, TICK, walking);
        }
        assertTrue(controller.playReload(pack, definition, "anim.test.reload", 4.0, 0.15));
        for (int tick = 0; tick < 4; tick++) {
            controller.tick(pack, definition, 10, TICK, walking);
        }
        assertEquals(6.0, rootY(controller), 1.0E-4, "the reload plus the walk clip owns the pose (1.0 + 5.0)");

        for (int tick = 0; tick < 3; tick++) {
            controller.tick(pack, definition, 10, TICK, airborne(0.42));
            assertEveryFrame(controller, "walk, take-off", 1.0);
        }
        for (int tick = 0; tick < 5; tick++) {
            controller.tick(pack, definition, 10, TICK, airborne(0.0));
            assertEveryFrame(controller, "walk, airborne", 1.0);
        }
        // The walk may fade back in, but the landing reaction must never dip the weapon below the action pose or lift it
        // above the action pose plus the walk.
        for (int tick = 0; tick < 24; tick++) {
            controller.tick(pack, definition, 10, TICK, walking);
            double y = rootY(controller);
            assertTrue(y >= 1.0 - EPSILON && y <= 6.0 + EPSILON,
                    "walking landing tick " + tick + ": the pose stays between the reload and the reload plus the walk ("
                            + y + ")");
        }
        assertEquals(6.0, rootY(controller), 1.0E-3, "and the walk is back");
    }

    /** Asserts the pose at four sub-tick frames of the current tick, so an intra-tick ramp is caught too. */
    private void assertEveryFrame(WeaponViewController controller, String phase, double expected) {
        for (float frame : new float[]{0.0F, 0.25F, 0.5F, 0.75F}) {
            WeaponPose pose = controller.poseFor(pack, definition, 10, frame);
            double y = pose == null || pose.bone("base") == null ? Double.NaN : pose.bone("base").position().y();
            assertEquals(expected, y, EPSILON, phase + " at partial tick " + frame);
        }
    }

    private double rootY(WeaponViewController controller) {
        WeaponPose pose = controller.poseFor(pack, definition, 10, 0.0F);
        return pose == null || pose.bone("base") == null ? Double.NaN : pose.bone("base").position().y();
    }

    private static MovementState airborne(double verticalVelocity) {
        return MovementState.of(0.0, 0.0, false, true, LocomotionIntent.NONE, verticalVelocity);
    }

    private WeaponViewController activated() {
        WeaponViewController controller = new WeaponViewController();
        controller.activate(OWNER, pack, definition, 10);
        return controller;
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
                    "anim.test.reload": { "animation_length": 4.0,
                      "bones": { "base": { "position": [0, 1, 0] } } },
                    "anim.test.inspect": { "animation_length": 4.0,
                      "bones": { "base": { "position": [0, 2, 0] } } },
                    "anim.model.walk_forward": { "loop": true, "animation_length": 0.7917,
                      "bones": { "base": { "position": [0, 5, 0] } } },
                    "anim.model.walk_aiming": { "loop": true, "animation_length": 0.7917,
                      "bones": { "base": { "position": [0, 9, 0] } } },
                    "anim.model.run_start": { "animation_length": 0.5,
                      "bones": { "base": { "position": [0, 3, 0] } } },
                    "anim.model.run": { "loop": true, "animation_length": 0.62,
                      "bones": { "base": { "position": [0, 3, 0] } } },
                    "anim.model.run_end": { "animation_length": 0.56,
                      "bones": { "base": { "position": [0, 3, 0] } } },
                    "anim.model.off_ground": { "animation_length": 0.3333,
                      "bones": { "base": { "position": [0, 6, 0] } } },
                    "anim.model.jump_start": { "animation_length": 0.4167,
                      "bones": { "base": { "position": { "0.0": [0, 0, 0], "0.4167": [0, 2, 0] } } } },
                    "anim.model.jump_loop": { "loop": true, "animation_length": 0.4167,
                      "bones": { "base": { "position": [0, 2, 0] } } },
                    "anim.model.land": { "loop": true, "animation_length": 0.6333,
                      "bones": { "base": { "position": { "0.0": [0, 2, 0], "0.15": [0, -1.7, 0],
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
                List.of(),
                List.of(),
                List.of(),
                null,
                null,
                null);
    }
}
