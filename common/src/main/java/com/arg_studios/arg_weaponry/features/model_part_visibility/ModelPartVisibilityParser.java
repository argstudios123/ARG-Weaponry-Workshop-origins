package com.arg_studios.arg_weaponry.features.model_part_visibility;

import com.arg_studios.arg_weaponry.attachment.definition.feature.FeatureContext;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsonValues;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads one {@code model_part_visibility} entry.
 *
 * <p>The entry is read from the {@code advanced_features} array of an attachment, an ammunition definition or a weapon,
 * which is the same array the other advanced features use. Content files are JSONC - comments are stripped by
 * {@code JsoncReader} before any parser sees a tree - so nothing here parses text: every reader works on the
 * {@link JsonObject} the content pipeline already produced.</p>
 *
 * <h2>Failure policy</h2>
 * <p>A rule that cannot be interpreted - no {@code part_name}, a non-boolean {@code visible}, a {@code when} value that is
 * not a boolean, or an unknown condition key - is reported once and skipped; the remaining rules still apply and the item
 * still renders. An {@code advanced_features} entry that declares no {@code model_parts} array is reported and dropped
 * entirely. Nothing throws, and no rule is ever guessed: an unusable rule simply does not exist.</p>
 *
 * <h2>Weapons</h2>
 * <p>A gun is never part of another gun's attachment stack, so {@code is_attached_to_the_weapon} has no meaning on a
 * weapon's own model. {@link #parseForGun(JsonObject, FeatureContext, ValidationReport)} drops those rules with a single
 * warning per definition, and keeps every rule that applies unconditionally.</p>
 *
 * <h2>One parse per content generation</h2>
 * <p>The parser is pure and runs once per definition, at content load - or once per item through
 * {@link ModelPartVisibilityResolver}, which remembers the compiled result. No renderer ever calls it per frame.</p>
 */
public final class ModelPartVisibilityParser {

    /** The property an item's {@code advanced_features} array lives under. */
    public static final String ADVANCED_FEATURES = "advanced_features";

    private static final String PART_NAME = "part_name";
    private static final String VISIBLE = "visible";
    private static final String WHEN = "when";

    private ModelPartVisibilityParser() {
    }

    /**
     * Reads one attachment's or one ammunition definition's feature object. Every usable rule is kept, including the
     * conditional ones, because both items can be drawn on their own and inside a gun.
     *
     * @param json    the authored feature object
     * @param context where it came from, for diagnostics
     * @param report  the report to collect findings in
     * @return the feature, or {@code null} when the object declares no usable rule list
     */
    public static ModelPartVisibilityFeature parse(JsonObject json, FeatureContext context, ValidationReport report) {
        return read(json, context, report, false);
    }

    /**
     * Reads one weapon's feature object. A rule conditioned on {@code is_attached_to_the_weapon} is reported once for the
     * whole definition and dropped; a rule without that condition applies to the weapon's own model.
     *
     * @param json    the authored feature object
     * @param context where it came from, for diagnostics
     * @param report  the report to collect findings in
     * @return the feature with the rules a weapon can evaluate, or {@code null} when the object is unusable
     */
    public static ModelPartVisibilityFeature parseForGun(JsonObject json, FeatureContext context,
                                                         ValidationReport report) {
        return read(json, context, report, true);
    }

    /**
     * Finds and reads the feature inside a definition document's {@code advanced_features} array.
     *
     * @param document   the definition document, may be {@code null}
     * @param packId     the content pack, for diagnostics
     * @param sourceName the definition file, for diagnostics
     * @param report     the report to collect findings in
     * @return the feature, or {@code null} when the document does not declare one
     */
    public static ModelPartVisibilityFeature fromDocument(JsonObject document, String packId, String sourceName,
                                                          ValidationReport report) {
        return find(document, packId, sourceName, report, false);
    }

