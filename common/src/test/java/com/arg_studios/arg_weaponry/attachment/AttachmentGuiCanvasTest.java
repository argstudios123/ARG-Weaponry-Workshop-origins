package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentGuiCanvas;
import com.arg_studios.arg_weaponry.attachment.client.gui.layout.AttachmentPanelLayout;
import com.arg_studios.arg_weaponry.attachment.client.gui.layout.Rect;
import org.junit.jupiter.api.Test;

/**
 * The interface's virtual canvas: one design, one transform, one inverse for the pointer.
 *
 * <p>These are the properties that make the scale slider a zoom instead of a re-layout, and that make a click land on the
 * element it is drawn on at every scale.</p>
 */
class AttachmentGuiCanvasTest {

    private static final int[][] WINDOWS = {{854, 480}, {960, 540}, {1280, 720}, {1920, 1080}, {2560, 1440}};

    @Test
    void theDesignCanvasFollowsTheWindowShapeButNeverTheScale() {
        for (int[] window : WINDOWS) {
            AttachmentGuiCanvas canvas = AttachmentGuiCanvas.of(window[0], window[1]);
            assertEquals(AttachmentGuiCanvas.DESIGN_HEIGHT, canvas.designHeight(),
                    "the design height is the reference height, whatever the window or the scale");
            assertTrue(canvas.designWidth() >= AttachmentGuiCanvas.MIN_DESIGN_WIDTH);
            assertTrue(canvas.designWidth() <= AttachmentGuiCanvas.MAX_DESIGN_WIDTH);
        }
        // A 16:9 window always produces the reference canvas, at any resolution.
        assertEquals(960, AttachmentGuiCanvas.of(1920, 1080).designWidth());
        assertEquals(960, AttachmentGuiCanvas.of(2560, 1440).designWidth());
        assertTrue(Math.abs(AttachmentGuiCanvas.of(854, 480).designWidth() - 960) <= 2,
                "a near-16:9 window produces the same canvas up to rounding");
        // The same window always produces the same canvas: the scale is not an input here.
        assertEquals(AttachmentGuiCanvas.of(1280, 720), AttachmentGuiCanvas.of(1280, 720));
    }

    @Test
    void oneCompositionIsDrawnAtEveryScale() {
        // The layout only ever sees the design canvas, so its rectangles are identical for every requested scale. That is
        // the whole point: the design cannot distort when the player zooms.
        for (int[] window : WINDOWS) {
            AttachmentGuiCanvas canvas = AttachmentGuiCanvas.of(window[0], window[1]);
            AttachmentPanelLayout layout = AttachmentPanelLayout.of(canvas.designWidth(), canvas.designHeight());
            for (float requested : new float[] {0.5F, 0.75F, 1.0F, 1.25F, 1.5F, 2.5F}) {
                float render = canvas.renderScale(window[0], window[1], requested);
                assertTrue(render > 0.0F);
                Rect panel = layout.panel();
                // The composition's proportions are untouched by the factor: same rectangles, scaled by one number.
                assertEquals(layout.header().x() * render, panel.x() * render, 0.001F);
                assertEquals(panel.width() * render, layout.controls().width() * render, 0.001F);
            }
        }
    }

    @Test
    void theRenderFactorNeverLetsTheCanvasLeaveTheWindow() {
        for (int[] window : WINDOWS) {
            AttachmentGuiCanvas canvas = AttachmentGuiCanvas.of(window[0], window[1]);
            AttachmentPanelLayout layout = AttachmentPanelLayout.of(canvas.designWidth(), canvas.designHeight());
            float fit = canvas.fit(window[0], window[1]);
            for (float requested : new float[] {0.5F, 1.0F, 1.5F, 2.5F, 10.0F}) {
                float render = canvas.renderScale(window[0], window[1], requested);
                assertTrue(render <= fit + 0.001F, "a request larger than the window is clamped to the fit factor");
                assertTrue(layout.panel().right() * render <= window[0] + 0.5F,
                        "the interface fits the width at " + render + " on " + window[0]);
                assertTrue(layout.controls().bottom() * render <= window[1] + 0.5F,
                        "the interface fits the height at " + render + " on " + window[1]);
            }
        }
    }

    @Test
    void theCanvasExactlyCoversTheWindowAtTheFitFactor() {
        for (int[] window : WINDOWS) {
            AttachmentGuiCanvas canvas = AttachmentGuiCanvas.of(window[0], window[1]);
            float fit = canvas.fit(window[0], window[1]);
            float width = canvas.designWidth() * fit;
            float height = canvas.designHeight() * fit;
            assertEquals(Math.min(window[0], window[1] * (float) canvas.designWidth() / canvas.designHeight()),
                    Math.min(width, height * (float) canvas.designWidth() / canvas.designHeight()), 1.5F,
                    "at the fit factor the canvas covers the window's limiting dimension");
        }
    }

    @Test
    void thePointerMappingIsTheExactInverseOfTheRenderTransform() {
        for (int[] window : WINDOWS) {
            AttachmentGuiCanvas canvas = AttachmentGuiCanvas.of(window[0], window[1]);
            for (float scale : new float[] {0.5F, 0.9F, 1.0F, 1.37F, 2.0F}) {
                float render = canvas.renderScale(window[0], window[1], scale);
                for (int screen : new int[] {0, 7, 63, 128, 379, 590, 854}) {
                    int design = canvas.toDesign(screen, render);
                    assertEquals(screen, Math.round(design * render), 1,
                            "a click maps back onto the pixel it was drawn on (" + screen + " @ " + render + ")");
                }
            }
        }
    }

    @Test
    void aWindowTooSmallForTheInterfaceShrinksItInsteadOfClipping() {
        AttachmentGuiCanvas canvas = AttachmentGuiCanvas.of(320, 200);
        float render = canvas.renderScale(320, 200, 2.5F);
        assertTrue(render < 0.5F, "a tiny window forces a small factor");
        assertTrue(render >= AttachmentGuiCanvas.MIN_RENDER_SCALE);
        assertTrue(AttachmentPanelLayout.of(canvas.designWidth(), canvas.designHeight()).panel().right() * render
                <= 320 + 0.5F);
    }
}
