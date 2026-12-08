package com.arg_studios.arg_weaponry.attachment;

import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.LEFT;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.RIGHT;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.assertNear;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.distance;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.animation.AttachmentScreenClips;
import com.arg_studios.arg_weaponry.attachment.client.animation.AttachmentScreenLocomotion;
import com.arg_studios.arg_weaponry.attachment.client.animation.AttachmentScreenTimeline;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.animation.AnimationFile;
import com.arg_studios.arg_weaponry.weapon.animation.BedrockAnimation;
import com.arg_studios.arg_weaponry.weapon.animation.LocomotionState;
import com.arg_studios.arg_weaponry.weapon.animation.MovementLayer;
import com.arg_studios.arg_weaponry.weapon.animation.MovementState;
import com.arg_studios.arg_weaponry.weapon.animation.SampledBone;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPoseBlend;
import com.arg_studios.arg_weaponry.weapon.grip.ArmPoseComposition;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Walking, sprinting and the dedicated jump clips composed over the attachment screen's own pose.
 *
 * <p>Every test drives the real {@link AttachmentScreenLocomotion} - the real {@link MovementLayer}, the real
 * {@code WeaponAnimationController} playing the real jump clips and the real cross-fade - over a real screen pose taken from
 * the shipped attachment-screen loop clip, and asserts the pose the renderer would receive. The gait clips are synthetic so a
 * restart, a snap or a dropped channel is unambiguous.</p>
 */
class AttachmentScreenLocomotionTest {

    private static final double TICK = 0.05;
    private static final String SCREEN_CLIP = AttachmentScreenClips.LOOP;

    @Test
    void walkingIsAddedOverTheScreenPoseAndNeverReplacesIt(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        WeaponPose screen = fixture.screenPose();
        AttachmentScreenLocomotion layer = fixture.locomotion();

        // Idle first: the composed pose is the screen pose, exactly.
        fixture.run(layer, 6, MovementState.STILL);
        WeaponPose idle = layer.compose(screen, 0.0);
        fixture.assertSamePose(screen, idle, "a still player leaves the screen pose untouched");
        assertEquals(LocomotionState.STANDING, layer.state(), "and the gait is standing");

        fixture.run(layer, 10, fixture.walking());
        WeaponPose walking = layer.compose(screen, 0.0);
        assertTrue(layer.jumpWeight() == 0.0F, "no jump layer is involved in a walk");
        assertEquals(LocomotionState.WALKING, layer.state(), "the gait is walking");

        // The master bone carries the screen's authored sway *plus* the gait delta; it is never replaced by the gait.
        Vec3 screenBase = screen.bone("base").rotation();
        Vec3 drawnBase = walking.bone("base").rotation();
        assertTrue(drawnBase.x() > screenBase.x() + 1.0F,
                "the gait's root delta is added to the screen's authored root (" + screenBase.x() + " -> "
                        + drawnBase.x() + ")");
        // Every bone the gait does not animate is the screen's, untouched: the arms and the weapon geometry.
        for (Map.Entry<String, SampledBone> entry : screen.bones().entrySet()) {
            if ("base".equals(entry.getKey())) {
                continue;
            }
            SampledBone composed = walking.bone(entry.getKey());
            assertNotNull(composed, entry.getKey() + " is still present in the composed pose");
            if (entry.getValue().position() != null) {
                assertNear(entry.getValue().position(), composed.position(), 1.0E-6,
                        entry.getKey() + " keeps the screen position");
            }
            if (entry.getValue().scale() != null) {
                assertNear(entry.getValue().scale(), composed.scale(), 1.0E-6,
                        entry.getKey() + " keeps the screen scale");
            }
        }
        fixture.assertSameArm(screen, walking, LEFT, "the support arm keeps the screen pose while walking");
        fixture.assertSameArm(screen, walking, RIGHT, "the other arm keeps the screen pose while walking");
    }

    @Test
    void walkingReturnsToTheScreenPoseWhenMovementStops(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        WeaponPose screen = fixture.screenPose();
        AttachmentScreenLocomotion layer = fixture.locomotion();
        fixture.run(layer, 12, fixture.walking());
        WeaponPose walking = layer.compose(screen, 0.0);
        assertTrue(distance(walking.bone("base").rotation(), screen.bone("base").rotation()) > 1.0F,
                "the walk really moved the root");

        fixture.run(layer, 20, MovementState.STILL);
        WeaponPose settled = layer.compose(screen, 0.0);
        fixture.assertSamePose(screen, settled, "the gait returns to zero and the screen pose is what is left");
    }

