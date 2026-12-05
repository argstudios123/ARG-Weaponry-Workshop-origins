package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.render.AttachmentTextures;
import com.arg_studios.arg_weaponry.attachment.connector.ConnectorCatalog;
import com.arg_studios.arg_weaponry.attachment.connector.ConnectorResolver;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.definition.feature.BoneOverlayFeature;
import com.arg_studios.arg_weaponry.attachment.definition.feature.ReticleOverlayFeature;
import com.arg_studios.arg_weaponry.attachment.item.AttachmentItemIds;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentDefinitionLoader;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentLoadResult;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * The shipped pack's end-to-end registration and discovery preconditions.
 *
 * <p>Registering a Minecraft item needs the item registry, so it cannot run headlessly. What <em>can</em> be asserted is
 * everything the registration pass and the customization screen depend on, for every shipped definition without a
 * special case:</p>
 * <ul>
 *   <li>the definition's id is registerable in its own pack's namespace (the item id rule);</li>
 *   <li>its display document resolves a model, and that model exposes at least one connector - without which the
 *   authority refuses it on every slot and the list stays empty;</li>
 *   <li>declared overlays name a bone the model really contains, and a texture the pack really ships.</li>
 * </ul>
 */
class ShippedAttachmentRegistrationTest {

    @Test
    void everyShippedDefinitionCanBecomeAnItemAndBeOfferedInTheGui(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        AttachmentRegistry registry = registry(pack);

        assertFalse(registry.isEmpty(), "the shipped pack registers at least one attachment");
        for (AttachmentDefinition definition : registry.all()) {
            ContentPack owner = registry.packOf(definition.id());
            assertNotNull(owner, "the owning pack travels with '" + definition.idString() + "'");
            assertEquals(AttachmentItemIds.Decision.REGISTER,
                    AttachmentItemIds.decide(definition, owner.providesNamespace(definition.id().namespace()), false),
                    "the item id of '" + definition.idString() + "' is registerable in its own namespace");

            WeaponModel model = ConnectorCatalog.instance().model(owner, definition.model());
            assertNotNull(model, "the display document of '" + definition.idString() + "' resolves the model '"
                    + definition.model() + "'");
            assertFalse(ConnectorResolver.connectors(model).isEmpty(), "the model of '" + definition.idString()
                    + "' exposes a connector, which is what makes it appear on a slot");
        }
    }

    @Test
    void theReflexSightDeclaresTheReticleFeatureOnABoneItsModelContains(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        AttachmentRegistry registry = registry(pack);
        AttachmentDefinition reflex = registry.find("arg_pack:reflex_sight").orElse(null);

        assertNotNull(reflex, "the shipped Reflex Sight is registered");
        assertEquals("scope", reflex.category().id(), "its creator-declared category is preserved");
        assertTrue(reflex.hasGroup("arg_sights_default"), "its creator-declared group is preserved");
        assertNotNull(reflex.aiming(), "its magnification feature parses (the 'scope_zooming' spelling is accepted)");
        assertEquals(1, reflex.aiming().levelCount());
        assertTrue(reflex.aiming().baseZoom() >= com.arg_studios.arg_weaponry.weapon.aiming.AimZoom.MIN_ZOOM,
                "the declared level is a usable magnification factor, not a widened view");

        List<BoneOverlayFeature> overlays = reflex.overlays();
        assertEquals(1, overlays.size(), "it declares exactly one overlay");
        BoneOverlayFeature overlay = overlays.get(0);
        assertTrue(overlay instanceof ReticleOverlayFeature, "the overlay is the generic 'reticle' feature");

        WeaponModel model = ConnectorCatalog.instance().model(registry.packOf(reflex.id()), reflex.model());
        assertNotNull(model);
        assertNotNull(model.bone(overlay.overlayBone()), "the configured bone '" + overlay.overlayBone()
                + "' exists in the model");
        assertNotNull(model.bone("scope_view"), "and the model also supplies an aiming anchor");

        ResourceId texture = AttachmentTextures.resolve(reflex, overlay.overlayTexture());
        assertNotNull(texture, "the configured overlay texture is a usable resource id");
        Path file = pack.root().resolve("assets").resolve(texture.namespace())
                .resolve("textures").resolve(texture.path() + ".png");
        assertTrue(Files.isRegularFile(file), "the pack ships the overlay texture: " + file);
    }

    @Test
    void theReflexSightLoadsWithoutAWarning(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        ValidationReport report = new ValidationReport();
        AttachmentDefinitionLoader.load(List.of(pack), report);

        List<String> findings = report.diagnostics().stream()
                .filter(diagnostic -> diagnostic.source() != null && diagnostic.source().contains("reflex_sight"))
                .filter(diagnostic -> diagnostic.severity() != com.arg_studios.arg_weaponry.core.PackDiagnostic.Severity.INFO)
                .map(diagnostic -> diagnostic.severity() + " " + diagnostic.location() + ": " + diagnostic.message())
                .toList();

        assertTrue(findings.isEmpty(), "the shipped Reflex Sight must load cleanly, but: " + findings);
    }

    private static AttachmentRegistry registry(ContentPack pack) {
        ValidationReport report = new ValidationReport();
        AttachmentLoadResult loaded = AttachmentDefinitionLoader.load(List.of(pack), report);
        return AttachmentRegistry.of(loaded.definitions(), report);
    }
}
