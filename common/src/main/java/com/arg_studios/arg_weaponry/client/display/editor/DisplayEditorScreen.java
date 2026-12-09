package com.arg_studios.arg_weaponry.client.display.editor;

import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentGuiSlider;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentMouseInput;
import com.arg_studios.arg_weaponry.attachment.client.gui.layout.Rect;
import com.arg_studios.arg_weaponry.client.display.editor.preview.DisplayPreviewCamera;
import com.arg_studios.arg_weaponry.client.display.editor.preview.DisplayPreviewGizmo;
import com.arg_studios.arg_weaponry.client.display.editor.preview.DisplayPreviewProjection;
import com.arg_studios.arg_weaponry.client.display.editor.preview.DisplayPreviewState;
import com.arg_studios.arg_weaponry.client.display.editor.preview.GuiGraphicsExtractorAccess;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/**
 * The in-game ARG display editor.
 *
 * <p>Controls on the left, live interactive preview on the right. Chrome matches the Ammo HUD Editor: flat dark
 * panels, filled buttons, a short purple accent on section headers. The left column scrolls so every group stays
 * reachable at any GUI scale. The wheel zooms only over the preview.</p>
 */
public final class DisplayEditorScreen extends Screen {

    private static final float[] MINIMUM = {-80.0F, -180.0F, 0.0F};
    private static final float[] MAXIMUM = {80.0F, 180.0F, 4.0F};
    private static final String[] GROUP_TITLES = {"TRANSLATION", "ROTATION", "SCALE"};

    private final DisplayEditor editor = DisplayEditor.instance();
    private final DisplayEditorField[] boxes = new DisplayEditorField[DisplayEditorValues.FIELD_COUNT];
    private final DisplayPreviewCamera previewCamera = new DisplayPreviewCamera();
    private DisplayEditorLayout layout;
    private boolean syncing;
    private int previewDragButton = -1;
    private double previewDragX;
    private double previewDragY;
    private int sliderDrag = -1;
    private int pressedAction = -1;
    private String lastItemKey = "";
    private int scroll;
    private boolean draggingScroll;
    private boolean presetsOpen;
    private String tooltip = "";
    private DisplayEditor.ExportOutcome exportDialog;
    private Path confirmPackExport;
    private DisplayPreviewGizmo.Mode gizmoMode = DisplayPreviewGizmo.Mode.MOVE;
    private DisplayPreviewGizmo.Axis gizmoAxis;
    private DisplayPreviewGizmo.Axis gizmoHover;
    private DisplayPreviewProjection.Projected gizmoProjected;
    private double gizmoLastX;
    private double gizmoLastY;
    private boolean opacityDrag;
    private boolean showArm;

    private static final String[] TOOLBAR_TIPS = {"Copy", "Paste", "Create Preset", "Presets"};
    private static final Identifier[] TOOLBAR_ICONS = {
            id("copy"), id("paste"), id("create_preset"), id("presets")
    };
    private static final Identifier HOTBAR = id("hotbar");

    private static Identifier id(String name) {
        return Identifier.fromNamespaceAndPath("arg_weaponry", "textures/gui/display_editor/" + name + ".png");
    }

    public DisplayEditorScreen() {
        super(Component.literal("ARG Display Editor"));
    }

    @Override
    protected void init() {
        layout = DisplayEditorLayout.of(width, height, editor.contexts().size());
        java.util.Arrays.fill(boxes, null);
        syncing = true;
        try {
            for (int field = 0; field < DisplayEditorValues.FIELD_COUNT; field++) {
                DisplayEditorField edit = new DisplayEditorField(font, Component.literal(fieldLabel(field)));
                int slot = field;
                edit.setResponder(value -> onBoxChanged(slot, value));
                edit.setValue(format(editor.value(slot)));
                boxes[slot] = addRenderableWidget(edit);
            }
        } finally {
            syncing = false;
        }
        refreshFields();
        applyEnabledState();
        placeFields();
    }

    private void onBoxChanged(int field, String text) {
        if (syncing) {
            return;
        }
        Float parsed = parse(text);
        if (parsed == null) {
            return;
        }
        int group = group(field);
        float value = clamp(parsed, MINIMUM[group], MAXIMUM[group]);
        editor.set(field, value);
        syncing = true;
        try {
            refreshScaleSiblings(field);
        } finally {
            syncing = false;
        }
    }

    private void refreshScaleSiblings(int field) {
        if (!editor.syncScale() || field < DisplayEditorValues.SCALE) {
            return;
        }
        for (int index = DisplayEditorValues.SCALE; index < DisplayEditorValues.FIELD_COUNT; index++) {
            if (index != field && boxes[index] != null) {
                boxes[index].setValue(format(editor.value(index)));
            }
        }
    }

    private void refreshFields() {
        syncing = true;
        try {
            for (int field = 0; field < DisplayEditorValues.FIELD_COUNT; field++) {
                if (boxes[field] != null) {
                    boxes[field].setValue(format(editor.value(field)));
                }
            }
        } finally {
            syncing = false;
        }
        applyEnabledState();
    }

    private void applyEnabledState() {
        boolean enabled = editor.hasSubject();
        for (DisplayEditorField box : boxes) {
            if (box != null) {
                box.setEditable(enabled);
            }
        }
    }

