package com.arg_studios.arg_weaponry.client.display.editor;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

/**
 * A borderless number field whose idle text is drawn by the screen, centred in the box.
 *
 * <p>Vanilla {@code EditBox} parks unbordered text at the top-left. While the field is focused this subclass
 * recentres the 8-pixel line vertically so the caret sits in the middle of the box.</p>
 */
final class DisplayEditorField extends EditBox {

    DisplayEditorField(Font font, Component narration) {
        super(font, 0, 0, 8, 8, narration);
        setBordered(false);
        setTextColor(DisplayEditorTheme.TEXT);
        setTextColorUneditable(DisplayEditorTheme.TEXT_FAINT);
        setMaxLength(10);
    }

    void place(int x, int y, int width, int height) {
        setRectangle(Math.max(8, width), Math.max(8, height), x, y);
    }

    @Override
    public void setValue(String value) {
        super.setValue(value);
        setHighlightPos(getCursorPosition());
    }

    @Override
    public void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        if (!isFocused() || !visible) {
            return;
        }
        int offsetY = Math.max(0, (height - 8) / 2);
        graphics.pose().pushMatrix();
        graphics.pose().translate(0.0F, (float) offsetY);
        super.extractWidgetRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.pose().popMatrix();
    }
}
