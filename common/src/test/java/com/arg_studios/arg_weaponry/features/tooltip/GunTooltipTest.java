package com.arg_studios.arg_weaponry.features.tooltip;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.features.tooltip.GunTooltip.Entry;
import com.arg_studios.arg_weaponry.features.tooltip.GunTooltip.Formatting;
import com.arg_studios.arg_weaponry.features.tooltip.GunTooltip.Type;
import com.arg_studios.arg_weaponry.features.tooltip.GunTooltipBuilder.PlannedLine;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.AmmoCapacity;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Predicate;

/**
 * The {@code tooltip} block: the ordered array, per-entry colour and formatting, the Shift rules and the legacy form.
 *
 * <p>Documents are read through {@link JsoncReader}, so the {@code //} comments the shipped packs carry are part of what is
 * proven. The plan is asserted instead of the drawn text, because a tooltip line is a translation key plus a value and a
 * headless test has no language file - {@link GunTooltipBuilder#plan} is exactly what the renderer turns into lines.</p>
 */
class GunTooltipTest {

    private static final Predicate<String> ALL_TRANSLATED = key -> true;

    private static final String SHIPPED_AK74M = "assets/arg_weaponry/weapon_packs/arg_default_pack/assets/arg_pack/"
            + "weapons_registry/weapons/assault_rifles/ak74m.json";

    @Test
    void theArrayKeepsItsOrderAndReadsEveryEntryType() {
        GunTooltip tooltip = GunTooltip.parse(object("""
                {
                  "tooltip": [
                    { "show_ammo_capacity": true },
                    { "damage": true },
                    { "show_max_range": true },
                    { "show_which_ammo_it_uses": true },
                    { "show_supported_attachments": true },
                    { "show_supported_attachment_tag_groups": true },
                    { "description": true, "text": "arg_pack:test.desc" }
                  ]
                }
                """));

        assertNotNull(tooltip);
        assertEquals(List.of(Type.AMMO_CAPACITY, Type.DAMAGE, Type.MAX_RANGE, Type.AMMO_USES,
                Type.SUPPORTED_ATTACHMENTS, Type.SUPPORTED_TAG_GROUPS, Type.DESCRIPTION),
                tooltip.entries().stream().map(Entry::type).toList(), "the authored order is kept, not re-sorted");
        assertEquals("arg_pack:test.desc", tooltip.entries().get(6).text());
    }

    @Test
    void showDamageIsAcceptedForTheDamageEntry() {
        GunTooltip tooltip = GunTooltip.parse(object("{\"tooltip\": [{\"show_damage\": true}]}"));

        assertNotNull(tooltip);
        assertEquals(1, tooltip.entries().size());
        assertEquals(Type.DAMAGE, tooltip.entries().get(0).type());
    }

    @Test
    void perEntryColourAndFormattingAreRead() {
        GunTooltip tooltip = GunTooltip.parse(object("""
                {
                  "tooltip": [
                    { "damage": true, "color": "#A070FF", "formatting": ["none"] },
                    { "damage": true, "color": "A070FF", "formatting": ["bold"] },
                    { "damage": true, "color": "red", "formatting": ["italic"] },
                    { "damage": true, "formatting": ["bolt_itatic"] },
                    { "damage": true, "formatting": ["BOLD", "Italic"] },
                    { "damage": true, "formatting": ["underlined", "none"] }
                  ]
                }
                """));

        assertNotNull(tooltip);
        assertEquals(0xA070FF, tooltip.entries().get(0).rgb(), "'#RRGGBB' is read");
        assertEquals(0xA070FF, tooltip.entries().get(1).rgb(), "'RRGGBB' without the hash is read too");
        assertEquals(0xFF5555, tooltip.entries().get(2).rgb(), "a vanilla colour name is read");
        assertEquals(Formatting.NONE, tooltip.entries().get(0).formatting());
        assertEquals(Formatting.BOLD, tooltip.entries().get(1).formatting());
        assertEquals(Formatting.ITALIC, tooltip.entries().get(2).formatting());
        assertEquals(Formatting.ITALIC, tooltip.entries().get(3).formatting(), "'bolt_itatic' is the italic alias");
        assertEquals(Formatting.BOLD_ITALIC, tooltip.entries().get(4).formatting(), "names are case insensitive");
        assertEquals(Formatting.NONE, tooltip.entries().get(5).formatting(), "an unknown format is ignored");
        assertNull(tooltip.entries().get(3).rgb(), "no colour means inherit");
    }

