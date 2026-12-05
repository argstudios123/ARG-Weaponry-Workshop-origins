package com.arg_studios.arg_weaponry.attachment;

import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.LEFT;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.RIGHT;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.add;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.assertNear;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.assertSameRotation;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.distance;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.rotationMatrix;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.subtract;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.weapon.animation.BedrockAnimation;
import com.arg_studios.arg_weaponry.weapon.animation.BoneInfluence;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

/**
 * Animation transitions: the base survives every clip change, and an outgoing clip cannot restore an absolute pose.
 */
class ArmAnimationTransitionTest {

    @Test
    void reloadToIdleKeepsTheSameBaseThroughout(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        assertTransitionReturnsToBase(fixture, "anim.model.reload", 2.4, 0.4);
    }

    @Test
    void inspectToIdleKeepsTheSameBaseThroughout(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        assertTransitionReturnsToBase(fixture, "anim.model.inspect", 3.125, 0.4);
    }

    @Test
    void reloadToInspectBlendsTheAdditiveOffsets(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        WeaponPose reload = fixture.sample("anim.model.reload", 1.1);
        BoneInfluence reloadInfluence = fixture.influence("anim.model.reload", 1.1);
        WeaponPose inspect = fixture.sample("anim.model.inspect", 3.0);
        BoneInfluence inspectInfluence = fixture.influence("anim.model.inspect", 3.0);
        Vec3 reference = fixture.reference().bone(LEFT).position();

        for (float weight = 0.0F; weight <= 1.0F; weight += 0.25F) {
            WeaponPose visible = ArmCompositionFixture.blend(reload, inspect, weight);
            WeaponPose pose = fixture.composeCrossFade(reload, reloadInfluence, inspect, inspectInfluence, weight);
            assertNear(visible.bone(LEFT).position(), pose.bone(LEFT).position(), 1.0E-4,
                    "at cross-fade weight " + weight + " the blended authored frame is drawn");
            assertSameRotation(rotationMatrix(fixture.weapon.bone(LEFT), visible.bone(LEFT).rotation()),
                    rotationMatrix(fixture.weapon.bone(LEFT), pose.bone(LEFT).rotation()),
                    "at cross-fade weight " + weight + " the orientation is the blended authored orientation");
            assertNear(fixture.reference().bone(RIGHT).position(), pose.bone(RIGHT).position(), 1.0E-4,
                    "the other arm stays on its own base during the cross-fade");
        }
    }

    @Test
    void anInterruptionCannotRestoreAnAbsolutePose(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        // A shot interrupts a reload. Both clips are absolute poses; the composed result has to be the shared base plus the
        // blended additive offset at every step, and exactly the base when the shot's rest-valued arm channels win.
        WeaponPose reload = fixture.sample("anim.model.reload", 1.1);
        BoneInfluence reloadInfluence = fixture.influence("anim.model.reload", 1.1);
        WeaponPose fire = fixture.sample("anim.model.fire", 0.1);
        BoneInfluence fireInfluence = fixture.influence("anim.model.fire", 0.1);
        Vec3 reference = fixture.reference().bone(LEFT).position();

        for (float weight : new float[] {0.0F, 0.3F, 0.6F, 0.85F, 1.0F}) {
            WeaponPose visible = ArmCompositionFixture.blend(reload, fire, weight);
            WeaponPose pose = fixture.composeCrossFade(reload, reloadInfluence, fire, fireInfluence, weight);
            fixture.assertDrawnArm(visible, pose, "an interruption at weight " + weight);
        }
        WeaponPose finished = fixture.composeCrossFade(reload, reloadInfluence, fire, fireInfluence, 1.0F);
        assertNear(fixture.base(fire).bone(LEFT).position(), finished.bone(LEFT).position(), 1.0E-5,
                "when the shot wins, the hand is on the locator base again");
    }