    @Test
    void sprintingAcceleratesTheWalkInsteadOfPlayingARunClip(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        WeaponPose screen = fixture.screenPose();
        AttachmentScreenLocomotion layer = fixture.locomotion();

        fixture.run(layer, 10, fixture.walking());
        assertEquals(LocomotionState.WALKING, layer.state(), "the gait is walking");
        Vec3 walking = layer.compose(screen, 0.0).bone("base").rotation();
        double walkRate = layer.speedScale();

        fixture.run(layer, 10, fixture.sprinting());
        assertTrue(layer.state().isWalking(), "sprinting keeps the walking state, it never selects a run clip: "
                + layer.state());
        assertTrue(layer.speedScale() > walkRate + 0.2,
                "and the walk clip plays faster (" + walkRate + " -> " + layer.speedScale() + ")");
        assertEquals(AttachmentScreenLocomotion.SPRINT_RATE, layer.speedScale(), 0.05,
                "the sprint rate is the documented multiplier");
        Vec3 sprint = layer.compose(screen, 0.0).bone("base").rotation();
        assertTrue(sprint.x() != walking.x(), "the cycle keeps advancing at the new rate (" + walking.x() + " -> "
                + sprint.x() + ")");

        fixture.run(layer, 10, fixture.walking());
        assertTrue(layer.state().isWalking(), "and it is still the same walking clip");
        assertEquals(1.0, layer.speedScale(), 0.1, "the rate returns to normal when the sprint stops");

        fixture.run(layer, 40, MovementState.STILL);
        fixture.assertSamePose(screen, layer.compose(screen, 0.0), "and the gait finally returns to the screen pose");
    }

    @Test
    void theJumpLifeCycleHandsOverThroughEveryClip(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        WeaponPose screen = fixture.screenPose();
        AttachmentScreenLocomotion layer = fixture.locomotion();
        fixture.run(layer, 4, MovementState.STILL);

        // Take-off.
        fixture.run(layer, 1, fixture.airborne());
        assertEquals(AttachmentScreenLocomotion.Jump.START, layer.jump(), "take-off starts the opening clip");
        assertNotNull(layer.jumpClipName(), "and a jump clip is playing");
        fixture.run(layer, 10, fixture.airborne());
        assertEquals(AttachmentScreenLocomotion.Jump.LOOP, layer.jump(), "the opening clip hands over to the loop");

        // The loop lifts the support hand; the jump layer owns it at full weight.
        WeaponPose airbornePose = layer.compose(screen, 0.0);
        assertEquals(1.0F, layer.jumpWeight(), 0.02F, "the jump layer reaches full weight while airborne");
        assertTrue(airbornePose.bone(LEFT).position().y() > screen.bone(LEFT).position().y() + 5.0F,
                "the support hand is where the jump loop puts it");

        // Landing starts the closing clip, and its end gives the pose back to the gait.
        fixture.run(layer, 1, fixture.grounded());
        assertEquals(AttachmentScreenLocomotion.Jump.END, layer.jump(), "landing starts the closing clip");
        fixture.run(layer, 20, fixture.grounded());
        assertEquals(AttachmentScreenLocomotion.Jump.NONE, layer.jump(), "the closing clip finishes");
        fixture.run(layer, 30, MovementState.STILL);
        assertEquals(0.0F, layer.jumpWeight(), 1.0E-3F, "and the jump layer has faded out");
        fixture.assertSamePose(screen, layer.compose(screen, 0.0),
                "the pose is the screen pose again once the jump is over");
    }

