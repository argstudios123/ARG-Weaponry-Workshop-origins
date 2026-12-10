package com.arg_studios.arg_weaponry.client.recoil.preview;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.function.BooleanSupplier;

/**
 * A flat purple-theme button used only by the recoil previewer.
 *
 * <p>Selected segmented toggles use the filled purple sheet; idle controls use the dark sheet. Labels are centred.</p>
 */
final class RecoilPreviewButton extends Button {

    private BooleanSupplier selected = () -> false;
    private Identifier icon;
    private Identifier iconHover;

    RecoilPreviewButton(int x, int y, int width, int height, Component message, OnPress onPress) {
        super(x, y, width, height, message, onPress, DEFAULT_NARRATION);
    }

    RecoilPreviewButton selected(BooleanSupplier selected) {
        this.selected = selected == null ? () -> false : selected;
        return this;
    }

    RecoilPreviewButton icon(Identifier idle, Identifier hover) {
        this.icon = idle;
        this.iconHover = hover == null ? idle : hover;
        return this;
    }

    void paint(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        extractContents(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        boolean chosen = selected.getAsBoolean();
        boolean hover = isHoveredOrFocused() && active;
        Identifier texture;
        int text;
        if (!active) {
            texture = RecoilPreviewTextures.BUTTON_DISABLED;
            text = RecoilPreviewTheme.TEXT_FAINT;
        } else if (chosen) {
            texture = RecoilPreviewTextures.BUTTON_SELECTED;
            text = 0xFFFFFFFF;
        } else if (hover) {
            texture = RecoilPreviewTextures.BUTTON_HOVER;
            text = RecoilPreviewTheme.TEXT;
        } else {
            texture = RecoilPreviewTextures.BUTTON;
            text = RecoilPreviewTheme.TEXT;
        }
        RecoilPreviewTextures.stretch(graphics, texture, getX(), getY(), getWidth(), getHeight(),
                RecoilPreviewTheme.elementTint());
        if (icon != null) {
            Identifier glyph = hover && iconHover != null ? iconHover : icon;
            int size = Math.max(8, Math.min(getWidth(), getHeight()) - 4);
            int ix = getX() + Math.max(0, (getWidth() - size) / 2);
            int iy = getY() + Math.max(0, (getHeight() - size) / 2);
            RecoilPreviewTextures.stretch(graphics, glyph, ix, iy, size, size, RecoilPreviewTheme.elementTint());
            return;
        }
        Font font = Minecraft.getInstance().font;
        RecoilPreviewTheme.centered(graphics, font,
                RecoilPreviewTheme.trim(font, getMessage().getString(), Math.max(1, getWidth() - 6)),
                getX(), getY(), getWidth(), getHeight(), text);
    }
}
