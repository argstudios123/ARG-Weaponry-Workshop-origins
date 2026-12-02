package com.arg_studios.arg_weaponry.mixin.client;

import com.arg_studios.arg_weaponry.client.display.editor.preview.DisplayPreviewRenderer;
import com.arg_studios.arg_weaponry.client.display.editor.preview.DisplayPreviewState;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.Map;

/**
 * Registers the display editor's picture-in-picture renderer with the GUI renderer.
 *
 * <p>{@code GuiRenderer} builds its renderer map from the list vanilla hands it, with no extension point for mods. This adds the
 * one renderer the display editor needs; nothing else in the GUI is touched, and when no preview state is queued the renderer is
 * simply never invoked.</p>
 */
@Mixin(GuiRenderer.class)
public abstract class GuiRendererMixin {

    @Shadow
    @Final
    @Mutable
    private Map<Class<? extends PictureInPictureRenderState>, PictureInPictureRenderer<?>> pictureInPictureRenderers;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void argWeaponry$registerDisplayPreview(GuiRenderState renderState,
                                                    FeatureRenderDispatcher featureRenderDispatcher,
                                                    List<PictureInPictureRenderer<?>> renderers,
                                                    CallbackInfo callbackInfo) {
        // Vanilla builds this map as an ImmutableMap, so replace it with a mutable copy that also knows our renderer.
        Map<Class<? extends PictureInPictureRenderState>, PictureInPictureRenderer<?>> renderersCopy =
                new java.util.HashMap<>(pictureInPictureRenderers);
        renderersCopy.put(DisplayPreviewState.class, new DisplayPreviewRenderer());
        this.pictureInPictureRenderers = renderersCopy;
    }
}
