package com.arg_studios.arg_weaponry.features.tooltip;

import com.arg_studios.arg_weaponry.features.tooltip.GunTooltipBuilder.Kind;
import com.arg_studios.arg_weaponry.features.tooltip.GunTooltipBuilder.Plan;
import com.arg_studios.arg_weaponry.features.tooltip.GunTooltipBuilder.Row;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.AmmoCapacity;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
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
 * Checks the planned gun tooltip: which rows appear, in which order, with which colours, how full each bar is and how the
 * description is wrapped. The plan is pure data, so no client is needed.
 */
class GunTooltipTest {

    /** Pretends every translation key exists. */
    private static final Predicate<String> ALL_TRANSLATED = key -> true;

    @Test
    void dividersSeparateTheHeaderStatsAttachmentsAndDescription() {
        WeaponDefinition definition = weapon("""
                {"tooltip": [{"damage": true}, {"show_ammo_capacity": true}, {"show_max_range": true},
                             {"show_supported_attachments": true},
                             {"description": true, "text": "arg_pack:test.desc"}],
                 "supported_attachments": ["arg_pack:scope"],
                 "supported_attachment_tag_groups": []}
                """);
        List<Kind> kinds = plan(definition, false).rows().stream().map(Row::kind).toList();
        assertEquals(List.of(Kind.DIVIDER, Kind.STAT, Kind.STAT, Kind.STAT, Kind.DIVIDER, Kind.SECTION,
                Kind.ITEM, Kind.DIVIDER, Kind.DESCRIPTION), kinds,
                "every group - stats, attachments, description - opens with its own divider");
        assertFalse(kinds.contains(Kind.HINT), "nothing is hidden, so there is no Shift hint");
    }

    @Test
    void barsFollowTheValueAndClampAtBothEnds() {
        WeaponDefinition definition = weapon("""
                {"damage": 8.0, "tooltip": [{"damage": true}, {"show_max_range": true,
                            "bar_max": 300}]}
                """);
        List<Row> stats = stats(definition, false);
        assertEquals(4, stats.get(0).barFilled(), "8 of 20 is 4 of 10 segments");
        assertEquals(GunTooltipBuilder.DAMAGE_BAR_RGB, stats.get(0).barColor());
        assertEquals(4, stats.get(1).barFilled(), "120 of 300 is 4 of 10 segments");
        assertEquals(GunTooltipBuilder.RANGE_BAR_RGB, stats.get(1).barColor());
        assertEquals("120m", stats.get(1).value());

        WeaponDefinition huge = weapon("""
                {"damage": 900.0, "tooltip": [{"damage": true}]}
                """);
        assertEquals(GunTooltipBuilder.BAR_SEGMENTS, stats(huge, false).get(0).barFilled(), "a full bar clamps at ten");

        WeaponDefinition none = weapon("""
                {"damage": 0.0, "tooltip": [{"damage": true, "bar_max": 20}]}
                """);
        assertEquals(0, stats(none, false).get(0).barFilled(), "an empty bar clamps at zero");
    }

    @Test
    void entriesOverrideTheirColoursBarAndLabel() {
        WeaponDefinition definition = weapon("""
                {"tooltip": [{"damage": true, "color": "#123456", "label_color": "red",
                              "bar_color": "#00FF00", "bar_max": 10},
                             {"show_ammo_capacity": true, "show_bar": false}]}
                """);
        List<Row> stats = stats(definition, false);
        assertEquals(0x123456, stats.get(0).valueRgb());
        assertEquals(0xFF5555, stats.get(0).labelRgb(), "the vanilla colour names are accepted too");
        assertEquals(0x00FF00, stats.get(0).barColor());
        assertEquals(8, stats.get(0).barFilled(), "8 of the overridden maximum of 10 fills 8 segments");
        assertEquals(-1, stats.get(1).barFilled(), "show_bar:false draws no bar");
        assertEquals(GunTooltipBuilder.LABEL_RGB, stats.get(1).labelRgb(), "the label default is white");
        assertEquals(GunTooltipBuilder.VALUE_RGB, stats.get(1).valueRgb());
    }