    @Test
    void creativeFlightPlaysTheOffGroundPoseInsteadOfAJumpOrTheWalk(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        WeaponPose screen = fixture.screenPose();
        AttachmentScreenLocomotion layer = fixture.locomotionWithOffGround();
        fixture.run(layer, 8, fixture.walking());
        double walkingGait = distance(layer.compose(screen, 0.0).bone("base").rotation(),
                screen.bone("base").rotation());
        assertTrue(walkingGait > 1.0, "the grounded walk really moved the root (" + walkingGait + ")");

        // Double-tapping jump in creative mode leaves the ground without a jump behind it.
        fixture.run(layer, 1, fixture.flying());
        assertEquals(AttachmentScreenLocomotion.Jump.OFF_GROUND, layer.jump(),
                "flight is airborne without a jump transition, so the off-ground pose covers it");
        assertEquals(fixture.offGroundName(), layer.jumpClipName(), "and the authored off-ground clip is what plays");

        fixture.run(layer, 8, fixture.flying());
        WeaponPose airborne = layer.compose(screen, 0.0);
        assertEquals(AttachmentScreenLocomotion.Jump.OFF_GROUND, layer.jump(), "the one loop is never restarted");
        assertEquals(1.0F, layer.jumpWeight(), 0.02F, "the off-ground layer owns the airtime");
        assertEquals(0.0F, layer.walkWeight(), 1.0E-3F, "and the grounded gait has no weight at all");
        assertTrue(airborne.bone(LEFT).position().y() > screen.bone(LEFT).position().y() + 2.0F,
                "the authored off-ground pose reaches the support hand (" + airborne.bone(LEFT).position().y() + ")");
        assertEquals(0.0F, WeaponPoseBlend.angleDegrees(screen.bone("base").rotation(),
                airborne.bone("base").rotation()), 1.0E-2,
                "no running or walking root motion is composed while the player is flying");
    }

    @Test
    void landingFromFlightHandsThePoseBackToTheGait(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        WeaponPose screen = fixture.screenPose();
        AttachmentScreenLocomotion layer = fixture.locomotionWithOffGround();
        fixture.run(layer, 8, fixture.flying());
        assertEquals(AttachmentScreenLocomotion.Jump.OFF_GROUND, layer.jump(), "the off-ground pose is playing");

        fixture.run(layer, 1, fixture.walking());
        assertEquals(AttachmentScreenLocomotion.Jump.END, layer.jump(), "touching down plays the landing clip");
        fixture.run(layer, 20, fixture.walking());
        assertEquals(AttachmentScreenLocomotion.Jump.NONE, layer.jump(), "and the landing clip finishes");
        assertEquals(0.0F, layer.jumpWeight(), 1.0E-3F, "the airborne layer fades out");
        double gait = distance(layer.compose(screen, 0.0).bone("base").rotation(),
                screen.bone("base").rotation());
        assertTrue(gait > 1.0, "and the walk is back on the ground (" + gait + ")");
    }

    @Test
    void anAirtimeWithNoJumpClipsFallsBackToTheOffGroundPose(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        WeaponPose screen = fixture.screenPose();
        AttachmentScreenLocomotion layer = fixture.locomotionWithOnlyOffGround();

        fixture.run(layer, 1, fixture.airborne());
        assertEquals(AttachmentScreenLocomotion.Jump.OFF_GROUND, layer.jump(),
                "with no take-off clip the off-ground pose covers the airtime");
        assertEquals(fixture.offGroundName(), layer.jumpClipName(), "and it is the authored clip");

        fixture.run(layer, 10, fixture.airborne());
        assertEquals(0.0F, layer.walkWeight(), 1.0E-3F, "the ground cycle is not composed in the air");
        assertEquals(0.0F, WeaponPoseBlend.angleDegrees(screen.bone("base").rotation(),
                layer.compose(screen, 0.0).bone("base").rotation()), 1.0E-2,
                "so the root is the screen pose and the off-ground pose only");
    }

    @Test
    void openInTheAirWithoutAnyAirborneClipIsStillNotAWalk(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        WeaponPose screen = fixture.screenPose();
        AttachmentScreenLocomotion layer = fixture.locomotion();
        fixture.run(layer, 6, fixture.walking());
        fixture.run(layer, 10, fixture.airborne());
        assertEquals(AttachmentScreenLocomotion.Jump.LOOP, layer.jump(), "a jump without an off-ground clip is a jump");
        assertEquals(0.0F, layer.walkWeight(), 1.0E-3F, "and the grounded walk still stops while airborne");
        fixture.assertSameArm(screen, layer.compose(screen, 0.0), RIGHT,
                "the arm the airborne clips do not pose keeps the screen pose");
    }

