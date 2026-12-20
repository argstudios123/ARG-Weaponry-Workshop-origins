package com.arg_studios.arg_weaponry.features.magazine_override;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.core.PackDiagnostic.Severity;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinitionParser;
import com.google.gson.JsonObject;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

/**
 * The {@code magazine_override} schema, read through the real parser.
 *
 * <p>{@link WeaponDefinitionParser#readMagazineOverride} is the seam a content pack goes through, and it reuses the gun's
 * own {@code reload_sequences}, {@code draw_anims} and selection readers for the nested lists - so these tests cover the
 * schema exactly as a definition is loaded, including the diagnostics a creator sees.</p>
 */
class MagazineOverrideParserTest {

    private static final String PACK = "arg_default_pack";
    private static final String SOURCE = "m100_dmr.json";

    @Test
    void theAuthoredShapeIsReadWithoutAFinding() throws Exception {
        ValidationReport report = new ValidationReport();

        MagazineOverrideFeature feature = read(document("""
                {
                  "advanced_features": [
                    { "feature_type": "sound" },
                    {
                      "feature_type": "magazine_override",
                      "magazine_bones": ["default_magazine", "mag_extended_1", "mag_extended_2"],
                      "magazine_overrides": [
                        {
                          "attachment_id": "arg_pack:extended_mag_1",
                          "ammo_capacity": 25,
                          "show_bone": "mag_extended_1",
                          "reload_sequences": [
                            { "phase": "reloading", "using_attachment": true,
                              "animation": "anim.model.reload_extended", "duration": 3.2,
                              "when": "reload_count > 0" },
                            { "phase": "reloading", "using_attachment": true,
                              "animation": "anim.model.reload_extended_empty", "duration": 3.8,
                              "when": "reload_count == 0" }
                          ]
                        }
                      ]
                    }
                  ]
                }
                """), report);

        assertNotNull(feature, "the feature is declared and must be read");
        assertEquals(List.of("default_magazine", "mag_extended_1", "mag_extended_2"), feature.magazineBones());
        assertEquals("default_magazine", feature.defaultBone(), "the obvious default bone is preferred");
        assertEquals(1, feature.overrides().size());

        MagazineOverrideEntry entry = feature.overrides().get(0);
        assertEquals("arg_pack:extended_mag_1", entry.attachmentId());
        assertEquals(25, entry.ammoCapacity());
        assertEquals("mag_extended_1", entry.showBone());
        assertEquals(2, entry.reloadSequences().size());
        assertEquals("anim.model.reload_extended", entry.reloadSequences().get(0).animation());
        assertEquals(3.2, entry.reloadSequences().get(0).duration(), 1.0E-9);
        assertEquals("reload_count > 0", entry.reloadSequences().get(0).when());
        assertEquals(Boolean.TRUE, entry.reloadSequences().get(0).usingAttachment());
        assertEquals(Boolean.TRUE, entry.reloadSequences().get(1).usingAttachment());
        assertEquals("anim.model.reload_extended_empty", entry.reloadSequences().get(1).animation());
        assertNull(entry.idleAnimations(), "an absent list means \"keep the gun's own\"");
        // The shared reload reader notes that 'reloading' is not part of the staged vocabulary, exactly as it does for
        // the gun's own list; that informational line is expected. Anything more serious would be an authoring problem.
        assertEquals(0, report.count(Severity.WARNING), report.diagnostics().toString());
        assertEquals(0, report.count(Severity.ERROR), report.diagnostics().toString());
    }

