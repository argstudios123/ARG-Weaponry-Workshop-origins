package com.arg_studios.arg_weaponry.client.display.editor;

import com.arg_studios.arg_weaponry.client.display.editor.preview.DisplayPreviewCamera;
import com.arg_studios.arg_weaponry.client.display.editor.preview.DisplayPreviewState;
import com.arg_studios.arg_weaponry.client.display.editor.preview.GuiGraphicsExtractorAccess;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * The in-game weapon display editor.
 *
 * <p>Controls on the left, live interactive preview on the right. Every change writes straight into {@link DisplayEditor}, which
 * the preview renderer reads on the next frame, so sliders, text fields and context switches update the weapon immediately.
 * The six editable contexts are the item contexts; first-person and GUI are deliberately absent (the inventory uses the 2D
 * item texture).</p>
 *
 * <p>The preview camera supports left-drag orbit, right-drag pan and wheel zoom. It is scene-only and never changes the world
 * camera. Import reads this weapon's exported document (falling back to the clipboard); export writes
 * {@code arg_weapon_data/arg_display_data/<weapon>.json} and also copies the text to the clipboard. A legacy {@code gui}
 * entry is retained when a document is imported and exported, but it has no editor controls.</p>
 */
public final class DisplayEditorScreen extends Screen {

    private static final int TEXT = 0xFFE8E8E8;
    private static final int TEXT_DIM = 0xFF9A9A9A;
    private static final int TEXT_ACTIVE = 0xFF66D96B;
    private static final int PANEL_BACKGROUND = 0xC8101010;
    private static final int PANEL_BORDER = 0xFF6A6A6A;

    private static final int PANEL_X = 6;
    private static final int PANEL_Y = 6;
    private static final int PANEL_W = 268;
    private static final int ROW_H = 16;
    private static final int SLIDER_W = 120;
    private static final int BOX_W = 46;
    private static final int CONTEXT_BUTTON_W = 130;
    private static final int CONTEXT_BUTTON_H = 14;
    private static final int CONTEXT_TOP = PANEL_Y + 44;
    private static final int CONTEXT_ROWS = (DisplayEditorValues.CONTEXTS.size() + 1) / 2;
    private static final int FIELD_TOP = CONTEXT_TOP + CONTEXT_ROWS * (CONTEXT_BUTTON_H + 2) + 4;

    /** Per-group bounds: translation, rotation, scale. */
    private static final float[] MINIMUM = {-80.0F, -180.0F, 0.0F};
    private static final float[] MAXIMUM = {80.0F, 180.0F, 4.0F};

    private final DisplayEditor editor = DisplayEditor.instance();
    private final FieldSlider[] sliders = new FieldSlider[DisplayEditorValues.FIELD_COUNT];
    private final EditBox[] boxes = new EditBox[DisplayEditorValues.FIELD_COUNT];
    private final DisplayPreviewCamera previewCamera = new DisplayPreviewCamera();
    private Button[] contextButtons;
    private Button scaleSyncButton;
    private final java.util.List<Button> actionButtons = new java.util.ArrayList<>();
    private String lastWeaponKey = "";
    private boolean syncing;
    private int previewDragButton = -1;
    private double previewDragX;
    private double previewDragY;

    public DisplayEditorScreen() {
        super(Component.literal("ARG Weapon Display Editor"));
    }

