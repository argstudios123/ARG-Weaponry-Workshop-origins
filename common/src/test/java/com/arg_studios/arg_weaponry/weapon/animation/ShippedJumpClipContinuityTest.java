package com.arg_studios.arg_weaponry.weapon.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * The shipped non-sprint jump clips must own the same bones and interpolation policy.
 *
 * <h2>The rifle twitch this guards against</h2>
 * <p>The M100's {@code jump_start} was the only jump clip in the project authored with plain (linear) keyframes and
 * without the {@code master_bolt}, {@code ads_offset} and {@code handle} channels that its own {@code jump_loop} and
 * {@code land} already animate. When the take-off handed over to the loop, those channels appeared in the movement pose for
 * the first time and were applied over the idle base in one frame, while the linear main curves joined the loop's
 * Catmull-Rom curves with a velocity break. The rifle visibly twitched at the handover. The shared shotgun library authors
 * the same channels and Catmull-Rom curves in all three clips, which is why the black shotgun was stable.</p>
 *
 * <p>The test reads the real animation documents through the real parser. It does not prescribe values; it asserts
 * ownership and interpolation consistency, so a re-export that drops a channel or writes a plain keyframe fails here rather
 * than only being caught by eye in game.</p>
 */
class ShippedJumpClipContinuityTest {

    private static final String PACK = "assets/arg_weaponry/weapon_packs/arg_default_pack/assets/";
    private static final String M100 = PACK
            + "arg_pack/animations/weapons/dmrs/m100_dmr/m100_dmr.animation.json";
    private static final String SHOTGUN_LIBRARY = PACK
            + "arg_pack/default_animations/weapons/shotguns/default_walking.animation.json";

    private static final List<String> NON_SPRINT_JUMP = List.of(
            "anim.model.jump_start", "anim.model.jump_loop", "anim.model.land");

    @Test
    void theRifleJumpClipsOwnTheSameChannels() throws Exception {
        AnimationFile animations = parse(M100, "animations/weapons/dmrs/m100_dmr/m100_dmr");
        assertContinuity(animations, "M100 DMR");
    }

    @Test
    void theSharedShotgunJumpClipsOwnTheSameChannels() throws Exception {
        AnimationFile animations = parse(SHOTGUN_LIBRARY, "default_animations/weapons/shotguns/default_walking");
        assertContinuity(animations, "shared shotgun library");
    }

    private static void assertContinuity(AnimationFile animations, String label) {
        Set<String> expected = channels(require(animations, NON_SPRINT_JUMP.get(0), label));
        for (String clip : NON_SPRINT_JUMP.subList(1, NON_SPRINT_JUMP.size())) {
            assertEquals(expected, channels(require(animations, clip, label)),
                    label + ": '" + clip + "' must own exactly the same bone/channel set as '"
                            + NON_SPRINT_JUMP.get(0) + "' so the handover cannot introduce a channel");
        }
        BedrockAnimation start = require(animations, NON_SPRINT_JUMP.get(0), label);
        assertCatmullRom(start, label);
        for (String clip : NON_SPRINT_JUMP) {
            Set<String> owned = channels(require(animations, clip, label));
            for (String arm : List.of("right_hand", "left_hand", "Right_arm_with_rifle")) {
                assertFalse(owned.stream().anyMatch(channel -> channel.startsWith(arm + ":")),
                        label + ": '" + clip + "' must not animate the arm/hand bone '" + arm
                                + "'; the movement overlay owns weapon motion, the base clip owns the hands");
            }
        }
    }

    private static BedrockAnimation require(AnimationFile animations, String clip, String label) {
        BedrockAnimation animation = animations.animation(clip);
        assertNotNull(animation, label + " has no animation '" + clip + "'");
        return animation;
    }

    /**
     * @return every animated bone/channel pair, for example {@code main:rotation} or {@code ads_offset:position}
     */
    private static Set<String> channels(BedrockAnimation animation) {
        Set<String> result = new LinkedHashSet<>();
        for (var entry : animation.bones().entrySet()) {
            BoneAnimation bone = entry.getValue();
            if (bone.rotation() != null) {
                result.add(entry.getKey() + ":rotation");
            }
            if (bone.position() != null) {
                result.add(entry.getKey() + ":position");
            }
            if (bone.scale() != null) {
                result.add(entry.getKey() + ":scale");
            }
        }
        return result;
    }

    /** Every keyframed channel of the take-off must use the same interpolation as the loop it hands over to. */
    private static void assertCatmullRom(BedrockAnimation animation, String label) {
        int keyframed = 0;
        for (var entry : animation.bones().entrySet()) {
            BoneAnimation bone = entry.getValue();
            for (AnimationChannel channel : new AnimationChannel[]{
                    bone.rotation(), bone.position(), bone.scale()}) {
                if (!(channel instanceof AnimationChannel.Keyframed frames)) {
                    continue;
                }
                keyframed++;
                for (Keyframe frame : frames.keyframes()) {
                    assertEquals(LerpMode.CATMULLROM, frame.lerpMode(),
                            label + ": '" + animation.name() + "' '" + entry.getKey()
                                    + "' at " + frame.timeSeconds() + "s is not Catmull-Rom; a linear take-off "
                                    + "would break velocity at the loop handover");
                }
            }
        }
        assertTrue(keyframed > 0, label + ": the take-off has no keyframed channels to check");
    }

    private static AnimationFile parse(String resource, String identity) throws Exception {
        JsonElement root;
        try (InputStream stream = ShippedJumpClipContinuityTest.class.getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(stream, "the shipped resource " + resource + " is not on the test classpath");
            root = JsoncReader.parse(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
        }
        assertTrue(root.isJsonObject(), resource + " must be a JSON object");
        JsonObject document = root.getAsJsonObject();
        ValidationReport report = new ValidationReport();
        AnimationFile animations = BedrockAnimationParser.parse("arg_default_pack",
                new ResourceId("arg_pack", identity), resource, document, report);
        assertNotNull(animations, resource + " did not parse");
        assertFalse(report.hasErrors(), resource + " must parse without errors");
        return animations;
    }
}
