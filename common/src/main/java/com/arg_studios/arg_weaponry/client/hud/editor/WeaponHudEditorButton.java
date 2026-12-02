package com.arg_studios.arg_weaponry.client.hud.editor;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * One editor button or list row.
 *
 * <p>Real {@link AbstractWidget} subclasses are used for every clickable control, so input dispatch is the game's own:
 * a visible control cannot become unclickable because a custom render pass and a custom hit-test computed different
 * rectangles. The screen only moves these widgets; it never duplicates their hitboxes.</p>
 */
final class WeaponHudEditorButton extends AbstractWidget {

    enum Style {
        PRIMARY, SECONDARY, GHOST, DANGER, ROW, SWATCH
    }

    private final Font font;
    private final Supplier<String> label;
    private final Runnable action;
    private final Style style;
    private final boolean alignLeft;
    private final BooleanSupplier selected;
    private final BooleanSupplier enabledTest;
    private final Supplier<Integer> swatch;
    private long pressedUntil;

    /** Glyph scale for panel controls; the preview toolbar and dialogs stay at 1. */
    private float textScale = 1.0F;

    WeaponHudEditorButton(Font font, int x, int y, int width, int height, Supplier<String> label, Runnable action,
                          Style style, boolean alignLeft, BooleanSupplier selected, BooleanSupplier enabledTest) {
        this(font, x, y, width, height, label, action, style, alignLeft, selected, enabledTest, null);
    }

    /** @param value the inspector's UI scale, so button labels grow with the panel */
    void setTextScale(float value) {
        textScale = Math.max(0.5F, Math.min(2.0F, value));
    }