    @Test
    void bothSelectorKindsAreRead() throws Exception {
        ValidationReport report = new ValidationReport();

        MagazineOverrideFeature feature = read(document("""
                {
                  "advanced_features": [
                    {
                      "feature_type": "magazine_override",
                      "magazine_bones": ["default_magazine", "mag_extended_1", "drum_mag"],
                      "magazine_overrides": [
                        { "attachment_id": "arg_pack:extended_mag_1", "show_bone": "mag_extended_1" },
                        { "attachment_tag_groups": ["rifle_mags", "arg_magazines_default"],
                          "show_bone": "drum_mag", "ammo_capacity": 60 },
                        { "attachment_tag_groups": "drum_group", "show_bone": "drum_mag" }
                      ]
                    }
                  ]
                }
                """), report);

        assertNotNull(feature);
        assertEquals(3, feature.overrides().size());

        assertEquals("arg_pack:extended_mag_1", feature.overrides().get(0).attachmentId());
        assertEquals(Set.of(), feature.overrides().get(0).attachmentTagGroups());

        assertEquals(Set.of("rifle_mags", "arg_magazines_default"),
                feature.overrides().get(1).attachmentTagGroups(), "the array form is read as several groups");
        assertNull(feature.overrides().get(1).attachmentId());

        assertEquals(Set.of("drum_group"), feature.overrides().get(2).attachmentTagGroups(),
                "a bare string is one group");
        assertTrue(report.diagnostics().isEmpty(), report.diagnostics().toString());
    }

    @Test
    void aFeatureWithoutBonesChangesNothing() throws Exception {
        ValidationReport report = new ValidationReport();

        MagazineOverrideFeature feature = read(document("""
                {
                  "advanced_features": [
                    { "feature_type": "magazine_override",
                      "magazine_overrides": [ { "attachment_id": "arg_pack:extended_mag_1" } ] }
                  ]
                }
                """), report);

        assertNull(feature, "without a bone list there is nothing to swap, so the feature is dropped");
        assertTrue(report.count(Severity.WARNING) > 0, report.diagnostics().toString());
    }

    @Test
    void anEntryWithoutASelectorIsSkipped() throws Exception {
        ValidationReport report = new ValidationReport();

        MagazineOverrideFeature feature = read(document("""
                {
                  "advanced_features": [
                    { "feature_type": "magazine_override",
                      "magazine_bones": ["default_magazine"],
                      "magazine_overrides": [
                        { "ammo_capacity": 30 },
                        { "attachment_id": "arg_pack:not a valid id" }
                      ] }
                  ]
                }
                """), report);

        assertNotNull(feature);
        assertTrue(feature.overrides().isEmpty(), "neither entry names a usable selector");
        assertTrue(report.count(Severity.WARNING) >= 2, report.diagnostics().toString());
    }

    @Test
    void aBadCapacityAndAnUnknownShowBoneFallBackToTheDefaults() throws Exception {
        ValidationReport report = new ValidationReport();

        MagazineOverrideFeature feature = read(document("""
                {
                  "advanced_features": [
                    { "feature_type": "magazine_override",
                      "magazine_bones": ["default_magazine", "mag_extended_1"],
                      "magazine_overrides": [
                        { "attachment_id": "arg_pack:extended_mag_1", "ammo_capacity": 0,
                          "show_bone": "mag_not_in_the_list" }
                      ] }
                  ]
                }
                """), report);

        assertNotNull(feature);
        MagazineOverrideEntry entry = feature.overrides().get(0);
        assertNull(entry.ammoCapacity(), "a non-positive capacity is not a magazine; the gun's own is kept");
        assertNull(entry.showBone(), "a bone outside 'magazine_bones' cannot be shown; the default stays visible");
        assertTrue(report.count(Severity.WARNING) >= 2, report.diagnostics().toString());
    }

    @Test
    void anAbsentListFallsBackAndAnEmptyListReplaces() throws Exception {
        ValidationReport report = new ValidationReport();

        MagazineOverrideFeature feature = read(document("""
                {
                  "advanced_features": [
                    { "feature_type": "magazine_override",
                      "magazine_bones": ["default_magazine", "mag_extended_1"],
                      "magazine_overrides": [
                        { "attachment_id": "arg_pack:extended_mag_1", "show_bone": "mag_extended_1",
                          "draw_anims": [],
                          "fire_anims": [ { "name": "anim.model.fire_big", "duration": 0.4,
                                            "when": "ammoCount > 0" } ] }
                      ] }
                  ]
                }
                """), report);

        assertNotNull(feature);
        MagazineOverrideEntry entry = feature.overrides().get(0);
        assertNotNull(entry.drawAnimations(), "a declared empty list is a replacement, not a fallback");
        assertTrue(entry.drawAnimations().isEmpty());
        assertNull(entry.idleAnimations(), "an absent list keeps the gun's own");
        assertNull(entry.inspectAnimations());
        assertNull(entry.holsterAnimations());
        assertEquals(1, entry.fireAnimations().size());
        assertEquals("anim.model.fire_big", entry.fireAnimations().get(0).name());
        assertTrue(report.diagnostics().isEmpty(), report.diagnostics().toString());
    }

