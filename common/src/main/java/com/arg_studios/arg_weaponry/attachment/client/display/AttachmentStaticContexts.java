package com.arg_studios.arg_weaponry.attachment.client.display;

import com.arg_studios.arg_weaponry.client.display.DisplayTransform;
import com.arg_studios.arg_weaponry.client.display.WeaponDisplay;

/**
 * Which display contexts draw an attachment item as a 3D model, and which keep the flat {@code slot} icon.
 *
 * <p>Unlike a weapon, an attachment has no separate first-person renderer. Inventory and hotbar ({@code gui}) draw the
 * authored slot texture. Every other vanilla context - first-person hands, third-person hands, ground, head, item frame
 * and shelf - draws the Bedrock model with the matching {@code display_views} transform.</p>
 *
 * <p>The shipped display files omit first-person keys. A missing first-person transform therefore falls back to the
 * matching third-person transform ({@code firstperson_righthand} → {@code thirdperson_righthand}, and the same for the
 * left hand). A context that has neither key uses the identity transform.</p>
 */
public final class AttachmentStaticContexts {

    private AttachmentStaticContexts() {
    }

    /**
     * @param contextName a serialized display-context name, may be {@code null}
     * @return whether that context draws the 2D slot icon
     */
    public static boolean usesSlotIcon(String contextName) {
        return "gui".equals(contextName);
    }

    /**
     * @param contextName a serialized display-context name, may be {@code null}
     * @return whether that context draws the 3D model
     */
    public static boolean rendersStatically(String contextName) {
        return contextName != null && !usesSlotIcon(contextName);
    }

    /**
     * Resolves the transform a context should apply.
     *
     * @param display     the attachment's display document
     * @param contextName the serialized context name
     * @return the authored transform, a third-person fallback for a missing first-person key, or identity
     */
    public static DisplayTransform transform(WeaponDisplay display, String contextName) {
        if (display == null) {
            return DisplayTransform.IDENTITY;
        }
        if (contextName != null && display.transforms().containsKey(contextName)) {
            return display.transform(contextName);
        }
        String fallback = firstPersonFallback(contextName);
        if (fallback != null && display.transforms().containsKey(fallback)) {
            return display.transform(fallback);
        }
        return DisplayTransform.IDENTITY;
    }

    /**
     * @param contextName a serialized context name
     * @return the third-person key used when a first-person key is missing, or {@code null}
     */
    public static String firstPersonFallback(String contextName) {
        if ("firstperson_righthand".equals(contextName)) {
            return "thirdperson_righthand";
        }
        if ("firstperson_lefthand".equals(contextName)) {
            return "thirdperson_lefthand";
        }
        return null;
    }
}
