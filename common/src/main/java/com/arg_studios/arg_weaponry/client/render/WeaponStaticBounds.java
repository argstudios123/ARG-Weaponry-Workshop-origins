package com.arg_studios.arg_weaponry.client.render;

import com.arg_studios.arg_weaponry.weapon.model.BoneMesh;
import com.arg_studios.arg_weaponry.weapon.model.BoneTransformPolicy;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.ModelBoneNames;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;


public final class WeaponStaticBounds {

    /** Extent arrays computed per model, so a frame does not rebuild the box per item. */
    private static final Map<WeaponModel, Vector3fc[]> CACHE = Collections.synchronizedMap(new WeakHashMap<>());

    private WeaponStaticBounds() {
    }

    /**
     * @param model a weapon model, may be {@code null}
     * @return the eight corners of its real bounding box in item block space, or an empty array when nothing is drawn
     */
    public static Vector3fc[] of(WeaponModel model) {
        if (model == null) {
            return new Vector3fc[0];
        }
        Vector3fc[] cached = CACHE.get(model);
        if (cached != null) {
            return cached;
        }
        Vector3fc[] computed = compute(model);
        CACHE.put(model, computed);
        return computed;
    }

    /** @return how many models have cached extents; for diagnostics and tests. */
    public static int cachedCount() {
        return CACHE.size();
    }

    /** Forgets the computed extents, e.g. on a resource reload. */
    public static void clear() {
        CACHE.clear();
    }

    private static Vector3fc[] compute(WeaponModel model) {
        Matrix4f rootPlacement = ViewBoneTransform.staticItemPlacement();
        double[] bounds = {
                Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE,
                -Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        boolean any = false;
        for (ModelBone root : model.roots()) {
            any |= accumulate(root, rootPlacement, bounds);
        }
        if (!any) {
            return new Vector3fc[0];
        }
        List<Vector3fc> corners = new ArrayList<>(8);
        for (int cornerX = 0; cornerX < 2; cornerX++) {
            for (int cornerY = 0; cornerY < 2; cornerY++) {
                for (int cornerZ = 0; cornerZ < 2; cornerZ++) {
                    corners.add(new Vector3f(
                            cornerX == 0 ? (float) bounds[0] : (float) bounds[3],
                            cornerY == 0 ? (float) bounds[1] : (float) bounds[4],
                            cornerZ == 0 ? (float) bounds[2] : (float) bounds[5]));
                }
            }
        }
        return corners.toArray(new Vector3fc[0]);
    }

    /**
     * Adds one bone's drawable vertices to the running bounds, recursively.
     *
     * @param bone   the bone whose geometry is being measured
     * @param parent the accumulated transform of its ancestors, in item space
     * @param bounds the six-value {@code minX, minY, minZ, maxX, maxY, maxZ} accumulator
     * @return whether any drawable vertex was measured
     */
    private static boolean accumulate(ModelBone bone, Matrix4f parent, double[] bounds) {
        Matrix4f matrix = new Matrix4f(parent);
        for (BoneTransformPolicy.Step step : BoneTransformPolicy.steps(bone, null, null, null)) {
            Vec3 value = step.value();
            switch (step.kind()) {
                case TRANSLATE -> matrix.translate(value.x(), value.y(), value.z());
                case ROTATE_Z -> matrix.rotateZ((float) Math.toRadians(value.z()));
                case ROTATE_Y -> matrix.rotateY((float) Math.toRadians(value.y()));
                case ROTATE_X -> matrix.rotateX((float) Math.toRadians(value.x()));
                case SCALE -> matrix.scale(value.x(), value.y(), value.z());
            }
        }
        boolean any = false;
        if (ModelBoneNames.armSideOf(bone.name()) == ModelBoneNames.ArmSide.NONE) {
            Vector3f vertex = new Vector3f();
            for (BoneMesh mesh : bone.meshes()) {
                float[] positions = mesh.positionsUnsafe();
                for (int index = 0; index + 2 < positions.length; index += 3) {
                    vertex.set(positions[index], positions[index + 1], positions[index + 2]);
                    matrix.transformPosition(vertex);
                    bounds[0] = Math.min(bounds[0], vertex.x);
                    bounds[1] = Math.min(bounds[1], vertex.y);
                    bounds[2] = Math.min(bounds[2], vertex.z);
                    bounds[3] = Math.max(bounds[3], vertex.x);
                    bounds[4] = Math.max(bounds[4], vertex.y);
                    bounds[5] = Math.max(bounds[5], vertex.z);
                    any = true;
                }
            }
        }
        for (ModelBone child : bone.children()) {
            any |= accumulate(child, matrix, bounds);
        }
        return any;
    }
}
