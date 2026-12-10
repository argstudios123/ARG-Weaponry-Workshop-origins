package com.arg_studios.arg_weaponry.features.tooltip;

import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinitionParser;
import com.arg_studios.arg_weaponry.attachment.modifier.ModifierKey;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.features.tooltip.AttachmentTooltipBuilder.SupportedWeapon;
import com.arg_studios.arg_weaponry.features.tooltip.GunTooltipBuilder.Kind;
import com.arg_studios.arg_weaponry.features.tooltip.GunTooltipBuilder.Plan;
import com.arg_studios.arg_weaponry.features.tooltip.GunTooltipBuilder.Row;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The attachment tooltip plan: what the pack switches on, where the numbers come from, and how a change is worded and coloured.
 *
 * <p>Pure: the plan is asserted instead of the drawn text, so a headless test can check every rule.</p>
 */
class AttachmentTooltipBuilderTest {

    private static final Predicate<String> ALL_TRANSLATED = key -> true;

    private static final ResourceId FILE = new ResourceId("arg_pack", "attachments/scopes/x");

    @Test
    void onlyTheKeysTheBlockSwitchesOnDrawRows() {
        AttachmentDefinition definition = attachment("""
                {"feature_type": "weapon_modifiers", "modifiers": {"recoil_multiplier": 0.9,
                 "spread_multiplier": 1.2}}
                """, """
                [{"show_recoil_multiplier": false}, {"show_spread_multiplier": true}]
                """);

        List<Row> stats = rows(plan(definition, false), Kind.STAT);
        assertEquals(1, stats.size(), "a false key draws nothing, a true one draws its row");
        assertEquals(ModifierKey.SPREAD.labelKey(), stats.get(0).key());

        AttachmentDefinition absent = attachment("""
                {"feature_type": "weapon_modifiers", "modifiers": {"recoil_multiplier": 0.9}}
                """, "[{\"show_spread_multiplier\": true}]");
        assertTrue(rows(plan(absent, false), Kind.STAT).isEmpty(), "nothing declares recoil, so nothing shows it");
    }

    @Test
    void aNumberEnablesTheRowAndTheValueStillComesFromTheModifiers() {
        AttachmentDefinition definition = attachment("""
                {"feature_type": "weapon_modifiers", "modifiers": {"damage_multiplier": 0.92}}
                """, """
                [{"show_damage_multiplier": 0.5}]
                """);

        Row row = rows(plan(definition, false), Kind.STAT).get(0);
        assertEquals(ModifierKey.DAMAGE.labelKey(), row.key());
        assertEquals("-8%", row.value(), "the row reads the modifier, never the show_* value");
        assertEquals(AttachmentTooltipBuilder.BAD_RGB, row.valueRgb(), "less damage is a drawback");
    }

    @Test
    void theAliasesDrawThePairAndTheAimSpeedRow() {
        AttachmentDefinition definition = attachment("""
                {"feature_type": "weapon_modifiers", "modifiers": {"recoil_multiplier": 0.9,
                 "horizontal_recoil_multiplier": 0.8, "aim_speed_multiplier": 0.95}}
                """, """
                [{"show_recoil_value": true}, {"show_aim_speed": true}]
                """);

        List<String> keys = rows(plan(definition, false), Kind.STAT).stream().map(Row::key).toList();
        assertEquals(List.of(ModifierKey.RECOIL.labelKey(), ModifierKey.HORIZONTAL_RECOIL.labelKey(),
                ModifierKey.AIM_SPEED.labelKey()), keys);
    }

    @Test
    void aChangeIsWordedAsASignedPercentageAndColouredByDirection() {
        assertEquals("-10%", AttachmentTooltipBuilder.percent(0.9));
        assertEquals("+20%", AttachmentTooltipBuilder.percent(1.2));
        assertEquals("0%", AttachmentTooltipBuilder.percent(1.0));
        assertTrue(AttachmentTooltipBuilder.isImprovement(0.9, ModifierKey.RECOIL), "less recoil is better");
        assertFalse(AttachmentTooltipBuilder.isImprovement(1.2, ModifierKey.SPREAD), "more spread is worse");
        assertTrue(AttachmentTooltipBuilder.isImprovement(1.2, ModifierKey.DAMAGE), "more damage is better");
        assertTrue(AttachmentTooltipBuilder.isImprovement(1.2, ModifierKey.RANGE));
        assertTrue(AttachmentTooltipBuilder.isImprovement(1.1, ModifierKey.AIM_SPEED));

        AttachmentDefinition good = attachment("""
                {"feature_type": "weapon_modifiers", "modifiers": {"recoil_multiplier": 0.9}}
                """, "[{\"show_recoil_multiplier\": true}]");
        assertEquals(AttachmentTooltipBuilder.GOOD_RGB, rows(plan(good, false), Kind.STAT).get(0).valueRgb());
        assertEquals("-10%", rows(plan(good, false), Kind.STAT).get(0).value());
    }

