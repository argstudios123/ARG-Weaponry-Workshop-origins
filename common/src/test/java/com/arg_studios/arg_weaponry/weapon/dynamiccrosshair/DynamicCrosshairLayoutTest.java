package com.arg_studios.arg_weaponry.weapon.dynamiccrosshair;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Placement of the dynamic crosshair: the dot never moves, the arms sit around it, and the atlas cells match the sheet.
 */
class DynamicCrosshairLayoutTest {

    private static final int CENTRE_X = 213;
    private static final int CENTRE_Y = 120;

    @Test
    void theCentreDotIsFixedAtTheScreenCentre() {
        DynamicCrosshairLayout.Rect idle = DynamicCrosshairLayout.dot(CENTRE_X, CENTRE_Y);
        DynamicCrosshairLayout.Rect expanded = DynamicCrosshairLayout.arm(DynamicCrosshairAtlas.Region.DOT, CENTRE_X,
                CENTRE_Y, 40.0D);

        assertEquals(idle, expanded, "the dot must not move with the expansion");
        assertEquals(idle, DynamicCrosshairLayout.dot(CENTRE_X, CENTRE_Y));
        // Centred: the rectangle surrounds the centre by half its size on each side.
        assertEquals(CENTRE_X - idle.width() / 2, idle.x0());
        assertEquals(CENTRE_Y - idle.height() / 2, idle.y0());
        assertEquals(CENTRE_X + (idle.width() - idle.width() / 2), idle.x1());
        assertEquals(CENTRE_Y + (idle.height() - idle.height() / 2), idle.y1());
    }

    @Test
    void theArmsSitAroundTheDotAtTheIdleGap() {
        int gap = DynamicCrosshairLayout.gap(0.0D);
        assertEquals(Math.round(DynamicCrosshairDefaults.IDLE_GAP), gap);

        DynamicCrosshairLayout.Rect top = DynamicCrosshairLayout.arm(DynamicCrosshairAtlas.Region.TOP, CENTRE_X,
                CENTRE_Y, 0.0D);
        DynamicCrosshairLayout.Rect bottom = DynamicCrosshairLayout.arm(DynamicCrosshairAtlas.Region.BOTTOM, CENTRE_X,
                CENTRE_Y, 0.0D);
        DynamicCrosshairLayout.Rect left = DynamicCrosshairLayout.arm(DynamicCrosshairAtlas.Region.LEFT, CENTRE_X,
                CENTRE_Y, 0.0D);
        DynamicCrosshairLayout.Rect right = DynamicCrosshairLayout.arm(DynamicCrosshairAtlas.Region.RIGHT, CENTRE_X,
                CENTRE_Y, 0.0D);

        assertEquals(CENTRE_Y - gap, top.y1());
        assertEquals(CENTRE_Y + gap, bottom.y0());
        assertEquals(CENTRE_X - gap, left.x1());
        assertEquals(CENTRE_X + gap, right.x0());

        int length = Math.round(DynamicCrosshairDefaults.ARM_LENGTH);
        assertEquals(top.y1() - top.y0(), length);
        assertEquals(bottom.y1() - bottom.y0(), length);
        assertEquals(left.x1() - left.x0(), length);
        assertEquals(right.x1() - right.x0(), length);
    }

    @Test
    void theArmsAreSymmetricAndIdenticallySized() {
        DynamicCrosshairLayout.Rect top = DynamicCrosshairLayout.arm(DynamicCrosshairAtlas.Region.TOP, CENTRE_X,
                CENTRE_Y, 5.0D);
        DynamicCrosshairLayout.Rect bottom = DynamicCrosshairLayout.arm(DynamicCrosshairAtlas.Region.BOTTOM, CENTRE_X,
                CENTRE_Y, 5.0D);
        DynamicCrosshairLayout.Rect left = DynamicCrosshairLayout.arm(DynamicCrosshairAtlas.Region.LEFT, CENTRE_X,
                CENTRE_Y, 5.0D);
        DynamicCrosshairLayout.Rect right = DynamicCrosshairLayout.arm(DynamicCrosshairAtlas.Region.RIGHT, CENTRE_X,
                CENTRE_Y, 5.0D);

        assertEquals(top.width(), bottom.width());
        assertEquals(left.height(), right.height());
        assertEquals(top.height(), left.width());
        assertEquals(CENTRE_Y - top.y0(), bottom.y1() - CENTRE_Y);
        assertEquals(CENTRE_X - left.x0(), right.x1() - CENTRE_X);
        assertEquals(CENTRE_X - top.x0(), top.x1() - CENTRE_X + 0);
    }

    @Test
    void theGapGrowsWithTheExpansionAndStaysCentred() {
        int idle = DynamicCrosshairLayout.gap(0.0D);
        int moving = DynamicCrosshairLayout.gap(4.0D);
        int sprinting = DynamicCrosshairLayout.gap(9.0D);

        assertTrue(moving > idle);
        assertTrue(sprinting > moving);

        DynamicCrosshairLayout.Rect expandedTop = DynamicCrosshairLayout.arm(DynamicCrosshairAtlas.Region.TOP,
                CENTRE_X, CENTRE_Y, 9.0D);
        assertEquals(CENTRE_X, expandedTop.x0() + expandedTop.width() / 2,
                "an arm stays centred on the crosshair's vertical axis");
    }

