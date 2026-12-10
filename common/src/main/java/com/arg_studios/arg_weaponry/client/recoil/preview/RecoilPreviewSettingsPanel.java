package com.arg_studios.arg_weaponry.client.recoil.preview;

/**
 * Geometry, hit testing and value mapping for the previewer's settings dropdown.
 *
 * <p>The dropdown is drawn on top of the whole window, so it has to claim mouse input before the weapon list, the
 * toggles and the recoil sliders underneath it. This class holds that rule - which rectangle the panel occupies, which
 * slider a point belongs to, what percent a cursor position means and whether an open panel owns a press - with no
 * Minecraft types, so every rectangle and every drag step is asserted headlessly by
 * {@code RecoilPreviewSettingsPanelTest}.</p>
 */
public final class RecoilPreviewSettingsPanel {

    /** Panel width in GUI pixels. */
    public static final int WIDTH = 252;

    /** Padding between the panel edge and its controls. */
    public static final int PAD = 8;

    /** Height of one slider row and of one action button. */
    public static final int ROW = 16;

    /** Vertical gap between rows. */
    public static final int GAP = 4;

    /** Width of the label column. */
    public static final int LABEL_WIDTH = 108;

    /** Width of the number box that mirrors a slider. */
    public static final int BOX_WIDTH = 36;

    /** Width of the draggable part of the slider handle. */
    private static final int THUMB_WIDTH = 8;

    /** The four opacity layers, in the order the dropdown lists them. */
    public enum Layer {
        GLOBAL("Global opacity"),
        BACKGROUND("Background opacity"),
        ELEMENT("Element opacity"),
        TEXT("Text opacity");

        private final String label;

        Layer(String label) {
            this.label = label;
        }

        /** @return the row caption shown on the left of the slider. */
        public String label() {
            return label;
        }

        /**
         * @param values an opacity snapshot
         * @return this layer's percent inside that snapshot
         */
        public int percent(RecoilPreviewSettings.Values values) {
            RecoilPreviewSettings.Values snapshot =
                    values == null ? RecoilPreviewSettings.Values.fallback() : values;
            return switch (this) {
                case GLOBAL -> snapshot.globalOpacity();
                case BACKGROUND -> snapshot.backgroundOpacity();
                case ELEMENT -> snapshot.elementOpacity();
                case TEXT -> snapshot.textOpacity();
            };
        }

        /**
         * @param values  the snapshot to copy
         * @param percent the new percent for this layer, clamped to {@code 1}-{@code 100}
         * @return a copy with only this layer changed
         */
        public RecoilPreviewSettings.Values withPercent(RecoilPreviewSettings.Values values, int percent) {
            RecoilPreviewSettings.Values snapshot =
                    values == null ? RecoilPreviewSettings.Values.fallback() : values;
            int clamped = RecoilPreviewSettings.clampPercent(percent);
            return switch (this) {
                case GLOBAL -> new RecoilPreviewSettings.Values(clamped, snapshot.backgroundOpacity(),
                        snapshot.elementOpacity(), snapshot.textOpacity());
                case BACKGROUND -> new RecoilPreviewSettings.Values(snapshot.globalOpacity(), clamped,
                        snapshot.elementOpacity(), snapshot.textOpacity());
                case ELEMENT -> new RecoilPreviewSettings.Values(snapshot.globalOpacity(), snapshot.backgroundOpacity(),
                        clamped, snapshot.textOpacity());
                case TEXT -> new RecoilPreviewSettings.Values(snapshot.globalOpacity(), snapshot.backgroundOpacity(),
                        snapshot.elementOpacity(), clamped);
            };
        }
    }

    /** One rectangle in GUI space. */
    public record Bounds(int x, int y, int width, int height) {

        public Bounds {
            width = Math.max(0, width);
            height = Math.max(0, height);
        }

        public int right() {
            return x + width;
        }

        public int bottom() {
            return y + height;
        }

        /**
         * @param mouseX cursor x
         * @param mouseY cursor y
         * @return whether the point is inside this rectangle
         */
        public boolean contains(double mouseX, double mouseY) {
            return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
        }
    }

    private RecoilPreviewSettingsPanel() {
    }

    /**
     * Places the dropdown below {@code anchorBottom}, right-aligned with the anchor so it never leaves the screen.
     *
     * @param anchorRight  right edge of the settings button
     * @param anchorBottom bottom edge of the settings button
     * @param anchorTop    top edge of the settings button, used when there is no room below
     * @param screenWidth  GUI width
     * @param screenHeight GUI height
     * @param showExport   whether the dev-only export button is present
     * @return the panel rectangle
     */
    public static Bounds layout(int anchorRight, int anchorBottom, int anchorTop,
                                int screenWidth, int screenHeight, boolean showExport) {
        int rows = 1 + Layer.values().length;
        int actions = showExport ? 2 : 1;
        int height = PAD + rows * ROW + (rows - 1) * GAP + GAP + actions * ROW + (actions - 1) * GAP + PAD;
        int x = anchorRight - WIDTH;
        x = Math.max(0, Math.min(x, Math.max(0, screenWidth - WIDTH)));
        int y = anchorBottom + 2;
        if (y + height > screenHeight) {
            y = anchorTop - 2 - height;
        }
        y = Math.max(0, Math.min(y, Math.max(0, screenHeight - height)));
        return new Bounds(x, y, WIDTH, height);
    }

