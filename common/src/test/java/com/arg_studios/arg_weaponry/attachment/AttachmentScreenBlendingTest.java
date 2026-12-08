package com.arg_studios.arg_weaponry.attachment;

import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.LEFT;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.RIGHT;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.ROOT;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.assertNear;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.animation.AttachmentScreenClips;
import com.arg_studios.arg_weaponry.attachment.client.animation.AttachmentScreenLocomotion;
import com.arg_studios.arg_weaponry.attachment.client.animation.AttachmentScreenTimeline;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.animation.AnimationFile;
import com.arg_studios.arg_weaponry.weapon.animation.BedrockAnimation;
import com.arg_studios.arg_weaponry.weapon.animation.BedrockAnimationParser;
import com.arg_studios.arg_weaponry.weapon.animation.LocomotionState;
import com.arg_studios.arg_weaponry.weapon.animation.MovementState;
import com.arg_studios.arg_weaponry.weapon.animation.SampledBone;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPoseBlend;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Directional blending, simultaneous idle/walk/jump composition and transform integrity over the real pipeline.
 *
 * <h2>Why the shipped gait clips</h2>
 * <p>The directional tests bind the <em>shipped</em> {@code walk_forward}/{@code walk_backward}/{@code walk_left}/
 * {@code walk_right} clips out of the default pack instead of synthetic ones, because the defect these tests guard against
 * lives in the shape of those clips: {@code walk_left} rotates the root {@code +7.31} degrees and {@code walk_right}
 * {@code -5.13}, so a reversal has to travel eleven degrees of authored motion and a cut between them is unambiguous. The
 * jump clips are synthetic, authored the way a pack would author {@code attachments_screen_jump_*}: as poses for the same rig
 * as the screen clips, whose first frame is the pose the jump starts from.</p>
 *
 * <p>Every assertion runs against the real {@link AttachmentScreenLocomotion}, the real {@code MovementLayer}, the real
 * {@code WeaponAnimationController} and the real cross-fade, over the shipped attachment-screen loop pose. Nothing here
 * asserts a helper formula on its own.</p>
 */
class AttachmentScreenBlendingTest {

    private static final double TICK = 0.05;
    private static final String SCREEN_CLIP = AttachmentScreenClips.LOOP;

    /**
     * The largest step one rendered frame may take while the player wheels through directions.
     *
     * <p>The gait itself legitimately moves the root a degree per frame (a shipped walk clip sweeps eleven degrees over a
     * 0.79 s cycle), so the bar sits above the walk's own motion and far below the 12.4 degree single-frame step a clip cut
     * produces.</p>
     */
    private static final double MAX_FRAME_STEP_DEGREES = 3.0;

    // ---------------------------------------------------------------- directional blending

    @Test
    void forwardThenLeftBlendsWithoutAStep(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        Sweep sweep = fixture.sweep(new Step(8, fixture.forward()), new Step(8, fixture.left()));
        assertTrue(sweep.worstStep() < MAX_FRAME_STEP_DEGREES,
                "forward -> left never steps more than a walk frame (" + sweep.worstStep() + " degrees)");
        assertTrue(sweep.last(2) > 4.0F, "the pose arrived at the left clip's own root rotation (" + sweep.last(2) + ")");
    }

    @Test
    void leftThenRightReversesThroughOneCrossFade(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        Sweep sweep = fixture.sweep(new Step(8, fixture.left()), new Step(8, fixture.right()));
        assertTrue(sweep.worstStep() < MAX_FRAME_STEP_DEGREES,
                "left -> right is a cross-fade and not a clip cut (" + sweep.worstStep() + " degrees)");
        assertTrue(sweep.last(2) < -3.0F, "the reversal arrived at the right clip (" + sweep.last(2) + ")");
    }

    @Test
    void aReversalThroughANeutralTickStillBlends(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        // The way a player really switches sides: the release lands a tick before the press does (and holding both keys for a
        // tick reads as exactly zero as well), so the lateral axis is neutral on the tick between the two directions.
        Sweep sweep = fixture.sweep(new Step(8, fixture.left()), new Step(1, MovementState.STILL),
                new Step(8, fixture.right()));
        assertTrue(sweep.worstStep() < MAX_FRAME_STEP_DEGREES,
                "left -> neutral -> right is a cross-fade and not a clip cut (" + sweep.worstStep() + " degrees)");
        assertTrue(sweep.last(2) < -3.0F, "the reversal arrived at the right clip (" + sweep.last(2) + ")");
    }

