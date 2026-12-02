package com.arg_studios.arg_weaponry.client.hud.editor;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * The editor's text field: a borderless {@link EditBox} that is actually centred and padded.
 *
 * <h2>Why this exists</h2>
 * <p>Vanilla {@code EditBox} only centres its text vertically when it draws its own widget background:
 * {@code updateTextPosition()} uses {@code textY = bordered ? y + (height - 8) / 2 : y} and
 * {@code textX = x + (bordered ? 4 : 0)}. The editor draws its own framed field, so a plain borderless box puts the
 * text, caret and selection against the top-left corner of the frame - the misalignment reported in the editor.</p>
 *
 * <p>This subclass keeps the borderless look, but draws the vanilla state under a small pose transform that moves the
 * text to the vertical centre of the visible field, and (when the inspector's UI scale is not 1) scales the glyphs so
 * text and font rendering scale with the panel. The widget's own width is divided by that scale, so the scaled glyphs
 * exactly fill the visible field and vanilla's caret arithmetic - which works in unscaled text space - stays correct.
 * Clicks and selection drags are converted back into that text space, so the caret still lands under the cursor.</p>
 */
final class WeaponHudEditorField extends EditBox {

    /** The scale the glyphs are drawn at; 1 for dialogs, the inspector scale for panel rows. */
    private float textScale = 1.0F;

    /** The visible field, in screen pixels, which is what the creator sees and clicks. */
    private int fieldX;
    private int fieldY;
    private int fieldWidth = 80;
    private int fieldHeight = 16;

    WeaponHudEditorField(Font font, Component narration) {
        super(font, 0, 0, 80, 16, narration);
        setBordered(false);
        setTextColor(WeaponHudEditorTheme.TEXT);
        setTextColorUneditable(WeaponHudEditorTheme.TEXT_FAINT);
    }

    /** @param value the inspector's UI scale, clamped to the range the panel supports */
    void setTextScale(float value) {
        float clamped = Math.max(0.5F, Math.min(2.0F, value));
        if (Math.abs(clamped - textScale) < 1.0E-4F) {
            return;
        }
        textScale = clamped;
        applyBounds();
    }

    /**
     * Sizes the visible field. Call this instead of {@code setRectangle}: the widget's internal width is derived from
     * the visible width and the glyph scale.
     *
     * @param x      the left edge of the text area (already inside the drawn frame)
     * @param y      the top edge of the drawn frame
     * @param width  the visible text area width
     * @param height the visible field height
     */
    void setFieldBounds(int x, int y, int width, int height) {
        fieldX = x;
        fieldY = y;
        fieldWidth = Math.max(8, width);
        fieldHeight = Math.max(8, height);
        applyBounds();
    }

    private void applyBounds() {
        super.setRectangle(Math.max(6, Math.round(fieldWidth / textScale)), fieldHeight, fieldX, fieldY);
    }

    @Override
    public boolean isMouseOver(double mouseX, double mouseY) {
        return isActive() && mouseX >= fieldX && mouseX < fieldX + fieldWidth
                && mouseY >= fieldY && mouseY < fieldY + fieldHeight;
    }

    /**
     * Replaces the text without leaving a selection behind.
     *
     * <p>Vanilla's {@code setValue} puts the caret at the end; the editor used to move only the caret afterwards, which left
     * the highlight covering the whole value - the "everything is selected" look the editor showed whenever a field was
     * refreshed. Collapsing the highlight here keeps programmatic updates neutral.</p>
     */
    @Override
    public void setValue(String value) {
        super.setValue(value);
        setHighlightPos(getCursorPosition());
    }

    /** Collapses any selection to the caret, used after a value is written by the editor itself. */
    void resetSelection() {
        setHighlightPos(getCursorPosition());
    }

    /**
     * Focus never selects the contents.
     *
     * <p>A creator clicking a field expects a caret where they clicked, or at the end when the click came from a keyboard
     * traversal - not the whole value highlighted, which then makes the next keystroke replace everything.</p>
     */
    @Override
    public void setFocused(boolean focused) {
        boolean wasFocused = isFocused();
        super.setFocused(focused);
        if (focused && !wasFocused) {
            setHighlightPos(getCursorPosition());
        }
    }

    @Override
    public void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        // Centre the 8 pixel line inside the field, exactly as a bordered vanilla box would.
        int offsetY = Math.round((fieldHeight - 8.0F * textScale) / 2.0F);
        graphics.pose().pushMatrix();
        graphics.pose().translate((float) getX(), getY() + offsetY);
        graphics.pose().scale(textScale, textScale);
        graphics.pose().translate(-(float) getX(), -(float) getY());
        super.extractWidgetRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.pose().popMatrix();
    }

    @Override
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        super.onClick(toTextSpace(event), doubleClick);
    }

    @Override
    protected void onDrag(MouseButtonEvent event, double dragX, double dragY) {
        super.onDrag(toTextSpace(event), dragX, dragY);
    }

    /** Maps a screen click into the unscaled text space the vanilla caret arithmetic works in. */
    private MouseButtonEvent toTextSpace(MouseButtonEvent event) {
        if (Math.abs(textScale - 1.0F) < 1.0E-4F) {
            return event;
        }
        double x = getX() + (event.x() - getX()) / textScale;
        return new MouseButtonEvent(x, event.y(), event.buttonInfo());
    }
}
