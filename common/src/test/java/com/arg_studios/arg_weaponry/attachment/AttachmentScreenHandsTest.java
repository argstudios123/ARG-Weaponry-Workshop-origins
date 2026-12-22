package com.arg_studios.arg_weaponry.attachment;

import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.LEFT;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.RIGHT;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.assertNear;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.distance;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.rotationMatrix;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.animation.AttachmentScreenHands;
import com.arg_studios.arg_weaponry.attachment.client.animation.AttachmentScreenTimeline;
import com.arg_studios.arg_weaponry.weapon.animation.BedrockAnimation;
import com.arg_studios.arg_weaponry.weapon.animation.BoneInfluence;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import com.arg_studios.arg_weaponry.weapon.grip.ArmPoseComposition;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

/**
 * The Attachments screen's authored hand keyframes driving the drawn hands.
 *
 * <p>The screen's start/loop/end clips author the hands, but the arms of a screen pose are owned by the grip composition:
 * with the grip not applied - which is what the screen asks for so the support arm stops sticking to the locator - that
 * composition has no base to give the arm and falls back to the weapon's rest pose, the default position beside the
 * magazine. These assertions use the shipped M100 DMR, its shipped clips and its shipped skeleton grip, and mirror what
 * the first-person pass does: compose the screen pose, then overlay the clip's own arm channels with the screen's hand
 * ramp.</p>
 */
class AttachmentScreenHandsTest {

    private static final String START = "anim.model.attachments_screen_position_start";
    private static final String LOOP = "anim.model.attachments_screen_position_loop";
    private static final String END = "anim.model.attachments_screen_position_end";
    private static final String IDLE = "anim.model.idle";
    private static final String JUMP_START = "anim.model.attachments_screen_jump_start";
    private static final String JUMP_LOOP = "anim.model.attachments_screen_jump_loop";
    private static final String JUMP_END = "anim.model.attachments_screen_jump_end";

    private static final double BLEND = 0.2;
    private static final double TICK = 0.05;

    /**
     * The pose the grip composition produces for a screen clip while the grip is not applied (the screen owns the pose):
     * the base is {@code null} and the clip's own coverage does not hand the arm over, so the composition draws the
     * weapon's rest pose - the "default position near the magazine" this fix is about.
     */
    private static WeaponPose composedWithoutTheGrip(ArmCompositionFixture fixture, WeaponPose authored) {
        return ArmPoseComposition.compose(fixture.weapon, authored, fixture.reference(), null, null,
                BoneInfluence.NONE, 0.0F, 1.0F);
    }

    @Test
    void theAuthoredHandKeyframesDriveTheHandsWhileTheScreenIsOpen(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        Vec3 reference = fixture.reference().bone(LEFT).position();

        for (double time : new double[] {0.0, 0.2, 0.35}) {
            WeaponPose authored = fixture.sample(LOOP, time);
            WeaponPose composed = composedWithoutTheGrip(fixture, authored);
            // Before the overlay the hand is the rest pose: that is the reported symptom, and the screen clip's own frame
            // is more than four units away from it.
            assertNear(reference, composed.bone(LEFT).position(), 1.0E-4,
                    "the composition without a grip falls back to the rest pose at " + time + "s");
            assertTrue(distance(authored.bone(LEFT).position(), reference) > 4.0F,
                    "the authored frame at " + time + "s carries the hand away from the rest pose");

            WeaponPose drawn = AttachmentScreenHands.apply(composed, authored,
                    fixture.screenInfluence(LOOP, time, false), 1.0F);
            assertNear(authored.bone(LEFT).position(), drawn.bone(LEFT).position(), 1.0E-4,
                    "the authored hand position is drawn at " + time + "s");
            ArmCompositionFixture.assertSameRotation(
                    rotationMatrix(fixture.weapon.bone(LEFT), authored.bone(LEFT).rotation()),
                    rotationMatrix(fixture.weapon.bone(LEFT), drawn.bone(LEFT).rotation()),
                    "and the authored hand orientation at " + time + "s");
            assertNear(authored.bone(LEFT).scale(), drawn.bone(LEFT).scale(), 1.0E-6,
                    "and the authored hand scale at " + time + "s");
        }
    }

