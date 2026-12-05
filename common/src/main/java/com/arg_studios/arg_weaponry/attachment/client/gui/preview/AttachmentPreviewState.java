package com.arg_studios.arg_weaponry.attachment.client.gui.preview;

import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * The attachment preview's picture-in-picture state.
 *
 * <p>It carries everything the preview needs and nothing else: the panel rectangle, the parsed model, the uploaded texture and
 * the framing numbers. No player, no held stack, no attachment tree - which is what keeps the preview isolated from the weapon
 * renderer, and why two different candidates can never show each other's model.</p>
 *
 * @param x0       left edge in GUI pixels
 * @param x1       right edge in GUI pixels
 * @param y0       top edge in GUI pixels
 * @param y1       bottom edge in GUI pixels
 * @param model    the attachment's parsed geometry, never {@code null}
 * @param texture  the attachment's uploaded texture
 * @param framing  the scale and orbit the preview uses
 * @param scissorArea the clipping rectangle, or {@code null}
 */
public record AttachmentPreviewState(int x0, int x1, int y0, int y1, WeaponModel model, Identifier texture,
                                     AttachmentPreviewLayout.Framing framing,
                                     @Nullable ScreenRectangle scissorArea) implements PictureInPictureRenderState {

    /**
     * @return the preview's scale, which vanilla uses to size the PIP texture: one GUI pixel per unit at {@code 1}
     */
    @Override
    public float scale() {
        return 1.0F;
    }

    @Override
    public ScreenRectangle bounds() {
        return PictureInPictureRenderState.getBounds(x0, y0, x1, y1, scissorArea);
    }
}
