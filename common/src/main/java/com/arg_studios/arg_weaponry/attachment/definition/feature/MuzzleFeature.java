package com.arg_studios.arg_weaponry.attachment.definition.feature;

import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsonValues;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The {@code muzzles} feature: what an attachment on the muzzle does to the weapon it is fitted to.
 *
 * <p>Authored exactly as a creator writes it:</p>
 * <pre>
 * {
 *   "feature_type": "muzzles",
 *   "suppressor": true,
 *   "show_muzzle_flash": false,
 *   "use_suppressor_sound": true,
 *   "tracers": { "visible": true },
 *   "modifiers": {
 *     "damage_multiplier": 0.92,
 *     "recoil_multiplier": 0.9,
 *     "spread_multiplier": 1.2,
 *     "range_multiplier": 0.95
 *   }
 * }
 * </pre>
 *
 * <h2>The category is data, the behaviour is this feature</h2>
 * <p>Nothing here knows the word {@code muzzle}. An attachment is a muzzle device because it declares this feature, not
 * because its {@code attachment_category} is one particular string - a {@code tactical_device}, a {@code custom_barrel} or
 * any other category a pack invents carries exactly the same behaviour by declaring {@code "feature_type": "muzzles"}.
 * That is what keeps the category system free of per-category Java branches: categories organise the screen and the
 * connector rule, and features describe gameplay.</p>
 *
 * <h2>Every property is optional</h2>
 * <p>A bare {@code {"feature_type": "muzzles"}} is valid and changes nothing: the flags default to the weapon's own
 * behaviour ({@code suppressor = false}, {@code show_muzzle_flash = true}, {@code use_suppressor_sound = false},
 * {@code tracers.visible = true}), no muzzle-flash bone is claimed and every multiplier defaults to {@code 1.0}. A malformed
 * value is reported once and replaced by that same default, so a typo can never silently remove a weapon's flash or silence
 * its tracers.</p>
 *
 * <h2>Where the flash comes from</h2>
 * <p>{@code use_muzzle_flash_bone} (one bone) and {@code bones} (up to {@value #MAX_FLASH_BONES}) let a device say "the flash
 * of this weapon belongs on <em>my</em> muzzle". The names are looked up in the <strong>attachment's</strong> own model, at the
 * bone's fully transformed position inside the weapon's hierarchy - the mount, the connector alignment and every authored
 * bone transform above it. A device that names none, or names a bone its model does not contain, leaves the weapon's own
 * {@code muzzle_flash} configuration exactly as authored.</p>
 *
 * <p>Pure data: no Minecraft type, no registry lookup and no gameplay. {@code MuzzleProfile} folds the installed features
 * into the effective values and the firing path applies them, which is what keeps this record parseable and testable
 * headlessly.</p>
 *
 * @param suppressor         whether the device silences the weapon
 * @param showMuzzleFlash    whether the weapon's own muzzle flash stays visible while this device is fitted
 * @param useSuppressorSound whether a silencer should prefer a suppressed firing sound
 * @param tracersVisible     whether the weapon's tracers stay visible while this device is fitted
 * @param muzzleFlashBones   the bones of this attachment's model that may carry the muzzle flash, in declared order
 * @param damageMultiplier   multiplier on the weapon's damage
 * @param recoilMultiplier   multiplier on the weapon's recoil
 * @param spreadMultiplier   multiplier on the weapon's spread
 * @param rangeMultiplier    multiplier on the weapon's range
 * @param source             the authored object
 */
public record MuzzleFeature(boolean suppressor, boolean showMuzzleFlash, boolean useSuppressorSound,
                            boolean tracersVisible, List<String> muzzleFlashBones, double damageMultiplier,
                            double recoilMultiplier, double spreadMultiplier, double rangeMultiplier, JsonObject source)
        implements AttachmentFeature {

    /** The documented {@code feature_type} value. */
    public static final String TYPE = "muzzles";

    /** Every property this feature accepts. */
    public static final Set<String> KEYS = Set.of("feature_type", "suppressor", "show_muzzle_flash",
            "use_suppressor_sound", "tracers", "use_muzzle_flash_bone", "bones", "modifiers");

    /** The properties of the {@code tracers} object. */
    public static final Set<String> TRACER_KEYS = Set.of("visible");

    /** The properties of the {@code modifiers} object. */
    public static final Set<String> MODIFIER_KEYS =
            Set.of("damage_multiplier", "recoil_multiplier", "spread_multiplier", "range_multiplier");

    /** The most muzzle-flash bones one device may claim; the same bound the weapon schema documents. */
    public static final int MAX_FLASH_BONES = 10;

    /** The value a multiplier takes when a definition does not declare it: the weapon is left exactly as it is. */
    public static final double DEFAULT_MULTIPLIER = 1.0;

    /** The smallest accepted multiplier: a multiplier of zero would delete a statistic instead of modifying it. */
    public static final double MIN_MULTIPLIER = 0.05;

    /** The largest accepted multiplier, so a typo cannot turn a rifle into a one-shot weapon. */
    public static final double MAX_MULTIPLIER = 10.0;

    public MuzzleFeature {
        muzzleFlashBones = flashBones(muzzleFlashBones);
        damageMultiplier = multiplier(damageMultiplier);
        recoilMultiplier = multiplier(recoilMultiplier);
        spreadMultiplier = multiplier(spreadMultiplier);
        rangeMultiplier = multiplier(rangeMultiplier);
        if (source == null) {
            throw new IllegalArgumentException("A muzzles feature must keep its authored object");
        }
    }

    @Override
    public String type() {
        return TYPE;
    }

    /** @return whether this device silences the weapon. */
    public boolean suppressed() {
        return suppressor;
    }

    /**
     * Parses one {@code muzzles} object.
     *
     * @param json    the authored object
     * @param context where it came from
     * @param report  the report to collect findings in
     * @return the feature, never {@code null}: every property has a documented default
     */
    public static MuzzleFeature parse(JsonObject json, FeatureContext context, ValidationReport report) {
        for (String key : json.keySet()) {
            if (!KEYS.contains(key)) {
                context.warn(report, key, "The '" + TYPE + "' feature does not know the property '" + key
                        + "' and ignores it");
            }
        }

        boolean suppressor = readFlag(json, "suppressor", false, context, report);
        boolean showFlash = readFlag(json, "show_muzzle_flash", true, context, report);
        boolean useSuppressorSound = readFlag(json, "use_suppressor_sound", false, context, report);

        boolean tracersVisible = true;
        JsonElement tracers = json.get("tracers");
        if (tracers != null) {
            if (tracers.isJsonObject()) {
                JsonObject object = tracers.getAsJsonObject();
                FeatureContext nested = context.nested("tracers");
                warnUnknownKeys(object, TRACER_KEYS, nested, report);
                tracersVisible = readFlag(object, "visible", true, nested, report);
            } else {
                context.warn(report, "tracers", "The 'tracers' property must be an object such as"
                        + " {\"visible\": true}; the weapon's own tracers are left as they are");
            }
        }

        List<String> flashBones = new ArrayList<>(2);
        JsonElement single = json.get("use_muzzle_flash_bone");
        if (single != null) {
            if (JsonValues.isString(single) && !single.getAsString().isBlank()) {
                flashBones.add(single.getAsString().trim());
            } else {
                context.warn(report, "use_muzzle_flash_bone", "The muzzle-flash bone must be a non-empty bone name;"
                        + " the weapon's own flash bone is used instead");
            }
        }
        JsonElement many = json.get("bones");
        if (many != null) {
            if (many.isJsonArray()) {
                for (JsonElement element : many.getAsJsonArray()) {
                    if (JsonValues.isString(element) && !element.getAsString().isBlank()) {
                        flashBones.add(element.getAsString().trim());
                    } else {
                        context.warn(report, "bones", "Every entry of 'bones' must be a non-empty bone name; '"
                                + String.valueOf(element) + "' is ignored");
                    }
                }
            } else if (JsonValues.isString(many) && !many.getAsString().isBlank()) {
                // Tolerant: one name is a list of one.
                flashBones.add(many.getAsString().trim());
            } else {
                context.warn(report, "bones", "The 'bones' property must be an array of bone names; the weapon's own"
                        + " muzzle-flash bones are used instead");
            }
        }
        List<String> distinct = distinct(flashBones);
        if (distinct.size() > MAX_FLASH_BONES) {
            context.warn(report, "bones", "A device may claim at most " + MAX_FLASH_BONES + " muzzle-flash bones; the"
                    + " extra " + (distinct.size() - MAX_FLASH_BONES) + " are ignored");
            distinct = List.copyOf(distinct.subList(0, MAX_FLASH_BONES));
        }

        double damage = DEFAULT_MULTIPLIER;
        double recoil = DEFAULT_MULTIPLIER;
        double spread = DEFAULT_MULTIPLIER;
        double range = DEFAULT_MULTIPLIER;
        JsonElement modifiers = json.get("modifiers");
        if (modifiers != null) {
            if (modifiers.isJsonObject()) {
                JsonObject object = modifiers.getAsJsonObject();
                FeatureContext nested = context.nested("modifiers");
                warnUnknownKeys(object, MODIFIER_KEYS, nested, report);
                damage = readMultiplier(object, "damage_multiplier", nested, report);
                recoil = readMultiplier(object, "recoil_multiplier", nested, report);
                spread = readMultiplier(object, "spread_multiplier", nested, report);
                range = readMultiplier(object, "range_multiplier", nested, report);
            } else {
                context.warn(report, "modifiers", "The 'modifiers' property must be an object; every multiplier"
                        + " keeps its default of " + DEFAULT_MULTIPLIER);
            }
        }

        return new MuzzleFeature(suppressor, showFlash, useSuppressorSound, tracersVisible, distinct, damage, recoil,
                spread, range, json.deepCopy());
    }

    /**
     * @param json     an object
     * @param property a boolean property
     * @param fallback the value used when the property is absent or malformed
     * @param context  where the object came from
     * @param report   the report to collect findings in
     * @return the declared flag, or the fallback
     */
    private static boolean readFlag(JsonObject json, String property, boolean fallback, FeatureContext context,
                                    ValidationReport report) {
        JsonElement element = json.get(property);
        if (element == null) {
            return fallback;
        }
        if (JsonValues.isBoolean(element)) {
            return element.getAsBoolean();
        }
        context.warn(report, property, "The '" + property + "' property must be true or false; it is treated as "
                + fallback);
        return fallback;
    }

    /**
     * @param json     the {@code modifiers} object
     * @param property a multiplier property
     * @param context  where the object came from
     * @param report   the report to collect findings in
     * @return the declared multiplier, or {@link #DEFAULT_MULTIPLIER}
     */
    private static double readMultiplier(JsonObject json, String property, FeatureContext context,
                                         ValidationReport report) {
        JsonElement element = json.get(property);
        if (element == null) {
            return DEFAULT_MULTIPLIER;
        }
        Double declared = JsonValues.asDouble(element);
        if (declared == null || !Double.isFinite(declared) || declared < MIN_MULTIPLIER
                || declared > MAX_MULTIPLIER) {
            context.warn(report, property, "The '" + property + "' must be a number between " + MIN_MULTIPLIER
                    + " and " + MAX_MULTIPLIER + "; " + DEFAULT_MULTIPLIER + " is used instead");
            return DEFAULT_MULTIPLIER;
        }
        return declared;
    }

    private static void warnUnknownKeys(JsonObject object, Set<String> known, FeatureContext context,
                                        ValidationReport report) {
        for (String key : object.keySet()) {
            if (!known.contains(key)) {
                context.warn(report, key, "The '" + TYPE + "' feature does not know the property '" + key
                        + "' and ignores it");
            }
        }
    }

    /**
     * @param value a configured multiplier
     * @return the value clamped into {@code [MIN_MULTIPLIER, MAX_MULTIPLIER]}, and {@link #DEFAULT_MULTIPLIER} when it is
     *         not a finite number
     */
    private static double multiplier(double value) {
        if (!Double.isFinite(value)) {
            return DEFAULT_MULTIPLIER;
        }
        return Math.max(MIN_MULTIPLIER, Math.min(MAX_MULTIPLIER, value));
    }

    /**
     * @param bones the declared flash bones, may be {@code null}
     * @return the non-blank names, without duplicates and without the cap applied
     */
    private static List<String> distinct(List<String> bones) {
        if (bones == null || bones.isEmpty()) {
            return List.of();
        }
        List<String> distinct = new ArrayList<>(bones.size());
        for (String bone : bones) {
            if (bone != null && !bone.isBlank() && !distinct.contains(bone.trim())) {
                distinct.add(bone.trim());
            }
        }
        return List.copyOf(distinct);
    }

    /**
     * @param bones the declared flash bones, may be {@code null}
     * @return the names, deduplicated and capped at {@link #MAX_FLASH_BONES}
     */
    private static List<String> flashBones(List<String> bones) {
        List<String> distinct = distinct(bones);
        return distinct.size() <= MAX_FLASH_BONES ? distinct : List.copyOf(distinct.subList(0, MAX_FLASH_BONES));
    }
}
