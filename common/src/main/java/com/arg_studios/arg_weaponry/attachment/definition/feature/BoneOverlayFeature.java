package com.arg_studios.arg_weaponry.attachment.definition.feature;

/**
 * A feature that paints a texture onto one bone of the model it belongs to.
 *
 * <p>This is the shared contract of every overlay feature, so the renderer never has to know which
 * {@code feature_type} produced it: it resolves the configured bone, takes that bone's current transform and draws the
 * configured texture there. {@link ScopeViewFeature} and {@link ReticleOverlayFeature} are the two implementations this
 * build ships, and a future overlay (a lens tint, an illuminated ring, a sight shadow) only has to implement this
 * interface and register a parser in {@link AttachmentFeatures}.</p>
 *
 * <p>Pure data: no Minecraft type, no texture upload, no renderer. That keeps a definition parseable and testable without
 * a game, and it is what lets the rendering side stay generic.</p>
 */
public interface BoneOverlayFeature extends AttachmentFeature {

    /**
     * @return the configured texture, <strong>as written</strong>: a bare path ({@code textures/gui/x.png}) resolved in
     *         the attachment's own namespace, or a full identifier ({@code arg_pack:textures/gui/x.png})
     */
    String overlayTexture();

    /** @return the bone whose transform positions the overlay; never {@code null} */
    String overlayBone();

    /** @return whether the overlay drifts with the eye instead of being pinned to its bone */
    boolean parallax();

    /** @return the edge length in model units, or {@code 0} when the bone's own geometry decides it */
    double overlaySize();

    /**
     * @return whether the overlay paints light rather than lit artwork: an emissive, full-bright quad drawn after the rest
     *         of the optic, so a reticle reads as illuminated in a dark room. {@code false} for ordinary artwork, which is
     *         shaded and depth-tested like the geometry it is painted on.
     */
    default boolean glow() {
        return false;
    }

    /**
     * Whether the overlay belongs to the sight picture rather than to the optic's appearance, i.e. whether it is drawn only
     * while the player is aiming through it and fades with the aim transition.
     *
     * <p>Default {@code false}: an overlay that says nothing is drawn at full strength at all times, which is what every
     * existing overlay does and what {@code ReticleVisibility.ALWAYS} asks for. The renderer only multiplies the quad's
     * per-vertex alpha by the aim progress, so a feature that opts in needs no second pipeline and no threshold.</p>
     *
     * @return whether the overlay follows the eased aim progress instead of being drawn constantly
     */
    default boolean aimingOnly() {
        return false;
    }
}
