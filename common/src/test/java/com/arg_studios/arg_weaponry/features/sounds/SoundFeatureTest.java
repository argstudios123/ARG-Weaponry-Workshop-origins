package com.arg_studios.arg_weaponry.features.sounds;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.definition.feature.AttachmentFeature;
import com.arg_studios.arg_weaponry.attachment.definition.feature.AttachmentFeatures;
import com.arg_studios.arg_weaponry.attachment.definition.feature.FeatureContext;
import com.arg_studios.arg_weaponry.core.PackDiagnostic.Severity;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.audio.WeaponSoundKey;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * The {@code sound} feature as an attachment declares it: the documented shape, the property names, and the failure
 * policy.
 *
 * <p>An attachment replaces a weapon sound by declaring the same {@code <key>_sounds} arrays the weapon itself uses, so
 * these cases pin that the attachment parser is the weapon parser - one property vocabulary, one warning policy, and a
 * malformed entry that is reported and dropped instead of failing the attachment.</p>
 */
class SoundFeatureTest {

    private static final FeatureContext CONTEXT = new FeatureContext("arg_pack", "attachment.json", "$");

    @Test
    void theDocumentedShapeParses() {
        ValidationReport report = new ValidationReport();

        SoundFeature feature = SoundFeature.parse(object("""
                {
                  "feature_type": "sound",
                  "reload_sounds": [
                    { "sounds": ["arg_pack:mag.reload_a", "arg_pack:mag.reload_b"], "volume": 1.2,
                      "randomized_pitch": 2.0 }
                  ],
                  "reload_empty_sounds": [
                    { "sound": "arg_pack:mag.reload_empty",
                      "when": { "supports_attachment_tag_groups": "arg_rifle_mags" } }
                  ]
                }
                """), CONTEXT, report);

        assertEquals(SoundFeature.TYPE, feature.type());
        assertFalse(feature.isEmpty());
        assertEquals(1, feature.rules().rules(WeaponSoundKey.RELOAD).size());
        assertEquals(1, feature.rules().rules(WeaponSoundKey.RELOAD_EMPTY).size());
        assertEquals(2, feature.rules().rules(WeaponSoundKey.RELOAD).get(0).set().size());
        assertEquals(1.2F, feature.rules().rules(WeaponSoundKey.RELOAD).get(0).set().volume(), 1.0E-6F);
        assertEquals(0.02F, feature.rules().rules(WeaponSoundKey.RELOAD).get(0).set().pitchVariation(), 1.0E-6F);
        assertEquals("arg_pack:mag.reload_empty",
                feature.rules().rules(WeaponSoundKey.RELOAD_EMPTY).get(0).set().primary().asString());
        assertEquals(0, report.count(Severity.WARNING), report.diagnostics().toString());
        assertEquals(0, report.count(Severity.ERROR));
    }

    @Test
    void theSoundFeatureIsRegisteredForAttachments() {
        assertTrue(AttachmentFeatures.isKnown(SoundFeature.TYPE), "an attachment may declare feature_type sound");
        assertTrue(AttachmentFeatures.DOCUMENTED_TYPES.contains(SoundFeature.TYPE));

        ValidationReport report = new ValidationReport();
        List<AttachmentFeature> features = AttachmentFeatures.parseAll(parseArray("""
                [{"feature_type": "sound", "reload_sounds": [{"sound": "arg_pack:mag.reload"}]}]
                """), CONTEXT, report, "advanced_features");

        assertEquals(1, features.size());
        assertTrue(features.get(0) instanceof SoundFeature, "the entry parses into the sound feature");
        assertEquals(0, report.count(Severity.WARNING),
                "the type is known, so nothing is reported as an unknown feature: " + report.diagnostics());
    }

    @Test
    void anUnknownPropertyIsReportedAndIgnored() {
        ValidationReport report = new ValidationReport();

        SoundFeature feature = SoundFeature.parse(object("""
                {"feature_type": "sound", "reloads": [{"sound": "arg_pack:mag.reload"}]}
                """), CONTEXT, report);

        assertTrue(feature.isEmpty(), "a misspelled array contributes nothing");
        assertTrue(report.count(Severity.WARNING) >= 1, "and it is reported");
    }

    @Test
    void aBareFeatureContributesNothingAndSaysSo() {
        ValidationReport report = new ValidationReport();

        SoundFeature feature = SoundFeature.parse(object("{\"feature_type\": \"sound\"}"), CONTEXT, report);

        assertTrue(feature.isEmpty());
        assertEquals(1, report.count(Severity.WARNING),
                "a sound feature with no array is worth one line in the pack's report");
    }

    @Test
    void aMalformedEntryIsDroppedWhileTheRestOfTheArraySurvives() {
        ValidationReport report = new ValidationReport();

        SoundFeature feature = SoundFeature.parse(object("""
                {
                  "feature_type": "sound",
                  "reload_sounds": [
                    "not an object",
                    {"volume": 2.0},
                    {"sounds": ["not_a_sound", "arg_pack:mag.reload", 42]},
                    {"sound": "arg_pack:mag.reload_empty"}
                  ]
                }
                """), CONTEXT, report);

        assertFalse(feature.isEmpty());
        assertEquals(2, feature.rules().rules(WeaponSoundKey.RELOAD).size(),
                "the two usable entries survive, the malformed ones are dropped");
        assertEquals(1, feature.rules().rules(WeaponSoundKey.RELOAD).get(0).set().size(),
                "the invalid identifier is dropped on its own, the valid one is kept");
        assertEquals("arg_pack:mag.reload",
                feature.rules().rules(WeaponSoundKey.RELOAD).get(0).set().primary().asString());
        assertEquals("arg_pack:mag.reload_empty",
                feature.rules().rules(WeaponSoundKey.RELOAD).get(1).set().primary().asString());
        assertTrue(report.count(Severity.WARNING) >= 3, "every dropped entry was reported");
    }

    @Test
    void everyWeaponSoundHasItsOwnArrayProperty() {
        for (WeaponSoundKey key : WeaponSoundKey.values()) {
            String property = SoundRules.propertyFor(key);
            assertTrue(property.endsWith(SoundRules.SUFFIX));
            assertEquals(key, SoundRules.keyFor(property), "the property maps back to " + key.jsonName());
        }
        assertEquals(WeaponSoundKey.FIRE, SoundRules.keyFor("fire_sounds"),
                "the existing firing array keeps its name");
        assertEquals(WeaponSoundKey.RELOAD_EMPTY, SoundRules.keyFor("reload_empty_sounds"));
        assertNull(SoundRules.keyFor("reload"), "an array without the suffix is not a sound array");
        assertNull(SoundRules.keyFor("sounds"));
        assertNull(SoundRules.keyFor("not_a_key_sounds"));
    }

    private static JsonObject parse(String json) {
        try {
            return JsoncReader.parse(json).getAsJsonObject();
        } catch (JsoncReader.JsoncException e) {
            throw new AssertionError("the test document is not valid JSON: " + e.getMessage(), e);
        }
    }

    private static com.google.gson.JsonArray parseArray(String json) {
        try {
            return JsoncReader.parse(json).getAsJsonArray();
        } catch (JsoncReader.JsoncException e) {
            throw new AssertionError("the test document is not valid JSON: " + e.getMessage(), e);
        }
    }

    private static JsonObject object(String json) {
        return parse(json);
    }
}
