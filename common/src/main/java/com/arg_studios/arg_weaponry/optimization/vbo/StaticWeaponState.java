package com.arg_studios.arg_weaponry.optimization.vbo;

/**
 * Whether two recordings of a static weapon are the same state, by the transforms of their parts relative to the weapon.
 *
 * <p>No Minecraft type is used, so the rule is testable on its own.</p>
 */
final class StaticWeaponState {

    /**
     * Two recordings are the same weapon state when every part's transform relative to the weapon agrees within this. It
     * absorbs the float rounding that differs with where the weapon is in the world (around 1e-6), and is far below anything
     * visible or any real difference between two states (an attachment on another rail slot is millimetres away at least).
     */
    static final float TOLERANCE = 1.0E-3F;

    private StaticWeaponState() {
    }

    /**
     * Writes one part's transform relative to the weapon, {@code rootInverse * partPose}, in double precision.
     *
     * <p>The product cancels the weapon's position out of the part's pose: two large translations meet and leave a value
     * near one, and a {@code float} multiply keeps only 24 bits through that cancellation. Multiplying in
     * {@code double} and rounding once removes the arithmetic's own error, so the state key is exactly as accurate as the
     * poses it is given. The poses themselves come from a {@code PoseStack} in {@code float}, so this narrows the error
     * without extending the range they can describe - which is a render distance, where the key already holds.</p>
     *
     * @param rootInverse the weapon's inverse root transform, column-major (as {@code Matrix4f#get(float[])})
     * @param partPose    the part's absolute pose, column-major
     * @param out         where the result goes, 16 values starting at {@code offset}
     * @param offset      the first index of this part in {@code out}
     */
    static void relative(float[] rootInverse, float[] partPose, float[] out, int offset) {
        for (int column = 0; column < 4; column++) {
            for (int row = 0; row < 4; row++) {
                double sum = 0.0;
                for (int k = 0; k < 4; k++) {
                    sum += (double) rootInverse[k * 4 + row] * (double) partPose[column * 4 + k];
                }
                out[offset + column * 4 + row] = (float) sum;
            }
        }
    }

    /**
     * Chooses which entry of a full list of bakes may be dropped to make room for a new one.
     *
     * <p>Only a bake nobody has drawn for {@code replaceableAfterNanos} may go: a bake drawn earlier in this frame (or
     * a moment ago) can still be referenced by a submit of this frame, so closing it would drop that weapon from the
     * frame. Replacing nothing is always safe - the caller then either reuses the closest bake it has or draws that one
     * weapon the normal way.</p>
     *
     * @param lastUsed            when each bake was last used, one value per bake
     * @param now                 now, in the same clock
     * @param replaceableAfterNanos how long a bake must have been idle before it may be replaced
     * @return the index of the oldest bake that is idle enough, or {@code -1} when every bake is still in use
     */
    static int leastRecentReplaceable(long[] lastUsed, long now, long replaceableAfterNanos) {
        int oldest = -1;
        long oldestUsed = Long.MAX_VALUE;
        for (int index = 0; index < lastUsed.length; index++) {
            if (now - lastUsed[index] <= replaceableAfterNanos) {
                continue;
            }
            if (lastUsed[index] < oldestUsed) {
                oldestUsed = lastUsed[index];
                oldest = index;
            }
        }
        return oldest;
    }

    /**
     * @param known    the relative transforms a bake was made from, 16 values per part
     * @param recorded the relative transforms just recorded, 16 values per part
     * @return whether they describe the same state
     */
    static boolean same(float[] known, float[] recorded) {
        if (known.length != recorded.length) {
            return false;
        }
        for (int i = 0; i < known.length; i++) {
            if (Math.abs(known[i] - recorded[i]) > TOLERANCE) {
                return false;
            }
        }
        return true;
    }

    /**
     * [shader pack] The largest angle, in degrees, by which a column of the weapon's normal matrix may differ between the
     * orientation a shader-pack bake was written for and the one it is drawn at. A shader pack takes the normals from the
     * vertices as they are (only the camera's rotation is applied), so a bake carries its weapon's orientation in its normals;
     * within this angle the difference in shading is too small to see.
     */
    static final float ORIENTATION_TOLERANCE_DEGREES = 8.0F;

    /** [shader pack] How much the length of a column (a scale of the weapon) may differ, relatively, for a bake to be reused. */
    static final float SCALE_TOLERANCE = 0.01F;

    private static final float ORIENTATION_TOLERANCE_COS =
            (float) Math.cos(Math.toRadians(ORIENTATION_TOLERANCE_DEGREES));

    /**
     * [shader pack] The grid a new bake's heading is snapped to: a little under twice the tolerance, so every heading is
     * clearly within the tolerance of a grid point and a weapon spinning on the ground (vanilla spins dropped items about the
     * vertical axis) needs one bake per grid point - 24 for a full turn - instead of one every few degrees.
     */
    static final float HEADING_GRID_DEGREES = 2.0F * ORIENTATION_TOLERANCE_DEGREES - 1.0F;

