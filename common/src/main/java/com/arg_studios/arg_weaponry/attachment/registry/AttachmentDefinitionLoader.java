package com.arg_studios.arg_weaponry.attachment.registry;

import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinitionParser;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.features.tooltip.TooltipDocumentLoader;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinitionDiscovery;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinitionLoader;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Discovers attachment definitions inside the discovered content packs and parses them.
 *
 * <p>Definitions live below {@code assets/<namespace>/weapons_registry/attachments/}, the location the shipped pack
 * already uses. Discovery recursion and the {@code .json} filter are shared with the weapon loader
 * ({@link WeaponDefinitionDiscovery}); only the identity prefix differs, because an attachment's file identity is
 * {@code <namespace>:attachments/<relative path>}.</p>
 *
 * <p>Each file is handled independently: reading, JSON syntax, document structure and the required properties can each
 * reject one definition while every other one loads. An <em>empty</em> file is skipped as an intentional placeholder
 * (the shipped pack ships five of them), not reported as an error - {@code ContentInventory} already describes those
 * files as placeholders, and this loader agrees with it.</p>
 */
public final class AttachmentDefinitionLoader {

    /** Directory below a namespace that holds the registry. */
    public static final String REGISTRY_DIRECTORY = WeaponDefinitionLoader.REGISTRY_DIRECTORY;

    /** Directory below the registry that holds attachment definitions. */
    public static final String ATTACHMENTS_DIRECTORY = REGISTRY_DIRECTORY + "/attachments";

    /** The identity prefix of an attachment definition file. */
    private static final String IDENTITY_PREFIX = "attachments/";

    private AttachmentDefinitionLoader() {
    }

    /**
     * Loads every attachment definition from the given packs.
     *
     * @param packs  the discovered content packs
     * @param report the report to collect diagnostics in
     * @return the accepted and rejected definitions; never {@code null}
     */
    public static AttachmentLoadResult load(List<ContentPack> packs, ValidationReport report) {
        List<AttachmentLoadResult.LoadedAttachment> definitions = new ArrayList<>();
        List<AttachmentLoadResult.RejectedDefinition> rejected = new ArrayList<>();
        if (packs == null) {
            return AttachmentLoadResult.empty();
        }

        for (ContentPack pack : packs) {
            for (String namespace : pack.resourceNamespaces()) {
                Path root = pack.root().resolve("assets").resolve(namespace).resolve(ATTACHMENTS_DIRECTORY);
                for (Path file : listDefinitionFiles(pack, namespace, root, report)) {
                    loadDefinition(pack, namespace, root, file, report, definitions, rejected);
                }
            }
        }

        return new AttachmentLoadResult(definitions, rejected);
    }

    private static List<Path> listDefinitionFiles(ContentPack pack, String namespace, Path root,
                                                  ValidationReport report) {
        if (!Files.isDirectory(root)) {
            return List.of();
        }
        try {
            return WeaponDefinitionDiscovery.listDefinitionFiles(root);
        } catch (IOException e) {
            report.error(pack.id(), "assets/" + namespace + "/" + ATTACHMENTS_DIRECTORY,
                    "Failed to list attachment definitions: " + e.getMessage());
            return List.of();
        }
    }

    private static void loadDefinition(ContentPack pack, String namespace, Path root, Path file,
                                       ValidationReport report, List<AttachmentLoadResult.LoadedAttachment> definitions,
                                       List<AttachmentLoadResult.RejectedDefinition> rejected) {
        String packRelative = pack.root().relativize(file).toString().replace('\\', '/');

        ResourceId fileIdentity;
        try {
            fileIdentity = identity(namespace, root, file);
        } catch (IllegalArgumentException e) {
            report.error(pack.id(), packRelative, "$", "The file location cannot form a valid attachment identity: "
                    + e.getMessage() + ". The file was left unchanged");
            rejected.add(new AttachmentLoadResult.RejectedDefinition(pack.id(), packRelative,
                    "invalid identity derived from the file path"));
            return;
        }

        String text;
        try {
            text = Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            report.error(pack.id(), packRelative, "Failed to read the attachment definition: " + e.getMessage());
            rejected.add(new AttachmentLoadResult.RejectedDefinition(pack.id(), packRelative, "unreadable file"));
            return;
        }

        if (text.isBlank()) {
            report.info(pack.id(), packRelative, "Empty attachment definition placeholder; it is preserved as-is");
            return;
        }

        JsonElement rootElement;
        try {
            rootElement = JsoncReader.parse(text);
        } catch (JsoncReader.JsoncException e) {
            report.error(pack.id(), packRelative, e.describeLocation(), "Invalid JSON: " + e.getMessage());
            rejected.add(new AttachmentLoadResult.RejectedDefinition(pack.id(), packRelative,
                    "invalid JSON (" + e.describeLocation() + ")"));
            return;
        }

        if (!(rootElement instanceof JsonObject document)) {
            report.error(pack.id(), packRelative, "$", "Expected a JSON object at the document root");
            rejected.add(new AttachmentLoadResult.RejectedDefinition(pack.id(), packRelative,
                    "document root is not an object"));
            return;
        }

        // A definition may keep its tooltip block in a document of its own: 'tooltip': '<namespace>:<path>' is resolved
        // below 'tooltips/', exactly like a 'display' reference, so the retained document carries the array the tooltip
        // feature has always read and nothing downstream changes.
        TooltipDocumentLoader.resolveInto(pack, document, packRelative, report);

        AttachmentDefinition definition =
                new AttachmentDefinitionParser(pack.id(), packRelative, fileIdentity, report).parse(document);
        if (definition != null && definition.usesDisplayDocument()) {
            // The pack may name an attachment's resources the way a weapon does: 'display' points at
            // 'display/<path>.json', and that document names the model and the texture. Resolving it here is what lets the
            // customization screen find the model - and therefore the connector - of such an attachment.
            definition = resolveThroughDisplay(pack, definition, packRelative, report);
        }
        if (definition == null) {
            rejected.add(new AttachmentLoadResult.RejectedDefinition(pack.id(), packRelative,
                    "required properties are missing or invalid"));
            return;
        }

        definitions.add(new AttachmentLoadResult.LoadedAttachment(pack, definition));
        report.info(pack.id(), packRelative, "$", "Parsed attachment '" + definition.idString() + "' ("
                + definition.category().id() + ", " + definition.features().size() + " feature(s))");
    }

