package com.arg_studios.arg_weaponry.client.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig.Anchor;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig.Element;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig.Location;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig.TextBlock;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig.TextStyle;

/**
 * The positioning and scaling rules, at several screen sizes.
 *
 * <p>Every case here is what the future HUD Creator will show while an element is dragged, so the rules are asserted rather
 * than described: the four corners, the padding, the element offsets inside the rectangle, the three text anchors and the
 * inertia curve.</p>
 */
class WeaponHudLayoutTest {

    @Test
    void theFourLocationsAnchorToTheirOwnCorner() {
        WeaponHudConfig config = with(Location.BOTTOM_RIGHT, 123, 50, 4, 72);

        WeaponHudLayout bottomRight = WeaponHudLayout.of(config, 1920, 1080);
        assertEquals(1920 - 4 - 123, bottomRight.x());
        assertEquals(1080 - 72 - 50, bottomRight.y());

        WeaponHudLayout bottomLeft = WeaponHudLayout.of(with(Location.BOTTOM_LEFT, 123, 50, 4, 72), 1920, 1080);
        assertEquals(4, bottomLeft.x());
        assertEquals(1080 - 72 - 50, bottomLeft.y());

        WeaponHudLayout topRight = WeaponHudLayout.of(with(Location.TOP_RIGHT, 123, 50, 4, 72), 1920, 1080);
        assertEquals(1920 - 4 - 123, topRight.x());
        assertEquals(72, topRight.y());

        WeaponHudLayout topLeft = WeaponHudLayout.of(with(Location.TOP_LEFT, 123, 50, 4, 72), 1920, 1080);
        assertEquals(4, topLeft.x());
        assertEquals(72, topLeft.y());
    }

    @Test
    void theSameLayoutWorksAtEveryResolution() {
        WeaponHudConfig config = with(Location.BOTTOM_RIGHT, 123, 50, 4, 72);

        for (int[] screen : new int[][]{{320, 240}, {854, 480}, {1280, 720}, {1920, 1080}, {2560, 1440},
                {3840, 2160}}) {
            WeaponHudLayout layout = WeaponHudLayout.of(config, screen[0], screen[1]);
            assertEquals(screen[0] - 127, layout.x(), "right edge at " + screen[0] + "x" + screen[1]);
            assertEquals(screen[1] - 122, layout.y(), "bottom edge at " + screen[0] + "x" + screen[1]);
            assertEquals(123, layout.width(), "the HUD keeps its design size");
            assertEquals(50, layout.height());
            assertTrue(layout.right() <= screen[0] && layout.bottom() <= screen[1],
                    "the HUD stays on screen at " + screen[0] + "x" + screen[1]);
        }
    }

    @Test
    void elementsAreOffsetInsideTheRectangleAndKeepTheirAnchorWhenScaled() {
        WeaponHudLayout layout = WeaponHudLayout.of(with(Location.BOTTOM_LEFT, 123, 50, 4, 72), 1920, 1080);

        Element ammo = new Element(true, 8, 8, 2.0, 0xFFFFFFFF, 0xFFFF0000, 0xFFFF8800, "default", false, false,
                false, false, false, false, false);
        assertEquals(4 + 8, layout.elementX(ammo));
        assertEquals(1080 - 72 - 50 + 8, layout.elementY(ammo));

        // A scale grows around the anchor: a 10 pixel wide run at scale 2 is 20 wide and starts at the same anchor.
        assertEquals(12, WeaponHudLayout.anchorLeft(12, 10, 1.0, Anchor.LEFT));
        assertEquals(12, WeaponHudLayout.anchorLeft(12, 10, 2.0, Anchor.LEFT));
        assertEquals(12 - 10, WeaponHudLayout.anchorLeft(12, 10, 2.0, Anchor.CENTER));
        assertEquals(12 - 20, WeaponHudLayout.anchorLeft(12, 10, 2.0, Anchor.RIGHT));
    }

    @Test
    void aNotificationAnchorsOnTheScreenAndNotOnTheHudRectangle() {
        // The HUD sits in the top-left corner here on purpose: the notification must not follow it.
        WeaponHudConfig config = with(Location.TOP_LEFT, 123, 50, 4, 72);
        WeaponHudLayout layout = WeaponHudLayout.of(config, 1280, 720);
        TextBlock block = new TextBlock("LOW ON AMMO", Anchor.CENTER, 52, 20, TextStyle.DEFAULT, true);

        assertEquals(1280 / 2 + 52, layout.notificationAnchorX(block), "screen centre plus the offset, never the HUD origin");
        assertEquals(720 / 2 + 20, layout.notificationAnchorY(block));
        assertEquals(640 + 52 - 15, WeaponHudLayout.anchorLeft(layout.notificationAnchorX(block), 30, 1.0, block.anchor()));
    }

