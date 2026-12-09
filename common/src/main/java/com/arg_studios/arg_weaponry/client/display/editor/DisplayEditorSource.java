package com.arg_studios.arg_weaponry.client.display.editor;

import com.arg_studios.arg_weaponry.attachment.client.display.AttachmentStaticContexts;
import com.arg_studios.arg_weaponry.client.display.AmmunitionDisplay;
import com.arg_studios.arg_weaponry.client.display.DisplayTransform;
import com.arg_studios.arg_weaponry.client.display.WeaponDisplay;

import java.util.Map;

/**
 * The display_views lookup the in-game renderer uses, so the editor loads the same numbers.
 *
 * <p>Resolution order matches vanilla {@code ItemTransforms} plus ARG's attachment first-person
 * fallback:</p>
 * <ol>
 *   <li>the explicit context key, when present;</li>
 *   <li>the other hand of the same person (lefthand → righthand), which vanilla copies as identical
 *   values and then mirrors at view time by negating TX, RY and RZ;</li>
 *   <li>for attachments and ammo, a missing first-person key falls back to the matching
 *   third-person key ({@link AttachmentStaticContexts}).</li>
 * </ol>
 */
public final class DisplayEditorSource {

    private DisplayEditorSource() {
    }

    /**
     * @param context a serialized context name
     * @return the opposite hand of the same person, or {@code null}
     */
    public static String otherHand(String context) {
        if (context == null) {
            return null;
        }
        return switch (context) {
            case "firstperson_righthand" -> "firstperson_lefthand";
            case "firstperson_lefthand" -> "firstperson_righthand";
            case "thirdperson_righthand" -> "thirdperson_lefthand";
            case "thirdperson_lefthand" -> "thirdperson_righthand";
            default -> null;
        };
    }

    /**
     * @param display the weapon display, may be {@code null}
     * @param context a serialized context name
     * @return the transform the static weapon renderer applies
     */
    public static DisplayTransform weapon(WeaponDisplay display, String context) {
        return resolve(display == null ? Map.of() : display.transforms(), context, false);
    }

    /**
     * @param display the attachment display, may be {@code null}
     * @param context a serialized context name
     * @return the transform {@code AttachmentStaticItemModel} applies
     */
    public static DisplayTransform attachment(WeaponDisplay display, String context) {
        return resolve(display == null ? Map.of() : display.transforms(), context, true);
    }

    /**
     * @param display the ammunition display, may be {@code null}
     * @param context a serialized context name
     * @return the authored transform, with the same fallbacks attachments use
     */
    public static DisplayTransform ammo(AmmunitionDisplay display, String context) {
        return resolve(display == null ? Map.of() : display.transforms(), context, true);
    }

    /**
     * Resolves one context against an authored transform map.
     *
     * @param transforms          context → transform
     * @param context             the requested context
     * @param firstPersonToThird  whether a missing first-person key may use third-person
     * @return the transform to edit / apply
     */
    public static DisplayTransform resolve(Map<String, DisplayTransform> transforms, String context,
                                           boolean firstPersonToThird) {
        if (transforms == null || context == null) {
            return DisplayTransform.IDENTITY;
        }
        DisplayTransform direct = transforms.get(context);
        if (direct != null) {
            return direct;
        }
        String other = otherHand(context);
        if (other != null) {
            DisplayTransform handed = transforms.get(other);
            if (handed != null) {
                return handed;
            }
        }
        if (firstPersonToThird) {
            String third = AttachmentStaticContexts.firstPersonFallback(context);
            if (third != null) {
                return resolve(transforms, third, false);
            }
        }
        return DisplayTransform.IDENTITY;
    }

    /**
     * @param transforms authored context → transform
     * @param context    the selected context
     * @return whether first-person is using the matching third-person entry because its own key is missing
     */
    public static boolean usesThirdPersonFallback(Map<String, DisplayTransform> transforms, String context) {
        if (transforms == null || context == null || transforms.containsKey(context)) {
            return false;
        }
        String third = AttachmentStaticContexts.firstPersonFallback(context);
        return third != null && transforms.containsKey(third);
    }
}