    @Test
    void jumpingDuringAWalkingTransitionHasNoStep(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        WeaponPose screen = fixture.screenPose();
        AttachmentScreenLocomotion layer = fixture.locomotion();
        fixture.run(layer, 3, fixture.walking());

        Vec3 previous = layer.compose(screen, 0.0).bone(LEFT).position();
        Vec3 previousBase = layer.compose(screen, 0.0).bone("base").rotation();
        double worstArm = 0.0;
        double worstBase = 0.0;
        Vec3 arm = previous;
        Vec3 base = previousBase;
        // Take off in the middle of the walk blend-in and keep the gait running underneath the whole jump.
        MovementState[] frame = {fixture.airborne()};
        for (int tick = 0; tick < 40; tick++) {
            fixture.run(layer, 1, frame[0]);
            WeaponPose composed = layer.compose(screen, 0.0);
            Vec3 nextArm = composed.bone(LEFT).position();
            Vec3 nextBase = composed.bone("base").rotation();
            worstArm = Math.max(worstArm, distance(arm, nextArm));
            worstBase = Math.max(worstBase, distance(base, nextBase));
            arm = nextArm;
            base = nextBase;
            if (tick == 10) {
                frame[0] = fixture.grounded();
            }
        }
        assertTrue(worstArm < 8.0, "no single frame moves the support hand more than 8 units during a jump ("
                + worstArm + ")");
        assertTrue(worstBase < 40.0, "and the root stays continuous (" + worstBase + " degrees)");
        assertEquals(0.0F, layer.jumpWeight(), 1.0E-3F, "and the jump layer returns to zero");
    }

    @Test
    void aWeaponWithoutJumpClipsKeepsTheLocomotionPose(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        WeaponPose screen = fixture.screenPose();
        AttachmentScreenLocomotion layer = new AttachmentScreenLocomotion();
        assertTrue(layer.bind(fixture.locomotionFile(), null, null, null), "the gait alone is enough");
        assertFalse(layer.hasJump(), "and no jump clip is bound");

        fixture.run(layer, 6, fixture.walking());
        WeaponPose walking = layer.compose(screen, 0.0);
        fixture.run(layer, 6, fixture.airborne());
        assertEquals(AttachmentScreenLocomotion.Jump.NONE, layer.jump(), "airborne with no jump clip is not a jump state");
        assertEquals(0.0F, layer.jumpWeight(), 1.0E-6F, "so no jump layer is blended in");
        WeaponPose airborne = layer.compose(screen, 0.0);
        // The gait keeps the pose: the same bones, and the same arm as the walking frame (no stuck jump pose).
        fixture.assertSameArm(walking, airborne, LEFT, "the support arm keeps the gait pose while airborne");
        fixture.assertSameArm(walking, airborne, RIGHT, "the other arm too");
    }

    @Test
    void theGripStillLandsOnItsLocatorAndBothArmsStayIndependent(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        WeaponPose screen = fixture.screenPose();
        AttachmentScreenLocomotion layer = fixture.locomotion();
        fixture.run(layer, 4, MovementState.STILL);
        fixture.run(layer, 6, fixture.airborne());
        WeaponPose authored = layer.compose(screen, 0.0);

        // The composition the renderer performs: the authored pose, the rest pose, the locator base and the coverage.
        WeaponPose composed = ArmPoseComposition.compose(fixture.attachment.weapon, authored, fixture.rest,
                fixture.attachment.base(authored), null, layer.influence(0.0), 0.0F, 1.0F);
        SampledBone arm = composed.bone(LEFT);
        assertNotNull(arm, "the support arm is composed");
        Vec3 authoredArm = authored.bone(LEFT).position();
        Vec3 referenceArm = fixture.rest.bone(LEFT).position();
        assertTrue(distance(authoredArm, referenceArm) > 4.0F, "the jump really carries the arm away from rest");
        assertNear(authoredArm, arm.position(), 1.0E-4,
                "the authored (jump) arm frame reaches the renderer, so the grip cannot displace it");
        assertNear(authored.bone(RIGHT).position(), composed.bone(RIGHT).position(), 1.0E-4,
                "the other arm keeps its own authored frame");
        assertEquals(new Vec3(1.0F, 1.5F, 1.0F), arm.scale(), "and the authored (1, 1.5, 1) stretch is preserved");

        // At rest the locator is still what the hand follows, so locomotion cannot have moved the grip base.
        // The locator itself is untouched: at rest the support palm is still exactly on it, which is the behaviour the
        // locomotion layer must never disturb (the screen loop pose deliberately carries the hand away, so it is the idle
        // frame that demonstrates the locator).
        WeaponPose idleComposed = fixture.attachment.compose("anim.model.idle", 0.0);
        fixture.attachment.assertPalmOnPosedLocator(idleComposed, "the grip locator still places the support palm");
    }