    /**
     * @param m the weapon's normal matrix ({@code PoseStack.Pose#normal}), column-major (as JOML's {@code get(float[])})
     * @return a copy, used as the bake's orientation: the normals are written through it exactly as the normal path writes
     *         them (any scale, even a non-uniform one, included); {@code null} when a column has no length or a value is not
     *         finite
     */
    static float[] orientation(float[] m) {
        if (m.length != 9 || !allFinite(m)) {
            return null;
        }
        for (int column = 0; column < 3; column++) {
            if (!(columnLength(m, column) > 1.0E-6F)) {
                return null;
            }
        }
        return m.clone();
    }

    /**
     * @param a an orientation from {@link #orientation}
     * @param b another
     * @return how alike they are: the smallest cosine between their corresponding columns, or {@code -2} when a column's
     *         length differs by more than {@link #SCALE_TOLERANCE}
     */
    static float similarity(float[] a, float[] b) {
        float smallest = 1.0F;
        for (int column = 0; column < 3; column++) {
            float la = columnLength(a, column);
            float lb = columnLength(b, column);
            if (Math.abs(la - lb) > SCALE_TOLERANCE * Math.max(la, lb)) {
                return -2.0F;
            }
            float dot = a[column * 3] * b[column * 3] + a[column * 3 + 1] * b[column * 3 + 1]
                    + a[column * 3 + 2] * b[column * 3 + 2];
            smallest = Math.min(smallest, dot / (la * lb));
        }
        return smallest;
    }

    /** @return whether two orientations are within {@link #ORIENTATION_TOLERANCE_DEGREES} (and the scale tolerance) */
    static boolean closeOrientation(float[] a, float[] b) {
        return similarity(a, b) >= ORIENTATION_TOLERANCE_COS;
    }

    /**
     * [shader pack] The orientation a new bake is written for: {@code orientation} turned about the vertical axis by at most
     * half of {@link #HEADING_GRID_DEGREES}, so that its heading lies on the grid. The result is within
     * {@link #ORIENTATION_TOLERANCE_DEGREES} of {@code orientation}.
     *
     * @param orientation an orientation from {@link #orientation}
     * @return the snapped orientation, a new array
     */
    static float[] snapHeading(float[] orientation) {
        // The heading of the weapon's x axis seen from above, or of its z axis when the x axis points (almost) straight up.
        int column = horizontalLength(orientation, 0) >= 0.3F * columnLength(orientation, 0) ? 0 : 2;
        double heading = Math.atan2(orientation[column * 3 + 2], orientation[column * 3]);
        double grid = Math.toRadians(HEADING_GRID_DEGREES);
        double snapped = Math.round(heading / grid) * grid;
        // A turn by phi about the vertical axis lowers every heading by phi (x' = c x + s z, z' = -s x + c z).
        double phi = heading - snapped;
        float c = (float) Math.cos(phi);
        float s = (float) Math.sin(phi);
        float[] out = new float[9];
        for (int j = 0; j < 3; j++) {
            float x = orientation[j * 3];
            float y = orientation[j * 3 + 1];
            float z = orientation[j * 3 + 2];
            out[j * 3] = c * x + s * z;
            out[j * 3 + 1] = y;
            out[j * 3 + 2] = -s * x + c * z;
        }
        return out;
    }

    private static float columnLength(float[] m, int column) {
        float x = m[column * 3];
        float y = m[column * 3 + 1];
        float z = m[column * 3 + 2];
        return (float) Math.sqrt(x * x + y * y + z * z);
    }

    private static float horizontalLength(float[] m, int column) {
        float x = m[column * 3];
        float z = m[column * 3 + 2];
        return (float) Math.sqrt(x * x + z * z);
    }

    /** [shader pack] The orientation of a bake whose normals stay in the weapon's own space. */
    static final float[] NO_ORIENTATION = {1.0F, 0.0F, 0.0F, 0.0F, 1.0F, 0.0F, 0.0F, 0.0F, 1.0F};

    /**
     * [shader pack] Whether this Iris builds the pack's normal matrix from each draw's model-view matrix
     * ({@code transpose(inverse(mat3(ModelViewMat)))}, Iris 1.12 and later) rather than from the frame's (Iris 1.11). With
     * the former a bake keeps its normals in the weapon's space, and the weapon's pose - in the draw's model-view matrix -
     * turns them, so one bake serves every orientation.
     *
     * @param version Iris' version, e.g. {@code 1.12.3+mc26.3}; anything that cannot be read counts as a newer Iris
     * @return {@code true} for 1.12 and later, or an unreadable version
     */
    static boolean irisNormalsFromDrawMatrix(String version) {
        if (version == null) {
            return true;
        }
        String[] parts = version.split("[+-]", 2)[0].trim().split("\\.");
        try {
            int major = Integer.parseInt(parts[0]);
            int minor = parts.length > 1 ? Integer.parseInt(parts[1]) : 0;
            return major > 1 || (major == 1 && minor >= 12);
        } catch (NumberFormatException unreadable) {
            return true;
        }
    }

    /** @return whether every value is finite */
    static boolean allFinite(float[] values) {
        for (float value : values) {
            if (!Float.isFinite(value)) {
                return false;
            }
        }
        return true;
    }
}
