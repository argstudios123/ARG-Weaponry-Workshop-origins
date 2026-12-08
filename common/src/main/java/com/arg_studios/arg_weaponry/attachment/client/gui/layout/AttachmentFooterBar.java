package com.arg_studios.arg_weaponry.attachment.client.gui.layout;

import java.util.ArrayList;
import java.util.List;

/**
 * The attachment screen's control bar: five hints, their rectangles, and whether each action is available.
 *
 * <p>Pure geometry. The screen supplies the key legends, the label widths and the enabled flags; this class places
 * them the same way the bar is drawn, so a click hits exactly the hint the player sees.</p>
 */
public final class AttachmentFooterBar {

    /** One control-bar action, matching the bound keys. */
    public enum Action {

        /** Install the highlighted attachment. */
        APPLY,

        /** Remove whatever occupies the selected slot. */
        REMOVE,

        /** Preview the highlighted attachment on the weapon. */
        PREVIEW,

        /** Save the current configuration as a preset. */
        PRESETS,

        /** Close the screen (Escape). */
        BACK
    }

    /**
     * One placed hint.
     *
     * @param action  the action
     * @param key     the keycap legend
     * @param label   the action name
     * @param rect    the whole hint (keycap and label)
     * @param enabled whether the action can run
     */
    public record Hint(Action action, String key, String label, Rect rect, boolean enabled) {
    }

    /**
     * One hint before it is placed.
     *
     * @param action    the action
     * @param key       the keycap legend
     * @param label     the action name
     * @param keyWidth  the keycap width
     * @param labelWidth the label width
     * @param enabled   whether the action can run
     */
    public record Spec(Action action, String key, String label, int keyWidth, int labelWidth, boolean enabled) {
    }

    private AttachmentFooterBar() {
    }

    /**
     * Places the hints across the bar, matching the screen's spacing.
     *
     * @param bar      the control bar
     * @param specs    the hints, in order
     * @param height   the shared chip height
     * @param pairGap  the gap between a keycap and its label
     * @param minGap   the minimum gap between two hints
     * @param side     the preferred side inset
     * @param minSide  the smallest side inset when the bar is tight
     * @return the placed hints
     */
    public static List<Hint> place(Rect bar, List<Spec> specs, int height, int pairGap, int minGap, int side,
                                   int minSide) {
        if (bar == null || specs == null || specs.isEmpty() || bar.width() <= 0 || height <= 0) {
            return List.of();
        }
        int n = specs.size();
        int[] widths = new int[n];
        int natural = 0;
        for (int index = 0; index < n; index++) {
            Spec spec = specs.get(index);
            widths[index] = Math.max(0, spec.keyWidth()) + pairGap + Math.max(0, spec.labelWidth());
            natural += widths[index];
        }
        int leftover = bar.width() - 2 * side - natural;
        int between = n > 1 ? leftover / (n - 1) : 0;
        int usedSide = side;
        if (between < minGap) {
            int needed = natural + minGap * Math.max(0, n - 1);
            usedSide = Math.max(minSide, (bar.width() - needed) / 2);
            leftover = Math.max(0, bar.width() - 2 * usedSide - natural);
            between = n > 1 ? leftover / (n - 1) : 0;
        }
        int y = bar.y() + Math.max(0, (bar.height() - height) / 2);
        int x = bar.x() + Math.max(0, usedSide);
        List<Hint> hints = new ArrayList<>(n);
        for (int index = 0; index < n; index++) {
            Spec spec = specs.get(index);
            hints.add(new Hint(spec.action(), spec.key(), spec.label(),
                    new Rect(x, y, widths[index], height), spec.enabled()));
            x += widths[index] + between;
        }
        return List.copyOf(hints);
    }

    /**
     * @param hints the placed hints
     * @param x     pointer x
     * @param y     pointer y
     * @return the hint under the pointer, or {@code null}
     */
    public static Hint hit(List<Hint> hints, int x, int y) {
        if (hints == null) {
            return null;
        }
        for (Hint hint : hints) {
            if (hint.rect().contains(x, y)) {
                return hint;
            }
        }
        return null;
    }

    /**
     * @param hasCandidate whether an attachment row is highlighted
     * @param locked       whether that row is locked
     * @param installed    whether that row is already installed in the selected slot
     * @return whether Apply can run
     */
    public static boolean applyEnabled(boolean hasCandidate, boolean locked, boolean installed) {
        return hasCandidate && !locked && !installed;
    }

    /**
     * @param occupied whether the selected slot holds an attachment
     * @return whether Remove can run
     */
    public static boolean removeEnabled(boolean occupied) {
        return occupied;
    }

    /**
     * @param hasCandidate whether an attachment row is highlighted
     * @return whether Preview can run
     */
    public static boolean previewEnabled(boolean hasCandidate) {
        return hasCandidate;
    }
}
