package com.arg_studios.arg_weaponry.attachment.client.gui.component;

import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;

/**
 * One row of the compatible-attachment list.
 *
 * <p>Only entries the authority would accept are built into the list, which is what keeps the screen from offering an
 * installation the server is going to refuse. The verdict is kept next to the definition so the row can still show the
 * state of the slot it belongs to (installed or not) without re-running the rules per frame.</p>
 *
 * @param definition the attachment
 * @param installed  whether this is the attachment currently installed in the selected slot
 * @param locked     whether the weapon supports it but the player does not own one
 * @param ownedCount how many of this attachment the player is carrying; {@code 0} when locked or uncounted
 * @param zoomLevels the number of magnification levels the attachment declares, or {@code 0} when it has no
 *                   {@code Aiming} feature; shown in the row so the player can tell the optics apart
 */
public record AttachmentListEntry(AttachmentDefinition definition, boolean installed, boolean locked, int ownedCount,
                                  int zoomLevels) {

    /**
     * @param definition the attachment
     * @param installed  whether it is the installed one
     * @return the row, unlocked, with no owned count
     */
    public static AttachmentListEntry of(AttachmentDefinition definition, boolean installed) {
        return of(definition, installed, false, 0);
    }

    /**
     * @param definition the attachment
     * @param installed  whether it is the installed one
     * @param locked     whether it is shown but cannot be applied
     * @param ownedCount how many the player is carrying
     * @return the row
     */
    public static AttachmentListEntry of(AttachmentDefinition definition, boolean installed, boolean locked,
                                         int ownedCount) {
        if (definition == null) {
            throw new IllegalArgumentException("A list entry needs a definition");
        }
        int levels = definition.aiming() == null ? 0 : definition.aiming().levelCount();
        return new AttachmentListEntry(definition, installed, locked, Math.max(0, ownedCount), levels);
    }

    /** @return whether the player may apply this attachment. */
    public boolean canApply() {
        return !locked && !installed;
    }

    /**
     * Whether this row shows the "Equipped" label.
     *
     * <p>The label belongs to the one attachment currently installed in the selected slot, whatever else its definition
     * declares: a connector-less attachment such as a magazine has always shown it, and an attachment whose model
     * exposes child connectors shows it the same way now. The screen rebuilds its list from the installed tree every
     * tick, so applying or removing an attachment moves the label on the next frame without any extra state.</p>
     *
     * @return {@code true} when this is the attachment installed in the selected slot
     */
    public boolean showsEquippedLabel() {
        return installed;
    }

    /** @return the attachment's display name. */
    public String name() {
        return definition.name();
    }

    /** @return the attachment's category id, shown as the row's subtitle. */
    public String category() {
        return definition.category().id();
    }

    /** @return the short zoom label, or an empty string when the attachment is not optical. */
    public String zoomLabel() {
        if (zoomLevels <= 0) {
            return "";
        }
        StringBuilder label = new StringBuilder();
        for (int index = 0; index < zoomLevels; index++) {
            if (index > 0) {
                label.append('/');
            }
            label.append(formatZoom(definition.aiming().zoomAt(index)));
        }
        return label.toString();
    }

    private static String formatZoom(double zoom) {
        if (zoom == Math.rint(zoom)) {
            return Long.toString((long) zoom) + "x";
        }
        return String.format(java.util.Locale.ROOT, "%.1fx", zoom);
    }
}
