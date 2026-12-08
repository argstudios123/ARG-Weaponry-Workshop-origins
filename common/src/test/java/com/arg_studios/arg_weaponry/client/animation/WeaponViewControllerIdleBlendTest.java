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
 * The idle layer must stay continuous <em>across</em> an action boundary, not just in the steady state.
 *
 * <p>The pack is built so every number in the assertions is the idle clip's own: the idle {@code base} travels
 * {@code 0 -> 0.8} over two seconds (linearly) and holds {@code left_hand} at {@code (1, -2, 0)}, while the action clip
 * animates {@code base} at a constant {@code 0} and never touches {@code left_hand}. That makes two properties
 * measurable:</p>
 * <ul>
 *     <li>the root must simply follow the idle sway while the action plays - the action does not move it - so it has to
 *     equal the pose a plain idle run reaches at the same idle clock;</li>
 *     <li>a channel only the idle clip animates ({@code left_hand}) must not move during the cross-fade, because neither
 *     the action nor the cross-fade has a value for it.</li>
 * </ul>
 *
 * <p>Both are sampled frame-by-frame (one {@code tick} + one {@code poseFor} per step, exactly like the render loop), so
 * a pop that only exists in the two-or-three frames of a cross-fade is still observed.</p>
 */
class WeaponViewControllerIdleBlendTest {

    private static final String NAMESPACE = "testpack";
    private static final ResourceId DISPLAY = new ResourceId(NAMESPACE, "test/weapon");
    private static final WeaponViewController.Owner OWNER = new WeaponViewController.Owner(3, "testpack:test_weapon");
    private static final double TICK = 0.05;
    private static final double EPSILON = 1.0E-3;
    /** The root may differ from the pure idle sway by at most this much during one frame (rounding of the cross-fade). */
    private static final double ROOT_TOLERANCE = 0.08;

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
     * Entering an action must not double the idle sway and must not pull an idle-owned channel off its value.
     */
    @Test
    void startingAnActionKeepsTheIdleContributionContinuous() {
        // Reference: a plain idle run over the same ticks. Its root is the idle sway the action run has to reproduce.
        WeaponViewController reference = activated();
        WeaponViewController action = activated();
        for (int tick = 0; tick < 20; tick++) {
            step(reference);
            step(action);
        }
        assertTrue(action.playReload(pack, definition, "anim.test.action_neutral", 4.0),
                "the neutral action clip starts");

        for (int tick = 0; tick < 6; tick++) {
            step(reference);
            WeaponPose actionPose = step(action);
            WeaponPose referencePose = reference.poseFor(pack, definition, 10, 0.0F);

            double referenceRoot = rootY(referencePose);
            double actionRoot = rootY(actionPose);
            assertTrue(Math.abs(actionRoot - referenceRoot) <= ROOT_TOLERANCE,
                    "tick " + tick + ": the action must not move the root, so it has to equal the idle sway ("
                            + actionRoot + " vs the idle reference " + referenceRoot + ")");
            assertEquals(-2.0, actionPose.bone("left_hand").position().y(), EPSILON,
                    "tick " + tick + ": an idle-owned channel the action never keys must not be pulled away "
                            + "during the cross-fade");
        }
    }

    /**
     * The very first frame of the return cross-fade must be the pose that was on screen, not one that dropped the idle
     * contribution; and the idle-owned channel must already be at its idle value.
     */
    @Test
    void finishingAnActionHandsBackToIdleWithoutASnap() {
        WeaponViewController action = activated();
        for (int tick = 0; tick < 20; tick++) {
            step(action);
        }
        assertTrue(action.playReload(pack, definition, "anim.test.action_neutral", 4.0));
        for (int tick = 0; tick < 10; tick++) {
            step(action);
        }
        WeaponPose beforeFinish = action.poseFor(pack, definition, 10, 0.0F);
        double beforeRoot = rootY(beforeFinish);
        assertEquals(-2.0, beforeFinish.bone("left_hand").position().y(), EPSILON,
                "the steady action still carries the idle-owned channel");

        action.finishReload(pack, definition);
        WeaponPose firstFrame = action.poseFor(pack, definition, 10, 0.0F);

        assertTrue(Math.abs(rootY(firstFrame) - beforeRoot) <= ROOT_TOLERANCE,
                "the return to idle must start from the pose that was on screen (" + beforeRoot + " -> "
                        + rootY(firstFrame) + ")");
        assertEquals(-2.0, firstFrame.bone("left_hand").position().y(), EPSILON,
                "the idle-owned channel must not jump when the action hands back");
    }

    // ---------------------------------------------------------------- fixture

    /** Advances one client tick and one rendered frame, returning the drawn pose. */
    private WeaponPose step(WeaponViewController controller) {
        controller.tick(pack, definition, 10, TICK);
        return controller.poseFor(pack, definition, 10, 0.0F);
    }

    private WeaponViewController activated() {
        WeaponViewController controller = new WeaponViewController();
        controller.activate(OWNER, pack, definition, 10);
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
                      "bones": { "base": { "position": { "0.0": [0, 0, 0], "2.0": [0, 0.8, 0] } },
                                 "left_hand": { "position": [1, -2, 0] } } },
                    "anim.test.idle_empty": { "loop": true, "animation_length": 2.0,
                      "bones": { "base": { "position": { "0.0": [0, 0, 0], "2.0": [0, -0.8, 0] } },
                                 "left_hand": { "position": [1, -2, 0] } } },
                    "anim.test.action_neutral": { "animation_length": 4.0,
                      "bones": { "base": { "position": [0, 0, 0] } } }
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