    @Test
    void theScreenPoseIsUntouchedWhenNothingMoves(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        WeaponPose screen = fixture.screenPose();
        AttachmentScreenLocomotion layer = fixture.locomotion();
        fixture.run(layer, 8, MovementState.STILL);
        WeaponPose composed = layer.compose(screen, 0.0);
        // Identity: same bones, same channels, same animation metadata - the attachment-screen life cycle is untouched.
        assertEquals(screen.bones().keySet(), composed.bones().keySet(), "the composed pose has exactly the screen bones");
        assertEquals(screen.animationName(), composed.animationName(), "and the screen clip is still the named clip");
        fixture.assertSamePose(screen, composed, "a still, grounded player leaves the screen pose bit-for-bit");
    }

    /** The shipped screen clips plus synthetic gait and jump clips, wired the way the renderer wires them. */
    private static final class Fixture {

        final ArmCompositionFixture attachment;
        final WeaponPose rest;
        private final AnimationFile locomotionFile;
        private final BedrockAnimation jumpStart;
        private final BedrockAnimation jumpLoop;
        private final BedrockAnimation jumpEnd;
        private final BedrockAnimation offGround;

        Fixture(Path root) throws Exception {
            attachment = new ArmCompositionFixture(root);
            rest = attachment.reference();
            // A gait whose root ramps linearly, so a restart or a dropped frame is measurable.
            BedrockAnimation walkForward = ArmCompositionFixture.syntheticClip("anim.model.walk_forward", """
                    {"loop": true, "animation_length": 1.0,
                     "bones": {"base": {"rotation": {"0.0": [0, 0, 0], "0.5": [40, 0, 0], "1.0": [0, 0, 0]}}}}
                    """);
            BedrockAnimation still = ArmCompositionFixture.syntheticClip("anim.model.walk_backward", """
                    {"loop": true, "animation_length": 1.0, "bones": {"base": {"rotation": [0, 0, 0]}}}
                    """);
            BedrockAnimation left = ArmCompositionFixture.syntheticClip("anim.model.walk_left", """
                    {"loop": true, "animation_length": 1.0, "bones": {"base": {"rotation": [0, 0, 0]}}}
                    """);
            BedrockAnimation right = ArmCompositionFixture.syntheticClip("anim.model.walk_right", """
                    {"loop": true, "animation_length": 1.0, "bones": {"base": {"rotation": [0, 0, 0]}}}
                    """);
            BedrockAnimation run = ArmCompositionFixture.syntheticClip("anim.model.run", """
                    {"loop": true, "animation_length": 0.5,
                     "bones": {"base": {"rotation": {"0.0": [40, 0, 0], "0.5": [120, 0, 0]}}}}
                    """);
            Map<String, BedrockAnimation> clips = new LinkedHashMap<>();
            clips.put("anim.model.walk_forward", walkForward);
            clips.put("anim.model.walk_backward", still);
            clips.put("anim.model.walk_left", left);
            clips.put("anim.model.walk_right", right);
            clips.put("anim.model.run", run);
            locomotionFile = new AnimationFile(new ResourceId("arg_pack", "synthetic/locomotion"), "1.8.0", clips);

            // The dedicated jump clips: the opening lifts the support hand, the loop holds it, the landing lowers it again.
            // Authored around the screen pose (the loop clip holds the support hand at -29.31), like a real pack would
            // author them: the opening lifts the hand a little, the loop holds it, the landing puts it back.
            jumpStart = ArmCompositionFixture.syntheticClip("anim.model.attachments_screen_jump_start", """
                    {"animation_length": 0.4,
                     "bones": {"left_hand": {"position": {"0.0": [0.4, -29.31, 0.77],
                                                              "0.4": [0.4, -20.0, 0.77]}}}}
                    """);
            jumpLoop = ArmCompositionFixture.syntheticClip("anim.model.attachments_screen_jump_loop", """
                    {"loop": true, "animation_length": 0.5,
                     "bones": {"left_hand": {"position": [0.4, -20.0, 0.77], "scale": [1, 2, 1]}}}
                    """);
            jumpEnd = ArmCompositionFixture.syntheticClip("anim.model.attachments_screen_jump_end", """
                    {"animation_length": 0.3,
                     "bones": {"left_hand": {"position": {"0.0": [0.4, -20.0, 0.77],
                                                              "0.3": [0.4, -29.31, 0.77]},
                                "scale": {"0.0": [1, 2, 1], "0.3": [1, 1.5, 1]}}}}
                    """);
            // The off-ground pose: a loop that lifts the support hand away from the screen pose, so "the authored airborne
            // pose is playing" is measurable and cannot be confused with the screen pose or with a jump clip.
            offGround = ArmCompositionFixture.syntheticClip("anim.model.attachments_screen_off_ground", """
                    {"loop": true, "animation_length": 1.0,
                     "bones": {"left_hand": {"position": {"0.0": [0.4, -29.31, 0.77],
                                                          "1.0": [0.4, -24.0, 0.77]}}}}
                    """);
        }

