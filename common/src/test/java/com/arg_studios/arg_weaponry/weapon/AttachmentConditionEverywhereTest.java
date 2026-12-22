package com.arg_studios.arg_weaponry.weapon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.client.animation.IdleAnimationSelector;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.features.conditions.AttachmentCondition;
import com.arg_studios.arg_weaponry.features.conditions.FittedAttachments;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.equip.EquipAnimationResolver;
import com.arg_studios.arg_weaponry.weapon.inspect.InspectionSelection;
import com.arg_studios.arg_weaponry.weapon.reload.ReloadSequenceSelector;
import com.google.gson.JsonObject;

/**
 * Attachment conditions ({@code when} objects) in every place that reads a {@code when}: the animation lists, the reload
 * steps, the inspection list and the draw/holster lists.
 *
 * <p>The vocabulary is the one {@code model_part_visibility} and the {@code sound} feature already share, so
 * "this clip is for these two magazines" is written the same way wherever it is needed - and an attachment condition a
 * call cannot answer (no fitted attachments supplied) is reported as unsupported and skipped instead of being guessed.</p>
 */
class AttachmentConditionEverywhereTest {

    private static final String EXTENDED = "arg_pack:extended_mag_1";
    private static final String DRUM = "arg_pack:drum_mag";
    private static final FittedAttachments DRUM_FITTED = FittedAttachments.of(Set.of(DRUM), Set.of("arg_rifle_mags"));
    private static final FittedAttachments NOTHING_FITTED = FittedAttachments.EMPTY;

    @Test
    void anObjectWhenInAnAnimationListIsParsedAsAnAttachmentCondition() throws Exception {
        ValidationReport report = new ValidationReport();
        List<WeaponDefinition.AnimationSelection> idle = parser(report).readAnimationSelections(JsoncReader.parse("""
                { "idle_anims": [
                    { "name": "anim.model.idle_ext", "duration": 2.0,
                      "when": { "supports_attachments": ["arg_pack:extended_mag_1", "arg_pack:drum_mag"] } },
                    { "name": "anim.model.idle", "duration": 2.0 }
                ] }
                """).getAsJsonObject(), "idle_anims");

        assertEquals(0, report.diagnostics().size(), () -> report.diagnostics().toString());
        assertEquals(2, idle.size());
        assertNull(idle.get(0).when(), "an object `when` carries no ammo text expression");
        assertEquals(Set.of(EXTENDED, DRUM), idle.get(0).attachmentCondition().requiredIds());
        assertTrue(idle.get(1).attachmentCondition().isNone());
    }

    @Test
    void aStringWhenIsStillReadAsBefore() throws Exception {
        ValidationReport report = new ValidationReport();
        List<WeaponDefinition.AnimationSelection> fire = parser(report).readAnimationSelections(JsoncReader.parse("""
                { "fire_anims": [ { "name": "anim.model.fire_empty", "duration": 0.4, "when": "ammoCount == 0" } ] }
                """).getAsJsonObject(), "fire_anims");

        assertEquals(0, report.diagnostics().size());
        assertEquals("ammoCount == 0", fire.get(0).when());
        assertTrue(fire.get(0).attachmentCondition().isNone());
    }

    @Test
    void anAmmoKeyInsideAnObjectWhenIsReportedBecauseObjectsReadAttachmentsOnly() throws Exception {
        ValidationReport report = new ValidationReport();
        parser(report).readAnimationSelections(JsoncReader.parse("""
                { "idle_anims": [ { "name": "anim.model.idle", "duration": 2.0,
                                    "when": { "ammoCount": 0 } } ] }
                """).getAsJsonObject(), "idle_anims");

        assertFalse(report.diagnostics().isEmpty(), "the ignored key must be reported");
        assertTrue(report.diagnostics().get(0).message().contains("ammoCount"),
                () -> report.diagnostics().toString());
    }

    @Test
    void aReloadStepCarriesItsAttachmentConditionToo() throws Exception {
        ValidationReport report = new ValidationReport();
        List<WeaponDefinition.ReloadStep> steps = parser(report).readReloadSteps(JsoncReader.parse("""
                { "reload_sequences": [
                    { "phase": "prepare", "animation": "anim.model.reload_ext", "duration": 0.6,
                      "when": { "supports_attachments": "arg_pack:drum_mag" } }
                ] }
                """).getAsJsonObject());

        assertEquals(0, report.diagnostics().size(), () -> report.diagnostics().toString());
        assertEquals(1, steps.size());
        assertEquals(Set.of(DRUM), steps.get(0).attachmentCondition().requiredIds());
        assertNull(steps.get(0).when());
    }

