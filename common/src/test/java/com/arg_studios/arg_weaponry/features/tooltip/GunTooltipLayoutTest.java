package com.arg_studios.arg_weaponry.features.tooltip;

import com.arg_studios.arg_weaponry.features.tooltip.GunTooltipBuilder.Kind;
import com.arg_studios.arg_weaponry.features.tooltip.GunTooltipLayout.Layout;
import com.arg_studios.arg_weaponry.features.tooltip.GunTooltipLayout.Line;
import com.arg_studios.arg_weaponry.features.tooltip.GunTooltipLayout.Placed;
import com.arg_studios.arg_weaponry.features.tooltip.GunTooltipLayout.Widths;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The measured gun tooltip panel: the width is the widest row plus the padding, the columns sit after the widest label and
 * the widest value, and the height grows with every wrapped line. The font is stubbed as six pixels per character, which is
 * what makes the arithmetic of the real font assertable in a headless test.
 */
class GunTooltipLayoutTest {

    /** A value long enough to run past the bar column. */
    private static final String USES = "5.45x39mm, 7.62x39mm";

    /** Six pixels per character, like a fixed-width font, plus one pixel per letter when it is bold. */
    private static final Widths WIDTHS = (text, bold) -> text.length() * 6 + (bold ? text.length() : 0);

    /**
     * @param text the text to measure in plain style
     * @return its width
     */
    private static int w(String text) {
        return WIDTHS.of(text, false);
    }

    @Test
    void theWidthIsTheWidestRowAndNothingDrawsOutside() {
        List<Line> lines = List.of(
                new Line(Kind.DIVIDER, null, null, List.of(), 0, 0, -1, 0),
                new Line(Kind.STAT, "Damage", "8", List.of(), 0, 0, 4, 0),
                new Line(Kind.SECTION, "ATTACHMENTS", null, List.of(), 0, 0, -1, 0),
                new Line(Kind.ITEM, "Reflex Sight", null, List.of(), 0, 0, -1, 0),
                new Line(Kind.HINT, "Hold Shift for more details", null, List.of(), 0, 0, -1, 0));

        Layout layout = GunTooltipLayout.layout("AK-74M", true, "ASSAULT RIFLE", false, null, lines, WIDTHS);

        int hint = GunTooltipLayout.PAD + w("Hold Shift for more details") + GunTooltipLayout.PAD;
        assertEquals(hint, layout.width(), "the hint row is the widest, so it sets the panel width");
        for (Placed row : layout.rows()) {
            assertTrue(rightEdge(layout, row) <= layout.width(), "row " + row.kind() + " stays inside the panel");
        }
    }

    @Test
    void theColumnsStartAfterTheWidestLabelAndTheWidestValueThatHasABar() {
        List<Line> lines = List.of(
                new Line(Kind.STAT, "Ammo", "30", List.of(), 0, 0, 7, 0),
                new Line(Kind.STAT, "Uses", USES, List.of(), 0, 0, -1, 0));

        Layout layout = GunTooltipLayout.layout("AK-74M", true, null, false, null, lines, WIDTHS);

        assertEquals(GunTooltipLayout.PAD + w("Ammo") + GunTooltipLayout.GAP, layout.valueX());
        assertEquals(layout.valueX() + w("30") + GunTooltipLayout.GAP, layout.barX(),
                "only the values that carry a bar move the bar column: the longer Uses value does not");
        assertTrue(layout.valueX() + w(USES) > layout.barX(),
                "the barless row is allowed to start past the bar column");
        assertEquals(layout.valueX() + w(USES) + GunTooltipLayout.PAD, layout.width(),
                "and it is what widens the panel here, so nothing is cut off");
        assertTrue(layout.barX() + GunTooltipLayout.BAR_WIDTH <= layout.width(),
                "the bar still ends inside the panel");
    }

    @Test
    void aSectionHeaderIsMeasuredWithItsExtraLetterSpacing() {
        List<Line> lines = List.of(new Line(Kind.SECTION, "ATTACHMENTS", null, List.of(), 0, 0, -1, 0));

        Layout layout = GunTooltipLayout.layout("A", true, null, false, null, lines, WIDTHS);

        int spaced = w("ATTACHMENTS") + GunTooltipLayout.SECTION_LETTER_SPACING * ("ATTACHMENTS".length() - 1);
        assertEquals(GunTooltipLayout.PAD + spaced + GunTooltipLayout.PAD, layout.width(),
                "the header is drawn letter by letter, so the reserved width has to grow with it");
    }

