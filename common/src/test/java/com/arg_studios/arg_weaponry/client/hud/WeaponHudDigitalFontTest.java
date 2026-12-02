package com.arg_studios.arg_weaponry.client.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * The seven-segment presentation behind {@code digitalStyle}.
 *
 * <p>The geometry is pure, so what a digit looks like is a value: the number of lit segments identifies the digit, the run is
 * the documented width, and a character the style cannot draw is refused as a whole instead of being half-drawn.</p>
 */
class WeaponHudDigitalFontTest {

    private static final int LINE = 9;

    @Test
    void digitsLightTheSegmentsTheyShould() {
        assertEquals(6, segments("0").size(), "0 lights six segments");
        assertEquals(2, segments("1").size(), "1 lights two");
        assertEquals(7, segments("8").size(), "8 lights all seven");
        assertEquals(5, segments("2").size());
        assertEquals(5, segments("3").size());
        assertEquals(4, segments("4").size());
        assertEquals(5, segments("5").size());
        assertEquals(3, segments("7").size());
        assertEquals(6, segments("9").size());
        assertEquals(1, segments("-").size(), "a minus sign is the middle segment");
    }

    @Test
    void everySegmentStaysInsideTheDigitBox() {
        List<WeaponHudDigitalFont.Segment> cells = segments("8");
        int top = cells.stream().mapToInt(WeaponHudDigitalFont.Segment::y).min().orElseThrow();
        for (int segment = 0; segment < cells.size(); segment++) {
            WeaponHudDigitalFont.Segment cell = cells.get(segment);
            assertTrue(cell.x() >= 0 && cell.x() + cell.width() <= WeaponHudDigitalFont.DIGIT_WIDTH,
                    "segment " + segment + " is inside the width: " + cell);
            assertTrue(cell.y() >= top && cell.y() + cell.height() <= top + WeaponHudDigitalFont.DIGIT_HEIGHT,
                    "segment " + segment + " is inside the height: " + cell + " (box top " + top + ")");
        }
    }

    @Test
    void aRunIsAsWideAsItsDigits() {
        assertEquals(5, WeaponHudDigitalFont.width("1", 1.0));
        assertEquals(11, WeaponHudDigitalFont.width("12", 1.0), "two digits and the gap between them");
        assertEquals(22, WeaponHudDigitalFont.width("12", 2.0), "and it scales");
        assertEquals(0, WeaponHudDigitalFont.width("", 1.0));
    }

    @Test
    void runsAreLaidOutSideBySide() {
        List<WeaponHudDigitalFont.Segment> two = WeaponHudDigitalFont.segments("11", 1.0, LINE);
        assertEquals(4, two.size());
        WeaponHudDigitalFont.Segment first = two.get(0);
        WeaponHudDigitalFont.Segment third = two.get(2);
        assertEquals(first.y(), third.y(), "the second digit sits on the same line");
        assertEquals(first.x() + WeaponHudDigitalFont.DIGIT_WIDTH + WeaponHudDigitalFont.GAP, third.x(),
                "the second digit starts one digit and one gap further right");
    }

    @Test
    void theDecimalsAndSlashHaveGeometry() {
        assertEquals(1, segments(".").size());
        assertEquals(3, segments("/").size());
        assertEquals(2 + 1 + 3 + 6, segments("1./0").size(), "a mixed run keeps every character");
    }

    @Test
    void textTheStyleCannotDrawIsRefusedAsAWhole() {
        assertFalse(WeaponHudDigitalFont.supports("AUTO"), "letters fall back to the element's font");
        assertFalse(WeaponHudDigitalFont.supports("∞"));
        assertFalse(WeaponHudDigitalFont.supports(""));
        assertFalse(WeaponHudDigitalFont.supports(null));
        assertTrue(WeaponHudDigitalFont.supports("12/30"));
        assertTrue(WeaponHudDigitalFont.supports("0"));
        assertTrue(WeaponHudDigitalFont.segments("AUTO", 1.0, LINE).isEmpty());
    }

    @Test
    void digitsAreCentredInTheTextLine() {
        List<WeaponHudDigitalFont.Segment> tall = WeaponHudDigitalFont.segments("8", 1.0, 20);
        int top = tall.stream().mapToInt(WeaponHudDigitalFont.Segment::y).min().orElseThrow();
        int bottom = tall.stream().mapToInt(segment -> segment.y() + segment.height()).max().orElseThrow();

        assertEquals(WeaponHudDigitalFont.DIGIT_HEIGHT, bottom - top, "the digit box keeps its height");
        assertTrue(Math.abs(top - (20 - WeaponHudDigitalFont.DIGIT_HEIGHT) / 2) <= 1,
                "the box is centred in the line, so it starts around 6 px down: " + top);
    }

    private static List<WeaponHudDigitalFont.Segment> segments(String text) {
        return WeaponHudDigitalFont.segments(text, 1.0, LINE);
    }
}
