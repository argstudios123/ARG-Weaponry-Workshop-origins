package com.arg_studios.arg_weaponry.weapon.bulletholes;

import java.util.List;

/**
 * Pure support-invalidation rules for bullet-hole decals.
 *
 * <p>The client calls this when a block update arrives. A decal survives only when the replacement block is still a
 * valid support, is the same block, and still exposes the collision box the decal was placed on. Everything else - air,
 * fluid, a different block, or a changed shape - invalidates it immediately, independently of its lifetime.</p>
 *
 * <p>The class uses no Minecraft types so the rules are covered by headless regression tests.</p>
 */
public final class BulletHoleInvalidation {

    private static final double EPSILON = 1.0E-6;

    private BulletHoleInvalidation() {
    }

    /**
     * Decides whether a decal must be removed after a block update.
     *
     * @param replacementEligible whether the replacement state can carry a decal (not air, not fluid)
     * @param sameBlock           whether the replacement block is the same block as the decal's support
     * @param supportBox          the decal's local support box, {minX, minY, minZ, maxX, maxY, maxZ}, may be {@code null}
     * @param replacementBoxes    the replacement shape's local boxes
     * @return {@code true} when the decal must disappear immediately
     */
    public static boolean shouldRemove(boolean replacementEligible, boolean sameBlock, double[] supportBox,
                                       List<double[]> replacementBoxes) {
        if (!replacementEligible) {
            return true;
        }
        if (!sameBlock) {
            return true;
        }
        return !containsBox(replacementBoxes, supportBox);
    }

    /**
     * @param boxes  candidate local boxes
     * @param target the box to find
     * @return whether the exact box is still present
     */
    public static boolean containsBox(List<double[]> boxes, double[] target) {
        if (boxes == null || boxes.isEmpty() || target == null || target.length < 6) {
            return false;
        }
        for (double[] box : boxes) {
            if (box != null && box.length >= 6 && sameBox(box, target)) {
                return true;
            }
        }
        return false;
    }

    private static boolean sameBox(double[] first, double[] second) {
        return Math.abs(first[0] - second[0]) <= EPSILON
                && Math.abs(first[1] - second[1]) <= EPSILON
                && Math.abs(first[2] - second[2]) <= EPSILON
                && Math.abs(first[3] - second[3]) <= EPSILON
                && Math.abs(first[4] - second[4]) <= EPSILON
                && Math.abs(first[5] - second[5]) <= EPSILON;
    }
}
