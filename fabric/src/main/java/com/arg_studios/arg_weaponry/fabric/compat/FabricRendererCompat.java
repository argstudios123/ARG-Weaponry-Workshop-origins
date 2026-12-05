package com.arg_studios.arg_weaponry.fabric.compat;

import com.arg_studios.arg_weaponry.client.compat.RendererCompatibility;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Wires the optional-renderer diagnostics on Fabric.
 *
 * <p>The presence check is {@code FabricLoader}'s own, so this class loads no renderer class at all. A probe is registered
 * only when its mod is present, which is what keeps the bridge classes - the only ones naming an Iris or Distant Horizons
 * type - out of a client that does not have them.</p>
 */
public final class FabricRendererCompat {

    private FabricRendererCompat() {
    }

    /** Registers the probes for whichever optional renderers this client actually has, then logs the findings. */
    public static void register() {
        FabricLoader loader = FabricLoader.getInstance();
        if (loader.isModLoaded(RendererCompatibility.IRIS)) {
            RendererCompatibility.registerIrisProbe(FabricIrisBridge::shadersActive);
        }
        if (loader.isModLoaded(RendererCompatibility.DISTANT_HORIZONS)) {
            RendererCompatibility.registerDistantHorizonsProbe(FabricDistantHorizonsBridge::apiVersion);
        }
        RendererCompatibility.logCurrent();
    }
}
