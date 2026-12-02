package com.arg_studios.arg_weaponry.client.hud.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The colour picker's arithmetic: HSV round-trips must not drift, because the document stores plain integers and the
 * picker immediately reads them back.
 */
class WeaponHudEditorColorTest {

    @Test
    void aColourSurvivesARoundTripThroughHsv() {
        int[] colours = {0xFFFF0000, 0xFF00FF00, 0xFF0000FF, 0xFFB66CFF, 0x80123456, 0xFFFFFFFF, 0xFF000000};
        for (int colour : colours) {
            WeaponHudEditorColor.Hsv hsv = WeaponHudEditorColor.fromArgb(colour);
            int roundTrip = WeaponHudEditorColor.toArgb(hsv, WeaponHudEditorColor.alpha(colour));
            assertEquals(colour, roundTrip, "colour " + Integer.toHexString(colour) + " round-trips");
        }
    }

    @Test
    void hueWrapsAndAlphaIsClamped() {
        assertEquals(0.0, WeaponHudEditorColor.wrapHue(360.0), 1.0E-9);
        assertEquals(300.0, WeaponHudEditorColor.wrapHue(-60.0), 1.0E-9);
        assertEquals(255, WeaponHudEditorColor.alpha(WeaponHudEditorColor.withAlpha(0xFF102030, 999)));
        assertEquals(0x00102030, WeaponHudEditorColor.withAlpha(0xFF102030, -5));
        assertEquals(0.0, WeaponHudEditorColor.clamp01(Double.NaN), 1.0E-9);
        assertEquals(1.0, WeaponHudEditorColor.clamp01(4.5), 1.0E-9);
    }

    @Test
    void greyColoursKeepAFullValueAndTheChosenAlpha() {
        WeaponHudEditorColor.Hsv grey = WeaponHudEditorColor.fromArgb(0xFF808080);
        assertEquals(0.0, grey.saturation(), 1.0E-9);
        assertTrue(grey.value() > 0.49 && grey.value() < 0.51);
        int transparent = WeaponHudEditorColor.toArgb(grey, 64);
        assertEquals(64, WeaponHudEditorColor.alpha(transparent));
        assertEquals(0xFF808080, transparent & 0x00FFFFFF | 0xFF000000);
    }
}
