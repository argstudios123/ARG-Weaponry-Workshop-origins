package com.arg_studios.arg_weaponry.features.tooltip;

import com.arg_studios.arg_weaponry.features.tooltip.GunTooltipBuilder.Kind;

import java.util.ArrayList;
import java.util.List;

/**
 * Measures the gun tooltip panel: how wide it has to be, how tall it ends up and where every row, column and bar sits.
 *
 * <p>The layout is a pure function of the resolved rows and of a text width function, so a headless test can assert the
 * arithmetic with a stub and the client can assert it with the real font - the same numbers drive both. Nothing is
 * hard-coded: the value column starts after the widest label, the bar column after the widest value, and the panel is as
 * wide as its widest row plus the padding, so no row can ever draw outside it.</p>
 */
public final class GunTooltipLayout {

    /** Horizontal padding inside the panel. */
    public static final int PAD = 9;

    /** Vertical padding above the title and below the last row. */
    public static final int PAD_Y = 7;

    /** The distance between two text rows: the font height plus two pixels of breathing room. */
    public static final int LINE = 12;

    /** The gap between two columns. */
    public static final int GAP = 6;

    /** The width of a bar. */
    public static final int BAR_WIDTH = 40;

    /** The height of a bar. */
    public static final int BAR_HEIGHT = 2;

    /** How far the bar sits above the baseline of its row. */
    public static final int BAR_OFFSET = 4;

    /** The height of a divider row: four pixels above the 1px line and four below it. */
    public static final int DIVIDER_HEIGHT = 9;

    /** How far the divider line sits below the top of its row. */
    public static final int DIVIDER_OFFSET = 4;

    /** A value wider than this wraps under the value column instead of widening the panel. */
    public static final int MAX_VALUE_WIDTH = 200;

    /** The narrowest panel, so a tooltip with two short rows still looks like a panel. */
    public static final int MIN_WIDTH = 80;

    /** The accent strip across the top of the panel. */
    public static final int STRIP_HEIGHT = 2;

    /** The space between the header and the first row. */
    public static final int HEADER_GAP = 3;

    /** The least space between the title and the type tag, so a long pair still reads as two labels. */
    public static final int HEADER_MIN_GAP = 10;

    /** The fixed indent of a section item, in pixels. */
    public static final int ITEM_INDENT = 8;

    /** The extra advance between the letters of a section header, which keeps it small and airy. */
    public static final int SECTION_LETTER_SPACING = 1;

    /** The edge of one item icon in a grid row. */
    public static final int ICON_SIZE = 16;

    /** The space between two icons of a grid. */
    public static final int ICON_GAP = 2;

    /** How many icons one grid row holds. */
    public static final int ICONS_PER_ROW = 6;

    /** The separator the plan uses between two icon item ids. */
    public static final String ICON_SEPARATOR = ",";

    /** Measures one string, e.g. the font's width on the client. */
    @FunctionalInterface
    public interface Widths {

        /**
         * @param text the text to measure, never {@code null}
         * @param bold whether the text is drawn bold, which is wider than plain text
         * @return its width in pixels
         */
        int of(String text, boolean bold);
    }

    /**
     * One resolved row: the plan's structure with every translation already applied.
     *
     * @param kind      what the row is
     * @param label     the label, the section title, the item name, the hint or the description key
     * @param value     the stat value, or {@code null}
     * @param lines     the wrapped description lines, empty for every other kind
     * @param labelRgb  the label colour
     * @param valueRgb  the value colour
     * @param barFilled how many segments of the bar are filled, or {@code -1}
     * @param barColor  the colour of the filled segments
     */
    public record Line(Kind kind, String label, String value, List<String> lines, int labelRgb, int valueRgb,
                       int barFilled, int barColor) {

        public Line {
            lines = lines == null ? List.of() : List.copyOf(lines);
        }
    }

    /**
     * One placed row, relative to the top left corner of the panel.
     *
     * @param kind             what the row is
     * @param label            the text drawn at the left of the row
     * @param valueLines       the value lines of a stat, or the wrapped lines of a description
     * @param y                the top of the row
     * @param height           the height of the row
     * @param labelRgb         the label colour
     * @param valueRgb         the value colour
     * @param barFilled        how many segments of the bar are filled, or {@code -1}
     * @param barColor         the colour of the filled segments
     * @param valueBelowLabel  whether the value starts on the line under the label
     */
    public record Placed(Kind kind, String label, List<String> valueLines, int y, int height, int labelRgb,
                         int valueRgb, int barFilled, int barColor, boolean valueBelowLabel) {

        public Placed {
            valueLines = valueLines == null ? List.of() : List.copyOf(valueLines);
        }
    }

