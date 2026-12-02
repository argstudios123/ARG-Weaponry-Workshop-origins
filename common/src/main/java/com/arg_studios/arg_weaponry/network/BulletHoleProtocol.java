package com.arg_studios.arg_weaponry.network;

import com.arg_studios.arg_weaponry.Constants;

/**
 * The play-phase glue for bullet-hole impacts.
 *
 * <p>There is deliberately no serverbound payload: the client never creates a decal on its own and never asks the server
 * for one. The server decides that a shot hit a block, resolves the weapon configuration, and broadcasts
 * {@link BulletHoleImpactPayload} to the players close enough to perceive it. A client that receives the payload creates
 * exactly one decal, so the same impact cannot be created twice.</p>
 */
public final class BulletHoleProtocol {

    private BulletHoleProtocol() {
    }

    /**
     * Declares the clientbound impact payload.
     *
     * @param network the loader's networking service
     * @param client  {@code true} on a physical client, which also needs the handler
     */
    public static void declarePayloads(INetworkService network, boolean client) {
        network.declareClientbound(INetworkService.Phase.PLAY, BulletHoleImpactPayload.TYPE,
                BulletHoleImpactPayload.CODEC, client ? BulletHoleProtocol::onImpact : null);
    }

    /**
     * Client side: one impact arrived.
     *
     * @param payload the impact
     * @param reply   unused; an impact needs no answer
     */
    private static void onImpact(BulletHoleImpactPayload payload, INetworkService.ReplySender reply) {
        try {
            ClientSide.accept(payload);
        } catch (RuntimeException exception) {
            // A presentation packet must not disconnect a player; an unusable texture or sound is skipped.
            Constants.LOG.warn("[ARG] Bullet-hole impact could not be displayed: {}", exception.toString());
        }
    }

    /**
     * The client-only call site, kept in its own class so a dedicated server can declare the payload without ever
     * resolving a client renderer.
     */
    private static final class ClientSide {

        private ClientSide() {
        }

        private static void accept(BulletHoleImpactPayload payload) {
            com.arg_studios.arg_weaponry.client.bulletholes.BulletHoleClient.onImpact(payload);
        }
    }
}
