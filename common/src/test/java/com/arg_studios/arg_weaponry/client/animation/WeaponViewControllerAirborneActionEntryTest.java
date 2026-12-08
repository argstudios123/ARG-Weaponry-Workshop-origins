package com.arg_studios.arg_weaponry.client.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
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
import com.arg_studios.arg_weaponry.weapon.animation.AnimationBlendSettings;
import com.arg_studios.arg_weaponry.weapon.animation.LocomotionIntent;
import com.arg_studios.arg_weaponry.weapon.animation.LocomotionState;
import com.arg_studios.arg_weaponry.weapon.animation.MovementLayer;
import com.arg_studios.arg_weaponry.weapon.animation.MovementState;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponAnimationCache;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;

/**
 * The airborne half of the action-entry work: a jump or a sprint-jump starts an inspection or a reload by <em>travelling</em>
 * into it from the pose that is on screen, and an action that ends in mid-air hands the sprint back through the authored
 * run_end recovery.
 *
 * <h2>What is measured</h2>
 * <p>The composed pose's root ({@code base}) and a hand bone, sampled at four frames per client tick. The fixture authors one
 * distinct value per pose:</p>
 * <ul>
 *   <li>idle {@code 0} / hand {@code 0};</li>
 *   <li>{@code walk_forward} {@code 5} (the directional walk), {@code run} {@code 3}, {@code run_end} {@code 6},
 *       {@code run_start} {@code 2};</li>
 *   <li>{@code jump_loop} {@code 8} (a plain jump) and {@code sprint_jump_loop} {@code 9} (a sprint-jump) - both own the
 *       root while airborne, so the airborne pose is unambiguous;</li>
 *   <li>inspect {@code 4} / hand {@code 20}, reload {@code 1} / hand {@code 50}.</li>
 * </ul>
 */
class WeaponViewControllerAirborneActionEntryTest {

    private static final String NS = "testpack";
    private static final WeaponViewController.Owner OWNER = new WeaponViewController.Owner(3, "testpack:test_weapon");
    private static final double TICK = 0.05;
    private static final int FRAMES = 4;

    private static final float INSPECT = 4.0F;
    private static final float RELOAD = 1.0F;
    private static final float JUMP = 8.0F;
    private static final float SPRINT_JUMP = 7.0F;
    private static final float WALK = 5.0F;

    /** The largest pose change a single rendered frame may make: well above a smooth ramp, far below a snap. */
    private static final double MAX_FRAME_STEP = 1.5;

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
    void aSprintJumpToInspectionStartsOnThePoseOnScreenAndTravelsIntoTheClip() {
        WeaponViewController controller = activated();
        jumpSprint(controller);
        double airborneRoot = root(controller);
        double airborneHand = hand(controller);
        assertEquals(SPRINT_JUMP, airborneRoot, 1.0E-4, "the sprint-jump pose owns the pose");

        assertTrue(controller.playInspect(pack, definition, "anim.test.inspect", 4.0));
        // The acceptance frame is still the frame the player is looking at: the hand-off starts *from* the airborne pose.
        assertEquals(airborneRoot, root(controller), 1.0E-4,
                "the first airborne entry frame is the pose that was on screen - no snap");
        assertEquals(airborneHand, hand(controller), 1.0E-4, "and the hand is unchanged on that frame");

        List<Double> roots = new ArrayList<>();
        List<Double> hands = new ArrayList<>();
        for (int tick = 0; tick < 6; tick++) {
            controller.tick(pack, definition, 10, TICK, jumpSprintState());
            for (int frame = 0; frame < FRAMES; frame++) {
                roots.add(root(controller, frame / (float) FRAMES));
                hands.add(hand(controller, frame / (float) FRAMES));
            }
        }

        assertTrue(intermediate(roots, airborneRoot, INSPECT) >= 3,
                "the weapon travels through the air into the clip pose (" + roots + ")");
        assertTrue(intermediate(hands, airborneHand, 20.0) >= 3,
                "and its hand bone travels with it (" + hands + ")");
        assertMonotone(roots, "the root only ever moves towards the clip");
        assertEquals(INSPECT, last(roots), 1.0E-3, "and it finishes on the authored inspection pose");
        assertEquals(20.0, last(hands), 1.0E-3, "the hand finishes on the authored inspection pose");
        assertNoFrameStepBiggerThan(roots, MAX_FRAME_STEP, "no frame jumps between the airborne pose and the clip");
    }

