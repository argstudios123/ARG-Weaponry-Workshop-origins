package com.arg_studios.arg_weaponry.weapon.audio;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.attachment.group.AttachmentGroups;
import com.arg_studios.arg_weaponry.json.JsonValues;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The weapon's generic conditional firing sounds, i.e. the {@code sound} advanced feature.
 *
 * <p>Authored inside the weapon document, next to the other advanced features:</p>
 * <pre>
 * {
 *   "feature_type": "sound",
 *   "fire_sounds": [
 *     {
 *       "sound": "arg_pack:dmr_suppressed.fire",
 *       "volume": 2.2,
 *       "randomized_pitch": 5.0,
 *       "when": { "supports_attachment_tag_groups": "arg_muzzle_default" }
 *     }
 *   ]
 * }
 * </pre>
 *
 * <h2>What a condition means</h2>
 * <p>{@code when.supports_attachment_tag_groups} asks whether an attachment that declares that group is <strong>fitted to
 * the weapon right now</strong>. It is therefore evaluated against the installed tree's groups (see
 * {@code MuzzleProfiles#groupsOf}), not against the weapon's {@code supported_attachment_tag_groups}: "supports" describes
 * the weapon's <em>current</em> configuration, which is what decides how the shot sounds. A weapon with nothing fitted
 * matches no condition and keeps its normal firing sound, which is the documented fallback.</p>
 *
 * <h2>Why it is parsed on demand</h2>
 * <p>The document is already parsed and retained by {@link WeaponDefinition#source()}, the array is tiny, and reading it per
 * shot keeps the weapon record - and its six convenience constructors - untouched. A shot happens at most a few dozen times
 * per second, which is nothing next to the raycast it accompanies.</p>
 *
 * <p>Pure apart from its diagnostics: no Minecraft type, no registry, no playback.</p>
 */
public final class FireSoundRules {

    /** The {@code feature_type} this class reads. */
    public static final String FEATURE_TYPE = "sound";

    /** The array of conditional firing sounds. */
    public static final String FIRE_SOUNDS = "fire_sounds";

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

    /** The one condition key this build evaluates. */
    public static final String SUPPORTS_GROUPS = "supports_attachment_tag_groups";

    /** Problems already reported, so a broken document is explained once instead of once per shot. */
    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    private final List<Rule> rules;

    private FireSoundRules(List<Rule> rules) {
        this.rules = List.copyOf(rules);
    }

    /** @return the rules of a weapon that declares none. */
    public static FireSoundRules none() {
        return new FireSoundRules(List.of());
    }

    /**
     * Reads the {@code sound} feature of one weapon.
     *
     * @param definition the weapon definition, may be {@code null}
     * @return the rules, never {@code null}; empty when the weapon declares no conditional firing sound
     */
    public static FireSoundRules of(WeaponDefinition definition) {
        if (definition == null || definition.source() == null) {
            return none();
        }
        JsonElement features = definition.source().get("advanced_features");
        if (features == null || !features.isJsonArray()) {
            return none();
        }
        List<Rule> rules = new ArrayList<>(2);
        for (JsonElement entry : features.getAsJsonArray()) {
            if (!entry.isJsonObject()) {
                continue;
            }
            JsonObject feature = entry.getAsJsonObject();
            JsonElement type = feature.get("feature_type");
            if (type == null || !type.isJsonPrimitive() || !type.getAsJsonPrimitive().isString()
                    || !FEATURE_TYPE.equalsIgnoreCase(type.getAsString().trim())) {
                continue;
            }
            JsonElement sounds = feature.get(FIRE_SOUNDS);
            if (sounds == null || !sounds.isJsonArray()) {
                report(definition, "fire_sounds", "The 'sound' feature of weapon '" + definition.name()
                        + "' declares no 'fire_sounds' array; it contributes nothing");
                continue;
            }
            for (JsonElement soundEntry : sounds.getAsJsonArray()) {
                Rule rule = parseRule(definition, soundEntry);
                if (rule != null) {
                    rules.add(rule);
                }
            }
        }
        return rules.isEmpty() ? none() : new FireSoundRules(rules);
    }

    /** @return the declared rules, in declaration order. */
    public List<Rule> rules() {
        return rules;
    }

    /** @return whether the weapon declares no conditional firing sound. */
    public boolean isEmpty() {
        return rules.isEmpty();
    }

    /**
     * The first rule whose condition matches the fitted attachments. An entry without a condition always matches, which is
     * how a pack declares an unconditional alternative sound.
     *
     * @param equippedGroups the groups of the currently installed attachments, may be {@code null}
     * @return the sound to play, or {@code null} when no rule matches
     */
    public WeaponSoundSet select(Set<String> equippedGroups) {
        for (Rule rule : rules) {
            if (rule.matches(equippedGroups)) {
                return rule.set();
            }
        }
        return null;
    }

    /** Forgets the reported problems; called on a resource reload. */
    public static void invalidate() {
        REPORTED.clear();
    }

    /**
     * One conditional firing sound.
     *
     * @param set            the samples and their tuning
     * @param requiredGroups the attachment groups one of which must be fitted, empty for "always"
     */
    public record Rule(WeaponSoundSet set, Set<String> requiredGroups) {

        public Rule {
            requiredGroups = requiredGroups == null ? Set.of() : Set.copyOf(requiredGroups);
            if (set == null) {
                throw new IllegalArgumentException("A fire sound rule needs a sound set");
            }
        }

        /**
         * @param equippedGroups the groups of the installed attachments, may be {@code null}
         * @return whether this rule applies to that configuration
         */
        public boolean matches(Set<String> equippedGroups) {
            return requiredGroups.isEmpty() || AttachmentGroups.intersects(requiredGroups, equippedGroups);
        }
    }

    private static Rule parseRule(WeaponDefinition definition, JsonElement entry) {
        if (!entry.isJsonObject()) {
            report(definition, "fire_sounds.entry", "A 'fire_sounds' entry of weapon '" + definition.name()
                    + "' is not an object and is ignored");
            return null;
        }
        JsonObject object = entry.getAsJsonObject();
        List<ResourceId> variants = variants(definition, object);
        if (variants.isEmpty()) {
            report(definition, "fire_sounds.sound", "A 'fire_sounds' entry of weapon '" + definition.name()
                    + "' declares no usable 'sound' or 'sounds' and is ignored");
            return null;
        }
        float volume = (float) finite(object, VOLUME, 1.0);
        float pitchVariation = pitchVariation(object);
        Set<String> groups = requiredGroups(object);
        WeaponSoundSet set = new WeaponSoundSet(variants, volume, 1.0F, pitchVariation, 0.0F);
        return new Rule(set, groups);
    }

    /**
     * @param object a {@code fire_sounds} entry
     * @return its samples, either the single {@code sound} or the {@code sounds} array; invalid identifiers are dropped
     */
    private static List<ResourceId> variants(WeaponDefinition definition, JsonObject object) {
        List<ResourceId> variants = new ArrayList<>(4);
        JsonElement single = object.get(SOUND);
        if (JsonValues.isString(single)) {
            ResourceId id = identifier(definition, single.getAsString());
            if (id != null) {
                variants.add(id);
            }
        }
        JsonElement many = object.get(SOUNDS);
        if (many != null && many.isJsonArray()) {
            for (JsonElement element : many.getAsJsonArray()) {
                if (JsonValues.isString(element)) {
                    ResourceId id = identifier(definition, element.getAsString());
                    if (id != null && !variants.contains(id)) {
                        variants.add(id);
                    }
                }
            }
        }
        return variants;
    }

    /**
     * Reads {@code randomized_pitch}. A value above {@code 1} is read as a percentage ({@code 5.0} means ±5 %), a value in
     * {@code 0..1} as the relative fraction the sound engine already uses; {@link WeaponSoundSet} clamps the result.
     *
     * @param object a {@code fire_sounds} entry
     * @return the relative pitch spread of one playback
     */
    private static float pitchVariation(JsonObject object) {
        double declared = finite(object, RANDOMIZED_PITCH, 0.0);
        double fraction = declared > 1.0 ? declared / 100.0 : declared;
        return (float) Math.max(0.0, Math.min(WeaponSoundSet.MAX_VARIATION, fraction));
    }

    /**
     * @param object a {@code fire_sounds} entry
     * @return the attachment groups its {@code when} condition requires, empty when it declares none
     */
    private static Set<String> requiredGroups(JsonObject object) {
        JsonElement when = object.get(WHEN);
        if (when == null || !when.isJsonObject()) {
            return Set.of();
        }
        JsonElement condition = when.getAsJsonObject().get(SUPPORTS_GROUPS);
        if (condition == null) {
            return Set.of();
        }
        Set<String> groups = new LinkedHashSet<>();
        if (JsonValues.isString(condition)) {
            String group = AttachmentGroups.tryParse(condition.getAsString());
            if (group != null) {
                groups.add(group);
            }
        } else if (condition.isJsonArray()) {
            for (JsonElement element : condition.getAsJsonArray()) {
                if (JsonValues.isString(element)) {
                    String group = AttachmentGroups.tryParse(element.getAsString());
                    if (group != null) {
                        groups.add(group);
                    }
                }
            }
        }
        return groups;
    }

    private static ResourceId identifier(WeaponDefinition definition, String raw) {
        ResourceId.Result parsed = ResourceId.tryParse(raw);
        if (!parsed.isValid()) {
            report(definition, "fire_sounds.sound", "A 'fire_sounds' entry of weapon '" + definition.name()
                    + "' names '" + raw + "', which is not a usable sound identifier; it is ignored");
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

    private static void report(WeaponDefinition definition, String key, String message) {
        String identity = (definition.authoritativeId() != null ? definition.authoritativeId()
                : definition.fileIdentity()).asString().toLowerCase(Locale.ROOT) + "#" + key;
        if (REPORTED.add(identity)) {
            Constants.LOG.warn("[ARG] {}", message);
        }
    }
}