    @Test
    void theExactGapKeepsTheFractionTheArmsAreDrawnAt() {
        assertEquals(DynamicCrosshairDefaults.IDLE_GAP, DynamicCrosshairLayout.gapExact(0.0D), 1.0E-9D);
        assertEquals(DynamicCrosshairDefaults.IDLE_GAP + 2.4D, DynamicCrosshairLayout.gapExact(2.4D), 1.0E-9D);
        assertEquals(Math.round(DynamicCrosshairDefaults.IDLE_GAP + 2.4D), DynamicCrosshairLayout.gap(2.4D));

        double previous = DynamicCrosshairLayout.gapExact(0.0D);
        for (double expansion = 0.0D; expansion < 12.0D; expansion += 0.1D) {
            double exact = DynamicCrosshairLayout.gapExact(expansion);
            assertTrue(exact >= previous, "the exact gap must grow with the expansion");
            assertTrue(Math.abs(exact - DynamicCrosshairLayout.gap(expansion)) <= 0.5D,
                    "the drawn gap may only differ from the exact gap by the rounding remainder");
            previous = exact;
        }
        assertEquals(DynamicCrosshairDefaults.IDLE_GAP, DynamicCrosshairLayout.gapExact(Double.NaN), 1.0E-9D,
                "a non-finite expansion must fall back to the idle gap");
        assertEquals(DynamicCrosshairDefaults.IDLE_GAP, DynamicCrosshairLayout.gapExact(-5.0D), 1.0E-9D,
                "the arms must never cross the dot");
    }

    @Test
    void armsPlacedAtAGivenGapSitAroundTheDot() {
        int gap = DynamicCrosshairLayout.gap(6.0D);
        DynamicCrosshairLayout.Rect top = DynamicCrosshairLayout.armAtGap(DynamicCrosshairAtlas.Region.TOP, CENTRE_X,
                CENTRE_Y, gap);
        DynamicCrosshairLayout.Rect bottom = DynamicCrosshairLayout.armAtGap(DynamicCrosshairAtlas.Region.BOTTOM,
                CENTRE_X, CENTRE_Y, gap);
        DynamicCrosshairLayout.Rect left = DynamicCrosshairLayout.armAtGap(DynamicCrosshairAtlas.Region.LEFT, CENTRE_X,
                CENTRE_Y, gap);
        DynamicCrosshairLayout.Rect right = DynamicCrosshairLayout.armAtGap(DynamicCrosshairAtlas.Region.RIGHT,
                CENTRE_X, CENTRE_Y, gap);

        assertEquals(CENTRE_Y - gap, top.y1());
        assertEquals(CENTRE_Y + gap, bottom.y0());
        assertEquals(CENTRE_X - gap, left.x1());
        assertEquals(CENTRE_X + gap, right.x0());
        assertEquals(top, DynamicCrosshairLayout.arm(DynamicCrosshairAtlas.Region.TOP, CENTRE_X, CENTRE_Y, 6.0D),
                "placing an arm by expansion or by its rounded gap must agree");
        assertEquals(DynamicCrosshairLayout.dot(CENTRE_X, CENTRE_Y),
                DynamicCrosshairLayout.armAtGap(DynamicCrosshairAtlas.Region.DOT, CENTRE_X, CENTRE_Y, gap));
    }

    @Test
    void theAtlasCellsAreInsideTheSheetAndDoNotOverlap() {
        DynamicCrosshairAtlas.Cell[] cells = new DynamicCrosshairAtlas.Cell[DynamicCrosshairAtlas.Region.values().length];
        int index = 0;
        for (DynamicCrosshairAtlas.Region region : DynamicCrosshairAtlas.Region.values()) {
            DynamicCrosshairAtlas.Cell cell = DynamicCrosshairAtlas.cell(region);
            cells[index++] = cell;
            assertTrue(cell.x0() >= 0 && cell.y0() >= 0);
            assertTrue(cell.x1() <= DynamicCrosshairAtlas.SIZE && cell.y1() <= DynamicCrosshairAtlas.SIZE);
            assertTrue(cell.u0() >= 0.0F && cell.u1() <= 1.0F && cell.v0() >= 0.0F && cell.v1() <= 1.0F);
            assertTrue(cell.width() > 0 && cell.height() > 0);
        }
        for (int first = 0; first < cells.length; first++) {
            for (int second = first + 1; second < cells.length; second++) {
                assertTrue(!overlaps(cells[first], cells[second]),
                        "atlas cells must not overlap: " + cells[first] + " and " + cells[second]);
            }
        }
    }

    @Test
    void theCentreDotCellIsCentredOnTheSheet() {
        DynamicCrosshairAtlas.Cell dot = DynamicCrosshairAtlas.cell(DynamicCrosshairAtlas.Region.DOT);
        int middle = DynamicCrosshairAtlas.SIZE / 2;

        assertEquals(middle, dot.x0() + dot.width() / 2);
        assertEquals(middle, dot.y0() + dot.height() / 2);
    }

    private static boolean overlaps(DynamicCrosshairAtlas.Cell first, DynamicCrosshairAtlas.Cell second) {
        return first.x0() < second.x1() && second.x0() < first.x1()
                && first.y0() < second.y1() && second.y0() < first.y1();
    }
}