    @Test
    void anInvalidColourFallsBackToGray() {
        GunTooltip tooltip = GunTooltip.parse(object("""
                {"tooltip": [{"damage": true, "color": "#12"}, {"damage": true, "color": "chartreuse"}]}
                """));

        assertNotNull(tooltip);
        assertEquals(GunTooltip.GRAY, tooltip.entries().get(0).rgb(), "an unreadable hex value is gray");
        assertEquals(GunTooltip.GRAY, tooltip.entries().get(1).rgb(), "an unknown name is gray, never a crash");
    }

    @Test
    void entriesWithAFalseOrUnknownKeyAreSkipped() {
        GunTooltip tooltip = GunTooltip.parse(object("""
                {
                  "tooltip": [
                    { "damage": false },
                    { "show_ammo_capacity": "yes" },
                    { "something_else": true },
                    "not an object",
                    { "show_max_range": true }
                  ]
                }
                """));

        assertNotNull(tooltip);
        assertEquals(1, tooltip.entries().size(), "only the one true, recognised entry survives");
        assertEquals(Type.MAX_RANGE, tooltip.entries().get(0).type());
        assertTrue(GunTooltip.parse(object("{\"tooltip\": []}")).isEmpty(), "an empty array shows nothing");
        assertNull(GunTooltip.parse(object("{\"weapon_name\": \"test\"}")), "no block means the vanilla tooltip");
    }

    @Test
    void theDefaultColourFillsInEveryEntryThatHasNone() {
        WeaponDefinition definition = weapon("""
                {
                  "tooltip": [
                    { "default_color_for_all_entries": "A070FF" },
                    { "damage": true },
                    { "show_ammo_capacity": true, "color": "#112233" }
                  ]
                }
                """);

        List<PlannedLine> lines = GunTooltipBuilder.plan(GunTooltip.of(definition), definition, false,
                ALL_TRANSLATED);

        assertEquals(2, lines.size(), "the settings entry is not a line");
        assertEquals(0xA070FF, lines.get(0).rgb(), "the entry without a colour inherits the default");
        assertEquals(0x112233, lines.get(1).rgb(), "an entry with its own colour keeps it");
    }

    @Test
    void theLabelIsWhiteAndTheValueKeepsTheEntryColour() {
        WeaponDefinition coloured = weapon("""
                {"tooltip": [{"damage": true, "color": "#A070FF"}]}
                """);
        List<PlannedLine> colouredLines = GunTooltipBuilder.plan(GunTooltip.of(coloured), coloured, false,
                ALL_TRANSLATED);
        assertEquals(1, colouredLines.size());
        assertEquals(GunTooltip.WHITE, colouredLines.get(0).labelRgb(), "the label is white by default");
        assertEquals(0xA070FF, colouredLines.get(0).rgb(), "the value keeps the entry colour");

        WeaponDefinition plain = weapon("{\"tooltip\": [{\"damage\": true}]}");
        List<PlannedLine> plainLines = GunTooltipBuilder.plan(GunTooltip.of(plain), plain, false, ALL_TRANSLATED);
        assertEquals(GunTooltip.WHITE, plainLines.get(0).labelRgb(), "white is the label default");
        assertEquals(GunTooltip.GRAY, plainLines.get(0).rgb(), "gray stays the value default");
    }

    @Test
    void labelColourChangesOnlyTheLabel() {
        WeaponDefinition definition = weapon("""
                {"tooltip": [{"damage": true, "color": "#A070FF", "label_color": "#00FF00"}]}
                """);

        List<PlannedLine> lines = GunTooltipBuilder.plan(GunTooltip.of(definition), definition, false,
                ALL_TRANSLATED);

        assertEquals(0x00FF00, lines.get(0).labelRgb(), "'label_color' colours the label");
        assertEquals(0xA070FF, lines.get(0).rgb(), "and the value is unchanged");
    }