    /**
     * Resolves a definition's model and texture through the display document it names.
     *
     * <p>An explicit {@code attachment_model} / {@code attachment_texture} always wins, so a definition that mixes the two
     * styles keeps exactly what it wrote. When the document is missing or unreadable, the definition is returned unchanged and
     * the problem is reported once: the attachment still loads, it simply has no drawable model, and the screen now names that
     * reason instead of staying empty.</p>
     *
     * @param pack      the owning pack
     * @param definition the parsed definition
     * @param source    the definition's file, for diagnostics
     * @param report    the report to collect findings in
     * @return the definition with resolved resources, or the same definition when nothing could be resolved
     */
    private static AttachmentDefinition resolveThroughDisplay(ContentPack pack, AttachmentDefinition definition,
                                                              String source, ValidationReport report) {
        ResourceId display = definition.displayDocument();
        if (display == null) {
            return definition;
        }
        java.util.Optional<com.arg_studios.arg_weaponry.pack.ContentPackResources.Resolved> file =
                com.arg_studios.arg_weaponry.pack.ContentPackResources.find(pack, display, "display",
                        com.arg_studios.arg_weaponry.pack.ContentPackResources.JSON_SUFFIXES);
        if (file.isEmpty()) {
            report.warning(pack.id(), source, ".display", "The attachment '" + definition.idString()
                    + "' names the display document '" + display + "', which this pack does not provide; its model and"
                    + " texture fall back to the definition path");
            return definition;
        }
        String text = com.arg_studios.arg_weaponry.pack.ContentPackResources.readText(file.get()).orElse(null);
        if (text == null) {
            return definition;
        }
        try {
            var document = JsoncReader.parse(text).getAsJsonObject();
            ResourceId model = resourceOr(document, "model", definition.model());
            ResourceId texture = resourceOr(document, "texture", definition.texture());
            if (definition.source() != null && definition.source().has("attachment_model")) {
                model = definition.model();
            }
            if (definition.source() != null && definition.source().has("attachment_texture")) {
                texture = definition.texture();
            }
            // The display document's 'slot' is the attachment's own GUI icon, not its 3D texture. It lands in the definition's
            // existing 'icon' field (which 'attachment_icon' already writes), so the list can show the authored icon and fall back
            // to the category icon when the texture is missing. An explicit 'attachment_icon' still wins.
            ResourceId icon = definition.icon();
            if (icon == null) {
                icon = resourceOr(document, "slot", null);
            }
            return definition.withResources(model, texture, icon);
        } catch (com.arg_studios.arg_weaponry.json.JsoncReader.JsoncException | RuntimeException e) {
            report.warning(pack.id(), source, ".display", "The display document '" + display + "' of '"
                    + definition.idString() + "' could not be read: " + e.getMessage());
            return definition;
        }
    }

    private static ResourceId resourceOr(com.google.gson.JsonObject document, String property, ResourceId fallback) {
        var element = document.get(property);
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            return fallback;
        }
        ResourceId.Result parsed = ResourceId.tryParse(element.getAsString());
        return parsed.isValid() ? parsed.id() : fallback;
    }

    /**
     * Derives the attachment file identity: {@code <namespace>:attachments/<relative path without .json>}.
     *
     * @param namespace the resource namespace
     * @param root      the attachments directory of that namespace
     * @param file      the definition file
     * @return the identity
     * @throws IllegalArgumentException when the derived path is not a usable identifier
     */
    public static ResourceId identity(String namespace, Path root, Path file) {
        String relative = root.relativize(file).toString().replace('\\', '/');
        String extension = WeaponDefinitionDiscovery.JSON_EXTENSION;
        String withoutExtension = relative.endsWith(extension)
                ? relative.substring(0, relative.length() - extension.length())
                : relative;
        return new ResourceId(namespace, IDENTITY_PREFIX + withoutExtension);
    }
}
