package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.definition.feature.AttachmentFeatures;
import com.arg_studios.arg_weaponry.attachment.definition.feature.FeatureContext;
import com.arg_studios.arg_weaponry.attachment.definition.feature.MuzzleFeature;
import com.arg_studios.arg_weaponry.core.PackDiagnostic.Severity;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * The {@code muzzles} attachment feature: the documented shape, every default, and the failure policy.
 *
 * <p>These cases pin the contract the gameplay relies on: an attachment is a muzzle device because it declares this
 * feature, every property is optional, and a malformed value falls back to "the weapon is unchanged" rather than to a
 * weapon without a flash or without tracers.</p>
 */
class MuzzleFeatureTest {

    private static final FeatureContext CONTEXT = new FeatureContext("arg_pack", "attachment.json", "$");

    @Test
    void theDocumentedShapeParses() {
        ValidationReport report = new ValidationReport();
        MuzzleFeature feature = MuzzleFeature.parse(object("""
                {
                  "feature_type": "muzzles",
                  "suppressor": true,
                  "show_muzzle_flash": false,
                  "use_suppressor_sound": true,
                  "tracers": { "visible": true },
                  "modifiers": {
                    "damage_multiplier": 0.92,
                    "recoil_multiplier": 0.9,
                    "spread_multiplier": 1.2,
                    "range_multiplier": 0.95
                  }
                }
                """), CONTEXT, report);

        assertEquals(MuzzleFeature.TYPE, feature.type());
        assertTrue(feature.suppressor());
        assertTrue(feature.suppressed());
        assertFalse(feature.showMuzzleFlash());
        assertTrue(feature.useSuppressorSound());
        assertTrue(feature.tracersVisible());
        assertEquals(0.92, feature.damageMultiplier(), 1.0E-9);
        assertEquals(0.9, feature.recoilMultiplier(), 1.0E-9);
        assertEquals(1.2, feature.spreadMultiplier(), 1.0E-9);
        assertEquals(0.95, feature.rangeMultiplier(), 1.0E-9);
        assertEquals(0, report.count(Severity.WARNING), report.diagnostics().toString());
        assertEquals(0, report.count(Severity.ERROR));
    }

    @Test
    void aBareFeatureChangesNothing() {
        ValidationReport report = new ValidationReport();
        MuzzleFeature feature = MuzzleFeature.parse(object("{\"feature_type\": \"muzzles\"}"), CONTEXT, report);

        assertFalse(feature.suppressor());
        assertTrue(feature.showMuzzleFlash(), "the weapon's own flash is preserved unless the device hides it");
        assertFalse(feature.useSuppressorSound());
        assertTrue(feature.tracersVisible());
        assertEquals(MuzzleFeature.DEFAULT_MULTIPLIER, feature.damageMultiplier(), 0.0);
        assertEquals(MuzzleFeature.DEFAULT_MULTIPLIER, feature.recoilMultiplier(), 0.0);
        assertEquals(MuzzleFeature.DEFAULT_MULTIPLIER, feature.spreadMultiplier(), 0.0);
        assertEquals(MuzzleFeature.DEFAULT_MULTIPLIER, feature.rangeMultiplier(), 0.0);
        assertEquals(0, report.count(Severity.WARNING));
    }

    @Test
    void aMalformedFlagWarnsOnceAndKeepsTheWeaponBehaviour() {
        ValidationReport report = new ValidationReport();
        MuzzleFeature feature = MuzzleFeature.parse(object("""
                {"feature_type": "muzzles", "show_muzzle_flash": "no"}
                """), CONTEXT, report);

        assertTrue(feature.showMuzzleFlash(), "a typo must never remove a weapon's flash");
        assertEquals(1, report.count(Severity.WARNING));
        assertEquals(0, report.count(Severity.ERROR));
    }

    @Test
    void anOutOfRangeMultiplierWarnsAndFallsBackToUnity() {
        ValidationReport report = new ValidationReport();
        MuzzleFeature feature = MuzzleFeature.parse(object("""
                {"feature_type": "muzzles", "modifiers": {"damage_multiplier": 0, "range_multiplier": 4096}}
                """), CONTEXT, report);

        assertEquals(MuzzleFeature.DEFAULT_MULTIPLIER, feature.damageMultiplier(), 1.0E-9,
                "a multiplier of zero would delete a statistic instead of modifying it");
        assertEquals(MuzzleFeature.DEFAULT_MULTIPLIER, feature.rangeMultiplier(), 1.0E-9);
        assertEquals(2, report.count(Severity.WARNING));
    }

