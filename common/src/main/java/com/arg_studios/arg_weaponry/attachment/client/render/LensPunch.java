package com.arg_studios.arg_weaponry.attachment.client.render;

import com.arg_studios.arg_weaponry.attachment.connector.ConnectorTransform;
import com.arg_studios.arg_weaponry.weapon.model.BoneMesh;
import com.arg_studios.arg_weaponry.weapon.model.BoneTransformPolicy;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import org.joml.Matrix4f;

/**
 * The compatibility aperture: a disc across the optic's bore, at the front of everything the bore hides.
 *
 * <h2>Where this is still used</h2>
 * <p>Not for a model that authors a {@code scope_aperture} group - that one is punched from its own geometry by
 * {@link ApertureSilhouette}. This is the fallback for every definition written before that convention, and it is the shared
 * bone-space maths both paths use ({@link #boneToModel}, {@link #modelToBone}, {@link #eyeMostZ}).</p>
 *
 * <h2>What it draws, exactly</h2>
 * <p>A round quad in the plate bone's own plane, with the plate's inscribed radius, placed at {@link #eyeMostZ} of the model -
 * the eye-side extreme of the optic in the plate's space - plus a hair. Everything the optic draws <em>inside the bore</em>
 * (the lens plate, the eyepiece lens, the body's interior, the far end cap) lies behind that plane, so the depth test rejects
 * it; everything else - the tube's walls, the ocular rings, the turrets, the rail, the barrel beyond the optic - is either
 * outside the disc's radius or in front of the plane, and draws exactly as authored. The world the main camera already
 * rendered is what remains visible through the bore.</p>
 *
 * <h2>Why a plane at the bore's front, and not a cone from the eye</h2>
 * <p>A depth buffer holds one value per pixel, so a "cone from the eye" cannot be expressed: the disc would have to be nearer
 * than everything it hides, which also puts it in front of the barrel and the muzzle beyond the optic - those would be erased
 * too. A plane at the bore's eye-side extreme is the furthest forward surface the bore contains, so it hides exactly the bore
 * and nothing else. It is the same set of pixels the reference implementation marks in its stencil buffer.</p>
 *
 * <p>Pure: JOML and the parsed model only, no Minecraft type, no allocation in {@link #write}.</p>
 */
public final class LensPunch {

    /** How many segments the disc is approximated with. */
    public static final int SEGMENTS = 16;

    /** Three floats per corner, four corners per quad, one quad per segment. */
    public static final int FLOATS = SEGMENTS * 4 * 3;

    /** How far in front of the bore's eye-side extreme the punch plane sits, in model units, so the plate itself is behind it. */
    public static final float PLANE_MARGIN = 0.03F;

    private LensPunch() {
    }

    /**
     * A planar disc in the plate bone's space.
     *
     * @param centreX the disc's centre x
     * @param centreY the disc's centre y
     * @param z       the plane the disc lies on
     * @param radius  the disc's radius
     */
    public record Disc(float centreX, float centreY, float z, float radius) {
    }

    /**
     * Builds the punch for a bore.
     *
     * @param centreX  the bore's centre x, in the plate's space
     * @param centreY  the bore's centre y
     * @param eyeMostZ the eye-side extreme of the optic in the plate's space
     * @param radius   the bore's radius
     * @return the disc, or {@code null} when the bore has no extent or the numbers are unusable
     */
    public static Disc disc(float centreX, float centreY, float eyeMostZ, float radius) {
        if (!Float.isFinite(centreX) || !Float.isFinite(centreY) || !Float.isFinite(eyeMostZ)
                || !Float.isFinite(radius) || !(radius > 0.0F)) {
            return null;
        }
        return new Disc(centreX, centreY, eyeMostZ + PLANE_MARGIN, radius);
    }

