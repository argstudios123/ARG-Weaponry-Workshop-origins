package com.arg_studios.arg_weaponry.client.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import com.arg_studios.arg_weaponry.weapon.animation.LocomotionIntent;
import com.arg_studios.arg_weaponry.weapon.animation.LocomotionState;
import com.arg_studios.arg_weaponry.weapon.animation.AnimationBlendSettings;
import com.arg_studios.arg_weaponry.weapon.animation.MovementLayer;
import com.arg_studios.arg_weaponry.weapon.animation.MovementState;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponAnimationCache;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;

/**
 * Task 1: the weapon <em>moves</em> between poses when an inspection or a reload starts out of a sprint.
 *
 * <h2>What is measured</h2>
 * <p>Every assertion is about the composed pose a renderer draws, sampled at four frames per client tick, and about two of
 * its bones - the root ({@code base}) and a hand - so "the weapon moved" cannot be satisfied by an animation weight alone.
 * The clips are authored with one distinct value per pose:</p>
 * <ul>
 *   <li>idle: root {@code 0}, hand {@code 0};</li>
 *   <li>{@code walk_forward} {@code 5}, {@code run} {@code 3} - the steady sprint renders their mix ({@link #SPRINT_ROOT});</li>
 *   <li>inspect: root {@code 4}, hand {@code 20};</li>
 *   <li>reload: root {@code 1}, hand {@code 50}.</li>
 * </ul>
 */
class WeaponViewControllerActionEntryTransitionTest {

    private static final String NS = "testpack";
    private static final WeaponViewController.Owner OWNER = new WeaponViewController.Owner(3, "testpack:test_weapon");
    private static final double TICK = 0.05;

    /** Frames sampled inside one tick. */
    private static final int FRAMES = 4;

    private static final float IDLE_ROOT = 0.0F;
    private static final float WALK_ROOT = 5.0F;
    private static final float RUN_ROOT = 3.0F;
    private static final float INSPECT_ROOT = 4.0F;
    private static final float RELOAD_ROOT = 1.0F;
    private static final float INSPECT_HAND = 20.0F;
    private static final float RELOAD_HAND = 50.0F;

    /** The root the steady sprint renders: the authored run mixed with the directional walk. */
    private static final double SPRINT_ROOT = AnimationBlendSettings.WALKING_WITH_SPRINTING
            ? RUN_ROOT + (WALK_ROOT - RUN_ROOT) * MovementLayer.RUN_STATE_WALK_SHARE : RUN_ROOT;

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
    void aSprintToInspectionEntryStartsOnThePoseOnScreenAndMovesItIntoTheClip() {
        WeaponViewController controller = activated();
        sprint(controller);
        double displayedRoot = root(controller);
        double displayedHand = hand(controller);
        assertEquals(SPRINT_ROOT, displayedRoot, 1.0E-4, "the steady sprint pose");

        assertTrue(controller.playInspect(pack, definition, "anim.test.inspect", 4.0));
        // The frame the action is accepted on is still the frame the player was looking at - the hand-off starts *from* the
        // sprint pose instead of switching to the clip's first frame.
        assertEquals(displayedRoot, root(controller), 1.0E-4,
                "the first frame of the inspection entry is the pose that was on screen - no snap");
        assertEquals(displayedHand, hand(controller), 1.0E-4, "and the hand is unchanged on that frame");

        List<Double> roots = new ArrayList<>();
        List<Double> hands = new ArrayList<>();
        for (int tick = 0; tick < 6; tick++) {
            controller.tick(pack, definition, 10, TICK, sprinting(false));
            for (int frame = 0; frame < FRAMES; frame++) {
                roots.add(root(controller, frame / (float) FRAMES));
                hands.add(hand(controller, frame / (float) FRAMES));
            }
        }

        // The weapon visibly travels: several frames strictly between the two poses, on the root *and* on the hand.
        assertTrue(intermediate(roots, displayedRoot, INSPECT_ROOT + WALK_ROOT) >= 3,
                "the root moves progressively from the sprint pose to the clip pose (" + roots + ")");
        assertTrue(intermediate(hands, displayedHand, INSPECT_HAND) >= 3,
                "and so does the weapon's own hand bone (" + hands + ")");
        assertMonotone(roots, "the root only ever moves towards the clip");
        assertEquals(INSPECT_ROOT + WALK_ROOT, last(roots), 1.0E-3,
                "and it finishes on the authored inspection pose plus the licensed walk");
        assertEquals(INSPECT_HAND, last(hands), 1.0E-3, "the hand finishes on the authored inspection pose");
    }

    @Test
    void aSprintToReloadEntryStartsOnThePoseOnScreenAndMovesItIntoTheClip() {
        WeaponViewController controller = activated();
        sprint(controller);
        double displayedRoot = root(controller);
        double displayedHand = hand(controller);

        assertTrue(controller.playReload(pack, definition, "anim.test.reload", 2.0, 0.15));
        assertEquals(displayedRoot, root(controller), 1.0E-4,
                "the first frame of the reload entry is the pose that was on screen - no snap");
        assertEquals(displayedHand, hand(controller), 1.0E-4, "and the hand is unchanged on that frame");

        List<Double> roots = new ArrayList<>();
        List<Double> hands = new ArrayList<>();
        for (int tick = 0; tick < 6; tick++) {
            controller.tick(pack, definition, 10, TICK, sprinting(false));
            for (int frame = 0; frame < FRAMES; frame++) {
                roots.add(root(controller, frame / (float) FRAMES));
                hands.add(hand(controller, frame / (float) FRAMES));
            }
        }

        assertTrue(intermediate(roots, displayedRoot, RELOAD_ROOT) >= 3,
                "the root moves progressively from the sprint pose to the reload pose (" + roots + ")");
        assertTrue(intermediate(hands, displayedHand, RELOAD_HAND) >= 3,
                "and so does the weapon's own hand bone (" + hands + ")");
        assertEquals(RELOAD_ROOT, last(roots), 1.0E-3, "and it finishes on the authored reload pose");
        assertEquals(RELOAD_HAND, last(hands), 1.0E-3, "the hand finishes on the authored reload pose");
    }

