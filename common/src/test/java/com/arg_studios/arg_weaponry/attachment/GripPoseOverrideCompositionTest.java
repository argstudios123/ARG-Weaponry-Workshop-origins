package com.arg_studios.arg_weaponry.attachment;

import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.LEFT;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.RIGHT;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.add;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.angleDegrees;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.assertNear;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.assertSameRotation;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.distance;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.rotationMatrix;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.subtract;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.weapon.animation.BoneInfluence;
import com.arg_studios.arg_weaponry.weapon.animation.SampledBone;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import com.arg_studios.arg_weaponry.weapon.grip.GripPoseBlend;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import org.joml.Matrix3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

/**
 * {@code grip_pose_overrides} inside the additive architecture: the override refines the locator base, never replaces it.
 */
class GripPoseOverrideCompositionTest {

    private static final String OVERRIDE = "anim.model.grip_pose";

    @Test
    void theOverrideIsAnAdditiveRefinementOfTheLocatorBase(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        WeaponPose authored = fixture.sample("anim.model.idle", 0.0);
        BoneInfluence influence = fixture.influence("anim.model.idle", 0.0);
        WeaponPose base = fixture.base(authored);
        WeaponPose override = fixture.sample(OVERRIDE, 0.0);
        Vec3 reference = fixture.reference().bone(LEFT).position();

        WeaponPose withoutOverride = fixture.compose(authored, influence, base, override, 0.0F, 1.0F);
        assertNear(base.bone(LEFT).position(), withoutOverride.bone(LEFT).position(), 1.0E-6,
                "weight zero is the bare locator base");
        assertNear(Vec3.ZERO, withoutOverride.bone(LEFT).rotation(), 1.0E-6,
                "weight zero leaves the base orientation");

        WeaponPose withOverride = fixture.compose(authored, influence, base, override, 1.0F, 1.0F);
        assertNear(add(base.bone(LEFT).position(), subtract(override.bone(LEFT).position(), reference)),
                withOverride.bone(LEFT).position(), 1.0E-4,
                "the override's authored position is an offset over the locator, not an absolute pose");
        assertSameRotation(rotationMatrix(fixture.weapon.bone(LEFT), override.bone(LEFT).rotation()),
                rotationMatrix(fixture.weapon.bone(LEFT), withOverride.bone(LEFT).rotation()),
                "the override's authored orientation is preserved exactly (unrotated locator)");
        assertNear(fixture.reference().bone(RIGHT).position(), withOverride.bone(RIGHT).position(), 1.0E-4,
                "the override's rest-valued right hand leaves the right base untouched");
        assertTrue(distance(withOverride.bone(LEFT).position(), base.bone(LEFT).position()) > 0.5F,
                "the override really does refine where the hand sits");
    }

    @Test
    void theSameOverrideAnimationFollowsADifferentLocator(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        WeaponPose authored = fixture.sample("anim.model.idle", 0.0);
        BoneInfluence influence = fixture.influence("anim.model.idle", 0.0);
        WeaponPose override = fixture.sample(OVERRIDE, 0.0);
        Vec3 shift = new Vec3(0.0F, 4.0F, 2.0F);
        WeaponPose shippedBase = fixture.base(authored, fixture.locator);
        WeaponPose movedBase = fixture.base(authored, fixture.shiftedLocator(shift));

        WeaponPose shipped = fixture.compose(authored, influence, shippedBase, override, 1.0F, 1.0F);
        WeaponPose moved = fixture.compose(authored, influence, movedBase, override, 1.0F, 1.0F);

        assertNear(add(shipped.bone(LEFT).position(), shift), moved.bone(LEFT).position(), 1.0E-3,
                "the same override animation follows the new locator by exactly the locator shift");
        assertSameRotation(rotationMatrix(fixture.weapon.bone(LEFT), shipped.bone(LEFT).rotation()),
                rotationMatrix(fixture.weapon.bone(LEFT), moved.bone(LEFT).rotation()),
                "the override orientation is identical on both locators");
        assertTrue(distance(shipped.bone(LEFT).position(), moved.bone(LEFT).position()) > 1.0F,
                "changing the attachment locator changes the final base pose even with the same override clip");
    }

