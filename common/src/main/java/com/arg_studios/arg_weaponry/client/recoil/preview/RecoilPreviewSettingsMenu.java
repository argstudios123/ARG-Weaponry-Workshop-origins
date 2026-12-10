package com.arg_studios.arg_weaponry.client.recoil.preview;

import com.arg_studios.arg_weaponry.client.recoil.preview.RecoilPreviewSettingsPanel.Bounds;
import com.arg_studios.arg_weaponry.client.recoil.preview.RecoilPreviewSettingsPanel.Layer;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.input.MouseButtonEvent;

import java.util.function.Consumer;

/**
 * Overlay dropdown for the recoil previewer's opacity sliders.
 *
 * <p>The dropdown is drawn last, so it sits above every widget it covers, and while it is open it claims the mouse
 * before the rest of the window: the screen offers {@code mouseClicked}, {@code mouseDragged}, {@code mouseReleased}
 * and {@code mouseScrolled} to this class first, so a click on the panel can never reach the weapon list, the mode
 * toggles or the recoil sliders underneath it. Its geometry, hit testing and slider-to-percent rule live in the pure
 * {@link RecoilPreviewSettingsPanel}. Clicking outside it is the screen's job; this class only owns the panel, the four
 * sliders and the action buttons.</p>
 */
final class RecoilPreviewSettingsMenu {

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
    private Bounds panel;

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

    /** @return whether the dropdown is open and has been given a rectangle. */
    boolean isOpen() {
        return open && panel != null;
    }

    /** @return the panel rectangle, {@code null} until the dropdown has been laid out. */
    Bounds bounds() {
        return panel;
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
        layoutControls();
        applyVisibility();
    }

    /**
     * Places the panel under the settings button, right-aligned with the button so it stays inside the screen, without
     * moving any other widget.
     *
     * @param anchorRight  right edge of the settings button
     * @param anchorBottom bottom edge of the settings button
     * @param anchorTop    top edge of the settings button, used when there is no room below
     * @param screenWidth  GUI width
     * @param screenHeight GUI height
     */
    void layout(int anchorRight, int anchorBottom, int anchorTop, int screenWidth, int screenHeight) {
        panel = RecoilPreviewSettingsPanel.layout(anchorRight, anchorBottom, anchorTop, screenWidth, screenHeight,
                showExport);
        layoutControls();
        applyVisibility();
    }

    // --- input: the open dropdown is served before anything underneath it ---

