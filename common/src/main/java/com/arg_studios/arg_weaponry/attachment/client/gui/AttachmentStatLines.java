package com.arg_studios.arg_weaponry.attachment.client.gui;

import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.definition.feature.AimingFeature;
import com.arg_studios.arg_weaponry.features.tooltip.AttachmentTooltipBuilder;
import com.arg_studios.arg_weaponry.features.tooltip.GunTooltipBuilder.Row;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Turns an attachment into the rows the information panel shows.
 *
 * <h2>One source of numbers</h2>
 * <p>The modifier rows are not formatted here: {@link AttachmentTooltipBuilder#modifierRows} produces exactly the rows
 * the item tooltip draws, so the panel and the tooltip share one opt-in rule ({@code show_*}), one signed percentage and
 * one pair of colours. This class only adds the zoom row of an optic and respects the panel's row limit.</p>
 *
 * <h2>Nothing is invented</h2>
 * <p>A row appears only when the attachment's own tooltip block enables it and its effective multiplier is not exactly
 * {@code 1.0}. There is no per-category copy any more: a grip, a muzzle, a stock or a category a pack invents tomorrow
 * reads the same code, and the panel no longer says anything about an attachment that its tooltip does not say.</p>
 */
public final class AttachmentStatLines {

    /** How many rows the information panel has room for. */
    public static final int MAX_LINES = 6;

    /**
     * The direction a row is coloured in.
     *
     * <p>The two colours are the attachment tooltip's, not the interface's palette: a player comparing the row in the
     * panel with the row in the item tooltip must see the same green and the same red.</p>
     */
    public enum Tone {
        /** A beneficial change, drawn in the tooltip's green. */
        POSITIVE(0xFF000000 | AttachmentTooltipBuilder.GOOD_RGB),
        /** A detrimental change, drawn in the tooltip's red. */
        NEGATIVE(0xFF000000 | AttachmentTooltipBuilder.BAD_RGB),
        /** Information without a direction, drawn in the interface's text colour. */
        NEUTRAL(0);

        private final int argb;

        Tone(int argb) {
            this.argb = argb;
        }

        /** @return the opaque colour, or {@code 0} for a neutral row (the interface's text colour applies). */
        public int argb() {
            return argb;
        }
    }

    /**
     * One line of the statistics block.
     *
     * @param value the numeric change such as {@code -40%}, or an empty string for a qualitative line
     * @param label the statistic, such as {@code Recoil}
     * @param tone  the direction the line is coloured in
     */
    public record Line(String value, String label, Tone tone) {

        public Line {
            value = value == null ? "" : value;
            label = label == null ? "" : label;
            tone = tone == null ? Tone.NEUTRAL : tone;
        }

        /** @return whether the line carries a number, and therefore a triangle. */
        public boolean numeric() {
            return !value.isEmpty();
        }

        /** @return whether the triangle points up, i.e. the number rises. */
        public boolean increases() {
            return value.startsWith("+");
        }

        /** @return whether this line is a signed percent that should draw an arrow. */
        public boolean signed() {
            return value.startsWith("+") || value.startsWith("-");
        }

        /**
         * @return how much of a change bar this line should fill, {@code 0}-{@code 1}; {@code 0} when the line is not a
         *         percent change
         */
        public float barShare() {
            if (!value.endsWith("%")) {
                return 0.0F;
            }
            try {
                double amount = Double.parseDouble(value.substring(0, value.length() - 1));
                if (!Double.isFinite(amount)) {
                    return 0.0F;
                }
                return (float) Math.max(0.0D, Math.min(1.0D, Math.abs(amount) / 100.0D));
            } catch (NumberFormatException ignored) {
                return 0.0F;
            }
        }
    }

    private AttachmentStatLines() {
    }


    /**
     * @param definition an attachment, may be {@code null}
     * @return the rows its tooltip opts into, in a stable order, never {@code null}
     */
    public static List<Line> of(AttachmentDefinition definition) {
        return of(definition, null);
    }

    /**
     * The rows the panel shows: the optic's zoom readout, then every modifier row the attachment's tooltip opts into.
     *
     * @param definition   an attachment, may be {@code null}
     * @param translations resolves a row's label key, returning {@code null} when the language has no entry; {@code null}
     *                     accepts every label and shows the key as written
     * @return the rows, in a stable order, never {@code null}
     */
    public static List<Line> of(AttachmentDefinition definition, Function<String, String> translations) {
        List<Line> lines = new ArrayList<>(MAX_LINES);
        if (definition == null) {
            return lines;
        }
        AimingFeature aiming = definition.aiming();
        if (aiming != null) {
            add(lines, zoomLine(aiming));
        }
        // The tooltip omits a row whose label the language does not know; the panel must omit exactly the same rows, so
        // the predicate is derived from the same resolver instead of being a second rule.
        Predicate<String> known = translations == null ? key -> true : key -> {
            String resolved = translations.apply(key);
            return resolved != null && !resolved.isBlank();
        };
        for (Row row : AttachmentTooltipBuilder.modifierRows(definition, known)) {
            String value = row.value();
            if (value == null || value.isEmpty()) {
                continue;
            }
            add(lines, new Line(value, label(row.key(), translations), toneOf(row.valueRgb())));
        }
        return lines;
    }

    private static void add(List<Line> lines, Line line) {
        if (line != null && lines.size() < MAX_LINES) {
            lines.add(line);
        }
    }

    /**
     * @param labelKey     a row's translation key
     * @param translations the resolver supplied by the caller, may be {@code null}
     * @return the translated label, or the key exactly as written when the language has no entry
     */
    private static String label(String labelKey, Function<String, String> translations) {
        if (labelKey == null) {
            return "";
        }
        String resolved = translations == null ? null : translations.apply(labelKey);
        return resolved == null || resolved.isBlank() ? labelKey : resolved;
    }

    /**
     * @param rgb the colour the tooltip builder chose for the value
     * @return the matching tone
     */
    private static Tone toneOf(int rgb) {
        if (rgb == AttachmentTooltipBuilder.GOOD_RGB) {
            return Tone.POSITIVE;
        }
        if (rgb == AttachmentTooltipBuilder.BAD_RGB) {
            return Tone.NEGATIVE;
        }
        return Tone.NEUTRAL;
    }

    /**
     * Lists every authored magnification, in the same spelling the attachment list uses ({@code 1x / 4x / 8x}).
     *
     * <p>{@link AimingFeature#baseZoom()} is only the first level. A variable optic authored as {@code [1, 4, 8]} must
     * show all three, not {@code 1.0x}.</p>
     */
    private static Line zoomLine(AimingFeature aiming) {
        StringBuilder levels = new StringBuilder();
        double strongest = 1.0D;
        for (int index = 0; index < aiming.levelCount(); index++) {
            double zoom = aiming.zoomAt(index);
            if (index > 0) {
                levels.append(" / ");
            }
            levels.append(formatZoom(zoom));
            if (zoom > strongest) {
                strongest = zoom;
            }
        }
        boolean several = aiming.hasMultipleLevels();
        Tone tone = strongest > 1.0D + 1.0E-4D ? Tone.POSITIVE : Tone.NEUTRAL;
        return new Line(levels.toString(), several ? "Zoom Levels" : "Zoom Level", tone);
    }

    private static String formatZoom(double zoom) {
        if (zoom == Math.rint(zoom)) {
            return (long) zoom + "x";
        }
        return String.format(Locale.ROOT, "%.1fx", zoom);
    }
}