    /** The opening clip starts on its own first keyframe: the hands are the frame it authors, not the rest pose. */
    @Test
    void theStartAnimationDrivesTheHandsFromItsFirstKeyframe(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        WeaponPose first = fixture.sample(START, 0.0);
        WeaponPose drawn = AttachmentScreenHands.apply(composedWithoutTheGrip(fixture, first), first,
                fixture.screenInfluence(START, 0.0, true), 1.0F);
        assertNear(first.bone(LEFT).position(), drawn.bone(LEFT).position(), 1.0E-4,
                "the start clip's first keyframe is the drawn hand position");
        ArmCompositionFixture.assertSameRotation(
                rotationMatrix(fixture.weapon.bone(LEFT), first.bone(LEFT).rotation()),
                rotationMatrix(fixture.weapon.bone(LEFT), drawn.bone(LEFT).rotation()),
                "the start clip's first keyframe is the drawn hand orientation");

        WeaponPose held = fixture.sample(START, 0.35);
        WeaponPose drawnHeld = AttachmentScreenHands.apply(composedWithoutTheGrip(fixture, held), held,
                fixture.screenInfluence(START, 0.35, true), 1.0F);
        assertNear(held.bone(LEFT).position(), drawnHeld.bone(LEFT).position(), 1.0E-4,
                "the start clip's authored hold is drawn as authored");
    }

    /** Even a composed pose that puts the palm on the grip locator is overridden by the screen's own hand keyframes. */
    @Test
    void theScreenHandsWinOverTheGripBase(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        WeaponPose authored = fixture.sample(LOOP, 0.5);
        WeaponPose onTheGrip = fixture.compose(authored, fixture.screenInfluence(LOOP, 0.5, false),
                fixture.base(authored), null, 0.0F, 1.0F);

        WeaponPose drawn = AttachmentScreenHands.apply(onTheGrip, authored,
                fixture.screenInfluence(LOOP, 0.5, false), 1.0F);
        assertNear(authored.bone(LEFT).position(), drawn.bone(LEFT).position(), 1.0E-4,
                "the authored screen frame wins over the grip base");
        assertTrue(fixture.palm(drawn).distance(fixture.posedLocator(drawn)) > 1.0F,
                "and the hand is not on the locator: the screen's own keyframes put it where the creator wanted it");
    }

    /** The weight is the blend: zero is exactly what the composition drew, one is exactly the authored frame. */
    @Test
    void theBlendIntoTheScreenStartsAtTheComposedPose(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        WeaponPose authored = fixture.sample(LOOP, 0.5);
        WeaponPose composed = fixture.compose(fixture.sample(IDLE, 0.0), fixture.influence(IDLE, 0.0),
                fixture.base(), null, 0.0F, 1.0F);
        BoneInfluence coverage = fixture.screenInfluence(LOOP, 0.5, false);

        assertSame(composed, AttachmentScreenHands.apply(composed, authored, coverage, 0.0F),
                "at weight zero the composed pose is handed back untouched");
        WeaponPose halfway = AttachmentScreenHands.apply(composed, authored, coverage, 0.5F);
        Vec3 from = composed.bone(LEFT).position();
        Vec3 to = authored.bone(LEFT).position();
        assertNear(new Vec3((from.x() + to.x()) * 0.5F, (from.y() + to.y()) * 0.5F, (from.z() + to.z()) * 0.5F),
                halfway.bone(LEFT).position(), 1.0E-3,
                "halfway is halfway between what was drawn and the authored frame");
        assertTrue(distance(from, halfway.bone(LEFT).position()) > 1.0F
                        && distance(to, halfway.bone(LEFT).position()) > 1.0F,
                "and it is neither of the two endpoints");
    }

    /** A clip that authors no hand keyframes leaves every hand exactly where the composition put it. */
    @Test
    void aClipWithoutHandKeyframesKeepsTheCurrentPose(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        BedrockAnimation rootOnly = ArmCompositionFixture.syntheticClip("anim.model.attachments_screen_position_loop",
                """
                {"animation_length": 1.0,
                 "bones": {"base": {"position": [0, 1, 0]}}}
                """);
        WeaponPose authored = ArmCompositionFixture.sample(rootOnly, 0.2);
        WeaponPose composed = composedWithoutTheGrip(fixture, fixture.sample(LOOP, 0.2));
        BoneInfluence coverage = ArmCompositionFixture.influence(rootOnly, 0.2);
        assertTrue(coverage.isEmpty(), "a clip that keys no arm has no arm coverage at all");

        assertSame(composed, AttachmentScreenHands.apply(composed, authored, coverage, 1.0F),
                "nothing is overlaid, so the pose is the one the composition produced");
    }

    /** The ramp is on while a screen clip owns the pose and off again once the arm has been handed back. */
    @Test
    void theHandsRampIsOnWhileTheScreenClipPlaysAndOffAfterTheHandBack(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        AttachmentScreenTimeline timeline = openTimeline(fixture);

        assertEquals(0.0F, timeline.handsWeight(0.0), 1.0E-6F,
                "the very first frame of the sequence is still the pose the player was looking at");
        timeline.tick(TICK);
        float easedIn = timeline.handsWeight(TICK);
        assertTrue(easedIn > 0.0F && easedIn < 1.0F, "the hand placement eases in instead of jumping: " + easedIn);
        run(timeline, 6);
        assertEquals(1.0F, timeline.handsWeight(0.0), 1.0E-6F,
                "while the clip plays the hands are the frames it authors");

        // Still one through the closing clip: the end animation's own keyframes put the hand back.
        timeline.close();
        run(timeline, 4);
        assertEquals(1.0F, timeline.handsWeight(0.0), 1.0E-6F, "the closing clip still drives the hands");

        // The hand-off hands the arm back: the ramp falls to zero and the grip takes over.
        run(timeline, 20);
        assertEquals(0.0F, timeline.handsWeight(0.0), 1.0E-6F,
                "once the screen has handed the arm back its hand placement is gone");
        assertFalse(timeline.isActive(), "and the screen no longer owns the pose");
    }

