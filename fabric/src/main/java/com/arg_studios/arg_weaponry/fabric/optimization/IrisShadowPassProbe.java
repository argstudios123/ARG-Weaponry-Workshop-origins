package com.arg_studios.arg_weaponry.fabric.optimization;

import net.irisshaders.iris.api.v0.IrisApi;

/**
 * Asks Iris' public API whether its shadow pass is being drawn, and whether a shader pack is in use.
 *
 * <p>The only class of the render optimization that names an Iris type on Fabric. It is registered by
 * {@link FabricRenderOptimization} only when Iris is loaded, so it is never resolved on a client without Iris. It is separate
 * from the mod's existing {@code compat.FabricIrisBridge} on purpose: the optimization feature does not touch any class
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

    /** @return whether an Iris shader pack is in use; the GPU weapon path steps aside while one is */
    static boolean isShaderPackInUse() {
        IrisApi api = IrisApi.getInstance();
        return api != null && api.isShaderPackInUse();
    }
}
