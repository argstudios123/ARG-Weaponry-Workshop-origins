package com.arg_studios.arg_weaponry.client.display;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;

/**
 * Turns one authored {@link DisplayTransform} into the matrix a static item render applies.
 *
 * <h2>The conventions, and why they are here</h2>
 * <p>A display transform is authored in vanilla's item-model units and order:</p>
 * <ul>
 *   <li><strong>translation</strong> is in <em>1/16 block</em>, so it is divided by {@link #UNITS_PER_BLOCK} before it becomes a
 *   block-space offset;</li>
 *   <li><strong>rotation</strong> is in degrees and is composed <em>Z, then Y, then X</em>.</li>
 *   <li><strong>scale</strong> is a plain multiplier applied after the rotation.</li>
 * </ul>
 *
 * <p>The result is {@code T * Rz * Ry * Rx * S}: the model is scaled about the item origin, rotated, then moved. This class
 * is deliberately free of Minecraft types apart from {@link Matrix4f}, so the whole mapping is unit tested against the
 * numbers a content pack really contains.</p>
 *
 * <h2>Why Z·Y·X and not vanilla's X·Y·Z</h2>
 * <p>Vanilla's {@code ItemTransform} builds its rotation with {@code Quaternionf.rotationXYZ}, i.e. {@code Rx * Ry * Rz}.
 * The ARG contract is the ARG Blockbench plugin's, and that plugin pins
 * {@code DisplayMode.display_base.rotation.order = 'ZYX'} while the ARG display workspace is active, so the authoring tool's
 * preview and {@code Rz * Ry * Rx} are what the authored numbers actually mean. This renderer is the only consumer of those
 * numbers - the weapon never goes through a vanilla {@code ItemTransform} - so it has to compose them the same way. Changing
 * this order would silently reinterpret every multi-axis context (for example the M100 DMR's {@code on_shelf} rotation) even
 * though both sides would still compile.</p>
 *
 * <h2>Where the model origin comes from</h2>
 * <p>These numbers are measured from the item origin, not from the Bedrock pivot {@code (0, 0, 0)}. Blockbench's Display mode
 * places the model group at {@code (0, -8, 0)} model units inside {@code display_base} so that the centre of the {@code 16}
 * unit block lands on the origin; the static path reproduces that with
 * {@link com.arg_studios.arg_weaponry.client.render.ViewBoneTransform#staticItemPlacement()}, which is applied to the geometry
 * <em>before</em> this matrix. It must not be repeated here.</p>
 */
public final class DisplayTransformMatrix {

    /** Item-model units per block, i.e. the unit a display translation is authored in. */
    public static final float UNITS_PER_BLOCK = 16.0F;

    private DisplayTransformMatrix() {
    }

    /**
     * @param transform the authored transform, may be {@code null}
     * @return the matrix for that transform; the identity for {@code null}
     */
    public static Matrix4f of(DisplayTransform transform) {
        return of(transform, false, new Matrix4f());
    }

    /**
     * @param transform the authored transform, may be {@code null}
     * @param leftHand  whether the context is a left-hand context
     * @return the matrix for that transform, including vanilla's left-hand axis negation
     */
    public static Matrix4f of(DisplayTransform transform, boolean leftHand) {
        return of(transform, leftHand, new Matrix4f());
    }

    /**
     * Writes one transform into a matrix, so a caller can reuse it while rendering.
     *
     * <p>Vanilla's left-hand display contexts negate translation X and rotation Y/Z before applying the
     * item transform ({@code ItemTransform#apply(boolean, PoseStack.Pose)}). The ARG display document
     * stores the authored values unchanged for both hands, so the renderer has to reproduce that
     * view-level mirror here.</p>
     *
     * @param transform   the authored transform, may be {@code null}
     * @param leftHand    whether the context is a left-hand context
     * @param destination the matrix to overwrite
     * @return {@code destination}
     */
    public static Matrix4f of(DisplayTransform transform, boolean leftHand, Matrix4f destination) {
        destination.identity();
        if (transform == null) {
            return destination;
        }
        float x = transform.translation().x();
        float yRotation = transform.rotation().y();
        float zRotation = transform.rotation().z();
        if (leftHand) {
            x = -x;
            yRotation = -yRotation;
            zRotation = -zRotation;
        }
        destination.translate(x / UNITS_PER_BLOCK,
                transform.translation().y() / UNITS_PER_BLOCK,
                transform.translation().z() / UNITS_PER_BLOCK);
        destination.rotateZ((float) Math.toRadians(zRotation));
        destination.rotateY((float) Math.toRadians(yRotation));
        destination.rotateX((float) Math.toRadians(transform.rotation().x()));
        destination.scale(transform.scale().x(), transform.scale().y(), transform.scale().z());
        return destination;
    }

    /**
     * @param transform the authored transform, may be {@code null}
     * @return {@code true} when the transform cannot change anything
     */
    public static boolean isIdentity(DisplayTransform transform) {
        return transform == null || transform.isIdentity();
    }

    /**
     * @param matrix a matrix produced by this class
     * @return {@code true} when every scale component is zero, so nothing would be drawn
     */
    public static boolean isCollapsed(Matrix4fc matrix) {
        if (matrix == null) {
            return true;
        }
        Matrix4f copy = new Matrix4f(matrix);
        // A zero scale is how a content pack hides an item in a context it does not want to appear in ("head": scale 0). It has
        // to be detected explicitly, because drawing it would still submit geometry that covers nothing.
        float x = copy.m00() * copy.m00() + copy.m10() * copy.m10() + copy.m20() * copy.m20();
        float y = copy.m01() * copy.m01() + copy.m11() * copy.m11() + copy.m21() * copy.m21();
        float z = copy.m02() * copy.m02() + copy.m12() * copy.m12() + copy.m22() * copy.m22();
        return x <= 1.0E-6F || y <= 1.0E-6F || z <= 1.0E-6F;
    }
}