    /**
     * The measured panel.
     *
     * @param rows      the placed rows, in display order
     * @param width     the width of the panel
     * @param height    the height of the panel
     * @param titleY    the top of the title
     * @param packY     the top of the pack line, or {@code -1} when the header has none
     * @param bodyTop   the top of the first row
     * @param valueX    the left of the value column
     * @param barX      the left of the bar column, even when nothing draws a bar
     * @param tagX      the left of the type tag, or {@code -1} when the header carries none
     */
    public record Layout(List<Placed> rows, int width, int height, int titleY, int packY, int bodyTop, int valueX,
                         int barX, int tagX) {

        public Layout {
            rows = rows == null ? List.of() : List.copyOf(rows);
        }

        /** @return whether the header carries a pack line */
        public boolean hasPack() {
            return packY >= 0;
        }

        /** @return whether the header carries a type tag */
        public boolean hasTag() {
            return tagX >= 0;
        }
    }

    private GunTooltipLayout() {
    }

    /**
     * Measures the panel.
     *
     * @param title     the gun name
     * @param titleBold whether the title is drawn bold, which is wider
     * @param typeTag   the type tag shown at the right of the title, or {@code null}
     * @param typeTagBold whether the type tag is drawn bold
     * @param packName  the pack name, or {@code null}
     * @param lines     the resolved rows, in display order
     * @param widths    measures one string
     * @return the measured panel
     */
    public static Layout layout(String title, boolean titleBold, String typeTag, boolean typeTagBold, String packName,
                                List<Line> lines, Widths widths) {
        String heading = title == null ? "" : title;
        List<Line> rows = lines == null ? List.of() : lines;
        int labelColumn = 0;
        int barValueColumn = 0;
        boolean anyBar = false;
        for (Line line : rows) {
            if (line.kind() != Kind.STAT) {
                continue;
            }
            labelColumn = Math.max(labelColumn, widths.of(text(line.label()), false));
            if (line.barFilled() >= 0 && line.value() != null) {
                // Only the values that actually carry a bar may push the bar column right; a long value without one (the
                // ammunition a gun uses) is free to run past it instead of leaving a gap after every other bar.
                barValueColumn = Math.max(barValueColumn, Math.min(widths.of(line.value(), false), MAX_VALUE_WIDTH));
            }
            anyBar |= line.barFilled() >= 0;
        }
        int valueX = PAD + labelColumn + GAP;
        int barX = anyBar ? valueX + barValueColumn + GAP : valueX;
        // The header is measured with the styles it is drawn in: a bold title is wider than the plain one, and the tag keeps
        // a minimum gap from it, so the panel widens instead of the two labels running into each other.
        int titleWidth = widths.of(heading, titleBold);
        int tagWidth = typeTag == null ? 0 : widths.of(typeTag, typeTagBold);
        int width = MIN_WIDTH;
        width = Math.max(width, PAD + titleWidth + (typeTag == null ? 0 : HEADER_MIN_GAP + tagWidth) + PAD);
        if (packName != null) {
            width = Math.max(width, PAD + widths.of(packName, false) + PAD);
        }
        if (!rows.isEmpty()) {
            int rowWidth = 0;
            for (Line line : rows) {
                rowWidth = Math.max(rowWidth, switch (line.kind()) {
                    case DIVIDER -> 0;
                    case STAT -> line.barFilled() >= 0 ? barX + BAR_WIDTH + PAD
                            : valueX + Math.min(widths.of(text(line.value()), false), MAX_VALUE_WIDTH) + PAD;
                    case ITEM -> PAD + ITEM_INDENT + widths.of(text(line.label()), false) + PAD;
                    case DESCRIPTION -> PAD + widths.of(widest(line.lines(), widths), false) + PAD;
                    case SECTION -> PAD + sectionWidth(line.label(), widths) + PAD;
                    case HINT -> PAD + widths.of(text(line.label()), false) + PAD;
                    case WEAPONS -> PAD + iconsWidth(line.label()) + PAD;
                });
            }
            width = Math.max(width, rowWidth);
        }

        int titleY = PAD_Y;
        int packY = packName == null ? -1 : titleY + LINE;
        int bodyTop = (packName == null ? titleY : packY) + LINE + HEADER_GAP;
        List<Placed> placed = new ArrayList<>(rows.size());
        int y = bodyTop;
        for (Line line : rows) {
            boolean below = line.kind() == Kind.STAT && line.value() != null
                    && widths.of(line.value(), false) > MAX_VALUE_WIDTH;
            List<String> valueLines = switch (line.kind()) {
                case DESCRIPTION -> line.lines();
                case STAT -> line.value() == null ? List.of()
                        : below ? wrap(line.value(), MAX_VALUE_WIDTH, widths) : List.of(line.value());
                default -> List.of();
            };
            int height = switch (line.kind()) {
                case DIVIDER -> DIVIDER_HEIGHT;
                case DESCRIPTION -> LINE * Math.max(1, valueLines.size());
                case STAT -> LINE * (below ? 1 + valueLines.size() : Math.max(1, valueLines.size()));
                case WEAPONS -> iconsHeight(line.label());
                default -> LINE;
            };
            placed.add(new Placed(line.kind(), text(line.label()), valueLines, y, height, line.labelRgb(),
                    line.valueRgb(), line.barFilled(), line.barColor(), below));
            y += height;
        }
        int tagX = typeTag == null ? -1 : Math.max(width - PAD - tagWidth, PAD + titleWidth + HEADER_MIN_GAP);
        return new Layout(placed, Math.max(width, MIN_WIDTH), y + PAD_Y - (rows.isEmpty() ? HEADER_GAP : 0), titleY,
                packY, bodyTop, valueX, barX, tagX);
    }

