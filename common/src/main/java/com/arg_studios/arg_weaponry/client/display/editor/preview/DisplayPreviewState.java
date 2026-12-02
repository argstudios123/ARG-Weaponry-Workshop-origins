package com.arg_studios.arg_weaponry.client.display.editor.preview;

import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import org.jetbrains.annotations.Nullable;

/**
 * The render state of the display editor's isolated preview scene.
 *
 * <p>It describes the screen rectangle, the scene scale and the interactive preview camera. The scene itself (reference models
 * plus the live weapon) is drawn by {@link DisplayPreviewRenderer} during the picture-in-picture pass, so the preview never
 * touches the world, the camera or the player.</p>
 *
 * @param x0           left edge in GUI pixels
 * @param x1           right edge in GUI pixels
 * @param y0           top edge in GUI pixels
 * @param y1           bottom edge in GUI pixels
 * @param scale        pixels per block for the scene
 * @param yaw          preview scene orbit yaw in degrees
 * @param pitch        preview scene orbit pitch in degrees
 * @param zoom         preview scene zoom multiplier
 * @param panX         preview scene horizontal pan
 * @param panY         preview scene vertical pan
 * @param scissorArea  the clipping rectangle, or {@code null}
 */
public record DisplayPreviewState(int x0, int x1, int y0, int y1, float scale,
                                  float yaw, float pitch, float zoom, float panX, float panY,
                                  @Nullable ScreenRectangle scissorArea) implements PictureInPictureRenderState {

    @Override
    public ScreenRectangle bounds() {
        return PictureInPictureRenderState.getBounds(x0, y0, x1, y1, scissorArea);
    }
}
