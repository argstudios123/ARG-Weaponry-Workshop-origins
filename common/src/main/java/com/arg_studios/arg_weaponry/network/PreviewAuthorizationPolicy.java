package com.arg_studios.arg_weaponry.network;

/**
 * The server's authorization rule for the recoil previewer.
 *
 * <p>This is a pure decision function so every access case can be tested without a server. The caller supplies facts the
 * server itself resolved: whether the connection is the integrated-server host and the player's real permission level.
 * The client never supplies either value.</p>
 */
public final class PreviewAuthorizationPolicy {

    /** Default permission level required on a multiplayer server. */
    public static final int DEFAULT_REQUIRED_PERMISSION_LEVEL = 2;

    /** Highest level vanilla defines, used for the host exception. */
    public static final int MAX_PERMISSION_LEVEL = 4;

    private PreviewAuthorizationPolicy() {
    }

    /**
     * The server's answer.
     *
     * @param granted         whether the previewer may open
     * @param permissionLevel the server-resolved permission level, {@code 0..4}
     * @param reason          a short server-generated explanation
     */
    public record Decision(boolean granted, int permissionLevel, String reason) {
    }

    /**
     * @param singleplayerOwner whether the player owns the integrated server (singleplayer/LAN host)
     * @param permissionLevel   the player's actual server permission level
     * @param requiredLevel     the required level, normally {@value #DEFAULT_REQUIRED_PERMISSION_LEVEL}
     * @return the decision, never {@code null}
     */
    public static Decision decide(boolean singleplayerOwner, int permissionLevel, int requiredLevel) {
        int required = clamp(requiredLevel);
        int actual = clamp(permissionLevel);
        if (singleplayerOwner) {
            return new Decision(true, MAX_PERMISSION_LEVEL, "singleplayer host");
        }
        if (actual >= required) {
            return new Decision(true, actual, "permission level " + actual);
        }
        return new Decision(false, actual, "requires permission level " + required);
    }

    private static int clamp(int value) {
        return Math.max(0, Math.min(MAX_PERMISSION_LEVEL, value));
    }
}