    @Test
    void aCentredNotificationWithNoOffsetsSitsAtTheScreenCentre() {
        TextBlock centred = new TextBlock("RELOADING...", Anchor.CENTER, 0, 0, TextStyle.DEFAULT, true);

        for (int[] area : GUI_AREAS) {
            WeaponHudLayout layout = WeaponHudLayout.of(with(Location.BOTTOM_RIGHT, 123, 50, 4, 4), area[0], area[1]);

            assertEquals(area[0] / 2, layout.notificationAnchorX(centred), "x at " + area[0] + "x" + area[1]);
            assertEquals(area[1] / 2, layout.notificationAnchorY(centred), "y at " + area[0] + "x" + area[1]);
        }
    }

    @Test
    void notificationOffsetsKeepTheirSign() {
        // Positive x moves right, negative moves left; positive y moves down, negative moves up. The sign is never reversed.
        WeaponHudLayout layout = WeaponHudLayout.of(with(Location.BOTTOM_RIGHT, 123, 50, 4, 4), 1920, 1080);
        TextBlock right = new TextBlock("LOW ON AMMO", Anchor.CENTER, 52, 34, TextStyle.DEFAULT, true);
        TextBlock left = new TextBlock("LOW ON AMMO", Anchor.CENTER, -52, -34, TextStyle.DEFAULT, true);

        assertEquals(960 + 52, layout.notificationAnchorX(right));
        assertEquals(540 + 34, layout.notificationAnchorY(right));
        assertEquals(960 - 52, layout.notificationAnchorX(left));
        assertEquals(540 - 34, layout.notificationAnchorY(left));
    }

    @Test
    void theShippedWarningLandsAroundTheCrosshair() {
        // The shipped document: 427x240 GUI (854x480 window at GUI scale 2), location centre, x 52, y 34.
        WeaponHudLayout layout = WeaponHudLayout.of(with(Location.BOTTOM_RIGHT, 123, 50, 4, 4), 427, 240);
        TextBlock warning = new TextBlock("LOW ON AMMO", Anchor.CENTER, 52, 34, TextStyle.DEFAULT, true);

        assertEquals(265, layout.notificationAnchorX(warning), "213 + 52");
        assertEquals(154, layout.notificationAnchorY(warning), "120 + 34");
    }

    @Test
    void theNotificationAnchorIgnoresWhereTheHudSits() {
        TextBlock block = new TextBlock("RELOADING...", Anchor.CENTER, 10, -6, TextStyle.DEFAULT, true);
        int expectedX = 1280 / 2 + 10;
        int expectedY = 720 / 2 - 6;

        for (Location location : Location.values()) {
            WeaponHudLayout layout = WeaponHudLayout.of(with(location, 123, 50, 4, 4), 1280, 720);

            assertEquals(expectedX, layout.notificationAnchorX(block), location.key());
            assertEquals(expectedY, layout.notificationAnchorY(block), location.key());
        }
    }

    @Test
    void leftAndRightNameTheScreenEdges() {
        WeaponHudLayout layout = WeaponHudLayout.of(with(Location.TOP_RIGHT, 123, 50, 4, 4), 1920, 1080);
        TextBlock left = new TextBlock("RELOADING...", Anchor.LEFT, 0, 0, TextStyle.DEFAULT, true);
        TextBlock right = new TextBlock("RELOADING...", Anchor.RIGHT, 0, 0, TextStyle.DEFAULT, true);

        assertEquals(0, layout.notificationAnchorX(left), "left is the screen's left edge");
        assertEquals(1920, layout.notificationAnchorX(right), "right is the screen's right edge");
        assertEquals(0, WeaponHudLayout.anchorLeft(layout.notificationAnchorX(left), 40, 1.0, Anchor.LEFT),
                "drawn from the edge inwards");
        assertEquals(1880, WeaponHudLayout.anchorLeft(layout.notificationAnchorX(right), 40, 1.0, Anchor.RIGHT),
                "drawn up to the edge");
    }