    /**
     * @param swatch the colour a {@link Style#SWATCH} button paints, or {@code null}
     */
    WeaponHudEditorButton(Font font, int x, int y, int width, int height, Supplier<String> label, Runnable action,
                          Style style, boolean alignLeft, BooleanSupplier selected, BooleanSupplier enabledTest,
                          Supplier<Integer> swatch) {
        super(x, y, width, height, Component.literal(label == null ? "" : label.get()));
        this.font = font;
        this.label = label == null ? () -> "" : label;
        this.action = action == null ? () -> { } : action;
        this.style = style;
        this.alignLeft = alignLeft;
        this.selected = selected == null ? () -> false : selected;
        this.enabledTest = enabledTest == null ? () -> true : enabledTest;
        this.swatch = swatch;
    }

    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        active = enabledTest.getAsBoolean();
        boolean chosen = selected.getAsBoolean();
        boolean hover = isHovered() && active;
        boolean pressed = Util.getMillis() < pressedUntil;
        if (style == Style.SWATCH) {
            renderSwatch(graphics, hover, pressed);
            return;
        }
        int fill;
        int border;
        int textColor;
        switch (style) {
            case PRIMARY -> {
                fill = hover ? 0xFFA45CF2 : WeaponHudEditorTheme.ACCENT_DARK;
                border = hover ? WeaponHudEditorTheme.ACCENT_LIGHT : WeaponHudEditorTheme.ACCENT;
                textColor = 0xFFFFFFFF;
            }
            case DANGER -> {
                fill = hover ? 0xFF6D2538 : 0xFF3B1722;
                border = hover ? WeaponHudEditorTheme.WARNING : 0xFF6D3040;
                textColor = WeaponHudEditorTheme.WARNING;
            }
            case GHOST -> {
                fill = hover ? 0xFF24172F : 0x00000000;
                border = hover ? WeaponHudEditorTheme.BORDER_BRIGHT : WeaponHudEditorTheme.BORDER;
                textColor = hover ? WeaponHudEditorTheme.TEXT : WeaponHudEditorTheme.TEXT_MUTED;
            }
            case ROW -> {
                fill = chosen ? 0xFF2C1B42 : hover ? 0xFF241831 : WeaponHudEditorTheme.PANEL_ALT;
                border = chosen ? WeaponHudEditorTheme.ACCENT_DARK : hover
                        ? WeaponHudEditorTheme.BORDER_BRIGHT : WeaponHudEditorTheme.BORDER;
                textColor = chosen ? WeaponHudEditorTheme.ACCENT_LIGHT : WeaponHudEditorTheme.TEXT;
            }
            default -> {
                if (chosen) {
                    fill = WeaponHudEditorTheme.ACCENT_DEEP;
                    border = WeaponHudEditorTheme.ACCENT;
                    textColor = WeaponHudEditorTheme.ACCENT_LIGHT;
                } else {
                    fill = hover ? 0xFF2A1B3C : WeaponHudEditorTheme.PANEL_ALT;
                    border = hover ? WeaponHudEditorTheme.BORDER_BRIGHT : WeaponHudEditorTheme.BORDER;
                    textColor = WeaponHudEditorTheme.TEXT;
                }
            }
        }
        if (!active) {
            fill = 0xFF140F1C;
            border = 0xFF2A2036;
            textColor = WeaponHudEditorTheme.TEXT_FAINT;
        } else if (Util.getMillis() < pressedUntil) {
            fill = style == Style.PRIMARY ? 0xFF6F35B8 : 0xFF1B1224;
            border = WeaponHudEditorTheme.ACCENT_LIGHT;
            textColor = 0xFFFFFFFF;
        }
        Identifier texture = texture(hover);
        if (texture != null && !pressed) {
            WeaponHudEditorTextures.panel(graphics, texture, getX(), getY(), width, height);
        } else if (style != Style.ROW || fill != 0) {
            WeaponHudEditorTheme.rounded(graphics, getX(), getY(), width, height, fill, border);
        }
        if (style == Style.ROW && chosen) {
            graphics.fill(getX(), getY() + 3, getX() + 2, getBottom() - 3, WeaponHudEditorTheme.ACCENT);
        }
        float scale = textScale;
        int padding = Math.max(4, Math.round(6.0F * scale));
        String value = WeaponHudEditorTheme.trim(font, label.get(),
                Math.max(1, Math.round((width - ((alignLeft || style == Style.ROW) ? padding * 2 : padding + 4))
                        / scale)));
        int textY = getY() + Math.round((height - 8.0F * scale) / 2.0F) + 1;
        boolean left = alignLeft || style == Style.ROW;
        int textX = left ? getX() + padding
                : getX() + Math.round((width - font.width(value) * scale) / 2.0F);
        if (Math.abs(scale - 1.0F) < 1.0E-4F) {
            if (left) {
                graphics.text(font, value, textX, textY, textColor, false);
            } else {
                graphics.centeredText(font, value, getX() + width / 2, textY, textColor);
            }
            return;
        }
        graphics.pose().pushMatrix();
        graphics.pose().translate((float) textX, (float) textY);
        graphics.pose().scale(scale, scale);
        graphics.text(font, value, 0, 0, textColor, false);
        graphics.pose().popMatrix();
    }

    /** @return the nine-slice artwork for this button's state, or {@code null} to draw a flat fill */
    private Identifier texture(boolean hover) {
        if (!active) {
            return style == Style.ROW ? WeaponHudEditorTextures.SLOT : WeaponHudEditorTextures.BUTTON_DISABLED;
        }
        return switch (style) {
            case ROW -> selected.getAsBoolean() ? WeaponHudEditorTextures.SLOT_SELECTED
                    : hover ? WeaponHudEditorTextures.SLOT : null;
            // A chosen control keeps its flat purple fill so selection stays visible, not just hover.
            case SECONDARY, GHOST -> selected.getAsBoolean() ? null
                    : hover ? WeaponHudEditorTextures.BUTTON_HOVER : WeaponHudEditorTextures.BUTTON;
            default -> null;
        };
    }

    /** A colour swatch: the current colour inside a framed field, so the picker is obvious without a label. */
    private void renderSwatch(GuiGraphicsExtractor graphics, boolean hover, boolean pressed) {
        int colour = swatch == null ? 0xFF000000 : swatch.get();
        WeaponHudEditorTheme.rounded(graphics, getX(), getY(), width, height, WeaponHudEditorTheme.FIELD,
                hover || pressed ? WeaponHudEditorTheme.ACCENT : WeaponHudEditorTheme.FIELD_BORDER);
        graphics.fill(getX() + 1, getY() + 1, getX() + width - 1, getY() + height - 1, colour);
    }

    @Override
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        if (active) {
            pressedUntil = Util.getMillis() + 140L;
            action.run();
        }
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
