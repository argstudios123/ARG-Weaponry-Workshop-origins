package com.arg_studios.arg_weaponry.client.recoil.preview;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.input.MouseButtonEvent;

import java.util.function.Consumer;

/**
 * Overlay dropdown for the recoil previewer's opacity sliders.
 *
 * <p>It is drawn last, so it sits above the rest of the window, and it never resizes the window rectangle. Clicking
 * outside it is the screen's job; this class only owns the panel, the four sliders and the action buttons.</p>
 */
final class RecoilPreviewSettingsMenu {

    static final int WIDTH = 252;
    static final int PAD = 8;
    static final int ROW = 16;
    static final int GAP = 4;
    static final int LABEL_WIDTH = 108;
    static final int BOX_WIDTH = 36;

    private static final String[] LABELS = {
            "Global opacity",
            "Background opacity",
            "Element opacity",
            "Text opacity"
    };

    enum Layer {
        GLOBAL,
        BACKGROUND,
        ELEMENT,
        TEXT
    }

    private final Font font;
    private final RecoilPreviewField[] boxes;
    private final RecoilPreviewButton saveButton;
    private final RecoilPreviewButton resetButton;
    private final RecoilPreviewButton exportButton;
    private final Consumer<RecoilPreviewSettings.Values> onLive;
    private final Consumer<AbstractWidget> focus;

    private RecoilPreviewSettings.Values values = RecoilPreviewSettings.Values.fallback();
    private boolean open;
    private boolean showExport;
    private boolean syncing;
    private Layer dragging;

    private int x;
    private int y;
    private int width = WIDTH;
    private int height;

    RecoilPreviewSettingsMenu(Font font, RecoilPreviewField[] boxes, RecoilPreviewButton saveButton,
                              RecoilPreviewButton resetButton, RecoilPreviewButton exportButton,
                              Consumer<RecoilPreviewSettings.Values> onLive, Consumer<AbstractWidget> focus) {
        this.font = font;
        this.boxes = boxes;
        this.saveButton = saveButton;
        this.resetButton = resetButton;
        this.exportButton = exportButton;
        this.onLive = onLive;
        this.focus = focus;
        for (int index = 0; index < boxes.length; index++) {
            Layer layer = Layer.values()[index];
            boxes[index].setResponder(text -> onBox(layer, text));
        }
    }

    void setValues(RecoilPreviewSettings.Values values) {
        this.values = values == null ? RecoilPreviewSettings.Values.fallback() : values;
        syncBoxes();
    }

    RecoilPreviewSettings.Values values() {
        return values;
    }

    boolean isOpen() {
        return open;
    }

    void toggle() {
        setOpen(!open);
    }

    void setOpen(boolean open) {
        this.open = open;
        if (!open) {
            dragging = null;
        }
        applyVisibility();
    }

    void setShowExport(boolean showExport) {
        this.showExport = showExport;
        applyVisibility();
    }

    /**
     * Places the panel under the settings button without moving any other widget.
     *
     * @param anchorX      button left
     * @param anchorY      button bottom
     * @param screenWidth  GUI width
     * @param screenHeight GUI height
     */
    void layout(int anchorX, int anchorY, int screenWidth, int screenHeight) {
        width = WIDTH;
        int rows = 4;
        int actions = showExport ? 2 : 1;
        height = PAD + rows * ROW + (rows - 1) * GAP + GAP + actions * ROW + (actions - 1) * GAP + PAD;
        x = Math.max(0, Math.min(anchorX, Math.max(0, screenWidth - width)));
        y = anchorY + 2;
        if (y + height > screenHeight) {
            y = Math.max(0, anchorY - 2 - height);
        }
        y = Math.max(0, Math.min(y, Math.max(0, screenHeight - height)));
        layoutControls();
        applyVisibility();
    }