    @Test
    void anUnknownPropertyAndAnUnknownNestedPropertyAreReportedAndIgnored() {
        ValidationReport report = new ValidationReport();
        MuzzleFeature feature = MuzzleFeature.parse(object("""
                {"feature_type": "muzzles", "loudness": 3,
                 "modifiers": {"damage_multiplier": 0.5, "velocity_multiplier": 2}}
                """), CONTEXT, report);

        assertNotNull(feature);
        assertEquals(0.5, feature.damageMultiplier(), 1.0E-9, "the known property is still honoured");
        assertEquals(2, report.count(Severity.WARNING));
    }

    @Test
    void aTracersPropertyThatIsNotAnObjectKeepsTheWeaponsOwnTracers() {
        ValidationReport report = new ValidationReport();
        MuzzleFeature feature = MuzzleFeature.parse(object("""
                {"feature_type": "muzzles", "tracers": false}
                """), CONTEXT, report);

        assertTrue(feature.tracersVisible());
        assertEquals(1, report.count(Severity.WARNING));
    }

    @Test
    void oneFlashBoneIsReadFromUseMuzzleFlashBone() {
        ValidationReport report = new ValidationReport();
        MuzzleFeature feature = MuzzleFeature.parse(object("""
                {"feature_type": "muzzles", "use_muzzle_flash_bone": "muzzle_flash"}
                """), CONTEXT, report);

        assertEquals(List.of("muzzle_flash"), feature.muzzleFlashBones());
        assertEquals(0, report.count(Severity.WARNING), report.diagnostics().toString());
    }

    @Test
    void theBonesArrayMergesWithTheSingleKeyWithoutDuplicates() {
        ValidationReport report = new ValidationReport();
        MuzzleFeature feature = MuzzleFeature.parse(object("""
                {"feature_type": "muzzles", "use_muzzle_flash_bone": "muzzle_flash",
                 "bones": ["muzzle_flash", "muzzle_flash_2", "muzzle_flash_2", "  "]}
                """), CONTEXT, report);

        assertEquals(List.of("muzzle_flash", "muzzle_flash_2"), feature.muzzleFlashBones());
        assertEquals(1, report.count(Severity.WARNING), "the blank entry is reported, the duplicates are not");
    }

    @Test
    void moreThanTenBonesAreCapped() {
        ValidationReport report = new ValidationReport();
        StringBuilder bones = new StringBuilder();
        for (int index = 0; index < MuzzleFeature.MAX_FLASH_BONES + 3; index++) {
            bones.append(index == 0 ? "" : ", ").append("\"flash_").append(index).append('"');
        }
        MuzzleFeature feature = MuzzleFeature.parse(object("""
                {"feature_type": "muzzles", "bones": [%s]}
                """.formatted(bones)), CONTEXT, report);

        assertEquals(MuzzleFeature.MAX_FLASH_BONES, feature.muzzleFlashBones().size());
        assertEquals("flash_0", feature.muzzleFlashBones().get(0));
        assertEquals(1, report.count(Severity.WARNING));
    }

    @Test
    void aBoneNameThatIsNotAStringIsReportedAndIgnored() {
        ValidationReport report = new ValidationReport();
        MuzzleFeature feature = MuzzleFeature.parse(object("""
                {"feature_type": "muzzles", "use_muzzle_flash_bone": 12, "bones": ["ok", 3]}
                """), CONTEXT, report);

        assertEquals(List.of("ok"), feature.muzzleFlashBones(), "a usable name still survives a broken sibling");
        assertEquals(2, report.count(Severity.WARNING));
    }

    @Test
    void theFeatureIsRegisteredSoDefinitionsParseIt() {
        assertTrue(AttachmentFeatures.isKnown(MuzzleFeature.TYPE));
        assertTrue(AttachmentFeatures.DOCUMENTED_TYPES.contains(MuzzleFeature.TYPE));

        ValidationReport report = new ValidationReport();
        var features = AttachmentFeatures.parseAll(object("""
                {"entries": [{"feature_type": "muzzles", "suppressor": true}]}
                """).getAsJsonArray("entries"), CONTEXT, report, "advanced_features");

        assertEquals(1, features.size());
        assertTrue(features.getFirst() instanceof MuzzleFeature);
        assertEquals(0, report.count(Severity.WARNING), "a documented type is not an unknown one");
    }

    private static com.google.gson.JsonObject object(String json) {
        try {
            return JsoncReader.parse(json).getAsJsonObject();
        } catch (JsoncReader.JsoncException e) {
            throw new AssertionError("the test document is not valid JSON: " + e.getMessage(), e);
        }
    }
}
