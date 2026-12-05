package com.arg_studios.arg_weaponry.network;

import com.arg_studios.arg_weaponry.Constants;

/**
 * The play-phase glue for bullet trails.
 *
 * <p>Like the bullet-hole impacts there is no serverbound payload: the client never invents a trail, and the server only
 * announces a ray it already resolved. A client that receives the packet creates one streak; nothing is stored on the
 * server, so there is nothing to clean up later.</p>
 *
 * <p>The payload is deliberately independent of Bullet Holes and of the environmental effects: a weapon may show trails
 * with both of them disabled, and a client that cannot render a trail simply shows none.</p>
 */
public final class BulletTrailProtocol {

    private BulletTrailProtocol() {
    }

    /**
     * Declares the clientbound trail payload.
     *
     * @param network the loader's networking service
     * @param client  {@code true} on a physical client, which also needs the handler
     */
    public static void declarePayloads(INetworkService network, boolean client) {
        network.declareClientbound(INetworkService.Phase.PLAY, BulletTrailPayload.TYPE,
                BulletTrailPayload.CODEC, client ? BulletTrailProtocol::onTrail : null);
    }

    /**
     * Client side: one shot's trail arrived.
     *
     * @param payload the trail
     * @param reply   unused; a trail needs no answer
     */
    private static void onTrail(BulletTrailPayload payload, INetworkService.ReplySender reply) {
        try {
            ClientSide.accept(payload);
        } catch (RuntimeException exception) {
            // A presentation packet must not disconnect a player; an unusable texture simply draws nothing.
            Constants.LOG.warn("[ARG] Bullet trail could not be displayed: {}", exception.toString());
        }
    }

    /**
     * The client-only call site, kept in its own class so a dedicated server can declare the payload without ever
     * resolving a client renderer.
     */
    private static final class ClientSide {

        private ClientSide() {
        }

        private static void accept(BulletTrailPayload payload) {
            com.arg_studios.arg_weaponry.client.bullettrails.BulletTrails.accept(payload);
        }
    }
}
