package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.connector.HostModelResolution;
import com.arg_studios.arg_weaponry.attachment.connector.HostSource;
import com.arg_studios.arg_weaponry.attachment.networking.AttachmentHosts;
import com.arg_studios.arg_weaponry.attachment.weapon.WeaponAttachmentCompatibility;
import com.arg_studios.arg_weaponry.core.PackDiagnostic.Severity;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The failure modes of host connector resolution must be distinguishable.
 *
 * <p>This is the regression guard for the defect that produced an unexplained "No connectors" panel: every step of the
 * chain used to collapse into one empty list. A weapon whose model has no connector bone, a weapon whose model is
 * missing, and a weapon whose display document is missing are now three different answers, each with a message that names
 * what was actually looked at.</p>
 */
class AttachmentHostResolutionTest {

    @Test
    void aModelThatDoesNotExistIsReportedAsAMissingModel(@TempDir Path root) throws Exception {
        ContentPack pack = packWith(root, """
                { "model": "arg_pack:weapons/test/absent", "texture": "arg_pack:weapons/test/test" }
                """, null);

        ValidationReport report = new ValidationReport();
        HostModelResolution resolution = AttachmentHosts.resolveHostModel(source(pack), report);

        assertEquals(HostModelResolution.Status.MODEL_UNAVAILABLE, resolution.status());
        assertEquals("arg_pack:weapons/test/absent", resolution.model().asString());
        assertTrue(resolution.describeFailure("arg_pack:test_weapon").contains("missing or cannot"));
        assertFalse(report.diagnostics().isEmpty(), "a missing model is reported");
    }

    @Test
    void aMissingDisplayDocumentIsReportedAsSuch(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.pack(root);

        ValidationReport report = new ValidationReport();
        HostModelResolution resolution = AttachmentHosts.resolveHostModel(source(pack), report);

        assertEquals(HostModelResolution.Status.DISPLAY_UNAVAILABLE, resolution.status());
        assertTrue(resolution.describeFailure("arg_pack:test_weapon").contains("display configuration"));
    }

    /**
     * The shipped model with its connector bones renamed away must be reported, not silently ignored.
     *
     * <p>This is the regression guard for the defect itself: a weapon model that parses cleanly but carries no
     * {@code ac_}/{@code am_} bone used to reach the screen as an unexplained empty list. The test keeps the real file, so
     * the bone count and the diagnostic text are the ones a player would really see.</p>
     */
    @Test
    void theShippedModelWithoutConnectorBonesIsReportedWithItsBoneCount(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        Path model = pack.root().resolve("assets/arg_pack/models/weapons/dmrs/m100_dmr/m100_dmr.json");
        String json = Files.readString(model);
        for (String connector : new String[] {"am_stock", "am_scope", "am_grip", "am_muzzle"}) {
            json = json.replace(connector, connector.substring(3) + "_mount");
        }
        Files.writeString(model, json);
        HostSource source = new HostSource(pack, new ResourceId("arg_pack", "weapons/dmrs/m100_dmr/m100_dmr"),
                "arg_pack:m100_dmr", new ResourceId("arg_pack", "weapons/dmrs/m100_dmr"),
                WeaponAttachmentCompatibility.permissive().policy());

        AttachmentHosts.clear();
        ValidationReport report = new ValidationReport();
        HostModelResolution resolution = AttachmentHosts.resolveHostModel(source, report);

        assertEquals(HostModelResolution.Status.NO_CONNECTORS, resolution.status());
        assertTrue(resolution.slots().isEmpty());
        assertTrue(resolution.boneCount() >= 50,
                "the diagnostic reports the real bone count: " + resolution.boneCount());
        assertEquals(1, report.count(Severity.WARNING));
        String message = report.diagnostics().get(0).message();
        assertTrue(message.contains("arg_pack:weapons/dmrs/m100_dmr/m100_dmr"),
                "the message names the model: " + message);
        assertTrue(message.contains("ac_<slot>"), "the message names the accepted spellings: " + message);
        assertTrue(resolution.describeFailure("arg_pack:m100_dmr").contains("no attachment connector"));
    }

    private static HostSource source(ContentPack pack) {
        return new HostSource(pack, new ResourceId("arg_pack", "weapons/test/test"), "arg_pack:test_weapon",
                new ResourceId("arg_pack", "weapons/test/test"), WeaponAttachmentCompatibility.permissive().policy());
    }

    /**
     * @param root    a temporary directory
     * @param display the display document, or {@code null} to leave it out
     * @param model   the geometry document, or {@code null} to leave it out
     * @return the pack
     */
    private static ContentPack packWith(Path root, String display, String model) throws Exception {
        Path packRoot = root.resolve("test_pack");
        if (display != null) {
            write(packRoot, "assets/arg_pack/display/weapons/test/test.json", display);
        }
        if (model != null) {
            write(packRoot, "assets/arg_pack/models/weapons/test/test.json", model);
        }
        return ShippedPackFixture.pack(packRoot);
    }

    private static void write(Path packRoot, String relative, String contents) throws Exception {
        Path file = packRoot.resolve(relative);
        Files.createDirectories(file.getParent());
        Files.writeString(file, contents);
    }
}