    @Test
    void aReversalThroughSeveralNeutralTicksStillBlends(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        // A slower hand-over than one frame: the gait fades out, but the pose that is on screen is still the left clip when the
        // right key arrives, so that pose is what the cross-fade has to start from.
        Sweep sweep = fixture.sweep(new Step(8, fixture.right()), new Step(3, MovementState.STILL),
                new Step(8, fixture.left()));
        assertTrue(sweep.worstStep() < MAX_FRAME_STEP_DEGREES,
                "right -> neutral(3) -> left is a cross-fade and not a clip cut (" + sweep.worstStep() + " degrees)");
        assertTrue(sweep.last(2) > 4.0F, "the reversal arrived at the left clip (" + sweep.last(2) + ")");
    }

    @Test
    void rightThenLeftReversesThroughOneCrossFade(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        Sweep sweep = fixture.sweep(new Step(8, fixture.right()), new Step(8, fixture.left()));
        assertTrue(sweep.worstStep() < MAX_FRAME_STEP_DEGREES,
                "right -> left is a cross-fade and not a clip cut (" + sweep.worstStep() + " degrees)");
        assertTrue(sweep.last(2) > 4.0F, "the reversal arrived at the left clip (" + sweep.last(2) + ")");
    }

    @Test
    void forwardThenRightBlendsWithoutAStep(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        Sweep sweep = fixture.sweep(new Step(8, fixture.forward()), new Step(8, fixture.right()));
        assertTrue(sweep.worstStep() < MAX_FRAME_STEP_DEGREES,
                "forward -> right never steps more than a walk frame (" + sweep.worstStep() + " degrees)");
        assertTrue(sweep.last(2) < -2.0F, "the pose arrived at the right clip (" + sweep.last(2) + ")");
    }

    @Test
    void forwardLeftToForwardRightBlendsOnTheLateralAxis(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        Sweep sweep = fixture.sweep(new Step(8, fixture.forwardLeft()), new Step(8, fixture.forwardRight()));
        assertTrue(sweep.worstStep() < MAX_FRAME_STEP_DEGREES,
                "a diagonal direction change is smooth (" + sweep.worstStep() + " degrees)");
        // The wheel settled on the same pose a player who only ever held forward and right is on: same phase, same clips.
        AttachmentScreenLocomotion wheeled = fixture.locomotion();
        WeaponPose afterWheel = fixture.playAndCompose(wheeled,
                new Step(8, fixture.forwardLeft()), new Step(8, fixture.forwardRight()));
        AttachmentScreenLocomotion straight = fixture.locomotionWithoutJump();
        WeaponPose holding = fixture.playAndCompose(straight, new Step(16, fixture.forwardRight()));
        assertEquals(0.0F, WeaponPoseBlend.angleDegrees(afterWheel.bone(ROOT).rotation(),
                holding.bone(ROOT).rotation()), 0.05,
                "the diagonal arrived exactly where a continuous forward-right walk is, so no clock restarted");
        fixture.assertSameArm(holding, afterWheel, LEFT, "and the arms never moved");
    }

    @Test
    void diagonalToIdleReturnsToTheScreenPose(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        WeaponPose screen = fixture.screenPose();
        AttachmentScreenLocomotion layer = fixture.locomotion();
        fixture.play(layer, new Step(8, fixture.forwardLeft()));
        fixture.play(layer, new Step(12, MovementState.STILL));
        fixture.assertSamePose(screen, layer.compose(screen, 0.0), "a diagonal that stops comes back to the screen pose");
        assertEquals(0.0F, layer.walkWeight(), "and the gait has no weight left");
    }

    @Test
    void strafingWhileSprintingKeepsTheWalkAtTheFasterRate(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        WeaponPose screen = fixture.screenPose();
        AttachmentScreenLocomotion layer = fixture.locomotion();
        fixture.play(layer, new Step(8, fixture.sprintingLeft()));
        assertEquals(AttachmentScreenLocomotion.SPRINT_RATE, layer.speedScale(), 5.0E-3,
                "a sprint strafe advances the walk clip at the sprint rate");
        assertEquals(LocomotionState.WALKING_LEFT, layer.state(), "sprinting keeps the walking state, never a running one");
        Vec3 sprintLeft = fixture.rootDelta(layer.compose(screen, 0.0));
        assertTrue(sprintLeft.z() > 4.0F, "and the pose is the walk_left clip's own root motion (" + sprintLeft.z() + ")");
        Sweep sweep = fixture.sweep(layer, new Step(8, fixture.sprintingLeft()), new Step(8, fixture.sprintingRight()));
        assertTrue(sweep.worstStep() < MAX_FRAME_STEP_DEGREES,
                "a sprinting reversal is a cross-fade too (" + sweep.worstStep() + " degrees)");
        assertEquals(LocomotionState.WALKING_RIGHT, layer.state(), "the reversal stays a walk state as well");
    }

    @Test
    void rapidReversalsStayContinuous(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        Step[] script = new Step[16];
        for (int index = 0; index < script.length; index++) {
            script[index] = new Step(1, index % 2 == 0 ? fixture.left() : fixture.right());
        }
        Sweep sweep = fixture.sweep(script);
        assertTrue(sweep.worstStep() < MAX_FRAME_STEP_DEGREES,
                "a reversal every single tick is still a blend (" + sweep.worstStep() + " degrees)");
    }

