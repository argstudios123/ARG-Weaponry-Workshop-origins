package com.arg_studios.arg_weaponry.attachment.client.gui;

import com.arg_studios.arg_weaponry.attachment.client.gui.component.AttachmentSlotEntry;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.definition.feature.AimingFeature;
import com.arg_studios.arg_weaponry.attachment.definition.feature.GripPoseFeature;
import com.arg_studios.arg_weaponry.attachment.definition.feature.MuzzleFeature;
import com.arg_studios.arg_weaponry.attachment.definition.feature.ReticleOverlayFeature;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Turns an attachment's <em>parsed</em> features into the short list of stat changes the information panel shows.
 *
 * <h2>Nothing is invented</h2>
 * <p>Every line comes from a feature the definition really declares and the loader really parsed: the multipliers of a
 * {@link MuzzleFeature}, the magnification of an {@link AimingFeature}, the presence of a reticle, a scope lens or a
 * support-hand pose. A property the definition does not declare produces no line, and an attachment whose features carry
 * no numbers simply has fewer lines - the panel then says so instead of filling the space with made-up figures.</p>
 *
 * <h2>Why the tone is not simply the sign</h2>
 * <p>A change is good or bad depending on the statistic: a lower recoil or spread is an improvement, while a lower damage
 * or range is a drawback. The tone therefore comes from the statistic, and the sign in {@link Line#value()} only decides
 * which way the triangle points - exactly the way the reference presents "-40% Sound Radius" in green.</p>
 */
public final class AttachmentStatLines {

    /** How many lines the information panel has room for. */
    public static final int MAX_LINES = 6;

    /** The direction a line is coloured in. */
    public enum Tone {
        /** A beneficial change, drawn green. */
        POSITIVE,
        /** A detrimental change, drawn red. */
        NEGATIVE,
        /** Information without a direction, drawn in the neutral text colour. */
        NEUTRAL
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
     * @return the stat changes its features declare, in a stable order, never {@code null}
     */
    public static List<Line> of(AttachmentDefinition definition) {
        List<Line> lines = new ArrayList<>(MAX_LINES);
        if (definition == null) {
            return lines;
        }
        MuzzleFeature muzzle = definition.feature(MuzzleFeature.class);
        if (muzzle != null) {
            if (muzzle.suppressed()) {
                add(lines, new Line("", "Silenced", Tone.POSITIVE));
            } else if (muzzle.useSuppressorSound()) {
                add(lines, new Line("", "Suppressed Sound", Tone.POSITIVE));
            }
            add(lines, percent(muzzle.damageMultiplier(), "Damage", true));
            add(lines, percent(muzzle.recoilMultiplier(), "Recoil", false));
            add(lines, percent(muzzle.spreadMultiplier(), "Bullet Spread", false));
            add(lines, percent(muzzle.rangeMultiplier(), "Range", true));
            if (!muzzle.showMuzzleFlash()) {
                add(lines, new Line("-100%", "Muzzle Flash", Tone.POSITIVE));
            }
        }
        AimingFeature aiming = definition.aiming();
        if (aiming != null) {
            add(lines, zoomLine(aiming));
        }
        if (definition.feature(ReticleOverlayFeature.class) != null) {
            add(lines, new Line("", "Reticle Overlay", Tone.NEUTRAL));
        }
        if (definition.scopeView() != null) {
            add(lines, new Line("", "Scope Lens", Tone.NEUTRAL));
        }
        if (definition.feature(GripPoseFeature.class) != null) {
            add(lines, new Line("", "Support Hand Grip", Tone.NEUTRAL));
        }
        return lines;
    }

    /**
     * @param definition an attachment, may be {@code null}
     * @return the pretty category name shown under the attachment's name, e.g. {@code Grip}
     */
    public static String categoryLabel(AttachmentDefinition definition) {
        if (definition == null || definition.category() == null) {
            return "";
        }
        return AttachmentSlotEntry.labelOf(definition.category().id());
    }

    private static void add(List<Line> lines, Line line) {
        if (line != null && lines.size() < MAX_LINES) {
            lines.add(line);
        }
    }

    /**
     * @param multiplier     the authored multiplier
     * @param label          the statistic
     * @param higherIsBetter whether an increase is an improvement
     * @return the line, or {@code null} when the multiplier is (practically) unchanged
     */
    private static Line percent(double multiplier, String label, boolean higherIsBetter) {
        double delta = (multiplier - 1.0D) * 100.0D;
        if (!Double.isFinite(delta) || Math.abs(delta) < 0.5D) {
            return null;
        }
        long rounded = Math.round(delta);
        boolean decreases = rounded < 0;
        String value = (rounded > 0 ? "+" : "") + rounded + "%";
        boolean improvement = higherIsBetter != decreases;
        return new Line(value, label, improvement ? Tone.POSITIVE : Tone.NEGATIVE);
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