    /**
     * The eye-side extreme of a model, in one bone's space.
     *
     * <p>This measures the authored geometry; it never changes it. The result places the punch plane at the front of the bore
     * so that everything the bore contains is behind it, which is what makes the depth test reject exactly the right
     * fragments.</p>
     *
     * @param model    the model
     * @param boneName the bone whose space the result is expressed in
     * @return the largest {@code z} of any vertex, or {@code NaN} when the model has no geometry
     */
    public static float eyeMostZ(WeaponModel model, String boneName) {
        if (model == null || boneName == null) {
            return Float.NaN;
        }
        Matrix4f boneToModel = boneToModel(model, boneName);
        if (!Float.isFinite(boneToModel.m00())) {
            return Float.NaN;
        }
        Matrix4f modelToBone = boneToModel.invert(new Matrix4f());
        float max = Float.NEGATIVE_INFINITY;
        for (ModelBone bone : model.bonesInOrder()) {
            if (bone.meshes().isEmpty()) {
                continue;
            }
            Matrix4f toBone = new Matrix4f(modelToBone).mul(boneToModel(model, bone.name()));
            for (BoneMesh mesh : bone.meshes()) {
                float[] positions = mesh.positionsUnsafe();
                for (int index = 0; index + 2 < positions.length; index += 3) {
                    max = Math.max(max, toBone.transformPosition(new org.joml.Vector3f(positions[index],
                            positions[index + 1], positions[index + 2])).z);
                }
            }
        }
        return max == Float.NEGATIVE_INFINITY ? Float.NaN : max;
    }

    /**
     * @param model    the model
     * @param boneName the bone whose space is wanted
     * @return the matrix from model space into that bone's space, or the identity when it cannot be inverted
     */
    public static Matrix4f modelToBone(WeaponModel model, String boneName) {
        Matrix4f inverse = boneToModel(model, boneName).invert(new Matrix4f());
        return Float.isFinite(inverse.m00()) ? inverse : new Matrix4f();
    }

    /**
     * The matrix a bone puts its own geometry through, in model space, composed along its ancestor chain.
     *
     * @param model    the model
     * @param boneName the bone
     * @return the bone's static model-space matrix, or the identity for a missing bone
     */
    public static Matrix4f boneToModel(WeaponModel model, String boneName) {
        Matrix4f matrix = new Matrix4f();
        for (ModelBone bone : ConnectorTransform.chain(model, boneName)) {
            for (BoneTransformPolicy.Step step : BoneTransformPolicy.steps(bone, null, null, null)) {
                Vec3 value = step.value();
                switch (step.kind()) {
                    case TRANSLATE -> matrix.translate(value.x(), value.y(), value.z());
                    case ROTATE_Z -> matrix.rotateZ((float) Math.toRadians(value.z()));
                    case ROTATE_Y -> matrix.rotateY((float) Math.toRadians(value.y()));
                    case ROTATE_X -> matrix.rotateX((float) Math.toRadians(value.x()));
                    case SCALE -> matrix.scale((float) value.x(), (float) value.y(), (float) value.z());
                }
            }
        }
        return matrix;
    }

    /**
     * Writes the disc as a triangle fan of degenerate quads, which is what a {@code QUADS} pipeline consumes.
     *
     * @param disc the disc, may be {@code null}
     * @param out  receives {@link #FLOATS} floats; must be at least that long
     * @return the number of vertices written, {@code 0} when there is nothing to draw
     */
    public static int write(Disc disc, float[] out) {
        if (disc == null || out == null || out.length < FLOATS) {
            return 0;
        }
        int cursor = 0;
        for (int segment = 0; segment < SEGMENTS; segment++) {
            float a0 = (float) (Math.PI * 2.0D * segment / SEGMENTS);
            float a1 = (float) (Math.PI * 2.0D * (segment + 1) / SEGMENTS);
            cursor = put(out, cursor, disc.centreX(), disc.centreY(), disc.z());
            cursor = put(out, cursor, disc.centreX() + (float) Math.cos(a0) * disc.radius(),
                    disc.centreY() + (float) Math.sin(a0) * disc.radius(), disc.z());
            float x = disc.centreX() + (float) Math.cos(a1) * disc.radius();
            float y = disc.centreY() + (float) Math.sin(a1) * disc.radius();
            // The fourth corner repeats the third, so the quad's second triangle is degenerate and rasterises nothing.
            cursor = put(out, cursor, x, y, disc.z());
            cursor = put(out, cursor, x, y, disc.z());
        }
        return cursor / 3;
    }

    private static int put(float[] out, int cursor, float x, float y, float z) {
        out[cursor++] = x;
        out[cursor++] = y;
        out[cursor++] = z;
        return cursor;
    }
}
