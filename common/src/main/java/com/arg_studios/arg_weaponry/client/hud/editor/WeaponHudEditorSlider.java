package com.arg_studios.arg_weaponry.client.hud.editor;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.function.DoubleConsumer;
import java.util.function.Supplier;

/**
 * A compact value slider for the properties panel.
 *
 * <h2>Why the geometry is fixed, not measured from the value</h2>
 * <p>The value is drawn at the right end of the control, and the track must stop before it. Measuring that label from the
 * <em>current</em> text makes the track change length as the value changes ("0.25" is wider than "1"), so the same cursor
 * position maps to a different value on the next event - the drag feeds back into its own geometry and the handle
 * oscillates. The label column is therefore reserved from a fixed template and never depends on the value.</p>
 *
 * <h2>Dragging</h2>
 * <p>Pressing the handle remembers the grab offset, so the handle never jumps under the cursor; pressing the track jumps
 * once to the cursor and then drags from there. Values are quantised in whole steps with the binary dust removed, and an
 * identical value is not written again, so a drag cannot oscillate between two nearly equal values.</p>
 */
final class WeaponHudEditorSlider extends AbstractWidget {

    /** Reserved width template for the value column; wide enough for "100" and "7.75" at any panel scale. */
    private static final String VALUE_TEMPLATE = "000.00";

    private final Font font;
    private final double minimum;
    private final double maximum;
    private final double step;
    private final Supplier<String> valueText;
    private final DoubleConsumer onValue;
    private float textScale = 1.0F;

    /** True while the creator holds the mouse on this slider. */
    private boolean draggingThumb;

    /** The value the control draws: the row's value, or the value the current drag resolved to. */
    private final WeaponHudEditorSliderValue displayed = new WeaponHudEditorSliderValue();

    /** The distance between the cursor and the handle when the press started, in screen pixels. */
    private double grabOffset;

    WeaponHudEditorSlider(Font font, double minimum, double maximum, double step, Supplier<String> valueText,
                          DoubleConsumer onValue) {
        super(0, 0, 80, 16, Component.empty());
        this.font = font;
        this.minimum = minimum;
        this.maximum = Math.max(minimum + 1.0E-6, maximum);
        this.step = Math.max(1.0E-6, step);
        this.valueText = valueText == null ? () -> "" : valueText;
        this.onValue = onValue == null ? value -> { } : onValue;
    }

    /** @param value the inspector's UI scale, so the value label grows with the panel */
    void setTextScale(float value) {
        textScale = Math.max(0.5F, Math.min(2.0F, value));
    }

    /** @return whether the creator is dragging this slider right now */
    boolean isDraggingThumb() {
        return draggingThumb;
    }

    /** Drops the drag state, used when a dialog opens or the screen closes. */
    void cancelDrag() {
        draggingThumb = false;
        grabOffset = 0.0;
        displayed.endDrag();
    }

    private int valueColumnWidth() {
        return (int) Math.ceil(font.width(VALUE_TEMPLATE) * textScale) + 6;
    }

    private int trackLeft() {
        return getX();
    }

    private int trackRight() {
        return Math.max(getX() + 24, getRight() - valueColumnWidth());
    }

    private int trackLength() {
        return Math.max(1, trackRight() - trackLeft());
    }

    private int handleX() {
        return WeaponHudEditorSliderMath.handleX(displayed.value(), trackLeft(), trackLength(), minimum, maximum);
    }

    @Override
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) {
            return;
        }
        draggingThumb = true;
        observe();
        int handle = handleX();
        int tolerance = Math.max(4, Math.round(6.0F * textScale));
        // Pressing the handle keeps its grab point; pressing the track moves the handle to the cursor once.
        grabOffset = Math.abs(event.x() - handle) <= tolerance ? event.x() - handle : 0.0;
        applyFromMouse(event.x());
    }

    @Override
    protected void onDrag(MouseButtonEvent event, double dragX, double dragY) {
        if (!draggingThumb) {
            draggingThumb = true;
            grabOffset = 0.0;
        }
        applyFromMouse(event.x());
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        cancelDrag();
        // Adopt whatever the row stored: a property that clamps or refuses a value must not leave the handle elsewhere.
        observe();
        return super.mouseReleased(event);
    }

    /** Reads the row's value, unless a drag owns the displayed value. */
    private void observe() {
        if (!displayed.dragging()) {
            displayed.observe(suppliedValue());
        }
    }

    /** Maps the cursor, minus its grab offset, onto the stable track and writes the value only when it changes. */
    private void applyFromMouse(double mouseX) {
        observe();
        double value = WeaponHudEditorSliderMath.valueAt(mouseX, grabOffset, trackLeft(), trackLength(),
                minimum, maximum, step);
        if (Math.abs(value - displayed.value()) < 1.0E-9) {
            return;
        }
        // The drag owns the displayed value from here: the handle follows the cursor even if the row's supplier still
        // reports the pre-drag value for a frame.
        if (displayed.dragging()) {
            displayed.dragTo(value);
        } else {
            displayed.beginDrag(value);
        }
        onValue.accept(value);
    }

    /** @return the value the row reports right now */
    private double suppliedValue() {
        try {
            return Double.parseDouble(valueText.get().trim());
        } catch (NumberFormatException exception) {
            return minimum;
        }
    }

    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        // Re-read the row's value every frame, so an external change (a wheel notch, a preset) moves the handle too.
        observe();
        int trackY = getY() + height / 2 - 2;
        int trackRight = trackRight();
        int handleX = handleX();  // local handle position
        graphics.fill(trackLeft(), trackY, trackRight, trackY + 4, 0x88231233);
        graphics.outline(trackLeft(), trackY, Math.max(2, trackRight - trackLeft()), 4,
                isHovered() || draggingThumb ? WeaponHudEditorTheme.ACCENT : WeaponHudEditorTheme.FIELD_BORDER);
        graphics.fill(trackLeft() + 1, trackY + 1, Math.max(trackLeft() + 1, handleX), trackY + 3,
                WeaponHudEditorTheme.ACCENT);
        graphics.fill(handleX - 1, getY() + 1, handleX + 2, getBottom() - 1, WeaponHudEditorTheme.ACCENT_LIGHT);

        String text = valueText.get();
        int textX = getRight() - (int) Math.ceil(font.width(text) * textScale);
        int textY = getY() + Math.round((height - 8.0F * textScale) / 2.0F);
        if (Math.abs(textScale - 1.0F) < 1.0E-4F) {
            graphics.text(font, text, textX, textY, WeaponHudEditorTheme.TEXT, false);
            return;
        }
        graphics.pose().pushMatrix();
        graphics.pose().translate((float) textX, (float) textY);
        graphics.pose().scale(textScale, textScale);
        graphics.text(font, text, 0, 0, WeaponHudEditorTheme.TEXT, false);
        graphics.pose().popMatrix();
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
