package com.arg_studios.arg_weaponry.weapon.grip;

import com.arg_studios.arg_weaponry.attachment.connector.AttachmentConnector;
import com.arg_studios.arg_weaponry.attachment.connector.ConnectorTransform;
import com.arg_studios.arg_weaponry.weapon.animation.SampledBone;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import com.arg_studios.arg_weaponry.weapon.model.BoneMesh;
import com.arg_studios.arg_weaponry.weapon.model.BoneTransformPolicy;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.List;

/**
 * The rigid placement of the support arm onto an attachment's locator, as numbers.
 *
 * <h2>What is placed on what</h2>
 * <p>The point that reaches the locator is the <strong>visible palm</strong>, not the arm bone's pivot. The renderer maps
 * the player's native arm onto the arm rig bone's reference cube by <em>centre</em> ({@code ArmPlacement}), and the native
 * arm is authored with {@code +Y} pointing down its length, so the hand is the reference cube's end at {@code min Y}. The
 * bone pivot sits about two units above it - small, but it is the difference between a hand on the grip and a hand floating
 * off it, and it is not a constant: a pack can author the pivot anywhere.</p>
 *
 * <h2>Where the locator is</h2>
 * <p>The locator is resolved through the <em>host</em> chain - the weapon's own {@code am_<slot>} connector - and the
 * attachment mount, then through the attachment's hierarchy. Skipping the host chain is what made the hand land beside the
 * weapon instead of on the grip: the mount placement takes a bone name, and a slot name is not a bone.</p>
 *
 * <p>Pure: no {@code PoseStack}, no client type, so the whole placement is asserted headlessly.</p>
 */
public final class GripPoseGeometry {

    /** A placement longer than this is treated as broken and ignored, in model units. */
    public static final float MAX_REACH_UNITS = 512.0F;

    private GripPoseGeometry() {
    }

    /**
     * The solved placement.
     *
     * @param armBone    the arm rig bone that receives the offset
     * @param offset     the additive offset in the arm bone's parent frame
     * @param rotation   the locator's authored rotation as the bone's animation channel (raw Bedrock degrees), or
     *                   {@code null} when it is unrotated
     * @param locator    the locator point in weapon model space
     * @param palmBefore the visible palm in weapon model space before the offset, for diagnostics
     */
    public record Placement(String armBone, Vec3 offset, Vec3 rotation, Vector3f locator, Vector3f palmBefore) {
    }

    /**
     * Places the visible palm of one arm rig bone on an attachment's locator, solving against the same pose that is drawn.
     *
     * <p>This is the single-pose form: it is only correct when {@code pose} is the weapon's rest pose, which is the case
     * for the shipping content probes. The runtime uses
     * {@link #place(WeaponModel, WeaponPose, WeaponPose, ModelBone, WeaponModel, AttachmentConnector, AttachmentConnector,
     * ModelBone, Vec3, Vec3)} so the grip stays rigid while an authored clip animates the arm's parent.</p>
     *
     * @param weapon     the weapon model
     * @param pose       the pose the frame draws, may be {@code null}
     * @param armBone    the arm rig bone the renderer draws the arm at
     * @param attachment the attachment model that owns the locator
     * @param host       the weapon's connector for that slot
     * @param own        the attachment's connector
     * @param locator    the locator bone of the attachment model
     * @return the placement, or {@code null} when an input cannot be resolved
     */
    public static Placement place(WeaponModel weapon, WeaponPose pose, ModelBone armBone, WeaponModel attachment,
                                  AttachmentConnector host, AttachmentConnector own, ModelBone locator) {
        return place(weapon, pose, pose, armBone, attachment, host, own, locator, null, null);
    }

    /**
     * Places the visible palm of one arm rig bone on an attachment's locator, oriented from the locator or the rest pose.
     *
     * @param weapon            the weapon model
     * @param pose              the pose the frame draws, may be {@code null}
     * @param armBone           the arm rig bone the renderer draws the arm at
     * @param attachment        the attachment model that owns the locator
     * @param host              the weapon's connector for that slot
     * @param own               the attachment's connector
     * @param locator           the locator bone of the attachment model
     * @param referenceRotation the arm bone's rotation channel in the weapon's rest pose, may be {@code null}
     * @return the placement, or {@code null} when an input cannot be resolved
     */
    public static Placement place(WeaponModel weapon, WeaponPose pose, ModelBone armBone, WeaponModel attachment,
                                  AttachmentConnector host, AttachmentConnector own, ModelBone locator,
                                  Vec3 referenceRotation) {
        return place(weapon, pose, pose, armBone, attachment, host, own, locator, referenceRotation, null);
    }

