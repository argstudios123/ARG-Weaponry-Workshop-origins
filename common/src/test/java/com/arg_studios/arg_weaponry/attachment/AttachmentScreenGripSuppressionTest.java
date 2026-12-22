package com.arg_studios.arg_weaponry.attachment;

import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.LEFT;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.distance;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.AttachmentScreenGuard;
import com.arg_studios.arg_weaponry.weapon.animation.BoneInfluence;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import com.arg_studios.arg_weaponry.weapon.grip.GripPoseBlend;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

/**
 * The Attachments screen's ownership of the held weapon's pose: while it is open - and while its closing clip and
 * hand-off are still running - the support arm must use its ordinary authored pose instead of attaching to an installed
 * grip's locator; once it has closed the grip must blend back in.
 *
 * <p>These assertions use the shipped M100 DMR, its shipped skeleton grip and its shipped attachment-screen clips. They
 * mirror what {@code GripPoseRuntime} does with the gate: the grip pose is "wanted" exactly when the screen does not own
 * the pose, the shared {@link GripPoseBlend} ramp takes the weight there, and the composed arm is the authored frame at
 * weight zero and back on the locator at weight one.</p>
 */
class AttachmentScreenGripSuppressionTest {

    private static final double BLEND = 0.2;
    private static final String SCREEN_START = "anim.model.attachments_screen_position_start";
    private static final String IDLE = "anim.model.idle";

    @Test
    void theScreenOwnsThePoseWhileOpenAndWhileItsClosingHandOffRuns() {
        assertTrue(AttachmentScreenGuard.ownsHeldWeaponPose(true, false), "the open screen owns the pose");
        assertTrue(AttachmentScreenGuard.ownsHeldWeaponPose(true, true), "and while its own clips run");
        assertTrue(AttachmentScreenGuard.ownsHeldWeaponPose(false, true),
                "after dismissal the closing clip and hand-off still own the pose");
        assertFalse(AttachmentScreenGuard.ownsHeldWeaponPose(false, false),
                "once closed and handed back, the gameplay pose owns the hand again");
    }

    @Test
    void anOpenScreenLeavesTheSupportArmOnTheAuthoredPose(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        WeaponPose authored = fixture.sample(SCREEN_START, 0.0);
        BoneInfluence influence = fixture.screenInfluence(SCREEN_START, 0.0, true);
        WeaponPose base = fixture.base(authored);
        GripPoseBlend blend = new GripPoseBlend();

        // Closed gameplay first: the grip is wanted and reaches full weight.
        float closed = blend.advance(1.0, !AttachmentScreenGuard.ownsHeldWeaponPose(false, false), BLEND, BLEND);
        assertEquals(1.0F, closed, 1.0E-6F);

        // The screen opens: the grip is no longer wanted, so the shared ramp takes it to zero.
        float open = blend.advance(1.0, !AttachmentScreenGuard.ownsHeldWeaponPose(true, false), BLEND, BLEND);
        assertEquals(0.0F, open, 1.0E-6F, "an open screen wants no grip pose");
        WeaponPose drawn = fixture.compose(authored, influence, base, null, 0.0F, open);
        assertSame(authored, drawn, "at weight zero the authored pose is handed through untouched");
        Vec3 reference = fixture.reference().bone(LEFT).position();
        Vec3 authoredPos = authored.bone(LEFT) == null || authored.bone(LEFT).position() == null
                ? reference : authored.bone(LEFT).position();
        assertTrue(distance(authoredPos, base.bone(LEFT).position()) > 1.0F,
                "the authored support-hand pose is not the grip locator: the arm is not attached to the grip");

        // Dismissing the screen still plays the closing clip and hand-off: the grip stays off until they finish.
        float closing = blend.advance(1.0, !AttachmentScreenGuard.ownsHeldWeaponPose(false, true), BLEND, BLEND);
        assertEquals(0.0F, closing, 1.0E-6F, "the closing hand-off still owns the pose");
    }

    @Test
    void closingTheScreenBlendsTheGripBackInInsteadOfSticking(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        WeaponPose authored = fixture.sample(IDLE, 0.0);
        BoneInfluence influence = fixture.influence(IDLE, 0.0);
        WeaponPose base = fixture.base(authored);
        GripPoseBlend blend = new GripPoseBlend();

        // The screen was open, so the grip ramp sits at zero.
        blend.advance(1.0, !AttachmentScreenGuard.ownsHeldWeaponPose(true, false), BLEND, BLEND);
        assertEquals(0.0F, blend.weight(), 1.0E-6F);

        // Closed again: the grip ramps back in through the same blend.
        boolean wanted = !AttachmentScreenGuard.ownsHeldWeaponPose(false, false);
        float halfway = blend.advance(BLEND / 2.0, wanted, BLEND, BLEND);
        assertTrue(halfway > 0.0F && halfway < 1.0F, "the grip fades back in instead of snapping: " + halfway);
        float full = blend.advance(BLEND, wanted, BLEND, BLEND);
        assertEquals(1.0F, full, 1.0E-6F);
        WeaponPose restored = fixture.compose(authored, influence, base, null, 0.0F, full);
        fixture.assertPalmOnPosedLocator(restored,
                "after the screen closes the support hand holds the grip again");
    }

    @Test
    void anItemSwitchOrLeavingFirstPersonCannotStickTheSuppression(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        WeaponPose authored = fixture.sample(IDLE, 0.0);
        BoneInfluence influence = fixture.influence(IDLE, 0.0);
        WeaponPose base = fixture.base(authored);
        boolean closed = !AttachmentScreenGuard.ownsHeldWeaponPose(false, false);

        // A weapon that was drawn with the screen open has its ramp at zero. The player leaves first person or switches
        // items; when the hand is drawn again the state is simply read anew, so the existing ramp returns to the grip.
        GripPoseBlend drawnWhileOpen = new GripPoseBlend();
        drawnWhileOpen.advance(1.0, !AttachmentScreenGuard.ownsHeldWeaponPose(true, false), BLEND, BLEND);
        assertEquals(0.0F, drawnWhileOpen.weight(), 1.0E-6F);
        assertEquals(1.0F, drawnWhileOpen.advance(BLEND, closed, BLEND, BLEND), 1.0E-6F,
                "the decision is never latched, so returning to the hand restores the grip");

        // An item switch adopts a brand-new visual weapon, whose runtime starts empty; the closed state fills it at once.
        GripPoseBlend adoptedAfterSwitch = new GripPoseBlend();
        assertEquals(1.0F, adoptedAfterSwitch.advance(BLEND, closed, BLEND, BLEND), 1.0E-6F,
                "a newly adopted weapon applies the grip as soon as the screen is closed");
        fixture.assertPalmOnPosedLocator(fixture.compose(authored, influence, base, null, 0.0F,
                        adoptedAfterSwitch.weight()),
                "and its support hand lands on the grip locator");
    }
}
