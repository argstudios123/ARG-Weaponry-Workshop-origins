package com.arg_studios.arg_weaponry.attachment.client.gui;

import com.arg_studios.arg_weaponry.attachment.networking.AttachmentRequestPayload;
import com.arg_studios.arg_weaponry.attachment.preset.AttachmentPreset;
import com.arg_studios.arg_weaponry.attachment.networking.AttachmentResultPayload;
import com.arg_studios.arg_weaponry.platform.Services;

/**
 * The client's request bookkeeping for the attachment screen.
 *
 * <p>It does not own any attachment state. It numbers requests (so a replayed or duplicated request can be recognised),
 * sends the intent through the existing networking service and remembers the last verdict so the screen can show it.
 * Everything else the screen shows comes from the stack's synchronized data component.</p>
 *
 * <p>Static because there is exactly one local player and one main-hand weapon; the screen itself keeps the selection.</p>
 */
public final class AttachmentScreenSession {

    private static int sequence;
    private static String lastMessage = "";
    private static boolean lastAccepted;
    private static String lastStatus = "";
    private static AttachmentRequestPayload.Action lastAction;
    private static int answered;
    private static String pendingNewName = "";
    private static String pendingOldName = "";
    private static String lastNewName = "";
    private static String lastOldName = "";

    private AttachmentScreenSession() {
    }

    /**
     * @return the next request sequence number, never zero and strictly increasing
     */
    public static synchronized int nextSequence() {
        sequence = sequence == Integer.MAX_VALUE ? 1 : sequence + 1;
        return sequence;
    }

    /**
     * Asks the server to install one attachment.
     *
     * @param slotPath     the slot path
     * @param attachmentId the attachment to install
     */
    public static void requestInstall(String slotPath, String attachmentId) {
        requestInstall(slotPath, attachmentId, "", "");
    }

    /**
     * Asks the server to install one attachment, remembering the names the toast will use.
     *
     * @param slotPath     the slot path
     * @param attachmentId the attachment to install
     * @param newName      the display name of the attachment being installed
     * @param oldName      the display name of the occupant being replaced, or empty
     */
    public static void requestInstall(String slotPath, String attachmentId, String newName, String oldName) {
        if (slotPath == null || slotPath.isBlank() || attachmentId == null || attachmentId.isBlank()) {
            return;
        }
        pendingNewName = newName == null ? "" : newName;
        pendingOldName = oldName == null ? "" : oldName;
        lastMessage = "";
        Services.NETWORK.sendToServer(new AttachmentRequestPayload(AttachmentRequestPayload.Action.INSTALL,
                slotPath, attachmentId, nextSequence()));
    }

    /**
     * Asks the server to remove whatever is installed at one slot path.
     *
     * @param slotPath the slot path
     */
    public static void requestRemove(String slotPath) {
        requestRemove(slotPath, "");
    }

    /**
     * Asks the server to remove whatever is installed at one slot path, remembering the name the toast will use.
     *
     * @param slotPath the slot path
     * @param oldName  the display name of the occupant
     */
    public static void requestRemove(String slotPath, String oldName) {
        if (slotPath == null || slotPath.isBlank()) {
            return;
        }
        pendingNewName = "";
        pendingOldName = oldName == null ? "" : oldName;
        lastMessage = "";
        Services.NETWORK.sendToServer(new AttachmentRequestPayload(AttachmentRequestPayload.Action.REMOVE,
                slotPath, "", nextSequence()));
    }

    /**
     * Asks the server to store the weapon's current configuration under a name.
     *
     * @param name the preset name; the server snapshots its own tree, so no configuration is sent
     */
    public static void requestSavePreset(String name) {
        sendPreset(AttachmentRequestPayload.Action.SAVE_PRESET, name);
    }

    /**
     * Asks the server to apply a stored preset.
     *
     * @param name the preset name
     */
    public static void requestLoadPreset(String name) {
        sendPreset(AttachmentRequestPayload.Action.LOAD_PRESET, name);
    }

    /**
     * Asks the server to forget a stored preset.
     *
     * @param name the preset name
     */
    public static void requestDeletePreset(String name) {
        sendPreset(AttachmentRequestPayload.Action.DELETE_PRESET, name);
    }

    private static void sendPreset(AttachmentRequestPayload.Action action, String name) {
        if (action == null || !AttachmentPreset.isUsableName(name)) {
            return;
        }
        lastMessage = "";
        Services.NETWORK.sendToServer(new AttachmentRequestPayload(action, "", AttachmentPreset.normaliseName(name),
                nextSequence()));
    }

    /**
     * Records one outcome so the screen can show it.
     *
     * @param payload the outcome the server sent
     */
    public static synchronized void onResult(AttachmentResultPayload payload) {
        if (payload == null) {
            return;
        }
        lastAccepted = payload.verdict().isAccepted();
        lastMessage = (lastAccepted ? "" : payload.verdict().description());
        lastStatus = describe(payload);
        lastAction = payload.action();
        lastNewName = pendingNewName;
        lastOldName = pendingOldName;
        pendingNewName = "";
        pendingOldName = "";
        answered++;
    }

    /** @return the display name of the attachment the last request installed, or empty. */
    public static synchronized String lastNewName() {
        return lastNewName;
    }

    /** @return the display name of the occupant the last request replaced or removed, or empty. */
    public static synchronized String lastOldName() {
        return lastOldName;
    }

    /** @return the last refusal reason, or an empty string after an accepted change. */
    public static synchronized String lastMessage() {
        return lastMessage;
    }

    /**
     * @param payload the outcome the server sent
     * @return the one-line status the preset strip shows
     */
    private static String describe(AttachmentResultPayload payload) {
        String name = payload.attachmentId();
        if (!payload.action().isPreset()) {
            return payload.verdict().isAccepted() ? "" : "refused: " + payload.verdict().description();
        }
        return switch (payload.action()) {
            case SAVE_PRESET -> payload.verdict().isAccepted() ? "saved '" + name + "'" : "";
            case LOAD_PRESET -> payload.verdict().isAccepted() ? "loaded '" + name + "'" : "";
            case DELETE_PRESET -> payload.verdict().isAccepted() ? "deleted '" + name + "'" : "";
            default -> "";
        };
    }

    /** @return the last preset status line, or an empty string. */
    public static synchronized String lastStatus() {
        return lastStatus;
    }

    /**
     * @return how many requests the server has answered; a screen compares it with the value it last saw to react exactly once
     *         to each answer
     */
    public static synchronized int answered() {
        return answered;
    }

    /** @return the action of the last answered request, or {@code null}. */
    public static synchronized AttachmentRequestPayload.Action lastAction() {
        return lastAction;
    }

    /** @return whether the last answered request was accepted. */
    public static synchronized boolean lastAccepted() {
        return lastAccepted;
    }

    /** Forgets the sequence and the last verdict; called when the world unloads. */
    public static synchronized void reset() {
        sequence = 0;
        lastMessage = "";
        lastAccepted = true;
        lastStatus = "";
        lastAction = null;
        answered = 0;
        pendingNewName = "";
        pendingOldName = "";
        lastNewName = "";
        lastOldName = "";
    }
}