    boolean contains(double mouseX, double mouseY) {
        return open && mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (!open || event == null || event.button() != 0) {
            return false;
        }
        double mouseX = event.x();
        double mouseY = event.y();
        if (saveButton.mouseClicked(event, doubleClick)) {
            focus(null);
            return true;
        }
        if (resetButton.mouseClicked(event, doubleClick)) {
            focus(null);
            return true;
        }
        if (exportButton.visible && exportButton.mouseClicked(event, doubleClick)) {
            focus(null);
            return true;
        }
        for (RecoilPreviewField box : boxes) {
            if (box.mouseClicked(event, doubleClick)) {
                focus(box);
                return true;
            }
        }
        Layer layer = sliderAt(mouseX, mouseY);
        if (layer != null) {
            dragging = layer;
            focus(null);
            applySlider(layer, mouseX);
            return true;
        }
        if (contains(mouseX, mouseY)) {
            focus(null);
            return true;
        }
        return false;
    }

    boolean mouseDragged(MouseButtonEvent event) {
        if (!open || dragging == null || event == null) {
            return false;
        }
        applySlider(dragging, event.x());
        return true;
    }

    boolean mouseReleased() {
        if (dragging != null) {
            dragging = null;
            return true;
        }
        return false;
    }

    void extract(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        if (!open) {
            return;
        }
        RecoilPreviewTheme.dropdown(graphics, x, y, width, height);
        for (int index = 0; index < Layer.values().length; index++) {
            int rowY = rowY(index);
            RecoilPreviewTheme.leftMiddle(graphics, font, LABELS[index], x + PAD, rowY, LABEL_WIDTH, ROW,
                    RecoilPreviewTheme.TEXT_MUTED);
            drawSlider(graphics, index, Layer.values()[index]);
        }
        for (RecoilPreviewField box : boxes) {
            if (box.visible) {
                box.extractWidgetRenderState(graphics, mouseX, mouseY, partialTick);
            }
        }
        if (saveButton.visible) {
            saveButton.paint(graphics, mouseX, mouseY, partialTick);
        }
        if (resetButton.visible) {
            resetButton.paint(graphics, mouseX, mouseY, partialTick);
        }
        if (exportButton.visible) {
            exportButton.paint(graphics, mouseX, mouseY, partialTick);
        }
    }

    private void drawSlider(GuiGraphicsExtractor graphics, int index, Layer layer) {
        int sliderX = sliderX();
        int sliderY = rowY(index);
        int sliderW = sliderWidth();
        int railH = 3;
        int railY = sliderY + Math.max(0, (ROW - railH) / 2);
        RecoilPreviewTextures.stretch(graphics, RecoilPreviewTextures.SLIDER_TRACK,
                sliderX, railY, sliderW, railH, RecoilPreviewTheme.elementTint());
        double t = (percent(layer) - RecoilPreviewSettings.MIN_PERCENT)
                / (double) (RecoilPreviewSettings.MAX_PERCENT - RecoilPreviewSettings.MIN_PERCENT);
        int thumb = sliderX + (int) (t * Math.max(0, sliderW - 8));
        if (thumb > sliderX) {
            RecoilPreviewTheme.fillElement(graphics, sliderX, railY, thumb + 4 - sliderX, railH,
                    RecoilPreviewTheme.ACCENT);
        }
        RecoilPreviewTextures.stretch(graphics, RecoilPreviewTextures.SLIDER_THUMB,
                thumb, sliderY + Math.max(0, (ROW - 8) / 2), 8, 8, RecoilPreviewTheme.elementTint());
    }

    private void layoutControls() {
        int sliderX = sliderX();
        int sliderW = sliderWidth();
        int boxX = sliderX + sliderW + GAP;
        for (int index = 0; index < boxes.length; index++) {
            boxes[index].setRectangle(BOX_WIDTH, ROW, boxX, rowY(index));
        }
        int actionY = rowY(4);
        int half = Math.max(1, (width - 2 * PAD - GAP) / 2);
        saveButton.setRectangle(half, ROW, x + PAD, actionY);
        resetButton.setRectangle(width - 2 * PAD - half - GAP, ROW, x + PAD + half + GAP, actionY);
        exportButton.setRectangle(width - 2 * PAD, ROW, x + PAD, actionY + ROW + GAP);
    }

    private int rowY(int index) {
        return y + PAD + index * (ROW + GAP);
    }

    private int sliderX() {
        return x + PAD + LABEL_WIDTH + GAP;
    }

