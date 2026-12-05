package com.arg_studios.arg_weaponry.attachment.client.render;

import com.arg_studios.arg_weaponry.client.render.BoneOverlayQuad;

/**
 * The two render-state decisions a glowing reticle needs, as values rather than as pipeline calls.
 *
 * <h2>Why the decisions live here</h2>
 * <p>Minecraft is deliberately not on this project's test classpath, so a test cannot hold a {@code RenderType} and inspect
 * it. What a test <em>can</em> hold is the decision itself - at which submit order the quad is drawn and how far in front of
 * its reference plate it sits - so those values live in this pure class, {@link AttachmentRenderTypes#glow} builds its
 * pipeline from them and {@link com.arg_studios.arg_weaponry.attachment.client.render.AttachmentRenderer} submits at
 * {@link #ORDER}. This mirrors {@link ScopeLensState}, where the punch's order and depth state are values for the same
 * reason.</p>
 *
 * <h2>Draw order: after the glass</h2>
 * <p>{@code SubmitNodeStorage} keeps one collection per submit order and drains them in ascending key order, so an order
 * above the default {@code 0} is drawn after the optic's own geometry and after every overlay submitted at {@code 0} - the
 * lens artwork included. That is what "the dot is in front of the glass" has to mean structurally: the dot is blended after
 * the glass has been drawn, so nothing translucent can composite over it.</p>
 *
 * <h2>Depth: in front of the reference plate, biased toward the camera</h2>
 * <p>An ordinary reticle sits {@link BoneOverlayQuad#DEPTH_OFFSET} in front of the eye-side face of the cube that positions
 * it. A glowing one sits {@link #DEPTH_OFFSET} in front, which clears the plate's own thickness and any thin authored
 * detail on it (a lens pane, a printed border) instead of z-fighting with them. The offset stays small enough that the dot
 * remains inside the optic's frame, and it is applied in the bone's frame like every other overlay, so parallax, the mount
 * and the weapon animation are untouched. The emissive pipeline writes no depth, so the dot cannot occlude the ring pass or
 * anything drawn later.</p>
 *
 * <p>Pure: no Minecraft type, so both rules are asserted headlessly.</p>
 */
public final class ReticleGlow {

    /** The submit order a glowing reticle is drawn at; greater than {@link ScopeLensState#ITEM_ORDER}. */
    public static final int ORDER = 100;

    /** How far in front of the reference plate a glowing reticle sits, in model units. */
    public static final float DEPTH_OFFSET = 0.1F;

    private ReticleGlow() {
    }

    /** @return whether the glow order is drained after the optic's own order, which is what "after the glass" means. */
    public static boolean drawnAfterTheOptic() {
        return ORDER > ScopeLensState.ITEM_ORDER;
    }

    /** @return whether a glowing reticle stands in front of the plate an ordinary reticle is drawn on. */
    public static boolean standsInFrontOfThePlate() {
        return DEPTH_OFFSET > BoneOverlayQuad.DEPTH_OFFSET;
    }
}