    @Test
    void aNotificationIsCentredOnItsRenderedWidthAndSize() {
        WeaponHudLayout layout = WeaponHudLayout.of(with(Location.BOTTOM_LEFT, 123, 50, 4, 4), 1280, 720);
        int anchor = 640;
        // A bitmap font, a wide custom font and a narrow one: the centre must not depend on the width itself.
        int[] widths = {0, 7, 40, 137, 250};
        double[] sizes = {0.5, 1.0, 1.75, 2.0, 3.0};

        for (int width : widths) {
            for (double size : sizes) {
                int left = WeaponHudLayout.anchorLeft(anchor, width, size, Anchor.CENTER);
                double centre = left + width * size / 2.0;
                assertTrue(Math.abs(centre - anchor) <= 0.5, "width " + width + " at size " + size
                        + " centred at " + centre);
            }
        }
    }

    @Test
    void aScaledNotificationStillUsesTheScreenCentreWhenMeasuring() {
        // The notification is drawn scaled about its left edge, so the left edge the renderer picks must already account for
        // the configured size - otherwise a size 2.0 warning would sit half its width to the right.
        WeaponHudLayout layout = WeaponHudLayout.of(with(Location.BOTTOM_RIGHT, 123, 50, 4, 4), 1280, 720);
        TextBlock warning = new TextBlock("LOW ON AMMO", Anchor.CENTER, 0, 0, TextStyle.DEFAULT, true);

        int left = WeaponHudLayout.anchorLeft(layout.notificationAnchorX(warning), 60, 2.0, Anchor.CENTER);

        assertEquals(640 - 60, left, "the 60 pixel run is 120 wide at size 2, so it starts 60 left of centre");
        assertEquals(640 + 60, left + 60 * 2, "and ends 60 right of centre, i.e. centred on 640");
    }

    @Test
    void theNotificationAnchorFollowsTheGuiDimensionsAtEveryResolution() {
        TextBlock block = new TextBlock("LOW ON AMMO", Anchor.CENTER, 52, 34, TextStyle.DEFAULT, true);

        for (int[] area : GUI_AREAS) {
            WeaponHudLayout layout = WeaponHudLayout.of(with(Location.BOTTOM_RIGHT, 123, 50, 4, 4), area[0], area[1]);

            assertEquals(area[0] / 2 + 52, layout.notificationAnchorX(block), "x at " + area[0] + "x" + area[1]);
            assertEquals(area[1] / 2 + 34, layout.notificationAnchorY(block), "y at " + area[0] + "x" + area[1]);
        }
    }

    @Test
    void inertiaIsAFrameRateIndependentApproach() {
        assertEquals(100.0, WeaponHudLayout.approach(0.0, 100.0, 0.0, 0.016), 1.0E-9, "0 inertia snaps");

        // One 20th of a second at inertia 2.5 is one time constant, whatever the step size.
        double single = WeaponHudLayout.approach(0.0, 100.0, 2.5, 0.05);
        double stepped = 0.0;
        for (int frame = 0; frame < 10; frame++) {
            stepped = WeaponHudLayout.approach(stepped, 100.0, 2.5, 0.005);
        }
        assertEquals(single, stepped, 1.0, "10 frames of 5 ms settle like one frame of 50 ms");
        assertEquals(100.0 * (1.0 - Math.exp(-0.4)), single, 0.5,
                "the inertia is a time constant of inertia/20 s, so 50 ms covers 1-e^-0.4 of the way");

        // It never overshoots and always converges.
        double value = 0.0;
        for (int frame = 0; frame < 400; frame++) {
            value = WeaponHudLayout.approach(value, 100.0, 2.5, 0.016);
            assertTrue(value <= 100.0 + 1.0E-9);
        }
        assertEquals(100.0, value, 1.0E-9);
    }

    @Test
    void aMissingConfigurationFallsBackToTheDefaultsInsteadOfThrowing() {
        WeaponHudLayout layout = WeaponHudLayout.of(null, 1280, 720);

        assertEquals(WeaponHudConfig.DEFAULT_WIDTH, layout.width());
        assertEquals(1280 - WeaponHudConfig.DEFAULT_PADDING - WeaponHudConfig.DEFAULT_WIDTH, layout.x());
    }

