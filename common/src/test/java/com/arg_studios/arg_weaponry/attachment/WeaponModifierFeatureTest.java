package com.arg_studios.arg_weaponry.attachment;

import com.arg_studios.arg_weaponry.attachment.definition.feature.FeatureContext;
import com.arg_studios.arg_weaponry.attachment.definition.feature.WeaponModifierFeature;
import com.arg_studios.arg_weaponry.attachment.modifier.ModifierKey;
import com.arg_studios.arg_weaponry.attachment.modifier.WeaponModifiers;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The {@code weapon_modifiers} feature: both authored shapes, the documented keys and their alias, the neutral default and the
 * multiplicative fold of several attachments.
 */
class WeaponModifierFeatureTest {

    @Test
    void theKeysWrittenBesideTheFeatureAreRead() {
        WeaponModifierFeature feature = parse("""
                {"feature_type": "weapon_modifiers", "damage_multiplier": 0.92,
                 "recoil_multiplier": 0.9, "spread_multiplier": 1.2}
                """);

        assertEquals(0.92, feature.value(ModifierKey.DAMAGE), 1.0e-9);
        assertEquals(0.9, feature.value(ModifierKey.RECOIL), 1.0e-9);
        assertEquals(1.2, feature.value(ModifierKey.SPREAD), 1.0e-9);
        assertEquals(ModifierKey.DEFAULT, feature.value(ModifierKey.RANGE), "an undeclared key changes nothing");
    }

    @Test
    void theKeysNestedInModifiersAreReadToo() {
        WeaponModifierFeature feature = parse("""
                {"feature_type": "weapon_modifiers", "modifiers": {
                   "recoil_multiplier": 0.9, "horizontal_recoil_multiplier": 0.9,
                   "spread_multiplier": 1.2, "aim_speed_multiplier": 0.95}}
                """);

        assertEquals(0.9, feature.value(ModifierKey.RECOIL), 1.0e-9);
        assertEquals(0.9, feature.value(ModifierKey.HORIZONTAL_RECOIL), 1.0e-9);
        assertEquals(1.2, feature.value(ModifierKey.SPREAD), 1.0e-9);
        assertEquals(0.95, feature.value(ModifierKey.AIM_SPEED), 1.0e-9);
    }

    @Test
    void aimSpeedIsAnAliasOfAimSpeedMultiplier() {
        WeaponModifierFeature feature = parse("""
                {"feature_type": "weapon_modifiers", "modifiers": {"aim_speed": 0.95}}
                """);

        assertEquals(0.95, feature.value(ModifierKey.AIM_SPEED), 1.0e-9);
        assertEquals(ModifierKey.AIM_SPEED, ModifierKey.of("aim_speed").orElseThrow());
        assertEquals(ModifierKey.AIM_SPEED, ModifierKey.of("AIM_SPEED_MULTIPLIER").orElseThrow());
        assertTrue(ModifierKey.of("not_a_modifier").isEmpty());
    }

    @Test
    void aBareFeatureChangesNothingAndOutOfRangeValuesAreClamped() {
        WeaponModifierFeature bare = parse("{\"feature_type\": \"weapon_modifiers\"}");
        for (ModifierKey key : ModifierKey.ALL) {
            assertEquals(ModifierKey.DEFAULT, bare.value(key), 1.0e-9, key.key());
        }

        WeaponModifierFeature clamped = parse("""
                {"feature_type": "weapon_modifiers", "damage_multiplier": 0.0, "recoil_multiplier": 99}
                """);
        assertEquals(ModifierKey.MIN, clamped.value(ModifierKey.DAMAGE), 1.0e-9);
        assertEquals(ModifierKey.MAX, clamped.value(ModifierKey.RECOIL), 1.0e-9);
    }

    @Test
    void installedAttachmentsStackMultiplicatively() {
        WeaponModifierFeature grip = parse("""
                {"feature_type": "weapon_modifiers", "modifiers": {"recoil_multiplier": 0.9,
                 "horizontal_recoil_multiplier": 0.9, "spread_multiplier": 1.2, "aim_speed": 0.95}}
                """);
        WeaponModifierFeature muzzle = parse("""
                {"feature_type": "weapon_modifiers", "modifiers": {"recoil_multiplier": 0.9,
                 "damage_multiplier": 0.92, "spread_multiplier": 1.2}}
                """);

        WeaponModifiers folded = WeaponModifiers.NONE
                .with(grip)
                .with(muzzle);

        assertEquals(0.81, folded.recoil(), 1.0e-9, "two ten-percent reductions leave 0.81");
        assertEquals(0.9, folded.horizontalRecoil(), 1.0e-9);
        assertEquals(1.44, folded.spread(), 1.0e-9);
        assertEquals(0.92, folded.damage(), 1.0e-9);
        assertEquals(0.95, folded.aimSpeed(), 1.0e-9);
        assertEquals(ModifierKey.DEFAULT, WeaponModifiers.NONE.damage(), 1.0e-9, "nothing fitted changes nothing");
    }

    @Test
    void aBiggerMultiplierIsAnImprovementOnlyWhereMoreIsBetter() {
        assertTrue(ModifierKey.RECOIL.lowerIsBetter());
        assertTrue(ModifierKey.HORIZONTAL_RECOIL.lowerIsBetter());
        assertTrue(ModifierKey.SPREAD.lowerIsBetter());
        assertFalse(ModifierKey.DAMAGE.lowerIsBetter());
        assertFalse(ModifierKey.RANGE.lowerIsBetter());
        assertFalse(ModifierKey.AIM_SPEED.lowerIsBetter());
    }

    private static WeaponModifierFeature parse(String json) {
        return WeaponModifierFeature.parse(object(json), new FeatureContext("arg_pack", "attachment.json", "$"),
                new ValidationReport());
    }

    private static JsonObject object(String json) {
        try {
            return JsoncReader.parse(json).getAsJsonObject();
        } catch (JsoncReader.JsoncException exception) {
            throw new AssertionError("the test document is not valid JSONC: " + exception.describe(), exception);
        }
    }
}
