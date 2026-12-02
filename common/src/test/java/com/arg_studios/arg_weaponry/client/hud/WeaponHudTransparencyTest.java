package com.arg_studios.arg_weaponry.client.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * The {@code transparency} arithmetic: how a document's percentage combines with a colour's own alpha.
 *
 * <p>The two must <em>multiply</em>. A pack that writes an ARGB colour with a faint alpha and also asks for {@code 50} wants half
 * of that faint colour, not a colour that ignores one of the two values - and {@code 100} must leave the colour byte-for-byte
 * unchanged, so a document that never mentions transparency keeps drawing exactly as it always did.</p>
 */
class WeaponHudTransparencyTest {

    private static final int OPAQUE_WHITE = 0xFFFFFFFF;

    /** The reserve counter's shipped colour: pale green at alpha {@code 0xED}. */
    private static final int SHIPPED_PALE_GREEN = 0xEDBFFFBF;

    @Test
    void oneHundredIsFullyOpaque() {
        assertEquals(OPAQUE_WHITE, WeaponHudConfig.applyTransparency(OPAQUE_WHITE, 100));
        assertEquals(SHIPPED_PALE_GREEN, WeaponHudConfig.applyTransparency(SHIPPED_PALE_GREEN, 100),
                "an existing alpha channel is preserved exactly at 100");
    }

    @Test
    void zeroIsInvisible() {
        assertEquals(0x00FFFFFF, WeaponHudConfig.applyTransparency(OPAQUE_WHITE, 0));
        assertEquals(0x00BFFFBF, WeaponHudConfig.applyTransparency(SHIPPED_PALE_GREEN, 0));
    }

    @Test
    void theSupportedPercentagesScaleTheAlpha() {
        assertEquals(0xFFFFFFFF, WeaponHudConfig.applyTransparency(OPAQUE_WHITE, 100));
        assertEquals(0xBFFFFFFF, WeaponHudConfig.applyTransparency(OPAQUE_WHITE, 75), "255 * 0.75 = 191");
        assertEquals(0x80FFFFFF, WeaponHudConfig.applyTransparency(OPAQUE_WHITE, 50));
        assertEquals(0x40FFFFFF, WeaponHudConfig.applyTransparency(OPAQUE_WHITE, 25));
        assertEquals(0x00FFFFFF, WeaponHudConfig.applyTransparency(OPAQUE_WHITE, 0));
    }

    @Test
    void theColourChannelItselfIsCombinedWithTheTransparency() {
        // 0xED = 237: half of it is 118.5, rounded to 119 (0x77), with the pale green left alone.
        assertEquals(0x77BFFFBF, WeaponHudConfig.applyTransparency(SHIPPED_PALE_GREEN, 50));
        assertEquals(0xB2BFFFBF, WeaponHudConfig.applyTransparency(SHIPPED_PALE_GREEN, 75));
        assertEquals(0x3BBFFFBF, WeaponHudConfig.applyTransparency(SHIPPED_PALE_GREEN, 25));
    }

    @Test
    void anAlreadyTransparentColourStaysTransparent() {
        int halfGreen = 0x80BFFFBF;

        assertEquals(0x40BFFFBF, WeaponHudConfig.applyTransparency(halfGreen, 50),
                "50% of a 50% colour is a quarter, never more");
        assertEquals(0x80BFFFBF, WeaponHudConfig.applyTransparency(halfGreen, 100));
    }

    @Test
    void invalidPercentagesAreClampedInsteadOfIgnored() {
        assertEquals(WeaponHudConfig.applyTransparency(OPAQUE_WHITE, 0),
                WeaponHudConfig.applyTransparency(OPAQUE_WHITE, -25), "below zero clamps to invisible");
        assertEquals(WeaponHudConfig.applyTransparency(OPAQUE_WHITE, 100),
                WeaponHudConfig.applyTransparency(OPAQUE_WHITE, 250), "above one hundred clamps to opaque");
        assertEquals(WeaponHudConfig.applyTransparency(OPAQUE_WHITE, 100),
                WeaponHudConfig.applyTransparency(OPAQUE_WHITE, Integer.MAX_VALUE));
    }

    @Test
    void anAnimationFrameMultipliesTheOpacity() {
        assertEquals(0x40FFFFFF, WeaponHudConfig.applyOpacity(0x80FFFFFF, 0.5));
        assertEquals(0x00FFFFFF, WeaponHudConfig.applyOpacity(OPAQUE_WHITE, 0.0));
        assertEquals(OPAQUE_WHITE, WeaponHudConfig.applyOpacity(OPAQUE_WHITE, 1.0));
    }

    @Test
    void transparencyAndAnimationStack() {
        // The document asks for 50%, the animation frame asks for a quarter: the result is an eighth (32 of 255).
        int color = WeaponHudConfig.applyOpacity(
                WeaponHudConfig.applyTransparency(OPAQUE_WHITE, 50), 0.25);

        assertEquals(32, WeaponHudConfig.alphaOf(color));
        assertEquals(0xFFFFFF, color & 0x00FFFFFF, "and the colour itself is untouched");
    }

    @Test
    void anAnimationOpacityOutsideTheRangeIsClamped() {
        assertEquals(0x00FFFFFF, WeaponHudConfig.applyOpacity(OPAQUE_WHITE, -3.0));
        assertEquals(OPAQUE_WHITE, WeaponHudConfig.applyOpacity(OPAQUE_WHITE, 4.0));
        assertEquals(OPAQUE_WHITE, WeaponHudConfig.applyOpacity(OPAQUE_WHITE, Double.NaN));
    }

    @Test
    void withAlphaReplacesOnlyTheAlphaChannel() {
        assertEquals(0x12BFFFBF, WeaponHudConfig.withAlpha(SHIPPED_PALE_GREEN, 0x12));
        assertEquals(0xFFBFFFBF, WeaponHudConfig.withAlpha(SHIPPED_PALE_GREEN, 400.0));
        assertEquals(0x00BFFFBF, WeaponHudConfig.withAlpha(SHIPPED_PALE_GREEN, -400.0));
    }

    @Test
    void alphaOfReadsTheTopByte() {
        assertEquals(0xFF, WeaponHudConfig.alphaOf(OPAQUE_WHITE));
        assertEquals(0xED, WeaponHudConfig.alphaOf(SHIPPED_PALE_GREEN));
        assertEquals(0x00, WeaponHudConfig.alphaOf(0x00123456));
    }
}