    @Test
    void aSprintJumpToReloadStartsOnThePoseOnScreenAndTravelsIntoTheClip() {
        WeaponViewController controller = activated();
        jumpSprint(controller);
        double airborneRoot = root(controller);
        double airborneHand = hand(controller);

        assertTrue(controller.playReload(pack, definition, "anim.test.reload", 2.0, 0.15));
        assertEquals(airborneRoot, root(controller), 1.0E-4,
                "the first airborne reload frame is the pose that was on screen - no snap");
        assertEquals(airborneHand, hand(controller), 1.0E-4, "and the hand is unchanged on that frame");

        List<Double> roots = new ArrayList<>();
        List<Double> hands = new ArrayList<>();
        for (int tick = 0; tick < 6; tick++) {
            controller.tick(pack, definition, 10, TICK, jumpSprintState());
            for (int frame = 0; frame < FRAMES; frame++) {
                roots.add(root(controller, frame / (float) FRAMES));
                hands.add(hand(controller, frame / (float) FRAMES));
            }
        }

        assertTrue(intermediate(roots, airborneRoot, RELOAD) >= 3,
                "the weapon travels through the air into the reload pose (" + roots + ")");
        assertTrue(intermediate(hands, airborneHand, 50.0) >= 3, "and its hand bone travels with it (" + hands + ")");
        assertEquals(RELOAD, last(roots), 1.0E-3, "and it finishes on the authored reload pose");
        assertEquals(50.0, last(hands), 1.0E-3, "the hand finishes on the authored reload pose");
        assertNoFrameStepBiggerThan(roots, MAX_FRAME_STEP, "no frame jumps between the airborne pose and the clip");
    }

    @Test
    void aPlainJumpToInspectionTravelsTheSameWay() {
        WeaponViewController controller = activated();
        jump(controller);
        double airborneRoot = root(controller);
        assertEquals(JUMP, airborneRoot, 1.0E-4, "the jump pose owns the pose");

        assertTrue(controller.playInspect(pack, definition, "anim.test.inspect", 4.0));
        assertEquals(airborneRoot, root(controller), 1.0E-4, "the hand-off starts on the pose that is on screen");

        List<Double> roots = sample(controller, jumpState(), 6);
        assertTrue(intermediate(roots, airborneRoot, INSPECT) >= 3,
                "a plain jump travels into the clip just like a sprint-jump (" + roots + ")");
        assertEquals(INSPECT, last(roots), 1.0E-3, "and it finishes on the authored inspection pose");
    }

    @Test
    void theAirbornePoseIsNeverComposedUnderTheAction() {
        // The two switches this whole area is bound by.
        assertFalse(AnimationBlendSettings.INSPECT_WITH_JUMPING, "the switch this test is about");
        assertFalse(AnimationBlendSettings.RELOADING_WITH_JUMPING, "the switch this test is about");

        WeaponViewController inspecting = activated();
        jumpSprint(inspecting);
        assertTrue(inspecting.playInspect(pack, definition, "anim.test.inspect", 4.0));
        for (double value : sample(inspecting, jumpSprintState(), 12)) {
            assertTrue(value <= SPRINT_JUMP + 1.0E-3,
                    "the airborne pose may only ever be the outgoing side of the entry, never added on top of the clip ("
                            + value + " > " + SPRINT_JUMP + ")");
        }
        assertEquals(INSPECT, root(inspecting), 1.0E-3,
                "and the settled pose is the inspection alone - no airborne contribution is left");

        WeaponViewController reloading = activated();
        jumpSprint(reloading);
        assertTrue(reloading.playReload(pack, definition, "anim.test.reload", 2.0, 0.15));
        for (double value : sample(reloading, jumpSprintState(), 12)) {
            assertTrue(value <= SPRINT_JUMP + 1.0E-3,
                    "the same for the reload: the jump is never composed under it (" + value + ")");
        }
        assertEquals(RELOAD, root(reloading), 1.0E-3, "and it settles on the reload alone");
    }

