package com.arg_studios.arg_weaponry.attachment.networking;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentVerdict;
import com.arg_studios.arg_weaponry.network.INetworkService;
import net.minecraft.server.level.ServerPlayer;

/**
 * The play-phase glue for the attachment screen: one serverbound request, one clientbound outcome.
 *
 * <p>Identical in shape to {@code WeaponInspectProtocol}: the handler unwraps nothing but an intent and hands it to
 * {@link AttachmentService}, which owns the whole authoritative decision. The client handler only reports the verdict to
 * the open screen.</p>
 */
public final class AttachmentProtocol {

    private AttachmentProtocol() {
    }

    /**
     * Declares both payload types through the networking service.
     *
     * @param network the loader's networking service
     * @param client  {@code true} on a physical client, which also needs the outcome handler
     */
    public static void declarePayloads(INetworkService network, boolean client) {
        network.declareServerbound(INetworkService.Phase.PLAY, AttachmentRequestPayload.TYPE,
                AttachmentRequestPayload.CODEC, AttachmentProtocol::onRequest);
        network.declareClientbound(INetworkService.Phase.PLAY, AttachmentResultPayload.TYPE,
                AttachmentResultPayload.CODEC, client ? AttachmentProtocol::onResult : null);
    }

    /**
     * Server side: handles one attachment request.
     *
     * @param payload the request
     * @param context the connection it arrived on
     */
    private static void onRequest(AttachmentRequestPayload payload, INetworkService.ServerContext context) {
        ServerPlayer player = context.player();
        if (player == null) {
            return;
        }
        AttachmentVerdict replayed = AttachmentService.replayed(player, payload.sequence());
        AttachmentVerdict verdict = replayed != null ? replayed : payload.isPreset()
                ? AttachmentService.preset(player, payload.action(), payload.presetName())
                : switch (payload.action()) {
                    case INSTALL -> AttachmentService.install(player, payload.slotPath(), payload.attachmentId());
                    case REMOVE -> AttachmentService.remove(player, payload.slotPath());
                    default -> AttachmentVerdict.PRESET_UNKNOWN;
                };
        if (replayed == null) {
            AttachmentService.remember(player, payload.sequence(), verdict);
        }
        if (!verdict.isAccepted()) {
            Constants.LOG.debug("[ARG] The attachment request {} ({}) from {} was refused: {}", payload.sequence(),
                    payload.action(), player.getName().getString(), verdict);
        }
        AttachmentService.reply(player, payload.action(), payload.slotPath(), payload.attachmentId(), verdict,
                payload.sequence());
    }

    /**
     * Client side: one attachment outcome arrived.
     *
     * @param payload the outcome
     * @param reply   unused; an outcome needs no answer
     */
    private static void onResult(AttachmentResultPayload payload, INetworkService.ReplySender reply) {
        ClientSide.onResult(payload);
    }

    /**
     * The client-only call site, kept in its own class so a dedicated server can declare the types without resolving the
     * client screen and everything it touches.
     */
    private static final class ClientSide {

        private ClientSide() {
        }

        private static void onResult(AttachmentResultPayload payload) {
            com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentScreenSession.onResult(payload);
        }
    }
}
