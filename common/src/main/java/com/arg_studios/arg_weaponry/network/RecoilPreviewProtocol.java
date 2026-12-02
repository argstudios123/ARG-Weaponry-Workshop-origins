package com.arg_studios.arg_weaponry.network;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.platform.Services;
import net.minecraft.server.level.ServerPlayer;

/**
 * The play-phase glue for the recoil previewer authorization request.
 *
 * <p>There is intentionally no server-side preview action in this protocol. The server validates the sending player's real
 * permission level and returns the decision; the preview simulation and the JSON export remain entirely client-side.
 * A hand-constructed request can therefore only ask the server to repeat that validation, never execute a developer
 * operation.</p>
 */
public final class RecoilPreviewProtocol {

    private RecoilPreviewProtocol() {
    }

    /**
     * Declares both payload types through the loader-independent networking service.
     *
     * @param network the loader's networking service
     * @param client  {@code true} on a physical client, which also needs the result handler
     */
    public static void declarePayloads(INetworkService network, boolean client) {
        network.declareServerbound(INetworkService.Phase.PLAY, RecoilPreviewAuthRequestPayload.TYPE,
                RecoilPreviewAuthRequestPayload.CODEC, RecoilPreviewProtocol::onRequest);
        network.declareClientbound(INetworkService.Phase.PLAY, RecoilPreviewAuthResultPayload.TYPE,
                RecoilPreviewAuthResultPayload.CODEC, client ? RecoilPreviewProtocol::onResult : null);
    }

    private static void onRequest(RecoilPreviewAuthRequestPayload payload, INetworkService.ServerContext context) {
        ServerPlayer player = context.player();
        if (player == null) {
            return;
        }
        PreviewAuthorizationPolicy.Decision decision = PreviewAuthorizationService.authorize(player);
        Constants.LOG.debug("[ARG] Recoil previewer authorization for {}: {} ({})",
                player.getName().getString(), decision.granted(), decision.reason());
        if (!Services.NETWORK.canSendToPlayer(player, RecoilPreviewAuthResultPayload.TYPE)) {
            Constants.LOG.warn("[ARG] The client of {} cannot receive the recoil previewer authorization result",
                    player.getName().getString());
            return;
        }
        Services.NETWORK.sendToPlayer(player, new RecoilPreviewAuthResultPayload(payload.sequence(),
                decision.granted(), decision.permissionLevel(), payload.openRequested(), decision.reason()));
    }

    private static void onResult(RecoilPreviewAuthResultPayload payload, INetworkService.ReplySender reply) {
        ClientSide.onResult(payload);
    }

    /**
     * Client-only delegation, kept in its own class so a dedicated server can declare the payload types without
     * resolving the preview screen and the client classes it touches.
     */
    private static final class ClientSide {

        private ClientSide() {
        }

        private static void onResult(RecoilPreviewAuthResultPayload payload) {
            com.arg_studios.arg_weaponry.client.recoil.preview.RecoilPreview.instance()
                    .onAuthorizationResult(payload);
        }
    }
}
