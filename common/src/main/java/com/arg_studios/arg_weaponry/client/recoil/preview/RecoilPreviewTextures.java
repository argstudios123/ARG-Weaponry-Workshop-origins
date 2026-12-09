package com.arg_studios.arg_weaponry.client.recoil.preview;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/**
 * Previewer-only artwork under {@code assets/arg_weaponry/textures/gui/recoil_previewer/}.
 *
 * <p>Sheets live in the mod namespace, never in a content pack, so a pack cannot replace this chrome. They are
 * stretched as flat fills: no nine-slice frames and no outlined borders.</p>
 */
final class RecoilPreviewTextures {

    static final Identifier PANEL = id("panel");
    static final Identifier BUTTON = id("button");
    static final Identifier BUTTON_HOVER = id("button_hover");
    static final Identifier BUTTON_SELECTED = id("button_selected");
    static final Identifier BUTTON_DISABLED = id("button_disabled");
    static final Identifier SLIDER_TRACK = id("slider_track");
    static final Identifier SLIDER_THUMB = id("slider_thumb");
    static final Identifier LIST_HIGHLIGHT = id("list_highlight");

    private RecoilPreviewTextures() {
    }

    private static Identifier id(String name) {
        return Identifier.fromNamespaceAndPath("arg_weaponry", "textures/gui/recoil_previewer/" + name + ".png");
    }

    static void stretch(GuiGraphicsExtractor graphics, Identifier texture, int x, int y, int width, int height) {
        if (width <= 0 || height <= 0) {
            return;
        }
        graphics.blit(texture, x, y, x + width, y + height, 0.0F, 1.0F, 0.0F, 1.0F);
    }
}
