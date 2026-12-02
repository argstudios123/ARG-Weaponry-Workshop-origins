package com.arg_studios.arg_weaponry.client.recoil.preview;

import java.util.List;
import java.util.Objects;

/**
 * Pure selection logic for the previewer's weapon list.
 *
 * <p>It keeps no Minecraft types, item stacks or definitions. The client supplies the registered weapon identifiers and
 * the currently held item id; this class decides which index should be previewed. That separation is what makes the
 * follow-held/manual rules, empty-hand handling and stale-selection checks testable without a game.</p>
 */
public final class RecoilPreviewWeaponSelection {

    /**
     * One selectable weapon.
     *
     * @param identifier the authoritative weapon id used for export
     * @param itemId     the registered Minecraft item id used to detect the held weapon
     */
    public record Entry(String identifier, String itemId) {

        public Entry {
            Objects.requireNonNull(identifier, "identifier");
            Objects.requireNonNull(itemId, "itemId");
        }
    }

    /**
     * The outcome of a selection request.
     *
     * @param changed whether the selected index changed
     * @param index   the resulting index, or {@code -1} when no weapon is available
     */
    public record Change(boolean changed, int index) {

        private static Change none(int index) {
            return new Change(false, index);
        }

        private static Change changed(int index) {
            return new Change(true, index);
        }
    }

    private final List<Entry> entries;
    private int selectedIndex = -1;
    private boolean followHeld = true;

    /**
     * @param entries the loaded weapons, in the same order as the visible list
     */
    public RecoilPreviewWeaponSelection(List<Entry> entries) {
        this.entries = List.copyOf(entries == null ? List.of() : entries);
    }

    /** @return every selectable weapon, in list order. */
    public List<Entry> entries() {
        return entries;
    }

    /** @return whether the held weapon is followed automatically. */
    public boolean followHeld() {
        return followHeld;
    }

    /** @return the selected index, or {@code -1} when the list is empty. */
    public int selectedIndex() {
        return selectedIndex;
    }

    /** @return the selected entry, or {@code null}. */
    public Entry selectedEntry() {
        return selectedIndex >= 0 && selectedIndex < entries.size() ? entries.get(selectedIndex) : null;
    }

    /** @return the selected weapon identifier, or {@code null}. */
    public String selectedIdentifier() {
        Entry entry = selectedEntry();
        return entry == null ? null : entry.identifier();
    }

    /**
     * Chooses the first selection when the screen opens.
     *
     * @param heldItemId the held registered item id, or {@code null} when the hand is empty/unsupported
     * @return the selected index, or {@code -1}
     */
    public int initialIndex(String heldItemId) {
        followHeld = true;
        int held = indexOfItem(heldItemId);
        if (held >= 0) {
            selectedIndex = held;
        } else if (entries.isEmpty()) {
            selectedIndex = -1;
        } else if (selectedIndex < 0 || selectedIndex >= entries.size()) {
            selectedIndex = 0;
        }
        return selectedIndex;
    }

    /**
     * Updates the follow/manual mode.
     *
     * <p>Entering follow mode immediately selects the held weapon when it is registered. Leaving follow mode keeps the
     * current weapon, so a developer can continue tuning it without a session reset.</p>
     *
     * @param follow     whether held-weapon following is enabled
     * @param heldItemId the held registered item id, or {@code null}
     * @return the selection change
     */
    public Change setFollow(boolean follow, String heldItemId) {
        followHeld = follow;
        if (!follow) {
            return Change.none(selectedIndex);
        }
        return select(indexOfItem(heldItemId));
    }

    /**
     * Reacts to a change of the item in the player's hand.
     *
     * @param heldItemId the new held item id, or {@code null} for an empty/unsupported hand
     * @return the selection change; no change is made while manual mode is active or the item is unknown
     */
    public Change onHeldChanged(String heldItemId) {
        if (!followHeld) {
            return Change.none(selectedIndex);
        }
        return select(indexOfItem(heldItemId));
    }

    /**
     * Switches to a manually chosen weapon. Doing so turns follow mode off, so the next held-item change cannot override
     * the developer's choice.
     *
     * @param index the chosen index
     * @return the selection change
     */
    public Change selectManual(int index) {
        followHeld = false;
        return select(index);
    }

    /**
     * @param index the index to select
     * @return the selection change; {@code changed} is false when the index is invalid or already selected
     */
    public Change select(int index) {
        if (index < 0 || index >= entries.size()) {
            return Change.none(selectedIndex);
        }
        if (index == selectedIndex) {
            return Change.none(selectedIndex);
        }
        selectedIndex = index;
        return Change.changed(index);
    }

    /** @return the index of the registered item id, or {@code -1}. */
    public int indexOfItem(String itemId) {
        if (itemId == null) {
            return -1;
        }
        for (int index = 0; index < entries.size(); index++) {
            if (itemId.equals(entries.get(index).itemId())) {
                return index;
            }
        }
        return -1;
    }
}
