package com.arg_studios.arg_weaponry.client.camera;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.animation.AttachmentScreenTimeline;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.animation.AnimationFile;
import com.arg_studios.arg_weaponry.weapon.animation.BedrockAnimation;
import com.arg_studios.arg_weaponry.weapon.animation.BedrockAnimationParser;
import com.arg_studios.arg_weaponry.weapon.animation.SampledBone;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

/**
 * Any animation the Attachments Menu plays drives the camera through its {@code camera} bone.
 *
 * <p>The regression this pins is the pose-source split: the first-person pass drew the menu's pose while the camera hook
 * read the gameplay pose, so a camera-bone animation authored into the menu's clips moved the weapon and left the camera
 * still. These tests run the real {@link AttachmentScreenTimeline} against synthetic clips whose names are deliberately
 * arbitrary - proving the camera follows the pose the menu produces rather than a hardcoded list of clip names - and
 * assert that opening, closing and resetting blend the camera back to vanilla instead of leaving a tilt behind.</p>
 */
class AttachmentScreenCameraTest {

    /** The gameplay pose never carries a camera bone in these runs, so any camera motion comes from the menu pose. */
    private static final WeaponPose GAMEPLAY = new WeaponPose("anim.gameplay", 0.0,
            Map.of("base", new SampledBone("base", Vec3.ZERO, null, null)), List.of());

    private static final ModelBone CAMERA = new ModelBone(CameraBoneAnimation.CAMERA_BONE, "base",
            Vec3.ZERO, Vec3.ZERO, List.of(), List.of());
    private static final ModelBone BASE = new ModelBone("base", null,
            Vec3.ZERO, Vec3.ZERO, List.of(), List.of(CAMERA));
    private static final WeaponModel MODEL = new WeaponModel(new ResourceId("test", "model/camera_screen"),
            "geometry.test", "1.12.0", 128, 128, List.of(BASE, CAMERA), List.of(BASE), 0, 0);

    @Test
    void openingBlendsFromTheGameplayPoseIntoTheMenuCamera() throws Exception {
        AttachmentScreenTimeline timeline = new AttachmentScreenTimeline();
        timeline.setFadeSeconds(0.2);
        assertTrue(timeline.open(cameraClip("anim.opening", 0.0F, 12.0F, 0.4F),
                cameraClip("anim.loop", 8.0F, 8.0F, 1.0F), null), "the menu owns the main hand");

        WeaponPose first = timeline.pose(GAMEPLAY, 0.0);
        assertNotNull(first, "the first frame draws the gameplay pose as the fade source");
        assertNull(CameraBoneAnimation.compute(MODEL, first),
                "opening starts with no camera offset, not with a jump to the authored rotation");

        timeline.tick(0.1);
        WeaponPose blended = timeline.pose(GAMEPLAY, 0.0);
        assertNotNull(blended, "the opening fade is drawing");
        CameraTransform opening = CameraBoneAnimation.compute(MODEL, blended);
        assertNotNull(opening, "the menu's camera-bone animation drives the camera while opening");
        assertTrue(opening.hasRotation(), "and the authored rotation is actually applied");
    }

    @Test
    void anyMenuAnimationNameDrivesTheCamera() throws Exception {
        // The loop clip has no reserved name at all: the camera must follow whatever clip the menu timeline returns.
        String futureName = "anim.vendor.future_screen_idle";
        BedrockAnimation loop = cameraClip(futureName, 8.0F, 8.0F, 1.0F);
        AttachmentScreenTimeline timeline = new AttachmentScreenTimeline();
        timeline.setFadeSeconds(0.05);
        assertTrue(timeline.open(null, loop, null), "a loop on its own still drives the screen pose");

        timeline.pose(GAMEPLAY, 0.0); // the first drawn frame starts the opening fade
        timeline.tick(0.05);
        WeaponPose pose = timeline.pose(GAMEPLAY, 0.0);
        assertNotNull(pose, "the menu draws its pose");
        assertEquals(futureName, pose.animationName(), "and the pose really is that future clip");
        CameraTransform transform = CameraBoneAnimation.compute(MODEL, pose);
        assertNotNull(transform, "the camera reads the camera bone from any menu animation by its pose, not by its name");
        assertTrue(transform.hasRotation(), "and applies its rotation");

        // The optional per-slot pose is another clip the screen may play; it follows the same pose-driven path.
        String slotName = "anim.vendor.future_slot_pose";
        BedrockAnimation slot = cameraClip(slotName, 5.0F, 5.0F, 0.5F);
        assertTrue(timeline.playSlot(slot), "the slot pose plays");
        timeline.tick(0.05);
        WeaponPose slotPose = timeline.pose(GAMEPLAY, 0.0);
        assertNotNull(slotPose, "the slot pose is drawn");
        assertEquals(slotName, slotPose.animationName(), "and it is the arbitrary slot clip");
        CameraTransform slotTransform = CameraBoneAnimation.compute(MODEL, slotPose);
        assertNotNull(slotTransform, "the slot pose's camera bone drives the camera too");
        assertTrue(slotTransform.hasRotation(), "and rotates the view");
    }