    @Test
    void aReversalNeverRestartsTheWalkPhase(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        WeaponPose screen = fixture.screenPose();
        AttachmentScreenLocomotion wheeling = fixture.locomotion();
        AttachmentScreenLocomotion straight = fixture.locomotion();
        for (int tick = 0; tick < 18; tick++) {
            wheeling.tick(tick < 6 ? fixture.forward() : fixture.right(), TICK);
            straight.tick(fixture.right(), TICK);
        }
        WeaponPose afterReversal = wheeling.compose(screen, 0.0);
        WeaponPose afterStraight = straight.compose(screen, 0.0);
        assertEquals(0.0F, WeaponPoseBlend.angleDegrees(afterStraight.bone(ROOT).rotation(),
                afterReversal.bone(ROOT).rotation()), 5.0E-3,
                "the walk clock kept running through the reversal, so both layers are on the same frame");
        assertFalse(wheeling.gaitFading(), "and the cross-fade has finished");
    }

    // ---------------------------------------------------------------- simultaneous blending

    @Test
    void standingComposesScreenBasePlusIdle(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        WeaponPose screen = fixture.screenPose();
        AttachmentScreenLocomotion layer = fixture.locomotion();
        fixture.play(layer, new Step(6, MovementState.STILL));
        fixture.assertSamePose(screen, layer.compose(screen, 0.0), "standing is the screen base and nothing else");
        assertEquals(0.0F, layer.walkWeight(), "the walk has no weight while standing");
    }

    @Test
    void walkingComposesScreenBasePlusWalk(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        WeaponPose screen = fixture.screenPose();
        AttachmentScreenLocomotion layer = fixture.locomotion();
        fixture.play(layer, new Step(8, fixture.forward()));
        WeaponPose walking = layer.compose(screen, 0.0);
        assertTrue(fixture.rootDeltaSize(walking) > 0.2F,
                "the walk's own root motion is added to the screen's (" + fixture.rootDeltaSize(walking) + ")");
        fixture.assertSameArm(screen, walking, LEFT, "the walk leaves the support arm alone");
        fixture.assertSameArm(screen, walking, RIGHT, "and the other arm");
    }

    @Test
    void jumpingWhileStandingAddsTheJumpToTheIdle(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        WeaponPose screen = fixture.screenPose();
        AttachmentScreenLocomotion layer = fixture.locomotion();
        fixture.play(layer, new Step(6, MovementState.STILL));
        fixture.play(layer, new Step(10, fixture.airborneStill()));
        WeaponPose airborne = layer.compose(screen, 0.0);
        assertEquals(1.0F, layer.jumpWeight(), "the jump owns its whole weight");
        assertEquals(AttachmentScreenLocomotion.Jump.LOOP, layer.jump(), "the opening clip handed over to the loop");
        fixture.assertRootIsJumpOverScreen(airborne, screen.bone(ROOT).rotation(),
                "the jump's own root movement is added to the idle's still root");
        assertNear(new Vec3(screen.bone(LEFT).position().x(), screen.bone(LEFT).position().y() + Fixture.JUMP_LIFT,
                screen.bone(LEFT).position().z()), airborne.bone(LEFT).position(), 1.0E-2,
                "and the support hand is carried by the jump's authored movement, not replaced by its pose");
    }

    @Test
    void jumpingWhileWalkingStopsTheGroundCycleAndKeepsTheJump(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        Step[] script = {new Step(4, fixture.forward()), new Step(10, fixture.airborne())};
        WeaponPose jumping = fixture.lockstepWithJump(script);
        WeaponPose withoutJump = fixture.lockstepWithoutJump(script);
        // An airborne player is not walking: the ground cycle fades out on take-off instead of playing under the jump.
        assertEquals(0.0F, fixture.rootDeltaSize(withoutJump), 1.0E-2,
                "the walk cycle is not composed while the player is in the air");
        fixture.assertRootIsJumpOverScreen(jumping, fixture.screenPose().bone(ROOT).rotation(),
                "the root is the screen root with the jump's own movement composed on top");
    }

    @Test
    void jumpingWhileStrafingStopsTheLateralWalk(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        Step[] script = {new Step(8, fixture.left()), new Step(10, fixture.airborneLeft())};
        WeaponPose jumping = fixture.lockstepWithJump(script);
        WeaponPose withoutJump = fixture.lockstepWithoutJump(script);
        assertEquals(0.0F, fixture.rootDeltaSize(withoutJump), 1.0E-2,
                "the lateral walk stops when the player leaves the ground");
        fixture.assertRootIsJumpOverScreen(jumping, fixture.screenPose().bone(ROOT).rotation(),
                "only the screen pose and the jump are left in the root");
    }

