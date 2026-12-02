package com.arg_studios.arg_weaponry.mixin.client;

import com.arg_studios.arg_weaponry.client.display.editor.preview.GuiGraphicsExtractorAccess;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * Implements {@link GuiGraphicsExtractorAccess}.
 *
 * <p>Read-only: it exposes the private render-state field the screen already writes through, without changing any extraction
 * behaviour.</p>
 */
@Mixin(GuiGraphicsExtractor.class)
public abstract class GuiGraphicsExtractorMixin implements GuiGraphicsExtractorAccess {

    @Shadow
    @Final
    private GuiRenderState guiRenderState;

    @Override
    public GuiRenderState argWeaponry$guiRenderState() {
        return guiRenderState;
    }
}