    @Override
    protected void init() {
        java.util.Arrays.fill(sliders, null);
        java.util.Arrays.fill(boxes, null);
        actionButtons.clear();
        contextButtons = new Button[DisplayEditorValues.CONTEXTS.size()];
        int contextTop = CONTEXT_TOP;
        for (int index = 0; index < DisplayEditorValues.CONTEXTS.size(); index++) {
            int column = index % 2;
            int row = index / 2;
            int x = PANEL_X + 6 + column * (CONTEXT_BUTTON_W + 4);
            int y = contextTop + row * (CONTEXT_BUTTON_H + 2);
            int context = index;
            contextButtons[index] = addRenderableWidget(Button.builder(contextLabel(index),
                            button -> selectContext(context))
                    .bounds(x, y, CONTEXT_BUTTON_W, CONTEXT_BUTTON_H).build());
        }

        // Suppress responders while the widgets are being constructed. The scale-lock flag persists
        // on the shared editor, so a reopened screen would otherwise reach refreshScaleSiblings()
        // before boxes[] is fully populated - the confirmed reopen crash.
        syncing = true;
        try {
            for (int field = 0; field < DisplayEditorValues.FIELD_COUNT; field++) {
                int slot = field;
                int y = FIELD_TOP + slot * ROW_H;
                sliders[slot] = addRenderableWidget(new FieldSlider(PANEL_X + 26, y, SLIDER_W, 16, slot));
                EditBox box = new EditBox(font, PANEL_X + 152, y, BOX_W, 16, Component.literal(fieldLabel(slot)));
                boxes[slot] = addRenderableWidget(box);
                box.setResponder(value -> onBoxChanged(slot, value));
                box.setValue(format(editor.value(slot)));
            }
        } finally {
            syncing = false;
        }

        // Small scale lock beside the scale rows: S X, S Y and S Z move together while it is on.
        scaleSyncButton = addRenderableWidget(Button.builder(scaleSyncLabel(), button -> {
            editor.toggleSyncScale();
            button.setMessage(scaleSyncLabel());
            refreshFields();
        }).bounds(PANEL_X + 200, FIELD_TOP + DisplayEditorValues.SCALE * ROW_H, 64, 16).build());

        int buttonTop = FIELD_TOP + DisplayEditorValues.FIELD_COUNT * ROW_H + 20;
        actionButtons.add(addRenderableWidget(Button.builder(Component.literal("Reset context"), button -> {
            editor.resetContext();
            refreshFields();
        }).bounds(PANEL_X + 6, buttonTop, 126, 18).build()));
        actionButtons.add(addRenderableWidget(Button.builder(Component.literal("Reset all"), button -> {
            editor.resetAll();
            refreshFields();
        }).bounds(PANEL_X + 136, buttonTop, 126, 18).build()));
        actionButtons.add(addRenderableWidget(Button.builder(Component.literal("Import JSON"), button -> {
            editor.importJson();
            refreshFields();
        }).bounds(PANEL_X + 6, buttonTop + 21, 126, 18).build()));
        actionButtons.add(addRenderableWidget(Button.builder(Component.literal("Export JSON"),
                        button -> editor.exportSelected())
                .bounds(PANEL_X + 136, buttonTop + 21, 126, 18).build()));
        addRenderableWidget(Button.builder(Component.literal("Done"), button -> onClose())
                .bounds(PANEL_X + 6, buttonTop + 42, 256, 18).build());
        refreshContextButtons();
        refreshFields();
        applyEnabledState();
    }