    @Test
    void theTypeTagIsOptionalAndReadsTheSettingsEntry() {
        WeaponDefinition tagged = weapon("""
                {"tooltip": [{"type_tag": "arg_pack:test.type_tag"}, {"damage": true}]}
                """);
        Plan plan = plan(tagged, false);
        assertEquals("arg_pack:test.type_tag", plan.typeTagKey());
        assertEquals("item.arg_pack.test_rifle", plan.titleKey(), "the header keeps the item's own name key");

        WeaponDefinition plain = weapon("""
                {"tooltip": [{"damage": true}]}
                """);
        assertNull(plan(plain, false).typeTagKey(), "without a key the header omits the tag");
    }

    @Test
    void attachmentsListThreeNamesAndFallBackToTheirId() {
        WeaponDefinition definition = weapon("""
                {"tooltip": [{"show_supported_attachments": true}],
                 "supported_attachments": ["arg_pack:scope", "arg_pack:grip", "arg_pack:suppressor",
                                           "arg_pack:laser"]}
                """);
        List<Row> items = rows(plan(definition, false), Kind.ITEM);
        assertEquals(3, items.size(), "only the first three are listed without Shift");
        assertEquals("arg_pack:scope", items.get(0).text(), "an unresolved attachment falls back to its id");
        assertEquals(4, rows(plan(definition, true), Kind.ITEM).size(), "Shift shows the rest");
        assertEquals(List.of("arg_pack:scope", "arg_pack:grip", "arg_pack:suppressor"),
                items.stream().map(Row::text).toList());
    }

    @Test
    void descriptionsWrapAtWordBoundaries() {
        assertEquals(List.of("one two three", "four"), GunTooltipBuilder.wrap("one two three four", 13));
        assertEquals(List.of("one two", "three", "four"), GunTooltipBuilder.wrap("one two three four", 8));
        assertEquals(List.of("first", "second"), GunTooltipBuilder.wrap("first\nsecond", 40),
                "a newline forces a break");
        assertEquals(List.of("abcdefgh", "ij"), GunTooltipBuilder.wrap("abcdefghij", 8),
                "a word wider than the line is split");
        assertTrue(GunTooltipBuilder.wrap("", 40).isEmpty());
        WeaponDefinition definition = weapon("""
                {"tooltip": [{"max_characters_per_line": 24},
                             {"description": true, "text": "arg_pack:test.desc"}]}
                """);
        assertEquals(24, rows(plan(definition, false), Kind.DESCRIPTION).get(0).maxChars(),
                "the settings entry sets the default width");
        WeaponDefinition narrow = weapon("""
                {"tooltip": [{"max_characters_per_line": 24},
                             {"description": true, "text": "arg_pack:test.desc", "max_characters_per_line": 12}]}
                """);
        assertEquals(12, rows(plan(narrow, false), Kind.DESCRIPTION).get(0).maxChars(),
                "the entry's own width wins");
        WeaponDefinition byDefault = weapon("""
                {"tooltip": [{"description": true, "text": "arg_pack:test.desc"}]}
                """);
        assertEquals(GunTooltipBuilder.DEFAULT_MAX_CHARS,
                rows(plan(byDefault, false), Kind.DESCRIPTION).get(0).maxChars());
    }

