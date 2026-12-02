package com.arg_studios.arg_weaponry.client.recoil.preview;

/**
 * The pure click-to-gesture rule of the previewer window.
 *
 * <p>The screen asks this after its normal widget dispatch: a click a native control consumed never reaches the window,
 * so DEF, minimize, a slider, a text field or a weapon row can never start a drag or a resize. The rule is kept outside the
 * screen so every position and every control case can be tested without a running client.</p>
 */
public final class RecoilPreviewWindowInteraction {

    /** What a press on the window would start. */
    public enum Gesture {
        NONE,
        DRAG,
        RESIZE
    }

    /**
     * One resolved press.
     *
     * @param gesture the gesture to start
     * @param edge    the grabbed resize zone, {@link RecoilPreviewWindowLayout.ResizeEdge#NONE} unless resizing
     */
    public record Start(Gesture gesture, RecoilPreviewWindowLayout.ResizeEdge edge) {

        public Start {
            edge = edge == null ? RecoilPreviewWindowLayout.ResizeEdge.NONE : edge;
        }

        /** @return whether a drag or resize is starting. */
        public boolean active() {
            return gesture != Gesture.NONE;
        }

        private static Start none() {
            return new Start(Gesture.NONE, RecoilPreviewWindowLayout.ResizeEdge.NONE);
        }
    }

    private RecoilPreviewWindowInteraction() {
    }

    /**
     * Resolves a left-button press that no widget consumed.
     *
     * @param window       the window rectangle, may be {@code null}
     * @param mouseX       cursor x
     * @param mouseY       cursor y
     * @param widgetHit    whether a native control consumed the click
     * @param minimized    whether the window is collapsed to its title bar
     * @param panelVisible whether the panel is visible at all
     * @return the gesture to start
     */
    public static Start start(RecoilPreviewWindowLayout.Bounds window, double mouseX, double mouseY,
                              boolean widgetHit, boolean minimized, boolean panelVisible) {
        if (window == null || widgetHit || !panelVisible) {
            return Start.none();
        }
        if (!minimized) {
            RecoilPreviewWindowLayout.ResizeEdge edge =
                    RecoilPreviewWindowLayout.resizeEdgeAt(window, mouseX, mouseY);
            if (edge.active()) {
                return new Start(Gesture.RESIZE, edge);
            }
        }
        if (RecoilPreviewWindowLayout.isInTitleBar(window, mouseX, mouseY)) {
            return new Start(Gesture.DRAG, RecoilPreviewWindowLayout.ResizeEdge.NONE);
        }
        return Start.none();
    }
}
