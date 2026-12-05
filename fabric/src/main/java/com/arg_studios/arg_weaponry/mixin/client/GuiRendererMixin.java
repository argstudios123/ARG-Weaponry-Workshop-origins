package com.arg_studios.arg_weaponry.mixin.client;

import com.arg_studios.arg_weaponry.attachment.client.gui.preview.AttachmentPreviewRenderer;
import com.arg_studios.arg_weaponry.attachment.client.gui.preview.AttachmentPreviewState;
import com.arg_studios.arg_weaponry.client.display.editor.preview.DisplayPreviewRenderer;
import com.arg_studios.arg_weaponry.client.display.editor.preview.DisplayPreviewState;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Registers the display editor's and the attachment screen's picture-in-picture renderers with the GUI renderer.
 *
 * <h2>Why this is a Fabric-only mixin</h2>
 * <p>{@code GuiRenderer} builds its renderer map from the list vanilla hands it, with no extension point. On Fabric that map
 * is the vanilla field {@code pictureInPictureRenderers}, so this adds the two renderers to a mutable copy of it.
 * <strong>NeoForge patches that class</strong>: the field is replaced by {@code pictureInPictureRendererPools} of NeoForge's
 * own pool type and taken from its own registration list, so a {@code @Shadow} of the vanilla field cannot apply there - it
 * is exactly the mixin failure that stopped the NeoForge client from starting. NeoForge therefore registers the same two
 * renderers through {@code RegisterPictureInPictureRenderersEvent} instead (see {@code NeoForgeClientSetup}), which is that
 * loader's supported extension point, and this class never loads on NeoForge at all.</p>
 *
 * <p>Nothing else in the GUI is touched, and when no preview state is queued the renderers are simply never invoked.</p>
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
        // Vanilla builds this map as an ImmutableMap, so replace it with a mutable copy that also knows our renderers.
        Map<Class<? extends PictureInPictureRenderState>, PictureInPictureRenderer<?>> renderersCopy =
                new HashMap<>(pictureInPictureRenderers);
        renderersCopy.put(DisplayPreviewState.class, new DisplayPreviewRenderer());
        // The attachment screen's model preview is the same kind of isolated scene: a picture-in-picture renderer that draws
        // one attachment model into the panel's rectangle and never touches the world or the weapon passes.
        renderersCopy.put(AttachmentPreviewState.class, new AttachmentPreviewRenderer());
        this.pictureInPictureRenderers = renderersCopy;
    }
}