    @Test
    void theHeightCountsEveryWrappedDescriptionLine() {
        List<Line> oneLine = List.of(
                new Line(Kind.DIVIDER, null, null, List.of(), 0, 0, -1, 0),
                new Line(Kind.DESCRIPTION, null, null, List.of("a short description"), 0, 0, -1, 0));
        List<Line> threeLines = List.of(
                new Line(Kind.DIVIDER, null, null, List.of(), 0, 0, -1, 0),
                new Line(Kind.DESCRIPTION, null, null, List.of("one", "two", "three"), 0, 0, -1, 0));

        Layout shortPanel = GunTooltipLayout.layout("AK-74M", true, null, false, null, oneLine, WIDTHS);
        Layout wrappedPanel = GunTooltipLayout.layout("AK-74M", true, null, false, null, threeLines, WIDTHS);

        assertEquals(2 * GunTooltipLayout.LINE, wrappedPanel.height() - shortPanel.height(),
                "two extra wrapped lines add two line heights");
        assertEquals(shortPanel.bodyTop() + GunTooltipLayout.DIVIDER_HEIGHT + 3 * GunTooltipLayout.LINE
                + GunTooltipLayout.PAD_Y, wrappedPanel.height());
    }

    @Test
    void aBoldTitleIsMeasuredWiderAndNeverReachesTheTypeTag() {
        List<Line> lines = List.of(new Line(Kind.DIVIDER, null, null, List.of(), 0, 0, -1, 0));

        Layout plain = GunTooltipLayout.layout("AK-74M", false, "Assault Rifle", false, null, lines, WIDTHS);
        Layout bold = GunTooltipLayout.layout("AK-74M", true, "Assault Rifle", false, null, lines, WIDTHS);

        assertEquals("AK-74M".length(), bold.width() - plain.width(),
                "the bold title is one pixel per letter wider, so it widens the panel");
        assertEquals(bold.width() - GunTooltipLayout.PAD - w("Assault Rifle"), bold.tagX(),
                "the tag is right aligned in the panel the measurement produced");
        assertTrue(bold.tagX() - (GunTooltipLayout.PAD + WIDTHS.of("AK-74M", true))
                >= GunTooltipLayout.HEADER_MIN_GAP, "the title and the tag keep their minimum gap");
    }

    @Test
    void thePackLineAddsItsOwnRowToTheHeader() {
        List<Line> lines = List.of(new Line(Kind.STAT, "Damage", "8", List.of(), 0, 0, 4, 0));

        Layout withoutPack = GunTooltipLayout.layout("AK-74M", true, null, false, null, lines, WIDTHS);
        Layout withPack = GunTooltipLayout.layout("AK-74M", true, null, false, "ARG Default Pack Extended Edition", lines, WIDTHS);

        assertEquals(withoutPack.height() + GunTooltipLayout.LINE, withPack.height());
        assertFalse(withoutPack.hasPack());
        assertTrue(withPack.hasPack());
        assertEquals(GunTooltipLayout.PAD + w("ARG Default Pack Extended Edition") + GunTooltipLayout.PAD, withPack.width(),
                "a pack name wider than every row still fits the panel");
    }

    @Test
    void aValueWiderThanTheColumnWrapsUnderIt() {
        String uses = "5.45x39mm, 7.62x39mm, 5.56x45mm NATO";
        assertTrue(w(uses) > GunTooltipLayout.MAX_VALUE_WIDTH, "the fixture really is too wide");
        List<Line> lines = List.of(new Line(Kind.STAT, "Uses", uses, List.of(), 0, 0, -1, 0));

        Layout layout = GunTooltipLayout.layout("AK-74M", true, null, false, null, lines, WIDTHS);
        Placed row = layout.rows().get(0);

        assertTrue(row.valueBelowLabel(), "the value moves to the line under the label");
        assertTrue(row.valueLines().size() > 1, "and wraps there instead of widening the panel forever");
        for (String line : row.valueLines()) {
            assertTrue(w(line) <= GunTooltipLayout.MAX_VALUE_WIDTH, "no value line is wider than the column");
        }
        assertEquals(GunTooltipLayout.LINE * (1 + row.valueLines().size()), row.height());
        assertTrue(layout.width() <= GunTooltipLayout.PAD + w("Uses") + GunTooltipLayout.GAP
                + GunTooltipLayout.MAX_VALUE_WIDTH + GunTooltipLayout.PAD, "the panel stops growing at the column limit");
    }

    private static int rightEdge(Layout layout, Placed row) {
        return switch (row.kind()) {
            case DIVIDER -> layout.width();
            case STAT -> (row.barFilled() >= 0 ? layout.barX() + GunTooltipLayout.BAR_WIDTH
                    : layout.valueX() + w(row.valueLines().isEmpty() ? "" : row.valueLines().get(0)))
                    + GunTooltipLayout.PAD;
            case ITEM -> GunTooltipLayout.PAD + GunTooltipLayout.ITEM_INDENT + w(row.label())
                    + GunTooltipLayout.PAD;
            case SECTION -> GunTooltipLayout.PAD + GunTooltipLayout.sectionWidth(row.label(), WIDTHS)
                    + GunTooltipLayout.PAD;
            case DESCRIPTION -> GunTooltipLayout.PAD + widestOf(row.valueLines()) + GunTooltipLayout.PAD;
            default -> GunTooltipLayout.PAD + w(row.label()) + GunTooltipLayout.PAD;
        };
    }

    private static int widestOf(List<String> lines) {
        int widest = 0;
        for (String line : lines) {
            widest = Math.max(widest, w(line));
        }
        return widest;
    }
}
