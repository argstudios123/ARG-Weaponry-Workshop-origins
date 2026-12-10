package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.connector.ConnectorCatalog;
import com.arg_studios.arg_weaponry.attachment.client.render.OverlayReferenceBones;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentDefinitionLoader;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentLoadResult;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.features.model_part_visibility.ModelPartVisibilityFeature;
import com.arg_studios.arg_weaponry.features.model_part_visibility.ModelPartVisibilityResolver;
import com.arg_studios.arg_weaponry.features.model_part_visibility.RenderState;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The shipped DMR scope, end to end: its {@code model_part_visibility} entry is parsed by the real loader and compiled
 * against the real model.
 *
 * <p>This is the automated half of the in-game acceptance run for the feature: as a standalone item the optic hides the
 * plate its {@code scope_view} overlay only exists to position (no black cube), and on the gun the same bone is drawn so
 * the overlay and the aperture work exactly as before. The shipped definition also names a part the shipped model does not
 * contain, which is the "unknown bone" case on real content.</p>
 */
class ShippedScopeModelPartVisibilityTest {

    private static final ResourceId DMR_SCOPE = new ResourceId("arg_pack", "dmr_default_scope_tooltip.json");

    @Test
    void theShippedScopeHidesItsOverlayPlateOffTheWeaponOnly(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        ValidationReport report = new ValidationReport();
        AttachmentLoadResult loaded = AttachmentDefinitionLoader.load(List.of(pack), report);
        AttachmentRegistry registry = AttachmentRegistry.of(loaded.definitions(), report);
        AttachmentDefinition definition = registry.find(DMR_SCOPE).orElseThrow();

        ModelPartVisibilityFeature feature = definition.feature(ModelPartVisibilityFeature.class);
        assertNotNull(feature, "the shipped scope declares 'model_part_visibility'");
        assertFalse(feature.isEmpty());

        WeaponModel model = ConnectorCatalog.instance().model(registry.packOf(definition.id()), definition.model());
        assertNotNull(model);
        assertNotNull(model.bone("scope_overlay"), "the model really carries the plate the rule names");

        Set<String> unknownParts = new LinkedHashSet<>();
        ModelPartVisibilityResolver resolver = ModelPartVisibilityResolver.compile(feature, model, unknownParts::add);

        assertFalse(resolver.isBoneVisible("scope_overlay", RenderState.STANDALONE),
                "as a standalone item the plate is not drawn: no black cube in the GUI, on the ground or in the editor");
        assertTrue(resolver.isBoneVisible("scope_overlay", RenderState.ON_WEAPON),
                "on the gun it is drawn, so 'scope_view' paints the same overlay it always did");
        assertTrue(resolver.isBoneVisible("scope_body", RenderState.STANDALONE),
                "nothing else about the optic changes");
        assertEquals(Set.of("reticle"), unknownParts,
                "the shipped definition names the 'reticle' part this model does not have; that rule is reported once and"
                        + " skipped, which is exactly the documented handling of an unknown bone");
    }

    @Test
    void aScopeLyingOnTheGroundDoesNotDrawItsApertureDisc(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        ValidationReport report = new ValidationReport();
        AttachmentLoadResult loaded = AttachmentDefinitionLoader.load(List.of(pack), report);
        AttachmentRegistry registry = AttachmentRegistry.of(loaded.definitions(), report);
        AttachmentDefinition definition = registry.find(DMR_SCOPE).orElseThrow();
        WeaponModel model = ConnectorCatalog.instance().model(registry.packOf(definition.id()), definition.model());
        assertNotNull(model);
        assertTrue(model.bone("scope_aperture").meshes().size() > 0,
                "the bore's disc is real geometry: a 24-poly mesh of the shipped model");
        assertTrue(OverlayReferenceBones.of(definition.overlays()).contains("scope_aperture"),
                "and it is one of the reference plates an overlay uses");

        // Exactly what AttachmentStaticRenderer asks for: every standalone context - ground, hand, item frame, shelf,
        // head and the display editor preview - goes through this resolver before a single bone is submitted.
        ModelPartVisibilityResolver standalone = ModelPartVisibilityResolver.ofStandaloneAttachment(
                definition.idString(), model, () -> definition.feature(ModelPartVisibilityFeature.class),
                () -> OverlayReferenceBones.of(definition.overlays()));

        assertFalse(standalone.isBoneVisible("scope_aperture", RenderState.STANDALONE),
                "the black octagon across the front of a dropped scope is not drawn");
        assertFalse(standalone.isBoneVisible("scope_overlay", RenderState.STANDALONE),
                "and neither is the lens plate");
        assertTrue(standalone.isBoneVisible("scope_aperture_ring", RenderState.STANDALONE),
                "the visible border around the lens keeps drawing");
        assertTrue(standalone.isBoneVisible("scope_body", RenderState.STANDALONE));
        assertTrue(standalone.isBoneVisible("sassy_scope", RenderState.STANDALONE));

        for (String bone : model.bonesByName().keySet()) {
            assertTrue(standalone.isBoneVisible(bone, RenderState.ON_WEAPON),
                    "nothing about the optic on a gun changed: " + bone);
        }
    }
}