    @Test
    void theIdleAndFireSelectorAppliesTheAttachmentCondition() throws Exception {
        AttachmentCondition drum = AttachmentCondition.read(JsoncReader.parse("""
                { "supports_attachments": "arg_pack:drum_mag" }
                """), null);
        List<WeaponDefinition.AnimationSelection> list = List.of(
                new WeaponDefinition.AnimationSelection("anim.model.idle_drum", 2.0, "ammoCount > 0", drum),
                new WeaponDefinition.AnimationSelection("anim.model.idle", 2.0, "ammoCount > 0"));

        assertEquals("anim.model.idle_drum",
                IdleAnimationSelector.select(list, 5, null, DRUM_FITTED).animation().orElse(null),
                "the drum magazine makes its own idle clip apply, ahead of the general one");
        assertEquals("anim.model.idle",
                IdleAnimationSelector.select(list, 5, null, NOTHING_FITTED).animation().orElse(null),
                "with nothing fitted the general clip is the only one");
        IdleAnimationSelector.Selection unknown =
                IdleAnimationSelector.select(list, 5, null, FittedAttachments.UNKNOWN);
        assertEquals("anim.model.idle", unknown.animation().orElse(null),
                "an attachment condition nobody can answer is skipped, not guessed");
        assertEquals(1, unknown.unsupportedConditions().size());
    }

    @Test
    void theReloadSelectorAppliesTheAttachmentCondition() throws Exception {
        AttachmentCondition drum = AttachmentCondition.read(JsoncReader.parse("""
                { "supports_attachment_tag_groups": "arg_rifle_mags" }
                """), null);
        List<WeaponDefinition.ReloadStep> steps = List.of(
                new WeaponDefinition.ReloadStep("reloading", "anim.model.reload_drum", 0.5, null, null, null, null,
                        null, drum),
                new WeaponDefinition.ReloadStep("reloading", "anim.model.reload", 0.5, null, null, null, null, null));

        assertEquals("anim.model.reload_drum",
                ReloadSequenceSelector.select(steps, 10, DRUM_FITTED).step().orElseThrow().animation());
        assertEquals("anim.model.reload",
                ReloadSequenceSelector.select(steps, 10, NOTHING_FITTED).step().orElseThrow().animation());
        assertEquals("anim.model.reload",
                ReloadSequenceSelector.select(steps, 10).step().orElseThrow().animation(),
                "without a condition context the attachment step is skipped, never matched by accident");
    }

    @Test
    void theDrawAndInspectSelectorsApplyTheAttachmentConditionToo() throws Exception {
        AttachmentCondition drum = AttachmentCondition.read(JsoncReader.parse("""
                { "supports_attachments": "arg_pack:drum_mag" }
                """), null);

        List<WeaponDefinition.DrawSelection> draws = List.of(
                new WeaponDefinition.DrawSelection("anim.model.draw_drum", 1.0, null, false, false, drum),
                new WeaponDefinition.DrawSelection("anim.model.draw", 1.0, null, false, false));
        assertEquals("anim.model.draw_drum",
                EquipAnimationResolver.selectDraw(draws, 10, false, DRUM_FITTED).clip());
        assertEquals("anim.model.draw",
                EquipAnimationResolver.selectDraw(draws, 10, false, NOTHING_FITTED).clip());

        List<WeaponDefinition.AnimationSelection> inspects = List.of(
                new WeaponDefinition.AnimationSelection("anim.model.inspect_drum", 1.0, null, drum),
                new WeaponDefinition.AnimationSelection("anim.model.inspect", 1.0, null));
        assertEquals("anim.model.inspect_drum",
                InspectionSelection.select(inspects, 10, DRUM_FITTED).orElseNull().name());
        assertEquals("anim.model.inspect",
                InspectionSelection.select(inspects, 10, NOTHING_FITTED).orElseNull().name());
    }

    @Test
    void anAttachmentConditionIsUnknownWithoutAFittedAttachmentContext() throws Exception {
        AttachmentCondition drum = AttachmentCondition.read(JsoncReader.parse("""
                { "supports_attachments": "arg_pack:drum_mag" }
                """), null);

        assertNull(drum.evaluate(FittedAttachments.UNKNOWN), "no context means the condition cannot be answered");
        assertNull(drum.evaluate(null));
        assertEquals(Boolean.TRUE, drum.evaluate(DRUM_FITTED));
        assertEquals(Boolean.FALSE, drum.evaluate(NOTHING_FITTED));
        assertEquals(Boolean.TRUE, AttachmentCondition.NONE.evaluate(FittedAttachments.UNKNOWN),
                "the empty condition is always answerable");
    }

    @Test
    void anAnyOfListMatchesWhileAnyOneOfItsAttachmentsIsFitted() throws Exception {
        AttachmentCondition either = AttachmentCondition.read(JsoncReader.parse("""
                { "supports_attachments": ["arg_pack:extended_mag_1", "arg_pack:drum_mag"] }
                """), null);

        assertNotNull(either);
        assertTrue(either.matches(Set.of(EXTENDED), Set.of()));
        assertTrue(either.matches(Set.of(EXTENDED, DRUM), Set.of()));
        assertFalse(either.matches(Set.of("arg_pack:other"), Set.of()));
        assertFalse(either.matches(Set.of(), Set.of()));
    }

    private static WeaponDefinitionParser parser(ValidationReport report) {
        return new WeaponDefinitionParser("arg_pack", "weapons/test.json",
                new ResourceId("arg_pack", "weapons/test"), report);
    }
}