    @Test
    void aMenuAnimationWithoutACameraBoneLeavesTheCameraAlone() throws Exception {
        BedrockAnimation noCamera = ArmOnlyClip.create("anim.vendor.no_camera",
                "{\"loop\": true, \"animation_length\": 1.0, "
                        + "\"bones\": {\"base\": {\"rotation\": [0, 0, 0]}}}");
        AttachmentScreenTimeline timeline = new AttachmentScreenTimeline();
        timeline.setFadeSeconds(0.05);
        assertTrue(timeline.open(null, noCamera, null), "the menu still owns the weapon pose");
        timeline.tick(0.05);
        WeaponPose pose = timeline.pose(GAMEPLAY, 0.0);
        assertNotNull(pose, "the menu pose is drawn");
        assertNull(CameraBoneAnimation.compute(MODEL, pose),
                "without a camera bone the menu pose must leave the level camera untouched");
    }

    @Test
    void closingAndResettingReleaseTheCameraWithoutLeavingATilt() throws Exception {
        AttachmentScreenTimeline timeline = new AttachmentScreenTimeline();
        timeline.setFadeSeconds(0.2);
        assertTrue(timeline.open(null, cameraClip("anim.loop", 8.0F, 8.0F, 1.0F), null),
                "the menu owns the main hand");
        timeline.pose(GAMEPLAY, 0.0); // the first drawn frame starts the opening fade
        for (int tick = 0; tick < 4; tick++) {
            timeline.tick(0.05);
            timeline.pose(GAMEPLAY, 0.0);
        }
        WeaponPose live = timeline.pose(GAMEPLAY, 0.0);
        CameraTransform liveTransform = CameraBoneAnimation.compute(MODEL, live);
        assertNotNull(liveTransform, "the loop drives the camera");
        assertTrue(liveTransform.hasRotation(), "with a real tilt");

        // No closing clip: the hand-off blends from the last screen pose back to the current gameplay pose.
        timeline.close();
        assertEquals(AttachmentScreenTimeline.State.HANDOFF, timeline.state(),
                "closing without a closing clip hands the pose straight back");
        WeaponPose atClose = timeline.pose(GAMEPLAY, 0.0);
        CameraTransform start = CameraBoneAnimation.compute(MODEL, atClose);
        assertNotNull(start, "the hand-off starts from the screen pose");
        double startAngle = angleDegrees(start);
        assertTrue(startAngle > 0.0, "the hand-off has a camera rotation to blend away");

        timeline.tick(0.1);
        WeaponPose middle = timeline.pose(GAMEPLAY, 0.0);
        CameraTransform mid = CameraBoneAnimation.compute(MODEL, middle);
        assertTrue(mid == null || angleDegrees(mid) < startAngle,
                "the hand-off eases the camera back instead of cutting the tilt");

        timeline.tick(0.1);
        assertFalse(timeline.isActive(), "the hand-off finishes and releases the pose");
        assertNull(timeline.pose(GAMEPLAY, 0.0),
                "once released the camera falls back to the gameplay pose, which has no camera offset");

        // A weapon switch calls stop() (AttachmentClient#clientTick reset); it must release the camera immediately.
        assertTrue(timeline.open(null, cameraClip("anim.loop", 8.0F, 8.0F, 1.0F), null),
                "the menu starts again");
        timeline.pose(GAMEPLAY, 0.0); // start the opening fade
        timeline.tick(0.05);
        assertNotNull(CameraBoneAnimation.compute(MODEL, timeline.pose(GAMEPLAY, 0.0)),
                "the new screen pose drives the camera");
        timeline.stop();
        assertFalse(timeline.isActive(), "switching items stops the menu timeline");
        assertNull(timeline.pose(GAMEPLAY, 0.0),
                "and the camera returns to the gameplay pose instead of keeping the old tilt");
    }

    /** @return the rotation angle of a camera transform, in degrees; identity is zero */
    private static double angleDegrees(CameraTransform transform) {
        double w = Math.min(1.0, Math.abs(transform.rotationW()));
        return Math.toDegrees(2.0 * Math.acos(w));
    }

    private static BedrockAnimation cameraClip(String name, float fromY, float toY, float lengthSeconds)
            throws Exception {
        return ArmOnlyClip.create(name, String.format(java.util.Locale.ROOT,
                "{\"animation_length\": %s, "
                        + "\"bones\": {\"camera\": {\"rotation\": {\"0.0\": [0, %s, 0], \"%s\": [0, %s, 0]}}}}",
                lengthSeconds, fromY, lengthSeconds, toY));
    }

    /** Parses a synthetic clip exactly like the shipped animation documents are parsed. */
    private static final class ArmOnlyClip {

        private ArmOnlyClip() {
        }

        static BedrockAnimation create(String name, String json) throws Exception {
            JsonObject root = JsoncReader.parse("{\"animations\": {\"" + name + "\": " + json + "}}")
                    .getAsJsonObject();
            AnimationFile file = BedrockAnimationParser.parse("test", new ResourceId("test", "synthetic/" + name),
                    "synthetic", root, new ValidationReport());
            BedrockAnimation clip = file.animations().get(name);
            assertNotNull(clip, "the synthetic clip parses: " + name);
            return clip;
        }
    }
}