    @Test
    void jumpingWhileSprintingKeepsTheFasterWalk(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        AttachmentScreenLocomotion layer = fixture.locomotion();
        Step[] script = {new Step(4, fixture.sprinting()), new Step(10, fixture.sprintingAirborne())};
        fixture.play(layer, script);
        WeaponPose sprintJump = layer.compose(fixture.screenPose(), 0.0);
        assertEquals(AttachmentScreenLocomotion.SPRINT_RATE, layer.speedScale(), 5.0E-3,
                "the walking clip keeps its sprint rate through the jump");
        assertEquals(1.0F, layer.jumpWeight(), "and the jump is at full weight");
        assertEquals(LocomotionState.WALKING, fixture.stateOf(layer), "sprinting is still the walking state");
        fixture.assertRootIsJumpOverScreen(sprintJump, fixture.lockstepWithoutJump(script).bone(ROOT).rotation(),
                "the sprint rate survives the jump, and the jump is what is left in the root");
    }

    @Test
    void leavingAndEnteringTheGroundNeverStepsTheRoot(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        // The walk fades out into the jump and back in on touch-down: both edges are ramps, not cuts.
        Sweep sweep = fixture.sweep(new Step(8, fixture.forward()), new Step(10, fixture.airborne()),
                new Step(10, fixture.forward()));
        assertTrue(sweep.worstStep() < 8.0,
                "walk -> jump -> walk stays continuous, well under the 12.4 degree cut (" + sweep.worstStep()
                        + " degrees)");
        assertTrue(sweep.last(0) > 0.2F, "and the walk is playing again after the landing (" + sweep.last(0) + ")");
    }

    @Test
    void theJumpFadesOutWhileTheWalkKeepsRunning(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        Step[] script = {new Step(4, fixture.forward()), new Step(16, fixture.airborne()),
                new Step(16, fixture.forward())};
        WeaponPose landed = fixture.lockstepWithJump(script);
        WeaponPose walked = fixture.lockstepWithoutJump(script);
        assertEquals(0.0F, WeaponPoseBlend.angleDegrees(walked.bone(ROOT).rotation(), landed.bone(ROOT).rotation()),
                1.0E-2, "once the jump has faded out the walk underneath is untouched, on the frame it would be on");
        fixture.assertSameArm(walked, landed, LEFT, "and the support arm is back on the screen pose");
    }

    @Test
    void changingDirectionWhileAirborneStillBlends(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        WeaponPose screen = fixture.screenPose();
        AttachmentScreenLocomotion layer = fixture.locomotion();
        Step[] script = {new Step(8, fixture.airborneLeft()), new Step(8, fixture.airborneRight())};
        Sweep sweep = fixture.sweep(layer, script);
        assertTrue(sweep.worstStep() < MAX_FRAME_STEP_DEGREES,
                "a reversal in the air is cross-faded like one on the ground (" + sweep.worstStep() + " degrees)");
        WeaponPose airborne = layer.compose(screen, 0.0);
        assertEquals(1.0F, layer.jumpWeight(), "the jump contribution is still there");
        fixture.assertRootIsJumpOverScreen(airborne, fixture.lockstepWithoutJump(script).bone(ROOT).rotation(),
                "the walk turned while the jump kept playing, and both are in the root");
    }

    @Test
    void stoppingWhileAirborneLeavesTheJumpOnTheIdle(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        WeaponPose screen = fixture.screenPose();
        AttachmentScreenLocomotion layer = fixture.locomotion();
        fixture.play(layer, new Step(8, fixture.forward()));
        fixture.play(layer, new Step(16, fixture.airborneStill()));
        WeaponPose airborne = layer.compose(screen, 0.0);
        assertEquals(1.0F, layer.jumpWeight(), "the jump holds its weight");
        fixture.assertRootIsJumpOverScreen(airborne, screen.bone(ROOT).rotation(),
                "the walk faded out in the air, so only the screen root and the jump are left");
    }

    @Test
    void landingDoesNotRestartTheWalkPhase(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        Step[] script = {new Step(8, fixture.forward()), new Step(12, fixture.airborne()),
                new Step(14, fixture.forward())};
        WeaponPose landed = fixture.lockstepWithJump(script);
        WeaponPose walked = fixture.lockstepWithoutJump(new Step(34, fixture.forward()));
        assertEquals(0.0F, WeaponPoseBlend.angleDegrees(walked.bone(ROOT).rotation(), landed.bone(ROOT).rotation()),
                1.0E-2, "a jump and a landing leave the walk on exactly the frame it would have been on");
    }

    // ---------------------------------------------------------------- transform integrity

