package com.arg_studios.arg_weaponry.neoforge.compat;

import com.arg_studios.arg_weaponry.client.compat.RendererCompatibility;
import net.neoforged.fml.ModList;

/**
 * Wires the optional-renderer diagnostics on NeoForge.
 *
 * <p>The presence check is the loader's own mod list, so this class loads no renderer class at all. A probe is registered
 * only when its mod is present, which is what keeps the bridge classes - the only ones naming an Iris or Distant Horizons
 * type - out of a client that does not have them.</p>
 */
public final class NeoForgeRendererCompat {

    private NeoForgeRendererCompat() {
    }

    /** Registers the probes for whichever optional renderers this client actually has, then logs the findings. */
    public static void register() {
        if (ModList.get().isLoaded(RendererCompatibility.IRIS)) {
            RendererCompatibility.registerIrisProbe(NeoForgeIrisBridge::shadersActive);
        }
        if (ModList.get().isLoaded(RendererCompatibility.DISTANT_HORIZONS)) {
            RendererCompatibility.registerDistantHorizonsProbe(NeoForgeDistantHorizonsBridge::apiVersion);
        }
        RendererCompatibility.logCurrent();
    }
}
