package com.arg_studios.arg_weaponry.network;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;

/**
 * Resolves the facts {@link PreviewAuthorizationPolicy} needs from the authoritative server player.
 *
 * <p>Every value comes from the server: {@code MinecraftServer#isSingleplayerOwner} recognizes the integrated-server
 * host, and {@code MinecraftServer#getProfilePermissions} is the same op-level lookup vanilla commands use. A packet or
 * client-side flag can never influence the result.</p>
 */
public final class PreviewAuthorizationService {

    /** Permission level required on a multiplayer server. */
    public static final int REQUIRED_PERMISSION_LEVEL = PreviewAuthorizationPolicy.DEFAULT_REQUIRED_PERMISSION_LEVEL;

    private PreviewAuthorizationService() {
    }

    /**
     * @param player the player attempting to open the tool
     * @return the server's decision; a missing player/server is always denied
     */
    public static PreviewAuthorizationPolicy.Decision authorize(ServerPlayer player) {
        if (player == null || player.level() == null) {
            return PreviewAuthorizationPolicy.decide(false, 0, REQUIRED_PERMISSION_LEVEL);
        }
        MinecraftServer server = player.level().getServer();
        if (server == null) {
            return PreviewAuthorizationPolicy.decide(false, 0, REQUIRED_PERMISSION_LEVEL);
        }
        boolean owner = server.isSingleplayerOwner(player.nameAndId());
        LevelBasedPermissionSet permissions = server.getProfilePermissions(player.nameAndId());
        int level = permissions == null ? 0 : permissions.level().id();
        return PreviewAuthorizationPolicy.decide(owner, level, REQUIRED_PERMISSION_LEVEL);
    }
}
