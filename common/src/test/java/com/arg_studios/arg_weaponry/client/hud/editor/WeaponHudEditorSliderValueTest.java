package com.arg_studios.arg_weaponry.client.hud.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The value a slider draws: a drag owns it, and the row's supplier is adopted again after the drag.
 *
 * <p>This is the regression test for the Inertia and Opacity handles that stayed put: their suppliers returned a cached
 * value, so the handle, the fill and the label described the pre-drag state on every frame.</p>
 */
class WeaponHudEditorSliderValueTest {

    @Test
    void aStaleSupplierCannotPullTheHandleBackDuringADrag() {
        WeaponHudEditorSliderValue value = new WeaponHudEditorSliderValue();
        value.observe(1.0);
        assertEquals(1.0, value.value());

        value.beginDrag(4.0);
        // The row still reports the value from before the press, frame after frame.
        value.observe(1.0);
        value.observe(1.0);

        assertEquals(4.0, value.value(), "the drag, not the stale supplier, decides what is drawn");
        assertTrue(value.dragging());
    }

    @Test
    void everyDragEventMovesTheDisplayedValue() {
        WeaponHudEditorSliderValue value = new WeaponHudEditorSliderValue();
        value.observe(0.0);
        value.beginDrag(10.0);

        assertEquals(25.0, value.dragTo(25.0));
        assertEquals(25.0, value.value());
        assertEquals(60.0, value.dragTo(60.0));
        assertEquals(60.0, value.value());
    }

    @Test
    void releasingAdoptsTheStoredValueAgain() {
        WeaponHudEditorSliderValue value = new WeaponHudEditorSliderValue();
        value.observe(1.0);
        value.beginDrag(9.0);
        value.dragTo(9.0);

        value.endDrag();
        assertFalse(value.dragging());
        value.observe(2.5);

        assertEquals(2.5, value.value(), "a property that clamped the request snaps the handle to what was stored");
    }

    @Test
    void aNonFiniteSupplierValueIsIgnored() {
        WeaponHudEditorSliderValue value = new WeaponHudEditorSliderValue();
        value.observe(3.0);

        value.observe(Double.NaN);
        value.observe(Double.POSITIVE_INFINITY);

        assertEquals(3.0, value.value(), "an unreadable row value must not move the handle to a broken position");
    }

    @Test
    void aDragMayStartBeforeTheFirstObservation() {
        WeaponHudEditorSliderValue value = new WeaponHudEditorSliderValue();

        assertEquals(7.0, value.beginDrag(7.0));
        assertEquals(7.0, value.value());
    }
}
