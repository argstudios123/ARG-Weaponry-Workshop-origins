package com.arg_studios.arg_weaponry.attachment.client.render;

import com.arg_studios.arg_weaponry.attachment.definition.feature.BoneOverlayFeature;
import com.arg_studios.arg_weaponry.attachment.definition.feature.ScopeViewFeature;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The bones an overlay feature uses as a positioning reference, and which therefore must not draw their own geometry.
 *
 * <h2>Why a reference bone's cube is hidden</h2>
 * <p>A creator models a lens plate or a reticle plate as a cube and names its bone in the feature
 * ({@code "overlay_bone": "scope_overlay"}). That cube exists to give the overlay a position, an orientation and a size -
 * nothing else. Drawing it would put an opaque, textured box across the lens, which is exactly what a see-through optic
 * must not have: the world behind the optic would be covered by ARG's own geometry.</p>
 *
 * <p>The cube's <em>geometry</em> is not thrown away, only its <em>submission</em>: {@code BoneOverlayQuad} keeps reading
 * the bone's mesh positions to size and place the overlay quad, so the authored dimensions still drive the result. The
 * decision is made from the features alone, so it is the same for a weapon, an optic or any future model, and it is pure so
 * it can be asserted headlessly.</p>
 */
public final class OverlayReferenceBones {

    private OverlayReferenceBones() {
    }

    /**
     * @param overlays the overlays of one definition, may be {@code null}
     * @return the bone names those overlays use, in declaration order; never {@code null}
     */
    public static Set<String> of(List<BoneOverlayFeature> overlays) {
        if (overlays == null || overlays.isEmpty()) {
            return Set.of();
        }
        Set<String> bones = new LinkedHashSet<>();
        for (BoneOverlayFeature overlay : overlays) {
            if (overlay != null && overlay.overlayBone() != null && !overlay.overlayBone().isBlank()) {
                bones.add(overlay.overlayBone());
            }
            // The aperture group is helper geometry in the same sense: the creator models the shape of the opening, the
            // renderer reads its silhouette to punch the bore. Drawing it would put an opaque solid across the very
            // opening it describes. Its sibling 'scope_aperture_ring' is deliberately not hidden - that one is the visible
            // border and must render with the rest of the optic.
            if (overlay instanceof ScopeViewFeature scope && scope.apertureBone() != null
                    && !scope.apertureBone().isBlank()) {
                bones.add(scope.apertureBone());
            }
        }
        // A LinkedHashSet copy rather than Set.copyOf, which does not promise to keep the declaration order this set is
        // documented to report.
        return Collections.unmodifiableSet(bones);
    }

    /**
     * @param boneName       a bone of the model being drawn, may be {@code null}
     * @param referenceBones the names from {@link #of(List)}, may be {@code null}
     * @return whether that bone's ordinary geometry must be skipped
     */
    public static boolean hidesGeometry(String boneName, Set<String> referenceBones) {
        return boneName != null && referenceBones != null && referenceBones.contains(boneName);
    }
}