    /**
     * Places the visible palm of one arm rig bone on an attachment's locator, solved against the rest pose.
     *
     * <p><strong>Why the solve pose and the drawn pose are two different arguments.</strong> The grip is a <em>rigid</em>
     * property of the installed attachment: one constant placement of the support arm's rest
     * pose onto the locator. The solve therefore has to happen against the pose the clips were authored against - the
     * weapon's rest pose - and never against the pose that happens to be drawn this frame.</p>
     *
     * <p>Solving against the drawn pose instead folds that pose's own ancestor animation into the offset, and the offset
     * then fights the authored animation. The shipped M100 is the exact case: {@code left_hand}'s parent is
     * {@code magazine_with_LH}, and {@code anim.model.reload} / {@code anim.model.inspect} rotate that bone by more than
     * seventy degrees to carry the hand to the magazine. A per-pose solve compensated for that rotation, so the composed
     * hand stopped keeping its authored relationship to the magazine: measured against the authored animation shifted by
     * the constant grip offset, the hand was up to <strong>19.78 units</strong> away during the reload and
     * <strong>12.64 units</strong> during the inspect. With the rest solve the same measurement is exact to floating-point
     * precision on every sampled frame, which is why this overload exists.</p>
     *
     * <p>The returned offset is nevertheless expressed in the <em>drawn</em> pose's parent frame, because that is the space
     * the renderer's position channel lives in. The conversion only undoes the bones between the bone the arm and the
     * locator share (the master bone, {@code base}) and the arm, so the master bone's own animation still carries the grip
     * with it - the hand stays on the locator while the weapon sways, tilts or is corrected by the ADS constraint.</p>
     *
     * @param weapon            the weapon model
     * @param visible           the pose the frame draws, used only to express the offset in its parent frame; may be
     *                          {@code null}
     * @param reference         the weapon's rest pose, the pose the clips were authored against; may be {@code null}
     * @param armBone           the arm rig bone the renderer draws the arm at
     * @param attachment        the attachment model that owns the locator
     * @param host              the weapon's connector for that slot
     * @param own               the attachment's connector
     * @param locator           the locator bone of the attachment model
     * @param referenceRotation the arm bone's rotation channel in the weapon's rest pose, may be {@code null}
     * @param baseScale         the scale channel the base pose applies, may be {@code null} for the unscaled arm
     * @return the placement, or {@code null} when an input cannot be resolved
     */
    public static Placement place(WeaponModel weapon, WeaponPose visible, WeaponPose reference, ModelBone armBone,
                                  WeaponModel attachment, AttachmentConnector host, AttachmentConnector own,
                                  ModelBone locator, Vec3 referenceRotation, Vec3 baseScale) {
        if (weapon == null || armBone == null || attachment == null || host == null || own == null || locator == null) {
            return null;
        }
        WeaponPose restPose = reference == null ? WeaponPose.NONE : reference;
        Matrix4f locatorMatrix = chainMatrix(weapon, host.boneName(), restPose, true);
        Matrix4f parentRest = chainMatrix(weapon, armBone.name(), restPose, false);
        if (locatorMatrix == null || parentRest == null) {
            return null;
        }
        locatorMatrix.mul(ConnectorTransform.mountPlacement(weapon, host.boneName()));
        locatorMatrix.mul(ConnectorTransform.attachmentPlacement(attachment, own));
        locatorMatrix.mul(chainMatrix(attachment, locator.name(), null, true));
        Vector3f target = locatorMatrix.transformPosition(toVector(locator.pivot()));

        Vector3f palmLocal = palmPoint(armBone);
        if (palmLocal == null) {
            return null;
        }
        // The channel the base applies to the bone: the locator's authored rotation when it has one, otherwise the bone's
        // rest channel (the reference rotation), so an unrotated locator means "keep the rest orientation". It is the raw
        // Bedrock-space triple, because the renderer adds an animation channel to the bone's authored rotation and then
        // converts the sum. Pre-converting here would be converted a second time and cancel itself out.
        Vec3 locatorRotation = locator.rotation() == null || locator.rotation().isZero() ? null : locator.rotation();
        Vec3 rotation = locatorRotation != null ? locatorRotation : referenceRotation;
        Vec3 referencePosition = positionOf(reference, armBone.name());
        // The palm is measured under the base orientation AND the base scale, not under the animation's, so the offset that is
        // returned really does land the palm on the locator once the base channels are applied. A scaled arm reaches further
        // from the pivot; ignoring that here would put the authored stretch past the grip. The reference position channel is
        // part of the measurement because it is part of the authored pose the shift is applied to: the base's position
        // replaces that channel, so leaving it out would move the hand by the rotated reference position.
        Vector3f palm = new Matrix4f(parentRest).mul(armTransform(armBone, referencePosition, rotation, baseScale))
                .transformPosition(new Vector3f(palmLocal));
        // The rigid grip shift: where the rest palm has to move, in weapon model space, for this attachment.
        Vector3f shift = new Vector3f(target).sub(palm);
        Vector3f offset = parentOffset(weapon, visible, restPose, armBone, host, shift);
        if (offset == null) {
            return null;
        }
        // The composition adds (authored - reference) to this channel, so the reference position has to be part of it: the
        // rendered channel then is exactly "the grip shift plus the authored position", at every influence weight.
        if (referencePosition != null) {
            offset.add(referencePosition.x(), referencePosition.y(), referencePosition.z());
        }
        if (!finite(target) || !finite(palm) || !finite(offset) || offset.length() > MAX_REACH_UNITS) {
            return null;
        }
        return new Placement(armBone.name(), new Vec3(offset.x, offset.y, offset.z), rotation, target, palm);
    }

