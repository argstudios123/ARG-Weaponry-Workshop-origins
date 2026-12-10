package com.arg_studios.arg_weaponry.attachment.client.gui;

import com.arg_studios.arg_weaponry.attachment.category.AttachmentCategoryCatalog;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.weapon.ResourceId;

/**
 * Chooses which texture a row or a slot wants to draw, before the client asks whether that PNG exists.
 *
 * <p>Two sources, in order: the attachment's own authored icon (the display document's {@code slot} texture, or an
 * explicit {@code attachment_icon}), then the icon its pack declared for the category
 * ({@code attachment_category_icon}). There is no third, built-in source: this build ships no category-to-icon table, so a
 * category whose pack declares no icon simply draws no icon.</p>
 *
 * <p>The decision is pure - the caller supplies whether the authored texture could actually be found - so "a missing
 * icon never draws a checkerboard" is a tested property rather than a hope.</p>
 */
public final class AttachmentListIcons {

    private AttachmentListIcons() {
    }

    /**
     * @param definition   the attachment, may be {@code null}
     * @param catalog      what the packs declared about their categories, may be {@code null}
     * @param authoredIcon whether the definition's own icon texture exists client-side; ignored when it has none
     * @return the texture id to try, or {@code null} when neither source declares one
     */
    public static ResourceId iconFor(AttachmentDefinition definition, AttachmentCategoryCatalog catalog,
                                     boolean authoredIcon) {
        if (definition == null) {
            return null;
        }
        if (definition.icon() != null && authoredIcon) {
            return definition.icon();
        }
        if (definition.category() == null || catalog == null) {
            return null;
        }
        return catalog.icon(definition.category().id());
    }

    /**
     * @param definition the attachment, may be {@code null}
     * @return whether the definition carries an icon of its own
     */
    public static boolean hasAuthoredIcon(AttachmentDefinition definition) {
        return definition != null && definition.icon() != null;
    }
}
