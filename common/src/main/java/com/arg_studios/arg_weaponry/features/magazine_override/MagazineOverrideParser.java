package com.arg_studios.arg_weaponry.features.magazine_override;

import com.arg_studios.arg_weaponry.attachment.definition.feature.FeatureContext;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.features.conditions.AttachmentTagGroupCondition;
import com.arg_studios.arg_weaponry.json.JsonValues;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Reads one {@code magazine_override} entry out of a weapon's {@code advanced_features} array.
 *
 * <p>This follows the {@code model_part_visibility} reader exactly: {@link #fromDocument} finds the weapon's entry,
 * reports every problem it can see without a model and returns the parsed feature. The nested lists are not parsed
 * here - {@code reload_sequences}, {@code draw_anims} and the four selection lists keep their one reader in
 * {@code WeaponDefinitionParser} - so an override entry is validated by exactly the same code as the gun's own lists.
 * The parser therefore asks for them through {@link NestedListReaders}.</p>
 *
 * <h2>Failure policy</h2>
 * <ul>
 *   <li>A feature entry with no usable {@code magazine_bones} array is reported and dropped: without bones there is
 *       nothing to swap, so the feature would only pretend to work.</li>
 *   <li>A {@code magazine_overrides} entry with neither a usable {@code attachment_id} nor any usable
 *       {@code attachment_tag_groups} is reported and skipped; a misspelt property, a non-positive
 *       {@code ammo_capacity}, a blank {@code show_bone} or a wrongly typed value is reported and that one property
 *       falls back to the gun's default.</li>
 *   <li>An override that names no bone, or names a bone that is not in {@code magazine_bones}, is reported; the
 *       renderer then keeps the default magazine bone visible instead of hiding every magazine.</li>
 *   <li>Nothing throws and no value is guessed.</li>
 * </ul>
 *
 * <p>Bone names cannot be verified here: whether a bone exists is a property of the parsed model, so the renderer
 * reports unknown bones once per weapon and model.</p>
 */
public final class MagazineOverrideParser {

    /** The property a weapon's {@code advanced_features} array lives under. */
    public static final String ADVANCED_FEATURES = "advanced_features";

    private static final String FEATURE_TYPE = "feature_type";

    /** The readers the gun's own lists are parsed with, so an override cannot drift from the top-level schema. */
    public interface NestedListReaders {

        /**
         * @param entry   the object holding the {@code reload_sequences} array
         * @param pointer the JSON pointer of that array, for diagnostics
         * @return the parsed steps, empty when the array is missing or unusable
         */
        List<WeaponDefinition.ReloadStep> reloadSequences(JsonObject entry, String pointer);

        /**
         * @param entry   the object holding the array
         * @param key     the property name, for example {@code idle_anims}
         * @param pointer the JSON pointer of that array, for diagnostics
         * @return the parsed selections, empty when the array is missing or unusable
         */
        List<WeaponDefinition.AnimationSelection> animationSelections(JsonObject entry, String key, String pointer);

        /**
         * @param entry   the object holding the {@code draw_anims} array
         * @param pointer the JSON pointer of that array, for diagnostics
         * @return the parsed selections, empty when the array is missing or unusable
         */
        List<WeaponDefinition.DrawSelection> drawSelections(JsonObject entry, String pointer);
    }

    private MagazineOverrideParser() {
    }

    /**
     * Finds and reads the weapon's {@code magazine_override} entry.
     *
     * @param document   the weapon document, may be {@code null}
     * @param packId     the content pack, for diagnostics
     * @param sourceName the definition file, for diagnostics
     * @param report     the report to collect findings in
     * @param readers    the readers of the gun's own list schema
     * @return the feature, or {@code null} when the document does not declare a usable one
     */
    public static MagazineOverrideFeature fromDocument(JsonObject document, String packId, String sourceName,
                                                       ValidationReport report, NestedListReaders readers) {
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
        MagazineOverrideFeature found = null;
        for (int index = 0; index < array.size(); index++) {
            JsonElement element = array.get(index);
            // A non-object entry is reported by the readers that own the array; this reader only owns its own type.
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject json = element.getAsJsonObject();
            String type = JsonValues.isString(json.get(FEATURE_TYPE))
                    ? json.get(FEATURE_TYPE).getAsString().trim() : "";
            if (!MagazineOverrideFeature.TYPE.equalsIgnoreCase(type)) {
                continue;
            }
            FeatureContext context = new FeatureContext(packId, sourceName,
                    "$." + ADVANCED_FEATURES + "[" + index + "]");
            if (found != null) {
                context.warn(report, FEATURE_TYPE, "A second '" + MagazineOverrideFeature.TYPE + "' entry is"
                        + " ignored; the first one is authoritative");
                continue;
            }
            found = parse(json, context, report, readers);
        }
        return found;
    }

    /**
     * Reads one feature object.
     *
     * @param json     the authored feature object
     * @param context  where it came from, for diagnostics
     * @param report   the report to collect findings in
     * @param readers  the readers of the gun's own list schema
     * @return the feature, or {@code null} when it declares no usable bone list
     */
    private static MagazineOverrideFeature parse(JsonObject json, FeatureContext context, ValidationReport report,
                                                 NestedListReaders readers) {
        if (json == null) {
            return null;
        }
        for (String key : json.keySet()) {
            if (!MagazineOverrideFeature.KEYS.contains(key)) {
                context.warn(report, key, "The '" + MagazineOverrideFeature.TYPE + "' feature does not know the"
                        + " property '" + key + "' and ignores it");
            }
        }

        List<String> bones = readBones(json, context, report);
        if (bones == null) {
            return null;
        }
        warnAboutDeprecatedAttachmentKey(json, context, report);
        List<MagazineOverrideEntry> overrides = readOverrides(json, bones, context, report, readers);
        return new MagazineOverrideFeature(bones, overrides, json.deepCopy());
    }

    /**
     * Warns once per file that the deprecated {@code attachment} key is still in use.
     *
     * <p>The key was renamed to {@code attachment_id}. The old spelling is still accepted so an existing pack keeps
     * loading, but it is reported exactly once per file - however many entries carry it - so the rename is visible
     * without flooding the report.</p>
     *
     * @param json    the feature object
     * @param context where it came from, for diagnostics
     * @param report  the report to collect findings in
     */
    private static void warnAboutDeprecatedAttachmentKey(JsonObject json, FeatureContext context,
                                                         ValidationReport report) {
        JsonElement overrides = json.get(MagazineOverrideFeature.MAGAZINE_OVERRIDES);
        if (overrides == null || !overrides.isJsonArray()) {
            return;
        }
        for (JsonElement element : overrides.getAsJsonArray()) {
            if (element.isJsonObject() && element.getAsJsonObject().has(MagazineOverrideEntry.DEPRECATED_ATTACHMENT)) {
                context.warn(report, MagazineOverrideEntry.DEPRECATED_ATTACHMENT, "The property '"
                        + MagazineOverrideEntry.DEPRECATED_ATTACHMENT + "' is deprecated and still accepted; rename it to"
                        + " '" + MagazineOverrideEntry.ATTACHMENT_ID + "'. Where an entry declares both, '"
                        + MagazineOverrideEntry.ATTACHMENT_ID + "' wins. This file is reported once");
                return;
            }
        }
    }

    /**
     * Reads {@code magazine_bones}.
     *
     * @param json    the feature object
     * @param context where it came from, for diagnostics
     * @param report  the report to collect findings in
     * @return the bones in declaration order without duplicates, or {@code null} when none is usable
     */
    private static List<String> readBones(JsonObject json, FeatureContext context, ValidationReport report) {
        JsonElement element = json.get(MagazineOverrideFeature.MAGAZINE_BONES);
        if (element == null || element.isJsonNull()) {
            context.warn(report, MagazineOverrideFeature.MAGAZINE_BONES, "The feature declares no '"
                    + MagazineOverrideFeature.MAGAZINE_BONES + "' array, so it cannot swap a magazine and changes"
                    + " nothing");
            return null;
        }
        if (!element.isJsonArray()) {
            context.warn(report, MagazineOverrideFeature.MAGAZINE_BONES, "Expected an array of bone names but found "
                    + JsonValues.describeType(element) + "; the feature changes nothing");
            return null;
        }
        JsonArray array = element.getAsJsonArray();
        Set<String> bones = new LinkedHashSet<>();
        for (int index = 0; index < array.size(); index++) {
            JsonElement entry = array.get(index);
            String pointer = MagazineOverrideFeature.MAGAZINE_BONES + "[" + index + "]";
            if (!JsonValues.isString(entry)) {
                context.warn(report, pointer, "Expected a bone name but found " + JsonValues.describeType(entry)
                        + "; the entry is ignored");
                continue;
            }
            String name = entry.getAsString().trim();
            if (name.isEmpty()) {
                context.warn(report, pointer, "The bone name is empty and the entry is ignored");
                continue;
            }
            if (!bones.add(name)) {
                context.warn(report, pointer, "The bone '" + name + "' is declared twice; the duplicate is ignored");
            }
        }
        if (bones.isEmpty()) {
            context.warn(report, MagazineOverrideFeature.MAGAZINE_BONES, "No usable magazine bone is declared; the"
                    + " feature changes nothing");
            return null;
        }
        return List.copyOf(bones);
    }

    /**
     * Reads {@code magazine_overrides}.
     *
     * @param json    the feature object
     * @param bones   the declared magazine bones, used to check every {@code show_bone}
     * @param context where the feature came from, for diagnostics
     * @param report  the report to collect findings in
     * @param readers the readers of the gun's own list schema
     * @return the usable entries in declaration order, never {@code null}
     */
    private static List<MagazineOverrideEntry> readOverrides(JsonObject json, List<String> bones,
                                                             FeatureContext context, ValidationReport report,
                                                             NestedListReaders readers) {
        JsonElement element = json.get(MagazineOverrideFeature.MAGAZINE_OVERRIDES);
        if (element == null || element.isJsonNull()) {
            context.warn(report, MagazineOverrideFeature.MAGAZINE_OVERRIDES, "The feature declares no '"
                    + MagazineOverrideFeature.MAGAZINE_OVERRIDES + "' array; no attachment changes the magazine and"
                    + " the default bone stays visible");
            return List.of();
        }
        if (!element.isJsonArray()) {
            context.warn(report, MagazineOverrideFeature.MAGAZINE_OVERRIDES, "Expected an array of overrides but found "
                    + JsonValues.describeType(element) + "; no attachment changes the magazine");
            return List.of();
        }
        JsonArray array = element.getAsJsonArray();
        String base = context.at(MagazineOverrideFeature.MAGAZINE_OVERRIDES);
        List<MagazineOverrideEntry> overrides = new ArrayList<>(array.size());
        for (int index = 0; index < array.size(); index++) {
            JsonElement entry = array.get(index);
            String pointer = base + "[" + index + "]";
            if (!entry.isJsonObject()) {
                report.warning(context.packId(), context.sourceName(), pointer, "Expected an object but found "
                        + JsonValues.describeType(entry) + "; the entry is ignored");
                continue;
            }
            MagazineOverrideEntry override = readEntry(entry.getAsJsonObject(), bones,
                    new FeatureContext(context.packId(), context.sourceName(), pointer), report, readers);
            if (override != null) {
                overrides.add(override);
            }
        }
        if (overrides.isEmpty()) {
            context.warn(report, MagazineOverrideFeature.MAGAZINE_OVERRIDES, "No usable override is declared; no"
                    + " attachment changes the magazine and the default bone stays visible");
        }
        return List.copyOf(overrides);
    }

    /**
     * Reads one override entry.
     *
     * @param entry   the authored entry
     * @param bones   the declared magazine bones, used to check {@code show_bone}
     * @param context the entry's own context, for diagnostics
     * @param report  the report to collect findings in
     * @param readers the readers of the gun's own list schema
     * @return the entry, or {@code null} when it names no selector at all
     */
    private static MagazineOverrideEntry readEntry(JsonObject entry, List<String> bones, FeatureContext context,
                                                   ValidationReport report, NestedListReaders readers) {
        for (String key : entry.keySet()) {
            if (!MagazineOverrideEntry.KEYS.contains(key)) {
                context.warn(report, key, "The override does not know the property '" + key + "' and ignores it");
            }
        }

        String attachmentId = readAttachmentId(entry, context, report);
        Set<String> groups = readGroups(entry, context, report);
        if (attachmentId == null && groups.isEmpty()) {
            context.warn(report, MagazineOverrideEntry.ATTACHMENT_ID, "The override names no attachment and no"
                    + " attachment tag group, so it can never apply; the entry is ignored. Declare '"
                    + MagazineOverrideEntry.ATTACHMENT_ID + "' or '" + MagazineOverrideEntry.ATTACHMENT_TAG_GROUPS + "'");
            return null;
        }

        Integer capacity = readCapacity(entry, context, report);
        String showBone = readShowBone(entry, bones, context, report);
        List<WeaponDefinition.ReloadStep> reload = declared(entry, MagazineOverrideEntry.RELOAD_SEQUENCES)
                ? readers.reloadSequences(entry, context.at(MagazineOverrideEntry.RELOAD_SEQUENCES)) : null;
        List<WeaponDefinition.DrawSelection> draw = declared(entry, MagazineOverrideEntry.DRAW_ANIMS)
                ? readers.drawSelections(entry, context.at(MagazineOverrideEntry.DRAW_ANIMS)) : null;

        return new MagazineOverrideEntry(attachmentId, groups, capacity, showBone, reload, draw,
                animationList(entry, MagazineOverrideEntry.INSPECT_ANIMS, context, readers),
                animationList(entry, MagazineOverrideEntry.HOLSTER_ANIMS, context, readers),
                animationList(entry, MagazineOverrideEntry.IDLE_ANIMS, context, readers),
                animationList(entry, MagazineOverrideEntry.FIRE_ANIMS, context, readers));
    }

    /**
     * @param entry   the override entry
     * @param key     the selection-list property
     * @param context the entry's own context, for diagnostics
     * @param readers the readers of the gun's own list schema
     * @return the parsed list, or {@code null} when the property is absent (which keeps the gun's own list)
     */
    private static List<WeaponDefinition.AnimationSelection> animationList(JsonObject entry, String key,
                                                                          FeatureContext context,
                                                                          NestedListReaders readers) {
        return declared(entry, key) ? readers.animationSelections(entry, key, context.at(key)) : null;
    }

    /**
     * @param entry the override entry
     * @param key   a property name
     * @return whether the property is present and not JSON {@code null}
     */
    private static boolean declared(JsonObject entry, String key) {
        JsonElement element = entry.get(key);
        return element != null && !element.isJsonNull();
    }

    /**
     * Reads the {@code attachment_id} selector, accepting the deprecated {@code attachment} spelling.
     *
     * <p>An id is normalized to its canonical {@code namespace:path} form, which is exactly what a fitted configuration
     * carries. A value that is not a valid identifier is reported and dropped, so it can never silently match nothing
     * for the rest of the content generation.</p>
     *
     * <p>The new key wins when an entry declares both. A deprecated key that is unusable therefore reports its own
     * problem instead of quietly falling back to the other spelling: the entry is then treated as group-only (or
     * skipped), which is exactly what the creator wrote.</p>
     *
     * @param entry   the override entry
     * @param context the entry's own context, for diagnostics
     * @param report  the report to collect findings in
     * @return the canonical id, or {@code null} when neither property is present or usable
     */
    private static String readAttachmentId(JsonObject entry, FeatureContext context, ValidationReport report) {
        JsonElement element = entry.get(MagazineOverrideEntry.ATTACHMENT_ID);
        String key = MagazineOverrideEntry.ATTACHMENT_ID;
        if (element == null || element.isJsonNull()) {
            element = entry.get(MagazineOverrideEntry.DEPRECATED_ATTACHMENT);
            key = MagazineOverrideEntry.DEPRECATED_ATTACHMENT;
        }
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (!JsonValues.isString(element)) {
            context.warn(report, key, "Expected an attachment id string under '" + key + "' but found "
                    + JsonValues.describeType(element) + "; the selector is ignored");
            return null;
        }
        String raw = element.getAsString().trim();
        if (raw.isEmpty()) {
            context.warn(report, key, "The attachment id under '" + key + "' is empty and the selector is ignored");
            return null;
        }
        ResourceId.Result parsed = ResourceId.tryParse(raw);
        if (!parsed.isValid()) {
            context.warn(report, key, "The attachment id '" + raw + "' under '" + key + "' is not a valid"
                    + " namespace:path identifier (" + parsed.error() + "); the selector is ignored");
            return null;
        }
        return parsed.id().asString();
    }

    /**
     * Reads the {@code attachment_tag_groups} selector.
     *
     * @param entry   the override entry
     * @param context the entry's own context, for diagnostics
     * @param report  the report to collect findings in
     * @return the groups the entry matches, empty when the property is absent or unusable
     */
    private static Set<String> readGroups(JsonObject entry, FeatureContext context, ValidationReport report) {
        JsonElement element = entry.get(MagazineOverrideEntry.ATTACHMENT_TAG_GROUPS);
        if (element == null || element.isJsonNull()) {
            return Set.of();
        }
        if (!isStringOrStringList(element)) {
            context.warn(report, MagazineOverrideEntry.ATTACHMENT_TAG_GROUPS, "Expected a tag-group name or an array"
                    + " of them but found " + JsonValues.describeType(element) + "; the selector is ignored");
            return Set.of();
        }
        return AttachmentTagGroupCondition.read(element);
    }

    /**
     * Reads the optional {@code ammo_capacity}.
     *
     * @param entry   the override entry
     * @param context the entry's own context, for diagnostics
     * @param report  the report to collect findings in
     * @return the replacement capacity, or {@code null} when the property is absent or unusable
     */
    private static Integer readCapacity(JsonObject entry, FeatureContext context, ValidationReport report) {
        JsonElement element = entry.get(MagazineOverrideEntry.AMMO_CAPACITY);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        Integer value = JsonValues.asInt(element);
        if (value == null || value <= 0) {
            context.warn(report, MagazineOverrideEntry.AMMO_CAPACITY, "The '"
                    + MagazineOverrideEntry.AMMO_CAPACITY + "' must be a whole number greater than 0 but found "
                    + (value == null ? JsonValues.describeType(element) : value)
                    + "; the gun's own capacity is kept");
            return null;
        }
        return value;
    }

    /**
     * Reads the optional {@code show_bone}.
     *
     * @param entry   the override entry
     * @param bones   the declared magazine bones
     * @param context the entry's own context, for diagnostics
     * @param report  the report to collect findings in
     * @return the bone to show, or {@code null} when the property is absent or names no declared magazine bone
     */
    private static String readShowBone(JsonObject entry, List<String> bones, FeatureContext context,
                                       ValidationReport report) {
        JsonElement element = entry.get(MagazineOverrideEntry.SHOW_BONE);
        if (element == null || element.isJsonNull()) {
            context.warn(report, MagazineOverrideEntry.SHOW_BONE, "The override declares no '"
                    + MagazineOverrideEntry.SHOW_BONE + "', so the default magazine bone stays visible");
            return null;
        }
        if (!JsonValues.isString(element)) {
            context.warn(report, MagazineOverrideEntry.SHOW_BONE, "Expected a bone name but found "
                    + JsonValues.describeType(element) + "; the default magazine bone stays visible");
            return null;
        }
        String name = element.getAsString().trim();
        if (name.isEmpty()) {
            context.warn(report, MagazineOverrideEntry.SHOW_BONE, "The bone name is empty; the default magazine bone"
                    + " stays visible");
            return null;
        }
        if (!bones.contains(name)) {
            context.warn(report, MagazineOverrideEntry.SHOW_BONE, "The bone '" + name + "' is not listed in '"
                    + MagazineOverrideFeature.MAGAZINE_BONES + "'; the default magazine bone stays visible. Add it to"
                    + " the bone list so the renderer can hide the others");
            return null;
        }
        return name;
    }

    /**
     * @param value an authored condition or selector value
     * @return whether it is a string or an array whose every element is a string
     */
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
}