    @Test
    void theClipKeepsItsOwnClockThroughTheEntry() {
        WeaponViewController inspecting = activated();
        sprint(inspecting);
        assertTrue(inspecting.playInspect(pack, definition, "anim.test.inspect", 4.0));
        for (int tick = 0; tick < 4; tick++) {
            inspecting.tick(pack, definition, 10, TICK, sprinting(false));
        }
        assertTrue(inspecting.isInspectPlaying(), "the inspection is still the action that owns the pose");
        assertEquals("anim.test.inspect", inspecting.inspectAnimation(), "and the clip was never restarted");

        WeaponViewController reloading = activated();
        sprint(reloading);
        assertTrue(reloading.playReload(pack, definition, "anim.test.reload", 2.0, 0.15));
        for (int tick = 0; tick < 4; tick++) {
            reloading.tick(pack, definition, 10, TICK, sprinting(false));
        }
        assertTrue(reloading.isReloadPlaying(), "the reload is still the action that owns the pose");
        assertEquals("anim.test.reload", reloading.reloadAnimation(), "and the clip was never restarted");
    }

    @Test
    void noRunContributionSurvivesTheEntry() {
        // Once the transition is over the pose is the action's own - sampled frame by frame, so a residual run weight would
        // show up as a value between the sprint pose and the action pose.
        WeaponViewController inspecting = activated();
        sprint(inspecting);
        assertTrue(inspecting.playInspect(pack, definition, "anim.test.inspect", 4.0));
        for (int tick = 0; tick < 6; tick++) {
            inspecting.tick(pack, definition, 10, TICK, sprinting(false));
        }
        for (double value : sample(inspecting, 10)) {
            assertEquals(INSPECT_ROOT + WALK_ROOT, value, 1.0E-3,
                    "no run contribution is left under the inspection once the entry has finished");
        }

        WeaponViewController reloading = activated();
        sprint(reloading);
        assertTrue(reloading.playReload(pack, definition, "anim.test.reload", 2.0, 0.15));
        for (int tick = 0; tick < 6; tick++) {
            reloading.tick(pack, definition, 10, TICK, sprinting(false));
        }
        for (double value : sample(reloading, 10)) {
            assertEquals(RELOAD_ROOT, value, 1.0E-3,
                    "no run contribution is left under the reload once the entry has finished");
        }
    }

    // ---------------------------------------------------------------- helpers

    private WeaponViewController activated() {
        WeaponViewController controller = new WeaponViewController();
        controller.activate(OWNER, pack, definition, 10);
        return controller;
    }

    /** Runs the controller to a steady sprint. */
    private void sprint(WeaponViewController controller) {
        for (int tick = 0; tick < 40; tick++) {
            controller.tick(pack, definition, 10, TICK, sprinting(false));
        }
        assertEquals(LocomotionState.RUNNING, controller.locomotionTimeline().state(), "the player is sprinting");
    }

    private List<Double> sample(WeaponViewController controller, int ticks) {
        List<Double> values = new ArrayList<>();
        for (int tick = 0; tick < ticks; tick++) {
            controller.tick(pack, definition, 10, TICK, sprinting(false));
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

    /** Asserts the values move in one direction only, so the entry is a transition and not a wobble. */
    private static void assertMonotone(List<Double> values, String message) {
        boolean rising = values.get(values.size() - 1) >= values.get(0);
        for (int index = 1; index < values.size(); index++) {
            double step = values.get(index) - values.get(index - 1);
            assertTrue(rising ? step >= -1.0E-3 : step <= 1.0E-3,
                    message + " (frame " + index + ": " + values.get(index - 1) + " -> " + values.get(index) + ")");
        }
    }

    private static double last(List<Double> values) {
        return values.get(values.size() - 1);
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
                      "bones": { "base": { "position": [0, 0, 0] }, "right_hand": { "position": [0, 0, 0] } } },
                    "anim.test.inspect": { "loop": true, "animation_length": 4.0,
                      "bones": { "base": { "position": [0, 4, 0] }, "right_hand": { "position": [0, 20, 0] } } },
                    "anim.test.reload": { "loop": true, "animation_length": 2.0,
                      "bones": { "base": { "position": [0, 1, 0] }, "right_hand": { "position": [0, 50, 0] } } },
                    "anim.model.walk_forward": { "loop": true, "animation_length": 0.7917,
                      "bones": { "base": { "position": [0, 5, 0] } } },
                    "anim.model.run_start": { "loop": true, "animation_length": 0.5,
                      "bones": { "base": { "position": [0, 2, 0] } } },
                    "anim.model.run": { "loop": true, "animation_length": 0.62,
                      "bones": { "base": { "position": [0, 3, 0] } } },
                    "anim.model.run_end": { "loop": true, "animation_length": 0.56,
                      "bones": { "base": { "position": [0, 6, 0] } } }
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