    @Test
    void aNonBooleanMagazineFlagIsReportedAndIgnored() throws Exception {
        ValidationReport report = new ValidationReport();

        MagazineOverrideFeature feature = read(document("""
                {
                  "advanced_features": [
                    { "feature_type": "magazine_override",
                      "magazine_bones": ["default_magazine", "mag_extended_1"],
                      "magazine_overrides": [
                        { "attachment_id": "arg_pack:extended_mag_1", "show_bone": "mag_extended_1",
                          "reload_sequences": [
                            { "phase": "reloading", "animation": "anim.model.reload_extended", "duration": 3.0,
                              "using_attachment": "yes" },
                            { "phase": "reloading", "animation": "anim.model.reload_extended_first", "duration": 3.1,
                              "using_attachment": false }
                          ] }
                      ] }
                  ]
                }
                """), report);

        assertNotNull(feature);
        List<WeaponDefinition.ReloadStep> steps =
                feature.overrides().get(0).reloadSequences();
        assertEquals(2, steps.size(), "a non-boolean flag does not drop the entry");
        assertNull(steps.get(0).usingAttachment(), "a non-boolean flag is ignored, not guessed");
        assertEquals(Boolean.FALSE, steps.get(1).usingAttachment());
        assertTrue(report.count(Severity.WARNING) > 0, report.diagnostics().toString());
    }

    @Test
    void unknownPropertiesAndASecondFeatureAreReported() throws Exception {
        ValidationReport report = new ValidationReport();

        MagazineOverrideFeature feature = read(document("""
                {
                  "advanced_features": [
                    { "feature_type": "magazine_override",
                      "magazine_bones": ["default_magazine", "mag_extended_1"],
                      "magazine_overide": [],
                      "magazine_overrides": [
                        { "attachment_id": "arg_pack:extended_mag_1", "show_bone": "mag_extended_1",
                          "ammo_capacityy": 25 }
                      ] },
                    { "feature_type": "magazine_override", "magazine_bones": ["other"] }
                  ]
                }
                """), report);

        assertNotNull(feature);
        assertEquals(1, feature.overrides().size());
        assertTrue(report.diagnostics().stream().anyMatch(d -> d.message().contains("magazine_overide")),
                report.diagnostics().toString());
        assertTrue(report.diagnostics().stream().anyMatch(d -> d.message().contains("ammo_capacityy")),
                report.diagnostics().toString());
        assertTrue(report.diagnostics().stream().anyMatch(d -> d.message().contains("second")),
                "the second feature entry is reported as ignored: " + report.diagnostics());
    }

    @Test
    void theDeprecatedAttachmentKeyIsReportedOncePerFile() throws Exception {
        ValidationReport report = new ValidationReport();

        MagazineOverrideFeature feature = read(document("""
                {
                  "advanced_features": [
                    { "feature_type": "magazine_override",
                      "magazine_bones": ["default_magazine", "mag_extended_1"],
                      "magazine_overrides": [
                        { "attachment": "arg_pack:extended_mag_1", "show_bone": "mag_extended_1" },
                        { "attachment": "arg_pack:drum_mag", "show_bone": "mag_extended_1" }
                      ] }
                  ]
                }
                """), report);

        assertNotNull(feature);
        assertEquals("arg_pack:extended_mag_1", feature.overrides().get(0).attachmentId(),
                "the deprecated key is still read");
        assertEquals("arg_pack:drum_mag", feature.overrides().get(1).attachmentId());
        assertEquals(1, report.count(Severity.WARNING),
                "the rename is reported once for the file, however many entries carry the old key: "
                        + report.diagnostics());
        assertTrue(report.diagnostics().stream().anyMatch(d -> d.message().contains("attachment_id")),
                report.diagnostics().toString());
    }

