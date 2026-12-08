package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentGuiCanvas;
import com.arg_studios.arg_weaponry.attachment.client.gui.layout.AttachmentPanelLayout;
import com.arg_studios.arg_weaponry.attachment.client.gui.layout.Rect;
import org.junit.jupiter.api.Test;

/**
 * The component scale: it is an input of the layout, so the components resize inside the composition, and it composes with
 * the global zoom without either setting touching the other.
 */
class AttachmentElementScaleTest {

    private static final int CANVAS_WIDTH = 960;
    private static final int CANVAS_HEIGHT = AttachmentGuiCanvas.DESIGN_HEIGHT;
    private static final float SMALL = 0.75F;
    private static final float REFERENCE = 1.0F;
    private static final float LARGE = 1.25F;

    @Test
    void theReferenceCompositionIsUntouchedAtOneHundredPercent() {
        AttachmentPanelLayout reference = AttachmentPanelLayout.of(CANVAS_WIDTH, CANVAS_HEIGHT);
        AttachmentPanelLayout explicit = AttachmentPanelLayout.of(CANVAS_WIDTH, CANVAS_HEIGHT, REFERENCE);

        assertEquals(reference.header(), explicit.header());
        assertEquals(reference.slots(), explicit.slots());
        assertEquals(reference.nav(), explicit.nav());
        assertEquals(reference.options(), explicit.options());
        assertEquals(reference.details(), explicit.details());
        assertEquals(reference.controls(), explicit.controls());
        assertEquals(reference.weaponSelector(), explicit.weaponSelector());
        assertEquals(reference.slotRowHeight(), explicit.slotRowHeight());
        assertEquals(reference.optionRowHeight(), explicit.optionRowHeight());
        assertEquals(reference.padding(), explicit.padding());
        assertEquals(reference.titleHeight(), explicit.titleHeight());
    }

    @Test
    void theComponentsResizeWithTheElementScale() {
        AttachmentPanelLayout small = AttachmentPanelLayout.of(CANVAS_WIDTH, CANVAS_HEIGHT, SMALL);
        AttachmentPanelLayout reference = AttachmentPanelLayout.of(CANVAS_WIDTH, CANVAS_HEIGHT, REFERENCE);
        AttachmentPanelLayout large = AttachmentPanelLayout.of(CANVAS_WIDTH, CANVAS_HEIGHT, LARGE);

        for (AttachmentPanelLayout layout : new AttachmentPanelLayout[] {small, reference, large}) {
            assertTrue(layout.header().height() > 0 && layout.controls().height() > 0);
            assertTrue(layout.slotRowHeight() > 0 && layout.optionRowHeight() > 0);
            assertTrue(layout.padding() > 0 && layout.titleHeight() > 0);
        }
        assertTrue(small.header().height() < reference.header().height(), "a smaller element scale gives a slimmer bar");
        assertTrue(large.header().height() > reference.header().height(), "a larger one gives a taller bar");
        assertTrue(small.slotRowHeight() < reference.slotRowHeight());
        assertTrue(large.slotRowHeight() > reference.slotRowHeight());
        assertTrue(small.optionRowHeight() < reference.optionRowHeight());
        assertTrue(large.optionRowHeight() > reference.optionRowHeight());
        assertTrue(small.padding() <= reference.padding());
        assertTrue(large.padding() >= reference.padding());
        assertTrue(small.titleHeight() <= reference.titleHeight());
        assertTrue(large.titleHeight() >= reference.titleHeight());
        assertTrue(small.controls().height() < reference.controls().height());
        assertTrue(large.controls().height() > reference.controls().height());
    }

    @Test
    void theScaleChangesTheComponentsProportionally() {
        AttachmentPanelLayout reference = AttachmentPanelLayout.of(CANVAS_WIDTH, CANVAS_HEIGHT, REFERENCE);
        AttachmentPanelLayout large = AttachmentPanelLayout.of(CANVAS_WIDTH, CANVAS_HEIGHT, LARGE);
        float ratio = large.header().height() / (float) reference.header().height();

        assertEquals(1.25F, ratio, 0.08F, "the header grows with the factor");
        assertEquals(1.25F, large.controls().height() / (float) reference.controls().height(), 0.12F);
        assertEquals(1.25F, large.slotRowHeight() / (float) reference.slotRowHeight(), 0.14F);
        assertEquals(1.25F, large.optionRowHeight() / (float) reference.optionRowHeight(), 0.14F);
        // The panel itself also grows, but it can never eat the weapon's half of the canvas.
        assertTrue(large.panel().width() > reference.panel().width());
        assertTrue(large.panel().right() <= CANVAS_WIDTH * AttachmentPanelLayout.ELEMENT_WIDTH_CAP + 1);
    }

