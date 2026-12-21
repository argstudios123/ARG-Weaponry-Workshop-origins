package com.arg_studios.arg_weaponry.neoforge.optimization;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.optimization.RenderOptimization;
import com.arg_studios.arg_weaponry.optimization.RenderOptimizationSettings;
import com.arg_studios.arg_weaponry.optimization.RenderOptimizationSettingsStore;
import com.arg_studios.arg_weaponry.optimization.vbo.WeaponVboFeatureRenderer;
import com.arg_studios.arg_weaponry.platform.Services;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.RegisterFeatureRenderersEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Starts the render optimization on NeoForge.
 *
 * <p>Loads the feature's own settings file, then registers each optional bridge only when its mod is loaded - checked with
 * {@code ModList}, which loads no class of that mod - so neither Sodium's nor Iris' classes are resolved on a client that
 * does not have them. Any failure here leaves the feature off and the game running exactly as before.</p>
 */
public final class NeoForgeRenderOptimization {

    private NeoForgeRenderOptimization() {
    }

    /** Called once from the client setup. */
    public static void register() {
        try {
            RenderOptimizationSettings settings =
                    RenderOptimizationSettingsStore.loadOrCreate(Services.GAME_DIRECTORY.getGameDirectory());
            RenderOptimization.configure(settings);
            if (!settings.enabled()) {
                RenderOptimization.logSummary();
                return;
            }
            ModList mods = ModList.get();
            if (mods.isLoaded("sodium")) {
                RenderOptimization.registerSodiumBulkWriter();
            }
            if (mods.isLoaded("iris")) {
                RenderOptimization.registerShadowPassProbe(IrisShadowPassProbe::isRenderingShadowPass);
                RenderOptimization.registerShaderPackProbe(IrisShadowPassProbe::isShaderPackInUse);
                RenderOptimization.registerIrisVersion(IrisShadowPassProbe.irisVersion());
            }
            if (settings.vboEnabled()) {
                // NeoForge's official event, posted by every feature dispatcher vanilla creates. Listened to only when the
                // GPU path is on, so with it off no dispatcher is touched at all.
                NeoForge.EVENT_BUS.addListener(NeoForgeRenderOptimization::onRegisterFeatureRenderers);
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

    private static void onRegisterFeatureRenderers(RegisterFeatureRenderersEvent event) {
        event.register(WeaponVboFeatureRenderer.TYPE, new WeaponVboFeatureRenderer());
    }
}
