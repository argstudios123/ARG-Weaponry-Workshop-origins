package com.arg_studios.arg_weaponry.client.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.weapon.animation.WeaponAnimationCache;
import com.arg_studios.arg_weaponry.client.render.WeaponDisplayCache;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.pack.ContentPackSource;
import com.arg_studios.arg_weaponry.pack.PackMetadata;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.arg_studios.arg_weaponry.weapon.WeaponType;
import com.arg_studios.arg_weaponry.weapon.animation.ChannelKind;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * The grip composition reads the authored ownership at the same clip time as the pose it composes.
 *
 * <h2>The failure this reproduces</h2>
 * <p>{@code WeaponViewController#poseFor} converts a partial tick into a sub-tick offset in <em>seconds</em>, but the
 * ownership query used to be handed the raw fraction as if it were seconds. The two vehicles disagree by up to the clip
 * controller's sampling cap, so a track that starts or ends inside that window was reported with the wrong ownership for a
 * frame whose pose is plainly mid-animation: the drawn arm then fell back to the grip base for that frame and was pulled back
 * on the next one - a one-frame twitch that only appears with an attachment installed.</p>
 */
class InfluenceSamplingTimeTest {

    private static final String NAMESPACE = "testpack";
    private static final String IDLE = "anim.test.idle";
    private static final double TICK = 0.05;
    private static final double LOOP_LENGTH = 0.5;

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
        write("assets/" + NAMESPACE + "/animations/test/anim.animation.json", """
                {
                  "format_version": "1.8.0",
                  "animations": {
                    "anim.test.idle": {
                      "loop": true,
                      "animation_length": 0.5,
                      "bones": {
                        "left_hand": {
                          "position": {"0.06": [0, 0, 0], "0.3": [2, 0, 0]}
                        }
                      }
                    }
                  }
                }
                """);
        pack = new ContentPack(NAMESPACE, ContentPackSource.BUNDLED,
                new PackMetadata(null, null, null, NAMESPACE, null, null), root, List.of(NAMESPACE));
        definition = definition();
    }

    @Test
    void theOwnershipIsReadAtThePoseTimeNotOneSecondAhead() {
        WeaponViewController controller = activated();
        // A sub-tick offset near the end of a tick lands 45 ms into the loop, just inside the edge of a track that starts at
        // 60 ms; the raw fraction would be read 90 ms into the loop, past that edge.
        float partialTick = 0.9F;
        WeaponPose pose = controller.poseFor(pack, definition, 10, partialTick);
        assertTrue(pose != null && pose.bone("left_hand") != null, "the idle clip drives the support arm");

        float coverage = controller.influenceAtPartialTick(partialTick).weight("left_hand", ChannelKind.POSITION);
        float atPoseTime = controller.influence(partialTick * TICK).weight("left_hand", ChannelKind.POSITION);
        assertEquals(atPoseTime, coverage, 1.0E-6F,
                "the ownership is sampled at the same clip time the pose was sampled at");
        assertTrue(coverage > 0.5F,
                "45 ms into a loop whose authored track starts at 60 ms the clip already owns most of the arm, but the "
                        + "query reported " + coverage);

        // The fraction read as seconds lands past the track's edge and reports a different ownership: that disagreement is
        // what used to pull the arm towards the grip base for a single frame.
        float rawFraction = controller.influence(partialTick).weight("left_hand", ChannelKind.POSITION);
        assertTrue(Math.abs(rawFraction - coverage) > 0.05F,
                "the raw partial tick is read at a different clip time (" + rawFraction + " against " + coverage
                        + "), which is the defect this pins");
    }

    private WeaponViewController activated() {
        WeaponViewController controller = new WeaponViewController();
        controller.activate(new WeaponViewController.Owner(3, "testpack:test_weapon"), pack, definition, 10);
        return controller;
    }

    private void write(String path, String content) throws Exception {
        Path file = root.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
    }

    private WeaponDefinition definition() {
        ResourceId display = new ResourceId(NAMESPACE, "test/weapon");
        return new WeaponDefinition(
                display,
                new ResourceId(NAMESPACE, "test_weapon"),
                "testpack:test_weapon",
                "test_weapon",
                WeaponType.GUN,
                display,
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
                List.of(new WeaponDefinition.AnimationSelection(IDLE, LOOP_LENGTH, null)),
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