    @Test
    void everyCompositionStaysInsideItsOwnRegionsAtEveryElementScale() {
        for (float scale : new float[] {SMALL, REFERENCE, LARGE}) {
            AttachmentPanelLayout layout = AttachmentPanelLayout.of(CANVAS_WIDTH, CANVAS_HEIGHT, scale);
            Rect slotRows = layout.slotRows();
            Rect optionRows = layout.optionRows();

            assertTrue(layout.header().bottom() <= layout.slots().y(), "bars and columns never overlap: " + scale);
            assertTrue(layout.slots().right() <= layout.nav().x(), "the columns never overlap: " + scale);
            assertTrue(layout.nav().bottom() <= layout.options().y(), "nav above options: " + scale);
            assertTrue(optionRows.bottom() <= layout.details().y(), "cards above the details box: " + scale);
            assertTrue(layout.details().bottom() <= layout.controls().y(), "details above the control bar: " + scale);
            assertTrue(slotRows.bottom() <= layout.slots().bottom(), "slot cards inside their column: " + scale);
            assertTrue(slotRows.right() <= layout.slots().right());
            assertTrue(optionRows.right() <= layout.options().right());
            assertTrue(layout.controls().bottom() <= CANVAS_HEIGHT, "the bar stays on the canvas: " + scale);
            assertTrue(layout.weaponSelector().right() <= CANVAS_WIDTH);
            assertTrue(slotRows.rowCapacity(layout.slotRowHeight()) >= 1,
                    "a slot card always fits its column: " + scale);
            assertTrue(optionRows.rowCapacity(layout.optionRowHeight()) >= 1,
                    "an option card always fits its section: " + scale);
        }
    }

    @Test
    void theTwoScalesCompose() {
        // Final geometry = design(element scale) x global factor. The five combinations the brief asks for must all stay
        // inside their window, and the composition must keep its proportions.
        int[][] windows = {{854, 480}, {960, 540}, {1280, 720}, {1920, 1080}};
        float[] elementScales = {SMALL, REFERENCE, LARGE};
        float[] globalScales = {0.5F, 1.0F, 2.5F};
        for (int[] window : windows) {
            AttachmentGuiCanvas canvas = AttachmentGuiCanvas.of(window[0], window[1]);
            for (float element : elementScales) {
                AttachmentPanelLayout layout = AttachmentPanelLayout.of(canvas.designWidth(),
                        canvas.designHeight(), element);
                for (float global : globalScales) {
                    float render = canvas.renderScale(window[0], window[1], global);
                    assertTrue(layout.panel().right() * render <= window[0] + 0.5F,
                            "element " + element + " + global " + global + " fits " + window[0]);
                    assertTrue(layout.controls().bottom() * render <= window[1] + 0.5F,
                            "element " + element + " + global " + global + " fits " + window[1]);
                    assertTrue(layout.panel().width() * render <= window[0] * 0.72F + 0.5F,
                            "the weapon stays visible at element " + element + " + global " + global);
                }
            }
        }
    }

    @Test
    void everyCardStillFitsInsideTheCompositionAtEveryWindowAndScale() {
        // The element scale changes the layout, so the extremes have to hold on small windows too: no overlap, and at least
        // one card of each kind always fits.
        int[][] windows = {{320, 200}, {854, 480}, {960, 540}, {1280, 720}, {1920, 1080}};
        for (int[] window : windows) {
            AttachmentGuiCanvas canvas = AttachmentGuiCanvas.of(window[0], window[1]);
            for (float element : new float[] {SMALL, REFERENCE, LARGE}) {
                AttachmentPanelLayout layout = AttachmentPanelLayout.of(canvas.designWidth(),
                        canvas.designHeight(), element);
                String where = window[0] + "x" + window[1] + " at " + element;

                assertTrue(layout.details().height() > 0, "the details box keeps a size: " + where);
                assertTrue(layout.details().width() > 0, "the preview keeps a width: " + where);
                assertTrue(layout.slotRows().height() > 0, "the slot column keeps its rows area: " + where);
                assertTrue(layout.optionRows().height() > 0, "the option section keeps its rows area: " + where);
                assertTrue(layout.slotRows().rowCapacity(layout.slotRowHeight()) >= 1,
                        "at least one slot card fits: " + where);
                assertTrue(layout.optionRows().rowCapacity(layout.optionRowHeight()) >= 1,
                        "at least one option card fits: " + where);
                assertTrue(layout.options().bottom() <= layout.details().y(), "cards above the details box: " + where);
                assertTrue(layout.details().bottom() <= layout.controls().y(), "details above the bar: " + where);
                assertTrue(layout.slots().bottom() <= layout.controls().y(), "the column stops at the bar: " + where);
                assertTrue(layout.nav().right() <= layout.header().right() + 1, "nav inside the block: " + where);
            }
        }
    }

    @Test
    void thePointerStillLandsOnTheDrawnGeometry() {
        int[] window = {1280, 720};
        AttachmentGuiCanvas canvas = AttachmentGuiCanvas.of(window[0], window[1]);
        for (float element : new float[] {SMALL, REFERENCE, LARGE}) {
            AttachmentPanelLayout layout = AttachmentPanelLayout.of(canvas.designWidth(), canvas.designHeight(),
                    element);
            for (float global : new float[] {0.6F, 1.0F, 1.5F}) {
                float render = canvas.renderScale(window[0], window[1], global);
                Rect firstSlot = layout.slotRows().row(layout.slotRowHeight(), 0);
                int screenX = Math.round((firstSlot.x() + firstSlot.width() / 2) * render);
                int screenY = Math.round((firstSlot.y() + firstSlot.height() / 2) * render);

                int designX = canvas.toDesign(screenX, render);
                int designY = canvas.toDesign(screenY, render);
                assertTrue(firstSlot.contains(designX, designY),
                        "the middle of a slot card is still the middle of that card (element " + element + ", global "
                                + global + ")");
            }
        }
    }
}
