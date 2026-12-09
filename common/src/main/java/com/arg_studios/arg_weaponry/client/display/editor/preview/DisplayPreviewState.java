package com.arg_studios.arg_weaponry.client.display.editor.preview;

import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import org.jetbrains.annotations.Nullable;

/**
 * The render state of the display editor's isolated preview scene.
 *
 * @param x0          left edge in GUI pixels
 * @param x1          right edge in GUI pixels
 * @param y0          top edge in GUI pixels
 * @param y1          bottom edge in GUI pixels
 * @param scale       PIP world-to-GUI scale; must stay {@link DisplayPreviewProjection#PIP_SCALE}
 * @param yaw         orbit yaw in degrees
 * @param pitch       orbit pitch in degrees
 * @param zoom        zoom multiplier
 * @param panX        view-plane pan X
 * @param panY        view-plane pan Y
 * @param atX         look-at X in blocks
 * @param atY         look-at Y in blocks
 * @param atZ         look-at Z in blocks
 * @param firstPerson whether this is a locked first-person view
 * @param perspective whether the camera is perspective
 * @param distance    camera-to-target distance in blocks
 * @param gizmoMode    move/rotate gizmo, or {@code null} to hide it
 * @param gizmoHover   hovered or dragged axis, or {@code null}
 * @param gizmoOpacity 0..1 gizmo opacity
 * @param showArm      whether the first-person arm is drawn
 * @param scissorArea  the clipping rectangle, or {@code null}
 */
public record DisplayPreviewState(int x0, int x1, int y0, int y1, float scale,
                                  float yaw, float pitch, float zoom, float panX, float panY,
                                  float atX, float atY, float atZ, boolean firstPerson,
                                  boolean perspective, float distance,
                                  @Nullable DisplayPreviewGizmo.Mode gizmoMode,
                                  @Nullable DisplayPreviewGizmo.Axis gizmoHover,
                                  float gizmoOpacity,
                                  boolean showArm,
                                  @Nullable ScreenRectangle scissorArea) implements PictureInPictureRenderState {

    @Override
    public ScreenRectangle bounds() {
        return PictureInPictureRenderState.getBounds(x0, y0, x1, y1, scissorArea);
    }
}
