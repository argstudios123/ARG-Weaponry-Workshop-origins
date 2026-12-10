package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentDefinitionLoader;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentLoadResult;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.core.PackDiagnostic.Severity;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.stream.Stream;

/**
 * The shipped default pack's attachment definitions must load from the classpath exactly as they ship.
 *
 * <p>The bundled pack is copied into a temporary directory first: the loader reads files (never classpath streams), which
 * is the same thing the game does with an installed pack. That keeps this test independent of how the resources are
 * packaged and lets it assert the loader's own behaviour rather than the test classpath's.</p>
 */
class ShippedAttachmentDefinitionTest {

    private static final String PACK = "assets/arg_weaponry/weapon_packs/arg_default_pack";

    @Test
    void everyShippedAttachmentDefinitionParsesWithoutAnError(@TempDir Path root) throws Exception {
        Path packRoot = copyPack(root);
        ContentPack pack = new ContentPack("arg_default_pack",
                com.arg_studios.arg_weaponry.pack.ContentPackSource.BUNDLED,
                new com.arg_studios.arg_weaponry.pack.PackMetadata(null, null, null, "arg_default_pack", null, null),
                packRoot, List.of("arg_pack"));

        ValidationReport report = new ValidationReport();
        AttachmentLoadResult result = AttachmentDefinitionLoader.load(List.of(pack), report);

        for (AttachmentLoadResult.RejectedDefinition rejected : result.rejected()) {
            assertFalse(true, "the shipped definition " + rejected.source() + " was rejected: " + rejected.reason());
        }
        assertEquals(0, report.count(Severity.ERROR),
                "the shipped pack must not produce an error; findings: " + report.diagnostics());
        assertFalse(result.definitions().isEmpty(), "the shipped pack declares at least one attachment");

        AttachmentRegistry registry = AttachmentRegistry.of(result.definitions(), report);
        AttachmentDefinition scope = registry.find("arg_pack:dmr_default_scope_tooltip.json").orElse(null);
        assertNotNull(scope, "the shipped DMR scope is registered");
        assertEquals("scope", scope.category().id());
        assertTrue(scope.hasGroup("arg_scope_default"));
        assertNotNull(scope.aiming(), "the shipped scope declares its magnification levels");
        assertEquals(3, scope.aiming().levelCount());
        assertNotNull(scope.scopeView(), "the shipped scope declares its overlay");
        assertEquals("scope_overlay", scope.scopeView().overlayBone());
        assertNotNull(registry.packOf(scope.id()), "the owning pack travels with the definition");
    }

    /**
     * @param root the temporary directory
     * @return the copied pack root
     */
    private static Path copyPack(Path root) throws IOException, URISyntaxException {
        URL resource = ShippedAttachmentDefinitionTest.class.getClassLoader().getResource(PACK);
        assertNotNull(resource, "the shipped pack " + PACK + " is not on the test classpath");
        Path source = Path.of(resource.toURI());
        Path target = root.resolve("arg_default_pack");
        try (Stream<Path> walk = Files.walk(source)) {
            for (Path path : walk.toList()) {
                Path destination = target.resolve(source.relativize(path).toString());
                if (Files.isDirectory(path)) {
                    Files.createDirectories(destination);
                } else {
                    Files.createDirectories(destination.getParent());
                    try (InputStream in = Files.newInputStream(path)) {
                        Files.copy(in, destination, StandardCopyOption.REPLACE_EXISTING);
                    }
                }
            }
        }
        return target;
    }
}