    private void placeFields() {
        if (layout == null) {
            return;
        }
        Rect clip = layout.contentClip();
        for (int field = 0; field < DisplayEditorValues.FIELD_COUNT; field++) {
            DisplayEditorField box = boxes[field];
            if (box == null) {
                continue;
            }
            Rect vis = vis(layout.fieldBoxes().get(field));
            boolean shown = vis.height() > 0 && vis.bottom() > clip.y() && vis.y() < clip.bottom();
            box.visible = shown;
            box.place(vis.x() + 2, vis.y() + 1, Math.max(8, vis.width() - 4), Math.max(8, vis.height() - 2));
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        layout = DisplayEditorLayout.of(width, height, editor.contexts().size());
        scroll = clampScroll(scroll);
        previewCamera.syncContext(editor.context());
        placeFields();
        tooltip = "";

        DisplayEditorTheme.panel(graphics, layout.panel());
        drawHeader(graphics);
        graphics.enableScissor(layout.contentClip().x(), layout.contentClip().y(),
                layout.contentClip().right(), layout.contentClip().bottom());
        drawToolbar(graphics, mouseX, mouseY);
        drawSectionHeading(graphics, vis(layout.contextHeading()), "CONTEXT");
        drawContextChips(graphics, mouseX, mouseY);
        for (int group = 0; group < 3; group++) {
            drawSectionHeading(graphics, vis(layout.groupHeading(group)), GROUP_TITLES[group]);
            if (group == 2) {
                drawButton(graphics, vis(layout.syncButton()), "Sync XYZ", editor.syncScale(),
                        contains(vis(layout.syncButton()), mouseX, mouseY), pressedAction == 10, editor.hasSubject());
            }
            for (int axis = 0; axis < 3; axis++) {
                drawFieldRow(graphics, group * 3 + axis, mouseX, mouseY);
            }
        }
        drawButton(graphics, vis(layout.resetContext()), "Reset context", false,
                contains(vis(layout.resetContext()), mouseX, mouseY), pressedAction == 0, editor.hasSubject());
        drawButton(graphics, vis(layout.resetAll()), "Reset all", false,
                contains(vis(layout.resetAll()), mouseX, mouseY), pressedAction == 1, editor.hasSubject());
        drawButton(graphics, vis(layout.importJson()), "Import JSON", false,
                contains(vis(layout.importJson()), mouseX, mouseY), pressedAction == 2, editor.hasSubject());
        drawButton(graphics, vis(layout.exportJson()), "Export JSON", false,
                contains(vis(layout.exportJson()), mouseX, mouseY), pressedAction == 3, editor.hasSubject());
        drawButton(graphics, vis(layout.exportToPack()), "Export to Content Pack", false,
                contains(vis(layout.exportToPack()), mouseX, mouseY), pressedAction == 6, editor.hasSubject());
        drawButton(graphics, vis(layout.done()), "Done", false, contains(vis(layout.done()), mouseX, mouseY),
                pressedAction == 4, true);
        graphics.text(font, DisplayEditorTheme.trim(font, editor.status(), layout.status().width()),
                vis(layout.status()).x(), vis(layout.status()).y(), DisplayEditorTheme.TEXT_MUTED, false);
        graphics.disableScissor();
        drawScrollbar(graphics);
        if (presetsOpen) {
            drawPresetList(graphics, mouseX, mouseY);
        }
        if (!tooltip.isBlank()) {
            graphics.text(font, tooltip, mouseX + 8, mouseY - 10, DisplayEditorTheme.TEXT, true);
        }

        drawPreview(graphics, mouseX, mouseY);
        if (confirmPackExport != null) {
            drawConfirmPackDialog(graphics, mouseX, mouseY);
        } else if (exportDialog != null) {
            drawExportDialog(graphics, mouseX, mouseY);
        }
        super.extractRenderState(graphics, mouseX, mouseY, a);
    }

    private Rect exportDialogRect() {
        int dialogW = 300;
        int dialogH = 92;
        return new Rect((width - dialogW) / 2, (height - dialogH) / 2, dialogW, dialogH);
    }

    private Rect exportOkButton() {
        Rect dialog = exportDialogRect();
        boolean folder = exportDialog != null && exportDialog.success() && exportDialog.file() != null;
        int buttonW = folder ? 90 : 80;
        int x = folder ? dialog.x() + dialog.width() - 16 - buttonW : dialog.centreX() - buttonW / 2;
        return new Rect(x, dialog.bottom() - 26, buttonW, 18);
    }

    private Rect exportFolderButton() {
        Rect dialog = exportDialogRect();
        return new Rect(dialog.x() + 16, dialog.bottom() - 26, 100, 18);
    }

    private void drawExportDialog(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        Rect dialog = exportDialogRect();
        DisplayEditorTheme.fill(graphics, new Rect(0, 0, width, height), 0x88000000);
        DisplayEditorTheme.fill(graphics, dialog, DisplayEditorTheme.PANEL);
        graphics.fill(dialog.x(), dialog.y(), dialog.x() + 2, dialog.bottom(), DisplayEditorTheme.ACCENT);
        int colour = exportDialog.success() ? DisplayEditorTheme.SUCCESS : DisplayEditorTheme.WARNING;
        graphics.text(font, exportDialog.title(), dialog.x() + 12, dialog.y() + 10, colour, false);
        int y = dialog.y() + 26;
        for (String line : exportDialog.body().split("\n")) {
            graphics.text(font, DisplayEditorTheme.trim(font, line, dialog.width() - 24), dialog.x() + 12, y,
                    DisplayEditorTheme.TEXT, false);
            y += 12;
        }
        if (exportDialog.success() && exportDialog.file() != null) {
            drawButton(graphics, exportFolderButton(), "Open folder", false,
                    contains(exportFolderButton(), mouseX, mouseY), pressedAction == 41, true);
        }
        drawButton(graphics, exportOkButton(), "OK", false, contains(exportOkButton(), mouseX, mouseY),
                pressedAction == 40, true);
    }

    private void drawConfirmPackDialog(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        Rect dialog = exportDialogRect();
        DisplayEditorTheme.fill(graphics, new Rect(0, 0, width, height), 0x88000000);
        DisplayEditorTheme.fill(graphics, dialog, DisplayEditorTheme.PANEL);
        graphics.fill(dialog.x(), dialog.y(), dialog.x() + 2, dialog.bottom(), DisplayEditorTheme.ACCENT);
        graphics.text(font, "Overwrite content pack file?", dialog.x() + 12, dialog.y() + 10,
                DisplayEditorTheme.TEXT, false);
        graphics.text(font, DisplayEditorTheme.trim(font, confirmPackExport.toAbsolutePath().toString(),
                dialog.width() - 24), dialog.x() + 12, dialog.y() + 28, DisplayEditorTheme.TEXT_MUTED, false);
        drawButton(graphics, exportFolderButton(), "Cancel", false, contains(exportFolderButton(), mouseX, mouseY),
                pressedAction == 43, true);
        drawButton(graphics, exportOkButton(), "Confirm", false, contains(exportOkButton(), mouseX, mouseY),
                pressedAction == 42, true);
    }

    private void drawHeader(GuiGraphicsExtractor graphics) {
        Rect header = layout.header();
        String name = editor.hasSubject() ? editor.displayName() : "ARG Display Editor";
        int colour = editor.hasSubject() ? DisplayEditorTheme.TEXT : DisplayEditorTheme.WARNING;
        graphics.text(font, DisplayEditorTheme.trim(font, name, header.width()), header.x(),
                header.y() + Math.max(0, (header.height() - 8) / 2), colour, false);
        DisplayEditorTheme.separator(graphics, header.x(), header.bottom() - 1, header.width());
    }

    private void drawToolbar(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        List<Rect> buttons = layout.toolbarButtons();
        for (int index = 0; index < buttons.size(); index++) {
            Rect vis = vis(buttons.get(index));
            boolean hovered = contains(vis, mouseX, mouseY);
            boolean pressed = pressedAction == 30 + index;
            int fill = pressed ? DisplayEditorTheme.BUTTON_SELECTED
                    : hovered ? DisplayEditorTheme.BUTTON_HOVER : DisplayEditorTheme.BUTTON;
            DisplayEditorTheme.fill(graphics, vis, fill);
            if (index < TOOLBAR_ICONS.length) {
                graphics.blit(TOOLBAR_ICONS[index], vis.x() + 1, vis.y() + 1, vis.right() - 1, vis.bottom() - 1,
                        0.0F, 1.0F, 0.0F, 1.0F);
            }
            if (hovered && index < TOOLBAR_TIPS.length) {
                tooltip = TOOLBAR_TIPS[index];
            }
        }
    }

    private void drawPresetList(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        List<DisplayEditorPresets.Preset> presets = DisplayEditorPresets.load();
        Rect first = vis(layout.toolbarButtons().get(3));
        int width = 140;
        int rowH = 14;
        int height = Math.max(rowH, presets.size() * rowH + 4);
        Rect panel = new Rect(first.x(), first.bottom() + 2, width, height);
        DisplayEditorTheme.fill(graphics, panel, DisplayEditorTheme.PANEL_DEEP);
        if (presets.isEmpty()) {
            graphics.text(font, "No presets", panel.x() + 4, panel.y() + 3, DisplayEditorTheme.TEXT_FAINT, false);
            return;
        }
        for (int index = 0; index < presets.size(); index++) {
            Rect row = new Rect(panel.x() + 1, panel.y() + 2 + index * rowH, panel.width() - 2, rowH);
            boolean hovered = contains(row, mouseX, mouseY);
            if (hovered) {
                DisplayEditorTheme.fill(graphics, row, DisplayEditorTheme.BUTTON_HOVER);
                tooltip = "Click to apply · right-click to delete";
            }
            graphics.text(font, DisplayEditorTheme.trim(font, presets.get(index).name(), row.width() - 6),
                    row.x() + 4, row.y() + 3, DisplayEditorTheme.TEXT, false);
        }
    }

    private void drawSectionHeading(GuiGraphicsExtractor graphics, Rect rect, String title) {
        if (rect.height() <= 0) {
            return;
        }
        DisplayEditorTheme.header(graphics, font, title, rect);
    }

    private void drawContextChips(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        List<String> contexts = editor.contexts();
        List<Rect> chips = layout.contextChips();
        for (int index = 0; index < chips.size() && index < contexts.size(); index++) {
            Rect vis = vis(chips.get(index));
            boolean selected = index == editor.contextIndex();
            boolean hovered = contains(vis, mouseX, mouseY);
            drawButton(graphics, vis, DisplayEditorValues.chipLabel(contexts.get(index)), selected, hovered,
                    pressedAction == 20 + index, true);
        }
    }

    private void drawFieldRow(GuiGraphicsExtractor graphics, int field, int mouseX, int mouseY) {
        Rect label = vis(layout.fieldLabel(field));
        Rect sliderRect = vis(layout.fieldSliders().get(field));
        Rect box = vis(layout.fieldBoxes().get(field));
        DisplayEditorTheme.centered(graphics, font, fieldLabel(field), label, DisplayEditorTheme.TEXT_MUTED);
        AttachmentGuiSlider slider = sliderOf(field, sliderRect);
        drawSlider(graphics, slider, contains(sliderRect, mouseX, mouseY) || sliderDrag == field);
        DisplayEditorTheme.fill(graphics, box, DisplayEditorTheme.FIELD);
        DisplayEditorField edit = boxes[field];
        if (edit == null || !edit.isFocused()) {
            DisplayEditorTheme.centered(graphics, font, format(editor.value(field)), box, DisplayEditorTheme.TEXT);
        }
    }

    private AttachmentGuiSlider sliderOf(int field, Rect track) {
        int group = group(field);
        return AttachmentGuiSlider.of(track, MINIMUM[group], MAXIMUM[group], 0.01F, editor.value(field));
    }

    private void drawSlider(GuiGraphicsExtractor graphics, AttachmentGuiSlider slider, boolean active) {
        Rect track = slider.track();
        int midY = track.y() + track.height() / 2;
        int railH = 3;
        int railY = midY - railH / 2;
        graphics.fill(track.x(), railY, track.right(), railY + railH, 0x44201830);
        int knob = slider.knobX();
        if (knob > track.x()) {
            graphics.fill(track.x(), railY, knob, railY + railH, DisplayEditorTheme.ACCENT);
        }
        int size = 8;
        graphics.fill(knob - size / 2, midY - size / 2, knob + size / 2, midY + size / 2,
                active ? DisplayEditorTheme.ACCENT_LIGHT : DisplayEditorTheme.ACCENT);
    }

    private void drawButton(GuiGraphicsExtractor graphics, Rect rect, String label, boolean selected, boolean hovered,
                            boolean pressed, boolean enabled) {
        if (rect.width() <= 0 || rect.height() <= 0) {
            return;
        }
        int fill;
        int text;
        if (!enabled) {
            fill = 0xFF140F1C;
            text = DisplayEditorTheme.TEXT_FAINT;
        } else if (pressed) {
            fill = 0xFF6F35B8;
            text = 0xFFFFFFFF;
        } else if (selected) {
            fill = DisplayEditorTheme.BUTTON_SELECTED;
            text = 0xFFFFFFFF;
        } else if (hovered) {
            fill = DisplayEditorTheme.BUTTON_HOVER;
            text = DisplayEditorTheme.TEXT;
        } else {
            fill = DisplayEditorTheme.BUTTON;
            text = DisplayEditorTheme.TEXT;
        }
        DisplayEditorTheme.fill(graphics, rect, fill);
        DisplayEditorTheme.centered(graphics, font, DisplayEditorTheme.trim(font, label, rect.width() - 6), rect, text);
    }

    private void drawScrollbar(GuiGraphicsExtractor graphics) {
        if (layout.maxScroll() <= 0) {
            return;
        }
        Rect lane = layout.scrollbar();
        DisplayEditorTheme.fill(graphics, lane, DisplayEditorTheme.SCROLL_LANE);
        Rect thumb = layout.scrollThumb(scroll);
        DisplayEditorTheme.fill(graphics, thumb,
                draggingScroll ? DisplayEditorTheme.ACCENT : DisplayEditorTheme.ACCENT_DARK);
    }

    private void drawPreview(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        Rect preview = layout.preview();
        DisplayEditorTheme.preview(graphics, preview);
        gizmoProjected = projectGizmo();
        gizmoHover = gizmoAxis != null ? gizmoAxis : hitGizmo(mouseX, mouseY);
        DisplayPreviewProjection.Camera camera = sceneCamera();
        ((GuiGraphicsExtractorAccess) graphics).argWeaponry$guiRenderState()
                .addPicturesInPictureState(new DisplayPreviewState(camera.x0(), camera.x1(), camera.y0(), camera.y1(),
                        DisplayPreviewProjection.PIP_SCALE, previewCamera.yaw(), previewCamera.pitch(),
                        previewCamera.zoom(), previewCamera.panX(), previewCamera.panY(),
                        previewCamera.atX(), previewCamera.atY(), previewCamera.atZ(),
                        previewCamera.firstPerson(), DisplayEditorPrefs.perspective(), previewCamera.distance(),
                        editor.hasSubject() ? gizmoMode : null, gizmoHover,
                        DisplayEditorPrefs.gizmoOpacity(), showArm, null));

        drawGizmoTools(graphics, mouseX, mouseY);
        if (previewCamera.firstPerson()) {
            drawFirstPersonFrame(graphics, camera);
            drawCrosshair(graphics, preview);
            DisplayEditorTheme.centered(graphics, font, "LMB gizmo  ·  wheel zoom  ·  orbit locked", layout.hint(),
                    DisplayEditorTheme.TEXT_FAINT);
        } else {
            drawButton(graphics, layout.resetView(), "Reset view", false,
                    contains(layout.resetView(), mouseX, mouseY), pressedAction == 5, true);
            DisplayEditorTheme.centered(graphics, font, "LMB orbit  ·  RMB pan  ·  wheel zoom", layout.hint(),
                    DisplayEditorTheme.TEXT_FAINT);
        }
        graphics.text(font, "Zoom " + previewCamera.zoomPercent() + "%", preview.x() + 8, preview.bottom() - 28,
                DisplayEditorTheme.TEXT_MUTED, false);
    }

    private Rect gizmoMoveButton() {
        Rect preview = layout.preview();
        return new Rect(preview.x() + 8, preview.y() + 8, 18, 18);
    }

    private Rect gizmoRotateButton() {
        Rect move = gizmoMoveButton();
        return new Rect(move.right() + 4, move.y(), 18, 18);
    }

    private Rect gizmoProjectionButton() {
        Rect rotate = gizmoRotateButton();
        return new Rect(rotate.right() + 4, rotate.y(), 18, 18);
    }

    private Rect gizmoArmButton() {
        Rect projection = gizmoProjectionButton();
        return new Rect(projection.right() + 4, projection.y(), 18, 18);
    }

    private Rect gizmoOpacitySlider() {
        Rect last = previewCamera.firstPerson() ? gizmoArmButton() : gizmoProjectionButton();
        return new Rect(last.right() + 6, last.y() + 4, 48, 10);
    }

    private DisplayPreviewProjection.Camera sceneCamera() {
        Rect preview = layout.preview();
        return DisplayPreviewProjection.of(previewCamera, DisplayEditorPrefs.perspective(),
                preview.x(), preview.y(), preview.width(), preview.height());
    }

    private DisplayPreviewProjection.Projected projectGizmo() {
        float[] box = editor.geometryBounds();
        return DisplayPreviewProjection.project(sceneCamera(), editor.context(),
                editor.liveTransform(editor.context()), gizmoMode == DisplayPreviewGizmo.Mode.ROTATE,
                editor.geometryCenter(), box[1], box[4]);
    }

    private int gizmoOriginX() {
        return gizmoProjected == null ? layout.preview().centreX() : Math.round(gizmoProjected.x());
    }

    private int gizmoOriginY() {
        Rect preview = layout.preview();
        return gizmoProjected == null ? preview.y() + preview.height() / 2 : Math.round(gizmoProjected.y());
    }

    private float[][] gizmoAxes() {
        return gizmoProjected == null ? new float[][] {{42, 0}, {0, -42}, {0, 0}} : gizmoProjected.axes();
    }

    private DisplayPreviewGizmo.Axis hitGizmo(int mouseX, int mouseY) {
        if (gizmoProjected == null || !sceneCamera().contains(mouseX, mouseY)) {
            return null;
        }
        if (gizmoMode == DisplayPreviewGizmo.Mode.ROTATE) {
            return DisplayPreviewGizmo.hitRing(mouseX, mouseY, gizmoProjected.rings());
        }
        return DisplayPreviewGizmo.hit(mouseX, mouseY, gizmoProjected.x(), gizmoProjected.y(),
                gizmoProjected.axes());
    }

    private void drawGizmoTools(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        drawButton(graphics, gizmoMoveButton(), "M", gizmoMode == DisplayPreviewGizmo.Mode.MOVE,
                contains(gizmoMoveButton(), mouseX, mouseY), false, true);
        drawButton(graphics, gizmoRotateButton(), "R", gizmoMode == DisplayPreviewGizmo.Mode.ROTATE,
                contains(gizmoRotateButton(), mouseX, mouseY), false, true);
        boolean perspective = DisplayEditorPrefs.perspective();
        drawButton(graphics, gizmoProjectionButton(), perspective ? "P" : "O", true,
                contains(gizmoProjectionButton(), mouseX, mouseY), false, true);
        if (previewCamera.firstPerson()) {
            drawButton(graphics, gizmoArmButton(), "A", showArm, contains(gizmoArmButton(), mouseX, mouseY), false, true);
        }
        drawOpacitySlider(graphics, contains(gizmoOpacitySlider(), mouseX, mouseY) || opacityDrag);
        if (contains(gizmoMoveButton(), mouseX, mouseY)) {
            tooltip = "Move";
        } else if (contains(gizmoRotateButton(), mouseX, mouseY)) {
            tooltip = "Rotate";
        } else if (contains(gizmoProjectionButton(), mouseX, mouseY)) {
            tooltip = perspective ? "Perspective" : "Orthographic";
        } else if (previewCamera.firstPerson() && contains(gizmoArmButton(), mouseX, mouseY)) {
            tooltip = showArm ? "Hide arm" : "Show arm";
        } else if (contains(gizmoOpacitySlider(), mouseX, mouseY)) {
            tooltip = "Gizmo opacity " + Math.round(DisplayEditorPrefs.gizmoOpacity() * 100.0F) + "%";
        }
    }

    private void drawOpacitySlider(GuiGraphicsExtractor graphics, boolean active) {
        Rect track = gizmoOpacitySlider();
        int midY = track.y() + track.height() / 2;
        graphics.fill(track.x(), midY - 1, track.right(), midY + 2, 0x44201830);
        float t = (DisplayEditorPrefs.gizmoOpacity() - DisplayEditorPrefs.MIN_GIZMO_OPACITY)
                / (DisplayEditorPrefs.MAX_GIZMO_OPACITY - DisplayEditorPrefs.MIN_GIZMO_OPACITY);
        int knob = track.x() + Math.round(t * track.width());
        graphics.fill(track.x(), midY - 1, knob, midY + 2, DisplayEditorTheme.ACCENT);
        graphics.fill(knob - 3, midY - 4, knob + 4, midY + 5,
                active ? DisplayEditorTheme.ACCENT_LIGHT : DisplayEditorTheme.ACCENT);
    }

    private void applyOpacitySlider(double mouseX) {
        Rect track = gizmoOpacitySlider();
        float t = track.width() <= 0 ? 0.0F : (float) ((mouseX - track.x()) / (double) track.width());
        t = Math.max(0.0F, Math.min(1.0F, t));
        DisplayEditorPrefs.setGizmoOpacity(DisplayEditorPrefs.MIN_GIZMO_OPACITY
                + t * (DisplayEditorPrefs.MAX_GIZMO_OPACITY - DisplayEditorPrefs.MIN_GIZMO_OPACITY));
    }


    private void drawFirstPersonFrame(GuiGraphicsExtractor graphics, DisplayPreviewProjection.Camera camera) {
        int x = camera.x0();
        int y = camera.y0();
        int w = camera.width();
        int h = camera.height();
        int colour = 0x66D0D0D0;
        graphics.fill(x, y, x + w, y + 1, colour);
        graphics.fill(x, y + h - 1, x + w, y + h, colour);
        graphics.fill(x, y, x + 1, y + h, colour);
        graphics.fill(x + w - 1, y, x + w, y + h, colour);
        int hotbarW = Math.min(110, Math.max(64, w / 3));
        int hotbarH = Math.max(8, Math.round(hotbarW * 22.0F / 182.0F));
        int hx = x + (w - hotbarW) / 2;
        int hy = y + h - hotbarH - 6;
        if (gizmoProjected != null) {
            float gx = gizmoProjected.x();
            float gy = gizmoProjected.y();
            if (gx >= hx - 6 && gx <= hx + hotbarW + 6 && gy >= hy - 6 && gy <= hy + hotbarH + 6) {
                hy = Math.max(y + 8, (int) gy - hotbarH - 14);
            }
        }
        try {
            graphics.blit(HOTBAR, hx, hy, hx + hotbarW, hy + hotbarH, 0.0F, 1.0F, 0.0F, 1.0F);
        } catch (RuntimeException ignored) {
            graphics.fill(hx, hy, hx + hotbarW, hy + hotbarH, 0x66B66CFF);
        }
    }

    private void drawCrosshair(GuiGraphicsExtractor graphics, Rect preview) {
        int cx = preview.centreX();
        int cy = preview.y() + preview.height() / 2;
        graphics.fill(cx - 6, cy, cx + 7, cy + 1, 0xFFB0B0B0);
        graphics.fill(cx, cy - 6, cx + 1, cy + 7, 0xFFB0B0B0);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int mouseX = (int) event.x();
        int mouseY = (int) event.y();
        if (confirmPackExport != null) {
            if (AttachmentMouseInput.isPrimary(event.button()) && contains(exportOkButton(), mouseX, mouseY)) {
                pressedAction = 42;
                exportDialog = DisplayPackExporter.write(editor, confirmPackExport,
                        editor.values().document(editor.kind()).getAsJsonObject("display_views"));
                confirmPackExport = null;
                return true;
            }
            if (AttachmentMouseInput.isPrimary(event.button()) && contains(exportFolderButton(), mouseX, mouseY)) {
                pressedAction = 43;
                confirmPackExport = null;
                return true;
            }
            return true;
        }
        if (exportDialog != null) {
            if (AttachmentMouseInput.isPrimary(event.button()) && contains(exportOkButton(), mouseX, mouseY)) {
                pressedAction = 40;
                exportDialog = null;
                return true;
            }
            if (exportDialog.success() && exportDialog.file() != null
                    && AttachmentMouseInput.isPrimary(event.button())
                    && contains(exportFolderButton(), mouseX, mouseY)) {
                pressedAction = 41;
                openExportFolder(exportDialog.file());
                return true;
            }
            return true;
        }
        if (layout.maxScroll() > 0 && contains(layout.scrollbar(), mouseX, mouseY)
                && AttachmentMouseInput.isPrimary(event.button())) {
            draggingScroll = true;
            scrollTo(mouseY);
            return true;
        }
        if (layout.preview().contains(mouseX, mouseY) && !contains(layout.resetView(), mouseX, mouseY)
                && !contains(layout.hint(), mouseX, mouseY)) {
            if (AttachmentMouseInput.isPrimary(event.button()) && contains(gizmoMoveButton(), mouseX, mouseY)) {
                gizmoMode = DisplayPreviewGizmo.Mode.MOVE;
                return true;
            }
            if (AttachmentMouseInput.isPrimary(event.button()) && contains(gizmoRotateButton(), mouseX, mouseY)) {
                gizmoMode = DisplayPreviewGizmo.Mode.ROTATE;
                return true;
            }
            if (AttachmentMouseInput.isPrimary(event.button()) && contains(gizmoProjectionButton(), mouseX, mouseY)) {
                DisplayEditorPrefs.setPerspective(!DisplayEditorPrefs.perspective());
                return true;
            }
            if (previewCamera.firstPerson() && AttachmentMouseInput.isPrimary(event.button())
                    && contains(gizmoArmButton(), mouseX, mouseY)) {
                showArm = !showArm;
                return true;
            }
            if (AttachmentMouseInput.isPrimary(event.button()) && contains(gizmoOpacitySlider(), mouseX, mouseY)) {
                opacityDrag = true;
                applyOpacitySlider(event.x());
                return true;
            }
            if (AttachmentMouseInput.isPrimary(event.button()) && editor.hasSubject()) {
                DisplayPreviewGizmo.Axis hit = hitGizmo(mouseX, mouseY);
                if (hit != null) {
                    gizmoAxis = hit;
                    gizmoLastX = event.x();
                    gizmoLastY = event.y();
                    return true;
                }
            }
            if (AttachmentMouseInput.isPrimary(event.button())
                    || event.button() == AttachmentMouseInput.SECONDARY_BUTTON) {
                previewDragButton = event.button();
                previewDragX = event.x();
                previewDragY = event.y();
                return true;
            }
        }
        if (!AttachmentMouseInput.isPrimary(event.button())) {
            return super.mouseClicked(event, doubleClick);
        }
        if (contains(layout.resetView(), mouseX, mouseY)) {
            pressedAction = 5;
            previewCamera.reset();
            return true;
        }
        if (handleToolbarClick(event, mouseX, mouseY)) {
            return true;
        }
        if (presetsOpen && handlePresetListClick(event, mouseX, mouseY)) {
            return true;
        }
        List<Rect> chips = layout.contextChips();
        for (int index = 0; index < chips.size(); index++) {
            if (hitScrolled(chips.get(index), mouseX, mouseY)) {
                pressedAction = 20 + index;
                editor.selectContext(index);
                refreshFields();
                return true;
            }
        }
        if (editor.hasSubject() && hitScrolled(layout.syncButton(), mouseX, mouseY)) {
            pressedAction = 10;
            editor.toggleSyncScale();
            refreshFields();
            return true;
        }
        if (editor.hasSubject() && hitScrolled(layout.resetContext(), mouseX, mouseY)) {
            pressedAction = 0;
            editor.resetContext();
            refreshFields();
            return true;
        }
        if (editor.hasSubject() && hitScrolled(layout.resetAll(), mouseX, mouseY)) {
            pressedAction = 1;
            editor.resetAll();
            refreshFields();
            return true;
        }
        if (editor.hasSubject() && hitScrolled(layout.importJson(), mouseX, mouseY)) {
            pressedAction = 2;
            editor.importJson();
            refreshFields();
            return true;
        }
        if (editor.hasSubject() && hitScrolled(layout.exportJson(), mouseX, mouseY)) {
            pressedAction = 3;
            exportDialog = editor.exportOutcome();
            return true;
        }
        if (editor.hasSubject() && hitScrolled(layout.exportToPack(), mouseX, mouseY)) {
            pressedAction = 6;
            confirmPackExport = DisplayPackExporter.target(editor);
            if (confirmPackExport == null) {
                exportDialog = new DisplayEditor.ExportOutcome(false, null, "Export failed",
                        "The content-pack display file could not be resolved.");
            }
            return true;
        }
        if (hitScrolled(layout.done(), mouseX, mouseY)) {
            pressedAction = 4;
            onClose();
            return true;
        }
        if (editor.hasSubject()) {
            for (int field = 0; field < DisplayEditorValues.FIELD_COUNT; field++) {
                if (hitScrolled(layout.fieldSliders().get(field), mouseX, mouseY)) {
                    sliderDrag = field;
                    applySlider(field, event.x());
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (draggingScroll) {
            scrollTo((int) event.y());
            return true;
        }
        if (opacityDrag) {
            applyOpacitySlider(event.x());
            return true;
        }
        if (gizmoAxis != null && editor.hasSubject()) {
            applyGizmoDrag((float) gizmoLastX, (float) gizmoLastY, (float) event.x(), (float) event.y());
            gizmoLastX = event.x();
            gizmoLastY = event.y();
            return true;
        }
        if (previewDragButton >= 0) {
            double movementX = event.x() - previewDragX;
            double movementY = event.y() - previewDragY;
            previewDragX = event.x();
            previewDragY = event.y();
            if (previewCamera.firstPerson()) {
                return true;
            }
            if (previewDragButton == AttachmentMouseInput.PRIMARY_BUTTON) {
                previewCamera.orbit(movementX, movementY);
            } else {
                previewCamera.pan(movementX, movementY, minecraft.getWindow().getGuiScale());
            }
            return true;
        }
        if (sliderDrag >= 0 && editor.hasSubject()) {
            applySlider(sliderDrag, event.x());
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        previewDragButton = -1;
        sliderDrag = -1;
        pressedAction = -1;
        draggingScroll = false;
        gizmoAxis = null;
        opacityDrag = false;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (layout != null && layout.preview().contains((int) x, (int) y)) {
            previewCamera.zoom(scrollY);
            return true;
        }
        if (layout != null && layout.panel().contains((int) x, (int) y) && layout.maxScroll() > 0) {
            scroll = clampScroll(scroll - (int) Math.round(scrollY * 18.0));
            placeFields();
            return true;
        }
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }

    private boolean handleToolbarClick(MouseButtonEvent event, int mouseX, int mouseY) {
        List<Rect> buttons = layout.toolbarButtons();
        for (int index = 0; index < buttons.size(); index++) {
            if (!hitScrolled(buttons.get(index), mouseX, mouseY)) {
                continue;
            }
            if (!AttachmentMouseInput.isPrimary(event.button())) {
                return true;
            }
            pressedAction = 30 + index;
            switch (index) {
                case 0 -> editor.copyContext();
                case 1 -> {
                    editor.pasteContext();
                    refreshFields();
                }
                case 2 -> {
                    editor.savePreset("");
                    presetsOpen = false;
                }
                case 3 -> presetsOpen = !presetsOpen;
                default -> {
                }
            }
            return true;
        }
        return false;
    }

    private boolean handlePresetListClick(MouseButtonEvent event, int mouseX, int mouseY) {
        List<DisplayEditorPresets.Preset> presets = DisplayEditorPresets.load();
        Rect first = vis(layout.toolbarButtons().get(3));
        int width = 140;
        int rowH = 14;
        Rect panel = new Rect(first.x(), first.bottom() + 2, width, Math.max(rowH, presets.size() * rowH + 4));
        if (!panel.contains(mouseX, mouseY)) {
            presetsOpen = false;
            return false;
        }
        for (int index = 0; index < presets.size(); index++) {
            Rect row = new Rect(panel.x() + 1, panel.y() + 2 + index * rowH, panel.width() - 2, rowH);
            if (!contains(row, mouseX, mouseY)) {
                continue;
            }
            if (event.button() == AttachmentMouseInput.SECONDARY_BUTTON) {
                editor.deletePreset(presets.get(index).name());
            } else if (AttachmentMouseInput.isPrimary(event.button())) {
                editor.applyPreset(presets.get(index).name());
                refreshFields();
                presetsOpen = false;
            }
            return true;
        }
        return true;
    }

    private void applyGizmoDrag(float prevX, float prevY, float mouseX, float mouseY) {
        if (gizmoAxis == null) {
            return;
        }
        int field;
        float delta;
        if (gizmoMode == DisplayPreviewGizmo.Mode.MOVE) {
            field = DisplayEditorValues.TRANSLATION + gizmoAxis.ordinal();
            delta = DisplayPreviewGizmo.moveDelta(mouseX - prevX, mouseY - prevY,
                    gizmoAxes()[gizmoAxis.ordinal()]);
        } else {
            field = DisplayEditorValues.ROTATION + gizmoAxis.ordinal();
            delta = DisplayPreviewGizmo.rotateDelta(gizmoOriginX(), gizmoOriginY(), prevX, prevY, mouseX, mouseY);
        }
        int group = group(field);
        float next = clamp(editor.value(field) + delta, MINIMUM[group], MAXIMUM[group]);
        editor.set(field, next);
        refreshFields();
    }

    private void applySlider(int field, double mouseX) {
        Rect track = vis(layout.fieldSliders().get(field));
        float next = sliderOf(field, track).valueAt(mouseX);
        editor.set(field, next);
        syncing = true;
        try {
            boxes[field].setValue(format(next));
            refreshScaleSiblings(field);
        } finally {
            syncing = false;
        }
    }

    @Override
    public void tick() {
        editor.tick(minecraft);
        String key = editor.hasSubject() ? editor.itemId() : "";
        if (!key.equals(lastItemKey)) {
            lastItemKey = key;
            layout = DisplayEditorLayout.of(width, height, editor.contexts().size());
            scroll = clampScroll(0);
            refreshFields();
            placeFields();
        }
        super.tick();
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        // No blur and no menu tint: the live preview needs the world behind the panel.
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        editor.deactivate();
        super.onClose();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (!(getFocused() instanceof EditBox)) {
            int key = event.key();
            if (key == InputConstants.KEY_M) {
                gizmoMode = DisplayPreviewGizmo.Mode.MOVE;
                return true;
            }
            if (key == InputConstants.KEY_R) {
                gizmoMode = DisplayPreviewGizmo.Mode.ROTATE;
                return true;
            }
        }
        return super.keyPressed(event);
    }


    private Rect vis(Rect rect) {
        return layout.scrolled(rect, scroll);
    }

    private boolean hitScrolled(Rect rect, int x, int y) {
        Rect vis = vis(rect);
        return layout.contentClip().contains(x, y) && contains(vis, x, y);
    }

    private void scrollTo(int mouseY) {
        Rect lane = layout.scrollbar();
        int max = layout.maxScroll();
        if (max <= 0 || lane.height() <= 0) {
            return;
        }
        float t = (mouseY - lane.y()) / (float) lane.height();
        scroll = clampScroll(Math.round(t * max));
        placeFields();
    }

    private int clampScroll(int value) {
        return Math.max(0, Math.min(layout == null ? 0 : layout.maxScroll(), value));
    }

    private static boolean contains(Rect rect, int x, int y) {
        return rect != null && rect.width() > 0 && rect.height() > 0 && rect.contains(x, y);
    }

    private static int group(int field) {
        return field < DisplayEditorValues.ROTATION ? 0 : field < DisplayEditorValues.SCALE ? 1 : 2;
    }

    private static String fieldLabel(int field) {
        String axis = switch (field % 3) {
            case 0 -> "X";
            case 1 -> "Y";
            default -> "Z";
        };
        return switch (group(field)) {
            case 0 -> "T" + axis;
            case 1 -> "R" + axis;
            default -> "S" + axis;
        };
    }

    private static String format(float value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    private static Float parse(String text) {
        if (text == null) {
            return null;
        }
        try {
            float value = Float.parseFloat(text.trim());
            return Float.isFinite(value) ? value : null;
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static float clamp(float value, float minimum, float maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    private static void openExportFolder(java.nio.file.Path file) {
        if (file == null) {
            return;
        }
        java.nio.file.Path folder = java.nio.file.Files.isDirectory(file) ? file : file.getParent();
        if (folder == null) {
            return;
        }
        try {
            java.awt.Desktop.getDesktop().open(folder.toFile());
        } catch (Exception ignored) {
            // The path is still shown in the dialog.
        }
    }
}