    @Test
    void aTextureCoversTheRectangleAsEdgesNotAsASize() {
        // The regression this pins: GuiGraphicsExtractor.blit takes (x0, y0, x1, y1). Passing the HUD's width and height there
        // produced a rectangle whose right edge was left of its left edge, and the background and overlay were never visible.
        WeaponHudLayout layout = WeaponHudLayout.of(with(Location.BOTTOM_RIGHT, 123, 50, 4, 72), 1920, 1080);

        int[] edges = WeaponHudLayout.textureEdges(layout);

        assertEquals(layout.x(), edges[0]);
        assertEquals(layout.y(), edges[1]);
        assertEquals(layout.x() + 123, edges[2], "the third value is the right edge, not the width");
        assertEquals(layout.y() + 50, edges[3], "the fourth value is the bottom edge, not the height");
        assertTrue(edges[2] > edges[0] && edges[3] > edges[1], "the rectangle is never inverted");
        assertEquals(1793, edges[0]);
        assertEquals(958, edges[1]);
        assertEquals(1916, edges[2]);
        assertEquals(1008, edges[3]);
        assertTrue(edges[2] <= 1920 && edges[3] <= 1080, "and it stays on screen");
    }

    private static WeaponHudConfig with(Location location, int width, int height, int paddingX, int paddingY) {
        WeaponHudConfig base = WeaponHudConfig.defaults();
        return new WeaponHudConfig(base.enabled(), base.name(), base.id(), width, height, paddingX, paddingY,
                base.inertia(), location, base.background(), base.alphaLayer(), base.alphaOverlay(), base.reloading(),
                base.lowAmmo(),
                base.ammoCounter(), base.reserveAmmo(), base.fireMode(), base.fireModeLabels(), base.sourceName(),
                base.source());
    }

    // ---------------------------------------------------------------- GUI scale and resolution

    /** The resolutions the HUD is specified to work at, as GUI-scaled dimensions. */
    private static final int[][] GUI_AREAS = {
            {1280, 720}, {1600, 900}, {1920, 1080}, {2560, 1440}, {3440, 1440}, {3840, 2160},
            // the same monitors at a higher GUI scale, plus a tiny window and an ultrawide at scale 2
            {960, 540}, {640, 360}, {480, 270}, {1720, 720}, {320, 240},
            // a 3840x1200 display in fullscreen at GUI scale 1, i.e. the whole desktop as the GUI area
            {3840, 1200}};

    @Test
    void theHudSitsInTheSameLogicalCornerAtEveryGuiScale() {
        // One 1920x1080 window at Minecraft GUI scales 1, 2, 3 and 4: the GUI area divides by the scale, and the HUD keeps its
        // logical size and its padding-to-corner distance at every one of them.
        WeaponHudConfig config = with(Location.BOTTOM_RIGHT, 123, 50, 4, 4);

        for (int scale : new int[]{1, 2, 3, 4}) {
            int guiWidth = 1920 / scale;
            int guiHeight = 1080 / scale;
            WeaponHudLayout layout = WeaponHudLayout.of(config, guiWidth, guiHeight);

            assertEquals(guiWidth - 4 - 123, layout.x(), "scale " + scale);
            assertEquals(guiHeight - 4 - 50, layout.y(), "scale " + scale);
            assertEquals(123, layout.width(), "the HUD keeps its logical width at scale " + scale);
            assertEquals(50, layout.height(), "the HUD keeps its logical height at scale " + scale);
            assertTrue(layout.right() <= guiWidth && layout.bottom() <= guiHeight, "and stays on screen at scale " + scale);
        }
    }

