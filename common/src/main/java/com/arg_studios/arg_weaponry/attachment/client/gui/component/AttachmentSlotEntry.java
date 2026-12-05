package com.arg_studios.arg_weaponry.attachment.client.gui.component;

import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;

/**
 * One row of the attachment-slot sidebar.
 *
 * <p>It is a value produced by the screen model, not a widget: the screen positions it inside
 * {@link com.arg_studios.arg_weaponry.attachment.client.gui.layout.AttachmentPanelLayout} and draws it. That keeps the
 * "what is in the list" decision testable and the "where is the list" decision separate.</p>
 *
 * @param path     the slot path this row installs into, e.g. {@code scope} or {@code scope/accessory}
 * @param slot     the connector's slot name
 * @param label    the text shown for the slot, derived from the slot name
 * @param depth    how deeply nested the slot is; {@code 0} for a weapon-level connector
 * @param hostName the name of the host the slot belongs to, or {@code null} for the weapon itself
 * @param installed the attachment currently installed there, or {@code null} when the slot is empty
 */
public record AttachmentSlotEntry(String path, String slot, String label, int depth, String hostName,
                                  AttachmentDefinition installed) {

    /**
     * @param path the slot path, e.g. {@code scope}
     * @return the label shown in the sidebar
     */
    public static String labelOf(String path) {
        if (path == null || path.isBlank()) {
            return "";
        }
        int separator = path.lastIndexOf('/');
        String slot = separator < 0 ? path : path.substring(separator + 1);
        StringBuilder label = new StringBuilder(slot.length());
        boolean capitalise = true;
        for (int index = 0; index < slot.length(); index++) {
            char character = slot.charAt(index);
            if (character == '_' || character == '-' || character == '.') {
                label.append(' ');
                capitalise = true;
                continue;
            }
            label.append(capitalise ? Character.toUpperCase(character) : character);
            capitalise = false;
        }
        return label.toString();
    }

    /**
     * The path of a slot as a breadcrumb, for the nested navigation line.
     *
     * @param path a slot path, for example {@code scope/accessory}
     * @return the labels joined by {@code  > }, or an empty string when there is no path
     */
    public static String breadcrumbOf(String path) {
        if (path == null || path.isBlank()) {
            return "";
        }
        StringBuilder breadcrumb = new StringBuilder();
        for (String segment : path.split("/")) {
            if (segment.isEmpty()) {
                continue;
            }
            if (breadcrumb.length() > 0) {
                breadcrumb.append(" > ");
            }
            breadcrumb.append(labelOf(segment));
        }
        return breadcrumb.toString();
    }

    /** @return whether the slot currently holds an attachment. */
    public boolean isOccupied() {
        return installed != null;
    }

    /** @return the text shown on the right of the row: the installed attachment's name, or a dash. */
    public String value() {
        return installed == null ? "-" : installed.name();
    }
}
