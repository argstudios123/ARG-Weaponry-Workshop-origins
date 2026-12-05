package com.arg_studios.arg_weaponry.attachment.client.scope;

import com.arg_studios.arg_weaponry.attachment.definition.feature.BoneOverlayFeature;
import com.arg_studios.arg_weaponry.attachment.definition.feature.ScopeViewFeature;

/**
 * The scope-rendering rules: which overlay belongs to the optic and how strongly it is drawn.
 *
 * <h2>The see-through design, in one paragraph</h2>
 * <p>ARG does <strong>not</strong> render the world a second time into a scope-shaped target. The main camera renders the
 * world once, with the magnification applied to its field of view (see {@code WeaponAiming#fovFor}); the lens plate of the
 * optic is a reference bone whose opaque cube is not submitted, so the already-rendered world shows through the hole; and
 * the configured overlay texture is composited over that hole as one translucent quad in the lens bone's frame. The result
 * is a real see-through optic - the optics' frame, the reticle and the world through the glass - at the cost of a few
 * quads. PiP is not implemented, not as an option and not as a hidden fallback.</p>
 *
 * <h2>Why the scope mask is tied to the aim transition</h2>
 * <p>The mask artwork is authored for the moment the eye is behind the optic: it is a vignette plus a reticle, often with
 * an opaque surround. Drawn at hip fire, that surround would hang as a dark rectangle on the lens while the player is
 * looking at the weapon from the side. The mask therefore fades in with the same eased progress that brings the weapon
 * onto the optic, and fades out when the aim is released.</p>
 *
 * <h2>Why a reticle follows the same transition</h2>
 * <p>A sight-picture reticle has the same problem in the opposite direction: a red dot painted on the glass means something
 * only at the moment the eye is behind it, and at the hip it is a decal on a part the player is looking at from the side. A
 * reticle whose {@code reticle_visibility} is {@code "aiming_only"} (the default) therefore uses the same eased progress,
 * which also buys a real fade-in instead of a pop: the quad is a translucent, vertex-coloured one, so scaling its alpha is all
 * "fading" has to mean. A definition that writes {@code "always"} keeps the pre-existing behaviour - full strength whether
 * aiming or not, and in every static draw.</p>
 *
 * <p>Pure: no Minecraft type, no render state, no clock. That is what lets the rule be asserted headlessly, and it keeps
 * the scope-specific policy in this one place instead of scattering it through the model renderer.</p>
 */
public final class ScopeRenderer {

    /** An overlay fainter than this is not submitted at all; below it the quad cannot be seen. */
    public static final float MIN_VISIBLE_ALPHA = 0.02F;

    private ScopeRenderer() {
    }

    /**
     * @param feature a declared overlay, may be {@code null}
     * @return whether this overlay is the optic's lens mask rather than an independent reticle
     */
    public static boolean isScopeMask(BoneOverlayFeature feature) {
        return feature instanceof ScopeViewFeature;
    }

    /**
     * The alpha one overlay is drawn with.
     *
     * <p>Both the {@code scope_view} mask and any overlay that is <em>aiming only</em> follow the eased aim progress: they
     * are the sight picture, so they are absent at the hip and fade in as the weapon comes onto the optic. Everything else -
     * including a reticle that writes {@code "always"} - is fully opaque at every progress.</p>
     *
     * @param feature      the overlay, may be {@code null}
     * @param aimProgress  the eased aim progress, {@code 0} at hip fire and {@code 1} at full aim
     * @return {@code 0..1}; the sight picture follows the aim transition, everything else is fully opaque
     */
    public static float alphaFor(BoneOverlayFeature feature, float aimProgress) {
        if (feature == null) {
            return 0.0F;
        }
        if (!isScopeMask(feature) && !feature.aimingOnly()) {
            return 1.0F;
        }
        return eased(aimProgress);
    }

    /**
     * @param aimProgress the eased aim progress, possibly non-finite
     * @return the progress clamped to {@code 0..1}, and {@code 0} when it is not a number
     */
    private static float eased(float aimProgress) {
        return Float.isFinite(aimProgress) ? Math.max(0.0F, Math.min(1.0F, aimProgress)) : 0.0F;
    }

    /**
     * @param feature     the overlay, may be {@code null}
     * @param aimProgress the eased aim progress
     * @return whether the overlay is visible enough to submit this frame
     */
    public static boolean draws(BoneOverlayFeature feature, float aimProgress) {
        return alphaFor(feature, aimProgress) >= MIN_VISIBLE_ALPHA;
    }
}
