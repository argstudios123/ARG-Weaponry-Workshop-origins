package com.arg_studios.arg_weaponry.neoforge.optimization;

import net.irisshaders.iris.api.v0.IrisApi;

/**
 * Asks Iris' public API whether its shadow pass is being drawn, and whether a shader pack is in use.
 *
 * <p>The only class of the render optimization that names an Iris type on NeoForge. It is registered by
 * {@link NeoForgeRenderOptimization} only when Iris is loaded, so it is never resolved on a client without Iris. It is separate
 * from the mod's existing {@code compat.NeoForgeIrisBridge} on purpose: the optimization feature does not touch any class
 * outside its own folder.</p>
 */
final class IrisShadowPassProbe {

    private IrisShadowPassProbe() {
    }

    /** @return whether Iris is drawing its shadow map right now */
    static boolean isRenderingShadowPass() {
        IrisApi api = IrisApi.getInstance();
        return api != null && api.isRenderingShadowPass();
    }

    /**
     * @return Iris' version, e.g. {@code 1.12.3+mc26.3}, or an empty string when it cannot be read. Read from Iris itself
     *         rather than from the mod list, so no class beyond Iris and the JDK is needed.
     */
    static String irisVersion() {
        try {
            String version = net.irisshaders.iris.Iris.getVersion();
            return version == null ? "" : version;
        } catch (RuntimeException | LinkageError unknown) {
            return "";
        }
    }

    /** @return whether an Iris shader pack is in use; the GPU weapon path steps aside while one is */
    static boolean isShaderPackInUse() {
        IrisApi api = IrisApi.getInstance();
        return api != null && api.isShaderPackInUse();
    }
}
