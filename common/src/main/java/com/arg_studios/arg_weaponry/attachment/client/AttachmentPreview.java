package com.arg_studios.arg_weaponry.attachment.client;

import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;

/**
 * The client-only "what would this look like" state behind the screen's preview control.
 *
 * <p>The preview is a ghost: it is never installed, never stored and never sent anywhere. It exists so the player can see
 * an attachment on the weapon before buying into it, which is the whole point of the preview control in a customization
 * interface. It is scoped to one weapon, so previewing on weapon A and switching to weapon B cannot draw a ghost on B.</p>
 *
 * <p>Holds no rendering objects and no clock: the renderer asks it one question per connector and draws what it returns.</p>
 */
public final class AttachmentPreview {

    private static String weaponKey;
    private static AttachmentInstall ghost;

    private AttachmentPreview() {
    }

    /**
     * @param key   the identity of the weapon the preview belongs to
     * @param value the attachment to show, or {@code null} to clear
     */
    public static void show(String key, AttachmentInstall value) {
        weaponKey = key;
        ghost = value;
    }

    /** Stops previewing anything. Called when the screen closes, the world unloads and the held weapon changes. */
    public static void clear() {
        weaponKey = null;
        ghost = null;
    }

    /** @return whether anything is being previewed. */
    public static boolean isActive() {
        return ghost != null;
    }

    /**
     * @param key  the weapon being drawn
     * @param path the slot path the renderer is about to draw
     * @return the ghost installation for that exact slot and weapon, or {@code null}
     */
    public static AttachmentInstall ghostFor(String key, String path) {
        if (ghost == null || key == null || path == null) {
            return null;
        }
        if (!key.equals(weaponKey) || !ghost.path().equals(path)) {
            return null;
        }
        return ghost;
    }

    /**
     * @param key the weapon being drawn
     * @return the ghost installation previewed for that weapon, or {@code null}
     */
    public static AttachmentInstall ghostOf(String key) {
        if (ghost == null || key == null || !key.equals(weaponKey)) {
            return null;
        }
        return ghost;
    }

    /** @return the previewed installation, or {@code null}; for diagnostics and the screen's info panel. */
    public static AttachmentInstall ghost() {
        return ghost;
    }
}