        AnimationFile locomotionFile() {
            return locomotionFile;
        }

        AttachmentScreenLocomotion locomotion() {
            AttachmentScreenLocomotion layer = new AttachmentScreenLocomotion();
            assertTrue(layer.bind(locomotionFile, jumpStart, jumpLoop, jumpEnd), "the clips bind");
            return layer;
        }

        /** @return a layer with the gait, the jump ladder and the dedicated off-ground pose bound, like a full pack has */
        AttachmentScreenLocomotion locomotionWithOffGround() {
            AttachmentScreenLocomotion layer = new AttachmentScreenLocomotion();
            assertTrue(layer.bind(locomotionFile, jumpStart, jumpLoop, jumpEnd, offGround),
                    "the gait, the jump clips and the off-ground clip bind");
            assertTrue(layer.hasOffGround(), "the off-ground pose is part of the layer");
            return layer;
        }

        /** @return a layer with only the gait and the off-ground pose bound, so the fallback is measurable on its own */
        AttachmentScreenLocomotion locomotionWithOnlyOffGround() {
            AttachmentScreenLocomotion layer = new AttachmentScreenLocomotion();
            assertTrue(layer.bind(locomotionFile, null, null, null, offGround),
                    "the gait and the off-ground clip bind");
            assertFalse(layer.hasJump(), "and no jump clip is bound");
            return layer;
        }

        /** @return the name the synthetic off-ground clip is authored under */
        String offGroundName() {
            return offGround.name();
        }

        /** @return a timeline playing the shipped Start/Loop/End clips, like the screen does. */
        AttachmentScreenTimeline timeline() {
            AttachmentScreenTimeline timeline = new AttachmentScreenTimeline();
            timeline.open(attachment.animations.animations().get(AttachmentScreenClips.START),
                    attachment.animations.animations().get(AttachmentScreenClips.LOOP),
                    attachment.animations.animations().get(AttachmentScreenClips.END));
            return timeline;
        }

        /** @return the authored gameplay pose the screen hands the arm back to. */
        WeaponPose gameplayPose() {
            return attachment.sample("anim.model.idle", 0.0);
        }

        WeaponPose screenPose() {
            return attachment.sample(SCREEN_CLIP, 0.5);
        }

        MovementState walking() {
            return MovementState.of(1.0, 0.0, false, false);
        }

        MovementState sprinting() {
            return MovementState.of(1.0, 0.0, true, false);
        }

        MovementState airborne() {
            return MovementState.of(1.0, 0.0, false, true);
        }

        /** Creative flight: airborne with no jump behind it, moving forward so a grounded gait would be visible if it played. */
        MovementState flying() {
            return MovementState.of(1.0, 0.0, false, true).withFlying(true);
        }

        MovementState grounded() {
            return MovementState.of(1.0, 0.0, false, false);
        }

        /** One client tick, then the three frames of that tick's render. */
        void run(AttachmentScreenLocomotion layer, int ticks, MovementState movement) {
            for (int tick = 0; tick < ticks; tick++) {
                layer.tick(movement, TICK);
                for (float partial : new float[] {0.0F, 0.34F, 0.67F}) {
                    layer.compose(screenPose(), partial * TICK);
                }
            }
        }

        void assertSamePose(WeaponPose expected, WeaponPose actual, String message) {
            for (Map.Entry<String, SampledBone> entry : expected.bones().entrySet()) {
                SampledBone bone = actual.bone(entry.getKey());
                assertNotNull(bone, message + ": " + entry.getKey() + " is present");
                assertNear(entry.getValue().position(), bone.position(), 1.0E-5,
                        message + ": " + entry.getKey() + " position");
                assertEquals(entry.getValue().scale(), bone.scale(), message + ": " + entry.getKey() + " scale");
                assertTrue(WeaponPoseBlend.angleDegrees(entry.getValue().rotation(), bone.rotation()) < 1.0E-4,
                        message + ": " + entry.getKey() + " rotation");
            }
        }

