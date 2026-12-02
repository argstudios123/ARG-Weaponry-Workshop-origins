package com.arg_studios.arg_weaponry.client.hud.editor;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** The editor's palette and small drawing helpers. */
final class WeaponHudEditorTheme {

    static final int BACKDROP_TOP = 0x99080510;
    static final int BACKDROP_BOTTOM = 0xBB0B0713;
    static final int PANEL = 0xFF16101F;
    static final int PANEL_ALT = 0xFF1C142A;
    static final int PANEL_DEEP = 0xFF0E0916;
    static final int BORDER = 0xFF352347;
    static final int BORDER_BRIGHT = 0xFF5A3A80;
    static final int ACCENT = 0xFFB66CFF;
    static final int ACCENT_LIGHT = 0xFFE0C4FF;
    static final int ACCENT_DARK = 0xFF7A3FCC;
    static final int ACCENT_DEEP = 0xFF2B1740;
    static final int TEXT = 0xFFF3ECFF;
    static final int TEXT_MUTED = 0xFFA093B8;
    static final int TEXT_FAINT = 0xFF6F6288;
    static final int SUCCESS = 0xFF7CF2B0;
    static final int WARNING = 0xFFFF819B;
    static final int FIELD = 0xFF0D0814;
    static final int FIELD_BORDER = 0xFF3A2752;
    static final int SHADOW = 0x8C000000;

    private WeaponHudEditorTheme() {
    }

    static void backdrop(GuiGraphicsExtractor graphics, int width, int height) {
        // The 128x128 tile is drawn one texture pixel per GUI pixel, so its hairline grid never blurs.
        WeaponHudEditorTextures.tiled(graphics, WeaponHudEditorTextures.BACKGROUND, 0, 0, width, height, 128);
        graphics.fillGradient(0, 0, width, height, BACKDROP_TOP, BACKDROP_BOTTOM);
        // Two soft purple glows keep the surface from reading as a flat rectangle.
        graphics.fillGradient(0, 0, width, 2, 0x334E2A78, 0x004E2A78);
        graphics.fillGradient(0, height - 2, width, height, 0x004E2A78, 0x224E2A78);
    }

    static void panel(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
        WeaponHudEditorTextures.panel(graphics, WeaponHudEditorTextures.PANEL, x, y, width, height);
    }

    static void subPanel(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
        WeaponHudEditorTextures.panel(graphics, WeaponHudEditorTextures.SLOT, x, y, width, height);
    }

    /** The preview viewport: the darker, inset sheet the simulated screen sits on. */
    static void viewport(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
        WeaponHudEditorTextures.panel(graphics, WeaponHudEditorTextures.PREVIEW, x, y, width, height);
    }

    static void field(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
        // One hairline and a flat fill: no inner shadow ring, which read as a second border.
        rounded(graphics, x, y, width, height, FIELD, FIELD_BORDER);
    }

    static void rounded(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int fill, int border) {
        if (width <= 0 || height <= 0) {
            return;
        }
        int corner = Math.min(2, Math.min(width / 2, height / 2));
        graphics.fill(x + corner, y, x + width - corner, y + height, fill);
        if (corner > 0) {
            graphics.fill(x, y + corner, x + corner, y + height - corner, fill);
            graphics.fill(x + width - corner, y + corner, x + width, y + height - corner, fill);
        }
        if (border != 0) {
            graphics.fill(x + corner, y, x + width - corner, y + 1, border);
            graphics.fill(x + corner, y + height - 1, x + width - corner, y + height, border);
            graphics.fill(x, y + corner, x + 1, y + height - corner, border);
            graphics.fill(x + width - 1, y + corner, x + width, y + height - corner, border);
        }
    }

    static void accentBar(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
        WeaponHudEditorTextures.stretch(graphics, WeaponHudEditorTextures.ACCENT, x, y, width, height);
    }

    /** A section header: a short accent bar, the title, and a rule under it. */
    static void header(GuiGraphicsExtractor graphics, Font font, String title, int x, int y, int width) {
        WeaponHudEditorTextures.stretch(graphics, WeaponHudEditorTextures.ACCENT, x, y + 1, 2, 8);
        graphics.text(font, title, x + 5, y + 1, ACCENT_LIGHT, true);
        separator(graphics, x, y + 12, width);
    }

    static void text(GuiGraphicsExtractor graphics, Font font, String value, int x, int y, int color) {
        graphics.text(font, value, x, y, color, false);
    }

    static void shadowText(GuiGraphicsExtractor graphics, Font font, String value, int x, int y, int color) {
        graphics.text(font, value, x, y, color, true);
    }

    static void separator(GuiGraphicsExtractor graphics, int x, int y, int width) {
        graphics.fill(x, y, x + width, y + 1, BORDER);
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

    /**
     * Wraps a message into at most {@code maxLines} lines, so a long error cannot overflow its box.
     *
     * @param font     the font
     * @param value    the message, may be {@code null}
     * @param width    the available width in pixels
     * @param maxLines how many lines to produce at most
     * @return the wrapped lines, empty when there is nothing to show
     */
    static java.util.List<String> wrap(Font font, String value, int width, int maxLines) {
        java.util.List<String> lines = new java.util.ArrayList<>();
        if (value == null || value.isBlank() || width <= 0 || maxLines <= 0) {
            return lines;
        }
        StringBuilder current = new StringBuilder();
        for (String word : value.trim().split("\\s+")) {
            String candidate = current.isEmpty() ? word : current + " " + word;
            if (font.width(candidate) <= width) {
                current.setLength(0);
                current.append(candidate);
                continue;
            }
            if (!current.isEmpty()) {
                lines.add(current.toString());
                current.setLength(0);
                if (lines.size() == maxLines) {
                    lines.set(maxLines - 1, trim(font, lines.get(maxLines - 1) + " " + word, width));
                    return lines;
                }
            }
            if (font.width(word) > width) {
                lines.add(trim(font, word, width));
                if (lines.size() == maxLines) {
                    return lines;
                }
            } else {
                current.append(word);
            }
        }
        if (!current.isEmpty() && lines.size() < maxLines) {
            lines.add(current.toString());
        }
        return lines;
    }
}
