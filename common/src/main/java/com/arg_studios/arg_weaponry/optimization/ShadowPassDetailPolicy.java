package com.arg_studios.arg_weaponry.optimization;

/**
 * Decides whether one mesh may be left out of Iris' shadow pass.
 *
 * <p>The decision only exists while Iris is drawing its shadow map. The visible (main) pass never asks it, so what the
 * player sees directly is never changed; only the shadow of a part too small to show up in the shadow map is dropped.</p>
 *
 * <p>The size compared is the size the part is <em>drawn</em> at: its own bounding-box diagonal multiplied by the largest
 * scale of the transform it is drawn with. Taking the largest axis keeps the estimate on the generous side, so a stretched
 * part is never judged smaller than it looks.</p>
 *
 * <p>No Minecraft type is used, so the rule is testable on its own.</p>
 */
public final class ShadowPassDetailPolicy {

    private ShadowPassDetailPolicy() {
    }

    /**
     * @param settings      the current settings
     * @param shadowPass    whether Iris is drawing its shadow map right now
     * @param localDiagonal the bounding-box diagonal of the mesh in its own units
     * @param poseScale     the largest axis scale of the transform the mesh is drawn with
     * @return {@code true} when the mesh may be left out
     */
    public static boolean skip(RenderOptimizationSettings settings, boolean shadowPass, float localDiagonal,
                               float poseScale) {
        if (settings == null || !settings.enabled() || !shadowPass) {
            return false;
        }
        if (settings.shadowSkipWeapons()) {
            return true;
        }
        if (!settings.shadowSkipSmallParts() || settings.shadowMinPartSize() <= 0.0) {
            return false;
        }
        if (!Float.isFinite(localDiagonal) || !Float.isFinite(poseScale) || localDiagonal <= 0.0F || poseScale <= 0.0F) {
            // Unknown size: keep the part, never guess it away.
            return false;
        }
        return (double) localDiagonal * poseScale < settings.shadowMinPartSize();
    }

    /**
     * The largest axis scale of a 3x3 linear part, given column by column.
     *
     * @return the length of the longest column
     */
    public static float maxAxisScale(float m00, float m01, float m02,
                                     float m10, float m11, float m12,
                                     float m20, float m21, float m22) {
        double x = (double) m00 * m00 + (double) m01 * m01 + (double) m02 * m02;
        double y = (double) m10 * m10 + (double) m11 * m11 + (double) m12 * m12;
        double z = (double) m20 * m20 + (double) m21 * m21 + (double) m22 * m22;
        return (float) Math.sqrt(Math.max(x, Math.max(y, z)));
    }
}