    /**
     * Finds and reads a <em>weapon's</em> feature: {@code is_attached_to_the_weapon} rules are dropped with one warning.
     *
     * @param document   the weapon document, may be {@code null}
     * @param packId     the content pack, for diagnostics
     * @param sourceName the definition file, for diagnostics
     * @param report     the report to collect findings in
     * @return the feature a weapon can evaluate, or {@code null} when the document does not declare one
     */
    public static ModelPartVisibilityFeature gunFromDocument(JsonObject document, String packId, String sourceName,
                                                             ValidationReport report) {
        return find(document, packId, sourceName, report, true);
    }

    private static ModelPartVisibilityFeature find(JsonObject document, String packId, String sourceName,
                                                   ValidationReport report, boolean gun) {
        if (document == null) {
            return null;
        }
        JsonElement features = document.get(ADVANCED_FEATURES);
        if (features == null || features.isJsonNull()) {
            return null;
        }
        if (!features.isJsonArray()) {
            report.warning(packId, sourceName, "$." + ADVANCED_FEATURES, "Expected an array but found "
                    + JsonValues.describeType(features) + "; no advanced feature is read");
            return null;
        }
        JsonArray array = features.getAsJsonArray();
        ModelPartVisibilityFeature found = null;
        for (int index = 0; index < array.size(); index++) {
            JsonElement entry = array.get(index);
            // A non-object entry is reported by the readers that own the array; this reader only owns its own type.
            if (!entry.isJsonObject()) {
                continue;
            }
            JsonObject json = entry.getAsJsonObject();
            String type = JsonValues.isString(json.get("feature_type"))
                    ? json.get("feature_type").getAsString().trim() : "";
            if (!ModelPartVisibilityFeature.TYPE.equalsIgnoreCase(type)) {
                continue;
            }
            FeatureContext context = new FeatureContext(packId, sourceName,
                    "$." + ADVANCED_FEATURES + "[" + index + "]");
            if (found != null) {
                context.warn(report, "feature_type", "A second '" + ModelPartVisibilityFeature.TYPE + "' entry is"
                        + " ignored; the first one is authoritative");
                continue;
            }
            found = gun ? parseForGun(json, context, report) : parse(json, context, report);
        }
        return found;
    }

    private static ModelPartVisibilityFeature read(JsonObject json, FeatureContext context, ValidationReport report,
                                                   boolean gun) {
        if (json == null) {
            return null;
        }
        for (String key : json.keySet()) {
            if (!ModelPartVisibilityFeature.KEYS.contains(key)) {
                context.warn(report, key, "The '" + ModelPartVisibilityFeature.TYPE + "' feature does not know the"
                        + " property '" + key + "' and ignores it");
            }
        }

        JsonElement parts = json.get(ModelPartVisibilityFeature.MODEL_PARTS);
        if (parts == null || parts.isJsonNull()) {
            context.warn(report, ModelPartVisibilityFeature.MODEL_PARTS, "The feature declares no '"
                    + ModelPartVisibilityFeature.MODEL_PARTS + "' array and changes nothing");
            return null;
        }
        if (!parts.isJsonArray()) {
            context.warn(report, ModelPartVisibilityFeature.MODEL_PARTS, "Expected an array but found "
                    + JsonValues.describeType(parts) + "; the feature changes nothing");
            return null;
        }

        JsonArray declared = parts.getAsJsonArray();
        List<ModelPartVisibilityFeature.ModelPartRule> rules = new ArrayList<>(declared.size());
        List<String> refusedForWeapon = new ArrayList<>();
        for (int index = 0; index < declared.size(); index++) {
            String pointer = ModelPartVisibilityFeature.MODEL_PARTS + "[" + index + "]";
            JsonElement element = declared.get(index);
            if (!element.isJsonObject()) {
                context.warn(report, pointer, "Expected an object but found " + JsonValues.describeType(element)
                        + "; the entry is ignored");
                continue;
            }
            ModelPartVisibilityFeature.ModelPartRule rule = readRule(element.getAsJsonObject(), pointer, context,
                    report);
            if (rule == null) {
                continue;
            }
            if (gun && rule.testsAttachmentState()) {
                // A gun is never drawn as part of another gun's attachment stack, so the condition can never be
                // meaningful here. One warning for the whole definition, then the rule is dropped.
                refusedForWeapon.add(rule.partName());
                continue;
            }
            rules.add(rule);
        }
        if (!refusedForWeapon.isEmpty()) {
            context.warn(report, ModelPartVisibilityFeature.MODEL_PARTS, "A weapon is never drawn as part of"
                    + " another weapon's attachment stack, so '"
                    + ModelPartVisibilityFeature.ModelPartRule.IS_ATTACHED_TO_THE_WEAPON
                    + "' is not meaningful on a gun's own model. The rule(s) for " + refusedForWeapon
                    + " are ignored; rules without that condition still apply");
        }
        return new ModelPartVisibilityFeature(rules, json.deepCopy());
    }