    @Test
    void theAuthoredScaleSurvivesTheJumpLayer(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        WeaponPose screen = fixture.screenPose();
        AttachmentScreenLocomotion layer = fixture.locomotion();
        fixture.play(layer, new Step(4, fixture.forward()));
        fixture.play(layer, new Step(16, fixture.airborne()));
        Vec3 reference = screen.bone(LEFT).scale();
        Vec3 drawn = layer.compose(screen, 0.0).bone(LEFT).scale();
        assertNotNull(reference, "the screen poses the support hand's scale");
        assertNear(new Vec3(reference.x(), reference.y() * Fixture.JUMP_STRETCH, reference.z()), drawn, 1.0E-3,
                "the jump's authored scale ratio multiplies the screen's own, never normalised (" + reference + " -> "
                        + drawn + ")");
    }

    @Test
    void aJumpThatAuthorsSomeBonesLeavesTheRestOfThePoseAlone(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        Step[] script = {new Step(4, fixture.forward()), new Step(10, fixture.airborne())};
        WeaponPose jumping = fixture.lockstepWithJump(script);
        WeaponPose walking = fixture.lockstepWithoutJump(script);
        for (Map.Entry<String, SampledBone> entry : walking.bones().entrySet()) {
            String bone = entry.getKey();
            if (ROOT.equals(bone) || LEFT.equals(bone) || RIGHT.equals(bone)) {
                continue;
            }
            SampledBone composed = jumping.bone(bone);
            assertNotNull(composed, bone + " is still present while jumping");
            if (entry.getValue().position() != null) {
                assertNear(entry.getValue().position(), composed.position(), 1.0E-6, bone + " keeps its position");
            }
            if (entry.getValue().scale() != null) {
                assertEquals(entry.getValue().scale(), composed.scale(), bone + " keeps its scale");
            }
            if (entry.getValue().rotation() != null) {
                assertEquals(0.0F, WeaponPoseBlend.angleDegrees(entry.getValue().rotation(), composed.rotation()),
                        1.0E-4, bone + " keeps its rotation");
            }
        }
    }

    @Test
    void bothArmsCarryTheirOwnJumpDelta(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        WeaponPose screen = fixture.screenPose();
        AttachmentScreenLocomotion layer = fixture.locomotion();
        fixture.play(layer, new Step(6, MovementState.STILL));
        fixture.play(layer, new Step(10, fixture.airborneStill()));
        WeaponPose airborne = layer.compose(screen, 0.0);
        assertNear(new Vec3(screen.bone(LEFT).position().x(), screen.bone(LEFT).position().y() + Fixture.JUMP_LIFT,
                screen.bone(LEFT).position().z()), airborne.bone(LEFT).position(), 1.0E-2,
                "the support hand takes the jump's lift");
        assertNear(new Vec3(screen.bone(RIGHT).position().x(), screen.bone(RIGHT).position().y(),
                screen.bone(RIGHT).position().z() + Fixture.JUMP_SLIDE), airborne.bone(RIGHT).position(), 1.0E-2,
                "and the firing hand takes its own, different delta in the same frame");
    }

    @Test
    void theGripLocatorStillResolvesThroughTheLocomotionLayers(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        WeaponPose screen = fixture.screenPose();
        AttachmentScreenLocomotion layer = fixture.locomotion();
        fixture.play(layer, new Step(8, fixture.left()));
        fixture.play(layer, new Step(10, fixture.airborneLeft()));
        WeaponPose composed = layer.compose(screen, 0.0);
        WeaponPose drawn = fixture.attachment.compose(composed,
                fixture.attachment.screenInfluence(SCREEN_CLIP, 0.5, false), fixture.attachment.base(composed),
                null, 0.0F, 1.0F);
        // The grip contract still holds for the composed pose: an arm the clip carries away from its rest pose is drawn as
        // authored, and a clip that holds the rest pose is drawn at the locator base. The locomotion layers never change that.
        fixture.attachment.assertDrawnArm(composed, drawn,
                "the grip composition draws the arm the composed pose asks for");
        assertNotNull(drawn.bone(LEFT), "the composition still produces the support arm");
    }

    @Test
    void theScreenTimelineStillOwnsItsStartLoopEndLifeCycle(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        AttachmentScreenTimeline timeline = fixture.timeline();
        AttachmentScreenLocomotion layer = fixture.locomotion();
        int frames = 0;
        // The Start clip is one-shot, the Loop plays until the screen closes, and the End clip closes the life cycle.
        for (int tick = 0; tick < 12; tick++) {
            frames += fixture.renderTimeline(timeline, layer, tick);
        }
        timeline.close();
        for (int tick = 0; tick < 40 && timeline.isActive(); tick++) {
            frames += fixture.renderTimeline(timeline, layer, tick + 12);
        }
        assertFalse(timeline.isActive(), "the Start -> Loop -> End life cycle still ends");
        assertTrue(frames > 40, "and it composed the whole sequence (" + frames + " frames)");
    }