    @Test
    void theShiftHintAppearsOnlyWhenSomethingIsHidden() {
        WeaponDefinition plain = weapon("""
                {"tooltip": [{"damage": true}, {"description": true, "text": "arg_pack:test.desc"}]}
                """);
        assertFalse(plan(plain, false).rows().stream().anyMatch(row -> row.kind() == Kind.HINT),
                "a short tooltip hides nothing");

        WeaponDefinition groups = weapon("""
                {"tooltip": [{"damage": true}], "supported_attachment_tag_groups": ["arg_pack:optics"]}
                """);
        Plan hidden = plan(groups, false);
        assertEquals(Kind.HINT, hidden.rows().get(hidden.rows().size() - 1).kind(),
                "the hint closes the body");
        assertEquals(GunTooltipBuilder.HOLD_SHIFT_KEY, hidden.rows().get(hidden.rows().size() - 1).key());
        Plan shown = plan(groups, true);
        assertFalse(shown.rows().stream().anyMatch(row -> row.kind() == Kind.HINT),
                "while Shift is held the hint is replaced by the details");
        assertEquals(List.of("arg_pack:optics"), rows(shown, Kind.ITEM).stream().map(Row::text).toList());

        WeaponDefinition heldDescription = weapon("""
                {"tooltip": [{"damage": true},
                             {"description": true, "hold_shift_for_description": true,
                              "text": "arg_pack:test.desc"}]}
                """);
        assertTrue(rows(plan(heldDescription, false), Kind.DESCRIPTION).isEmpty(),
                "a held description is hidden without Shift");
        assertEquals(1, rows(plan(heldDescription, true), Kind.DESCRIPTION).size());
    }

    @Test
    void thePlanRecordsTheShiftStateItWasBuiltWith() {
        WeaponDefinition definition = weapon("""
                {"tooltip": [{"damage": true}],
                 "supported_attachment_tag_groups": ["arg_pack:optics"]}
                """);
        Plan hidden = plan(definition, false);
        Plan shown = plan(definition, true);

        assertFalse(hidden.shiftDown());
        assertTrue(shown.shiftDown(), "the plan remembers the key state, so a renderer can spot a stale one");
        assertEquals(Kind.HINT, hidden.rows().get(hidden.rows().size() - 1).kind());
        assertFalse(shown.rows().stream().anyMatch(row -> row.kind() == Kind.HINT),
                "the details replace the hint");
        assertEquals(List.of("arg_pack:optics"), rows(shown, Kind.ITEM).stream().map(Row::text).toList());
    }

    @Test
    void aMissingTooltipBlockPlansNothing() {
        assertNull(GunTooltipBuilder.plan(weapon("{\"damage\": 8.0}"), false, ALL_TRANSLATED),
                "a gun without the block keeps the vanilla tooltip");
        assertNull(GunTooltipBuilder.plan(null, false, ALL_TRANSLATED));
    }

    private static Plan plan(WeaponDefinition definition, boolean shiftDown) {
        Plan plan = GunTooltipBuilder.plan(definition, shiftDown, ALL_TRANSLATED);
        assertNotNull(plan, "the document declares a tooltip block, so a plan exists");
        return plan;
    }

    private static List<Row> rows(Plan plan, Kind kind) {
        return plan.rows().stream().filter(row -> row.kind() == kind).collect(Collectors.toList());
    }

    private static List<Row> stats(WeaponDefinition definition, boolean shiftDown) {
        return rows(plan(definition, shiftDown), Kind.STAT);
    }

    /**
     * @param json a weapon document with a {@code tooltip} block
     * @return a weapon definition carrying that document
     */
    private static WeaponDefinition weapon(String json) {
        JsonObject source = object(json);
        return new WeaponDefinition(
                new ResourceId("arg_pack", "weapons/test"),
                new ResourceId("arg_pack", "weapons/test"),
                "arg_pack:test_rifle",
                source.has("weapon_name") ? source.get("weapon_name").getAsString() : "test_rifle",
                com.arg_studios.arg_weaponry.weapon.WeaponType.GUN,
                new ResourceId("arg_pack", "weapons/test_rifle"),
                List.of(),
                source.has("damage") ? source.get("damage").getAsDouble() : 8.0,
                AmmoCapacity.of(30),
                List.of(),
                1,
                false,
                WeaponDefinition.DEFAULT_TIME_BETWEEN_BURSTS,
                600,
                null,
                null,
                null,
                null,
                null,
                List.of(),
                List.of(),
                null,
                java.util.Map.of(),
                java.util.Map.of(),
                null,
                null,
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                120.0,
                null,
                source);
    }

    private static JsonObject object(String json) {
        try {
            return JsoncReader.parse(json).getAsJsonObject();
        } catch (JsoncReader.JsoncException exception) {
            throw new AssertionError("the test document is not valid JSONC: " + exception.describe(), exception);
        }
    }
}
