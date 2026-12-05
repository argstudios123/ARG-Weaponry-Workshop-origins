package com.arg_studios.arg_weaponry.attachment.client.render;

import com.arg_studios.arg_weaponry.attachment.definition.feature.BoneOverlayFeature;
import com.arg_studios.arg_weaponry.attachment.definition.feature.ScopeViewFeature;

/**
 * Which space an overlay lives in, and therefore whether parallax may move it.
 *
 * <h2>Two spaces, two responsibilities</h2>
 * <p>An optic is a physical object: its housing, its aperture, its ring, the artwork painted on its lens and the reticle
 * etched into it all move with the weapon, so they are authored in <strong>optic space</strong> - the bone's own frame,
 * carried through the mount and the whole parent chain. A reticle, however, may be modelled to sit slightly in front of the
 * lens and to shift as the eye moves off the optical axis; that is <strong>reticle space</strong>.</p>
 *
 * <p>Applying the reticle's displacement to <em>every</em> overlay is what made an installed scope appear to float over its
 * own lens: the {@code scope_view} mask - the vignette and the lens artwork - was being offset by the parallax, so the
 * picture drifted relative to the tube it is painted on. The rule is therefore structural, not a per-definition flag:</p>
 * <ul>
 *   <li>{@link ScopeViewFeature} is always optic space: it never parallaxes, whatever its definition says.</li>
 *   <li>Any other overlay ({@code reticle}) may parallax when it asks for it.</li>
 * </ul>
 *
 * <p>Pure and free of Minecraft types, so it is asserted headlessly.</p>
 */
public final class OverlaySpaces {

    private OverlaySpaces() {
    }

    /**
     * @param feature a parsed overlay, may be {@code null}
     * @return whether the overlay is painted on the optic itself and must stay attached to it
     */
    public static boolean followsOptic(BoneOverlayFeature feature) {
        return feature instanceof ScopeViewFeature;
    }

    /**
     * @param feature a parsed overlay, may be {@code null}
     * @return whether the overlay may be displaced by the parallax; never for lens artwork
     */
    public static boolean parallaxes(BoneOverlayFeature feature) {
        return feature != null && feature.parallax() && !followsOptic(feature);
    }
}