    private int sliderWidth() {
        return Math.max(40, width - 2 * PAD - LABEL_WIDTH - BOX_WIDTH - 2 * GAP);
    }

    private Layer sliderAt(double mouseX, double mouseY) {
        int sliderX = sliderX();
        int sliderW = sliderWidth();
        for (int index = 0; index < Layer.values().length; index++) {
            int rowY = rowY(index);
            if (mouseX >= sliderX && mouseX < sliderX + sliderW && mouseY >= rowY && mouseY < rowY + ROW) {
                return Layer.values()[index];
            }
        }
        return null;
    }

    private void applySlider(Layer layer, double mouseX) {
        int sliderX = sliderX();
        int sliderW = sliderWidth();
        double t = (mouseX - sliderX) / (double) Math.max(1, sliderW - 8);
        t = Math.max(0.0, Math.min(1.0, t));
        int percent = RecoilPreviewSettings.clampPercent(RecoilPreviewSettings.MIN_PERCENT
                + (int) Math.round(t * (RecoilPreviewSettings.MAX_PERCENT - RecoilPreviewSettings.MIN_PERCENT)));
        setPercent(layer, percent);
    }

    private void onBox(Layer layer, String text) {
        if (syncing) {
            return;
        }
        String trimmed = text == null ? "" : text.trim();
        if (trimmed.isEmpty()) {
            return;
        }
        try {
            int parsed = Integer.parseInt(trimmed);
            if (parsed < RecoilPreviewSettings.MIN_PERCENT || parsed > RecoilPreviewSettings.MAX_PERCENT) {
                return;
            }
            setPercent(layer, parsed);
        } catch (NumberFormatException ignored) {
            // Partial input while typing is not an error; the last valid value remains active.
        }
    }

    private void setPercent(Layer layer, int percent) {
        int clamped = RecoilPreviewSettings.clampPercent(percent);
        RecoilPreviewSettings.Values next = switch (layer) {
            case GLOBAL -> new RecoilPreviewSettings.Values(clamped, values.backgroundOpacity(),
                    values.elementOpacity(), values.textOpacity());
            case BACKGROUND -> new RecoilPreviewSettings.Values(values.globalOpacity(), clamped,
                    values.elementOpacity(), values.textOpacity());
            case ELEMENT -> new RecoilPreviewSettings.Values(values.globalOpacity(), values.backgroundOpacity(),
                    clamped, values.textOpacity());
            case TEXT -> new RecoilPreviewSettings.Values(values.globalOpacity(), values.backgroundOpacity(),
                    values.elementOpacity(), clamped);
        };
        if (next.equals(values)) {
            syncBoxes();
            return;
        }
        values = next;
        syncBoxes();
        if (onLive != null) {
            onLive.accept(values);
        }
    }

    private void syncBoxes() {
        syncing = true;
        for (Layer layer : Layer.values()) {
            RecoilPreviewField box = boxes[layer.ordinal()];
            String next = Integer.toString(percent(layer));
            if (!next.equals(box.getValue())) {
                box.setValue(next);
            }
        }
        syncing = false;
    }

    private int percent(Layer layer) {
        return switch (layer) {
            case GLOBAL -> values.globalOpacity();
            case BACKGROUND -> values.backgroundOpacity();
            case ELEMENT -> values.elementOpacity();
            case TEXT -> values.textOpacity();
        };
    }

    private void applyVisibility() {
        boolean content = open;
        for (RecoilPreviewField box : boxes) {
            box.visible = content;
            if (!content && box.isFocused()) {
                box.setFocused(false);
            }
        }
        saveButton.visible = content;
        resetButton.visible = content;
        exportButton.visible = content && showExport;
        if (!content) {
            saveButton.setFocused(false);
            resetButton.setFocused(false);
            exportButton.setFocused(false);
        }
    }

    /** @return whether a settings field currently owns keyboard focus. */
    boolean editingText() {
        if (!open) {
            return false;
        }
        for (RecoilPreviewField box : boxes) {
            if (box.isFocused()) {
                return true;
            }
        }
        return false;
    }

    private void focus(AbstractWidget widget) {
        if (focus != null) {
            focus.accept(widget);
        }
    }
}
