package com.arg_studios.arg_weaponry.features.model_part_visibility;

import com.arg_studios.arg_weaponry.attachment.category.AttachmentCategory;
import com.arg_studios.arg_weaponry.attachment.definition.feature.FeatureContext;
import com.arg_studios.arg_weaponry.attachment.group.AttachmentGroups;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.client.animation.IdleAnimationSelector;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.features.conditions.WhenConditions;
import com.arg_studios.arg_weaponry.json.JsonValues;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Reads one {@code model_part_visibility} entry.
 *
 * <p>The entry is read from the {@code advanced_features} array of an attachment, an ammunition definition or a weapon.
 * Content files are JSONC - comments are stripped by {@code JsoncReader} before any parser sees a tree - so nothing here
 * parses text: every reader works on the {@link JsonObject} the content pipeline already produced.</p>
 *
 * <h2>One unified snake_case schema</h2>
 * <p>A rule is {@code part_name} + {@code visible} + optional {@code when}. {@code when} is either a shorthand string
 * ({@code "ammo_count == 0"}) or an object whose keys are an implicit AND. The accepted keys are the combinators
 * {@code all}, {@code any}, {@code not}; the attachment checks {@code is_attached_to_the_weapon},
 * {@code has_attachment} / {@code missing_attachment}, {@code has_attachment_group} / {@code missing_attachment_group},
 * {@code has_attachment_in_slot} / {@code missing_attachment_in_slot}, {@code has_attachment_in_category} /
 * {@code missing_attachment_in_category}, {@code has_attachment_at_path} / {@code missing_attachment_at_path}; and the
 * live gun checks {@code in_hands}, {@code fire_mode} / {@code not_fire_mode}, {@code ammo_count},
 * {@code is_reloading}, {@code is_empty_reload}, {@code is_aiming}. The shipped spellings
 * {@code supports_attachment}, {@code does_not_support_attachment}, {@code does_not_supports_attachment},
 * {@code supports_attachment_tag_groups}, {@code does_not_support_attachment_tag_groups} and
 * {@code does_not_supports_attachment_tag_groups} are accepted as aliases of the corresponding attachment checks.</p>
 *
 * <p>The {@code random} keyword is read in every position the condition language offers: the boolean key
 * {@code {"random": true}}, the string {@code "random"} (alone or joined with {@code &&}), an item of a {@code when}
 * array or of an {@code all}/{@code any} array, and inside {@code not}. It is a marker and never restricts a rule; it
 * only marks the rule as a random candidate (see {@link ModelPartVisibilityResolver}).</p>
 *
 * <h2>Failure policy</h2>
 * <p>A rule that cannot be interpreted - no {@code part_name}, a non-boolean {@code visible}, an unknown rule or
 * condition key, a value of the wrong type, or an ammunition expression outside the documented grammar - is reported
 * once against the exact pack file and skipped; the remaining rules still apply and the item still renders. An
 * {@code advanced_features} entry that declares no {@code model_parts} array is reported and dropped entirely. Nothing
 * throws, and no rule is ever guessed: an unusable rule simply does not exist.</p>
 *
 * <h2>Weapons</h2>
 * <p>A gun is never part of another gun's attachment stack, so a rule that reads {@code is_attached_to_the_weapon} is
 * dropped with one warning per definition. Every other condition reads the gun's own fitted attachments, categories,
 * slots, paths, ammunition count, fire mode, held context, reload and aiming state.</p>
 *
 * <h2>One parse per content generation</h2>
 * <p>The parser is pure and runs once per definition, at content load - or once per item through
 * {@link ModelPartVisibilityResolver}, which remembers the compiled result. No renderer ever calls it per frame.</p>
 */
public final class ModelPartVisibilityParser {

    /** The property an item's {@code advanced_features} array lives under. */
    public static final String ADVANCED_FEATURES = "advanced_features";

    /** Every property a rule object accepts. */
    private static final Set<String> RULE_KEYS = Set.of(ModelPartVisibilityFeature.ModelPartRule.PART_NAME,
            ModelPartVisibilityFeature.ModelPartRule.VISIBLE, ModelPartVisibilityFeature.ModelPartRule.WHEN);

