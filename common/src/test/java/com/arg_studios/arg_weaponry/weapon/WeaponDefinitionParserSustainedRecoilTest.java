package com.arg_studios.arg_weaponry.weapon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Both spellings of the sustained block are accepted, because existing packs use both and neither may be rewritten.
 *
 * <p>The user-facing schema is the lowercase {@code sustained_firing_recoil}; the older shipped weapons use
 * {@code sustained_firing_Recoil}. They describe the same values, including {@code aiming_modifier}.</p>
 */
class WeaponDefinitionParserSustainedRecoilTest {

    private static final String VALUES = """
            {
              "positionZCap": 0.32,
              "positionZIncrement": 0.05,
              "pitchIncrement": -0.04,
              "positionYIncrement": 0.3,
              "aiming_modifier": 0.5,
              "sustained_recoil_global_strength": 0.8
            }
            """;

    @Test
    void theLowercaseSchemaKeyIsReadWithoutChangingAValue() {
        WeaponDefinition.SustainedRecoil block = read("{\"sustained_firing_recoil\":" + VALUES + "}");

        assertValues(block);
    }

    @Test
    void theLegacyCamelCaseKeyStillReadsTheSameValues() {
        WeaponDefinition.SustainedRecoil block = read("{\"sustained_firing_Recoil\":" + VALUES + "}");

        assertValues(block);
    }

    @Test
    void anAbsentBlockStaysAbsent() {
        assertNull(read("{}"));
    }

    @Test
    void aMissingAimingModifierStaysAbsentForTheLegacyDefault() {
        WeaponDefinition.SustainedRecoil block = read("""
                {"sustained_firing_recoil": {
                  "positionZCap": 0.32,
                  "positionZIncrement": 0.05,
                  "pitchIncrement": -0.04,
                  "positionYIncrement": 0.3
                }}
                """);

        assertNotNull(block);
        assertNull(block.aimingModifier());
        assertNull(block.sustainedRecoilGlobalStrength(), "the resolver supplies 0.20");
    }

    @Test
    void aNonNumericGlobalStrengthIsReportedAndStaysAbsent() {
        ValidationReport report = new ValidationReport();
        WeaponDefinition.SustainedRecoil block = read("""
                {"sustained_firing_recoil": {
                  "sustained_recoil_global_strength": "eighty percent"
                }}
                """, report);

        assertNotNull(block);
        assertNull(block.sustainedRecoilGlobalStrength());
        assertFalse(report.diagnostics().isEmpty());
    }

    @Test
    void aNonNumericAimingModifierIsReportedAndStaysAbsent() {
        ValidationReport report = new ValidationReport();
        WeaponDefinition.SustainedRecoil block = read("""
                {"sustained_firing_recoil": {
                  "aiming_modifier": "half"
                }}
                """, report);

        assertNotNull(block);
        assertNull(block.aimingModifier(), "the resolver supplies the safe default");
        assertFalse(report.diagnostics().isEmpty());
    }

    private static void assertValues(WeaponDefinition.SustainedRecoil block) {
        assertNotNull(block);
        assertEquals(0.32, block.positionZCap());
        assertEquals(0.05, block.positionZIncrement());
        assertEquals(-0.04, block.pitchIncrement());
        assertEquals(0.3, block.positionYIncrement());
        assertEquals(0.5, block.aimingModifier());
        assertEquals(0.8, block.sustainedRecoilGlobalStrength());
    }

    private static WeaponDefinition.SustainedRecoil read(String json) {
        return read(json, new ValidationReport());
    }

    private static WeaponDefinition.SustainedRecoil read(String json, ValidationReport report) {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        return new WeaponDefinitionParser("arg_pack", "weapons/sustained_weapon.json",
                new ResourceId("arg_pack", "weapons/sustained_weapon"), report)
                .readSustainedRecoil(root);
    }
}