    @Test
    void landingDuringTheAirborneEntryDoesNotRestartOrSnapIt() {
        WeaponViewController controller = activated();
        jumpSprint(controller);
        assertTrue(controller.playInspect(pack, definition, "anim.test.inspect", 4.0));
        // One tick of the fade, then the feet touch down while the inspection keeps playing.
        controller.tick(pack, definition, 10, TICK, jumpSprintState());
        List<Double> roots = new ArrayList<>();
        for (int tick = 0; tick < 8; tick++) {
            controller.tick(pack, definition, 10, TICK, groundedSprint());
            for (int frame = 0; frame < FRAMES; frame++) {
                roots.add(root(controller, frame / (float) FRAMES));
            }
        }

        assertTrue(controller.isInspectPlaying(), "the inspection is not restarted or cancelled by the landing");
        assertEquals("anim.test.inspect", controller.inspectAnimation(), "and the same clip keeps playing");
        assertNoFrameStepBiggerThan(roots, MAX_FRAME_STEP,
                "no frame of the landing hand-over jumps (" + roots + ")");
        // The licensed walk may fade in once the player is grounded, so the settled pose is the inspection plus that walk -
        // the grounded behaviour - and it never falls back below the clip pose on the way there.
        assertEquals(INSPECT + WALK, last(roots), 1.0E-3,
                "the pose settles on the inspection plus the licensed walk, exactly as it does on the ground");
        for (double value : roots) {
            assertTrue(value >= INSPECT - 1.0E-3,
                    "and the entry never restarts from the airborne pose once it has moved on (" + value + ")");
        }
    }

    @Test
    void changingDirectionDuringTheAirborneEntryStaysContinuous() {
        WeaponViewController controller = activated();
        jumpSprint(controller);
        assertTrue(controller.playInspect(pack, definition, "anim.test.inspect", 4.0));

        List<Double> roots = new ArrayList<>();
        roots.add(root(controller));
        for (int tick = 0; tick < 8; tick++) {
            // A strafe, then a reversal, then a diagonal: the direction weights ramp the whole time.
            MovementState movement = tick < 2 ? jumpStrafeRight() : tick < 4 ? jumpStrafeLeft() : jumpSprintState();
            controller.tick(pack, definition, 10, TICK, movement);
            for (int frame = 0; frame < FRAMES; frame++) {
                roots.add(root(controller, frame / (float) FRAMES));
            }
        }

        assertNoFrameStepBiggerThan(roots, MAX_FRAME_STEP,
                "a direction change during the entry cannot step the pose (" + roots + ")");
        // The player is still airborne, so nothing is licensed under the inspection: the pose lands on the clip alone.
        assertEquals(INSPECT, last(roots), 1.0E-3,
                "the direction changes never move the settled pose off the authored inspection pose");
        assertTrue(controller.isInspectPlaying(), "and they never restart the clip");
    }

    // ---------------------------------------------------------------- helpers

    private WeaponViewController activated() {
        WeaponViewController controller = new WeaponViewController();
        controller.activate(OWNER, pack, definition, 10);
        return controller;
    }

    /** Runs the controller to a steady sprint-jump. */
    private void jumpSprint(WeaponViewController controller) {
        for (int tick = 0; tick < 24; tick++) {
            controller.tick(pack, definition, 10, TICK, jumpSprintState());
        }
        assertEquals(LocomotionState.OFF_GROUND_SPRINTING, controller.locomotionTimeline().state(),
                "the player is sprint-jumping");
    }

    /** Runs the controller to a steady plain jump. */
    private void jump(WeaponViewController controller) {
        for (int tick = 0; tick < 24; tick++) {
            controller.tick(pack, definition, 10, TICK, jumpState());
        }
        assertEquals(LocomotionState.OFF_GROUND, controller.locomotionTimeline().state(), "the player is jumping");
    }

    private List<Double> sample(WeaponViewController controller, MovementState movement, int ticks) {
        List<Double> values = new ArrayList<>();
        for (int tick = 0; tick < ticks; tick++) {
            controller.tick(pack, definition, 10, TICK, movement);
            for (int frame = 0; frame < FRAMES; frame++) {
                values.add(root(controller, frame / (float) FRAMES));
            }
        }
        return values;
    }

    private double root(WeaponViewController controller) {
        return root(controller, 0.0F);
    }

    private double root(WeaponViewController controller, float partialTick) {
        WeaponPose pose = controller.poseFor(pack, definition, 10, partialTick);
        assertNotNull(pose, "the controller must compose a pose");
        assertNotNull(pose.bone("base"), "the composed pose must own the root");
        return pose.bone("base").position().y();
    }

    private double hand(WeaponViewController controller) {
        return hand(controller, 0.0F);
    }

