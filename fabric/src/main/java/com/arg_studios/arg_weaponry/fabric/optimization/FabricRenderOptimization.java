package com.arg_studios.arg_weaponry.fabric.optimization;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.optimization.RenderOptimization;
import com.arg_studios.arg_weaponry.optimization.RenderOptimizationSettings;
import com.arg_studios.arg_weaponry.optimization.RenderOptimizationSettingsStore;
import com.arg_studios.arg_weaponry.optimization.vbo.WeaponVboFeatureRenderer;
import com.arg_studios.arg_weaponry.platform.Services;
import net.fabricmc.fabric.api.client.rendering.v1.FeatureRendererRegistry;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Starts the render optimization on Fabric.
 *
 * <p>Loads the feature's own settings file, then registers each optional bridge only when its mod is loaded - checked with
 * {@code FabricLoader}, which loads no class of that mod - so neither Sodium's nor Iris' classes are resolved on a client
 * that does not have them. Any failure here leaves the feature off and the game running exactly as before.</p>
 */
public final class FabricRenderOptimization {

    private FabricRenderOptimization() {
    }

    /** Called once from the client initializer. */
    public static void register() {
        try {
            RenderOptimizationSettings settings =
                    RenderOptimizationSettingsStore.loadOrCreate(Services.GAME_DIRECTORY.getGameDirectory());
            RenderOptimization.configure(settings);
            if (!settings.enabled()) {
                RenderOptimization.logSummary();
                return;
            }
            FabricLoader loader = FabricLoader.getInstance();
            if (loader.isModLoaded("sodium")) {
                RenderOptimization.registerSodiumBulkWriter();
            }
            if (loader.isModLoaded("iris")) {
                RenderOptimization.registerShadowPassProbe(IrisShadowPassProbe::isRenderingShadowPass);
                RenderOptimization.registerShaderPackProbe(IrisShadowPassProbe::isShaderPackInUse);
                RenderOptimization.registerIrisVersion(loader.getModContainer("iris")
                        .map(container -> container.getMetadata().getVersion().getFriendlyString()).orElse(""));
            }
            if (settings.vboEnabled()) {
                // Fabric API's official registry: every feature dispatcher vanilla creates from now on gets the renderer.
                // Registered only when the GPU path is on, so with it off no dispatcher is touched at all.
                FeatureRendererRegistry.register(WeaponVboFeatureRenderer.TYPE, WeaponVboFeatureRenderer::new);
            }
            RenderOptimization.logSummary();
        } catch (RuntimeException | LinkageError failure) {
            RenderOptimization.configure(RenderOptimizationSettings.DISABLED);
            RenderOptimization.registerFastVertexWriter(null);
            RenderOptimization.registerShadowPassProbe(null);
            RenderOptimization.registerShaderPackProbe(null);
            Constants.LOG.error("[ARG] Render optimization could not start and stays off", failure);
        }
    }
}
