package com.arg_studios.arg_weaponry.attachment.connector;

import com.arg_studios.arg_weaponry.weapon.model.BedrockRotation;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.RotationConvention;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The matrix that aligns an attachment's connector onto its host's connector.
 *
 * <h2>The rule</h2>
 * <p>A connector bone marks a point <em>and an orientation</em> in its own model. When an attachment declares
 * {@code ac_scope} and the weapon declares {@code am_scope}, the attachment's {@code ac_scope} has to land exactly on the
 * weapon's {@code am_scope}, with the same orientation:</p>
 *
 * <pre>
 * M_attachment_to_weapon = F_weapon_mount * inverse(F_attachment_connector)
 * </pre>
 *
 * <h2>Why the host side needs a translation at all</h2>
 * <p>The renderer draws every bone with {@code T(pivot) * R * T(-pivot)} about its <em>absolute</em> model-space pivot (see
 * {@code BoneTransformPolicy}), and the geometry itself is authored in absolute model space. Two consequences follow, and the
 * second one was the placement defect:</p>
 * <ul>
 *   <li>the pose stack at a bone carries only the composed <em>rotation</em> of the chain - the translations cancel, so the stack
 *   is <strong>not</strong> a frame positioned at the bone;</li>
 *   <li>therefore the host mount contributes its own pivot translation, {@link #mountPlacement}, and the attachment adds the
 *   inverse of its connector chain. Applying the host frame twice - which a "frame" reading of the pose stack would do - puts
 *   the attachment a pivot-length away from where it belongs.</li>
 * </ul>
 *
 * <p>The attachment half is the true inverse of the drawn chain:</p>
 * <pre>
 * inverse(F_attachment) = T(-p) * A^-1        with A^-1 = prod over the chain, last bone first, of T(p_i) * R_i^-1 * T(-p_i)
 * </pre>
 * <p>where {@code p} is the connector pivot after every ancestor transform and {@code R_i^-1} negates the authored angles and
 * visits the axes in the inverse order of {@code Rz * Ry * Rx}. The rotation about each pivot is what makes a rotated connector
 * - or a connector under a rotated parent - align by its <em>orientation</em> and not merely by its position.</p>
 *
 * <h2>Scope of the approximation</h2>
 * <p>This is exact for a chain of rotations about pivots, which is what Bedrock geometry is. A non-uniform <em>authored</em>
 * scale on an ancestor bone would technically need {@code S^-1} as well; Bedrock bones do not carry an authored scale (only
 * animated clips do), and installation is evaluated at the authored rest pose, so no scale is involved.</p>
 *
 * <p>Pure: it uses {@link Matrix4f} only, so the alignment rule can be asserted in a headless test.</p>
 */
public final class ConnectorTransform {

    private ConnectorTransform() {
    }

    /**
     * The host half of the alignment: the translation that moves the attachment's frame to the weapon's mount point.
     *
     * <p>Only the translation is added here. The pose stack at the mount bone already carries the chain's rotation, so adding
     * that rotation again would rotate the attachment twice about the mount - the "double application" this class exists to
     * avoid. The pivot is resolved through every ancestor transform, so a mount nested under a rotated bone is handled.</p>
     *
     * @param weapon   the weapon model, may be {@code null}
     * @param boneName the mount bone, for example {@code am_scope}
     * @return the translation matrix, or the identity when the bone is unknown
     */
    public static Matrix4f mountPlacement(WeaponModel weapon, String boneName) {
        if (weapon == null || boneName == null) {
            return new Matrix4f();
        }
        Vec3 pivot = pivotInModelSpace(weapon, boneName);
        return new Matrix4f().translate(pivot.x(), pivot.y(), pivot.z());
    }

    /**
     * The attachment half of the alignment: the inverse of its connector's frame.
     *
     * @param model       an attachment model, may be {@code null}
     * @param connector   one of its connectors, may be {@code null}
     * @return the inverse frame, or the identity when either argument is unusable
     */
    public static Matrix4f attachmentPlacement(WeaponModel model, AttachmentConnector connector) {
        if (model == null || connector == null) {
            return new Matrix4f();
        }
        List<ModelBone> chain = chain(model, connector.boneName());
        if (chain.isEmpty()) {
            return new Matrix4f();
        }
        Vec3 pivot = pivotInModelSpace(chain);

        // The connector comes to the origin first, then the drawn chain gives up its rotation about its own pivots, from the
        // innermost bone outwards: M = T(-p) * prod(T(p_i) * R_i^-1 * T(-p_i)). The order matters - applying T(-p) last moves
        // the attachment by the pivot twice.
        Matrix4f matrix = new Matrix4f();
        matrix.translate(-pivot.x(), -pivot.y(), -pivot.z());
        for (int index = chain.size() - 1; index >= 0; index--) {
            ModelBone bone = chain.get(index);
            Vec3 bonePivot = bone.pivot();
            Vec3 rotation = RotationConvention.toRenderSpace(bone.rotation());
            matrix.translate(bonePivot.x(), bonePivot.y(), bonePivot.z());
            // R = Rz * Ry * Rx, so its inverse is Rx^-1 * Ry^-1 * Rz^-1: opposite axis order, negated angles.
            if (rotation.x() != 0.0F) {
                matrix.rotateX((float) Math.toRadians(-rotation.x()));
            }
            if (rotation.y() != 0.0F) {
                matrix.rotateY((float) Math.toRadians(-rotation.y()));
            }
            if (rotation.z() != 0.0F) {
                matrix.rotateZ((float) Math.toRadians(-rotation.z()));
            }
            matrix.translate(-bonePivot.x(), -bonePivot.y(), -bonePivot.z());
        }
        return matrix;
    }

    /**
     * Resolves the chain from a root bone down to one bone.
     *
     * @param model    the model
     * @param boneName the bone name
     * @return the chain, root first; empty when the model has no such bone
     */
    public static List<ModelBone> chain(WeaponModel model, String boneName) {
        if (model == null || boneName == null) {
            return List.of();
        }
        ModelBone current = model.bone(boneName);
        if (current == null) {
            return List.of();
        }
        List<ModelBone> reversed = new ArrayList<>();
        Set<String> visited = new HashSet<>();
        while (current != null && visited.add(current.name())) {
            reversed.add(current);
            String parent = current.parent();
            current = parent == null ? null : model.bone(parent);
        }
        Collections.reverse(reversed);
        return List.copyOf(reversed);
    }

    /**
     * @param model    the model
     * @param boneName a bone name
     * @return the bone's pivot after every ancestor transform, i.e. in model space; {@link Vec3#ZERO} when absent
     */
    public static Vec3 pivotInModelSpace(WeaponModel model, String boneName) {
        List<ModelBone> chain = chain(model, boneName);
        return chain.isEmpty() ? Vec3.ZERO : pivotInModelSpace(chain);
    }

    private static Vec3 pivotInModelSpace(List<ModelBone> chain) {
        Vec3 point = chain.get(chain.size() - 1).pivot();
        for (int index = 0; index < chain.size() - 1; index++) {
            ModelBone bone = chain.get(index);
            point = BedrockRotation.rotateAround(point, bone.pivot(), RotationConvention.toRenderSpace(bone.rotation()));
        }
        return point;
    }
}