    private void selectContext(int index) {
        editor.selectContext(index);
        refreshContextButtons();
        refreshFields();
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
            sliders[field].syncFromValue();
            refreshScaleSiblings(field);
        } finally {
            syncing = false;
        }
    }

    /**
     * Rewrites the other two scale widgets when the scale lock is on, so all three always show the same value.
     *
     * @param field the field that was just edited
     */
    private void refreshScaleSiblings(int field) {
        if (!editor.syncScale() || field < DisplayEditorValues.SCALE) {
            return;
        }
        for (int index = DisplayEditorValues.SCALE; index < DisplayEditorValues.FIELD_COUNT; index++) {
            if (index != field && boxes[index] != null) {
                boxes[index].setValue(format(editor.value(index)));
                if (sliders[index] != null) sliders[index].syncFromValue();
            }
        }
    }

    /** Rewrites every field and slider from the editor state. */
    private void refreshFields() {
        syncing = true;
        try {
            for (int field = 0; field < DisplayEditorValues.FIELD_COUNT; field++) {
                boxes[field].setValue(format(editor.value(field)));
                sliders[field].syncFromValue();
            }
        } finally {
            syncing = false;
        }
        if (scaleSyncButton != null) {
            scaleSyncButton.setMessage(scaleSyncLabel());
        }
        applyEnabledState();
    }

    private Component scaleSyncLabel() {
        return Component.literal("Sync XYZ: " + (editor.syncScale() ? "ON" : "OFF"));
    }

    /** Enables editing only while a supported weapon is held; the held weapon is the only edit target. */
    private void applyEnabledState() {
        boolean enabled = editor.hasWeapon();
        for (int field = 0; field < DisplayEditorValues.FIELD_COUNT; field++) {
            if (sliders[field] != null) {
                sliders[field].active = enabled;
            }
            if (boxes[field] != null) {
                boxes[field].setEditable(enabled);
            }
        }
        if (scaleSyncButton != null) {
            scaleSyncButton.active = enabled;
        }
        for (Button button : actionButtons) {
            button.active = enabled;
        }
    }

    private void refreshContextButtons() {
        if (contextButtons == null) {
            return;
        }
        for (int index = 0; index < contextButtons.length; index++) {
            contextButtons[index].setMessage(contextLabel(index));
        }
    }

    private Component contextLabel(int index) {
        String name = DisplayEditorValues.CONTEXTS.get(index);
        return Component.literal((index == editor.contextIndex() ? "> " : "") + name);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        int panelHeight = FIELD_TOP + DisplayEditorValues.FIELD_COUNT * ROW_H + 88;
        graphics.fill(PANEL_X, PANEL_Y, PANEL_X + PANEL_W, PANEL_Y + panelHeight, PANEL_BACKGROUND);
        graphics.outline(PANEL_X, PANEL_Y, PANEL_W, panelHeight, PANEL_BORDER);
        graphics.text(font, getTitle().getString(), PANEL_X + 6, PANEL_Y + 6, TEXT);
        String weapon = editor.hasWeapon()
                ? "held: " + editor.weapon().label()
                : "Hold a supported weapon (editing disabled)";
        graphics.text(font, fit(weapon, PANEL_W - 12), PANEL_X + 6, PANEL_Y + 19,
                editor.hasWeapon() ? TEXT_DIM : 0xFFFFAA55);
        graphics.text(font, "context " + editor.context(), PANEL_X + 6, PANEL_Y + 32, TEXT_ACTIVE);

        for (int field = 0; field < DisplayEditorValues.FIELD_COUNT; field++) {
            graphics.text(font, fieldLabel(field), PANEL_X + 6, FIELD_TOP + field * ROW_H + 4, TEXT_DIM);
        }
        int statusY = FIELD_TOP + DisplayEditorValues.FIELD_COUNT * ROW_H + 78;
        graphics.text(font, fit(editor.status(), PANEL_W - 12), PANEL_X + 6, statusY, TEXT_DIM);
        graphics.text(font, "Preview: LMB orbit · RMB pan · wheel zoom", PANEL_X + 6, statusY - 11, TEXT_DIM);
        int[] preview = previewBounds();
        graphics.fill(preview[0], preview[2], preview[1], preview[3], 0x40000000);
        graphics.outline(preview[0], preview[2], preview[1] - preview[0], preview[3] - preview[2], PANEL_BORDER);
        ((GuiGraphicsExtractorAccess) graphics).argWeaponry$guiRenderState()
                .addPicturesInPictureState(new DisplayPreviewState(preview[0], preview[1], preview[2], preview[3],
                        20.0F, previewCamera.yaw(), previewCamera.pitch(), previewCamera.zoom(),
                        previewCamera.panX(), previewCamera.panY(), null));
        super.extractRenderState(graphics, mouseX, mouseY, a);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if ((event.button() == 0 || event.button() == 1) && isInPreview(event.x(), event.y())) {
            previewDragButton = event.button();
            previewDragX = event.x();
            previewDragY = event.y();
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (previewDragButton < 0) {
            return super.mouseDragged(event, dx, dy);
        }
        double movementX = event.x() - previewDragX;
        double movementY = event.y() - previewDragY;
        previewDragX = event.x();
        previewDragY = event.y();
        if (previewDragButton == 1) {
            previewCamera.pan(movementX, movementY, minecraft.getWindow().getGuiScale());
        } else {
            previewCamera.orbit(movementX, movementY);
        }
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (previewDragButton >= 0) {
            previewDragButton = -1;
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (isInPreview(x, y)) {
            previewCamera.zoom(scrollY);
            return true;
        }
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }

    private int[] previewBounds() {
        int x0 = PANEL_X + PANEL_W + 8;
        int y0 = PANEL_Y;
        int x1 = Math.max(x0 + 32, width - 8);
        int y1 = Math.max(y0 + 32, height - 8);
        return new int[] {x0, x1, y0, y1};
    }

    private boolean isInPreview(double x, double y) {
        int[] bounds = previewBounds();
        return x >= bounds[0] && x <= bounds[1] && y >= bounds[2] && y <= bounds[3];
    }

    @Override
    public void tick() {
        editor.tick(minecraft);
        String key = editor.hasWeapon() ? editor.weapon().itemId() : "";
        if (!key.equals(lastWeaponKey)) {
            lastWeaponKey = key;
            refreshFields();
        }
        super.tick();
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        // No blur and no menu tint: the live preview needs the normal world behind the panel. Only this screen is affected.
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

    // --- helpers ---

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
        return String.format(java.util.Locale.ROOT, "%.2f", value);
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

    private static double normalise(int field, float value) {
        int group = group(field);
        return (value - MINIMUM[group]) / (MAXIMUM[group] - MINIMUM[group]);
    }

    private static float denormalise(int field, double value) {
        int group = group(field);
        float raw = (float) (MINIMUM[group] + value * (MAXIMUM[group] - MINIMUM[group]));
        return Math.round(raw * 100.0F) / 100.0F;
    }

    /** One slider for one field, kept in sync with the text box and the editor state. */
    private final class FieldSlider extends AbstractSliderButton {

        private final int field;

        private FieldSlider(int x, int y, int width, int height, int field) {
            super(x, y, width, height, Component.literal(fieldLabel(field)), normalise(field, editor.value(field)));
            this.field = field;
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.literal(fieldLabel(field) + " " + format(denormalise(field, value))));
        }

        @Override
        protected void applyValue() {
            if (syncing) {
                return;
            }
            float next = denormalise(field, value);
            editor.set(field, next);
            syncing = true;
            try {
                boxes[field].setValue(format(next));
                refreshScaleSiblings(field);
            } finally {
                syncing = false;
            }
        }

        private void syncFromValue() {
            setValue(normalise(field, editor.value(field)));
            updateMessage();
        }
    }
}