    @Test
    void aNeutralModifierIsSkipped() {
        AttachmentDefinition definition = attachment("""
                {"feature_type": "weapon_modifiers", "modifiers": {"recoil_multiplier": 1.0}}
                """, "[{\"show_recoil_multiplier\": true}]");

        assertTrue(rows(plan(definition, false), Kind.STAT).isEmpty(), "+0% recoil is noise");
    }

    @Test
    void theSupportedWeaponsSectionIsHiddenWhenNothingFits() {
        AttachmentDefinition definition = attachment("""
                {"feature_type": "weapon_modifiers", "modifiers": {"recoil_multiplier": 0.9}}
                """, "[{\"show_supported_weapons\": true}, {\"show_recoil_multiplier\": true}]");

        assertTrue(rows(plan(definition, false, List.of()), Kind.SECTION).isEmpty(),
                "no weapon fits, so the section is hidden");
        assertTrue(rows(plan(definition, false, List.of()), Kind.WEAPONS).isEmpty());

        List<SupportedWeapon> weapons = List.of(
                new SupportedWeapon("arg_pack:ak74m", List.of("x"), List.of()),
                new SupportedWeapon("arg_pack:m100_dmr", List.of(), List.of("arg_scope_default")));
        Plan plan = plan(definition, false, weapons);
        assertEquals(1, rows(plan, Kind.SECTION).size());
        assertEquals(AttachmentTooltipBuilder.WEAPONS_KEY, rows(plan, Kind.SECTION).get(0).key());
        assertEquals("arg_pack:ak74m,arg_pack:m100_dmr", rows(plan, Kind.WEAPONS).get(0).text(),
                "fits by attachment id and by tag group");
    }

    @Test
    void zoomLevelsAndTypeLinesReadTheDefinition() {
        AttachmentDefinition definition = attachment("""
                {"feature_type": "scope_zooming", "zooming_levels": [1, 4, 8]}
                """, """
                [{"attachment_type": "arg_pack:x.tooltip.type", "category": "arg_pack:x.tooltip.category"},
                 {"show_zoom_levels": true}]
                """);

        List<Row> stats = rows(plan(definition, false), Kind.STAT);
        assertEquals(AttachmentTooltipBuilder.TYPE_KEY, stats.get(0).key(), "the row label is the mod's own key");
        assertEquals("arg_pack:x.tooltip.type", stats.get(0).value(), "an untranslated key stays visible as written");
        assertEquals(AttachmentTooltipBuilder.CATEGORY_KEY, stats.get(1).key());
        assertEquals(AttachmentTooltipBuilder.ZOOM_KEY, stats.get(2).key());
        assertEquals("1x / 4x / 8x", stats.get(2).value());
    }

    @Test
    void aHeldDescriptionShowsTheHintUntilShiftIsPressed() {
        AttachmentDefinition definition = attachment("""
                {"feature_type": "weapon_modifiers", "modifiers": {"recoil_multiplier": 0.9}}
                """, """
                [{"description": true, "hold_shift_for_description": true, "text": "arg_pack:x.desc"}]
                """);

        Plan hidden = plan(definition, false);
        assertTrue(rows(hidden, Kind.DESCRIPTION).isEmpty());
        assertEquals(GunTooltipBuilder.HOLD_SHIFT_KEY, rows(hidden, Kind.HINT).get(0).key());

        Plan shown = plan(definition, true);
        assertTrue(rows(shown, Kind.HINT).isEmpty());
        assertEquals(1, rows(shown, Kind.DESCRIPTION).size());
    }

