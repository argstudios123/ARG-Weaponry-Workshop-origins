package com.arg_studios.arg_weaponry.client.display.editor;

import com.arg_studios.arg_weaponry.attachment.client.gui.layout.Rect;

import java.util.ArrayList;
import java.util.List;

/**
 * Geometry of the display editor: left control panel, preview, context chips, field rows and action buttons.
 *
 * <p>Pure rectangles, so the layout can be asserted without a framebuffer. The screen only fills what this returns.</p>
 */
public final class DisplayEditorLayout {

    /** Left edge of the control panel. */
    public static final int PANEL_X = 8;

    /** Top edge of the control panel. */
    public static final int PANEL_Y = 8;

    /** Width of the control panel. */
    public static final int PANEL_W = 312;

    /** Gap between the panel and the preview. */
    public static final int PREVIEW_GAP = 8;

    /** Height of one field row (slider + number box). */
    public static final int ROW_H = 18;

    /** Height of a context chip. */
    public static final int CHIP_H = 16;

    /** Context chips per row. */
    public static final int CHIP_COLUMNS = 3;

    /** Height of a section heading. */
    public static final int HEADING_H = 14;

    /** Height of an action button. */
    public static final int ACTION_H = 18;

    /** Width of a number field. */
    public static final int BOX_W = 52;

    /** Height of the header band. */
    public static final int HEADER_H = 38;

    private final int screenWidth;
    private final int screenHeight;
    private final Rect panel;
    private final Rect preview;
    private final Rect header;
    private final List<Rect> contextChips;
    private final List<Rect> fieldSliders;
    private final List<Rect> fieldBoxes;
    private final Rect syncButton;
    private final Rect resetContext;
    private final Rect resetAll;
    private final Rect importJson;
    private final Rect exportJson;
    private final Rect done;
    private final Rect resetView;
    private final Rect status;
    private final Rect hint;

    private DisplayEditorLayout(int screenWidth, int screenHeight, Rect panel, Rect preview, Rect header,
                                List<Rect> contextChips, List<Rect> fieldSliders, List<Rect> fieldBoxes,
                                Rect syncButton, Rect resetContext, Rect resetAll, Rect importJson, Rect exportJson,
                                Rect done, Rect resetView, Rect status, Rect hint) {
        this.screenWidth = screenWidth;
        this.screenHeight = screenHeight;
        this.panel = panel;
        this.preview = preview;
        this.header = header;
        this.contextChips = List.copyOf(contextChips);
        this.fieldSliders = List.copyOf(fieldSliders);
        this.fieldBoxes = List.copyOf(fieldBoxes);
        this.syncButton = syncButton;
        this.resetContext = resetContext;
        this.resetAll = resetAll;
        this.importJson = importJson;
        this.exportJson = exportJson;
        this.done = done;
        this.resetView = resetView;
        this.status = status;
        this.hint = hint;
    }