        void assertSameArm(WeaponPose expected, WeaponPose actual, String bone, String message) {
            SampledBone first = expected.bone(bone);
            SampledBone second = actual.bone(bone);
            assertNotNull(first, message + ": the screen pose animates " + bone);
            assertNotNull(second, message + ": the composed pose animates " + bone);
            assertNear(first.position(), second.position(), 1.0E-6, message + ": position");
            assertEquals(first.scale(), second.scale(), message + ": scale");
            assertTrue(WeaponPoseBlend.angleDegrees(first.rotation(), second.rotation()) < 1.0E-4,
                    message + ": rotation");
        }
    }

    @Test
    void walkingIsComposedOverEveryScreenClipAndAcrossTheirTransitions(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        WeaponPose screen = fixture.screenPose();
        AttachmentScreenLocomotion layer = fixture.locomotion();
        // Enough walking for the gait to reach full weight on the screen pose it is given.
        fixture.run(layer, 10, fixture.walking());
        double gaitOnLoop = distance(layer.compose(screen, 0.0).bone("base").rotation(),
                screen.bone("base").rotation());
        assertTrue(gaitOnLoop > 1.0, "the walk moves the root on the looping screen pose (" + gaitOnLoop + ")");

        // The same composed gait must be present whatever the screen clip is: Start, Loop and End all sit under it.
        for (String clip : new String[] {AttachmentScreenClips.START, AttachmentScreenClips.LOOP,
                AttachmentScreenClips.END}) {
            WeaponPose base = fixture.attachment.sample(clip, 0.1);
            WeaponPose composed = layer.compose(base, 0.0);
            double gait = distance(composed.bone("base").rotation(), base.bone("base").rotation());
            assertTrue(gait > 1.0, clip + " carries the locomotion contribution (" + gait + ")");
            assertEquals(base.animationName(), composed.animationName(),
                    clip + " is still the clip that names the pose");
            fixture.assertSameArm(base, composed, LEFT, clip + " keeps the screen arm pose under the gait");
            fixture.assertSameArm(base, composed, RIGHT, clip + " keeps the other arm too");
        }
    }

    @Test
    void theTimelineKeepsRunningWhileThePlayerWalks(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        AttachmentScreenTimeline timeline = fixture.timeline();
        AttachmentScreenLocomotion layer = fixture.locomotion();
        double previousGait = 0.0;
        double worstStep = 0.0;
        WeaponPose previous = null;
        for (int tick = 0; tick < 40; tick++) {
            timeline.tick(TICK);
            layer.tick(fixture.walking(), TICK);
            for (float partial : new float[] {0.0F, 0.34F, 0.67F}) {
                WeaponPose screen = timeline.pose(fixture.gameplayPose(), partial * TICK);
                assertNotNull(screen, "the screen still owns the pose while walking");
                WeaponPose composed = layer.compose(screen, partial * TICK);
                if (previous != null) {
                    worstStep = Math.max(worstStep, distance(previous.bone("base").rotation(),
                            composed.bone("base").rotation()));
                }
                previous = composed;
                previousGait = distance(composed.bone("base").rotation(), screen.bone("base").rotation());
            }
        }
        assertTrue(previousGait > 1.0, "the gait is still contributing at the end of the run");
        assertTrue(worstStep < 20.0, "Start to Loop to End stay continuous with the gait composed (worst "
                + worstStep + " degrees per frame)");
        assertFalse(timeline.clipName() == null, "and the screen is still animating");
    }

    @Test
    void idleAndWalkingBlendBothWaysWithoutAStep(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        WeaponPose screen = fixture.screenPose();
        AttachmentScreenLocomotion layer = fixture.locomotion();
        double worst = 0.0;
        Vec3 previous = null;
        // Idle -> walking -> idle -> walking, one frame at a time.
        for (int block = 0; block < 4; block++) {
            MovementState state = block % 2 == 0 ? fixture.walking() : MovementState.STILL;
            for (int tick = 0; tick < 12; tick++) {
                layer.tick(state, TICK);
                for (float partial : new float[] {0.0F, 0.34F, 0.67F}) {
                    Vec3 base = layer.compose(screen, partial * TICK).bone("base").rotation();
                    if (previous != null) {
                        worst = Math.max(worst, distance(previous, base));
                    }
                    previous = base;
                }
            }
        }
        // The synthetic walk ramp is 40 degrees over a second, so one frame is well under a degree of gait; a snap would be
        // an order of magnitude larger.
        assertTrue(worst < 6.0, "no single frame steps the root during idle <-> walking (" + worst + ")");
        fixture.assertSamePose(screen, layer.compose(screen, 0.0), "and the pose ends on idle");
    }

