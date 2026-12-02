package com.arg_studios.arg_weaponry.weapon.bulletholes;

/**
 * Stable depth layers for genuinely overlapping decals on one block face.
 *
 * <p>A new decal receives the lowest unused layer among the decals it actually overlaps and stores that layer (and its
 * geometric offset) for its whole lifetime. Decals that are far apart share layer zero and are never pushed progressively
 * away from the surface. Removing or expiring a decal frees its layer for the next overlapping impact; no counter grows
 * without bound. The geometric step is tiny; the renderer additionally gives every layer its own small view-space bias,
 * which is what separates overlapping quads reliably at every distance.</p>
 *
 * <p>Pure Java so the allocation and offset rules are covered by headless tests.</p>
 */
public final class BulletHoleDepthLayers {

    /**
     * How many distinct overlap layers one block face may have.
     *
     * <p>Thirty-two simultaneous overlapping holes on the same face is far beyond practical automatic-fire use, and the
     * total additional displacement stays at most 1.55 mm.</p>
     */
    public static final int MAX_LAYERS = 32;

    /** Additional normal displacement per overlapping layer, in blocks (0.05 mm). */
    public static final double LAYER_OFFSET = 0.00005;

    /** Additional view-space depth bias per layer, in vanilla layering units. */
    public static final float LAYER_BIAS_STEP = 0.015625F;

    /** Largest additional normal displacement any layer can add, in blocks. */
    public static final double MAX_LAYER_OFFSET = (MAX_LAYERS - 1) * LAYER_OFFSET;

    private BulletHoleDepthLayers() {
    }

    /**
     * Finds the lowest unused layer.
     *
     * @param used per-layer occupancy; entries beyond the array length are treated as free
     * @return the lowest free layer, or {@link #MAX_LAYERS} - 1 when every layer is occupied
     */
    public static int firstFree(boolean[] used) {
        for (int layer = 0; layer < MAX_LAYERS; layer++) {
            if (used == null || layer >= used.length || !used[layer]) {
                return layer;
            }
        }
        // More than MAX_LAYERS holes overlap: reuse the highest layer rather than growing the displacement.
        return MAX_LAYERS - 1;
    }

    /**
     * @param layer a depth layer
     * @return the additional normal offset for that layer, in blocks
     */
    public static double offsetFor(int layer) {
        return clampLayer(layer) * LAYER_OFFSET;
    }

    /**
     * @param layer a depth layer
     * @return the vanilla view-space layering bias for that layer
     */
    public static float biasFor(int layer) {
        return 1.0F + clampLayer(layer) * LAYER_BIAS_STEP;
    }

    private static int clampLayer(int layer) {
        return Math.max(0, Math.min(MAX_LAYERS - 1, layer));
    }
}