    /**
     * @param width  window width
     * @param height window height
     * @return the layout
     */
    public static DisplayEditorLayout of(int width, int height) {
        int w = Math.max(320, width);
        int h = Math.max(240, height);
        Rect panel = new Rect(PANEL_X, PANEL_Y, PANEL_W, Math.max(120, h - PANEL_Y * 2));
        int previewX = PANEL_X + PANEL_W + PREVIEW_GAP;
        Rect preview = new Rect(previewX, PANEL_Y, Math.max(32, w - previewX - PANEL_X),
                Math.max(32, h - PANEL_Y * 2));
        Rect header = new Rect(panel.x() + 8, panel.y() + 6, panel.width() - 16, HEADER_H);

        int innerX = panel.x() + 8;
        int innerW = panel.width() - 16;
        int y = header.bottom() + 6;
        y += HEADING_H;
        int chipGap = 4;
        int chipW = (innerW - chipGap * (CHIP_COLUMNS - 1)) / CHIP_COLUMNS;
        int chipCount = DisplayEditorValues.CONTEXTS.size();
        List<Rect> chips = new ArrayList<>(chipCount);
        for (int index = 0; index < chipCount; index++) {
            int column = index % CHIP_COLUMNS;
            int row = index / CHIP_COLUMNS;
            chips.add(new Rect(innerX + column * (chipW + chipGap), y + row * (CHIP_H + 3), chipW, CHIP_H));
        }
        int chipRows = (chipCount + CHIP_COLUMNS - 1) / CHIP_COLUMNS;
        y += chipRows * (CHIP_H + 3) + 8;

        List<Rect> sliders = new ArrayList<>(DisplayEditorValues.FIELD_COUNT);
        List<Rect> boxes = new ArrayList<>(DisplayEditorValues.FIELD_COUNT);
        int sliderX = innerX + 22;
        int sliderW = innerW - 22 - BOX_W - 6;
        for (int group = 0; group < 3; group++) {
            y += HEADING_H;
            for (int axis = 0; axis < 3; axis++) {
                sliders.add(new Rect(sliderX, y, sliderW, ROW_H));
                boxes.add(new Rect(innerX + innerW - BOX_W, y, BOX_W, ROW_H));
                y += ROW_H + 2;
            }
            y += 6;
        }
        Rect sync = new Rect(innerX + innerW - 86, sliders.get(DisplayEditorValues.SCALE).y() - HEADING_H,
                86, HEADING_H - 1);

        int actionW = (innerW - 6) / 2;
        Rect resetContext = new Rect(innerX, y, actionW, ACTION_H);
        Rect resetAll = new Rect(innerX + actionW + 6, y, actionW, ACTION_H);
        y += ACTION_H + 4;
        Rect importJson = new Rect(innerX, y, actionW, ACTION_H);
        Rect exportJson = new Rect(innerX + actionW + 6, y, actionW, ACTION_H);
        y += ACTION_H + 4;
        Rect done = new Rect(innerX, y, innerW, ACTION_H);
        y += ACTION_H + 8;
        Rect hint = new Rect(innerX, Math.min(y, panel.bottom() - 28), innerW, 10);
        Rect status = new Rect(innerX, hint.bottom() + 2, innerW, 12);

        Rect resetView = new Rect(preview.right() - 78, preview.y() + 8, 70, 16);
        return new DisplayEditorLayout(w, h, panel, preview, header, chips, sliders, boxes, sync, resetContext,
                resetAll, importJson, exportJson, done, resetView, status, hint);
    }

    public Rect panel() {
        return panel;
    }

    public Rect preview() {
        return preview;
    }

    public Rect header() {
        return header;
    }

    public List<Rect> contextChips() {
        return contextChips;
    }

    public List<Rect> fieldSliders() {
        return fieldSliders;
    }

    public List<Rect> fieldBoxes() {
        return fieldBoxes;
    }

    public Rect syncButton() {
        return syncButton;
    }

    public Rect resetContext() {
        return resetContext;
    }

    public Rect resetAll() {
        return resetAll;
    }

    public Rect importJson() {
        return importJson;
    }

    public Rect exportJson() {
        return exportJson;
    }

    public Rect done() {
        return done;
    }

    public Rect resetView() {
        return resetView;
    }

    public Rect status() {
        return status;
    }

    public Rect hint() {
        return hint;
    }

    public int screenWidth() {
        return screenWidth;
    }

    public int screenHeight() {
        return screenHeight;
    }

    /**
     * @param index a field index
     * @return the label column for that field
     */
    public Rect fieldLabel(int index) {
        Rect slider = fieldSliders.get(index);
        return new Rect(panel.x() + 8, slider.y(), 20, slider.height());
    }

    /**
     * @param group 0 translation, 1 rotation, 2 scale
     * @return the heading rectangle for that group
     */
    public Rect groupHeading(int group) {
        Rect first = fieldSliders.get(group * 3);
        return new Rect(panel.x() + 8, first.y() - HEADING_H, panel.width() - 24, HEADING_H);
    }

    /** @return the Context section heading. */
    public Rect contextHeading() {
        Rect first = contextChips.get(0);
        return new Rect(panel.x() + 8, first.y() - HEADING_H, panel.width() - 16, HEADING_H);
    }
}
