package com.arg_studios.arg_weaponry.attachment.definition.feature;

import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.google.gson.JsonObject;

/**
 * Parses one {@code feature_type} into its typed feature value.
 *
 * <p>Registered in {@link AttachmentFeatures}. An implementation owns the whole contract of its feature: which
 * properties it accepts, which are required, how invalid values are reported, and what the resulting value means.</p>
 */
@FunctionalInterface
public interface AttachmentFeatureParser {

    /**
     * @param json    the authored feature object, never {@code null}
     * @param context where the object came from, for diagnostics
     * @param report  the report to collect findings in
     * @return the parsed feature, or {@code null} when the object cannot be interpreted (the caller skips it)
     */
    AttachmentFeature parse(JsonObject json, FeatureContext context, ValidationReport report);
}
