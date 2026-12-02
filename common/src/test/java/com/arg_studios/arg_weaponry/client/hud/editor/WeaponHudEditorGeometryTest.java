package com.arg_studios.arg_weaponry.client.hud.editor;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The preview's coordinate arithmetic: the zoom must never be able to change a saved coordinate.
 *
 * <p>The editor draws the HUD on a virtual 640x360 GUI screen and scales that into its viewport, so a mouse delta in screen
 * pixels becomes a document delta by dividing by the <em>same</em> scale it was drawn at. These tests pin that relationship at
 * several viewport sizes and zooms, which is exactly the property that keeps {@code x}/{@code y} independent of how far the
 * creator has zoomed.</p>
 */
class WeaponHudEditorGeometryTest {

    @Test
    void aPreviewPixelIsTheSameDocumentPixelAtAnyZoom() {
        double atOne = WeaponHudEditorGeometry.previewScale(800, 450, 1.0);
        double atTwo = WeaponHudEditorGeometry.previewScale(800, 450, 2.0);

        assertEquals(2.0, atTwo / atOne, 1.0E-9, "twice the zoom is twice the scale");

        double draggedAtOne = WeaponHudEditorGeometry.toDocumentDelta(40, atOne);
        double draggedAtTwo = WeaponHudEditorGeometry.toDocumentDelta(40, atTwo);

        assertEquals(2.0 * draggedAtTwo, draggedAtOne, 1.0E-9,
                "a 40 pixel drag is half as many document units when zoomed in twice as far");
        assertEquals(32.0, draggedAtOne, 1.0E-9, "the fit scale is 1.25, so 40 screen pixels are 32 HUD pixels");
    }

    @Test
    void thePreviewFitsTheViewport() {
        assertEquals(1.0, WeaponHudEditorGeometry.fitScale(640, 360), 1.0E-9);
        assertEquals(0.5, WeaponHudEditorGeometry.fitScale(320, 180), 1.0E-9);
        assertEquals(0.5, WeaponHudEditorGeometry.fitScale(320, 900), 1.0E-9, "the narrower axis wins");
        assertTrue(WeaponHudEditorGeometry.fitScale(1, 1) > 0.0, "a tiny viewport still yields a usable scale");
    }

    @Test
    void theZoomIsClampedToASaneRange() {
        assertEquals(WeaponHudEditorGeometry.MIN_ZOOM, WeaponHudEditorGeometry.clampZoom(0.01), 1.0E-9);
        assertEquals(WeaponHudEditorGeometry.MAX_ZOOM, WeaponHudEditorGeometry.clampZoom(99.0), 1.0E-9);
        assertEquals(WeaponHudEditorGeometry.DEFAULT_ZOOM, WeaponHudEditorGeometry.clampZoom(Double.NaN), 1.0E-9);
        assertEquals(1.75, WeaponHudEditorGeometry.clampZoom(1.75), 1.0E-9);
    }

    @Test
    void aDragSavesWholeGuiPixels() {
        assertEquals(8.0, WeaponHudEditorGeometry.snap(8.4), 1.0E-9);
        assertEquals(-3.0, WeaponHudEditorGeometry.snap(-2.6), 1.0E-9);
        assertEquals(0.0, WeaponHudEditorGeometry.snap(Double.NaN), 1.0E-9, "a broken value cannot be saved");
        assertArrayEquals(new double[]{7.0, 9.0}, WeaponHudEditorGeometry.movePair(4.0, 6.0, 3.0));
    }
}
