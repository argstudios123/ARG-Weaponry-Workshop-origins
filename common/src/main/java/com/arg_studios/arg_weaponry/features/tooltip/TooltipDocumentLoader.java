package com.arg_studios.arg_weaponry.features.tooltip;

import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsonValues;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.pack.ContentPackResources;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Optional;

/**
 * Reads the tooltip block of a weapon or attachment definition from the separate tooltip document it names.
 *
 * <p>A definition writes the block inline, as it always could, or points at a document of its own:</p>
 * <pre>
 * "tooltip": "arg_pack:attachments/skeleton_grip_tooltip"  ->  &lt;pack&gt;/tooltips/attachments/skeleton_grip_tooltip.json
 * </pre>
 *
 * <p>The reference is resolved exactly like a {@code display} reference: the identifier's namespace must be one the pack
 * provides and the path is relative to one directory below {@code assets/&lt;namespace&gt;} - here {@code tooltips/} - so
 * subfolders work and any two definitions may share one document. The document itself carries the block under the same
 * {@code tooltip} key the inline form uses, next to an informational {@code name}:</p>
 * <pre>
 * { "name": "skeleton_grip_tooltip", "tooltip": [ ... ] }
 * </pre>
 *
 * <p>{@link #resolveInto} swaps the reference for the block that was read, which means everything downstream - {@link
 * GunTooltip}, {@link AttachmentTooltip} and the plans built from them - keeps reading exactly the value an inline block
 * would have produced. Nothing here draws, measures or orders a row.</p>
 *
 * <p>An inline array (or the older object form) is never touched, a definition without a {@code tooltip} key keeps the
 * vanilla tooltip, and a reference that names nothing usable produces one warning naming the file that was tried and the
 * definition that wrote the reference; the item then keeps the vanilla tooltip instead of failing to load.</p>
 */
public final class TooltipDocumentLoader {

    /** Directory below {@code assets/<namespace>} that holds the separate tooltip documents. */
    public static final String DIRECTORY = "tooltips";

    /** The informational title of a tooltip document; it is read by authors, never resolved. */
    public static final String NAME = "name";

    private TooltipDocumentLoader() {
    }

    /**
     * Replaces a {@code "tooltip"} reference with the block the document it names carries, in place.
     *
     * <p>Only a string value is resolved: an inline array, the older object form and an absent key are left exactly as
     * they are, so a definition that never used a tooltip document behaves identically. When the reference cannot be
     * resolved it is left as written - the parsers treat a value they do not understand as "no block", which is the
     * vanilla tooltip - and the reason is reported once.</p>
     *
     * @param pack     the pack that owns the definition, may be {@code null}
     * @param document the definition document, may be {@code null}
     * @param source   the pack-relative path of the definition, used in the warning
     * @param report   the report to collect the warning in
     * @return whether a document was loaded and the reference replaced
     */
    public static boolean resolveInto(ContentPack pack, JsonObject document, String source, ValidationReport report) {
        if (pack == null || document == null) {
            return false;
        }
        JsonElement declared = document.get(GunTooltip.PROPERTY);
        if (!JsonValues.isString(declared)) {
            return false;
        }
        Optional<JsonElement> loaded = load(pack, declared.getAsString(), source, report);
        if (loaded.isEmpty()) {
            return false;
        }
        document.add(GunTooltip.PROPERTY, loaded.get());
        return true;
    }

    /**
     * Reads the tooltip block a reference names.
     *
     * @param pack      the pack to resolve inside, may be {@code null}
     * @param reference the authored value, e.g. {@code arg_pack:attachments/skeleton_grip_tooltip}
     * @param source    the pack-relative path of the definition that wrote the reference, used in the warning
     * @param report    the report to collect a warning in, may be {@code null} to stay silent
     * @return the authored block - the array, or the older object form - or empty when it cannot be resolved
     */
    public static Optional<JsonElement> load(ContentPack pack, String reference, String source,
                                             ValidationReport report) {
        if (pack == null || reference == null || reference.isBlank()) {
            return Optional.empty();
        }
        ResourceId.Result parsed = ResourceId.tryParse(reference.trim());
        if (!parsed.isValid()) {
            warn(report, pack, source, "The tooltip reference '" + reference.trim()
                    + "' is not a valid resource identifier (" + parsed.error()
                    + "); the item keeps the vanilla tooltip");
            return Optional.empty();
        }

        ResourceId id = parsed.id();
        Optional<ContentPackResources.Resolved> resolved =
                ContentPackResources.find(pack, id, DIRECTORY, ContentPackResources.JSON_SUFFIXES);
        if (resolved.isEmpty()) {
            warn(report, pack, source, "The tooltip reference '" + id + "' names no tooltip document of this pack; "
                    + "tried " + ContentPackResources.describeCandidates(id, DIRECTORY,
                    ContentPackResources.JSON_SUFFIXES) + ". The item keeps the vanilla tooltip");
            return Optional.empty();
        }

        ContentPackResources.Resolved resource = resolved.get();
        Optional<String> text = ContentPackResources.readText(resource);
        if (text.isEmpty()) {
            warn(report, pack, source, "The tooltip document '" + resource.relativePath() + "' named by '" + id
                    + "' could not be read; the item keeps the vanilla tooltip");
            return Optional.empty();
        }

        JsonElement root;
        try {
            root = JsoncReader.parse(text.get());
        } catch (JsoncReader.JsoncException e) {
            warn(report, pack, source, "The tooltip document '" + resource.relativePath() + "' named by '" + id
                    + "' is not valid JSON (" + e.describe() + "); the item keeps the vanilla tooltip");
            return Optional.empty();
        }

        if (!(root instanceof JsonObject document)) {
            warn(report, pack, source, "Expected a JSON object at the root of the tooltip document '"
                    + resource.relativePath() + "' but found " + JsonValues.describeType(root)
                    + "; the item keeps the vanilla tooltip");
            return Optional.empty();
        }

        JsonElement block = document.get(GunTooltip.PROPERTY);
        if (block == null || block.isJsonNull() || !(block.isJsonArray() || block.isJsonObject())) {
            warn(report, pack, source, "The tooltip document '" + resource.relativePath() + "' declares no '"
                    + GunTooltip.PROPERTY + "' block; the item keeps the vanilla tooltip");
            return Optional.empty();
        }
        return Optional.of(block);
    }

    /**
     * Reports one resolution problem, naming the definition that referenced the file (as the diagnostic's source) and the
     * file itself (in the message).
     *
     * @param report  the report to collect the warning in, may be {@code null} to stay silent
     * @param pack    the owning pack
     * @param source  the pack-relative path of the definition
     * @param message the explanation, which names the tooltip document that was tried
     */
    private static void warn(ValidationReport report, ContentPack pack, String source, String message) {
        if (report == null) {
            return;
        }
        report.warning(pack.id(), source == null ? "a definition" : source, "$." + GunTooltip.PROPERTY, message);
    }
}
