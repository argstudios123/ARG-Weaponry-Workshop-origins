package com.arg_studios.arg_weaponry.client.recoil.preview;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

/**
 * A borderless number field whose idle value is centred in the purple field fill.
 *
 * <p>Vanilla {@code EditBox} parks unbordered text at the top-left. While focused this subclass recentres the 8-pixel
 * line vertically so the caret sits in the middle of the box.</p>
 */
final class RecoilPreviewField extends EditBox {

    private final Font font;

    RecoilPreviewField(Font font, Component narration) {
        super(font, 0, 0, 54, 14, narration);
        this.font = font;
        setBordered(false);
        setTextShadow(false);
        setTextColor(RecoilPreviewTheme.TEXT);
        setTextColorUneditable(RecoilPreviewTheme.TEXT_FAINT);
        setMaxLength(20);
    }

    @Override
    public void setValue(String value) {
        super.setValue(value);
        setHighlightPos(getCursorPosition());
    }

    @Override
    public void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        if (!visible) {
            return;
        }
        RecoilPreviewTheme.fillElement(graphics, getX(), getY(), getWidth(), getHeight(), RecoilPreviewTheme.FIELD);
        int glyphs = RecoilPreviewTheme.text(RecoilPreviewTheme.TEXT);
        setTextColor(glyphs);
        setTextColorUneditable(RecoilPreviewTheme.text(RecoilPreviewTheme.TEXT_FAINT));
        if (isFocused()) {
            int offsetY = Math.max(0, (height - 8) / 2);
            graphics.pose().pushMatrix();
            graphics.pose().translate(0.0F, (float) offsetY);
            super.extractWidgetRenderState(graphics, mouseX, mouseY, partialTick);
            graphics.pose().popMatrix();
            return;
        }
        RecoilPreviewTheme.centered(graphics, font, getValue(), getX(), getY(), getWidth(), getHeight(),
                RecoilPreviewTheme.TEXT);
    }
}
