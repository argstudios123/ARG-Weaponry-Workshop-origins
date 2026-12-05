package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.render.OverlayReferenceBones;
import com.arg_studios.arg_weaponry.attachment.definition.feature.BoneOverlayFeature;
import com.arg_studios.arg_weaponry.attachment.definition.feature.ReticleOverlayFeature;
import com.arg_studios.arg_weaponry.attachment.definition.feature.ScopeViewFeature;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

/**
 * Which bones are reference plates rather than geometry to draw.
 *
 * <p>The rule is what makes a see-through optic possible: the bone the overlay is painted on keeps its transform and its
 * dimensions, but its own cube is not submitted, so the world behind the lens is not covered by ARG's own geometry. The
 * cases pin that down for the two shipped overlay types, an arbitrary bone name, a duplicate and a model without overlays.</p>
 */
class OverlayReferenceBonesTest {

    private static final ScopeViewFeature MASK =
            new ScopeViewFeature("textures/gui/mask.png", "scope_overlay", true, 0.0, new JsonObject());

    private static final ReticleOverlayFeature RETICLE =
            new ReticleOverlayFeature("textures/gui/reticle.png", "reticle", false, 0.0, new JsonObject());

    @Test
    void aModelWithoutOverlaysHidesNothing() {
        assertTrue(OverlayReferenceBones.of(List.of()).isEmpty());
        assertTrue(OverlayReferenceBones.of(null).isEmpty());
        assertFalse(OverlayReferenceBones.hidesGeometry("scope_body", Set.of()));
    }

    @Test
    void everyOverlayBoneIsAReferenceBone() {
        Set<String> bones = OverlayReferenceBones.of(List.of(MASK, RETICLE));

        assertEquals(Set.of("scope_overlay", "scope_aperture", "reticle"), bones,
                "the lens plate and the aperture helper group are references; the reticle plate is too");
    }

    @Test
    void theApertureRingIsNeverAReferenceBone() {
        Set<String> bones = OverlayReferenceBones.of(List.of(MASK));

        assertFalse(OverlayReferenceBones.hidesGeometry(ScopeViewFeature.DEFAULT_APERTURE_RING_BONE, bones),
                "the ring is the visible border and must keep rendering with the optic");
        assertTrue(OverlayReferenceBones.hidesGeometry(ScopeViewFeature.DEFAULT_APERTURE_BONE, bones),
                "the aperture group only describes the opening and must not be drawn");
    }

    @Test
    void aCustomApertureBoneIsHiddenAndTheDefaultIsNotInvented() {
        ScopeViewFeature custom = new ScopeViewFeature("textures/gui/mask.png", "scope_overlay", "my_opening",
                "my_ring", false, 0.0, new JsonObject());

        Set<String> bones = OverlayReferenceBones.of(List.of(custom));

        assertTrue(OverlayReferenceBones.hidesGeometry("my_opening", bones));
        assertFalse(OverlayReferenceBones.hidesGeometry(ScopeViewFeature.DEFAULT_APERTURE_BONE, bones),
                "a configured name replaces the default one");
        assertFalse(OverlayReferenceBones.hidesGeometry("my_ring", bones));
    }

    @Test
    void anArbitraryBoneNameIsHonoured() {
        ReticleOverlayFeature custom =
                new ReticleOverlayFeature("textures/gui/dot.png", "my_own_plate", false, 0.0, new JsonObject());

        assertTrue(OverlayReferenceBones.hidesGeometry("my_own_plate",
                OverlayReferenceBones.of(List.of(custom))), "nothing here is tied to a scope bone name");
    }

    @Test
    void onlyTheNamedBoneIsHidden() {
        Set<String> bones = OverlayReferenceBones.of(List.of(MASK));

        assertTrue(OverlayReferenceBones.hidesGeometry("scope_overlay", bones));
        assertFalse(OverlayReferenceBones.hidesGeometry("scope_body", bones),
                "the rest of the optic keeps drawing normally");
        assertFalse(OverlayReferenceBones.hidesGeometry(null, bones));
        assertFalse(OverlayReferenceBones.hidesGeometry("scope_overlay", null));
    }

    @Test
    void twoOverlaysOnOneBoneCollapseToOneEntry() {
        ScopeViewFeature second =
                new ScopeViewFeature("textures/gui/tint.png", "scope_overlay", false, 0.0, new JsonObject());

        Set<String> bones = OverlayReferenceBones.of(List.of(MASK, second));

        assertEquals(2, bones.size(), "one lens plate and one aperture group, however many overlays use them");
        assertTrue(OverlayReferenceBones.hidesGeometry("scope_overlay", bones));
    }

    @Test
    void theListIsReadInDeclarationOrderAndToleratesNullEntries() {
        BoneOverlayFeature[] declared = new BoneOverlayFeature[] {RETICLE, null, MASK};

        Set<String> bones = OverlayReferenceBones.of(java.util.Arrays.asList(declared));

        assertEquals(List.of("reticle", "scope_overlay", "scope_aperture"), List.copyOf(bones));
    }
}
