package com.arg_studios.arg_weaponry.client.display.editor;

import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentGuiRenderer;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentGuiSlider;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentMouseInput;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentScreenTheme;
import com.arg_studios.arg_weaponry.attachment.client.gui.layout.Rect;
import com.arg_studios.arg_weaponry.client.display.editor.preview.DisplayPreviewCamera;
import com.arg_studios.arg_weaponry.client.display.editor.preview.DisplayPreviewState;
import com.arg_studios.arg_weaponry.client.display.editor.preview.GuiGraphicsExtractorAccess;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Locale;

/**
 * The in-game ARG display editor.
 *
 * <p>Controls on the left, live interactive preview on the right. Every change writes straight into
 * {@link DisplayEditor}, which the preview renderer reads on the next frame. The chrome matches the
 * Attachments screen: dark translucent panels, thin purple frames, modern sliders and buttons.</p>
 *
 * <p>Preview camera: left-drag pans, right-drag orbits, wheel zooms. A Reset view chip restores the
 * default camera. The gameplay HUD and first-person held item are hidden while this screen is open
 * and restored the moment it is gone.</p>
 */
public final class DisplayEditorScreen extends Screen {

    private static final float[] MINIMUM = {-80.0F, -180.0F, 0.0F};
    private static final float[] MAXIMUM = {80.0F, 180.0F, 4.0F};
    private static final String[] GROUP_TITLES = {"TRANSLATION", "ROTATION", "SCALE"};

    private final DisplayEditor editor = DisplayEditor.instance();
    private final EditBox[] boxes = new EditBox[DisplayEditorValues.FIELD_COUNT];
    private final DisplayPreviewCamera previewCamera = new DisplayPreviewCamera();
    private DisplayEditorLayout layout;
    private boolean syncing;
    private int previewDragButton = -1;
    private double previewDragX;
    private double previewDragY;
    private int sliderDrag = -1;
    private int pressedAction = -1;
    private String lastItemKey = "";

    public DisplayEditorScreen() {
        super(Component.literal("ARG Display Editor"));
    }

