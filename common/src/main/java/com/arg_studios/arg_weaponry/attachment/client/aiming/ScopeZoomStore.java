package com.arg_studios.arg_weaponry.attachment.client.aiming;

import com.arg_studios.arg_weaponry.weapon.aiming.AimZoom;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * The selected magnification level of each weapon stack, and the rules that keep that selection valid.
 *
 * <h2>Why a client-side store</h2>
 * <p>The selection is camera state, not item data: it changes what the existing aim transition magnifies, nothing about
 * the weapon itself, and the server never needs it. Putting it on the stack would mean a persistent component, a schema
 * change and a network round trip for a purely local preference, so it lives here instead, next to the aiming adapter.</p>
 *
 * <h2>What a stack is keyed on</h2>
 * <p>A {@link StackKey} is the inventory slot plus the item id. That is deliberate:</p>
 * <ul>
 *   <li>two stacks of the same weapon sit in different slots and therefore keep independent selections;</li>
 *   <li>the key survives the stack <em>object</em> being replaced, which happens on every inventory synchronization - an
 *   identity keyed map would forget the selection on the first shot;</li>
 *   <li>it does not follow a stack that the player moves to another slot, and it is not persisted: it is a client-session
 *   cache. Both are documented limitations rather than hidden behaviour.</li>
 * </ul>
 *
 * <h2>Keeping the index valid</h2>
 * <p>Every read is clamped against the level count the equipped optic offers <em>now</em>, and the clamped value is written
 * back, so a scope that is replaced by a weaker one can never leave the weapon aiming at a level the new optic does not
 * have: {@code [1, 4, 8]} at index {@code 2} becomes index {@code 1} when an optic offering {@code [1, 4]} is installed.
 * An optic with a single level always resolves to index {@code 0}, and a level count of zero (no optic, or a malformed
 * one) resolves to {@code 0} as well without storing anything.</p>
 *
 * <p>Pure: no Minecraft type, no clock, no player. The client-facing layer is {@code ScopeZoomSelection}.</p>
 */
public final class ScopeZoomStore {

    /**
     * The identity of one weapon stack: where it is, what it is, and which optic is fitted to it.
     *
     * <p>The optic id is part of the key on purpose. Without it, replacing a three-level scope with a different
     * three-level scope kept the previous level index, because the levels happened to fit - the selection leaked from one
     * optic to the next. With it, every optic starts at its own first level, and the clamping below remains as a second
     * line of defence for a pack that changes an optic's levels in place.</p>
     *
     * @param slot    the hotbar slot the stack sits in, or {@code -1} for "no stack"
     * @param itemId  the weapon's registry id, or an empty string
     * @param opticId the installed optic's attachment id, or an empty string when no optic supplies the zoom
     */
    public record StackKey(int slot, String itemId, String opticId) {

        public StackKey {
            itemId = itemId == null ? "" : itemId;
            opticId = opticId == null ? "" : opticId;
        }

        /**
         * @param slot   the hotbar slot
         * @param itemId the weapon's registry id
         */
        public StackKey(int slot, String itemId) {
            this(slot, itemId, "");
        }
    }

    private final Map<StackKey, Integer> indices = new LinkedHashMap<>();

    /**
     * The selection of one stack, clamped into the levels the optic currently offers.
     *
     * @param key        the stack identity
     * @param levelCount how many levels the equipped optic offers, {@code 0} when there is none
     * @return a zero-based index that is always usable; {@code 0} when nothing can be selected
     */
    public int index(StackKey key, int levelCount) {
        if (key == null || levelCount <= 0) {
            return 0;
        }
        Integer stored = indices.get(key);
        if (stored == null) {
            return 0;
        }
        int clamped = clamp(stored, levelCount);
        if (stored != clamped) {
            // The optic changed under the selection: record the corrected value so the state never stays invalid.
            indices.put(key, clamped);
        }
        return clamped;
    }

    /**
     * Advances one stack to its next level, wrapping after the last one.
     *
     * @param key        the stack identity
     * @param levelCount how many levels the equipped optic offers
     * @return the new index; {@code 0} when there is nothing to cycle
     */
    public int cycle(StackKey key, int levelCount) {
        if (key == null || levelCount <= 1) {
            // A single level stays at that level, and an optic with no level cannot be cycled at all.
            return index(key, levelCount);
        }
        int next = (index(key, levelCount) + 1) % levelCount;
        indices.put(key, next);
        return next;
    }

    /**
     * Advances one clamped step without wrapping.
     *
     * <p>Scroll input uses this instead of {@link #cycle(StackKey, int)}: at the first or last level the index stays
     * where it is. The pure form keeps the arithmetic testable without a store.</p>
     *
     * @param currentIndex the current zero-based index
     * @param levelCount   how many levels the optic offers
     * @param direction    the step direction; only its sign is used
     * @return the clamped next index; {@code 0} when there is nothing to select
     */
    public static int step(int currentIndex, int levelCount, int direction) {
        if (levelCount <= 0) {
            return 0;
        }
        int next = currentIndex + Integer.signum(direction);
        return Math.max(0, Math.min(levelCount - 1, next));
    }

    /**
     * Records a selection, clamped on the next read.
     *
     * @param key   the stack identity
     * @param index the zero-based index; any value, including a negative one
     */
    public void set(StackKey key, int index) {
        if (key == null) {
            return;
        }
        indices.put(key, index);
    }

    /**
     * Drops the selection of one stack.
     *
     * <p>Used when the optic installed on that stack changes: the levels belong to the optic that was fitted, so keeping
     * the index would carry one optic's chosen magnification over to the next one even when both offer the same count.</p>
     *
     * @param key the stack identity
     */
    public void forget(StackKey key) {
        if (key != null) {
            indices.remove(key);
        }
    }

    /**
     * @param key the stack identity
     * @return whether that stack has a recorded selection
     */
    public boolean isStored(StackKey key) {
        return key != null && indices.containsKey(key);
    }

    /**
     * @param key the stack identity
     * @return the raw, unclamped value recorded for that stack, or {@code null}
     */
    public Integer raw(StackKey key) {
        return key == null ? null : indices.get(key);
    }

    /** @return how many stacks have a recorded selection. */
    public int size() {
        return indices.size();
    }

    /** Drops every selection; called when the world unloads or the content reloads. */
    public void clear() {
        indices.clear();
    }

    private static int clamp(int index, int levelCount) {
        if (index < 0) {
            return 0;
        }
        int last = levelCount - 1;
        return index > last ? last : index;
    }

    /**
     * Formats a magnification factor the way the player reads it: {@code 1}, {@code 4}, {@code 8}, or {@code 2.5} for a
     * fractional level.
     *
     * @param zoom a magnification factor
     * @return the text, without an {@code x} suffix and without a trailing {@code .0}
     */
    public static String label(double zoom) {
        if (!Double.isFinite(zoom)) {
            return label(AimZoom.DEFAULT_ZOOM);
        }
        double value = AimZoom.sanitise(zoom);
        if (value == Math.rint(value) && value < 1.0E9D) {
            return Long.toString((long) value);
        }
        String text = String.format(Locale.ROOT, "%.2f", value);
        while (text.endsWith("0")) {
            text = text.substring(0, text.length() - 1);
        }
        return text.endsWith(".") ? text.substring(0, text.length() - 1) : text;
    }
}
