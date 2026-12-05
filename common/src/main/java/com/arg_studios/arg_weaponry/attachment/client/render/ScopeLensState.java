package com.arg_studios.arg_weaponry.attachment.client.render;

/**
 * The render-state contract of the scope lens, as values rather than as pipeline calls.
 *
 * <h2>Why the decisions live here</h2>
 * <p>Minecraft is deliberately not on this project's test classpath, so a test cannot hold a {@code RenderPipeline} or a
 * {@code RenderType} and inspect it. What a test <em>can</em> hold is the decision itself - the order the punch is submitted
 * at, whether it writes colour, whether it writes depth, which way the depth comparison goes - so those values live in this
 * pure class, {@link ScopeRenderPipelines} builds its two pipelines from them and {@link ScopeLens} submits at
 * {@link #PUNCH_ORDER}. A change to any of them therefore changes a unit-tested value, and the pipeline can only be wrong in
 * a way the tests would also be wrong about.</p>
 *
 * <h2>The rules, and where they come from</h2>
 * <ul>
 *   <li><strong>{@link #PUNCH_ORDER} is negative.</strong> {@code SubmitNodeStorage} keeps one collection per order and
 *   {@code drainPhases} drains them in ascending key order, so a negative order is rendered before the item's own order
 *   {@code 0} - which is what makes the punch's depth visible to the geometry's depth test.</li>
 *   <li><strong>The punch writes no colour.</strong> If it wrote any, it would paint over the world the aperture is supposed
 *   to reveal.</li>
 *   <li><strong>The punch writes depth and compares {@code GREATER_THAN_OR_EQUAL}.</strong> This Minecraft version clears the
 *   hand pass's depth texture to {@code 0.0} and uses reversed depth (near = 1), so "nearer" is "greater": the punch is drawn
 *   in front of the optic and every fragment behind it fails. See {@link #rejects(float, float)}.</li>
 *   <li><strong>The artwork tests no depth.</strong> It is drawn at the lens, which is <em>behind</em> the punch, so a
 *   depth-tested quad would be rejected exactly where it is needed.</li>
 * </ul>
 *
 * <p>Pure: no Minecraft type, so all of it is asserted headlessly.</p>
 */
public final class ScopeLensState {

    /** The order the aperture punch is submitted at; lower than the item geometry's default order. */
    public static final int PUNCH_ORDER = -1;

    /** The order the item's own geometry is submitted at, i.e. the collector's default. */
    public static final int ITEM_ORDER = 0;

    /** Whether the punch writes colour. It must not, or it would hide the world it exists to reveal. */
    public static final boolean PUNCH_WRITES_COLOUR = false;

    /** Whether the punch writes depth. It must, or nothing is rejected. */
    public static final boolean PUNCH_WRITES_DEPTH = true;

    /** Whether the punch draws both faces. A disc must not disappear to culling. */
    public static final boolean PUNCH_CULLS = false;

    /**
     * Whether this Minecraft version uses reversed depth.
     *
     * <p>It does: {@code GameRenderer#render3dHud} clears the hand pass's depth texture to {@code 0.0} and
     * {@code DepthStencilState.DEFAULT} compares {@code GREATER_THAN_OR_EQUAL}, so {@code 0.0} is the far plane.</p>
     */
    public static final boolean REVERSED_DEPTH = true;

    /** Whether the lens artwork is depth tested. It must not be: it sits behind the punch plane. */
    public static final boolean OVERLAY_TESTS_DEPTH = false;

    private ScopeLensState() {
    }

    /** @return whether the punch is drained before the item geometry, which is what the ordering has to guarantee. */
    public static boolean punchPrecedesItem() {
        return PUNCH_ORDER < ITEM_ORDER;
    }

    /**
     * The depth test the punch's own depth imposes on a later fragment.
     *
     * @param punchDepth    the depth the punch wrote, in {@code 0..1}
     * @param fragmentDepth the depth of a fragment the optic draws afterwards
     * @return whether that fragment is rejected, i.e. whether it is behind the punch
     */
    public static boolean rejects(float punchDepth, float fragmentDepth) {
        if (!PUNCH_WRITES_DEPTH) {
            return false;
        }
        return REVERSED_DEPTH ? fragmentDepth < punchDepth : fragmentDepth > punchDepth;
    }
}
