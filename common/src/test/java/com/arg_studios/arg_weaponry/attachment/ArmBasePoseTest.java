package com.arg_studios.arg_weaponry.attachment;

import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.LEFT;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.RIGHT;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.assertNear;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.distance;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.subtract;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.weapon.animation.SampledBone;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import com.arg_studios.arg_weaponry.weapon.grip.GripPoseGeometry;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

/**
 * The dynamic base pose: the installed attachment's locator, and nothing else, decides where the support hand rests.
 *
 * <p>These tests assert the final composed transform - the palm's position in weapon space and the arm's rotation matrix -
 * not a weight or a non-null value. They use the shipped M100 DMR, its shipped skeleton grip and its shipped animation file.</p>
 */
class ArmBasePoseTest {

    @Test
    void anAttachmentLocatorProducesTheDynamicBasePose(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        WeaponPose authored = fixture.sample("anim.model.idle", 1.0);
        GripPoseGeometry.Placement placement = fixture.placement(authored);
        WeaponPose base = fixture.base(authored);
        SampledBone baseArm = base.bone(LEFT);
        assertNotNull(baseArm, "the base places the support arm");

        WeaponPose idle = fixture.compose(authored, fixture.influence("anim.model.idle", 1.0), base, null, 0.0F,
                1.0F);
        SampledBone arm = idle.bone(LEFT);
        assertNotNull(arm, "the idle pose composes the support arm");
        assertNear(baseArm.position(), arm.position(), 1.0E-5,
                "idle keeps the locator-defined base position exactly");
        assertNear(Vec3.ZERO, arm.rotation(), 1.0E-4,
                "an unrotated locator leaves the authored rest orientation: the BASE channel is zero");
        assertNear(fixture.referenceScale(), arm.scale(), 1.0E-6,
                "the authored rest scale is applied to the drawn arm");

        fixture.assertPalmOnPosedLocator(idle, "idle");
    }

    @Test
    void aDifferentAttachmentLocatorProducesADifferentBasePose(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        WeaponPose authored = fixture.sample("anim.model.idle", 1.0);
        Vec3 shift = new Vec3(0.0F, 4.0F, 2.0F);
        GripPoseGeometry.Placement shipped = fixture.placement(authored, fixture.locator);
        GripPoseGeometry.Placement moved = fixture.placement(authored, fixture.shiftedLocator(shift));

        assertNotNull(moved, "the shifted locator resolves");
        assertTrue(distance(new Vec3(shipped.locator().x, shipped.locator().y, shipped.locator().z),
                        new Vec3(moved.locator().x, moved.locator().y, moved.locator().z)) > 1.0F,
                "moving the locator moves the target");
        WeaponPose shippedBase = fixture.base(authored, fixture.locator);
        WeaponPose movedBase = fixture.base(authored, fixture.shiftedLocator(shift));
        Vec3 shippedOffset = shippedBase.bone(LEFT).position();
        Vec3 movedOffset = movedBase.bone(LEFT).position();
        assertTrue(distance(shippedOffset, movedOffset) > 1.0F,
                "a different attachment locator produces a different dynamic base pose");

        // The animation resources are untouched: the same idle clip, composed against the new base, follows the new locator.
        WeaponPose idleWithShippedGrip = fixture.compose(authored, fixture.influence("anim.model.idle", 1.0),
                shippedBase, null, 0.0F, 1.0F);
        WeaponPose idleWithMovedGrip = fixture.compose(authored, fixture.influence("anim.model.idle", 1.0),
                movedBase, null, 0.0F, 1.0F);
        assertTrue(distance(idleWithShippedGrip.bone(LEFT).position(), idleWithMovedGrip.bone(LEFT).position()) > 1.0F,
                "changing the attachment changes the final base pose without re-authoring the clip");
        fixture.assertPalmOnPosedLocator(idleWithMovedGrip, fixture.shiftedLocator(shift),
                "moved grip, same idle clip");
        assertNear(idleWithShippedGrip.bone(RIGHT).position(), idleWithMovedGrip.bone(RIGHT).position(), 1.0E-4,
                "the arm the attachment does not place is unaffected by its locator");
    }
}