    @Test
    void theOverrideBlendReturnsExactlyToTheLocatorBase(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        WeaponPose authored = fixture.sample("anim.model.idle", 0.0);
        BoneInfluence influence = fixture.influence("anim.model.idle", 0.0);
        WeaponPose base = fixture.base(authored);
        WeaponPose override = fixture.sample(OVERRIDE, 0.0);
        Vec3 reference = fixture.reference().bone(LEFT).position();
        Vec3 delta = subtract(override.bone(LEFT).position(), reference);

        GripPoseBlend blend = new GripPoseBlend();
        assertEquals(0.5F, blend.advance(0.1, true, 0.2, 0.2), 1.0E-6F,
                "blend_in reaches half of the override offset after half its duration");
        WeaponPose half = fixture.compose(authored, influence, base, override, blend.weight(), 1.0F);
        assertNear(add(base.bone(LEFT).position(), new Vec3(delta.x() * 0.5F, delta.y() * 0.5F,
                        delta.z() * 0.5F)), half.bone(LEFT).position(), 1.0E-4,
                "the blend weight scales the additive offset");

        assertEquals(1.0F, blend.advance(0.1, true, 0.2, 0.2), 1.0E-6F);
        WeaponPose full = fixture.compose(authored, influence, base, override, blend.weight(), 1.0F);
        assertEquals(0.5F, Math.abs(angleDegrees(rotationMatrix(fixture.weapon.bone(LEFT), Vec3.ZERO),
                        rotationMatrix(fixture.weapon.bone(LEFT), half.bone(LEFT).rotation())))
                        / Math.abs(angleDegrees(rotationMatrix(fixture.weapon.bone(LEFT), Vec3.ZERO),
                        rotationMatrix(fixture.weapon.bone(LEFT), full.bone(LEFT).rotation()))), 0.05,
                "the rotation offset is slerped by the same weight");

        // The override stops applying (its plan stops matching, or it is removed with the attachment): blend_out returns
        // the additive offset to exactly zero, at the exact locator base.
        assertEquals(0.5F, blend.advance(0.1, false, 0.2, 0.2), 1.0E-6F, "blend_out controls the return");
        WeaponPose leaving = fixture.compose(authored, influence, base, override, blend.weight(), 1.0F);
        assertTrue(distance(leaving.bone(LEFT).position(), base.bone(LEFT).position()) > 0.1F,
                "halfway out, the hand is still on its way back");
        assertEquals(0.0F, blend.advance(0.2, false, 0.2, 0.2), 1.0E-6F);
        WeaponPose restored = fixture.compose(authored, influence, base, override, blend.weight(), 1.0F);
        assertNear(base.bone(LEFT).position(), restored.bone(LEFT).position(), 1.0E-6,
                "when the override finishes the exact locator base is restored");
        assertNear(Vec3.ZERO, restored.bone(LEFT).rotation(), 1.0E-6,
                "and so is the base orientation");
        fixture.assertPalmOnLocator(restored, fixture.placement(authored), "override finished");
    }

    @Test
    void theOverrideAndAnOrdinaryAnimationShareOneBase(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        WeaponPose override = fixture.sample(OVERRIDE, 0.0);
        WeaponPose reload = fixture.sample("anim.model.reload", 1.1);
        BoneInfluence reloadInfluence = fixture.influence("anim.model.reload", 1.1);
        WeaponPose base = fixture.base(reload);
        WeaponPose reference = fixture.reference();
        Vec3 basePosition = base.bone(LEFT).position();

        // While the clip holds the rest pose the override is what refines the grip the player sees.
        WeaponPose idle = fixture.sample("anim.model.idle", 0.0);
        WeaponPose refined = fixture.compose(idle, fixture.influence("anim.model.idle", 0.0), base, override, 1.0F, 1.0F);
        Vec3 refinedExpected = add(basePosition,
                subtract(override.bone(LEFT).position(), reference.bone(LEFT).position()));
        assertNear(refinedExpected, refined.bone(LEFT).position(), 1.0E-4,
                "the override refines the locator base while the clip is at rest");

        // Once the clip carries the arm away, the authored frame is drawn exactly: the override refines where the grip is,
        // it never displaces the reload from the magazine it reaches for.
        WeaponPose pose = fixture.compose(reload, reloadInfluence, base, override, 1.0F, 1.0F);
        assertNear(reload.bone(LEFT).position(), pose.bone(LEFT).position(), 1.0E-4,
                "a reload is drawn as its authored frame even with an override installed");
        assertSameRotation(rotationMatrix(fixture.weapon.bone(LEFT), reload.bone(LEFT).rotation()),
                rotationMatrix(fixture.weapon.bone(LEFT), pose.bone(LEFT).rotation()),
                "and keeps its authored orientation");
        assertTrue(distance(pose.bone(LEFT).position(), basePosition) > 1.0F,
                "the reload really moves the hand away from the refined grip");
    }
}
