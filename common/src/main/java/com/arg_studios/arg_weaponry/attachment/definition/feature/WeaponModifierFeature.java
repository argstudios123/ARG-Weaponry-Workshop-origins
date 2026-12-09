package com.arg_studios.arg_weaponry.attachment.definition.feature;

import com.arg_studios.arg_weaponry.attachment.modifier.ModifierKey;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsonValues;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.EnumMap;
import java.util.Map;

/**
 * The {@code weapon_modifiers} feature: the statistics one attachment changes on the weapon it is fitted to.
 *
 * <p>Authored in either of the two shapes packs use - the keys beside {@code feature_type}, or wrapped in a {@code modifiers}
 * object - and both may even appear in one feature:</p>
 * <pre>
 * { "feature_type": "weapon_modifiers", "modifiers": { "recoil_multiplier": 0.9, "aim_speed": 0.95 } }
 * { "feature_type": "weapon_modifiers", "damage_multiplier": 0.92 }
 * </pre>
 *
 * <p>Every key is optional and defaults to {@code 1.0}, so a bare feature changes nothing. Which keys exist is
 * {@link ModifierKey}'s business: this class only reads them, reports the ones it does not know once, and clamps what it does
 * read into a usable range. Nothing here knows a category, so a grip, a muzzle device, a scope or a stock a pack invents
 * tomorrow all modify the weapon through this one feature.</p>
 *
 * <p>Pure data: {@code WeaponModifiers} folds the installed features and the gameplay reads the result.</p>
 *
 * @param modifiers the declared multipliers, keyed by statistic; only the ones the pack declared
 * @param source    the authored object
 */
public record WeaponModifierFeature(Map<ModifierKey, Double> modifiers, JsonObject source)
        implements AttachmentFeature {

    /** The documented {@code feature_type} value. */
    public static final String TYPE = "weapon_modifiers";

    /** Every accepted property, for the unknown-key warning. */
    public static final java.util.Set<String> KEYS = keys();

    public WeaponModifierFeature {
        modifiers = modifiers == null ? Map.of() : Map.copyOf(modifiers);
        if (source == null) {
            throw new IllegalArgumentException("A weapon_modifiers feature must keep its authored object");
        }
    }

    @Override
    public String type() {
        return TYPE;
    }

    /**
     * @param key a statistic
     * @return the declared multiplier, or {@link ModifierKey#DEFAULT} when the pack left it out
     */
    public double value(ModifierKey key) {
        return modifiers.getOrDefault(key, ModifierKey.DEFAULT);
    }

    /**
     * Parses one {@code weapon_modifiers} object.
     *
     * @param json    the authored object
     * @param context where it came from
     * @param report  the report to collect findings in
     * @return the feature, never {@code null}: every key is optional
     */
    public static WeaponModifierFeature parse(JsonObject json, FeatureContext context, ValidationReport report) {
        Map<ModifierKey, Double> modifiers = new EnumMap<>(ModifierKey.class);
        for (String key : json.keySet()) {
            if (!KEYS.contains(key) && !"modifiers".equals(key)) {
                context.warn(report, key, "The '" + TYPE + "' feature does not know the property '" + key
                        + "' and ignores it");
            }
        }
        JsonElement nested = json.get("modifiers");
        if (nested != null) {
            if (nested.isJsonObject()) {
                read(nested.getAsJsonObject(), context.nested("modifiers"), report, modifiers);
            } else {
                context.warn(report, "modifiers", "The 'modifiers' property must be an object of multipliers"
                        + " such as {\"recoil_multiplier\": 0.9}; it is ignored");
            }
        }
        // The direct shape is read after the nested one, so a feature that declares both keeps the value written beside
        // feature_type when the two disagree.
        read(json, context, report, modifiers);
        return new WeaponModifierFeature(modifiers, json);
    }

    private static void read(JsonObject object, FeatureContext context, ValidationReport report,
                             Map<ModifierKey, Double> into) {
        for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
            ModifierKey key = ModifierKey.of(entry.getKey()).orElse(null);
            if (key == null || !JsonValues.isNumber(entry.getValue())) {
                continue;
            }
            double declared = entry.getValue().getAsDouble();
            double value = ModifierKey.sanitise(declared);
            if (value != declared) {
                context.warn(report, entry.getKey(), "A multiplier of '" + declared + "' is outside "
                        + ModifierKey.MIN + ".." + ModifierKey.MAX + " and is clamped to " + value);
            }
            into.put(key, value);
        }
    }

    private static java.util.Set<String> keys() {
        java.util.Set<String> keys = new java.util.LinkedHashSet<>();
        keys.add("feature_type");
        keys.add("modifiers");
        for (ModifierKey key : ModifierKey.ALL) {
            keys.add(key.key());
        }
        keys.add("aim_speed");
        return java.util.Set.copyOf(keys);
    }
}