    @Test
    void everyAnchorIsCorrectAtEveryResolution() {
        int padding = 4;
        for (int[] area : GUI_AREAS) {
            int screenWidth = area[0];
            int screenHeight = area[1];
            String where = screenWidth + "x" + screenHeight;

            WeaponHudLayout bottomRight = WeaponHudLayout.of(with(Location.BOTTOM_RIGHT, 123, 50, padding, padding),
                    screenWidth, screenHeight);
            assertEquals(screenWidth - padding - 123, bottomRight.x(), where);
            assertEquals(screenHeight - padding - 50, bottomRight.y(), where);

            WeaponHudLayout bottomLeft = WeaponHudLayout.of(with(Location.BOTTOM_LEFT, 123, 50, padding, padding),
                    screenWidth, screenHeight);
            assertEquals(padding, bottomLeft.x(), where);
            assertEquals(screenHeight - padding - 50, bottomLeft.y(), where);

            WeaponHudLayout topRight = WeaponHudLayout.of(with(Location.TOP_RIGHT, 123, 50, padding, padding),
                    screenWidth, screenHeight);
            assertEquals(screenWidth - padding - 123, topRight.x(), where);
            assertEquals(padding, topRight.y(), where);

            WeaponHudLayout topLeft = WeaponHudLayout.of(with(Location.TOP_LEFT, 123, 50, padding, padding),
                    screenWidth, screenHeight);
            assertEquals(padding, topLeft.x(), where);
            assertEquals(padding, topLeft.y(), where);

            for (WeaponHudLayout layout : new WeaponHudLayout[]{bottomRight, bottomLeft, topRight, topLeft}) {
                assertTrue(layout.x() >= 0 && layout.y() >= 0, "never off-screen at " + where);
                assertTrue(layout.right() <= screenWidth && layout.bottom() <= screenHeight,
                        "never clipped at " + where);
            }
        }
    }

    @Test
    void theHudKeepsItsAspectRatioAndNeverFillsTheScreen() {
        double expected = 123.0 / 50.0;

        for (int[] area : GUI_AREAS) {
            WeaponHudLayout layout = WeaponHudLayout.of(with(Location.BOTTOM_RIGHT, 123, 50, 4, 4), area[0], area[1]);

            assertEquals(expected, layout.width() / (double) layout.height(), 1.0E-9,
                    "aspect ratio at " + area[0] + "x" + area[1]);
            assertEquals(123, layout.width(), "the configured width is the drawn width");
            assertEquals(50, layout.height(), "the configured height is the drawn height");
            assertTrue(layout.width() < area[0], "the HUD is never stretched to the screen width");
            assertTrue(layout.height() < area[1], "the HUD is never stretched to the screen height");
        }
    }

    @Test
    void aHudThatDoesNotFitTheGuiAreaIsPinnedOnScreen() {
        // A GUI scale so high (or a window so small) that the HUD cannot fit: it is pinned to the origin instead of being drawn
        // partly - or completely - outside the screen.
        for (Location location : Location.values()) {
            WeaponHudLayout layout = WeaponHudLayout.of(with(location, 400, 300, 4, 4), 320, 240);

            assertEquals(0, layout.x(), location.key());
            assertEquals(0, layout.y(), location.key());
            assertTrue(layout.right() > 0 && layout.bottom() > 0, "something is still drawn at " + location.key());
        }
    }

    @Test
    void aHudThatAlmostDoesNotFitKeepsItsConfiguredPadding() {
        // 123 + 4 + 4 = 131 wide and 50 + 4 + 4 = 58 tall: the tightest GUI area that still fits the shipped HUD.
        WeaponHudLayout layout = WeaponHudLayout.of(with(Location.BOTTOM_RIGHT, 123, 50, 4, 4), 131, 58);

        assertEquals(4, layout.x(), "the padding is preserved when the HUD fits exactly");
        assertEquals(4, layout.y());
        assertEquals(131 - 4, layout.right(), "the HUD ends its configured padding short of the right edge");
        assertEquals(58 - 4, layout.bottom(), "and its configured padding above the bottom edge");
    }

    @Test
    void differentHudSizesAndPaddingsPlaceAsConfigured() {
        int[][] cases = {
                // width, height, paddingX, paddingY, expected x at 1920x1080 bottom right, expected y
                {123, 50, 4, 4, 1793, 1026},
                {123, 50, 0, 0, 1797, 1030},
                {96, 28, 10, 12, 1814, 1040},
                {200, 80, 20, 30, 1700, 970},
        };
        for (int[] testCase : cases) {
            WeaponHudLayout layout = WeaponHudLayout.of(
                    with(Location.BOTTOM_RIGHT, testCase[0], testCase[1], testCase[2], testCase[3]), 1920, 1080);

            assertEquals(testCase[4], layout.x(), testCase[0] + "x" + testCase[1]);
            assertEquals(testCase[5], layout.y(), testCase[0] + "x" + testCase[1]);
            assertEquals(testCase[0], layout.width());
            assertEquals(testCase[1], layout.height());
        }
    }

