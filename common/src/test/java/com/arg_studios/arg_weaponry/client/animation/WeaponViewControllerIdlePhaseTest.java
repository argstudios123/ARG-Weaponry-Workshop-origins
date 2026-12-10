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
import com.arg_studios.arg_weaponry.weapon.animation.WeaponAnimationCache;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;

/**
 * The idle phase handoff: after an action, the base idle clip must resume on the <em>continuous</em> idle clock the
 * additive layer advanced during the action, not on the phase the action started at.
 *
 * <p>The fixture makes this measurable. Both idle clips are loop-continuous triangles over a two-second cycle, so a
 * phase error shows up as a <em>pose</em> error rather than as a discontinuity in the clip itself: {@code idle} travels
 * {@code 0 -> 0.4 -> 0} (peak at 1 s), and the action clips ({@code reload}, {@code inspect}) animate {@code base} at a
 * constant {@code 0}, so the root of the drawn pose over an action is the idle sway alone. A plain idle run over the same
 * ticks is the reference: the pose after an action must match it, and must not move faster than the sway can.</p>
 *
 * <p>A second idle variant ({@code idle_empty}, which travels {@code 0 -> -0.4 -> 0}) verifies the opposite rule: a
 * <em>different</em> selection starts at its own first frame, while the <em>same</em> selection resumes on the idle
 * clock.</p>
 */
class WeaponViewControllerIdlePhaseTest {

    private static final String NAMESPACE = "testpack";
    private static final ResourceId DISPLAY = new ResourceId(NAMESPACE, "test/weapon");
    private static final WeaponViewController.Owner OWNER = new WeaponViewController.Owner(3, "testpack:test_weapon");
    private static final double TICK = 0.05;

    /** A frame may differ from the pure idle reference by at most this much while the return cross-fade settles. */
    private static final double ROOT_TOLERANCE = 0.10;
    /** The sway moves {@code 0.4/s}, i.e. {@code 0.02} a tick; a frame may not jump much further than that. */
    private static final double STEP_TOLERANCE = 0.06;
    /** The idle reference stays below this over the sampled window; a rewind to the parked phase blows past it. */
    private static final double ROOT_CEILING = 0.30;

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

    /**
     * Idle, then a ~3 s reload (idle cycle 2 s), then the return. The base idle must resume on the continuous idle clock,
     * so the drawn root follows the idle reference without a rewind and without moving faster than the sway.
     */
    @Test
    void aLongReloadResumesTheIdleSwayOnTheContinuousClock() {
        WeaponViewController reference = activated(10);
        WeaponViewController action = activated(10);
        for (int tick = 0; tick < 20; tick++) {
            step(reference, 10);
            step(action, 10);
        }
        assertTrue(action.playReload(pack, definition, "anim.test.reload", 4.0));
        for (int tick = 0; tick < 60; tick++) {
            step(reference, 10);
            step(action, 10);
        }
        double lastActionRoot = rootY(action.poseFor(pack, definition, 10, 0.0F));
        action.finishReload(pack, definition);

        double previous = lastActionRoot;
        double maxStep = 0.0;
        double maxRoot = lastActionRoot;
        for (int frame = 0; frame < 8; frame++) {
            WeaponPose actionPose = step(action, 10);
            WeaponPose referencePose = step(reference, 10);
            double actionRoot = rootY(actionPose);
            double referenceRoot = rootY(referencePose);

            assertTrue(Math.abs(actionRoot - referenceRoot) <= ROOT_TOLERANCE,
                    "frame " + frame + ": the resumed sway must follow the idle reference (" + actionRoot
                            + " vs " + referenceRoot + ")");
            maxStep = Math.max(maxStep, Math.abs(actionRoot - previous));
            maxRoot = Math.max(maxRoot, actionRoot);
            previous = actionRoot;
        }
        assertTrue(maxStep <= STEP_TOLERANCE,
                "no frame may jump faster than the sway can carry it; largest step was " + maxStep);
        assertTrue(maxRoot <= ROOT_CEILING,
                "the sway must not rewind towards the phase the action started at; highest root was " + maxRoot);
    }

    /**
     * A short (~0.2 s) action still returns to idle without a snap: the sway stays bounded and moves at the sway's pace.
     */
    @Test
    void aShortReloadReturnsToIdleSmoothly() {
        WeaponViewController action = activated(10);
        for (int tick = 0; tick < 20; tick++) {
            step(action, 10);
        }
        assertTrue(action.playReload(pack, definition, "anim.test.reload", 4.0));
        for (int tick = 0; tick < 4; tick++) {
            step(action, 10);
        }
        double lastActionRoot = rootY(action.poseFor(pack, definition, 10, 0.0F));
        action.finishReload(pack, definition);

        double previous = lastActionRoot;
        double maxStep = 0.0;
        for (int frame = 0; frame < 8; frame++) {
            double actionRoot = rootY(step(action, 10));
            maxStep = Math.max(maxStep, Math.abs(actionRoot - previous));
            previous = actionRoot;
        }
        assertTrue(Math.abs(previous - lastActionRoot) <= 0.30,
                "the short return stays near the idle sway (" + lastActionRoot + " -> " + previous + ")");
        assertTrue(maxStep <= STEP_TOLERANCE, "a short return must not snap; largest step was " + maxStep);
    }

