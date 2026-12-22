package com.arg_studios.arg_weaponry.attachment;

import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.LEFT;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.distance;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.weapon.animation.BoneInfluence;
import com.arg_studios.arg_weaponry.weapon.animation.SampledBone;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import com.arg_studios.arg_weaponry.weapon.grip.ArmPoseComposition;
import com.arg_studios.arg_weaponry.weapon.grip.GripPoseBlend;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

/**
 * The grip pose IK while the Attachments screen plays its own clips.
 *
 * <h2>The failure this reproduces</h2>
 * <p>The screen's start/loop/end clips animate the gun, and the first-person pass draws them through the weapon's grip
 * runtime. Two things used to take the support hand off the grip while they play: the screen switched the grip off
 * ({@code gripAllowed = false}), which left {@code ArmPoseComposition} with no base to give the arm and made it fall back
 * to the weapon's rest pose - the default position beside the magazine - and the screen clips' arm coverage made the
 * composition <em>yield</em> the arm to the clip's authored hand frame, which on the shipped clips sits many units away
 * from the weapon.</p>
 *
 * <p>These assertions use the shipped M100 DMR, its shipped screen clips and its shipped skeleton grip, and mirror what
 * the grip runtime does with the screen pose: the base is solved against the pose being drawn, the clip contributes no
 * arm channel, and the attachment's own blend ramp decides the weight.</p>
 */
class AttachmentScreenGripPoseTest {

    private static final String START = "anim.model.attachments_screen_position_start";
    private static final String LOOP = "anim.model.attachments_screen_position_loop";
    private static final String END = "anim.model.attachments_screen_position_end";
    private static final String IDLE = "anim.model.idle";
    private static final double BLEND = 0.2;

    /** @return the pose the grip runtime draws for a screen clip: IK base, no arm coverage, grip fully applied */
    private static WeaponPose withTheGrip(ArmCompositionFixture fixture, String clip, double seconds) {
        WeaponPose drawn = fixture.sample(clip, seconds);
        return fixture.compose(drawn, BoneInfluence.NONE, fixture.base(drawn), null, 0.0F, 1.0F);
    }

    /** The support hand keeps holding the grip through the whole sequence, riding the gun's animated pose. */
    @Test
    void theGripPoseKeepsTheHandOnTheGripThroughTheScreenClips(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        int checked = 0;
        for (String clip : new String[] {START, LOOP, END}) {
            double length = fixture.animations.animations().get(clip).lengthSeconds();
            for (double fraction : new double[] {0.0, 0.2, 0.45, 0.7, 0.93, 1.0}) {
                double seconds = Math.min(length - 0.01, length * fraction);
                fixture.assertPalmOnPosedLocator(withTheGrip(fixture, clip, seconds),
                        clip + " at " + seconds + "s keeps the support hand on the grip the gun carries");
                checked++;
            }
        }
        assertTrue(checked >= 18, "every clip of the sequence had to be checked");
    }

    /** The hand follows the gun: the grip locator of the screen's own pose is where the palm is put. */
    @Test
    void theHandFollowsTheGunThroughTheClip(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        WeaponPose rest = withTheGrip(fixture, START, 0.0);
        WeaponPose moved = withTheGrip(fixture, START, 0.2);
        fixture.assertPalmOnPosedLocator(rest, "and the hand is on the grip on the first frame");
        fixture.assertPalmOnPosedLocator(moved, "and still on it once the gun has moved");
        assertTrue(fixture.palm(rest).distance(fixture.palm(moved)) > 0.1F,
                "the palm moved with the gun instead of staying at a fixed model position");
        assertTrue(distance(moved.bone(LEFT).position(), fixture.reference().bone(LEFT).position()) > 0.1F,
                "and the drawn arm is not the weapon's rest pose beside the magazine");
    }

    /** The clip still owns every bone that is not a player arm, so the screen's own weapon animation is untouched. */
    @Test
    void theClipStillOwnsTheWeaponWhileTheGripOwnsTheArm(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        WeaponPose authored = fixture.sample(LOOP, 1.4);
        WeaponPose drawn = withTheGrip(fixture, LOOP, 1.4);
        for (String bone : new String[] {"base", "handle", "master_bolt", "ads_offset"}) {
            SampledBone fromClip = authored.bone(bone);
            if (fromClip == null) {
                continue;
            }
            SampledBone inDrawn = drawn.bone(bone);
            assertNotNull(inDrawn, bone + " is still in the drawn pose");
            ArmCompositionFixture.assertNear(fromClip.position(), inDrawn.position(), 1.0E-6,
                    bone + " keeps the clip's authored position");
            ArmCompositionFixture.assertSameRotation(
                    ArmCompositionFixture.rotationMatrix(fixture.weapon.bone(bone), fromClip.rotation()),
                    ArmCompositionFixture.rotationMatrix(fixture.weapon.bone(bone), inDrawn.rotation()),
                    bone + " keeps the clip's authored rotation");
        }
    }