    @Test
    void jumpingFromIdleWalkingAndSprintingBlendsTheSameWay(@TempDir Path root) throws Exception {
        for (MovementState from : new MovementState[] {MovementState.STILL, MovementState.of(1.0, 0.0, false, false),
                MovementState.of(1.0, 0.0, true, false)}) {
            Fixture fixture = new Fixture(root);
            WeaponPose screen = fixture.screenPose();
            AttachmentScreenLocomotion layer = fixture.locomotion();
            fixture.run(layer, 8, from);
            Vec3 before = layer.compose(screen, 0.0).bone(LEFT).position();
            fixture.run(layer, 2, fixture.airborne());
            assertEquals(AttachmentScreenLocomotion.Jump.START, layer.jump(), "take-off starts the jump from " + from);
            Vec3 after = layer.compose(screen, 0.0).bone(LEFT).position();
            assertTrue(distance(before, after) < 10.0, "the hand-over into the jump has no step ("
                    + distance(before, after) + " units)");
            fixture.run(layer, 12, fixture.airborne());
            assertEquals(AttachmentScreenLocomotion.Jump.LOOP, layer.jump(), "and it reaches the loop from " + from);
            if (from.moving()) {
                assertTrue(layer.state().isWalking(), "the walking state survives the jump from " + from);
            }
        }
    }

    @Test
    void landingDuringTheStartClipAndDuringTheLoopBothBlend(@TempDir Path root) throws Exception {
        // Landing while Jump Start is still playing.
        Fixture early = new Fixture(root);
        WeaponPose screen = early.screenPose();
        AttachmentScreenLocomotion layer = early.locomotion();
        early.run(layer, 6, early.walking());
        early.run(layer, 2, early.airborne());
        assertEquals(AttachmentScreenLocomotion.Jump.START, layer.jump(), "the opening jump clip is playing");
        early.run(layer, 1, early.grounded());
        assertEquals(AttachmentScreenLocomotion.Jump.END, layer.jump(), "landing during the opening clip goes to the end");
        early.run(layer, 30, MovementState.STILL);
        assertEquals(AttachmentScreenLocomotion.Jump.NONE, layer.jump(), "and finishes");
        early.assertSamePose(screen, layer.compose(screen, 0.0), "returning to the screen pose");

        // Landing while Jump Loop is playing.
        Fixture late = new Fixture(root);
        WeaponPose lateScreen = late.screenPose();
        AttachmentScreenLocomotion lateLayer = late.locomotion();
        late.run(lateLayer, 6, late.walking());
        late.run(lateLayer, 14, late.airborne());
        assertEquals(AttachmentScreenLocomotion.Jump.LOOP, lateLayer.jump(), "the loop is playing");
        late.run(lateLayer, 1, late.grounded());
        assertEquals(AttachmentScreenLocomotion.Jump.END, lateLayer.jump(), "landing from the loop goes to the end");
        late.run(lateLayer, 30, MovementState.STILL);
        late.assertSamePose(lateScreen, lateLayer.compose(lateScreen, 0.0), "and returns to the screen pose");
    }

    @Test
    void closingTheScreenWhileMovingOrJumpingLeavesNothingBehind(@TempDir Path root) throws Exception {
        Fixture fixture = new Fixture(root);
        AttachmentScreenTimeline timeline = fixture.timeline();
        AttachmentScreenLocomotion layer = fixture.locomotion();
        for (int tick = 0; tick < 8; tick++) {
            timeline.tick(TICK);
            layer.tick(fixture.airborne(), TICK);
        }
        assertTrue(timeline.isActive(), "the screen owns the pose");
        assertEquals(AttachmentScreenLocomotion.Jump.START, layer.jump(), "a jump is in flight");

        // Close the screen in the middle of it, exactly like AttachmentScreenVisuals#reset.
        timeline.stop();
        layer.reset();
        assertFalse(timeline.isActive(), "the screen released the pose");
        assertNull(layer.compose(null, 0.0), "and nothing composes over a missing screen pose");
        assertEquals(AttachmentScreenLocomotion.Jump.NONE, layer.jump(), "the jump state is cleared");
        assertEquals(0.0F, layer.jumpWeight(), 1.0E-6F, "and its weight is zero, so no stuck pose is left");
        assertEquals(0.0F, layer.walkWeight(), 1.0E-6F, "and so is the gait's");
    }

}
