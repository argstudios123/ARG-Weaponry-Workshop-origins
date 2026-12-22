package com.arg_studios.arg_weaponry.features.sounds;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.definition.feature.AttachmentFeature;
import com.arg_studios.arg_weaponry.features.conditions.AttachmentIdCondition;
import com.arg_studios.arg_weaponry.features.conditions.AttachmentTagGroupCondition;
import com.arg_studios.arg_weaponry.features.conditions.WhenConditions;
import com.arg_studios.arg_weaponry.json.JsonValues;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.arg_studios.arg_weaponry.weapon.audio.WeaponSoundKey;
import com.arg_studios.arg_weaponry.weapon.audio.WeaponSoundSet;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The {@code sound} advanced feature: the conditional sound overrides a weapon or an attachment declares.
 *
 * <p>Authored inside a definition's {@code advanced_features} array, exactly as firing sounds always have been, with one
 * array per weapon sound named {@code <key>_sounds} - {@code fire_sounds}, {@code reload_sounds}, {@code
 * reload_empty_sounds}, {@code inspect_sounds}, {@code inspect_empty_sounds}, {@code draw_sounds}, {@code
 * draw_first_sounds}, {@code draw_empty_sounds}, {@code holster_sounds}, {@code holster_empty_sounds}, {@code
 * fire_suppressed_sounds}, {@code headshot_sounds}, {@code entity_hit_sounds} and {@code entity_wasted_sounds}.</p>
 *
 * <p>{@code fire_sounds} is therefore not a special case: it is the array of the {@code fire} key, and every array takes
 * the same entry shape - one {@code sound}, or a {@code sounds} array of variants, plus {@code volume}, {@code
 * randomized_pitch} and {@code when}. {@code when.supports_attachment_tag_groups} asks whether an attachment declaring
 * that group is fitted right now and {@code when.does_not_supports_attachment_tag_groups} asks that none of the named
 * groups is fitted; both go through {@code AttachmentTagGroupCondition}, the same helper {@code model_part_visibility}
 * uses, so the two features cannot disagree. An entry with no {@code when} object always matches.</p>
 *
 * <p>A {@code when} may also declare the {@code random} keyword - the key {@code {"random": true}}, the string
 * {@code "random"} or an array containing it. The entry then becomes a random candidate: its tag-group comparisons still
 * have to hold, but it only plays when no rule without the keyword matches that sound, and one of the eligible random
 * rules is picked at random once per sound play (see {@link #select}).</p>
 *
 * <p>{@link #of(WeaponDefinition)} reads the feature straight out of the weapon document, {@link
 * #of(AttachmentDefinition)} reads the already parsed {@link SoundFeature}, and both use {@link #parse(JsonObject,
 * Reporter)} - so a variant array declared by a magazine behaves exactly like one declared by the gun. Parsing happens
 * when a sound plays: the document is already retained by {@code WeaponDefinition#source()}, the arrays are tiny, and the
 * weapon record stays untouched.</p>
 *
 * <p>Pure apart from its diagnostics: no Minecraft type, no registry, no playback.</p>
 */
public final class SoundRules {

    /** The {@code feature_type} this class reads. */
    public static final String FEATURE_TYPE = "sound";

    /** The suffix every sound-key array carries, e.g. {@code reload_sounds}. */
    public static final String SUFFIX = "_sounds";

    /** A single declared sample. */
    public static final String SOUND = "sound";

    /** Several declared samples. */
    public static final String SOUNDS = "sounds";

    /** The playback volume of an entry. */
    public static final String VOLUME = "volume";

    /** The relative pitch spread of an entry, as a fraction or as a percentage. */
    public static final String RANDOMIZED_PITCH = "randomized_pitch";

    /** The condition object of an entry. */
    public static final String WHEN = "when";

    /** The condition key (or string, or array item) that marks an entry as a random candidate. */
    public static final String RANDOM = "random";

    /** The condition key naming the groups one of which must be fitted. */
    public static final String SUPPORTS_GROUPS = "supports_attachment_tag_groups";

    /** The condition key naming the groups none of which may be fitted. */
    public static final String EXCLUDES_GROUPS = "does_not_supports_attachment_tag_groups";

    /**
     * The second spelling of {@link #EXCLUDES_GROUPS}.
     *
     * <p>The shipped packs write {@code does_not_supports_attachment_tag_groups} and the visibility feature documents the
     * shorter spelling as well, so both are accepted here exactly like there - one condition, two spellings, never two
     * different meanings.</p>
     */
    public static final String EXCLUDES_GROUPS_ALTERNATE = "does_not_support_attachment_tag_groups";

    /**
     * The keys naming attachment <em>ids</em> (not groups) one of which must be fitted: {@code supports_attachment},
     * {@code supports_attachments}, {@code has_attachment}, {@code has_attachments}.
     *
     * <p>These are the same condition vocabulary {@code model_part_visibility} uses for
     * {@code has_attachment}/{@code supports_attachment}, so a pack can write "this sound is for these two magazines"
     * with ids: {@code "when": { "supports_attachments": ["arg_pack:extended_mag_1", "arg_pack:extended_mag_2"] }}.</p>
     */
    public static final java.util.List<String> REQUIRES_ATTACHMENTS = java.util.List.of("supports_attachment",
            "supports_attachments", "has_attachment", "has_attachments");

    /**
     * The keys naming attachment <em>ids</em> none of which may be fitted: {@code does_not_support_attachment},
     * {@code does_not_supports_attachment}, {@code does_not_support_attachments},
     * {@code does_not_supports_attachments}, {@code missing_attachment}, {@code missing_attachments}.
     */
    public static final java.util.List<String> EXCLUDES_ATTACHMENTS = java.util.List.of("does_not_support_attachment",
            "does_not_supports_attachment", "does_not_support_attachments", "does_not_supports_attachments",
            "missing_attachment", "missing_attachments");

    /** Problems already reported, so a broken document is explained once instead of once per sound. */
    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    /**
     * Where the problems of one document are reported.
     *
     * <p>The weapon path logs through {@link Constants#LOG} once per weapon and property; the attachment path hands them
     * to its validation report through the feature context, so a pack author sees them in the same list as every other
     * attachment finding.</p>
     */
    @FunctionalInterface
    public interface Reporter {

        /**
         * @param property the written property the message is about
         * @param message  the explanation
         */
        void warn(String property, String message);
    }

    private final Map<WeaponSoundKey, List<SoundRule>> rules;

    private SoundRules(Map<WeaponSoundKey, List<SoundRule>> rules) {
        this.rules = rules;
    }

    /** @return the rules of a source that declares none. */
    public static SoundRules none() {
        return new SoundRules(Map.of());
    }

    /**
     * @param key a weapon sound
     * @return the array property that declares its conditional overrides, e.g. {@code reload_empty_sounds}
     */
    public static String propertyFor(WeaponSoundKey key) {
        return key.jsonName() + SUFFIX;
    }

    /**
     * The key an array property belongs to.
     *
     * @param property a written property name, may be {@code null}
     * @return the key whose array it is, or {@code null} when the property is not a {@code <key>_sounds} array
     */
    public static WeaponSoundKey keyFor(String property) {
        if (property == null || !property.endsWith(SUFFIX)) {
            return null;
        }
        return WeaponSoundKey.byJsonName(property.substring(0, property.length() - SUFFIX.length()));
    }

    /** @return whether the rules cover nothing at all. */
    public boolean isEmpty() {
        return rules.isEmpty();
    }

    /** @return every sound key this feature overrides, in weapon sound order. */
    public Set<WeaponSoundKey> keys() {
        return rules.keySet();
    }

    /**
     * @param key a weapon sound, may be {@code null}
     * @return the declared rules of that sound, in declaration order; empty when it declares none
     */
    public List<SoundRule> rules(WeaponSoundKey key) {
        return key == null ? List.of() : rules.getOrDefault(key, List.of());
    }

    /** @return the number of declared rules over every key. */
    public int size() {
        int total = 0;
        for (List<SoundRule> entries : rules.values()) {
            total += entries.size();
        }
        return total;
    }

    /**
     * The first rule of one sound whose condition matches the fitted attachments.
     *
     * <p>A rule whose {@code when} declares the {@code random} keyword is only a candidate: the first matching rule
     * <em>without</em> the keyword keeps its priority and wins as it always did, and only when none of those matches is
     * one of the eligible random rules picked at random (see {@link WhenConditions}). The pick is made on each call,
     * and every caller resolves one sound play per call, so a random rule is chosen once per play - the
     * {@code sounds} variant rotation inside the chosen set is untouched.</p>
     *
     * @param key            the weapon sound being played, may be {@code null}
     * @param equippedGroups the groups of the currently installed attachments, may be {@code null}
     * @return the sound to play, or {@code null} when no rule matches; a rule that names attachment ids never matches
     *         through this form, because no ids were supplied - use {@link #select(WeaponSoundKey, Set, Set)}
     */
    public WeaponSoundSet select(WeaponSoundKey key, Set<String> equippedGroups) {
        return select(key, equippedGroups, Set.of());
    }

    /**
     * The first rule of one sound whose condition matches the fitted attachments, with their ids as well as their
     * groups.
     *
     * @param key                 the weapon sound being played, may be {@code null}
     * @param equippedGroups      the tag groups of the currently installed attachments, may be {@code null}
     * @param equippedAttachments the ids of the currently installed attachments, may be {@code null}
     * @return the sound to play, or {@code null} when no rule matches
     */
    public WeaponSoundSet select(WeaponSoundKey key, Set<String> equippedGroups, Set<String> equippedAttachments) {
        List<SoundRule> randomPool = null;
        for (SoundRule rule : rules(key)) {
            if (!rule.matches(equippedGroups, equippedAttachments)) {
                continue;
            }
            if (rule.usesRandom()) {
                if (randomPool == null) {
                    randomPool = new ArrayList<>(2);
                }
                randomPool.add(rule);
                continue;
            }
            return rule.set();
        }
        SoundRule picked = WhenConditions.pick(randomPool);
        return picked == null ? null : picked.set();
    }

    /**
     * @param other more rules to append after these
     * @return the rules of both, this source's first; a second {@code sound} entry of one document extends the first
     */
    public SoundRules merge(SoundRules other) {
        if (other == null || other.isEmpty()) {
            return this;
        }
        if (isEmpty()) {
            return other;
        }
        Map<WeaponSoundKey, List<SoundRule>> combined = new EnumMap<>(WeaponSoundKey.class);
        combined.putAll(rules);
        for (Map.Entry<WeaponSoundKey, List<SoundRule>> entry : other.rules.entrySet()) {
            List<SoundRule> existing = combined.get(entry.getKey());
            if (existing == null) {
                combined.put(entry.getKey(), entry.getValue());
            } else {
                List<SoundRule> appended = new ArrayList<>(existing.size() + entry.getValue().size());
                appended.addAll(existing);
                appended.addAll(entry.getValue());
                combined.put(entry.getKey(), List.copyOf(appended));
            }
        }
        return new SoundRules(combined);
    }

    /**
     * Reads the {@code sound} feature of one weapon document.
     *
     * @param definition the weapon definition, may be {@code null}
     * @return the rules, never {@code null}; empty when the weapon declares no conditional sound
     */
    public static SoundRules of(WeaponDefinition definition) {
        if (definition == null || definition.source() == null) {
            return none();
        }
        JsonElement features = definition.source().get("advanced_features");
        if (features == null || !features.isJsonArray()) {
            return none();
        }
        SoundRules merged = none();
        for (JsonElement entry : features.getAsJsonArray()) {
            if (!entry.isJsonObject()) {
                continue;
            }
            JsonObject feature = entry.getAsJsonObject();
            if (!declaresSound(feature)) {
                continue;
            }
            Reporter reporter = reporterFor(definition);
            SoundRules parsed = parse(feature, reporter);
            if (parsed.isEmpty()) {
                reporter.warn(FEATURE_TYPE, "The 'sound' feature of weapon '" + definition.name() + "' declares no"
                        + " usable '<sound key>_sounds' array, for example '" + propertyFor(WeaponSoundKey.FIRE)
                        + "'; it contributes nothing");
                continue;
            }
            merged = merged.merge(parsed);
        }
        return merged;
    }

    /**
     * Reads the {@code sound} feature of one attachment.
     *
     * @param definition the attachment definition, may be {@code null}
     * @return the rules, never {@code null}; empty when the attachment declares no sound feature
     */
    public static SoundRules of(AttachmentDefinition definition) {
        if (definition == null) {
            return none();
        }
        for (AttachmentFeature feature : definition.features()) {
            if (feature instanceof SoundFeature sound) {
                return sound.rules();
            }
        }
        return none();
    }

    /**
     * Parses one {@code sound} feature object - shared by the weapon and the attachment path.
     *
     * <p>Every {@code <key>_sounds} array is read; a property that is not one of them is reported and ignored, exactly
     * like an unknown key of any other feature. An entry is dropped when it declares no usable sample, and a sample that
     * is not a valid resource identifier is dropped on its own, so one typo cannot silence the rest of the array.</p>
     *
     * @param feature  the authored feature object
     * @param reporter where the problems are reported
     * @return the parsed rules, never {@code null}; empty when nothing usable was declared
     */
    public static SoundRules parse(JsonObject feature, Reporter reporter) {
        if (feature == null) {
            return none();
        }
        Map<WeaponSoundKey, List<SoundRule>> parsed = new EnumMap<>(WeaponSoundKey.class);
        for (Map.Entry<String, JsonElement> entry : feature.entrySet()) {
            String property = entry.getKey();
            if ("feature_type".equals(property)) {
                continue;
            }
            WeaponSoundKey key = keyFor(property);
            if (key == null) {
                warn(reporter, property, "The 'sound' feature does not know the property '" + property
                        + "' and ignores it; a sound array is named '<sound key>" + SUFFIX + "', for example '"
                        + propertyFor(WeaponSoundKey.FIRE) + "'");
                continue;
            }
            List<SoundRule> entries = parseRules(property, entry.getValue(), reporter);
            if (!entries.isEmpty()) {
                parsed.put(key, entries);
            }
        }
        return parsed.isEmpty() ? none() : new SoundRules(parsed);
    }

    private static boolean declaresSound(JsonObject feature) {
        JsonElement type = feature.get("feature_type");
        return type != null && type.isJsonPrimitive() && type.getAsJsonPrimitive().isString()
                && FEATURE_TYPE.equalsIgnoreCase(type.getAsString().trim());
    }

    private static List<SoundRule> parseRules(String property, JsonElement element, Reporter reporter) {
        if (element == null || !element.isJsonArray()) {
            warn(reporter, property, "The '" + property + "' array was expected but found "
                    + JsonValues.describeType(element) + "; no " + property + " override is read");
            return List.of();
        }
        List<SoundRule> rules = new ArrayList<>(element.getAsJsonArray().size());
        for (JsonElement entry : element.getAsJsonArray()) {
            SoundRule rule = parseRule(property, entry, reporter);
            if (rule != null) {
                rules.add(rule);
            }
        }
        return rules.isEmpty() ? List.of() : List.copyOf(rules);
    }

    private static SoundRule parseRule(String property, JsonElement entry, Reporter reporter) {
        if (!entry.isJsonObject()) {
            warn(reporter, property, "An entry of '" + property + "' is not an object and is ignored");
            return null;
        }
        JsonObject object = entry.getAsJsonObject();
        List<ResourceId> variants = variants(property, object, reporter);
        if (variants.isEmpty()) {
            warn(reporter, property, "An entry of '" + property + "' declares no usable 'sound' or 'sounds' and is"
                    + " ignored");
            return null;
        }
        float volume = (float) finite(object, VOLUME, 1.0);
        float pitchVariation = pitchVariation(object);
        WhenCondition condition = readWhen(property, object.get(WHEN), reporter);
        return new SoundRule(new WeaponSoundSet(variants, volume, 1.0F, pitchVariation, 0.0F),
                condition.required(), condition.excluded(), condition.requiredAttachments(),
                condition.excludedAttachments(), condition.random());
    }

    /**
     * The conditions one rule's {@code when} declares: the two tag-group sets, the two attachment-id sets and the
     * {@code random} marker.
     *
     * @param required            the tag groups one of which must be fitted
     * @param excluded            the tag groups none of which may be fitted
     * @param requiredAttachments the attachment ids one of which must be fitted
     * @param excludedAttachments the attachment ids none of which may be fitted
     * @param random              whether the entry is a random candidate
     */
    private record WhenCondition(Set<String> required, Set<String> excluded, Set<String> requiredAttachments,
                                 Set<String> excludedAttachments, boolean random) {

        /** A {@code when} that restricts nothing. */
        private static final WhenCondition NONE = new WhenCondition(Set.of(), Set.of(), Set.of(), Set.of(), false);
    }

    /**
     * Reads the {@code when} of one rule in every spelling it accepts.
     *
     * <p>An object is the documented form: its tag-group keys are the comparisons and its {@code random} key (a boolean)
     * marks the entry as a random candidate. The string {@code "random"} is the same marker on its own, and an array
     * combines its items - so a pack can write {@code ["random"]}, or mix the keyword with an object that declares the
     * tag groups, and every group comparison still has to hold.</p>
     *
     * @param property the audio array being read, for diagnostics
     * @param when     the authored {@code when} value, may be {@code null}
     * @param reporter where the problems are reported
     * @return the combined condition, never {@code null}
     */
    private static WhenCondition readWhen(String property, JsonElement when, Reporter reporter) {
        if (when == null || when.isJsonNull()) {
            return WhenCondition.NONE;
        }
        if (when.isJsonObject()) {
            JsonObject condition = when.getAsJsonObject();
            return new WhenCondition(
                    AttachmentTagGroupCondition.read(condition.get(SUPPORTS_GROUPS)),
                    AttachmentTagGroupCondition.read(excluded(condition)),
                    attachmentIds(property, condition, REQUIRES_ATTACHMENTS, reporter),
                    attachmentIds(property, condition, EXCLUDES_ATTACHMENTS, reporter),
                    readRandomFlag(property, condition.get(RANDOM), reporter));
        }
        if (JsonValues.isString(when)) {
            return WhenConditions.isRandomToken(when.getAsString())
                    ? new WhenCondition(Set.of(), Set.of(), Set.of(), Set.of(), true) : WhenCondition.NONE;
        }
        if (when.isJsonArray()) {
            Set<String> required = null;
            Set<String> excluded = null;
            Set<String> requiredIds = null;
            Set<String> excludedIds = null;
            boolean random = false;
            for (JsonElement item : when.getAsJsonArray()) {
                WhenCondition part = readWhen(property, item, reporter);
                required = union(required, part.required());
                excluded = union(excluded, part.excluded());
                requiredIds = union(requiredIds, part.requiredAttachments());
                excludedIds = union(excludedIds, part.excludedAttachments());
                random |= part.random();
            }
            return new WhenCondition(required == null ? Set.of() : required,
                    excluded == null ? Set.of() : excluded,
                    requiredIds == null ? Set.of() : requiredIds,
                    excludedIds == null ? Set.of() : excludedIds,
                    random);
        }
        return WhenCondition.NONE;
    }

    /**
     * Reads the attachment ids of one {@code when} object, from whichever of the documented spellings it declares.
     *
     * <p>Several spellings of the same condition may be present at once ({@code "supports_attachment": "a:b"} and
     * {@code "supports_attachments": ["c:d"]}); their ids are combined, so the condition means "any of these" - which is
     * how a pack says "this sound is for these two magazines". A value that is not a {@code namespace:path} - typically a
     * tag-group name written under an id key - is reported once with a pointer to the group key, and is kept as written
     * so it simply never matches a real attachment instead of silently making the condition always true.</p>
     *
     * @param property  the audio array being read, for diagnostics
     * @param condition the {@code when} object
     * @param keys      the spellings to read
     * @param reporter  where the problems are reported
     * @return the declared ids, empty when the object declares none
     */
    private static Set<String> attachmentIds(String property, JsonObject condition, java.util.List<String> keys,
                                             Reporter reporter) {
        Set<String> ids = null;
        for (String key : keys) {
            JsonElement element = condition.get(key);
            if (element == null || element.isJsonNull()) {
                continue;
            }
            for (String unusable : AttachmentIdCondition.unusable(element)) {
                warn(reporter, property, "The '" + WHEN + "." + key + "' of an entry of '" + property + "' names '"
                        + unusable + "', which is not an attachment id; expected 'namespace:path' such as"
                        + " 'arg_pack:extended_mag_1' (for tag groups use '" + SUPPORTS_GROUPS + "')");
            }
            ids = union(ids, AttachmentIdCondition.read(element));
        }
        return ids == null ? Set.of() : ids;
    }

    /**
     * Reads the {@code random} key of a {@code when} object.
     *
     * @param property the audio array being read, for diagnostics
     * @param element  the authored value, may be {@code null}
     * @param reporter where the problems are reported
     * @return {@code true} only for a JSON {@code true}; anything else is not a random candidate
     */
    private static boolean readRandomFlag(String property, JsonElement element, Reporter reporter) {
        if (element == null || element.isJsonNull()) {
            return false;
        }
        if (!JsonValues.isBoolean(element)) {
            warn(reporter, property, "The '" + WHEN + "." + RANDOM + "' of an entry of '" + property + "' must be true"
                    + " or false but found " + JsonValues.describeType(element) + "; the entry is not a random"
                    + " candidate");
            return false;
        }
        return element.getAsBoolean();
    }

    /**
     * @param current the groups gathered so far, may be {@code null}
     * @param more    the groups of one more item
     * @return both sets together, or {@code null} when neither declares a group
     */
    private static Set<String> union(Set<String> current, Set<String> more) {
        if (more == null || more.isEmpty()) {
            return current;
        }
        if (current == null || current.isEmpty()) {
            return more;
        }
        java.util.Set<String> combined = new java.util.LinkedHashSet<>(current);
        combined.addAll(more);
        return Set.copyOf(combined);
    }

    /**
     * @param condition a {@code when} object
     * @return its exclusion element, read from whichever of the two documented spellings it declares
     */
    private static JsonElement excluded(JsonObject condition) {
        JsonElement declared = condition.get(EXCLUDES_GROUPS);
        return declared != null ? declared : condition.get(EXCLUDES_GROUPS_ALTERNATE);
    }

    /**
     * @param property the array being read, for diagnostics
     * @param object   one entry
     * @param reporter where the problems are reported
     * @return the entry's samples: the single {@code sound} and then the {@code sounds} array, invalid ones dropped
     */
    private static List<ResourceId> variants(String property, JsonObject object, Reporter reporter) {
        List<ResourceId> variants = new ArrayList<>(4);
        JsonElement single = object.get(SOUND);
        if (JsonValues.isString(single)) {
            ResourceId id = identifier(property, single.getAsString(), reporter);
            if (id != null) {
                variants.add(id);
            }
        }
        JsonElement many = object.get(SOUNDS);
        if (many != null && many.isJsonArray()) {
            for (JsonElement element : many.getAsJsonArray()) {
                if (!JsonValues.isString(element)) {
                    warn(reporter, property, "A 'sounds' entry of '" + property + "' is not a string and is ignored");
                    continue;
                }
                ResourceId id = identifier(property, element.getAsString(), reporter);
                if (id != null && !variants.contains(id)) {
                    variants.add(id);
                }
            }
        }
        return variants;
    }

    /**
     * Reads {@code randomized_pitch}. A value above {@code 1} is read as a percentage ({@code 5.0} means +-5 %), a value
     * in {@code 0..1} as the relative fraction the sound engine already uses; {@link WeaponSoundSet} clamps the result.
     *
     * @param object one entry
     * @return the relative pitch spread of one playback
     */
    private static float pitchVariation(JsonObject object) {
        double declared = finite(object, RANDOMIZED_PITCH, 0.0);
        double fraction = declared > 1.0 ? declared / 100.0 : declared;
        return (float) Math.max(0.0, Math.min(WeaponSoundSet.MAX_VARIATION, fraction));
    }

    private static ResourceId identifier(String property, String raw, Reporter reporter) {
        ResourceId.Result parsed = ResourceId.tryParse(raw);
        if (!parsed.isValid()) {
            warn(reporter, property, "An entry of '" + property + "' names '" + raw + "', which is not a usable sound"
                    + " identifier; it is ignored");
            return null;
        }
        return parsed.id();
    }

    private static double finite(JsonObject object, String property, double fallback) {
        JsonElement element = object.get(property);
        if (element == null) {
            return fallback;
        }
        Double value = JsonValues.asDouble(element);
        return value == null || !Double.isFinite(value) ? fallback : value;
    }

    /**
     * @param definition the weapon being read, never {@code null}
     * @return a reporter that logs each finding once per weapon and property
     */
    private static Reporter reporterFor(WeaponDefinition definition) {
        String identity = (definition.authoritativeId() != null ? definition.authoritativeId()
                : definition.fileIdentity()).asString().toLowerCase(Locale.ROOT);
        return (property, message) -> {
            if (REPORTED.add(identity + "#" + property)) {
                Constants.LOG.warn("[ARG] {}", message);
            }
        };
    }

    private static void warn(Reporter reporter, String property, String message) {
        if (reporter != null) {
            reporter.warn(property, message);
        }
    }

    /** Forgets the reported problems; called on a resource reload. */
    public static void invalidate() {
        REPORTED.clear();
    }
}