    /**
     * Reads one {@code model_parts} entry.
     *
     * @param entry   the authored entry
     * @param pointer the entry's pointer, for diagnostics
     * @param context where the feature came from
     * @param report  the report to collect findings in
     * @return the rule, or {@code null} when any of its fields is missing or unusable
     */
    private static ModelPartVisibilityFeature.ModelPartRule readRule(JsonObject entry, String pointer,
                                                                     FeatureContext context, ValidationReport report) {
        JsonElement nameElement = entry.get(PART_NAME);
        String partName = JsonValues.isString(nameElement) ? nameElement.getAsString().trim() : "";
        if (partName.isEmpty()) {
            context.warn(report, pointer + "." + PART_NAME, "Every model part needs a non-empty 'part_name' naming"
                    + " a bone of this item's own model but found " + JsonValues.describeType(nameElement)
                    + "; the entry is ignored");
            return null;
        }

        JsonElement visibleElement = entry.get(VISIBLE);
        if (!JsonValues.isBoolean(visibleElement)) {
            context.warn(report, pointer + "." + VISIBLE, "The 'visible' of part '" + partName + "' must be true or"
                    + " false but found " + JsonValues.describeType(visibleElement) + "; the entry is ignored");
            return null;
        }

        Map<String, Boolean> conditions = new LinkedHashMap<>();
        JsonElement whenElement = entry.get(WHEN);
        if (whenElement != null && !whenElement.isJsonNull()) {
            if (!whenElement.isJsonObject()) {
                context.warn(report, pointer + "." + WHEN, "The 'when' of part '" + partName + "' must be an object"
                        + " but found " + JsonValues.describeType(whenElement) + "; the entry is ignored");
                return null;
            }
            for (Map.Entry<String, JsonElement> condition : whenElement.getAsJsonObject().entrySet()) {
                String key = condition.getKey();
                if (!ModelPartVisibilityFeature.ModelPartRule.SUPPORTED_CONDITIONS.contains(key)) {
                    context.warn(report, pointer + "." + WHEN + "." + key, "The condition '" + key + "' of part '"
                            + partName + "' is not known to this build; the entry is ignored. Supported conditions"
                            + " are " + ModelPartVisibilityFeature.ModelPartRule.SUPPORTED_CONDITIONS);
                    return null;
                }
                if (!JsonValues.isBoolean(condition.getValue())) {
                    context.warn(report, pointer + "." + WHEN + "." + key, "The condition '" + key + "' of part '"
                            + partName + "' must be true or false but found "
                            + JsonValues.describeType(condition.getValue()) + "; the entry is ignored");
                    return null;
                }
                conditions.put(key, condition.getValue().getAsBoolean());
            }
        }
        // A missing or empty 'when' object means "always": the rule applies in every render state.
        return new ModelPartVisibilityFeature.ModelPartRule(partName, visibleElement.getAsBoolean(), conditions);
    }
}