    @Test
    void theDefaultLabelColourFillsInLabelsWithoutOne() {
        WeaponDefinition definition = weapon("""
                {
                  "tooltip": [
                    { "default_color_for_all_entries": "A070FF",
                      "default_label_color_for_all_entries": "#123456" },
                    { "damage": true },
                    { "show_ammo_capacity": true, "label_color": "red" }
                  ]
                }
                """);

        List<PlannedLine> lines = GunTooltipBuilder.plan(GunTooltip.of(definition), definition, false,
                ALL_TRANSLATED);

        assertEquals(2, lines.size());
        assertEquals(0x123456, lines.get(0).labelRgb(), "the label inherits the default label colour");
        assertEquals(0xA070FF, lines.get(0).rgb(), "the value keeps the default value colour");
        assertEquals(0xFF5555, lines.get(1).labelRgb(), "an entry's own label colour wins");
        assertEquals(0xA070FF, lines.get(1).rgb());
    }

    @Test
    void formattingAppliesToBothParts() {
        WeaponDefinition definition = weapon("""
                {"tooltip": [{"damage": true, "formatting": ["bold"]}]}
                """);

        List<PlannedLine> lines = GunTooltipBuilder.plan(GunTooltip.of(definition), definition, false,
                ALL_TRANSLATED);

        assertTrue(lines.get(0).bold());
    }

    @Test
    void withoutADefaultColourTheEntriesAreGray() {
        WeaponDefinition definition = weapon("{\"tooltip\": [{\"damage\": true}]}");

        List<PlannedLine> lines = GunTooltipBuilder.plan(GunTooltip.of(definition), definition, false,
                ALL_TRANSLATED);

        assertEquals(1, lines.size());
        assertEquals(GunTooltip.GRAY, lines.get(0).rgb());
    }

    @Test
    void theDescriptionIsShownOnlyWhileShiftIsHeld() {
        WeaponDefinition definition = weapon("""
                {
                  "tooltip": [
                    { "description": true, "hold_shift_for_description": true, "text": "arg_pack:test.desc" }
                  ]
                }
                """);
        GunTooltip config = GunTooltip.of(definition);

        List<PlannedLine> withoutShift = GunTooltipBuilder.plan(config, definition, false, ALL_TRANSLATED);
        assertEquals(1, withoutShift.size());
        assertEquals(GunTooltipBuilder.HOLD_SHIFT_DESCRIPTION_KEY, withoutShift.get(0).labelKey());
        assertTrue(withoutShift.get(0).hint());

        List<PlannedLine> withShift = GunTooltipBuilder.plan(config, definition, true, ALL_TRANSLATED);
        assertEquals(1, withShift.size());
        assertEquals("arg_pack:test.desc", withShift.get(0).labelKey(), "the description itself is shown");
        assertFalse(withShift.get(0).hint());

        // A key the language does not translate is skipped, and asks for no hint either.
        assertTrue(GunTooltipBuilder.plan(config, definition, false, key -> false).isEmpty());
    }

    @Test
    void aLongListUsesTheAttachmentsHintAndSharesItWithADescription() {
        WeaponDefinition listOnly = weapon("""
                {
                  "supported_attachments": ["a_one", "b_two", "c_three", "d_four"],
                  "tooltip": [ { "show_supported_attachments": true } ]
                }
                """);
        List<PlannedLine> held = GunTooltipBuilder.plan(GunTooltip.of(listOnly), listOnly, false, ALL_TRANSLATED);
        assertEquals(1, held.size(), "four entries collapse behind Shift");
        assertEquals(GunTooltipBuilder.HOLD_SHIFT_KEY, held.get(0).labelKey());

        List<PlannedLine> expanded = GunTooltipBuilder.plan(GunTooltip.of(listOnly), listOnly, true, ALL_TRANSLATED);
        assertEquals(5, expanded.size(), "Shift expands it into a header and one line per entry");
        assertEquals(GunTooltipBuilder.SUPPORTED_ATTACHMENTS_KEY, expanded.get(0).labelKey());
        assertEquals(GunTooltipBuilder.LIST_ITEM_PREFIX + "d_four", expanded.get(4).labelLiteral());

        WeaponDefinition both = weapon("""
                {
                  "supported_attachments": ["a_one", "b_two", "c_three", "d_four"],
                  "tooltip": [
                    { "description": true, "hold_shift_for_description": true, "text": "arg_pack:test.desc" },
                    { "show_supported_attachments": true }
                  ]
                }
                """);
        List<PlannedLine> shared = GunTooltipBuilder.plan(GunTooltip.of(both), both, false, ALL_TRANSLATED);
        assertEquals(1, shared.size(), "a description and a long list share one hint instead of showing two");
        assertEquals(GunTooltipBuilder.HOLD_SHIFT_DETAILS_KEY, shared.get(0).labelKey());
    }