    /** One step of a scripted walk: a movement state held for a number of client ticks. */
    private record Step(int ticks, MovementState state) {
    }

    /** What a scripted walk measured: the largest single-frame root step, and the root delta it ended on. */
    private record Sweep(double worstStep, Vec3 lastRoot) {

        float last(int axis) {
            return axis == 0 ? lastRoot.x() : axis == 1 ? lastRoot.y() : lastRoot.z();
        }
    }

    /**
     * The shipped screen, grip and animation content, the shipped directional gait clips and synthetic jump clips authored
     * the way a pack would author {@code attachments_screen_jump_*}.
     */
    private static final class Fixture {

        /** How far the synthetic jump rotates the weapon root away from the pose it starts at. */
        static final float JUMP_ROOT_DEGREES = 6.0F;
        /** How far it lifts the support hand. */
        static final float JUMP_LIFT = 9.31F;
        /** How far it slides the firing hand, which is a different delta in the same frame. */
        static final float JUMP_SLIDE = 2.0F;
        /** How much it stretches the support hand on the vertical axis only. */
        static final float JUMP_STRETCH = 2.0F;

        final ArmCompositionFixture attachment;
        final AnimationFile gait;
        private final WeaponPose screen;
        private final BedrockAnimation jumpStart;
        private final BedrockAnimation jumpLoop;
        private final BedrockAnimation jumpEnd;

        Fixture(Path root) throws Exception {
            attachment = new ArmCompositionFixture(root);
            gait = shippedGait();
            screen = attachment.sample(SCREEN_CLIP, 0.5);
            Vec3 base = screen.bone(ROOT).rotation();
            Vec3 left = screen.bone(LEFT).position();
            Vec3 right = screen.bone(RIGHT).position();
            Vec3 scale = screen.bone(LEFT).scale() == null ? new Vec3(1.0F, 1.0F, 1.0F) : screen.bone(LEFT).scale();
            // The opening clip starts on the screen's own pose - so its first frame is the reference every delta is measured
            // from - and lifts the hand, turns the root and pushes the firing hand away. The loop holds that, stretched.
            jumpStart = ArmCompositionFixture.syntheticClip("anim.model.attachments_screen_jump_start",
                    String.format(Locale.ROOT, """
                            {"animation_length": 0.4,
                             "bones": {
                               "base": {"rotation": {"0.0": [%s], "0.4": [%s]}},
                               "left_hand": {"position": {"0.0": [%s], "0.4": [%s]},
                                             "scale": {"0.0": [%s], "0.4": [%s]}},
                               "right_hand": {"position": {"0.0": [%s], "0.4": [%s]}}
                             }}
                            """,
                            vec(base), rootLifted(base), vec(left), lifted(left), vec(scale), vec(scale),
                            vec(right), slid(right)));
            jumpLoop = ArmCompositionFixture.syntheticClip("anim.model.attachments_screen_jump_loop",
                    String.format(Locale.ROOT, """
                            {"loop": true, "animation_length": 0.5,
                             "bones": {
                               "base": {"rotation": [%s]},
                               "left_hand": {"position": [%s], "scale": [%s]},
                               "right_hand": {"position": [%s]}
                             }}
                            """,
                            rootLifted(base), lifted(left), stretched(scale), slid(right)));
            jumpEnd = ArmCompositionFixture.syntheticClip("anim.model.attachments_screen_jump_end",
                    String.format(Locale.ROOT, """
                            {"animation_length": 0.3,
                             "bones": {
                               "base": {"rotation": [%s]},
                               "left_hand": {"position": [%s], "scale": [%s]},
                               "right_hand": {"position": [%s]}
                             }}
                            """,
                            rootLifted(base), lifted(left), stretched(scale), slid(right)));
        }

        private static String vec(Vec3 value) {
            return String.format(Locale.ROOT, "%.5f, %.5f, %.5f", value.x(), value.y(), value.z());
        }

        private static String rootLifted(Vec3 base) {
            return String.format(Locale.ROOT, "%.5f, %.5f, %.5f", base.x() + JUMP_ROOT_DEGREES, base.y(), base.z());
        }

        private static String lifted(Vec3 left) {
            return String.format(Locale.ROOT, "%.5f, %.5f, %.5f", left.x(), left.y() + JUMP_LIFT, left.z());
        }

        private static String slid(Vec3 right) {
            return String.format(Locale.ROOT, "%.5f, %.5f, %.5f", right.x(), right.y(), right.z() + JUMP_SLIDE);
        }

        private static String stretched(Vec3 scale) {
            return String.format(Locale.ROOT, "%.5f, %.5f, %.5f", scale.x(), scale.y() * JUMP_STRETCH, scale.z());
        }

