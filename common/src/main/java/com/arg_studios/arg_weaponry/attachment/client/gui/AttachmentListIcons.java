package com.arg_studios.arg_weaponry.attachment.client.gui;

import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;

/**
 * Chooses the icon a list row draws.
 *
 * <p>Three sources, in order: the attachment's own authored icon (the display document's {@code slot} texture, or an explicit
 * {@code attachment_icon}), then the icon of its category, then the generic empty-slot icon. The decision is pure - the caller
 * supplies whether the authored texture could actually be found - so "a missing icon never draws a checkerboard" is a tested
 * property rather than a hope.</p>
 */
public final class AttachmentListIcons {

    private AttachmentListIcons() {
    }

    /**
     * @param definition   the attachment, may be {@code null}
     * @param authoredIcon whether the definition's own icon texture exists client-side; ignored when it has none
     * @return the icon texture path, relative to {@code textures/} and without an extension
     */
    public static String iconPathFor(AttachmentDefinition definition, boolean authoredIcon) {
        if (definition == null) {
            return AttachmentGuiAssets.iconPath(null);
        }
        if (definition.icon() != null && authoredIcon) {
            return definition.icon().path();
        }
        return AttachmentGuiAssets.iconPath(AttachmentGuiAssets.iconKeyFor(
                definition.category() == null ? null : definition.category().id()));
    }

    /**
     * @param definition the attachment, may be {@code null}
     * @return whether the definition carries an icon of its own
     */
    public static boolean hasAuthoredIcon(AttachmentDefinition definition) {
        return definition != null && definition.icon() != null;
    }
}
