package com.arg_studios.arg_weaponry.optimization;

import com.arg_studios.arg_weaponry.weapon.model.BoneMesh;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * The size of one mesh in its own (bone-local) units, computed once per mesh.
 *
 * <p>The size is the diagonal of the axis-aligned box around every corner of the mesh. A mesh is immutable once parsed, so
 * the value never changes; it is remembered with a weak key so a resource reload, which parses new meshes, lets the old
 * entries go without any invalidation call.</p>
 *
 * <p>No Minecraft type is used, so the computation is testable on its own.</p>
 */
public final class MeshExtent {

    /**
     * Weak keys: an entry lives exactly as long as the mesh it describes. Guarded by itself.
     *
     * <p>The value is a one-element array rather than a {@code Float} so a lookup — which happens for every mesh of
     * every weapon in Iris' shadow pass, every frame — allocates nothing.</p>
     */
    private static final Map<BoneMesh, float[]> DIAGONALS = new WeakHashMap<>();

    private MeshExtent() {
    }

    /**
     * @param mesh a mesh, may be {@code null}
     * @return the bounding-box diagonal of the mesh in its own units; {@code 0} for {@code null} or an empty mesh
     */
    public static float diagonalOf(BoneMesh mesh) {
        if (mesh == null) {
            return 0.0F;
        }
        synchronized (DIAGONALS) {
            float[] known = DIAGONALS.get(mesh);
            if (known != null) {
                return known[0];
            }
            float diagonal = diagonal(mesh.positionsUnsafe());
            DIAGONALS.put(mesh, new float[]{diagonal});
            return diagonal;
        }
    }

    /**
     * @param positions packed {@code x, y, z} corner positions
     * @return the diagonal of their bounding box; {@code 0} when there is no complete corner or a value is not finite
     */
    static float diagonal(float[] positions) {
        if (positions == null || positions.length < 3) {
            return 0.0F;
        }
        float minX = Float.POSITIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY;
        float minZ = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;
        float maxZ = Float.NEGATIVE_INFINITY;
        for (int i = 0; i + 2 < positions.length; i += 3) {
            float x = positions[i];
            float y = positions[i + 1];
            float z = positions[i + 2];
            minX = Math.min(minX, x);
            minY = Math.min(minY, y);
            minZ = Math.min(minZ, z);
            maxX = Math.max(maxX, x);
            maxY = Math.max(maxY, y);
            maxZ = Math.max(maxZ, z);
        }
        float dx = maxX - minX;
        float dy = maxY - minY;
        float dz = maxZ - minZ;
        float diagonal = (float) Math.sqrt((double) dx * dx + (double) dy * dy + (double) dz * dz);
        return Float.isFinite(diagonal) ? diagonal : 0.0F;
    }

    /** @return how many meshes currently have a remembered size; for diagnostics and tests. */
    static int cachedCount() {
        synchronized (DIAGONALS) {
            return DIAGONALS.size();
        }
    }
}
