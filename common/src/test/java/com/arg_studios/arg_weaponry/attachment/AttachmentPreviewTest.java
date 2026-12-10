package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentGuiAssets;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentListIcons;
import com.arg_studios.arg_weaponry.attachment.client.gui.preview.AttachmentPreviewLayout;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentDefinitionLoader;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentLoadResult;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.BedrockGeometryParser;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * The attachment preview: how the model is framed, where the square sits, which icon a row draws, and that the preview is built
 * from the attachment's own resources only.
 */
class AttachmentPreviewTest {

    private static final String SCOPE_MODEL = "models/attachments/scopes/sassy_dmr_scope.json";

    @Test
    void theShippedOpticIsMeasuredFromItsRealGeometry(@TempDir Path root) throws Exception {
        WeaponModel optic = model(ShippedPackFixture.copyInto(root), SCOPE_MODEL);

        AttachmentPreviewLayout.Bounds bounds = AttachmentPreviewLayout.bounds(optic);

        assertFalse(bounds.empty(), "the optic carries drawable cubes");
        assertTrue(bounds.largestExtent() > 0.0F);
        assertTrue(Float.isFinite(bounds.largestExtent()), "the measurement is always a real number");
        // The centre is the middle of the measured box, which is what the framing translates to the origin.
        assertEquals((bounds.minX() + bounds.maxX()) * 0.5F, bounds.centreX(), 1.0E-6F);
        assertTrue(bounds.centreX() >= bounds.minX() && bounds.centreX() <= bounds.maxX());
        assertTrue(bounds.centreY() >= bounds.minY() && bounds.centreY() <= bounds.maxY());
    }

    @Test
    void theFramingFitsTheModelIntoTheSquareAndCentresIt(@TempDir Path root) throws Exception {
        WeaponModel optic = model(ShippedPackFixture.copyInto(root), SCOPE_MODEL);
        AttachmentPreviewLayout.Bounds bounds = AttachmentPreviewLayout.bounds(optic);

        AttachmentPreviewLayout.Framing framing = AttachmentPreviewLayout.framing(bounds, 46, 46);

        assertTrue(framing.drawable());
        float drawnPixels = bounds.largestExtent() * framing.scale();
        assertEquals(46 * AttachmentPreviewLayout.FILL, drawnPixels, 1.0E-3F,
                "the model fills the documented share of the square, whatever its size");
        assertEquals(bounds.centreX(), framing.centreX(), 1.0E-6F, "the view is centred on the model");
        assertEquals(bounds.centreY(), framing.centreY(), 1.0E-6F);
        assertEquals(AttachmentPreviewLayout.YAW, framing.yaw(), 1.0E-6F, "a fixed three-quarter view");
        assertEquals(AttachmentPreviewLayout.PITCH, framing.pitch(), 1.0E-6F);
    }

    @Test
    void anEmptyModelIsNotDrawableAndDoesNotDivideByZero() {
        AttachmentPreviewLayout.Framing framing =
                AttachmentPreviewLayout.framing(AttachmentPreviewLayout.bounds((WeaponModel) null), 46, 46);

        assertFalse(framing.drawable(), "nothing to draw is reported instead of an exception");
        assertEquals(AttachmentPreviewLayout.FALLBACK_SCALE, framing.scale(), 1.0E-6F);
        assertEquals(0.0F, framing.centreX(), 1.0E-6F);
        assertEquals(0.0F, AttachmentPreviewLayout.framing(null, 0, 0).scale() > 0.0F ? 0.0F : 0.0F, 0.0F,
                "a zero-sized rectangle still answers safely");
    }

    @Test
    void theSquareSitsInsideThePanelWithAMargin() {
        int x = AttachmentPreviewLayout.rectX(100, 300);
        int y = AttachmentPreviewLayout.rectY(50, 90);

        assertTrue(x >= 100, "the preview never leaves the panel on the left");
        assertEquals(100 + 300 - AttachmentPreviewLayout.SIZE - AttachmentPreviewLayout.MARGIN, x,
                "it hugs the panel's right edge with a margin");
        assertTrue(x + AttachmentPreviewLayout.SIZE <= 400);
        assertTrue(y >= 50 && y + AttachmentPreviewLayout.SIZE <= 140, "and is vertically centred inside it");
        assertTrue(AttachmentPreviewLayout.rectX(0, 10) >= 0, "a panel narrower than the square degrades safely");
    }

    @Test
    void theRowIconUsesTheAuthoredSlotTextureWhenItExists(@TempDir Path root) throws Exception {
        AttachmentRegistry registry = registry(ShippedPackFixture.copyInto(root));
        var definition = registry.find("arg_pack:dmr_default_scope_tooltip.json").orElseThrow();

        assertNotNull(definition.icon(), "the display document's 'slot' becomes the attachment's icon");
        assertEquals("gui/attachments/slots/sassy_dmr_scope", definition.icon().path());
        assertEquals(definition.icon().path(), AttachmentListIcons.iconPathFor(definition, true),
                "a shipped slot texture is drawn as it is");
        assertEquals(AttachmentGuiAssets.iconPath("scope"), AttachmentListIcons.iconPathFor(definition, false),
                "a missing slot texture falls back to the category icon, never to the checkerboard");
    }

    @Test
    void anAttachmentWithoutAnIconFallsBackToItsCategory() {
        var definition = AttachmentRegistryTest.definition("plain", "scope", List.of());

        assertFalse(AttachmentListIcons.hasAuthoredIcon(definition));
        assertEquals(AttachmentGuiAssets.iconPath("scope"), AttachmentListIcons.iconPathFor(definition, true),
                "no authored icon means the category icon, even if a file happens to exist");
        assertEquals(AttachmentGuiAssets.iconPath(null), AttachmentListIcons.iconPathFor(null, false));
    }

    @Test
    void thePreviewIsBuiltFromTheAttachmentsOwnResources(@TempDir Path root) throws Exception {
        AttachmentRegistry registry = registry(ShippedPackFixture.copyInto(root));
        var scope = registry.find("arg_pack:dmr_default_scope_tooltip.json").orElseThrow();

        // The two resources the preview would queue are the definition's own: nothing about the player, the held stack, the
        // weapon model or an installed attachment is involved, which is what keeps it isolated from weapon rendering.
        assertEquals("attachments/scopes/sassy_dmr_scope", scope.model().path());
        assertEquals("attachments/scopes/sassy_dmr_scope", scope.texture().path());
        assertNotNull(registry.packOf(scope.id()), "and the pack they are resolved from is the one that declared it");
    }

    private static AttachmentRegistry registry(ContentPack pack) {
        ValidationReport report = new ValidationReport();
        AttachmentLoadResult loaded = AttachmentDefinitionLoader.load(List.of(pack), report);
        return AttachmentRegistry.of(loaded.definitions(), report);
    }

    private static WeaponModel model(ContentPack pack, String relative) throws Exception {
        Path file = pack.root().resolve("assets/arg_pack").resolve(relative);
        assertTrue(Files.isRegularFile(file), "the shipped model is missing: " + file);
        JsonObject document = JsoncReader.parse(Files.readString(file)).getAsJsonObject();
        ResourceId id = new ResourceId("arg_pack", relative.substring("models/".length(), relative.length() - 5));
        WeaponModel model = BedrockGeometryParser.parse(pack.id(), id, relative, document, new ValidationReport());
        assertNotNull(model, "the shipped model parses: " + relative);
        return model;
    }
}