    /**
     * Why the screen clips' arm coverage is not handed to the composition: with it, the authored hand frame wins and the
     * support hand leaves the grip - the regression this fix closes.
     */
    @Test
    void theClipsArmCoverageIsWhatPullsTheHandOffTheGrip(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        WeaponPose authored = fixture.sample(LOOP, 0.5);
        WeaponPose withCoverage = fixture.compose(authored, fixture.screenInfluence(LOOP, 0.5, false),
                fixture.base(authored), null, 0.0F, 1.0F);
        assertTrue(fixture.palm(withCoverage).distance(fixture.posedLocator(withCoverage)) > 1.0F,
                "yielding the arm to the clip's authored hands takes the support hand off the grip");
        fixture.assertPalmOnPosedLocator(withTheGrip(fixture, LOOP, 0.5),
                "and not yielding it keeps the hand on the grip");
    }

    /** The attachment's own blend_in / blend_out is the ramp, so the grip never snaps in or out. */
    @Test
    void theAttachmentBlendInAndBlendOutKeepTheGripSmooth(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        WeaponPose authored = fixture.sample(LOOP, 0.5);
        WeaponPose base = fixture.base(authored);
        GripPoseBlend blend = new GripPoseBlend();

        // A grip installed while the screen is open fades in over its own blend_in.
        float halfway = blend.advance(BLEND / 2.0, true, BLEND, BLEND);
        assertTrue(halfway > 0.0F && halfway < 1.0F, "the grip blends in instead of snapping: " + halfway);
        assertEquals(1.0F, blend.advance(BLEND, true, BLEND, BLEND), 1.0E-6F, "and reaches full weight");

        // While the screen's clips play the grip stays wanted, so the weight never leaves one: nothing can step.
        for (int tick = 0; tick < 6; tick++) {
            assertEquals(1.0F, blend.advance(0.05, true, BLEND, BLEND), 1.0E-6F,
                    "the weight stays at one for the whole screen sequence");
        }

        // A grip removed during the screen fades out over its blend_out instead of cutting the arm free.
        float fadingOut = blend.advance(BLEND / 2.0, false, BLEND, BLEND);
        assertTrue(fadingOut > 0.0F && fadingOut < 1.0F, "the grip blends out instead of snapping: " + fadingOut);
        assertEquals(0.0F, blend.advance(BLEND, false, BLEND, BLEND), 1.0E-6F, "and reaches zero");

        // Mid-fade the arm is between the pose being drawn and the grip, never a third pose.
        WeaponPose composed = ArmPoseComposition.compose(fixture.weapon, authored, fixture.reference(), base, null,
                BoneInfluence.NONE, 0.0F, 0.5F);
        Vec3 authoredPosition = authored.bone(LEFT).position();
        Vec3 gripPosition = base.bone(LEFT).position();
        ArmCompositionFixture.assertNear(
                new Vec3((authoredPosition.x() + gripPosition.x()) * 0.5F,
                        (authoredPosition.y() + gripPosition.y()) * 0.5F,
                        (authoredPosition.z() + gripPosition.z()) * 0.5F),
                composed.bone(LEFT).position(), 1.0E-2,
                "mid-fade the arm is between the authored frame and the grip");
    }

    /** Once the closing clip has finished, the gameplay pose is composed exactly as it is without the screen. */
    @Test
    void afterTheEndAnimationEverythingWorksAsBefore(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        WeaponPose endLast = withTheGrip(fixture, END, 0.45);
        fixture.assertPalmOnPosedLocator(endLast, "the closing clip's last frame still holds the grip");

        WeaponPose gameplayAuthored = fixture.sample(IDLE, 0.0);
        WeaponPose gameplay = fixture.compose(gameplayAuthored, fixture.influence(IDLE, 0.0),
                fixture.base(gameplayAuthored), null, 0.0F, 1.0F);
        fixture.assertPalmOnPosedLocator(gameplay, "and the gameplay idle holds the same grip afterwards");

        // Both frames hold the grip of their own gun pose: the hand-over cannot leave the hand anywhere else.
        assertTrue(distance(endLast.bone(LEFT).position(), fixture.reference().bone(LEFT).position()) > 0.1F,
                "the closing clip's drawn arm is the IK base, not the weapon's rest pose");
        assertTrue(distance(gameplay.bone(LEFT).position(), fixture.reference().bone(LEFT).position()) > 0.1F,
                "and so is the gameplay pose that follows it");
    }
}