    /**
     * Wraps a value that is too wide for the value column.
     *
     * @param value  the value
     * @param width  the widest line
     * @param widths measures one string
     * @return the lines, at least one
     */
    public static List<String> wrap(String value, int width, Widths widths) {
        List<String> lines = new ArrayList<>();
        if (value == null || value.isEmpty()) {
            return List.of("");
        }
        int limit = Math.max(1, width);
        StringBuilder current = new StringBuilder();
        for (String word : value.split(" ", -1)) {
            String remaining = word;
            while (widths.of(remaining, false) > limit && remaining.length() > 1) {
                int cut = remaining.length() - 1;
                while (cut > 1 && widths.of(remaining.substring(0, cut), false) > limit) {
                    cut--;
                }
                if (current.length() > 0) {
                    lines.add(current.toString());
                    current.setLength(0);
                }
                lines.add(remaining.substring(0, cut));
                remaining = remaining.substring(cut);
            }
            if (current.length() == 0) {
                current.append(remaining);
            } else if (widths.of(current + " " + remaining, false) <= limit) {
                current.append(' ').append(remaining);
            } else {
                lines.add(current.toString());
                current.setLength(0);
                current.append(remaining);
            }
        }
        if (current.length() > 0) {
            lines.add(current.toString());
        }
        return lines.isEmpty() ? List.of("") : List.copyOf(lines);
    }

    /**
     * @param ids the comma separated item ids of one grid row, may be {@code null}
     * @return how many icons that row holds
     */
    public static int iconCount(String ids) {
        if (ids == null || ids.isBlank()) {
            return 0;
        }
        return ids.split(ICON_SEPARATOR, -1).length;
    }

    /**
     * @param ids the comma separated item ids of one grid row
     * @return the width the grid needs, never more than one full row
     */
    public static int iconsWidth(String ids) {
        int icons = Math.min(iconCount(ids), ICONS_PER_ROW);
        return icons == 0 ? 0 : icons * (ICON_SIZE + ICON_GAP) - ICON_GAP;
    }

    /**
     * @param ids the comma separated item ids of one grid row
     * @return the height the grid needs, one icon row per {@value #ICONS_PER_ROW} entries
     */
    public static int iconsHeight(String ids) {
        int icons = iconCount(ids);
        if (icons == 0) {
            return LINE;
        }
        int rows = (icons + ICONS_PER_ROW - 1) / ICONS_PER_ROW;
        return rows * (ICON_SIZE + ICON_GAP) - ICON_GAP;
    }

    /**
     * Measures a section header, which is drawn letter by letter with one extra pixel between the letters.
     *
     * @param label  the header text
     * @param widths measures one string
     * @return the width the drawn header needs
     */
    public static int sectionWidth(String label, Widths widths) {
        String value = text(label);
        return widths.of(value, false) + SECTION_LETTER_SPACING * Math.max(0, value.length() - 1);
    }

    /**
     * @param value the value of one row
     * @param widths measures one string
     * @return whether the value has to wrap under the value column
     */
    public static boolean wrapsBelowValueColumn(String value, Widths widths) {
        return value != null && widths.of(value, false) > MAX_VALUE_WIDTH;
    }

    private static String widest(List<String> lines, Widths widths) {
        String widest = "";
        for (String line : lines) {
            if (widths.of(line, false) > widths.of(widest, false)) {
                widest = line;
            }
        }
        return widest;
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }
}
