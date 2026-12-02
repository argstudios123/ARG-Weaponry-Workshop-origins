package com.arg_studios.arg_weaponry.client.hud.editor;

/**
 * The editor's window geometry, following the reference editor's full-height split.
 *
 * <p>The window is two columns: a large simulated-canvas column on the left and one vertically scrolling properties
 * column on the right. The two top tabs and the footer are fixed inside the right column, so the scrolling content can
 * never cover them. Every click uses these same rectangles.</p>
 *
 * <p>The right column carries its own scale factor, so the configuration panel can be made comfortable to read without
 * touching the preview canvas or its zoom. Only the inspector's own geometry is multiplied; the preview rectangles are
 * computed from the space that is left over.</p>
 *
 * @param width      the GUI-scaled screen width
 * @param height     the GUI-scaled screen height
 * @param panelScale the inspector's independent UI scale, {@code 1.0} for the default size
 */
public record WeaponHudEditorLayout(int width, int height, double panelScale) {

    public static final int MARGIN = 4;
    public static final int GAP = 6;
    public static final int HEADER_HEIGHT = 22;
    public static final int TAB_HEIGHT = 18;
    public static final int TAB_GAP = 4;
    public static final int CONTENT_TOP = 28;
    public static final int FOOTER_HEIGHT = 48;
    public static final int MIN_PANEL_WIDTH = 180;
    public static final int MAX_PANEL_WIDTH = 300;

    /** The smallest independent panel scale the editor accepts. */
    public static final double MIN_PANEL_SCALE = 0.8;

    /** The largest independent panel scale the editor accepts. */
    public static final double MAX_PANEL_SCALE = 1.4;

    public WeaponHudEditorLayout {
        width = Math.max(1, width);
        height = Math.max(1, height);
        panelScale = !Double.isFinite(panelScale) ? 1.0
                : Math.max(MIN_PANEL_SCALE, Math.min(MAX_PANEL_SCALE, panelScale));
    }

    /** @param width the GUI-scaled screen width @param height the GUI-scaled screen height */
    public WeaponHudEditorLayout(int width, int height) {
        this(width, height, 1.0);
    }

    /** @param value a default-scale pixel count @return the same distance at the inspector's own scale */
    public int scale(int value) {
        return Math.max(1, (int) Math.round(value * panelScale));
    }

    /** A rectangle in GUI-scaled pixels. */
    public record Rect(int x, int y, int width, int height) {

        public int right() {
            return x + width;
        }

        public int bottom() {
            return y + height;
        }

        public boolean contains(double px, double py) {
            return px >= x && px < right() && py >= y && py < bottom();
        }

        public boolean intersects(Rect other) {
            return x < other.right() && right() > other.x && y < other.bottom() && bottom() > other.y;
        }
    }

    /** @return the width of the properties column. */
    public int inspectorWidth() {
        int proportional = width / 3;
        int preferred = Math.max(MIN_PANEL_WIDTH, Math.min(MAX_PANEL_WIDTH, proportional));
        int scaled = (int) Math.round(preferred * panelScale);
        int capped = Math.min(scaled, (int) Math.round(width * 0.62));
        return Math.max(80, Math.min(capped, Math.max(80, width - 120)));
    }

    /** @return the fixed properties column on the right. */
    public Rect inspector() {
        int panelWidth = inspectorWidth();
        return new Rect(width - panelWidth, 0, panelWidth, height);
    }

    /** @return the large preview column on the left. */
    public Rect previewPanel() {
        Rect inspector = inspector();
        return new Rect(0, 0, Math.max(40, inspector.x() - GAP), height);
    }

    /** @return the canvas viewport below the preview title. */
    public Rect previewViewport() {
        Rect panel = previewPanel();
        return new Rect(MARGIN, 24, Math.max(24, panel.width() - MARGIN * 2),
                Math.max(24, height - 28));
    }

    /** @return the fixed two-tab strip at the top of the properties column. */
    public Rect tabStrip() {
        Rect panel = inspector();
        return new Rect(panel.x() + 6, scale(3), Math.max(40, panel.width() - 12), scale(TAB_HEIGHT));
    }

    /**
     * @param index the tab index, {@code 0..1}
     * @return that tab's clickable rectangle
     */
    public Rect tab(int index) {
        Rect strip = tabStrip();
        int available = strip.width() - TAB_GAP;
        int base = available / 2;
        int tabWidth = index == 0 ? base : available - base;
        int x = index == 0 ? strip.x() : strip.x() + base + TAB_GAP;
        return new Rect(x, strip.y(), tabWidth, strip.height());
    }

    /**
     * @param mouseX the cursor x
     * @param mouseY the cursor y
     * @return the tab index under the cursor, or {@code -1}
     */
    public int tabAt(double mouseX, double mouseY) {
        for (int index = 0; index < 2; index++) {
            if (tab(index).contains(mouseX, mouseY)) {
                return index;
            }
        }
        return -1;
    }

    /** @return the scrolling properties area below the fixed tabs and above the footer. */
    public Rect content() {
        Rect panel = inspector();
        int top = scale(CONTENT_TOP);
        int bottom = panel.bottom() - scale(FOOTER_HEIGHT);
        return new Rect(panel.x() + 6, top, Math.max(20, panel.width() - 12), Math.max(20, bottom - top));
    }

    /** @return the fixed footer holding the status line and the Save / Reset / Cancel row. */
    public Rect footer() {
        Rect panel = inspector();
        return new Rect(panel.x() + 6, panel.bottom() - scale(FOOTER_HEIGHT) + scale(4),
                Math.max(20, panel.width() - 12), scale(FOOTER_HEIGHT - 8));
    }

    /** @return the scrollbar lane at the right edge of the scrolling content. */
    public Rect scrollbar() {
        Rect content = content();
        return new Rect(content.right() - 3, content.y(), 3, content.height());
    }

    /** @return where the fixed zoom controls sit, at the top right of the preview. */
    public Rect zoomControls() {
        Rect panel = previewPanel();
        int width = Math.min(240, Math.max(40, panel.width() - MARGIN * 2));
        return new Rect(Math.max(MARGIN, panel.right() - width - MARGIN), 4, width, 16);
    }
}