    @Test
    void theShippedSkeletonGripBlockDrawsItsLinesEvenWithoutPackLang() {
        AttachmentDefinition definition = attachment("""
                {"feature_type": "weapon_modifiers", "modifiers": {"recoil_multiplier": 0.9,
                 "horizontal_recoil_multiplier": 0.9, "spread_multiplier": 1.2, "aim_speed": 0.95}}
                """, """
                [{"title": "arg_pack:skeleton_grip.tooltip.title", "title_color": "#FFFFFF",
                  "title_formatting": ["bold"], "max_characters_per_line": 40},
                 {"attachment_type": "arg_pack:skeleton_grip.tooltip.type",
                  "category": "arg_pack:skeleton_grip.tooltip.category"},
                 {"show_recoil_value": true, "show_spread_multiplier": true, "show_aim_speed": true},
                 {"type_tag": "arg_pack:skeleton_grip.type_tag", "type_tag_color": "#A070FF",
                  "type_tag_formatting": ["none"], "type_tag_uppercase": false,
                  "max_characters_per_line": 40},
                 {"show_supported_weapons": true},
                 {"description": true, "hold_shift_for_description": false,
                  "text": "arg_pack:skeleton_grip.tooltip.desc"}]
                """);

        // The mod's own labels exist, the pack's lines do not: nothing may disappear, it shows the key as written.
        Predicate<String> packLangMissing = key -> key.startsWith("tooltip.arg_weaponry.");
        Plan plan = AttachmentTooltipBuilder.plan(definition, false, packLangMissing,
                GunTooltipBuilder.Names.FALLBACK, List.of());
        assertNotNull(plan);

        assertEquals(List.of(AttachmentTooltipBuilder.TYPE_KEY, AttachmentTooltipBuilder.CATEGORY_KEY,
                ModifierKey.RECOIL.labelKey(), ModifierKey.HORIZONTAL_RECOIL.labelKey(),
                ModifierKey.SPREAD.labelKey(), ModifierKey.AIM_SPEED.labelKey()),
                rows(plan, Kind.STAT).stream().map(Row::key).toList(),
                "type, category, both recoil rows, spread and aim speed, in the authored order");
        assertEquals("arg_pack:skeleton_grip.tooltip.type", rows(plan, Kind.STAT).get(0).value(),
                "an untranslated key is shown as written");
        assertEquals("arg_pack:skeleton_grip.tooltip.title", plan.header().overrideKey());
        assertNotNull(plan.tag(), "the type tag is part of the header the block asked for");
        assertEquals("arg_pack:skeleton_grip.type_tag", plan.tag().key());
        assertFalse(plan.tag().uppercase());
        assertEquals(1, rows(plan, Kind.DESCRIPTION).size(),
                "an untranslated description is still a row, never a silent omission");
        assertEquals("arg_pack:skeleton_grip.tooltip.desc", rows(plan, Kind.DESCRIPTION).get(0).key());
        assertTrue(rows(plan, Kind.HINT).isEmpty(), "hold_shift_for_description is false, so there is no hint");

        Plan translated = AttachmentTooltipBuilder.plan(definition, false, ALL_TRANSLATED,
                GunTooltipBuilder.Names.FALLBACK, List.of());
        assertEquals(1, rows(translated, Kind.DESCRIPTION).size());
        assertEquals(rows(plan, Kind.STAT).size(), rows(translated, Kind.STAT).size());
    }

    @Test
    void anAttachmentWithoutATooltipBlockPlansNothing() {
        assertNull(AttachmentTooltipBuilder.plan(attachment("""
                {"feature_type": "weapon_modifiers", "modifiers": {"recoil_multiplier": 0.9}}
                """, "[]"), false, ALL_TRANSLATED, GunTooltipBuilder.Names.FALLBACK, List.of()),
                "an empty block leaves the vanilla tooltip alone");
    }

    private static Plan plan(AttachmentDefinition definition, boolean shiftDown) {
        return plan(definition, shiftDown, List.of());
    }

    private static Plan plan(AttachmentDefinition definition, boolean shiftDown, List<SupportedWeapon> weapons) {
        Plan plan = AttachmentTooltipBuilder.plan(definition, shiftDown, ALL_TRANSLATED,
                GunTooltipBuilder.Names.FALLBACK, weapons);
        assertNotNull(plan, "the document declares a tooltip block, so a plan exists");
        return plan;
    }

    private static List<Row> rows(Plan plan, Kind kind) {
        return plan.rows().stream().filter(row -> row.kind() == kind).collect(Collectors.toList());
    }

    /**
     * @param feature one {@code advanced_features} entry
     * @param tooltip the authored tooltip array
     * @return the parsed attachment
     */
    private static AttachmentDefinition attachment(String feature, String tooltip) {
        String json = """
                {"attachment_name": "x", "attachment_id": "arg_pack:x", "type": "attachment",
                 "attachment_category": "scopes", "attachment_tag_groups": ["arg_scope_default"],
                 "advanced_features": [F], "tooltip": T}
                """.replace("F", feature).replace("T", tooltip);
        try {
            JsonObject document = JsoncReader.parse(json).getAsJsonObject();
            AttachmentDefinition definition = new AttachmentDefinitionParser("arg_pack",
                    "assets/arg_pack/weapons_registry/attachments/scopes/x.json", FILE,
                    new ValidationReport()).parse(document);
            assertNotNull(definition, "the fixture must parse");
            return definition;
        } catch (JsoncReader.JsoncException exception) {
            throw new AssertionError("the fixture is not valid JSONC: " + exception.describe(), exception);
        }
    }
}