    @Test
    void theLegacyObjectFormStillWorks() {
        GunTooltip tooltip = GunTooltip.parse(object("""
                {
                  "tooltip": { "show_damage": true, "show_ammo_capacity": true,
                               "description": "arg_pack:test.desc" }
                }
                """));

        assertNotNull(tooltip);
        assertEquals(List.of(Type.DAMAGE, Type.AMMO_CAPACITY, Type.DESCRIPTION),
                tooltip.entries().stream().map(Entry::type).toList());
        assertEquals("arg_pack:test.desc", tooltip.entries().get(2).text());
        assertNull(tooltip.defaultRgb());
    }

    @Test
    void theShippedAk74mBlockParsesWithItsComments() throws Exception {
        JsonObject document = JsoncReader.parse(Files.readString(packRoot().resolve(SHIPPED_AK74M),
                StandardCharsets.UTF_8)).getAsJsonObject();

        GunTooltip tooltip = GunTooltip.parse(document);

        assertNotNull(tooltip, "the shipped block is an array and is read");
        assertEquals(List.of(Type.DAMAGE, Type.AMMO_CAPACITY, Type.MAX_RANGE, Type.AMMO_USES,
                Type.SUPPORTED_ATTACHMENTS, Type.SUPPORTED_TAG_GROUPS, Type.DESCRIPTION),
                tooltip.entries().stream().map(Entry::type).toList(), "the array order the pack authored is kept");
        assertEquals(0xA070FF, tooltip.entries().get(0).rgb(), "the authored '#A070FF' is read");
        assertEquals(Formatting.NONE, tooltip.entries().get(0).formatting());
        assertEquals("arg_weaponry:textures/gui/tooltip/damage.png", tooltip.entries().get(0).icon());
        assertTrue(tooltip.entries().get(0).showBar(), "the shipped damage line draws a bar");
        assertEquals(20.0, tooltip.entries().get(0).barMax());
        Entry description = tooltip.entries().get(6);
        assertEquals("arg_pack:ak74m.tooltip.desc", description.text());
        assertTrue(description.holdShift(), "the shipped description is held behind Shift");
    }

    @Test
    void theIconAndBarKeysAreRead() {
        GunTooltip tooltip = GunTooltip.parse(object("""
                {
                  "tooltip": [
                    { "damage": true, "icon": "arg_weaponry:textures/gui/tooltip/damage.png",
                      "show_bar": true, "bar_max": 20, "bar_color": "#FF0000" }
                  ]
                }
                """));

        assertNotNull(tooltip);
        Entry entry = tooltip.entries().get(0);
        assertEquals("arg_weaponry:textures/gui/tooltip/damage.png", entry.icon());
        assertTrue(entry.showBar());
        assertEquals(20.0, entry.barMax());
        assertEquals(0xFF0000, entry.barColor());
    }

    @Test
    void theBarFillsProportionallyAndClamps() {
        WeaponDefinition half = weapon("""
                {"tooltip": [{"damage": true, "show_bar": true, "bar_max": 16}]}
                """);
        assertEquals(5, GunTooltipBuilder.plan(GunTooltip.of(half), half, false, ALL_TRANSLATED).get(0).barFilled(),
                "8 of 16 is half of the ten segments");

        WeaponDefinition over = weapon("""
                {"tooltip": [{"damage": true, "show_bar": true, "bar_max": 1}]}
                """);
        assertEquals(GunTooltipBuilder.BAR_SEGMENTS,
                GunTooltipBuilder.plan(GunTooltip.of(over), over, false, ALL_TRANSLATED).get(0).barFilled(),
                "a value above the maximum stops at a full bar");

        WeaponDefinition none = weapon("""
                {"tooltip": [{"damage": true, "show_bar": true, "bar_max": 1000}]}
                """);
        assertEquals(0, GunTooltipBuilder.plan(GunTooltip.of(none), none, false, ALL_TRANSLATED).get(0).barFilled(),
                "a tiny value fills nothing but still draws the bar");

        WeaponDefinition noBar = weapon("""
                {"tooltip": [{"damage": true}]}
                """);
        assertEquals(-1, GunTooltipBuilder.plan(GunTooltip.of(noBar), noBar, false, ALL_TRANSLATED).get(0).barFilled(),
                "no bar when none is asked for");
    }