    /**
     * Re-expresses a rest-pose grip shift in the parent frame of the pose being drawn.
     *
     * <p>The shift lives in the frame the arm and the locator share - their lowest common ancestor, which is the model's
     * master bone ({@code base}) on every shipped rig. Only the bones <em>below</em> that ancestor and above the arm can
     * move the arm away from the locator, so only those bones are undone here:</p>
     * <ul>
     *     <li>undoing the whole live parent chain would also undo {@code base}, so a weapon sway would drag the grip off the
     *     attachment instead of carrying it;</li>
     *     <li>undoing nothing would rotate the grip with the authored parent animation - the M100's
     *     {@code magazine_with_LH} - which is the distortion of the authored reload and inspect this method prevents.</li>
     * </ul>
     *
     * @return the shift in the drawn parent frame, or {@code null} when the chain cannot be built
     */
    private static Vector3f parentOffset(WeaponModel weapon, WeaponPose visible, WeaponPose restPose, ModelBone armBone,
                                         AttachmentConnector host, Vector3f shift) {
        String shared = sharedAncestor(weapon, armBone.name(), host.boneName());
        Vector3f sharedShift = new Vector3f(shift);
        if (shared != null) {
            Matrix4f sharedRest = chainMatrix(weapon, shared, restPose, true);
            if (sharedRest == null) {
                return null;
            }
            sharedShift = new Matrix4f(sharedRest).invert().transformDirection(sharedShift);
        }
        Matrix4f matrix = new Matrix4f();
        boolean belowShared = shared == null;
        for (ModelBone bone : ConnectorTransform.chain(weapon, armBone.name())) {
            if (bone.name().equals(armBone.name())) {
                break;
            }
            if (!belowShared) {
                belowShared = bone.name().equals(shared);
                continue;
            }
            matrix.mul(boneMatrix(bone, visible == null ? null : visible.bone(bone.name())));
        }
        if (!finite(sharedShift)) {
            return null;
        }
        Vector3f result = new Matrix4f(matrix).invert().transformDirection(sharedShift);
        return finite(result) ? result : null;
    }

    /**
     * @return the deepest bone both chains contain - the frame whose animation carries the arm and the locator together -
     *         or {@code null} when the two bones live in different trees
     */
    private static String sharedAncestor(WeaponModel model, String armBone, String hostBone) {
        List<ModelBone> arm = ConnectorTransform.chain(model, armBone);
        List<ModelBone> host = ConnectorTransform.chain(model, hostBone);
        String shared = null;
        for (int index = 0; index < Math.min(arm.size(), host.size()); index++) {
            if (!arm.get(index).name().equals(host.get(index).name())) {
                break;
            }
            shared = arm.get(index).name();
        }
        return shared;
    }

