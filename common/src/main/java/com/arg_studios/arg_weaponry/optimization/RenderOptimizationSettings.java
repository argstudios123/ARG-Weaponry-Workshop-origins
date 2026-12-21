package com.arg_studios.arg_weaponry.optimization;

/**
 * The switches of the render optimization feature.
 *
 * <p>Plain values, no Minecraft type, so the settings and their file format are testable without a game.</p>
 *
 * @param enabled                 master switch; {@code false} makes the feature do nothing at all
 * @param fastVertexWriting       write weapon vertices through Sodium's bulk writer when Sodium is installed
 * @param shadowSkipSmallParts    leave parts smaller than {@code shadowMinPartSize} out of Iris' shadow pass
 * @param shadowMinPartSize       the size, in blocks (bounding-box diagonal as drawn), below which a part casts no shadow
 * @param shadowSkipWeapons       leave weapons out of Iris' shadow pass entirely (they then cast no shadow)
 * @param vboEnabled              keep large weapon meshes on the GPU and draw them from there (experimental, off by
 *                                default; switched off automatically while an Iris shader pack is in use)
 * @param vboMinTriangles         the smallest mesh, in triangles, drawn from the GPU; smaller meshes are cheaper to write
 *                                each frame than to draw separately
 * @param vboWithShaderPacks      test switch: keep the GPU path on while an Iris shader pack is in use (off by default): the
 *                                held weapon with the own shader, static weapons with vanilla's entity pipelines, which Iris
 *                                replaces with the pack's programs
 */
public record RenderOptimizationSettings(boolean enabled, boolean fastVertexWriting, boolean shadowSkipSmallParts,
                                         double shadowMinPartSize, boolean shadowSkipWeapons, boolean vboEnabled,
                                         int vboMinTriangles, boolean vboWithShaderPacks) {

    /** Default for {@link #shadowMinPartSize}: smaller than one shadow-map texel at the usual shadow distances. */
    public static final double DEFAULT_SHADOW_MIN_PART_SIZE = 0.06;

    /** The largest accepted {@link #shadowMinPartSize}; anything above would start removing whole weapons. */
    public static final double MAX_SHADOW_MIN_PART_SIZE = 0.5;

    /** Default for {@link #vboMinTriangles}. */
    public static final int DEFAULT_VBO_MIN_TRIANGLES = 64;

    /** The accepted range of {@link #vboMinTriangles}. */
    public static final int MIN_VBO_MIN_TRIANGLES = 1;
    public static final int MAX_VBO_MIN_TRIANGLES = 1_000_000;

    /** The defaults: every proven optimization on, the experimental GPU path off. */
    public static final RenderOptimizationSettings DEFAULTS = new RenderOptimizationSettings(true, true, true,
            DEFAULT_SHADOW_MIN_PART_SIZE, false, false, DEFAULT_VBO_MIN_TRIANGLES, false);

    /** Everything off; what a failed or disabled start falls back to. */
    public static final RenderOptimizationSettings DISABLED = new RenderOptimizationSettings(false, false, false,
            DEFAULT_SHADOW_MIN_PART_SIZE, false, false, DEFAULT_VBO_MIN_TRIANGLES, false);

    public RenderOptimizationSettings {
        if (!Double.isFinite(shadowMinPartSize) || shadowMinPartSize < 0.0) {
            shadowMinPartSize = DEFAULT_SHADOW_MIN_PART_SIZE;
        }
        if (shadowMinPartSize > MAX_SHADOW_MIN_PART_SIZE) {
            shadowMinPartSize = MAX_SHADOW_MIN_PART_SIZE;
        }
        if (vboMinTriangles < MIN_VBO_MIN_TRIANGLES) {
            vboMinTriangles = MIN_VBO_MIN_TRIANGLES;
        }
        if (vboMinTriangles > MAX_VBO_MIN_TRIANGLES) {
            vboMinTriangles = MAX_VBO_MIN_TRIANGLES;
        }
    }
}