    /**
     * @param index row index, {@code 0} to {@code 3} for the sliders
     * @param panel the panel rectangle
     * @return the full row rectangle
     */
    public static Bounds row(int index, Bounds panel) {
        if (panel == null) {
            return new Bounds(0, 0, 0, 0);
        }
        return new Bounds(panel.x() + PAD, panel.y() + PAD + index * (ROW + GAP), panel.width() - 2 * PAD, ROW);
    }

    /**
     * @param index row index
     * @param panel the panel rectangle
     * @return the caption rectangle of that row
     */
    public static Bounds label(int index, Bounds panel) {
        Bounds row = row(index, panel);
        return new Bounds(row.x(), row.y(), Math.min(LABEL_WIDTH, row.width()), row.height());
    }

    /**
     * @param index row index
     * @param panel the panel rectangle
     * @return the draggable slider rectangle of that row
     */
    public static Bounds slider(int index, Bounds panel) {
        Bounds row = row(index, panel);
        int sliderX = row.x() + LABEL_WIDTH + GAP;
        int sliderWidth = Math.max(40, panel == null ? 0
                : panel.width() - 2 * PAD - LABEL_WIDTH - BOX_WIDTH - 2 * GAP);
        return new Bounds(sliderX, row.y(), sliderWidth, row.height());
    }

    /**
     * @param index row index
     * @param panel the panel rectangle
     * @return the number box rectangle that mirrors that slider
     */
    public static Bounds box(int index, Bounds panel) {
        Bounds slider = slider(index, panel);
        return new Bounds(slider.right() + GAP, slider.y(), BOX_WIDTH, slider.height());
    }

    /**
     * @param slot  {@code 0} save, {@code 1} reset, {@code 2} the dev-only shipped-defaults export
     * @param panel the panel rectangle
     * @return the action button rectangle
     */
    public static Bounds action(int slot, Bounds panel) {
        if (panel == null) {
            return new Bounds(0, 0, 0, 0);
        }
        Bounds actionRow = row(Layer.values().length, panel);
        int inner = Math.max(1, panel.width() - 2 * PAD);
        int half = Math.max(1, (inner - GAP) / 2);
        return switch (slot) {
            case 0 -> new Bounds(actionRow.x(), actionRow.y(), half, ROW);
            case 1 -> new Bounds(actionRow.x() + half + GAP, actionRow.y(), inner - half - GAP, ROW);
            default -> new Bounds(actionRow.x(), actionRow.y() + ROW + GAP, inner, ROW);
        };
    }

    /**
     * @param panel  the panel rectangle
     * @param mouseX cursor x
     * @param mouseY cursor y
     * @return the layer whose slider row holds the cursor, or {@code null}
     */
    public static Layer sliderAt(Bounds panel, double mouseX, double mouseY) {
        if (panel == null) {
            return null;
        }
        for (Layer layer : Layer.values()) {
            if (slider(layer.ordinal(), panel).contains(mouseX, mouseY)) {
                return layer;
            }
        }
        return null;
    }

    /**
     * Converts a cursor x on a slider rail into the percent the slider would show.
     *
     * @param panel  the panel rectangle
     * @param mouseX cursor x
     * @return the clamped percent, {@code 1}-{@code 100}
     */
    public static int percentAt(Bounds panel, double mouseX) {
        Bounds rail = slider(0, panel);
        double t = (mouseX - rail.x()) / (double) Math.max(1, rail.width() - THUMB_WIDTH);
        t = Math.max(0.0, Math.min(1.0, t));
        return RecoilPreviewSettings.clampPercent(RecoilPreviewSettings.MIN_PERCENT
                + (int) Math.round(t * (RecoilPreviewSettings.MAX_PERCENT - RecoilPreviewSettings.MIN_PERCENT)));
    }

    /**
     * Whether an open dropdown owns a press, so no widget underneath it may receive that press.
     *
     * @param panel  the panel rectangle
     * @param open   whether the dropdown is open
     * @param mouseX cursor x
     * @param mouseY cursor y
     * @return {@code true} when the panel covers the cursor and must consume the press
     */
    public static boolean ownsPress(Bounds panel, boolean open, double mouseX, double mouseY) {
        return open && panel != null && panel.contains(mouseX, mouseY);
    }

    /**
     * Whether an open dropdown has to close for this press. A press on the settings button itself counts as outside,
     * so the button closes the panel instead of reopening it.
     *
     * @param panel  the panel rectangle
     * @param open   whether the dropdown is open
     * @param mouseX cursor x
     * @param mouseY cursor y
     * @return {@code true} when the press lands outside the panel
     */
    public static boolean closesOn(Bounds panel, boolean open, double mouseX, double mouseY) {
        return open && (panel == null || !panel.contains(mouseX, mouseY));
    }
}
