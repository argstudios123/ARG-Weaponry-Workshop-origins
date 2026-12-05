package com.arg_studios.arg_weaponry.network;

import com.arg_studios.arg_weaponry.Constants;

/**
 * The play-phase glue for the environmental effects.
 *
 * <p>Both payloads are clientbound only: a client never asks for an effect and never creates one on its own. The server
 * decides that an impact happened, resolves it and broadcasts it to the players close enough to perceive it. A client that
 * receives a payload spawns exactly the recipes it was given, which is why the same impact cannot be spawned twice.</p>
 */
public final class EnvironmentalEffectsProtocol {

    private EnvironmentalEffectsProtocol() {
    }

    /**
     * Declares the two clientbound payloads.
     *
     * @param network the loader's networking service
     * @param client  {@code true} on a physical client, which also needs the handler
     */
    public static void declarePayloads(INetworkService network, boolean client) {
        network.declareClientbound(INetworkService.Phase.PLAY, EnvironmentalImpactPayload.TYPE,
                EnvironmentalImpactPayload.CODEC, client ? EnvironmentalEffectsProtocol::onImpact : null);
        network.declareClientbound(INetworkService.Phase.PLAY, EnvironmentalTrailPayload.TYPE,
                EnvironmentalTrailPayload.CODEC, client ? EnvironmentalEffectsProtocol::onTrail : null);
    }

    private static void onImpact(EnvironmentalImpactPayload payload, INetworkService.ReplySender reply) {
        try {
            ClientSide.acceptImpact(payload);
        } catch (RuntimeException exception) {
            Constants.LOG.warn("[ARG] Environmental impact could not be displayed: {}", exception.toString());
        }
    }

    private static void onTrail(EnvironmentalTrailPayload payload, INetworkService.ReplySender reply) {
        try {
            ClientSide.acceptTrail(payload);
        } catch (RuntimeException exception) {
            Constants.LOG.warn("[ARG] Underwater trail could not be displayed: {}", exception.toString());
        }
    }

    /** Keeps every client-only call site in one class so a dedicated server never resolves a client renderer. */
    private static final class ClientSide {

        private ClientSide() {
        }

        private static void acceptImpact(EnvironmentalImpactPayload payload) {
            com.arg_studios.arg_weaponry.client.effects.EnvironmentalEffectClient.onImpact(payload);
        }

        private static void acceptTrail(EnvironmentalTrailPayload payload) {
            com.arg_studios.arg_weaponry.client.effects.EnvironmentalEffectClient.onTrail(payload);
        }
    }
}
