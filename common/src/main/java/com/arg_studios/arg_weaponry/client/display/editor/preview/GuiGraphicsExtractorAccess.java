package com.arg_studios.arg_weaponry.client.display.editor.preview;

import net.minecraft.client.renderer.state.gui.GuiRenderState;

/**
 * Exposes the GUI render state so the display editor can queue its picture-in-picture preview.
 *
 * <p>{@code GuiGraphicsExtractor} keeps the frame's {@link GuiRenderState} private and offers no public way to add a custom
 * picture-in-picture state. This accessor adds one read-only getter; it changes no behaviour and is used only by
 * {@code DisplayEditorScreen}.</p>
 */
public interface GuiGraphicsExtractorAccess {

    /**
     * @return the frame's GUI render state
     */
    GuiRenderState argWeaponry$guiRenderState();
}