    @Override
    protected void init() {
        layout = DisplayEditorLayout.of(width, height);
        java.util.Arrays.fill(boxes, null);
        syncing = true;
        try {
            for (int field = 0; field < DisplayEditorValues.FIELD_COUNT; field++) {
                Rect box = layout.fieldBoxes().get(field);
                EditBox edit = new EditBox(font, box.x() + 2, box.y() + 1, box.width() - 4, box.height() - 2,
                        Component.literal(fieldLabel(field)));
                edit.setBordered(false);
                edit.setTextColor(AttachmentScreenTheme.TEXT);
                edit.setTextColorUneditable(AttachmentScreenTheme.TEXT_MUTED);
                edit.setMaxLength(10);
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
        for (EditBox box : boxes) {
            if (box != null) {
                box.setEditable(enabled);
            }
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        layout = DisplayEditorLayout.of(width, height);
        AttachmentGuiRenderer.setFade(1.0F);
        AttachmentGuiRenderer.setElementFade(1.0F);
        AttachmentScreenTheme.setFade(1.0F);
        AttachmentScreenTheme.setCanvasScale(1.0F);

        drawPanel(graphics, mouseX, mouseY);
        drawPreview(graphics, mouseX, mouseY);
        super.extractRenderState(graphics, mouseX, mouseY, a);
    }

    private void drawPanel(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        Rect panel = layout.panel();
        AttachmentGuiRenderer.roundedRect(graphics, panel.x(), panel.y(), panel.width(), panel.height(), 6,
                0xE6100E18, 0xE6B06CF0);
        drawHeader(graphics);
        drawSectionHeading(graphics, layout.contextHeading(), "CONTEXT");
        drawContextChips(graphics, mouseX, mouseY);
        for (int group = 0; group < 3; group++) {
            drawSectionHeading(graphics, layout.groupHeading(group), GROUP_TITLES[group]);
            for (int axis = 0; axis < 3; axis++) {
                drawFieldRow(graphics, group * 3 + axis, mouseX, mouseY);
            }
        }
        drawChip(graphics, layout.syncButton(), "Sync XYZ: " + (editor.syncScale() ? "ON" : "OFF"),
                editor.syncScale(), contains(layout.syncButton(), mouseX, mouseY), pressedAction == 10,
                editor.hasSubject());
        drawChip(graphics, layout.resetContext(), "Reset context", false,
                contains(layout.resetContext(), mouseX, mouseY), pressedAction == 0, editor.hasSubject());
        drawChip(graphics, layout.resetAll(), "Reset all", false,
                contains(layout.resetAll(), mouseX, mouseY), pressedAction == 1, editor.hasSubject());
        drawChip(graphics, layout.importJson(), "Import JSON", false,
                contains(layout.importJson(), mouseX, mouseY), pressedAction == 2, editor.hasSubject());
        drawChip(graphics, layout.exportJson(), "Export JSON", false,
                contains(layout.exportJson(), mouseX, mouseY), pressedAction == 3, editor.hasSubject());
        drawChip(graphics, layout.done(), "Done", false, contains(layout.done(), mouseX, mouseY),
                pressedAction == 4, true);
        graphics.text(font, fit(editor.status(), layout.status().width()), layout.status().x(),
                layout.status().y(), AttachmentScreenTheme.TEXT_MUTED);
        graphics.text(font, "LMB pan  ·  RMB orbit  ·  wheel zoom", layout.hint().x(), layout.hint().y(),
                AttachmentScreenTheme.TEXT_MUTED);
    }

    private void drawHeader(GuiGraphicsExtractor graphics) {
        Rect header = layout.header();
        graphics.text(font, "ARG DISPLAY EDITOR", header.x(), header.y() + 2, AttachmentScreenTheme.TEXT);
        String line;
        int colour;
        if (editor.hasSubject()) {
            String kind = editor.kind() == null ? "Item" : editor.kind().label();
            line = kind + "  ·  " + editor.identifier();
            colour = AttachmentScreenTheme.TEXT_ACCENT;
        } else {
            line = "Hold a supported ARG weapon, attachment or ammo";
            colour = AttachmentScreenTheme.WARNING;
        }
        graphics.text(font, fit(line, header.width()), header.x(), header.y() + 16, colour);
        graphics.fill(header.x(), header.bottom() - 1, header.right(), header.bottom(), 0x88C08CF8);
    }

    private void drawSectionHeading(GuiGraphicsExtractor graphics, Rect rect, String title) {
        graphics.text(font, title, rect.x(), rect.y() + 2, AttachmentScreenTheme.TEXT_SECONDARY);
    }

    private void drawContextChips(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        List<String> contexts = DisplayEditorValues.CONTEXTS;
        List<Rect> chips = layout.contextChips();
        for (int index = 0; index < chips.size() && index < contexts.size(); index++) {
            boolean selected = index == editor.contextIndex();
            boolean hovered = contains(chips.get(index), mouseX, mouseY);
            drawChip(graphics, chips.get(index), DisplayEditorValues.chipLabel(contexts.get(index)), selected,
                    hovered, pressedAction == 20 + index, true);
        }
    }

    private void drawFieldRow(GuiGraphicsExtractor graphics, int field, int mouseX, int mouseY) {
        Rect label = layout.fieldLabel(field);
        Rect sliderRect = layout.fieldSliders().get(field);
        Rect box = layout.fieldBoxes().get(field);
        graphics.text(font, fieldLabel(field), label.x(), label.y() + 4, AttachmentScreenTheme.TEXT_MUTED);
        AttachmentGuiSlider slider = sliderOf(field, sliderRect);
        drawSlider(graphics, slider, contains(sliderRect, mouseX, mouseY) || sliderDrag == field);
        AttachmentGuiRenderer.roundedRect(graphics, box.x(), box.y(), box.width(), box.height(), 3,
                0xCC120F1C, 0x88B06CF0);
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
            graphics.fill(track.x(), railY, knob, railY + railH, AttachmentScreenTheme.ACCENT);
        }
        int radius = 4;
        AttachmentGuiRenderer.roundedRect(graphics, knob - radius, midY - radius, radius * 2, radius * 2, radius,
                active ? 0xFFE6CBFF : 0xFFD9ADFF, 0xFFB06CF0);
    }

    private void drawChip(GuiGraphicsExtractor graphics, Rect rect, String label, boolean selected, boolean hovered,
                          boolean pressed, boolean enabled) {
        int fill;
        int border;
        int text;
        if (!enabled) {
            fill = 0x9912101C;
            border = 0x66584A70;
            text = AttachmentScreenTheme.TEXT_MUTED;
        } else if (pressed) {
            fill = 0xF2322850;
            border = 0xFFE6CBFF;
            text = AttachmentScreenTheme.TEXT;
        } else if (selected) {
            fill = 0xF2322460;
            border = AttachmentScreenTheme.ACCENT;
            text = AttachmentScreenTheme.TEXT;
        } else if (hovered) {
            fill = 0xF2241C38;
            border = 0xFFE6CBFF;
            text = AttachmentScreenTheme.TEXT;
        } else {
            fill = 0xE612101C;
            border = 0x88B06CF0;
            text = AttachmentScreenTheme.TEXT_SECONDARY;
        }
        AttachmentGuiRenderer.roundedRect(graphics, rect.x(), rect.y(), rect.width(), rect.height(), 4, fill, border);
        String shown = fit(label, rect.width() - 8);
        int textX = rect.x() + Math.max(4, (rect.width() - font.width(shown)) / 2);
        int textY = rect.y() + Math.max(1, (rect.height() - 8) / 2);
        graphics.text(font, shown, textX, textY, text);
    }

    private void drawPreview(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        Rect preview = layout.preview();
        AttachmentGuiRenderer.roundedRect(graphics, preview.x(), preview.y(), preview.width(), preview.height(), 6,
                0x66100E18, 0x88B06CF0);
        ((GuiGraphicsExtractorAccess) graphics).argWeaponry$guiRenderState()
                .addPicturesInPictureState(new DisplayPreviewState(preview.x() + 2, preview.right() - 2,
                        preview.y() + 2, preview.bottom() - 2, 20.0F, previewCamera.yaw(), previewCamera.pitch(),
                        previewCamera.zoom(), previewCamera.panX(), previewCamera.panY(), null));
        boolean hovered = contains(layout.resetView(), mouseX, mouseY);
        drawChip(graphics, layout.resetView(), "Reset view", false, hovered, pressedAction == 5, true);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int mouseX = (int) event.x();
        int mouseY = (int) event.y();
        if (layout.preview().contains(mouseX, mouseY) && !contains(layout.resetView(), mouseX, mouseY)) {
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
        List<Rect> chips = layout.contextChips();
        for (int index = 0; index < chips.size(); index++) {
            if (contains(chips.get(index), mouseX, mouseY)) {
                pressedAction = 20 + index;
                editor.selectContext(index);
                refreshFields();
                return true;
            }
        }
        if (editor.hasSubject() && contains(layout.syncButton(), mouseX, mouseY)) {
            pressedAction = 10;
            editor.toggleSyncScale();
            refreshFields();
            return true;
        }
        if (editor.hasSubject() && contains(layout.resetContext(), mouseX, mouseY)) {
            pressedAction = 0;
            editor.resetContext();
            refreshFields();
            return true;
        }
        if (editor.hasSubject() && contains(layout.resetAll(), mouseX, mouseY)) {
            pressedAction = 1;
            editor.resetAll();
            refreshFields();
            return true;
        }
        if (editor.hasSubject() && contains(layout.importJson(), mouseX, mouseY)) {
            pressedAction = 2;
            editor.importJson();
            refreshFields();
            return true;
        }
        if (editor.hasSubject() && contains(layout.exportJson(), mouseX, mouseY)) {
            pressedAction = 3;
            editor.exportSelected();
            return true;
        }
        if (contains(layout.done(), mouseX, mouseY)) {
            pressedAction = 4;
            onClose();
            return true;
        }
        if (editor.hasSubject()) {
            for (int field = 0; field < DisplayEditorValues.FIELD_COUNT; field++) {
                if (contains(layout.fieldSliders().get(field), mouseX, mouseY)) {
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
        if (previewDragButton >= 0) {
            double movementX = event.x() - previewDragX;
            double movementY = event.y() - previewDragY;
            previewDragX = event.x();
            previewDragY = event.y();
            if (previewDragButton == AttachmentMouseInput.PRIMARY_BUTTON) {
                previewCamera.pan(movementX, movementY, minecraft.getWindow().getGuiScale());
            } else {
                previewCamera.orbit(movementX, movementY);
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
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (layout != null && layout.preview().contains((int) x, (int) y)) {
            previewCamera.zoom(scrollY);
            return true;
        }
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }

    private void applySlider(int field, double mouseX) {
        Rect track = layout.fieldSliders().get(field);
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
            refreshFields();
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

    private static boolean contains(Rect rect, int x, int y) {
        return rect != null && rect.contains(x, y);
    }

    private String fit(String text, int width) {
        String value = text == null ? "" : text;
        if (font.width(value) <= width) {
            return value;
        }
        while (!value.isEmpty() && font.width(value + "...") > width) {
            value = value.substring(0, value.length() - 1);
        }
        return value + "...";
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
}