    @Test
    void loopingClipsAndPlaybackRatesDoNotChangeTheBase(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        BedrockAnimation idle = fixture.animations.animations().get("anim.model.idle");
        assertNotNull(idle, "the shipped idle clip");
        double length = idle.lengthSeconds();

        WeaponPose startAuthored = fixture.sample("anim.model.idle", 0.0);
        WeaponPose wrappedAuthored = fixture.sample("anim.model.idle", length);
        WeaponPose start = fixture.compose(startAuthored, fixture.influence("anim.model.idle", 0.0),
                fixture.base(startAuthored), null, 0.0F, 1.0F);
        WeaponPose wrapped = fixture.compose(wrappedAuthored, fixture.influence("anim.model.idle", length),
                fixture.base(wrappedAuthored), null, 0.0F, 1.0F);
        assertNear(start.bone(LEFT).position(), wrapped.bone(LEFT).position(), 1.0E-5,
                "the idle loop boundary returns the hand to the same base");

        // A looping clip whose arm channels are a constant non-rest pose holds that offset across the wrap as well.
        BedrockAnimation loopingOffset = ArmCompositionFixture.syntheticClip("anim.test.loop_offset", """
                {"loop": true, "animation_length": 1.0,
                 "bones": {"left_hand": {"rotation": [10, -5, 20], "position": [1, -2, 3]}}}
                """);
        WeaponPose atZero = fixture.compose(ArmCompositionFixture.sample(loopingOffset, 0.0),
                ArmCompositionFixture.influence(loopingOffset, 0.0), fixture.base(), null, 0.0F, 1.0F);
        WeaponPose atWrap = fixture.compose(ArmCompositionFixture.sample(loopingOffset, 1.0),
                ArmCompositionFixture.influence(loopingOffset, 1.0), fixture.base(), null, 0.0F, 1.0F);
        assertNear(atZero.bone(LEFT).position(), atWrap.bone(LEFT).position(), 1.0E-5,
                "a looping additive offset is continuous across the wrap");

        // A retimed clip is sampled at the same authored time; the track's own end is where the offset reaches zero, whatever
        // real time it took to get there.
        for (double authoredTime : new double[] {2.52, 2.6, 2.9}) {
            WeaponPose authored = fixture.sample("anim.model.reload", authoredTime);
            WeaponPose pose = fixture.compose(authored, fixture.influence("anim.model.reload", authoredTime),
                    fixture.base(authored), null, 0.0F, 1.0F);
            assertNear(fixture.base(authored).bone(LEFT).position(), pose.bone(LEFT).position(), 1.0E-5,
                    "the authored track end at " + authoredTime + "s is the base at any playback rate");
        }
    }

    private static void assertTransitionReturnsToBase(ArmCompositionFixture fixture, String clip, double fromTime,
                                                      double toIdleTime) {
        WeaponPose outgoing = fixture.sample(clip, fromTime);
        BoneInfluence outgoingInfluence = fixture.influence(clip, fromTime);
        WeaponPose idle = fixture.sample("anim.model.idle", toIdleTime);
        BoneInfluence idleInfluence = fixture.influence("anim.model.idle", toIdleTime);
        Vec3 reference = fixture.reference().bone(LEFT).position();
        Vec3 outgoingBase = fixture.base(outgoing).bone(LEFT).position();
        assertTrue(distance(fixture.compose(outgoing, outgoingInfluence, fixture.base(outgoing), null, 0.0F, 1.0F)
                .bone(LEFT).position(), outgoingBase) > 1.0F, "the outgoing clip really is away from the base");

        for (float weight = 0.0F; weight <= 1.0F; weight += 0.2F) {
            WeaponPose visible = ArmCompositionFixture.blend(outgoing, idle, weight);
            WeaponPose pose = fixture.composeCrossFade(outgoing, outgoingInfluence, idle, idleInfluence, weight);
            fixture.assertDrawnArm(visible, pose, clip + " -> idle at weight " + weight);
            assertSameRotation(rotationMatrix(fixture.weapon.bone(LEFT), visible.bone(LEFT).rotation()),
                    rotationMatrix(fixture.weapon.bone(LEFT), pose.bone(LEFT).rotation()),
                    clip + " -> idle at weight " + weight + " keeps the blended authored orientation");
        }
        WeaponPose finished = fixture.compose(idle, idleInfluence, fixture.base(idle), null, 0.0F, 1.0F);
        assertNear(fixture.base(idle).bone(LEFT).position(), finished.bone(LEFT).position(), 1.0E-5,
                clip + " -> idle finishes on the exact dynamic base");
        fixture.assertPalmOnPosedLocator(finished, clip + " -> idle palm");
    }
}
