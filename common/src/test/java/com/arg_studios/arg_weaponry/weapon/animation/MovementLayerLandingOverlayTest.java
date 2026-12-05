package com.arg_studios.arg_weaponry.weapon.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import com.google.gson.JsonElement;

/**
 * The landing reaction must behave like every other overlay: it may only animate the channels its own clip animates.
 *
 * <h2>The idle-jump twitch this pins</h2>
 * <p>The shipped landing clips animate {@code base} only, while the weapon's idle clip also drives the hand channels, the
 * {@code ads_offset} bone and the bolt. The reaction's release used to blend the landing sample against the <em>whole</em>
 * ground pose; {@link WeaponPoseBlend#blend} materialises every channel of the union and fills a channel that one side does
 * not animate with its identity value. The layer pose therefore carried {@code left_hand = (0, 0, 0)} for the release and
 * the controller applied it at full weight, so at the end of every landing the arms snapped towards their rest pose and slid
 * back - the twitch reported on an idle jump, where nothing else masks it.</p>
 *
 * <p>The test drives the movement layer with the real shipped jump/land clips and a base pose that has an animated hand, so
 * the assertion is about the pose a renderer would compose, not about a flag. It fails on the old release path (the hand is
 * present with a near-identity value) and passes when the reaction either leaves the channel alone or keeps the base value.</p>
 */
class MovementLayerLandingOverlayTest {

    private static final double TICK = 0.05;

    /** The hand offset of the base pose: far from the identity, so a channel reset is unmistakable. */
    private static final Vec3 HAND = new Vec3(1.0F, 2.0F, 3.0F);

    @Test
    void theLandingReactionNeverReplacesAChannelItsClipDoesNotAnimate() throws Exception {
        MovementLayer layer = new MovementLayer();
        layer.bind(parse());
        WeaponPose base = basePose();

        // Stand, jump (rising then falling) and land: a complete idle jump.
        for (int tick = 0; tick < 8; tick++) {
            layer.update(MovementState.STILL, TICK, true, 1.0, false, false, base);
        }
        for (int tick = 0; tick < 5; tick++) {
            layer.update(airborne(0.42), TICK, true, 1.0, false, false, base);
            assertHandUntouched(layer, "take-off");
        }
        for (int tick = 0; tick < 6; tick++) {
            layer.update(airborne(0.0), TICK, true, 1.0, false, false, base);
            assertHandUntouched(layer, "airborne");
        }
        double settled = Double.NaN;
        for (int tick = 0; tick < 22; tick++) {
            layer.update(MovementState.STILL, TICK, true, 1.0, false, false, base);
            assertHandUntouched(layer, "landing (tick " + tick + ")");
            double y = rootY(layer);
            if (!Double.isNaN(y)) {
                settled = y;
            }
        }

        // The base bone is still owned by the reaction: the jump dips it and the landing settles it back.
        assertEquals(0.0, settled, 0.02, "the landing settles the base bone back onto the ground pose");
    }

    @Test
    void theLandingReactionStillDrivesTheChannelItOwns() throws Exception {
        MovementLayer layer = new MovementLayer();
        layer.bind(parse());
        WeaponPose base = basePose();
        for (int tick = 0; tick < 8; tick++) {
            layer.update(MovementState.STILL, TICK, true, 1.0, false, false, base);
        }
        for (int tick = 0; tick < 11; tick++) {
            layer.update(airborne(tick < 5 ? 0.42 : 0.0), TICK, true, 1.0, false, false, base);
        }
        double lowest = 0.0;
        for (int tick = 0; tick < 10; tick++) {
            layer.update(MovementState.STILL, TICK, true, 1.0, false, false, base);
            lowest = Math.min(lowest, rootY(layer));
        }
        assertTrue(lowest < -0.5, "the landing clip's dip still plays (lowest " + lowest + ")");
    }

    private static void assertHandUntouched(MovementLayer layer, String phase) {
        WeaponPose pose = layer.pose(0.0);
        if (pose == null) {
            return;
        }
        SampledBone hand = pose.bone("left_hand");
        if (hand == null) {
            return;
        }
        assertNotNull(hand.position(), phase + ": the hand channel carries a position");
        assertEquals(HAND.x(), hand.position().x(), 1.0E-4, phase + ": the hand x is never reset");
        assertEquals(HAND.y(), hand.position().y(), 1.0E-4, phase + ": the hand y is never reset");
        assertEquals(HAND.z(), hand.position().z(), 1.0E-4, phase + ": the hand z is never reset");
    }

    private static double rootY(MovementLayer layer) {
        WeaponPose pose = layer.pose(0.0);
        // The base pose in this test has a zero root, so the composed pose equals the layer's own root; when the layer has
        // finished (it contributes nothing) the composed root is the base's, i.e. zero.
        return pose == null || pose.bone("base") == null || pose.bone("base").position() == null
                ? 0.0 : pose.bone("base").position().y();
    }

    private static WeaponPose basePose() {
        return new WeaponPose("anim.model.idle", 0.0,
                Map.of("base", new SampledBone("base", Vec3.ZERO, Vec3.ZERO, null),
                        "left_hand", new SampledBone("left_hand", new Vec3(10.0F, 20.0F, 30.0F), HAND, null)),
                List.of());
    }

    private static MovementState airborne(double verticalVelocity) {
        return MovementState.of(0.0, 0.0, false, true, LocomotionIntent.NONE, verticalVelocity);
    }

    private static AnimationFile parse() throws Exception {
        String resource = "assets/arg_weaponry/weapon_packs/arg_default_pack/assets/arg_pack/"
                + "default_animations/weapons/assault_rifles/rifle_default_anims.animation.json";
        InputStream stream = MovementLayerLandingOverlayTest.class.getClassLoader().getResourceAsStream(resource);
        String text;
        if (stream != null) {
            text = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } else {
            Path path = Path.of("src/main/resources", resource);
            if (!Files.exists(path)) {
                path = Path.of("common/src/main/resources", resource);
            }
            text = Files.readString(path, StandardCharsets.UTF_8);
        }
        JsonElement root = JsoncReader.parse(text);
        ValidationReport report = new ValidationReport();
        return BedrockAnimationParser.parse("arg_default_pack",
                new ResourceId("arg_pack", "landing_overlay"), resource, root.getAsJsonObject(), report);
    }
}