    /** After the closing clip the grip's own placement is back, with the same palm-on-locator the gameplay draws. */
    @Test
    void theGripReturnsAfterTheEndAnimation(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        AttachmentScreenTimeline timeline = openTimeline(fixture);
        run(timeline, 6);
        timeline.close();
        run(timeline, 30);

        WeaponPose gameplay = fixture.compose(IDLE, 0.0);
        WeaponPose drawn = AttachmentScreenHands.apply(gameplay, fixture.sample(IDLE, 0.0),
                fixture.influence(IDLE, 0.0), timeline.handsWeight(0.0));
        assertSame(gameplay, drawn, "with the screen closed the composed gameplay pose is drawn unchanged");
        fixture.assertPalmOnPosedLocator(drawn, "the support hand holds the grip again");

        // The end clip's own last frame is the rest the gameplay idle resumes from, so the hand-over cannot snap.
        WeaponPose endLast = fixture.sample(END, 0.45);
        assertTrue(distance(endLast.bone(LEFT).position(), fixture.reference().bone(LEFT).position()) < 1.0F,
                "the closing clip ends on the rest pose the gameplay pose continues from");
    }

    /** A stop - a weapon switch, a world unload or a screen that closed early - drops the screen hands at once. */
    @Test
    void stoppingTheScreenDropsTheHandsAtOnce(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        AttachmentScreenTimeline timeline = openTimeline(fixture);
        run(timeline, 6);
        assertEquals(1.0F, timeline.handsWeight(0.0), 1.0E-6F, "the screen is driving the hands before the stop");

        timeline.stop();
        assertEquals(0.0F, timeline.handsWeight(0.0), 1.0E-6F,
                "nothing of the screen's hand placement survives a stop");
        WeaponPose gameplay = fixture.compose(IDLE, 0.0);
        assertSame(gameplay, AttachmentScreenHands.apply(gameplay, fixture.sample(LOOP, 0.0),
                        fixture.screenInfluence(LOOP, 0.0, false), timeline.handsWeight(0.0)),
                "so the next frame draws the gameplay grip pose, not a frame of a clip that is gone");
    }

    /** The jump clips belong to the same screen and do key the hands, so the same rule covers them. */
    @Test
    void theJumpClipsBelongToTheScreenAndKeepTheAuthoredHands(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        for (String clip : new String[] {JUMP_START, JUMP_LOOP, JUMP_END}) {
            BedrockAnimation animation = fixture.animations.animations().get(clip);
            assertTrue(animation != null && animation.bones().containsKey(LEFT),
                    clip + " authors the support hand, so the jump layer animates the hands as well");
            assertTrue(fixture.screenInfluence(clip, 0.0, false).weight(LEFT) > 0.0F,
                    clip + " therefore carries arm coverage of its own");
        }
        // The jump clips are authored at the screen's own hand placement and are composed as a reference-relative delta
        // over the screen pose, so the pose the overlay takes as its source already carries the jump's hand movement on
        // top of the screen clip's authored frame - the hands stay exactly where the screen clip puts them.
        WeaponPose loop = fixture.sample(LOOP, 0.5);
        WeaponPose drawn = AttachmentScreenHands.apply(composedWithoutTheGrip(fixture, loop), loop,
                fixture.screenInfluence(LOOP, 0.5, false), 1.0F);
        assertNear(loop.bone(LEFT).position(), drawn.bone(LEFT).position(), 1.0E-4,
                "the hands stay on the screen's authored placement while the jump layer is bound");

        // The arms the screen clip leaves at rest keep the composed channel: only authored arms are overlaid.
        assertNear(fixture.reference().bone(RIGHT).position(), drawn.bone(RIGHT).position(), 1.0E-4,
                "the trigger arm the screen clip leaves at rest is unchanged by the overlay");
    }

    private static AttachmentScreenTimeline openTimeline(ArmCompositionFixture fixture) {
        AttachmentScreenTimeline timeline = new AttachmentScreenTimeline();
        timeline.open(fixture.animations.animations().get(START), fixture.animations.animations().get(LOOP),
                fixture.animations.animations().get(END));
        return timeline;
    }

    private static void run(AttachmentScreenTimeline timeline, int ticks) {
        for (int tick = 0; tick < ticks; tick++) {
            timeline.tick(TICK);
        }
    }
}
