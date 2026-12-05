package com.arg_studios.arg_weaponry.neoforge.compat;

import net.irisshaders.iris.api.v0.IrisApi;

/**
 * The only class in the NeoForge module that names an Iris type.
 *
 * <p>It is deliberately separate from {@link NeoForgeRendererCompat}, which registers it: that registration only happens when
 * Iris is loaded, so this class - and with it the Iris API - is never resolved on a client without Iris. On a dedicated
 * server nothing here is ever touched, because the class lives in the client setup's call tree.</p>
 *
 * <p>The answer is used for one diagnostic line. ARG's scope needs no Iris pipeline assignment: its overlays are ordinary
 * vanilla translucent entity quads, which Iris already knows how to draw under any shader pack.</p>
 */
final class NeoForgeIrisBridge {

    private NeoForgeIrisBridge() {
    }

    /**
     * @return whether Iris is drawing a shader pack, or {@code null} when the API cannot answer
     */
    static Boolean shadersActive() {
        try {
            IrisApi api = IrisApi.getInstance();
            return api == null ? null : api.isShaderPackInUse();
        } catch (RuntimeException | LinkageError e) {
            // Mid-initialisation, or an API this build was not compiled against: "unknown" is a fine answer for a log line.
            return null;
        }
    }
}