    @Test
    void spacerEntriesAndSpacerAfterAddBlankLines() {
        WeaponDefinition definition = weapon("""
                {
                  "tooltip": [
                    { "damage": true, "spacer_after": true },
                    { "spacer": true },
                    { "show_ammo_capacity": true }
                  ]
                }
                """);

        List<PlannedLine> lines = GunTooltipBuilder.plan(GunTooltip.of(definition), definition, false,
                ALL_TRANSLATED);

        assertEquals(4, lines.size());
        assertFalse(lines.get(0).spacer());
        assertTrue(lines.get(1).spacer(), "'spacer_after' adds a blank line after the entry");
        assertTrue(lines.get(2).spacer(), "and a 'spacer' entry is a blank line of its own");
        assertFalse(lines.get(3).spacer());
    }

    @Test
    void attachmentListsBecomeAHeaderAndOneLinePerItem() {
        WeaponDefinition definition = weapon("""
                {
                  "supported_attachments": ["a_one", "b_two"],
                  "supported_attachment_tag_groups": ["arg_group_one"],
                  "tooltip": [
                    { "show_supported_attachments": true },
                    { "show_supported_attachment_tag_groups": true }
                  ]
                }
                """);

        List<PlannedLine> lines = GunTooltipBuilder.plan(GunTooltip.of(definition), definition, false,
                ALL_TRANSLATED);

        assertEquals(5, lines.size(), "two headers and one line per entry");
        assertEquals(GunTooltipBuilder.SUPPORTED_ATTACHMENTS_KEY, lines.get(0).labelKey());
        assertEquals(GunTooltipBuilder.LIST_ITEM_PREFIX + "a_one", lines.get(1).labelLiteral(),
                "an attachment no definition claims falls back to its id");
        assertEquals(GunTooltipBuilder.LIST_ITEM_PREFIX + "b_two", lines.get(2).labelLiteral());
        assertEquals(GunTooltipBuilder.SUPPORTED_GROUPS_KEY, lines.get(3).labelKey());
        assertEquals(GunTooltipBuilder.LIST_ITEM_PREFIX + "arg_group_one", lines.get(4).labelLiteral());
    }

    @Test
    void aDescriptionIsWrappedAtWordBoundaries() {
        assertEquals(List.of("one two", "three"), GunTooltipBuilder.wrap("one two three", 7));
        assertEquals(List.of("a", "b"), GunTooltipBuilder.wrap("a\nb", 40), "a forced break is kept");
        assertEquals(List.of("abcd", "efgh", "ij"), GunTooltipBuilder.wrap("abcdefghij", 4),
                "a word longer than the line is broken instead of overflowing");
        assertTrue(GunTooltipBuilder.wrap(null, 40).isEmpty());
    }

    @Test
    void theWrapWidthComesFromTheEntryThenTheSettingsThenTheDefault() {
        WeaponDefinition byDefault = weapon("""
                {"tooltip": [{"description": true, "text": "arg_pack:test.desc"}]}
                """);
        assertEquals(GunTooltipBuilder.DEFAULT_MAX_CHARS,
                GunTooltipBuilder.plan(GunTooltip.of(byDefault), byDefault, false, ALL_TRANSLATED).get(0).maxChars());

        WeaponDefinition fromSettings = weapon("""
                {"tooltip": [{"max_characters_per_line": 24},
                             {"description": true, "text": "arg_pack:test.desc"}]}
                """);
        assertEquals(24, GunTooltipBuilder.plan(GunTooltip.of(fromSettings), fromSettings, false, ALL_TRANSLATED)
                .get(0).maxChars(), "the settings entry sets the default width");

        WeaponDefinition fromEntry = weapon("""
                {"tooltip": [{"max_characters_per_line": 24},
                             {"description": true, "text": "arg_pack:test.desc", "max_characters_per_line": 12}]}
                """);
        assertEquals(12, GunTooltipBuilder.plan(GunTooltip.of(fromEntry), fromEntry, false, ALL_TRANSLATED)
                .get(0).maxChars(), "the entry's own width wins");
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

    private static Path packRoot() throws Exception {
        URL url = GunTooltipTest.class.getClassLoader()
                .getResource("assets/arg_weaponry/weapon_packs/arg_default_pack");
        if (url != null && "file".equals(url.getProtocol())) {
            return Path.of(url.toURI()).getParent().getParent().getParent().getParent();
        }
        Path fallback = Path.of("src/main/resources");
        assertTrue(Files.isDirectory(fallback), "the bundled content pack must be reachable from the test");
        return fallback;
    }
}