    @Test
    void elementsKeepTheirOffsetsAtEveryAnchorAndResolution() {
        // The same document offsets must mean the same thing relative to the HUD wherever the HUD is placed: that is what keeps
        // the numbers on the background art at every GUI scale. (Notifications are the exception: they anchor on the screen.)
        Element ammo = new Element(true, 8, 8, 1.75, 0xFFFFFFFF, 0, 0, "default", false, false, false, true, false,
                false, true);

        for (int[] area : GUI_AREAS) {
            for (Location location : Location.values()) {
                WeaponHudLayout layout = WeaponHudLayout.of(with(location, 123, 50, 4, 4), area[0], area[1]);

                assertEquals(layout.x() + 8, layout.elementX(ammo), location.key() + " at " + area[0]);
                assertEquals(layout.y() + 8, layout.elementY(ammo), location.key() + " at " + area[0]);
            }
        }
    }

    @Test
    void theTextureRectangleIsAlwaysTheHudRectangle() {
        for (int[] area : GUI_AREAS) {
            for (Location location : Location.values()) {
                WeaponHudLayout layout = WeaponHudLayout.of(with(location, 123, 50, 4, 4), area[0], area[1]);
                int[] edges = WeaponHudLayout.textureEdges(layout);

                assertEquals(layout.x(), edges[0], location.key() + " at " + area[0]);
                assertEquals(layout.y(), edges[1], location.key() + " at " + area[0]);
                assertEquals(123, edges[2] - edges[0], "the background spans the configured width");
                assertEquals(50, edges[3] - edges[1], "the background spans the configured height");
                assertTrue(edges[2] > edges[0] && edges[3] > edges[1], "never inverted");
            }
        }
    }

    @Test
    void shiftingMovesTheWholeRectangleAndEverythingInIt() {
        // This is how inertia displaces the HUD: the anchor stays the document's, the offset is added on top, and the
        // background, the alpha layer and every element move with the same numbers.
        WeaponHudLayout layout = WeaponHudLayout.of(with(Location.BOTTOM_RIGHT, 123, 50, 4, 4), 1920, 1080);
        Element ammo = new Element(true, 8, 8, 1.75, 100, 0xFFFFFFFF, 0, 0, "default", false, false, false, true,
                false, false, true);

        WeaponHudLayout moved = layout.shifted(-3, 7);
        int[] edges = WeaponHudLayout.textureEdges(moved);

        assertEquals(layout.x() - 3, moved.x());
        assertEquals(layout.y() + 7, moved.y());
        assertEquals(123, moved.width(), "the size never changes");
        assertEquals(50, moved.height());
        assertEquals(moved.x(), edges[0]);
        assertEquals(moved.x() + 123, edges[2]);
        assertEquals(moved.y(), edges[1]);
        assertEquals(moved.y() + 50, edges[3]);
        assertEquals(layout.elementX(ammo) - 3, moved.elementX(ammo));
        assertEquals(layout.elementY(ammo) + 7, moved.elementY(ammo));
        WeaponHudLayout untouched = WeaponHudLayout.of(with(Location.BOTTOM_RIGHT, 123, 50, 4, 4), 1920, 1080);
        assertEquals(untouched.x(), layout.x(), "and the original is untouched");
        assertEquals(untouched.y(), layout.y());
    }

    @Test
    void shiftingByNothingIsTheSameRectangle() {
        WeaponHudLayout layout = WeaponHudLayout.of(with(Location.TOP_LEFT, 123, 50, 4, 4), 1280, 720);

        assertSame(layout, layout.shifted(0, 0));
    }

    @Test
    void aShiftedHudIsPulledBackOnScreen() {
        WeaponHudLayout layout = WeaponHudLayout.of(with(Location.BOTTOM_RIGHT, 123, 50, 4, 4), 960, 540);

        WeaponHudLayout pushedOut = layout.shifted(40, 40);
        WeaponHudLayout pulledBack = pushedOut.clamped();

        assertEquals(960, pulledBack.right(), "pulled back until its right edge is on the screen again");
        assertEquals(540, pulledBack.bottom());
        assertTrue(pulledBack.x() >= 0 && pulledBack.y() >= 0);
    }

    @Test
    void clampingIsANoOpWhenTheHudAlreadyFits() {
        WeaponHudLayout layout = WeaponHudLayout.of(with(Location.BOTTOM_RIGHT, 123, 50, 4, 4), 1920, 1080);

        assertSame(layout, layout.clamped());
        WeaponHudLayout shifted = layout.shifted(4, 4);
        assertSame(shifted, shifted.clamped(), "a shift the padding absorbs is not pulled back");
    }
}
