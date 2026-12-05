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
import com.arg_studios.arg_weaponry.weapon.animation.AnimationBlendSettings;
import com.arg_studios.arg_weaponry.weapon.animation.MovementLayer;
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

    /**
     * The root a steady sprint renders: the authored run loop mixed with the directional walk, because
     * {@code WALKING_WITH_SPRINTING} lets the walk contribute to the sprint pose.
     */
    private static final double SPRINT_ROOT = AnimationBlendSettings.WALKING_WITH_SPRINTING
            ? 3.0 + (5.0 - 3.0) * MovementLayer.RUN_STATE_WALK_SHARE : 3.0;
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
    void aReloadBlendsWithAJumpWithoutExcessElevation() {
        WeaponViewController controller = activated();
        for (int tick = 0; tick < 10; tick++) {
            controller.tick(pack, definition, 10, TICK);
        }
        assertTrue(controller.playReload(pack, definition, "anim.test.reload", 4.0));
        assertEquals(1.0, rootY(controller), 1.0E-4, "the reload holds its pose");

        // RELOADING_WITH_JUMPING = true: the jump blends with the reload, but the reload's own root must not be applied a
        // second time (the excessive elevation). While rising, the composed root stays within one jump amplitude of reload.
        double maxSeen = 0.0;
        for (int tick = 0; tick < 3; tick++) {
            controller.tick(pack, definition, 10, TICK, airborne(0.42));
            maxSeen = Math.max(maxSeen, rootY(controller));
        }
        assertTrue(maxSeen <= 1.0 + 2.0 + 0.5,
                "the take-off blends over the reload without doubling its root (max " + maxSeen + ")");

        // The apex settles back onto the reload pose - a doubled root would hold it near 2.0.
        for (int tick = 0; tick < 5; tick++) {
            controller.tick(pack, definition, 10, TICK, airborne(0.0));
        }
        assertEquals(1.0, rootY(controller), 0.15, "the apex settles onto the reload pose, not twice it");

        // Landing returns to the reload pose smoothly (the landing reaction dips, but settles back).
        for (int tick = 0; tick < 30; tick++) {
            controller.tick(pack, definition, 10, TICK);
        }
        assertEquals(1.0, rootY(controller), 1.0E-2, "the reload pose is restored after landing");
    }

    @Test
    void anInspectionInTheAirKeepsItsOwnPoseAndReturnsToTheGait() {
        // INSPECT_WITH_JUMPING is off in the shipped settings, so the airborne pose must not be composed over the clip: the
        // inspection owns the weapon for its whole duration, the jump neither restarts it nor lifts or drops it, and the
        // landing hands the walk back. (The inspect *action* itself is never interrupted by a locomotion change.)
        WeaponViewController controller = activated();
        for (int tick = 0; tick < 10; tick++) {
            controller.tick(pack, definition, 10, TICK);
        }
        assertTrue(controller.playInspect(pack, definition, "anim.test.inspect", 4.0));
        for (int tick = 0; tick < 4; tick++) {
            controller.tick(pack, definition, 10, TICK);
        }
        assertEveryFrame(controller, "the inspection owns the pose on the ground", 2.0);

        for (int tick = 0; tick < 3; tick++) {
            controller.tick(pack, definition, 10, TICK, airborne(0.42));
            assertTrue(controller.isInspectPlaying(), "the jump keeps the inspection");
            assertEveryFrame(controller, "take-off with INSPECT_WITH_JUMPING off", 2.0);
        }
        for (int tick = 0; tick < 5; tick++) {
            controller.tick(pack, definition, 10, TICK, airborne(0.0));
            assertTrue(controller.isInspectPlaying(), "the inspection is still playing in the air");
            assertEveryFrame(controller, "airborne with INSPECT_WITH_JUMPING off", 2.0);
        }
        for (int tick = 0; tick < 24; tick++) {
            controller.tick(pack, definition, 10, TICK);
            assertTrue(controller.isInspectPlaying(), "and the landing returns without restarting the clip");
            assertEveryFrame(controller, "after the landing", 2.0);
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
        assertEquals(SPRINT_ROOT, rootY(reloading), 1.0E-4, "the sprint loop clip owns the pose (run_start/run = 3.0)");
        assertTrue(reloading.playReload(pack, definition, "anim.test.reload", 4.0, 0.15));
        // RELOADING_WITH_SPRINTING = false: the run is never composed under the reload. The entry still starts from the pose
        // that is on screen - the sprint - because that is the only way the weapon can move into the reload instead of
        // jumping onto it; the run's share of that pose falls to zero within the authored transition and the overlay gate
        // keeps it out for the rest of the clip.
        assertEquals(SPRINT_ROOT, rootY(reloading), 1.0E-4,
                "a reload started mid-sprint starts on the pose that is on screen - no snap");
        double reloadEntry = SPRINT_ROOT;
        for (int tick = 0; tick < 3; tick++) {
            reloading.tick(pack, definition, 10, TICK, sprinting);
            double y = rootY(reloading);
            assertTrue(y <= reloadEntry + 1.0E-4 && y >= 1.0 - 1.0E-4,
                    "the reload entry eases from the sprint pose down onto the reload pose (tick " + tick + ": " + y + ")");
            reloadEntry = y;
        }
        for (int tick = 0; tick < 8; tick++) {
            reloading.tick(pack, definition, 10, TICK, sprinting);
            assertEveryFrame(reloading, "reload while sprinting", 1.0);
        }

        WeaponViewController inspecting = activated();
        for (int tick = 0; tick < 20; tick++) {
            inspecting.tick(pack, definition, 10, TICK, sprinting);
        }
        // The weapon is being drawn, so there is a displayed pose for the entry to fade from.
        assertEquals(SPRINT_ROOT, rootY(inspecting), 1.0E-4, "the sprint loop owns the pose");
        assertTrue(inspecting.playInspect(pack, definition, "anim.test.inspect", 4.0));
        // The inspection starts on the acceptance tick - no waiting for the run sequence to finish - and the sprint keeps
        // going without cancelling it.
        assertTrue(inspecting.isInspectPlaying(), "the inspection starts immediately, even out of a sprint");
        assertEquals(SPRINT_ROOT, rootY(inspecting), 1.0E-4,
                "and its entry starts on the pose that is on screen, so the weapon does not snap");
        for (int tick = 0; tick < 24; tick++) {
            inspecting.tick(pack, definition, 10, TICK, sprinting);
        }
        assertTrue(inspecting.isInspectPlaying(), "a sprint never cancels the inspection");
    }

    @Test
    void aReloadStartedInMidAirBlendsSmoothlyWithTheJump() {
        WeaponViewController controller = activated();
        for (int tick = 0; tick < 4; tick++) {
            controller.tick(pack, definition, 10, TICK, airborne(0.42));
        }
        assertTrue(controller.playReload(pack, definition, "anim.test.reload", 4.0, 0.15));
        // RELOADING_WITH_JUMPING = false: the airborne pose is not part of the reload at all, so the composed root is the
        // reload and nothing else on every frame of the jump - it can neither lift the weapon nor double the reload's root.
        for (int tick = 0; tick < 4; tick++) {
            controller.tick(pack, definition, 10, TICK, airborne(0.0));
            assertEquals(1.0, rootY(controller), 1.0E-4,
                    "the mid-air reload shows the reload pose only (tick " + tick + ")");
        }
        // Landing hands control back onto the reload pose (no stuck / doubled pose).
        for (int tick = 0; tick < 30; tick++) {
            controller.tick(pack, definition, 10, TICK);
        }
        assertEquals(1.0, rootY(controller), 1.0E-2, "the reload pose is restored after landing");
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
        assertEquals(SPRINT_ROOT, rootY(controller), 1.0E-4,
                "the sprint sequence (run_start/run) is playing even though isSprinting() is false");

        assertTrue(controller.playReload(pack, definition, "anim.test.reload", 4.0, 0.15));
        // The entry starts on the pose that is on screen - the sprint pose, so the weapon does not snap - and eases down onto
        // the reload (1.0) over its authored transition. The run is never *composed* under the reload: the entry is the last
        // frame that carries it, and it is gone by the end of the fade. Let it finish, then the reload owns the pose exactly.
        for (int tick = 0; tick < 3; tick++) {
            controller.tick(pack, definition, 10, TICK, runIntent);
            double y = rootY(controller);
            assertTrue(y >= 1.0 - EPSILON && y <= SPRINT_ROOT + EPSILON,
                    "the reload entry eases from the sprint pose onto the reload pose (" + y + ")");
        }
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

        // RELOADING_WITH_JUMPING = true: the jump blends over the walking reload. It never dips below the reload pose and
        // never lifts more than one jump above the walking reload (the reload root is not doubled).
        for (int tick = 0; tick < 3; tick++) {
            controller.tick(pack, definition, 10, TICK, airborne(0.42));
            double y = rootY(controller);
            assertTrue(y >= 1.0 - EPSILON && y <= 6.0 + 2.0 + 0.5,
                    "walk, take-off tick " + tick + ": the pose stays above the reload and within one jump of the walk ("
                            + y + ")");
        }
        for (int tick = 0; tick < 5; tick++) {
            controller.tick(pack, definition, 10, TICK, airborne(0.0));
            double y = rootY(controller);
            assertTrue(y >= 1.0 - EPSILON && y <= 6.0 + 2.0 + 0.5,
                    "walk, airborne tick " + tick + ": the pose stays above the reload and within one jump of the walk ("
                            + y + ")");
        }
        // The landing reaction may dip, but never below the reload pose or above the walking reload.
        for (int tick = 0; tick < 24; tick++) {
            controller.tick(pack, definition, 10, TICK, walking);
            double y = rootY(controller);
            assertTrue(y >= 1.0 - EPSILON && y <= 6.0 + EPSILON,
                    "walking landing tick " + tick + ": the pose stays between the reload and the reload plus the walk ("
                            + y + ")");
        }
        assertEquals(6.0, rootY(controller), 1.0E-3, "and the walk is back");
    }

    @Test
    void anInspectionStartedMidSprintStartsImmediatelyWithoutTheRun() {
        WeaponViewController controller = activated();
        MovementState sprinting = new MovementState(1.0, 0.0, true);
        for (int tick = 0; tick < 20; tick++) {
            controller.tick(pack, definition, 10, TICK, sprinting);
        }
        assertEquals(SPRINT_ROOT, rootY(controller), 1.0E-4, "the sprint loop owns the pose before the inspection");

        assertTrue(controller.playInspect(pack, definition, "anim.test.inspect", 4.0));
        // The clip starts on the acceptance tick (no waiting for run_end). The acceptance frame is the pose that is on screen -
        // the sprint - and the weapon travels from it into the clip: the run is never *composed* under the inspection, but the
        // hand-off has to start where the player is looking or the weapon snaps, which is exactly what INSPECT_WITH_SPRINTING =
        // false must not turn into a jump cut.
        assertTrue(controller.isInspectPlaying(), "the inspection starts immediately out of a sprint");
        assertEquals(SPRINT_ROOT, rootY(controller), 1.0E-4,
                "the entry starts on the pose that is on screen - no snap");
        // From the next tick on the licensed directional walk carries the pose under the fading clip, and it settles on
        // inspect + walk (2.0 + 5.0).
        double previous = SPRINT_ROOT;
        for (int tick = 0; tick < 4; tick++) {
            controller.tick(pack, definition, 10, TICK, sprinting);
            double y = rootY(controller);
            assertTrue(y >= previous - 1.0E-4 && y <= 7.0 + 1.0E-4,
                    "the entry rises from the base pose to inspect + walk without overshooting (tick " + tick + ": " + y
                            + ")");
            previous = y;
        }
        assertEquals(7.0, rootY(controller), 1.0E-3, "and it settles on the inspect pose plus the walk");

        for (int tick = 0; tick < 12; tick++) {
            controller.tick(pack, definition, 10, TICK, sprinting);
            assertTrue(controller.isInspectPlaying(), "the sprint never cancels or restarts the inspection");
        }
    }

    @Test
    void anInspectionWhileSprintingShowsTheDirectionalWalkUnderIt() {
        WeaponViewController controller = activated();
        MovementState sprinting = new MovementState(1.0, 0.0, true);
        for (int tick = 0; tick < 20; tick++) {
            controller.tick(pack, definition, 10, TICK, sprinting);
        }
        assertEquals(SPRINT_ROOT, rootY(controller), 1.0E-4, "the sprint loop owns the pose");

        assertTrue(controller.playInspect(pack, definition, "anim.test.inspect", 4.0));
        // A grounded inspection renders the directional walk (here walk_forward = 5.0) under the inspection (2.0) instead of
        // suppressing the whole gait - the one movement contribution an inspection is allowed to keep. The run (3.0) is never
        // part of it, not even during the entry: the composed pose rises from the walk alone to inspect + walk and never
        // passes the run.
        double previous = 0.0;
        for (int tick = 0; tick < 6; tick++) {
            controller.tick(pack, definition, 10, TICK, sprinting);
            double y = rootY(controller);
            assertTrue(y >= previous - 1.0E-4 && y <= 7.0 + 1.0E-4,
                    "the inspection entry stays within walk..inspect+walk and rises (tick " + tick + ": " + y + ")");
            previous = y;
        }
        // Once the entry has settled the inspection owns the pose with the directional walk composed under it - the sprint
        // loop (3.0) is never shown during the inspection.
        for (int tick = 0; tick < 12; tick++) {
            controller.tick(pack, definition, 10, TICK, sprinting);
            assertEquals(7.0, rootY(controller), 1.0E-3,
                    "the inspection owns the pose with the directional walk under it, not the run (tick " + tick + ")");
        }
        assertTrue(controller.isInspectPlaying(), "the sprint never cancels the inspection");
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