    private ModelPartVisibilityParser() {
    }

    /**
     * Reads one attachment's or one ammunition definition's feature object. Every usable rule is kept because both
     * items can be drawn on their own and inside a gun.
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
     * Reads one weapon's feature object. A rule that reads {@code is_attached_to_the_weapon} is reported once for the
     * whole definition and dropped; every other rule applies to the weapon's own model.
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
                // A gun is never drawn as part of another gun's attachment stack, so that one condition can never be
                // meaningful here. One warning for the whole definition, then the rule is dropped. Every other
                // condition is meaningful on a gun - it reads what is fitted to it and its live state - so it is kept.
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
                    + " are ignored; rules that ask about the gun's attachments, their groups or its live state"
                    + " still apply");
        }
        return new ModelPartVisibilityFeature(rules, json.deepCopy());
    }

    private static ModelPartVisibilityFeature.ModelPartRule readRule(JsonObject entry, String pointer,
                                                                     FeatureContext context, ValidationReport report) {
        for (String key : entry.keySet()) {
            if (!RULE_KEYS.contains(key)) {
                context.warn(report, pointer + "." + key, "The rule declares the unknown property '" + key
                        + "' and is ignored. Accepted rule properties are " + RULE_KEYS);
                return null;
            }
        }

        JsonElement nameElement = entry.get(ModelPartVisibilityFeature.ModelPartRule.PART_NAME);
        String partName = JsonValues.isString(nameElement) ? nameElement.getAsString().trim() : "";
        if (partName.isEmpty()) {
            context.warn(report, pointer + "." + ModelPartVisibilityFeature.ModelPartRule.PART_NAME,
                    "Every model part needs a non-empty '"
                            + ModelPartVisibilityFeature.ModelPartRule.PART_NAME
                            + "' naming a bone of this item's own model but found "
                            + JsonValues.describeType(nameElement) + "; the entry is ignored");
            return null;
        }

        boolean visible = true;
        JsonElement visibleElement = entry.get(ModelPartVisibilityFeature.ModelPartRule.VISIBLE);
        if (visibleElement != null && !visibleElement.isJsonNull()) {
            if (!JsonValues.isBoolean(visibleElement)) {
                context.warn(report, pointer + "." + ModelPartVisibilityFeature.ModelPartRule.VISIBLE,
                        "The 'visible' of part '" + partName + "' must be true or false but found "
                                + JsonValues.describeType(visibleElement) + "; the entry is ignored");
                return null;
            }
            visible = visibleElement.getAsBoolean();
        }

        JsonElement whenElement = entry.get(ModelPartVisibilityFeature.ModelPartRule.WHEN);
        PartCondition when;
        if (whenElement == null || whenElement.isJsonNull()) {
            when = PartConditions.always();
        } else {
            when = readWhen(whenElement, pointer + "." + ModelPartVisibilityFeature.ModelPartRule.WHEN,
                    partName, context, report);
            if (when == null) {
                return null;
            }
        }
        return new ModelPartVisibilityFeature.ModelPartRule(partName, visible, when);
    }

    /**
     * Reads the unified {@code when} value of one rule.
     *
     * <p>A string is an ammunition comparison shorthand or the {@code random} keyword (or several of them joined with
     * {@code &&}); an array is an implicit {@code all} - every item must hold; an object is a conjunction of its keys
     * (an implicit AND). An empty object or {@code "*"} restricts nothing. Any malformed key is reported against the
     * exact JSON pointer and refuses the whole rule, so a partially interpreted condition can never accidentally change
     * visibility.</p>
     *
     * @param element the authored {@code when} value
     * @param location the JSON pointer of this condition, for diagnostics
     * @param partName the rule's part name, for diagnostics
     * @param context  where the feature came from
     * @param report   the report to collect findings in
     * @return the compiled condition, or {@code null} when the rule must be skipped
     */
    private static PartCondition readWhen(JsonElement element, String location, String partName,
                                          FeatureContext context, ValidationReport report) {
        if (element == null || element.isJsonNull()) {
            return PartConditions.always();
        }
        if (JsonValues.isString(element)) {
            return readWhenText(element.getAsString(), location, partName, context, report);
        }
        if (element.isJsonArray()) {
            return readAll(element.getAsJsonArray(), location, partName, context, report);
        }
        if (!element.isJsonObject()) {
            context.warn(report, location, "The condition of part '" + partName + "' must be a string such as"
                    + " 'ammo_count == 0' or an object of conditions but found " + JsonValues.describeType(element)
                    + "; the entry is ignored");
            return null;
        }
        JsonObject object = element.getAsJsonObject();
        if (object.isEmpty()) {
            return PartConditions.always();
        }
        List<PartCondition> children = new ArrayList<>();
        for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
            String key = entry.getKey();
            PartCondition child = readConditionEntry(key, entry.getValue(), location + "." + key, partName, context,
                    report);
            if (child == null) {
                return null;
            }
            children.add(child);
        }
        return PartConditions.allOf(children);
    }

    /**
     * Reads one {@code when} string: the {@code random} keyword, an {@code ammo_count} comparison, or several of them
     * joined with {@code &&}.
     *
     * @param text     the authored string
     * @param location the JSON pointer of this condition, for diagnostics
     * @param partName the rule's part name, for diagnostics
     * @param context  where the feature came from
     * @param report   the report to collect findings in
     * @return the compiled condition, or {@code null} when the rule must be skipped
     */
    private static PartCondition readWhenText(String text, String location, String partName, FeatureContext context,
                                              ValidationReport report) {
        String trimmed = text == null ? "" : text.trim();
        if (trimmed.isEmpty() || "*".equals(trimmed)) {
            return PartConditions.always();
        }
        List<PartCondition> children = new ArrayList<>(2);
        for (String part : WhenConditions.parts(trimmed)) {
            if (WhenConditions.isRandomToken(part)) {
                children.add(PartConditions.random());
                continue;
            }
            IdleAnimationSelector.AmmoCondition compiled = PartConditions.compileAmmoExpression(part);
            if (compiled == null) {
                context.warn(report, location, "The condition of part '" + partName + "' is '" + text
                        + "', which the 'ammo_count <op> <number>' grammar cannot evaluate; the entry is ignored");
                return null;
            }
            children.add(PartConditions.ammoCount(compiled));
        }
        return PartConditions.allOf(children);
    }

    /**
     * Reads an array of conditions as an implicit {@code all}: every item must hold.
     *
     * @param array    the authored array
     * @param location the JSON pointer of this array, for diagnostics
     * @param partName the rule's part name, for diagnostics
     * @param context  where the feature came from
     * @param report   the report to collect findings in
     * @return the compiled conjunction, or {@code null} when any item is unusable
     */
    private static PartCondition readAll(JsonArray array, String location, String partName, FeatureContext context,
                                         ValidationReport report) {
        List<PartCondition> children = new ArrayList<>(array.size());
        for (int index = 0; index < array.size(); index++) {
            PartCondition child = readWhen(array.get(index), location + "[" + index + "]", partName, context, report);
            if (child == null) {
                return null;
            }
            children.add(child);
        }
        return PartConditions.allOf(children);
    }

    private static PartCondition readConditionEntry(String key, JsonElement value, String location, String partName,
                                                    FeatureContext context, ValidationReport report) {
        switch (key) {
            case ModelPartVisibilityFeature.ModelPartRule.ALL,
                 ModelPartVisibilityFeature.ModelPartRule.ANY -> {
                if (value == null || !value.isJsonArray()) {
                    context.warn(report, location, "The condition '" + key + "' of part '" + partName + "' must be"
                            + " an array of conditions but found " + JsonValues.describeType(value)
                            + "; the entry is ignored");
                    return null;
                }
                List<PartCondition> children = new ArrayList<>();
                JsonArray array = value.getAsJsonArray();
                for (int index = 0; index < array.size(); index++) {
                    PartCondition child = readWhen(array.get(index), location + "[" + index + "]", partName,
                            context, report);
                    if (child == null) {
                        return null;
                    }
                    children.add(child);
                }
                return key.equals(ModelPartVisibilityFeature.ModelPartRule.ALL) ? PartConditions.allOf(children)
                        : PartConditions.anyOf(children);
            }
            case ModelPartVisibilityFeature.ModelPartRule.NOT -> {
                if (value == null || (!JsonValues.isString(value) && !value.isJsonObject())) {
                    context.warn(report, location, "The condition 'not' of part '" + partName + "' must be a string"
                            + " or an object but found " + JsonValues.describeType(value) + "; the entry is ignored");
                    return null;
                }
                PartCondition child = readWhen(value, location, partName, context, report);
                return child == null ? null : PartConditions.not(child);
            }
            case ModelPartVisibilityFeature.ModelPartRule.RANDOM -> {
                Boolean expected = requireBoolean(value, location, key, partName, context, report);
                if (expected == null) {
                    return null;
                }
                // The marker never restricts: 'true' marks the rule as a random candidate, 'false' leaves an
                // ordinary unconditional condition behind.
                return expected ? PartConditions.random() : PartConditions.always();
            }
            case ModelPartVisibilityFeature.ModelPartRule.IS_ATTACHED_TO_THE_WEAPON -> {
                Boolean expected = requireBoolean(value, location, key, partName, context, report);
                return expected == null ? null : PartConditions.attachedToWeapon(expected);
            }
            case ModelPartVisibilityFeature.ModelPartRule.IN_HANDS -> {
                Boolean expected = requireBoolean(value, location, key, partName, context, report);
                return expected == null ? null : PartConditions.inHands(expected);
            }
            case ModelPartVisibilityFeature.ModelPartRule.IS_RELOADING -> {
                Boolean expected = requireBoolean(value, location, key, partName, context, report);
                return expected == null ? null : PartConditions.reloading(expected);
            }
            case ModelPartVisibilityFeature.ModelPartRule.IS_EMPTY_RELOAD -> {
                Boolean expected = requireBoolean(value, location, key, partName, context, report);
                return expected == null ? null : PartConditions.emptyReload(expected);
            }
            case ModelPartVisibilityFeature.ModelPartRule.IS_AIMING -> {
                Boolean expected = requireBoolean(value, location, key, partName, context, report);
                return expected == null ? null : PartConditions.aiming(expected);
            }
            case ModelPartVisibilityFeature.ModelPartRule.HAS_ATTACHMENT,
                 ModelPartVisibilityFeature.ModelPartRule.MISSING_ATTACHMENT,
                 ModelPartVisibilityFeature.ModelPartRule.SUPPORTS_ATTACHMENT,
                 ModelPartVisibilityFeature.ModelPartRule.DOES_NOT_SUPPORT_ATTACHMENT,
                 ModelPartVisibilityFeature.ModelPartRule.DOES_NOT_SUPPORTS_ATTACHMENT,
                 ModelPartVisibilityFeature.ModelPartRule.HAS_ATTACHMENTS,
                 ModelPartVisibilityFeature.ModelPartRule.MISSING_ATTACHMENTS,
                 ModelPartVisibilityFeature.ModelPartRule.SUPPORTS_ATTACHMENTS,
                 ModelPartVisibilityFeature.ModelPartRule.DOES_NOT_SUPPORT_ATTACHMENTS,
                 ModelPartVisibilityFeature.ModelPartRule.DOES_NOT_SUPPORTS_ATTACHMENTS -> {
                return identifierLeaf(key, value, location, partName, context, report,
                        PartConditions.AttachmentTarget.ID, "attachment id",
                        ModelPartVisibilityParser::canonicalAttachmentId);
            }
            case ModelPartVisibilityFeature.ModelPartRule.HAS_ATTACHMENT_GROUP,
                 ModelPartVisibilityFeature.ModelPartRule.MISSING_ATTACHMENT_GROUP,
                 ModelPartVisibilityFeature.ModelPartRule.SUPPORTS_ATTACHMENT_TAG_GROUPS,
                 ModelPartVisibilityFeature.ModelPartRule.DOES_NOT_SUPPORT_ATTACHMENT_TAG_GROUPS,
                 ModelPartVisibilityFeature.ModelPartRule.DOES_NOT_SUPPORTS_ATTACHMENT_TAG_GROUPS -> {
                return identifierLeaf(key, value, location, partName, context, report,
                        PartConditions.AttachmentTarget.GROUP, "attachment tag group",
                        ModelPartVisibilityParser::groupName);
            }
            case ModelPartVisibilityFeature.ModelPartRule.HAS_ATTACHMENT_IN_SLOT,
                 ModelPartVisibilityFeature.ModelPartRule.MISSING_ATTACHMENT_IN_SLOT -> {
                return identifierLeaf(key, value, location, partName, context, report,
                        PartConditions.AttachmentTarget.SLOT, "slot name", ModelPartVisibilityParser::slotName);
            }
            case ModelPartVisibilityFeature.ModelPartRule.HAS_ATTACHMENT_IN_CATEGORY,
                 ModelPartVisibilityFeature.ModelPartRule.MISSING_ATTACHMENT_IN_CATEGORY -> {
                return identifierLeaf(key, value, location, partName, context, report,
                        PartConditions.AttachmentTarget.CATEGORY, "attachment category",
                        ModelPartVisibilityParser::categoryId);
            }
            case ModelPartVisibilityFeature.ModelPartRule.HAS_ATTACHMENT_AT_PATH,
                 ModelPartVisibilityFeature.ModelPartRule.MISSING_ATTACHMENT_AT_PATH -> {
                return identifierLeaf(key, value, location, partName, context, report,
                        PartConditions.AttachmentTarget.PATH_PREFIX, "slot-path prefix",
                        ModelPartVisibilityParser::pathPrefix);
            }
            default -> {
                return readLiveOrUnknownEntry(key, value, location, partName, context, report);
            }
        }
    }

    private static PartCondition readLiveOrUnknownEntry(String key, JsonElement value, String location,
                                                        String partName, FeatureContext context,
                                                        ValidationReport report) {
        switch (key) {
            case ModelPartVisibilityFeature.ModelPartRule.FIRE_MODE,
                 ModelPartVisibilityFeature.ModelPartRule.NOT_FIRE_MODE -> {
                Set<String> modes = readIdentifiers(value, "fire mode name", location, key, context, report,
                        partName, ModelPartVisibilityParser::fireMode);
                if (modes == null) {
                    return null;
                }
                return PartConditions.fireMode(modes,
                        key.equals(ModelPartVisibilityFeature.ModelPartRule.NOT_FIRE_MODE));
            }
            case ModelPartVisibilityFeature.ModelPartRule.AMMO_COUNT -> {
                return readAmmoCount(value, location, key, partName, context, report);
            }
            default -> {
                context.warn(report, location, "The condition '" + key + "' of part '" + partName
                        + "' is not known to this build; the entry is ignored. Supported conditions are "
                        + ModelPartVisibilityFeature.ModelPartRule.SUPPORTED_CONDITIONS);
                return null;
            }
        }
    }

    private static PartCondition identifierLeaf(String key, JsonElement value, String location, String partName,
                                                FeatureContext context, ValidationReport report,
                                                PartConditions.AttachmentTarget target, String kind,
                                                Function<String, String> normaliser) {
        Set<String> values = readIdentifiers(value, kind, location, key, context, report, partName, normaliser);
        if (values == null) {
            return null;
        }
        boolean negate = key.startsWith("missing_") || key.startsWith("does_not_");
        return PartConditions.attachment(target, values, negate);
    }

    private static Set<String> readIdentifiers(JsonElement value, String kind, String location, String key,
                                               FeatureContext context, ValidationReport report, String partName,
                                               Function<String, String> normaliser) {
        if (!isStringOrStringList(value)) {
            context.warn(report, location, "The condition '" + key + "' of part '" + partName + "' must be " + kind
                    + " (a string or an array of strings) but found " + JsonValues.describeType(value)
                    + "; the entry is ignored");
            return null;
        }
        Set<String> values = new LinkedHashSet<>();
        for (String raw : rawStrings(value)) {
            String normalised = normaliser.apply(raw);
            if (normalised == null || normalised.isEmpty()) {
                context.warn(report, location, "The condition '" + key + "' of part '" + partName + "' names '" + raw
                        + "', which is not a usable " + kind + "; the entry is ignored");
                return null;
            }
            values.add(normalised);
        }
        if (values.isEmpty()) {
            context.warn(report, location, "The condition '" + key + "' of part '" + partName + "' names no " + kind
                    + "; the entry is ignored");
            return null;
        }
        return values;
    }

    private static List<String> rawStrings(JsonElement value) {
        if (JsonValues.isString(value)) {
            return List.of(value.getAsString());
        }
        if (value == null || !value.isJsonArray()) {
            return List.of();
        }
        List<String> raw = new ArrayList<>();
        for (JsonElement element : value.getAsJsonArray()) {
            if (JsonValues.isString(element)) {
                raw.add(element.getAsString());
            }
        }
        return raw;
    }

    private static boolean isStringOrStringList(JsonElement value) {
        if (JsonValues.isString(value)) {
            return true;
        }
        if (value == null || !value.isJsonArray()) {
            return false;
        }
        for (JsonElement element : value.getAsJsonArray()) {
            if (!JsonValues.isString(element)) {
                return false;
            }
        }
        return true;
    }

    private static Boolean requireBoolean(JsonElement value, String location, String key, String partName,
                                          FeatureContext context, ValidationReport report) {
        if (!JsonValues.isBoolean(value)) {
            context.warn(report, location, "The condition '" + key + "' of part '" + partName + "' must be true or"
                    + " false but found " + JsonValues.describeType(value) + "; the entry is ignored");
            return null;
        }
        return value.getAsBoolean();
    }

    private static PartCondition readAmmoCount(JsonElement value, String location, String key, String partName,
                                               FeatureContext context, ValidationReport report) {
        if (value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()) {
            try {
                int exact = value.getAsBigDecimal().intValueExact();
                return PartConditions.ammoCount(new IdleAnimationSelector.AmmoCondition("==", exact));
            } catch (ArithmeticException | NumberFormatException e) {
                context.warn(report, location, "The condition '" + key + "' of part '" + partName + "' must be an"
                        + " integer but found " + value + "; the entry is ignored");
                return null;
            }
        }
        if (!JsonValues.isString(value)) {
            context.warn(report, location, "The condition '" + key + "' of part '" + partName + "' must be an integer"
                    + " or a string such as 'ammo_count == 0' but found " + JsonValues.describeType(value)
                    + "; the entry is ignored");
            return null;
        }
        String text = value.getAsString();
        IdleAnimationSelector.AmmoCondition compiled = PartConditions.compileAmmoExpression(text);
        if (compiled == null) {
            context.warn(report, location, "The condition '" + key + "' of part '" + partName + "' is '" + text
                    + "', which the 'ammo_count <op> <number>' grammar cannot evaluate; the entry is ignored");
            return null;
        }
        return PartConditions.ammoCount(compiled);
    }

    private static String canonicalAttachmentId(String raw) {
        String trimmed = raw == null ? "" : raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        ResourceId.Result parsed = ResourceId.tryParse(trimmed);
        return parsed.isValid() ? parsed.id().asString() : trimmed;
    }

    private static String slotName(String raw) {
        return raw == null || raw.trim().isEmpty() ? null : raw.trim();
    }

    private static String categoryId(String raw) {
        AttachmentCategory category = AttachmentCategory.tryParse(raw);
        return category == null ? null : category.id();
    }

    private static String groupName(String raw) {
        return AttachmentGroups.tryParse(raw);
    }

    private static String pathPrefix(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            List<String> segments = AttachmentInstall.parsePath(raw);
            return segments.isEmpty() ? null : String.join(AttachmentInstall.SEPARATOR, segments);
        } catch (RuntimeException exception) {
            return null;
        }
    }

    private static String fireMode(String raw) {
        return raw == null || raw.isBlank() ? null : raw.trim().toLowerCase(Locale.ROOT);
    }
}
