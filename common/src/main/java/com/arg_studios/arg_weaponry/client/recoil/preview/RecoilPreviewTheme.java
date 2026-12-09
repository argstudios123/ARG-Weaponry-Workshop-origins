package com.arg_studios.arg_weaponry.client.recoil.preview;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Flat purple chrome for the sustained-recoil previewer.
 *
 * <p>The palette matches the Display Editor / Ammo HUD Editor. Those theme classes stay untouched; this copy is
 * previewer-only so a restyle here cannot leak into another screen.</p>
 */
final class RecoilPreviewTheme {

    static final int PANEL = 0xF216101F;
    static final int PANEL_ALT = 0xFF1C142A;
    static final int PANEL_DEEP = 0xFF0E0916;
    static final int ACCENT = 0xFFB66CFF;
    static final int ACCENT_LIGHT = 0xFFE0C4FF;
    static final int ACCENT_DARK = 0xFF7A3FCC;
    static final int TEXT = 0xFFF3ECFF;
    static final int TEXT_MUTED = 0xFFA093B8;
    static final int TEXT_FAINT = 0xFF6F6288;
    static final int SUCCESS = 0xFF7CF2B0;
    static final int WARNING = 0xFFFF819B;
    static final int FIELD = 0xFF0D0814;
    static final int BUTTON = 0xFF1C142A;
    static final int BUTTON_HOVER = 0xFF2A1B3C;
    static final int BUTTON_SELECTED = 0xFF7A3FCC;
    static final int DIVIDER = 0xFF352347;
    static final int SCROLL_LANE = 0x4D2B1C3E;

    private static float backgroundOpacity = 1.0F;
    private static float elementOpacity = 1.0F;
    private static float textOpacity = 1.0F;

    private RecoilPreviewTheme() {
    }

    /**
     * Sets the three layer opacities for this frame. Each value is already {@code global × layer}, clamped to at least
     * one percent by {@link RecoilPreviewSettings.Values}.
     */
    static void setOpacities(float background, float element, float text) {
        backgroundOpacity = clamp01(background);
        elementOpacity = clamp01(element);
        textOpacity = clamp01(text);
    }

    static int background(int color) {
        return fade(color, backgroundOpacity);
    }

    static int element(int color) {
        return fade(color, elementOpacity);
    }

    static int text(int color) {
        return fade(color, textOpacity);
    }

    static int backgroundTint() {
        return fade(0xFFFFFFFF, backgroundOpacity);
    }

    static int elementTint() {
        return fade(0xFFFFFFFF, elementOpacity);
    }

    static int fade(int color, float opacity) {
        float safe = clamp01(opacity);
        int alpha = Math.round(((color >>> 24) & 0xFF) * safe);
        alpha = Math.max(0, Math.min(255, alpha));
        return (alpha << 24) | (color & 0x00FFFFFF);
    }

    private static float clamp01(float value) {
        if (!Float.isFinite(value)) {
            return 1.0F;
        }
        return Math.max(0.0F, Math.min(1.0F, value));
    }

    static void panel(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
        RecoilPreviewTextures.stretch(graphics, RecoilPreviewTextures.PANEL, x, y, width, height, backgroundTint());
        if (height > 0 && width > 0) {
            graphics.fill(x, y, x + 2, y + height, background(ACCENT_DARK));
        }
    }

    static void dropdown(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
        RecoilPreviewTextures.stretch(graphics, RecoilPreviewTextures.DROPDOWN, x, y, width, height, backgroundTint());
        if (height > 0 && width > 0) {
            graphics.fill(x, y, x + 2, y + height, element(ACCENT_DARK));
        }
    }

    static void fill(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int color) {
        if (width <= 0 || height <= 0) {
            return;
        }
        graphics.fill(x, y, x + width, y + height, color);
    }

    static void fillBackground(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int color) {
        fill(graphics, x, y, width, height, background(color));
    }

    static void fillElement(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int color) {
        fill(graphics, x, y, width, height, element(color));
    }

    static void header(GuiGraphicsExtractor graphics, Font font, String title, int x, int y, int width) {
        graphics.fill(x, y + 2, x + 2, y + 10, element(ACCENT));
        graphics.text(font, title, x + 6, y + 2, text(ACCENT_LIGHT), false);
        separator(graphics, x, y + 11, width);
    }

    static void separator(GuiGraphicsExtractor graphics, int x, int y, int width) {
        if (width <= 0) {
            return;
        }
        graphics.fill(x, y, x + width, y + 1, background(DIVIDER));
    }

    static void centered(GuiGraphicsExtractor graphics, Font font, String value, int x, int y, int width, int height,
                         int color) {
        if (value == null || width <= 0 || height <= 0) {
            return;
        }
        int textX = x + Math.max(0, (width - font.width(value)) / 2);
        int textY = y + Math.max(0, (height - 8) / 2);
        graphics.text(font, value, textX, textY, text(color), false);
    }

    static void leftMiddle(GuiGraphicsExtractor graphics, Font font, String value, int x, int y, int width, int height,
                           int color) {
        if (value == null || width <= 0 || height <= 0) {
            return;
        }
        int textY = y + Math.max(0, (height - 8) / 2);
        graphics.text(font, trim(font, value, width), x, textY, text(color), false);
    }

    static String trim(Font font, String value, int width) {
        if (value == null) {
            return "";
        }
        if (font.width(value) <= width) {
            return value;
        }
        String ellipsis = "...";
        int available = Math.max(0, width - font.width(ellipsis));
        return font.plainSubstrByWidth(value, available) + ellipsis;
    }
}