        /** @return the shipped directional walk clips, exactly as the default pack authors them */
        private AnimationFile shippedGait() throws Exception {
            Path file = attachment.pack.root().resolve(
                    "assets/arg_pack/default_animations/weapons/assault_rifles/walking_animations.animation.json");
            AnimationFile parsed = BedrockAnimationParser.parse("arg_pack",
                    new ResourceId("arg_pack", "default_animations/weapons/assault_rifles/walking_animations"),
                    file.toString(), JsoncReader.parse(Files.readString(file)).getAsJsonObject(), new ValidationReport());
            Map<String, BedrockAnimation> clips = new LinkedHashMap<>();
            for (String suffix : new String[] {"walk_forward", "walk_backward", "walk_left", "walk_right"}) {
                BedrockAnimation clip = parsed.animation("anim.model." + suffix);
                assertNotNull(clip, suffix + " is a shipped clip");
                clips.put("anim.model." + suffix, clip);
            }
            AnimationFile result = new AnimationFile(new ResourceId("arg_pack", "shipped/walking"), "1.8.0", clips);
            return result;
        }

        WeaponPose screenPose() {
            return screen;
        }

        /** @return a layer with the gait and the dedicated jump clips bound, like the open screen has */
        AttachmentScreenLocomotion locomotion() {
            AttachmentScreenLocomotion layer = new AttachmentScreenLocomotion();
            assertTrue(layer.bind(gait, jumpStart, jumpLoop, jumpEnd), "the gait and the jump clips bind");
            return layer;
        }

        /** @return a layer with only the gait bound, so the same script can be measured without a jump contribution */
        AttachmentScreenLocomotion locomotionWithoutJump() {
            AttachmentScreenLocomotion layer = new AttachmentScreenLocomotion();
            assertTrue(layer.bind(gait, null, null, null), "the gait binds on its own");
            return layer;
        }

        AttachmentScreenTimeline timeline() {
            AttachmentScreenTimeline timeline = new AttachmentScreenTimeline();
            timeline.open(attachment.animations.animations().get(AttachmentScreenClips.START),
                    attachment.animations.animations().get(AttachmentScreenClips.LOOP),
                    attachment.animations.animations().get(AttachmentScreenClips.END));
            return timeline;
        }

        LocomotionState stateOf(AttachmentScreenLocomotion layer) {
            return layer.state();
        }

        /** One tick, then the three frames of that tick's render, like the client draws them. */
        void play(AttachmentScreenLocomotion layer, Step... script) {
            for (Step step : script) {
                for (int tick = 0; tick < step.ticks(); tick++) {
                    render(layer, step.state());
                }
            }
        }

        /** Plays a script and measures every rendered frame of it. */
        Sweep sweep(Step... script) {
            AttachmentScreenLocomotion layer = locomotion();
            return sweep(layer, script);
        }

        private Sweep sweep(AttachmentScreenLocomotion layer, Step... script) {
            Vec3 previous = null;
            Vec3 last = null;
            double worst = 0.0;
            for (Step step : script) {
                for (int tick = 0; tick < step.ticks(); tick++) {
                    for (Vec3 sampled : render(layer, step.state())) {
                        if (previous != null) {
                            worst = Math.max(worst, WeaponPoseBlend.angleDegrees(previous, sampled));
                        }
                        previous = sampled;
                        last = sampled;
                    }
                }
            }
            assertNotNull(last, "the script rendered at least one frame");
            return new Sweep(worst, rootDelta(last));
        }

        /** @return the pose the layer draws after the script, with the dedicated jump clips bound */
        WeaponPose lockstepWithJump(Step... script) {
            AttachmentScreenLocomotion layer = locomotion();
            play(layer, script);
            return layer.compose(screen, 0.0);
        }

        /** @return the pose the layer draws after the same script, with no jump clips bound at all */
        WeaponPose lockstepWithoutJump(Step... script) {
            AttachmentScreenLocomotion layer = locomotionWithoutJump();
            play(layer, script);
            return layer.compose(screen, 0.0);
        }

        /** Ticks once and returns the weapon root's rotation on each of the tick's three rendered frames. */
        private List<Vec3> render(AttachmentScreenLocomotion layer, MovementState state) {
            layer.tick(state, TICK);
            List<Vec3> frames = new ArrayList<>(3);
            for (float partial : new float[] {0.0F, 0.34F, 0.67F}) {
                frames.add(layer.compose(screen, partial * TICK).bone(ROOT).rotation());
            }
            return frames;
        }

        /** @return the root's rotation relative to the screen pose's own root */
        Vec3 rootDelta(WeaponPose pose) {
            return rootDelta(pose.bone(ROOT).rotation());
        }

        /** @return the pose the layer draws after the script */
        WeaponPose playAndCompose(AttachmentScreenLocomotion layer, Step... script) {
            play(layer, script);
            return layer.compose(screen, 0.0);
        }

