package com.arg_studios.arg_weaponry.attachment.definition.feature;

import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.google.gson.JsonObject;

/**
 * Where one feature object came from, so its diagnostics can point at the exact position in the pack.
 *
 * @param packId       the content pack that supplied the definition
 * @param sourceName   the pack-relative path of the definition file
 * @param pointer      the JSON pointer of the feature object, for example {@code $.advanced_features[0]}
 * @param attachmentId the attachment id being parsed, or an empty string when the caller has none; used only to make
 *                     diagnostics name the attachment itself
 */
public record FeatureContext(String packId, String sourceName, String pointer, String attachmentId) {

    public FeatureContext {
        if (packId == null || sourceName == null || pointer == null) {
            throw new IllegalArgumentException("A feature context needs a pack, a source and a pointer");
        }
        attachmentId = attachmentId == null ? "" : attachmentId.trim();
    }

    /**
     * The context every caller written before {@code attachmentId} existed uses.
     *
     * @param packId     the content pack that supplied the definition
     * @param sourceName the pack-relative path of the definition file
     * @param pointer    the JSON pointer of the feature object
     */
    public FeatureContext(String packId, String sourceName, String pointer) {
        this(packId, sourceName, pointer, null);
    }

    /**
     * @param property a property of the feature object
     * @return the JSON pointer of that property, for diagnostics
     */
    public String at(String property) {
        return pointer + "." + property;
    }

    /**
     * A context for a nested object of this feature, so its findings point at the exact position inside the feature.
     *
     * @param property the property holding the nested object, for example {@code modifiers}
     * @return a context whose pointer is {@code <this pointer>.<property>}
     */
    public FeatureContext nested(String property) {
        return new FeatureContext(packId, sourceName, at(property), attachmentId);
    }

    /**
     * Reports a warning against this feature object.
     *
     * @param report  the report to write to
     * @param message the message
     * @param property the property the message is about
     */
    public void warn(ValidationReport report, String property, String message) {
        report.warning(packId, sourceName, at(property), message);
    }

    /**
     * Reports an error against this feature object.
     *
     * @param report   the report to write to
     * @param property the property the message is about
     * @param message  the message
     */
    public void error(ValidationReport report, String property, String message) {
        report.error(packId, sourceName, at(property), message);
    }
}

