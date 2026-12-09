package com.arg_studios.arg_weaponry.client.display.editor;

import com.arg_studios.arg_weaponry.attachment.client.display.AttachmentStaticContexts;
import com.arg_studios.arg_weaponry.client.display.AmmunitionDisplay;
import com.arg_studios.arg_weaponry.client.display.DisplayTransform;
import com.arg_studios.arg_weaponry.client.display.WeaponDisplay;

/**
 * The display_views lookup the in-game renderer uses, so the editor loads the same numbers.
 *
 * <p>Weapons read {@link WeaponDisplay#transform(String)} exactly as
 * {@code WeaponStaticItemModel} does. Attachments go through
 * {@link AttachmentStaticContexts#transform(WeaponDisplay, String)}, including the first-person
 * fallback to the matching third-person key. Ammunition uses the same fallback against its own
 * display document.</p>
 */
public final class DisplayEditorSource {

    private DisplayEditorSource() {
    }

    /**
     * @param display the weapon display, may be {@code null}
     * @param context a serialized context name
     * @return the transform the static weapon renderer applies
     */
    public static DisplayTransform weapon(WeaponDisplay display, String context) {
        return display == null ? DisplayTransform.IDENTITY : display.transform(context);
    }

    /**
     * @param display the attachment display, may be {@code null}
     * @param context a serialized context name
     * @return the transform {@code AttachmentStaticItemModel} applies
     */
    public static DisplayTransform attachment(WeaponDisplay display, String context) {
        return AttachmentStaticContexts.transform(display, context);
    }

    /**
     * @param display the ammunition display, may be {@code null}
     * @param context a serialized context name
     * @return the authored transform, with the same first-person fallback attachments use
     */
    public static DisplayTransform ammo(AmmunitionDisplay display, String context) {
        if (display == null) {
            return DisplayTransform.IDENTITY;
        }
        if (context != null && display.transforms().containsKey(context)) {
            return display.transform(context);
        }
        String fallback = AttachmentStaticContexts.firstPersonFallback(context);
        if (fallback != null && display.transforms().containsKey(fallback)) {
            return display.transform(fallback);
        }
        return DisplayTransform.IDENTITY;
    }
}