        /** Ticks the screen timeline and the locomotion layer together and returns how many frames it rendered. */
        int renderTimeline(AttachmentScreenTimeline timeline, AttachmentScreenLocomotion layer, int tick) {
            timeline.tick(TICK);
            layer.tick(tick < 6 ? MovementState.STILL : tick < 20 ? forward() : airborne(), TICK);
            int frames = 0;
            for (float partial : new float[] {0.0F, 0.34F, 0.67F}) {
                WeaponPose screen = timeline.pose(this.screen, partial * TICK);
                WeaponPose composed = layer.compose(screen, partial * TICK);
                if (screen == null) {
                    // The screen released the pose: this layer must not invent one, and the grip hands the arm back.
                    assertNull(composed, "a released screen pose stays released");
                    continue;
                }
                assertNotNull(composed, "the screen owns the pose on frame " + tick);
                assertNotNull(composed.bone(ROOT), "and the root is always present");
                frames++;
            }
            return frames;
        }

        /** @return how far the root is from the screen pose's own root, in degrees */
        double rootDeltaSize(WeaponPose pose) {
            return WeaponPoseBlend.angleDegrees(screen.bone(ROOT).rotation(), pose.bone(ROOT).rotation());
        }

        private Vec3 rootDelta(Vec3 root) {
            Vec3 authored = screen.bone(ROOT).rotation();
            return new Vec3(root.x() - authored.x(), root.y() - authored.y(), root.z() - authored.z());
        }

        /**
         * Asserts the composed root is the given base root with the jump's authored root movement composed after it.
         *
         * <p>This is the contract of the additive jump layer: the delta is a rotation applied <em>after</em> whatever the
         * screen and the gait produced, never an absolute pose that replaces them.</p>
         */
        void assertRootIsJumpOverScreen(WeaponPose pose, Vec3 baseRoot, String message) {
            Vec3 expected = WeaponPoseBlend.compose(baseRoot, new Vec3(JUMP_ROOT_DEGREES, 0.0F, 0.0F));
            assertEquals(0.0F, WeaponPoseBlend.angleDegrees(expected, pose.bone(ROOT).rotation()), 1.0E-2,
                    message + " (expected " + expected + " but the root is " + pose.bone(ROOT).rotation() + ")");
        }

        void assertSamePose(WeaponPose expected, WeaponPose actual, String message) {
            for (Map.Entry<String, SampledBone> entry : expected.bones().entrySet()) {
                SampledBone bone = actual.bone(entry.getKey());
                assertNotNull(bone, message + ": " + entry.getKey() + " is present");
                if (entry.getValue().position() != null) {
                    assertNear(entry.getValue().position(), bone.position(), 1.0E-5, message + ": position");
                }
                assertEquals(entry.getValue().scale(), bone.scale(), message + ": " + entry.getKey() + " scale");
                assertEquals(0.0F, WeaponPoseBlend.angleDegrees(entry.getValue().rotation(), bone.rotation()), 1.0E-4,
                        message + ": " + entry.getKey() + " rotation");
            }
        }

        void assertSameArm(WeaponPose expected, WeaponPose actual, String bone, String message) {
            SampledBone first = expected.bone(bone);
            SampledBone second = actual.bone(bone);
            assertNotNull(first, message + ": the reference poses " + bone);
            assertNotNull(second, message + ": the composed pose poses " + bone);
            assertNear(first.position(), second.position(), 1.0E-5, message + ": position");
            assertEquals(first.scale(), second.scale(), message + ": scale");
            assertEquals(0.0F, WeaponPoseBlend.angleDegrees(first.rotation(), second.rotation()), 1.0E-4,
                    message + ": rotation");
        }

        MovementState forward() {
            return MovementState.of(1.0, 0.0, false, false);
        }

        MovementState left() {
            return MovementState.of(0.0, -1.0, false, false);
        }

        MovementState right() {
            return MovementState.of(0.0, 1.0, false, false);
        }

        MovementState forwardLeft() {
            return MovementState.of(1.0, -1.0, false, false);
        }

        MovementState forwardRight() {
            return MovementState.of(1.0, 1.0, false, false);
        }

        MovementState sprinting() {
            return MovementState.of(1.0, 0.0, true, false);
        }

        MovementState sprintingLeft() {
            return MovementState.of(0.0, -1.0, true, false);
        }

        MovementState sprintingRight() {
            return MovementState.of(0.0, 1.0, true, false);
        }

        MovementState sprintingAirborne() {
            return MovementState.of(1.0, 0.0, true, true);
        }

        MovementState airborne() {
            return MovementState.of(1.0, 0.0, false, true);
        }

        MovementState airborneLeft() {
            return MovementState.of(0.0, -1.0, false, true);
        }

        MovementState airborneRight() {
            return MovementState.of(0.0, 1.0, false, true);
        }

        MovementState airborneStill() {
            return MovementState.of(0.0, 0.0, false, true);
        }
    }
}
