package com.arg_studios.arg_weaponry.client.display.editor;

import com.arg_studios.arg_weaponry.attachment.client.gui.layout.Rect;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Flat HUD-editor chrome for the display editor: plain fills, a short accent bar on headers, thin dividers.
 */
final class DisplayEditorTheme {

    static final int PANEL = 0xF216101F;
    static final int PANEL_ALT = 0xFF1C142A;
    static final int PANEL_DEEP = 0xFF0E0916;
    static final int PREVIEW = 0xFF0A0810;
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

    private DisplayEditorTheme() {
    }

    static void panel(GuiGraphicsExtractor graphics, Rect rect) {
        graphics.fill(rect.x(), rect.y(), rect.right(), rect.bottom(), PANEL);
        graphics.fill(rect.x(), rect.y(), rect.x() + 2, rect.bottom(), ACCENT_DARK);
    }

    static void preview(GuiGraphicsExtractor graphics, Rect rect) {
        graphics.fill(rect.x(), rect.y(), rect.right(), rect.bottom(), PREVIEW);
    }

    static void fill(GuiGraphicsExtractor graphics, Rect rect, int color) {
        if (rect.width() <= 0 || rect.height() <= 0) {
            return;
        }
        graphics.fill(rect.x(), rect.y(), rect.right(), rect.bottom(), color);
    }

    static void header(GuiGraphicsExtractor graphics, Font font, String title, Rect rect) {
        graphics.fill(rect.x(), rect.y() + 2, rect.x() + 2, rect.y() + 10, ACCENT);
        graphics.text(font, title, rect.x() + 6, rect.y() + 2, ACCENT_LIGHT, false);
        separator(graphics, rect.x(), rect.bottom() - 1, rect.width());
    }

    static void separator(GuiGraphicsExtractor graphics, int x, int y, int width) {
        graphics.fill(x, y, x + width, y + 1, DIVIDER);
    }

    static void centered(GuiGraphicsExtractor graphics, Font font, String value, Rect rect, int color) {
        if (value == null || rect.width() <= 0 || rect.height() <= 0) {
            return;
        }
        int textX = rect.x() + Math.max(0, (rect.width() - font.width(value)) / 2);
        int textY = rect.y() + Math.max(0, (rect.height() - 8) / 2);
        graphics.text(font, value, textX, textY, color, false);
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
