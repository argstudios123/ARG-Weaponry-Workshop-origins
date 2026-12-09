package com.arg_studios.arg_weaponry.client.recoil.preview;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/**
 * Previewer-only artwork under {@code assets/arg_weaponry/textures/gui/recoil_previewer/}.
 *
 * <p>Sheets live in the mod namespace, never in a content pack, so a pack cannot replace this chrome. They are
 * stretched as flat fills: no nine-slice frames and no outlined borders.</p>
 */
final class RecoilPreviewTextures {

    static final Identifier PANEL = id("panel");
    static final Identifier DROPDOWN = id("dropdown");
    static final Identifier BUTTON = id("button");
    static final Identifier BUTTON_HOVER = id("button_hover");
    static final Identifier BUTTON_SELECTED = id("button_selected");
    static final Identifier BUTTON_DISABLED = id("button_disabled");
    static final Identifier SLIDER_TRACK = id("slider_track");
    static final Identifier SLIDER_THUMB = id("slider_thumb");
    static final Identifier LIST_HIGHLIGHT = id("list_highlight");
    static final Identifier SETTINGS = id("settings");
    static final Identifier SETTINGS_HOVER = id("settings_hover");

    private RecoilPreviewTextures() {
    }

    private static Identifier id(String name) {
        return Identifier.fromNamespaceAndPath("arg_weaponry", "textures/gui/recoil_previewer/" + name + ".png");
    }

    static void stretch(GuiGraphicsExtractor graphics, Identifier texture, int x, int y, int width, int height) {
        stretch(graphics, texture, x, y, width, height, 0xFFFFFFFF);
    }

    static void stretch(GuiGraphicsExtractor graphics, Identifier texture, int x, int y, int width, int height,
                        int color) {
        if (width <= 0 || height <= 0) {
            return;
        }
        graphics.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, 0.0F, 0.0F, width, height, 1, 1, 1, 1, color);
    }
}
