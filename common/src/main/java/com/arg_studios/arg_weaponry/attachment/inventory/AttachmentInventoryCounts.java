package com.arg_studios.arg_weaponry.attachment.inventory;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * How many of each attachment the player is carrying, as the screen and the authority both see it.
 *
 * <p>A count of zero is not "hide this row": supported attachments the player does not own still appear, locked.
 * {@link #UNRESTRICTED} is creative mode (and the headless tests that do not model an inventory): every supported
 * attachment is treated as owned.</p>
 */
public final class AttachmentInventoryCounts {

    /** Creative mode, and any caller that is not gating on inventory. */
    public static final AttachmentInventoryCounts UNRESTRICTED = new AttachmentInventoryCounts(Map.of(), true);

    /** Survival with an empty pack: every supported attachment is listed locked. */
    public static final AttachmentInventoryCounts EMPTY = new AttachmentInventoryCounts(Map.of(), false);

    private final Map<String, Integer> counts;
    private final boolean unrestricted;

    private AttachmentInventoryCounts(Map<String, Integer> counts, boolean unrestricted) {
        this.counts = Map.copyOf(counts);
        this.unrestricted = unrestricted;
    }

    /**
     * @param counts owned counts keyed by attachment id ({@code namespace:path})
     * @return the snapshot; missing ids are owned at zero
     */
    public static AttachmentInventoryCounts of(Map<String, Integer> counts) {
        if (counts == null || counts.isEmpty()) {
            return EMPTY;
        }
        Map<String, Integer> copy = new LinkedHashMap<>();
        counts.forEach((id, count) -> {
            if (id != null && !id.isBlank() && count != null && count > 0) {
                copy.merge(id.trim(), count, Integer::sum);
            }
        });
        return copy.isEmpty() ? EMPTY : new AttachmentInventoryCounts(copy, false);
    }

    /** @return whether every supported attachment is treated as owned (creative). */
    public boolean unrestricted() {
        return unrestricted;
    }

    /**
     * @param attachmentId an attachment id
     * @return how many of that attachment the player is carrying; {@code 0} when none or the id is empty
     */
    public int countOf(String attachmentId) {
        if (attachmentId == null || attachmentId.isBlank()) {
            return 0;
        }
        return Math.max(0, counts.getOrDefault(attachmentId, 0));
    }

    /**
     * @param attachmentId an attachment id
     * @return whether the player may apply that attachment from inventory (creative always may)
     */
    public boolean unlocked(String attachmentId) {
        return unrestricted || countOf(attachmentId) > 0;
    }
}
