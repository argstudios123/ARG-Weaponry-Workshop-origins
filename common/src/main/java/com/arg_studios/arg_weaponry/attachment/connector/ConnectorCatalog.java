package com.arg_studios.arg_weaponry.attachment.connector;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.pack.ContentPackResources;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.BedrockGeometryParser;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Resolves the model behind a definition and remembers it, on either side.
 *
 * <p>Both sides need connectors: the server has to know which slots a host really has before it accepts an install, and
 * the client needs the attachment's model to draw it. Parsing a Bedrock document is pure Java - no Minecraft type is
 * involved - so this catalog is shared instead of duplicated per side, and the parsed model it returns is the same
 * instance the renderer draws, which keeps one model in memory instead of two.</p>
 *
 * <h2>Why not the existing cache</h2>
 * <p>{@code WeaponModelCache} is the client renderer's cache: it lives in the client package and is only reachable where
 * a client renderer exists. A server validating an install must not depend on it. This catalog therefore owns the
 * documented resolve/parse/remember cycle (file size and modification time decide staleness, a missing file is
 * remembered so a broken pack costs one lookup instead of one per frame, {@link #clear()} forgets everything).</p>
 */
public final class ConnectorCatalog {

    /** Directory below a namespace that holds geometry documents. */
    public static final String MODEL_DIRECTORY = "models";

    private static final ConnectorCatalog INSTANCE = new ConnectorCatalog();

    private final Map<String, Entry> entries = new HashMap<>();
    private final Set<String> reported = new HashSet<>();

    private ConnectorCatalog() {
    }

    /** @return the shared catalog. */
    public static ConnectorCatalog instance() {
        return INSTANCE;
    }

    /**
     * Returns the parsed model, parsing it on first use.
     *
     * @param pack the owning content pack, may be {@code null}
     * @param id   the geometry resource, may be {@code null}
     * @return the model, or {@code null} when it is missing or cannot be parsed
     */
    public synchronized WeaponModel model(ContentPack pack, ResourceId id) {
        if (pack == null || id == null) {
            return null;
        }
        String key = pack.id() + "|" + id.asString();
        Entry entry = entries.get(key);
        if (entry != null) {
            if (entry.resource() == null) {
                return null;
            }
            if (entry.resource().isUnchanged()) {
                return entry.model();
            }
        }

        Optional<ContentPackResources.Resolved> resolved =
                ContentPackResources.find(pack, id, MODEL_DIRECTORY, ContentPackResources.JSON_SUFFIXES);
        if (resolved.isEmpty()) {
            entries.put(key, new Entry(null, null));
            warnOnce(key, "The attachment model '" + id + "' of pack '" + pack.id() + "' was not found; tried "
                    + ContentPackResources.describeCandidates(id, MODEL_DIRECTORY,
                    ContentPackResources.JSON_SUFFIXES));
            return null;
        }

        WeaponModel model = parse(pack, resolved.get(), key);
        entries.put(key, new Entry(resolved.get(), model));
        return model;
    }

    /**
     * @param pack    the owning content pack
     * @param modelId the geometry resource
     * @return every slot name the model offers; empty when the model cannot be resolved
     */
    public List<String> slots(ContentPack pack, ResourceId modelId) {
        return ConnectorResolver.slotNames(model(pack, modelId));
    }

    /**
     * @param pack    the owning content pack
     * @param modelId the geometry resource
     * @param slot    a slot name
     * @return the connector, or {@code null} when the model has no such slot
     */
    public AttachmentConnector connector(ContentPack pack, ResourceId modelId, String slot) {
        return ConnectorResolver.find(model(pack, modelId), slot);
    }

    /**
     * @param pack    the owning content pack
     * @param modelId the geometry resource
     * @return every connector of the model, in hierarchy order
     */
    public List<AttachmentConnector> connectors(ContentPack pack, ResourceId modelId) {
        return ConnectorResolver.connectors(model(pack, modelId));
    }

    private WeaponModel parse(ContentPack pack, ContentPackResources.Resolved resource, String key) {
        Optional<String> text = ContentPackResources.readText(resource);
        if (text.isEmpty()) {
            warnOnce(key, "The attachment model '" + resource.relativePath() + "' could not be read");
            return null;
        }
        ValidationReport report = new ValidationReport();
        JsonElement root;
        try {
            root = JsoncReader.parse(text.get());
        } catch (JsoncReader.JsoncException e) {
            report.error(pack.id(), resource.relativePath(), e.describeLocation(),
                    "Invalid JSON in the attachment model: " + e.getMessage());
            report.logAll();
            return null;
        }
        if (!(root instanceof JsonObject document)) {
            report.error(pack.id(), resource.relativePath(), "$",
                    "Expected a JSON object at the root of the attachment model");
            report.logAll();
            return null;
        }
        WeaponModel model = BedrockGeometryParser.parse(pack.id(), resource.id(), resource.relativePath(), document,
                report);
        if (report.hasErrors()) {
            report.logAll();
        }
        return model;
    }

    private void warnOnce(String key, String message) {
        if (reported.add(key)) {
            Constants.LOG.warn("[ARG] {}", message);
        }
    }

    /** Drops every parsed model and every remembered failure; called on a content or resource reload. */
    public synchronized void clear() {
        entries.clear();
        reported.clear();
    }

    /** @return how many models are remembered, including remembered failures. */
    public synchronized int size() {
        return entries.size();
    }

    /**
     * @param resource the file the entry came from, or {@code null} for a remembered miss
     * @param model    the parsed model, or {@code null} when parsing failed
     */
    private record Entry(ContentPackResources.Resolved resource, WeaponModel model) {
    }
}