    /**
     * Handles a press that landed on the open panel.
     *
     * @param event       the press
     * @param doubleClick vanilla double-click flag, forwarded to the action buttons
     * @return {@code true} when the panel owns the press, which is always the case inside its rectangle
     */
    boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (!isOpen() || event == null) {
            return false;
        }
        if (!panel.contains(event.x(), event.y())) {
            // Outside the panel: the screen closes the dropdown, so nothing here takes the press.
            return false;
        }
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) {
            // Right and middle presses inside the panel are swallowed so they cannot reach the widgets behind it.
            return true;
        }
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
        Layer layer = RecoilPreviewSettingsPanel.sliderAt(panel, event.x(), event.y());
        if (layer != null) {
            dragging = layer;
            focus(null);
            applySlider(layer, event.x());
            return true;
        }
        focus(null);
        return true;
    }

    /**
     * Continues a slider drag. The cursor x alone decides the value, so the thumb follows the mouse even when the
     * pointer leaves the rail.
     *
     * @param event the drag event
     * @return {@code true} while a slider is being dragged
     */
    boolean mouseDragged(MouseButtonEvent event) {
        if (!isOpen() || dragging == null || event == null) {
            return false;
        }
        applySlider(dragging, event.x());
        return true;
    }

    /** @return {@code true} when this release ends a slider drag. */
    boolean mouseReleased() {
        if (dragging == null) {
            return false;
        }
        dragging = null;
        return true;
    }

    /** @return whether the open dropdown must consume the scroll wheel so the weapon list never sees it. */
    boolean mouseScrolled() {
        return isOpen();
    }

    // --- drawing ---

    void extract(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        if (!isOpen()) {
            return;
        }
        RecoilPreviewTheme.dropdown(graphics, panel.x(), panel.y(), panel.width(), panel.height());
        for (Layer layer : Layer.values()) {
            Bounds label = RecoilPreviewSettingsPanel.label(layer.ordinal(), panel);
            RecoilPreviewTheme.leftMiddle(graphics, font, layer.label(), label.x(), label.y(), label.width(),
                    label.height(), RecoilPreviewTheme.TEXT_MUTED);
            drawSlider(graphics, layer.ordinal(), layer);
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
        Bounds rail = RecoilPreviewSettingsPanel.slider(index, panel);
        int railH = 3;
        int railY = rail.y() + Math.max(0, (rail.height() - railH) / 2);
        RecoilPreviewTextures.stretch(graphics, RecoilPreviewTextures.SLIDER_TRACK,
                rail.x(), railY, rail.width(), railH, RecoilPreviewTheme.elementTint());
        double t = (percent(layer) - RecoilPreviewSettings.MIN_PERCENT)
                / (double) (RecoilPreviewSettings.MAX_PERCENT - RecoilPreviewSettings.MIN_PERCENT);
        int thumb = rail.x() + (int) (t * Math.max(0, rail.width() - 8));
        if (thumb > rail.x()) {
            RecoilPreviewTheme.fillElement(graphics, rail.x(), railY, thumb + 4 - rail.x(), railH,
                    RecoilPreviewTheme.ACCENT);
        }
        RecoilPreviewTextures.stretch(graphics, RecoilPreviewTextures.SLIDER_THUMB,
                thumb, rail.y() + Math.max(0, (rail.height() - 8) / 2), 8, 8, RecoilPreviewTheme.elementTint());
    }

    private void layoutControls() {
        if (panel == null) {
            return;
        }
        for (Layer layer : Layer.values()) {
            Bounds box = RecoilPreviewSettingsPanel.box(layer.ordinal(), panel);
            boxes[layer.ordinal()].setRectangle(box.width(), box.height(), box.x(), box.y());
        }
        place(saveButton, RecoilPreviewSettingsPanel.action(0, panel));
        place(resetButton, RecoilPreviewSettingsPanel.action(1, panel));
        place(exportButton, RecoilPreviewSettingsPanel.action(2, panel));
    }

    private static void place(AbstractWidget widget, Bounds bounds) {
        if (widget != null) {
            widget.setRectangle(bounds.width(), bounds.height(), bounds.x(), bounds.y());
        }
    }

    private void applySlider(Layer layer, double mouseX) {
        setPercent(layer, RecoilPreviewSettingsPanel.percentAt(panel, mouseX));
    }

    /**
     * Applies a typed value. Out-of-range input is clamped to {@code 1}-{@code 100} rather than rejected, so the
     * number box and the slider always agree.
     */
    private void onBox(Layer layer, String text) {
        if (syncing) {
            return;
        }
        String trimmed = text == null ? "" : text.trim();
        if (trimmed.isEmpty()) {
            return;
        }
        try {
            setPercent(layer, Integer.parseInt(trimmed));
        } catch (NumberFormatException ignored) {
            // Partial input while typing is not an error; the last valid value remains active.
        }
    }

    private void setPercent(Layer layer, int percent) {
        RecoilPreviewSettings.Values next = layer.withPercent(values, percent);
        if (next.equals(values)) {
            syncBoxes();
            return;
        }
        values = next;
        syncBoxes();
        if (onLive != null) {
            // The screen pushes these three alphas into the theme immediately, so a drag is visible while it happens.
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
        return layer.percent(values);
    }

    private void applyVisibility() {
        boolean content = isOpen();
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
        if (!isOpen()) {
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