    @Test
    void theAttachmentIdWinsWhenAnEntryDeclaresBoth() throws Exception {
        ValidationReport report = new ValidationReport();

        MagazineOverrideFeature feature = read(document("""
                {
                  "advanced_features": [
                    { "feature_type": "magazine_override",
                      "magazine_bones": ["default_magazine", "mag_extended_1"],
                      "magazine_overrides": [
                        { "attachment": "arg_pack:old_mag", "attachment_id": "arg_pack:new_mag",
                          "show_bone": "mag_extended_1" }
                      ] }
                  ]
                }
                """), report);

        assertNotNull(feature);
        assertEquals("arg_pack:new_mag", feature.overrides().get(0).attachmentId(),
                "'attachment_id' is authoritative when both spellings are present");
        assertEquals(1, report.count(Severity.WARNING), report.diagnostics().toString());
    }

    @Test
    void theDeprecatedUsingAttachmentKeyIsReportedOncePerFile() throws Exception {
        ValidationReport report = new ValidationReport();

        MagazineOverrideFeature feature = read(document("""
                {
                  "advanced_features": [
                    { "feature_type": "magazine_override",
                      "magazine_bones": ["default_magazine", "mag_extended_1"],
                      "magazine_overrides": [
                        { "attachment_id": "arg_pack:extended_mag_1", "show_bone": "mag_extended_1",
                          "reload_sequences": [
                            { "phase": "reloading", "animation": "anim.model.reload_extended", "duration": 3.2,
                              "using_extended_mag_attachment": true },
                            { "phase": "reloading", "animation": "anim.model.reload_extended_empty",
                              "duration": 3.8, "using_extended_mag_attachment": true }
                          ] }
                      ] }
                  ]
                }
                """), report);

        assertNotNull(feature);
        List<WeaponDefinition.ReloadStep> steps = feature.overrides().get(0).reloadSequences();
        assertEquals(Boolean.TRUE, steps.get(0).usingAttachment(), "the deprecated key is still read");
        assertEquals(Boolean.TRUE, steps.get(1).usingAttachment());
        assertEquals(1, report.count(Severity.WARNING),
                "the rename is reported once for the file, however many steps carry the old key: "
                        + report.diagnostics());
        assertTrue(report.diagnostics().stream().anyMatch(d -> d.message().contains("using_attachment")),
                report.diagnostics().toString());
    }

    @Test
    void usingAttachmentWinsWhenAStepDeclaresBoth() throws Exception {
        ValidationReport report = new ValidationReport();

        MagazineOverrideFeature feature = read(document("""
                {
                  "advanced_features": [
                    { "feature_type": "magazine_override",
                      "magazine_bones": ["default_magazine", "mag_extended_1"],
                      "magazine_overrides": [
                        { "attachment_id": "arg_pack:extended_mag_1", "show_bone": "mag_extended_1",
                          "reload_sequences": [
                            { "phase": "reloading", "animation": "anim.model.reload_extended", "duration": 3.2,
                              "using_attachment": false, "using_extended_mag_attachment": true }
                          ] }
                      ] }
                  ]
                }
                """), report);

        assertNotNull(feature);
        assertEquals(Boolean.FALSE, feature.overrides().get(0).reloadSequences().get(0).usingAttachment(),
                "'using_attachment' is authoritative when both spellings are present");
        assertEquals(1, report.count(Severity.WARNING), report.diagnostics().toString());
    }

    /** @return the feature of an authored document, read through the parser seam */
    private static MagazineOverrideFeature read(JsonObject document, ValidationReport report) {
        return WeaponDefinitionParser.readMagazineOverride(document, PACK, SOURCE, report);
    }

    /** @return the parsed document, comments stripped by the same reader the content loader uses */
    private static JsonObject document(String json) throws Exception {
        return JsoncReader.parse(json).getAsJsonObject();
    }
}
