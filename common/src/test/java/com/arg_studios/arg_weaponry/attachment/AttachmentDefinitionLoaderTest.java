package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.registry.AttachmentDefinitionLoader;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentLoadResult;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.core.PackDiagnostic.Severity;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * The content-pack side of the attachment subsystem: discovery, the placeholder policy, rejection and reloads.
 */
class AttachmentDefinitionLoaderTest {

    private static final String NAMESPACE = "arg_pack";

    @Test
    void everyDefinitionOfAPackIsReadAndEmptyPlaceholdersAreSkipped(@TempDir Path root) throws IOException {
        write(root, "attachments/scopes/skeleton_grip_tooltip.json", """
                {"attachment_name": "dmr_scope", "attachment_id": "arg_pack:dmr_scope",
                 "attachment_category": "scope"}
                """);
        write(root, "attachments/muzzles/suppressor.json", """
                {"attachment_name": "suppressor", "attachment_id": "arg_pack:suppressor",
                 "attachment_category": "muzzle"}
                """);
        write(root, "attachments/muzzles/empty.json", "");

        ValidationReport report = new ValidationReport();
        AttachmentLoadResult result = AttachmentDefinitionLoader.load(List.of(AttachmentRegistryTest.pack(root)),
                report);

        assertEquals(2, result.definitions().size());
        assertTrue(result.rejected().isEmpty());
        assertEquals(2, AttachmentRegistry.of(result.definitions(), report).size());
        assertEquals(0, report.count(Severity.ERROR), "an empty placeholder is not an error");
    }

    @Test
    void anInvalidDocumentIsRejectedWithoutStoppingTheOthers(@TempDir Path root) throws IOException {
        write(root, "attachments/scopes/good.json", """
                {"attachment_name": "good", "attachment_id": "arg_pack:good", "attachment_category": "scope"}
                """);
        write(root, "attachments/scopes/broken.json", "{ \"attachment_name\": ");
        write(root, "attachments/scopes/nameless.json", "{ \"attachment_id\": \"arg_pack:nameless\" }");

        ValidationReport report = new ValidationReport();
        AttachmentLoadResult result = AttachmentDefinitionLoader.load(List.of(AttachmentRegistryTest.pack(root)),
                report);

        assertEquals(1, result.definitions().size(), "only the good one loads");
        assertEquals(2, result.rejected().size());
        assertTrue(report.count(Severity.ERROR) >= 2);
    }

    @Test
    void theSamePassBuildsTheSameRegistryTwiceWithoutDuplicateErrors(@TempDir Path root) throws IOException {
        write(root, "attachments/scopes/skeleton_grip_tooltip.json", """
                {"attachment_name": "dmr_scope", "attachment_id": "arg_pack:dmr_scope", "attachment_category": "scope"}
                """);

        ValidationReport report = new ValidationReport();
        AttachmentLoadResult loaded = AttachmentDefinitionLoader.load(List.of(AttachmentRegistryTest.pack(root)),
                report);
        AttachmentRegistry once = AttachmentRegistry.of(loaded.definitions(), report);
        AttachmentRegistry twice = AttachmentRegistry.of(loaded.definitions(), report);

        assertEquals(1, once.size());
        assertEquals(1, twice.size(), "rebuilding from the same pass is idempotent");
        assertEquals(0, report.count(Severity.ERROR), "no duplicate is invented by rebuilding");
    }

    @Test
    void aMissingNamespaceDirectoryLoadsNothing(@TempDir Path root) {
        ValidationReport report = new ValidationReport();

        AttachmentLoadResult result = AttachmentDefinitionLoader.load(List.of(AttachmentRegistryTest.pack(root)),
                report);

        assertTrue(result.definitions().isEmpty());
        assertTrue(result.rejected().isEmpty());
        assertEquals(0, report.count(Severity.ERROR));
    }

    private static void write(Path root, String relative, String json) throws IOException {
        Path file = root.resolve("assets").resolve(NAMESPACE).resolve("weapons_registry").resolve(relative);
        Files.createDirectories(file.getParent());
        Files.writeString(file, json, StandardCharsets.UTF_8);
    }
}