    /** @return one bone's transform under one position, rotation and scale channel, the exact steps the renderer publishes */
    private static Matrix4f armTransform(ModelBone bone, Vec3 position, Vec3 rotation, Vec3 scale) {
        Matrix4f matrix = new Matrix4f();
        for (BoneTransformPolicy.Step step : BoneTransformPolicy.steps(bone, position, rotation, scale)) {
            Vec3 value = step.value();
            switch (step.kind()) {
                case TRANSLATE -> matrix.translate(value.x(), value.y(), value.z());
                case ROTATE_Z -> matrix.rotateZ((float) Math.toRadians(value.z()));
                case ROTATE_Y -> matrix.rotateY((float) Math.toRadians(value.y()));
                case ROTATE_X -> matrix.rotateX((float) Math.toRadians(value.x()));
                case SCALE -> matrix.scale(value.x(), value.y(), value.z());
            }
        }
        return matrix;
    }

    /** @return the position channel a pose gives one bone, or {@code null} when it does not author one */
    private static Vec3 positionOf(WeaponPose pose, String boneName) {
        SampledBone sampled = pose == null ? null : pose.bone(boneName);
        return sampled == null ? null : sampled.position();
    }

    /**
     * @param bone an arm rig bone
     * @return the centre of its hand end in the bone frame, or {@code null} when it carries no cube geometry
     */
    public static Vector3f palmPoint(ModelBone bone) {
        float[] bounds = {Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY,
                Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY};
        boolean any = false;
        for (BoneMesh mesh : bone.meshes()) {
            if (mesh.source() != BoneMesh.Source.CUBE) {
                continue;
            }
            float[] positions = mesh.positionsUnsafe();
            for (int index = 0; index < positions.length; index += 3) {
                bounds[0] = Math.min(bounds[0], positions[index]);
                bounds[1] = Math.min(bounds[1], positions[index + 1]);
                bounds[2] = Math.min(bounds[2], positions[index + 2]);
                bounds[3] = Math.max(bounds[3], positions[index]);
                bounds[4] = Math.max(bounds[4], positions[index + 1]);
                bounds[5] = Math.max(bounds[5], positions[index + 2]);
                any = true;
            }
        }
        if (!any) {
            return null;
        }
        // The native arm is authored with +Y pointing down its length and ArmPlacement maps it with diag(1, -1, 1), so the
        // hand - the far end from the shoulder - is the reference cube's low-Y face.
        return new Vector3f((bounds[0] + bounds[3]) / 2.0F, bounds[1], (bounds[2] + bounds[5]) / 2.0F);
    }

    /** @return the composed transform of a bone chain, or {@code null} when the model lacks the bone */
    private static Matrix4f chainMatrix(WeaponModel model, String boneName, WeaponPose pose, boolean includeBone) {
        List<ModelBone> chain = ConnectorTransform.chain(model, boneName);
        if (chain.isEmpty()) {
            return null;
        }
        Matrix4f matrix = new Matrix4f();
        for (ModelBone bone : chain) {
            if (!includeBone && bone.name().equals(boneName)) {
                break;
            }
            matrix.mul(boneMatrix(bone, pose == null ? null : pose.bone(bone.name())));
        }
        return matrix;
    }

    /** One bone's transform, the exact steps {@link BoneTransformPolicy} publishes. */
    private static Matrix4f boneMatrix(ModelBone bone, SampledBone sampled) {
        Vec3 position = sampled == null ? null : sampled.position();
        Vec3 rotation = sampled == null ? null : sampled.rotation();
        Vec3 scale = sampled == null ? null : sampled.scale();
        Matrix4f matrix = new Matrix4f();
        for (BoneTransformPolicy.Step step : BoneTransformPolicy.steps(bone, position, rotation, scale)) {
            Vec3 value = step.value();
            switch (step.kind()) {
                case TRANSLATE -> matrix.translate(value.x(), value.y(), value.z());
                case ROTATE_Z -> matrix.rotateZ((float) Math.toRadians(value.z()));
                case ROTATE_Y -> matrix.rotateY((float) Math.toRadians(value.y()));
                case ROTATE_X -> matrix.rotateX((float) Math.toRadians(value.x()));
                case SCALE -> matrix.scale(value.x(), value.y(), value.z());
            }
        }
        return matrix;
    }

    private static Vector3f toVector(Vec3 point) {
        return new Vector3f(point.x(), point.y(), point.z());
    }

    private static boolean finite(Vector3f vector) {
        return Float.isFinite(vector.x) && Float.isFinite(vector.y) && Float.isFinite(vector.z);
    }
}