    private double hand(WeaponViewController controller, float partialTick) {
        WeaponPose pose = controller.poseFor(pack, definition, 10, partialTick);
        assertNotNull(pose, "the controller must compose a pose");
        assertNotNull(pose.bone("right_hand"), "the hand must be part of the composed pose");
        return pose.bone("right_hand").position().y();
    }

    /** @return how many samples lie strictly between the two poses (i.e. how many frames actually interpolated). */
    private static long intermediate(List<Double> values, double from, double to) {
        double low = Math.min(from, to);
        double high = Math.max(from, to);
        return values.stream().filter(value -> value > low + 1.0E-2 && value < high - 1.0E-2).count();
    }

    private static void assertMonotone(List<Double> values, String message) {
        boolean rising = values.get(values.size() - 1) >= values.get(0);
        for (int index = 1; index < values.size(); index++) {
            double step = values.get(index) - values.get(index - 1);
            assertTrue(rising ? step >= -1.0E-3 : step <= 1.0E-3,
                    message + " (frame " + index + ": " + values.get(index - 1) + " -> " + values.get(index) + ")");
        }
    }

    private static void assertNoFrameStepBiggerThan(List<Double> values, double limit, String message) {
        for (int index = 1; index < values.size(); index++) {
            double step = Math.abs(values.get(index) - values.get(index - 1));
            assertTrue(step <= limit, message + " (frame " + index + ": " + values.get(index - 1) + " -> "
                    + values.get(index) + " is " + step + ", limit " + limit + ")");
        }
    }

    private static double last(List<Double> values) {
        return values.get(values.size() - 1);
    }

    private static MovementState jumpSprintState() {
        return MovementState.of(1.0, 0.0, true, true,
                new LocomotionIntent(true, true, true, false, false, false, false, true, 1.0), 0.42);
    }

    private static MovementState groundedSprint() {
        return MovementState.of(1.0, 0.0, true, false,
                new LocomotionIntent(true, true, true, false, false, false, false, true, 1.0));
    }

    private static MovementState jumpState() {
        return MovementState.of(0.0, 0.0, false, true,
                new LocomotionIntent(true, false, false, false, false, false, false, true, 1.0), 0.42);
    }

    private static MovementState jumpStrafeRight() {
        return MovementState.of(0.0, 1.0, true, true,
                new LocomotionIntent(true, true, true, false, false, true, false, true, 1.0), 0.42);
    }

    private static MovementState jumpStrafeLeft() {
        return MovementState.of(0.0, -1.0, true, true,
                new LocomotionIntent(true, true, true, false, true, false, false, true, 1.0), 0.42);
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
                      "bones": { "base": { "position": [0, 0, 0] }, "right_hand": { "position": [0, 0, 0] } } },
                    "anim.test.inspect": { "loop": true, "animation_length": 4.0,
                      "bones": { "base": { "position": [0, 4, 0] }, "right_hand": { "position": [0, 20, 0] } } },
                    "anim.test.reload": { "loop": true, "animation_length": 2.0,
                      "bones": { "base": { "position": [0, 1, 0] }, "right_hand": { "position": [0, 50, 0] } } },
                    "anim.model.walk_forward": { "loop": true, "animation_length": 0.7917,
                      "bones": { "base": { "position": [0, 5, 0] } } },
                    "anim.model.walk_right": { "loop": true, "animation_length": 0.7917,
                      "bones": { "base": { "position": [2, 5, 0] } } },
                    "anim.model.walk_left": { "loop": true, "animation_length": 0.7917,
                      "bones": { "base": { "position": [-2, 5, 0] } } },
                    "anim.model.run_start": { "loop": true, "animation_length": 0.5,
                      "bones": { "base": { "position": [0, 2, 0] } } },
                    "anim.model.run": { "loop": true, "animation_length": 0.62,
                      "bones": { "base": { "position": [0, 3, 0] } } },
                    "anim.model.run_end": { "loop": false, "animation_length": 0.56,
                      "bones": { "base": { "position": [0, 6, 0] } } },
                    "anim.model.jump_loop": { "loop": true, "animation_length": 0.4167,
                      "bones": { "base": { "position": [0, 8, 0] } } },
                    "anim.model.sprint_jump_loop": { "loop": true, "animation_length": 1.5,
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
                List.of(), List.of(),
                List.of(new WeaponDefinition.AnimationSelection("anim.test.inspect", 4.0, null)),
                List.of(), List.of(), null, null, null);
    }
}
