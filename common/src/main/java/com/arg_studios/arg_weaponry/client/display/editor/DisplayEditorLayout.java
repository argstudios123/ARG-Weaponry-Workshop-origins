package com.arg_studios.arg_weaponry.client.display.editor;

import com.arg_studios.arg_weaponry.attachment.client.gui.layout.Rect;

import java.util.ArrayList;
import java.util.List;

/**
 * Geometry of the display editor: left control panel, preview, context chips, field rows and action buttons.
 *
 * <p>Pure rectangles, so the layout can be asserted without a framebuffer. The screen only fills what this returns.
 * Content below the header is taller than a short window, so the screen scrolls that region.</p>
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
    public static final int ROW_H = 20;

    /** Height of a context chip. */
    public static final int CHIP_H = 18;

    /** Context chips per row. */
    public static final int CHIP_COLUMNS = 3;

    /** Height of a section heading. */
    public static final int HEADING_H = 16;

    /** Height of an action button. */
    public static final int ACTION_H = 20;

    /** Width of a number field. */
    public static final int BOX_W = 56;

    /** Height of the header band. */
    public static final int HEADER_H = 22;

    /** Height of the icon toolbar. */
    public static final int TOOLBAR_H = 18;

    /** Number of toolbar icons: copy, paste, create preset, presets. */
    public static final int TOOLBAR_BUTTONS = 4;

    /** Slim scrollbar width. */
    public static final int SCROLLBAR_W = 4;

    private final int screenWidth;
    private final int screenHeight;
    private final int chipCount;
    private final Rect panel;
    private final Rect preview;
    private final Rect header;
    private final Rect toolbar;
    private final List<Rect> toolbarButtons;
    private final Rect contentClip;
    private final Rect scrollbar;
    private final List<Rect> contextChips;
    private final List<Rect> fieldSliders;
    private final List<Rect> fieldBoxes;
    private final Rect syncButton;
    private final Rect resetContext;
    private final Rect resetAll;
    private final Rect importJson;
    private final Rect exportJson;
    private final Rect exportToPack;
    private final Rect done;
    private final Rect resetView;
    private final Rect status;
    private final Rect hint;
    private final int contentBottom;

    private DisplayEditorLayout(int screenWidth, int screenHeight, int chipCount, Rect panel, Rect preview,
                                Rect header, Rect toolbar, List<Rect> toolbarButtons, Rect contentClip, Rect scrollbar,
                                List<Rect> contextChips, List<Rect> fieldSliders, List<Rect> fieldBoxes, Rect syncButton,
                                Rect resetContext, Rect resetAll, Rect importJson, Rect exportJson, Rect exportToPack,
                                Rect done, Rect resetView, Rect status, Rect hint, int contentBottom) {
        this.screenWidth = screenWidth;
        this.screenHeight = screenHeight;
        this.chipCount = chipCount;
        this.panel = panel;
        this.preview = preview;
        this.header = header;
        this.toolbar = toolbar;
        this.toolbarButtons = List.copyOf(toolbarButtons);
        this.contentClip = contentClip;
        this.scrollbar = scrollbar;
        this.contextChips = List.copyOf(contextChips);
        this.fieldSliders = List.copyOf(fieldSliders);
        this.fieldBoxes = List.copyOf(fieldBoxes);
        this.syncButton = syncButton;
        this.resetContext = resetContext;
        this.resetAll = resetAll;
        this.importJson = importJson;
        this.exportJson = exportJson;
        this.exportToPack = exportToPack;
        this.done = done;
        this.resetView = resetView;
        this.status = status;
        this.hint = hint;
        this.contentBottom = contentBottom;
    }

    /**
     * @param width  window width
     * @param height window height
     * @return the layout for the full attachment/ammo chip set
     */
    public static DisplayEditorLayout of(int width, int height) {
        return of(width, height, DisplayEditorValues.ITEM_CONTEXTS.size());
    }

    /**
     * @param width     window width
     * @param height    window height
     * @param chipCount how many context chips to place
     * @return the layout
     */
    public static DisplayEditorLayout of(int width, int height, int chipCount) {
        int w = Math.max(320, width);
        int h = Math.max(240, height);
        int chips = Math.max(1, chipCount);
        Rect panel = new Rect(PANEL_X, PANEL_Y, PANEL_W, Math.max(120, h - PANEL_Y * 2));
        int previewX = PANEL_X + PANEL_W + PREVIEW_GAP;
        Rect preview = new Rect(previewX, PANEL_Y, Math.max(32, w - previewX - PANEL_X),
                Math.max(32, h - PANEL_Y * 2));
        Rect header = new Rect(panel.x() + 8, panel.y() + 6, panel.width() - 16 - SCROLLBAR_W - 4, HEADER_H);

        int innerX = panel.x() + 8;
        int innerW = panel.width() - 16 - SCROLLBAR_W - 4;
        int y = header.bottom() + 8;
        Rect contentClip = new Rect(panel.x() + 1, header.bottom() + 4, panel.width() - 2,
                Math.max(32, panel.bottom() - (header.bottom() + 4) - 4));

        List<Rect> toolbarButtons = new ArrayList<>(TOOLBAR_BUTTONS);
        int toolGap = 4;
        for (int index = 0; index < TOOLBAR_BUTTONS; index++) {
            toolbarButtons.add(new Rect(innerX + index * (TOOLBAR_H + toolGap), y, TOOLBAR_H, TOOLBAR_H));
        }
        Rect toolbar = new Rect(innerX, y, TOOLBAR_BUTTONS * (TOOLBAR_H + toolGap) - toolGap, TOOLBAR_H);
        y += TOOLBAR_H + 8;

        y += HEADING_H;
        int chipGap = 4;
        int chipW = (innerW - chipGap * (CHIP_COLUMNS - 1)) / CHIP_COLUMNS;
        List<Rect> chipRects = new ArrayList<>(chips);
        for (int index = 0; index < chips; index++) {
            int column = index % CHIP_COLUMNS;
            int row = index / CHIP_COLUMNS;
            chipRects.add(new Rect(innerX + column * (chipW + chipGap), y + row * (CHIP_H + 4), chipW, CHIP_H));
        }
        int chipRows = (chips + CHIP_COLUMNS - 1) / CHIP_COLUMNS;
        y += chipRows * (CHIP_H + 4) + 10;

        List<Rect> sliders = new ArrayList<>(DisplayEditorValues.FIELD_COUNT);
        List<Rect> boxes = new ArrayList<>(DisplayEditorValues.FIELD_COUNT);
        int sliderX = innerX + 22;
        int sliderW = innerW - 22 - BOX_W - 6;
        Rect sync = new Rect(0, 0, 0, 0);
        for (int group = 0; group < 3; group++) {
            y += HEADING_H;
            if (group == 2) {
                sync = new Rect(innerX, y, innerW, ACTION_H);
                y += ACTION_H + 6;
            }
            for (int axis = 0; axis < 3; axis++) {
                sliders.add(new Rect(sliderX, y, sliderW, ROW_H));
                boxes.add(new Rect(innerX + innerW - BOX_W, y, BOX_W, ROW_H));
                y += ROW_H + 4;
            }
            y += 8;
        }

        int actionW = (innerW - 6) / 2;
        Rect resetContext = new Rect(innerX, y, actionW, ACTION_H);
        Rect resetAll = new Rect(innerX + actionW + 6, y, actionW, ACTION_H);
        y += ACTION_H + 6;
        Rect importJson = new Rect(innerX, y, actionW, ACTION_H);
        Rect exportJson = new Rect(innerX + actionW + 6, y, actionW, ACTION_H);
        y += ACTION_H + 6;
        Rect exportToPack = new Rect(innerX, y, innerW, ACTION_H);
        y += ACTION_H + 6;
        Rect done = new Rect(innerX, y, innerW, ACTION_H);
        y += ACTION_H + 8;
        Rect status = new Rect(innerX, y, innerW, 14);
        y += 16;
        int contentBottom = y;

        Rect scrollbar = new Rect(panel.right() - 6, contentClip.y(), SCROLLBAR_W, contentClip.height());
        Rect resetView = new Rect(preview.right() - 78, preview.y() + 8, 70, 16);
        Rect hint = new Rect(preview.x() + 8, preview.bottom() - 16, preview.width() - 16, 12);
        return new DisplayEditorLayout(w, h, chips, panel, preview, header, toolbar, toolbarButtons, contentClip,
                scrollbar, chipRects, sliders, boxes, sync, resetContext, resetAll, importJson, exportJson,
                exportToPack, done, resetView, status, hint, contentBottom);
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

    /** @return the icon toolbar strip. */
    public Rect toolbar() {
        return toolbar;
    }

    /** @return copy, paste, create-preset and presets buttons. */
    public List<Rect> toolbarButtons() {
        return toolbarButtons;
    }

    /** @return the clip rectangle of the scrollable left-panel body. */
    public Rect contentClip() {
        return contentClip;
    }

    /** @return the slim scrollbar lane. */
    public Rect scrollbar() {
        return scrollbar;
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

    public Rect exportToPack() {
        return exportToPack;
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

    public int chipCount() {
        return chipCount;
    }

    /** @return the un-scrolled bottom of the last content row. */
    public int contentBottom() {
        return contentBottom;
    }

    /** @return how many pixels of content sit below the clip. */
    public int maxScroll() {
        return Math.max(0, contentBottom - contentClip.bottom());
    }

    /**
     * @param scroll the current scroll in pixels
     * @return the scrollbar thumb, or a zero rect when nothing overflows
     */
    public Rect scrollThumb(int scroll) {
        int max = maxScroll();
        if (max <= 0) {
            return new Rect(scrollbar.x(), scrollbar.y(), 0, 0);
        }
        int track = scrollbar.height();
        int thumb = Math.max(16, track * contentClip.height() / Math.max(1, contentBottom - contentClip.y()));
        int travel = Math.max(0, track - thumb);
        int y = scrollbar.y() + (int) Math.round((scroll / (double) max) * travel);
        return new Rect(scrollbar.x(), y, scrollbar.width(), thumb);
    }

    /**
     * @param rect   an un-scrolled content rectangle
     * @param scroll the current scroll in pixels
     * @return the rectangle as drawn
     */
    public Rect scrolled(Rect rect, int scroll) {
        if (rect == null) {
            return new Rect(0, 0, 0, 0);
        }
        return new Rect(rect.x(), rect.y() - scroll, rect.width(), rect.height());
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
        if (group == 2) {
            return new Rect(panel.x() + 8, syncButton.y() - HEADING_H, panel.width() - 24 - SCROLLBAR_W, HEADING_H);
        }
        Rect first = fieldSliders.get(group * 3);
        return new Rect(panel.x() + 8, first.y() - HEADING_H, panel.width() - 24 - SCROLLBAR_W, HEADING_H);
    }

    /** @return the Context section heading. */
    public Rect contextHeading() {
        Rect first = contextChips.get(0);
        return new Rect(panel.x() + 8, first.y() - HEADING_H, panel.width() - 16 - SCROLLBAR_W, HEADING_H);
    }
}