    /**
     * The inspection path ends through the clip finishing ({@code finishExpiredClips}) and must resume the sway the same
     * way the reload path does.
     */
    @Test
    void anInspectResumesTheIdleSwayOnTheContinuousClock() {
        WeaponViewController reference = activated(10);
        WeaponViewController action = activated(10);
        for (int tick = 0; tick < 20; tick++) {
            step(reference, 10);
            step(action, 10);
        }
        assertTrue(action.playInspect(pack, definition, "anim.test.inspect", 3.0));
        // The 3.0 s inspect clip finishes on its own; the controller then cross-fades back to idle.
        for (int tick = 0; tick < 62; tick++) {
            step(reference, 10);
            step(action, 10);
        }
        assertTrue(!action.isInspectPlaying(), "the inspection finished and handed playback back");

        double previous = rootY(action.poseFor(pack, definition, 10, 0.0F));
        double maxStep = 0.0;
        double maxRoot = previous;
        for (int frame = 0; frame < 8; frame++) {
            WeaponPose actionPose = step(action, 10);
            WeaponPose referencePose = step(reference, 10);
            double actionRoot = rootY(actionPose);
            double referenceRoot = rootY(referencePose);

            assertTrue(Math.abs(actionRoot - referenceRoot) <= ROOT_TOLERANCE,
                    "frame " + frame + ": the inspection return must follow the idle reference (" + actionRoot
                            + " vs " + referenceRoot + ")");
            maxStep = Math.max(maxStep, Math.abs(actionRoot - previous));
            maxRoot = Math.max(maxRoot, actionRoot);
            previous = actionRoot;
        }
        assertTrue(maxStep <= STEP_TOLERANCE, "inspection return frame step bounded: " + maxStep);
        assertTrue(maxRoot <= ROOT_CEILING, "inspection return must not rewind: " + maxRoot);
    }

    /**
     * The same idle clip resumes on the idle clock (not at frame 0) - the contrast that makes the variant rule meaningful.
     */
    @Test
    void aSameIdleVariantResumesOnTheIdleClock() {
        WeaponViewController action = activated(10);
        for (int tick = 0; tick < 20; tick++) {
            step(action, 10);
        }
        assertTrue(action.playReload(pack, definition, "anim.test.reload", 4.0));
        for (int tick = 0; tick < 10; tick++) {
            step(action, 10);
        }
        action.finishReload(pack, definition);
        // 30 ticks * 0.05 = 1.5 s of idle clock, so the same clip resumes at 1.5 s of its 2.0 s cycle.
        assertEquals(1.5, action.elapsedSeconds(), 0.06,
                "the same idle variant continues on the continuous idle clock");
    }

    /**
     * Switching to a different idle variant mid-action must start that new clip at its own first frame (0), not seek it to
     * the idle clock - and the pose must then follow the new variant's own direction.
     */
    @Test
    void aDifferentIdleVariantStartsAtItsOwnFirstFrame() {
        WeaponViewController action = activated(10);
        for (int tick = 0; tick < 20; tick++) {
            step(action, 10);
        }
        assertTrue(action.playReload(pack, definition, "anim.test.reload", 4.0));
        // The magazine drains to empty during the action, which switches the idle selection to the empty variant.
        for (int tick = 0; tick < 10; tick++) {
            step(action, 0);
        }
        assertEquals("anim.test.idle_empty", action.idleAnimation(),
                "the empty variant became the idle selection during the action");

        action.finishReload(pack, definition);
        assertEquals(0.0, action.elapsedSeconds(), 1.0E-9,
                "a different variant must start at its own first frame, not on the idle clock");

        for (int frame = 0; frame < 6; frame++) {
            step(action, 0);
        }
        double root = rootY(action.poseFor(pack, definition, 0, 0.0F));
        assertTrue(root < -0.05,
                "the empty variant travels downward from its first frame, so the base must be negative (" + root + ")");
    }

    // ---------------------------------------------------------------- fixture

    /** Advances one client tick (at the given ammunition count) and one rendered frame, returning the drawn pose. */
    private WeaponPose step(WeaponViewController controller, int ammoCount) {
        controller.tick(pack, definition, ammoCount, TICK);
        return controller.poseFor(pack, definition, ammoCount, 0.0F);
    }

    private WeaponViewController activated(int ammoCount) {
        WeaponViewController controller = new WeaponViewController();
        controller.activate(OWNER, pack, definition, ammoCount);
        return controller;
    }

    private static double rootY(WeaponPose pose) {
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
                      "bones": { "base": { "position": { "0.0": [0, 0, 0], "1.0": [0, 0.4, 0], "2.0": [0, 0, 0] } } } },
                    "anim.test.idle_empty": { "loop": true, "animation_length": 2.0,
                      "bones": { "base": { "position": { "0.0": [0, 0, 0], "1.0": [0, -0.4, 0], "2.0": [0, 0, 0] } } } },
                    "anim.test.reload": { "animation_length": 4.0,
                      "bones": { "base": { "position": [0, 0, 0] } } },
                    "anim.test.inspect": { "animation_length": 3.0,
                      "bones": { "base": { "position": [0, 0, 0] } } }
                  }
                }
                """;
    }

    private WeaponDefinition definition() {
        return new WeaponDefinition(
                new ResourceId(NAMESPACE, "test/weapon"), new ResourceId(NAMESPACE, "test_weapon"),
                "testpack:test_weapon", "test_weapon", WeaponType.GUN, DISPLAY, List.of(), 1.0, null, List.of(),
                1, false, WeaponDefinition.DEFAULT_TIME_BETWEEN_BURSTS, 600, null, null, null,
                new WeaponDefinition.Aiming(true, false, false, 1.5, "linear", "smooth", 1.0, 1.0, null, null),
                List.of(), List.of(), null, Map.of(), Map.of(), null, null,
                List.of(new WeaponDefinition.AnimationSelection("anim.test.idle_empty", 2.0, "ammoCount == 0"),
                        new WeaponDefinition.AnimationSelection("anim.test.idle", 2.0, null)),
                List.of(), List.of(), List.of(), List.of(), List.of(), null, null, null);
    }
}
