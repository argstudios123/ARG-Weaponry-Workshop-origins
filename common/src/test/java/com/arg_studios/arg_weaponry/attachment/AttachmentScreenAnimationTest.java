package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentScreenAnimation;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentScreenAnimation.Phase;
import org.junit.jupiter.api.Test;

/**
 * The attachment screen's open and close transition: its timing, its curves, its idempotency and the input gate that keeps
 * a dismissed screen from acting on one more key press.
 */
class AttachmentScreenAnimationTest {

    @Test
    void bothTransitionsSitInsideTheRequestedWindow() {
        assertTrue(AttachmentScreenAnimation.OPEN_SECONDS >= 0.150D, "the opening is not a blink");
        assertTrue(AttachmentScreenAnimation.OPEN_SECONDS <= 0.220D, "the opening is not a drag");
        assertTrue(AttachmentScreenAnimation.CLOSE_SECONDS >= 0.150D, "the closing is not a blink");
        assertTrue(AttachmentScreenAnimation.CLOSE_SECONDS <= 0.220D, "the closing is not a drag");
    }

    @Test
    void aNewTransitionStartsInvisibleAndEndsFullyOpen() {
        AttachmentScreenAnimation animation = AttachmentScreenAnimation.opening();
        assertEquals(Phase.OPENING, animation.phase());
        assertEquals(0.0F, animation.alpha(), 1.0E-6F);

        animation.advance(AttachmentScreenAnimation.OPEN_SECONDS / 2.0D);
        float half = animation.alpha();
        assertTrue(half > 0.5F, "the ease-out curve is ahead of linear at the halfway point (" + half + ")");
        assertTrue(half < 1.0F);

        animation.advance(AttachmentScreenAnimation.OPEN_SECONDS);
        assertEquals(Phase.OPEN, animation.phase());
        assertEquals(1.0F, animation.alpha(), 1.0E-6F);
        assertEquals(0.0F, animation.offsetY(), 1.0E-6F, "a finished opening has settled");
    }

    @Test
    void theOpeningCurveOnlyEverGrows() {
        AttachmentScreenAnimation animation = AttachmentScreenAnimation.opening();
        float previous = -1.0F;
        for (int frame = 0; frame < 40; frame++) {
            animation.advance(0.005D);
            float alpha = animation.alpha();
            assertTrue(alpha >= previous, "alpha never goes backwards while opening");
            previous = alpha;
        }
        assertEquals(1.0F, previous, 1.0E-6F);
    }

    @Test
    void closingIsIdempotentSoItsCueCanOnlyPlayOnce() {
        AttachmentScreenAnimation animation = AttachmentScreenAnimation.open();
        assertTrue(animation.close(), "the first close request starts the transition");
        assertFalse(animation.close(), "a second request does nothing");
        assertTrue(animation.closing());
        assertFalse(animation.acceptsInput(), "a closing screen takes no input");

        animation.advance(AttachmentScreenAnimation.CLOSE_SECONDS);
        assertTrue(animation.finished());
        assertEquals(0.0F, animation.alpha(), 1.0E-6F);
        assertFalse(animation.close(), "and a finished transition cannot be restarted");
    }

    @Test
    void aCloseRequestedDuringTheOpeningStillFinishesAsAClosedScreen() {
        AttachmentScreenAnimation animation = AttachmentScreenAnimation.opening();
        animation.advance(0.05D);
        assertTrue(animation.close(), "closing mid-open is allowed");
        animation.advance(AttachmentScreenAnimation.CLOSE_SECONDS);
        assertEquals(Phase.CLOSED, animation.phase());
        assertEquals(0.0F, animation.alpha(), 1.0E-6F);
    }

    @Test
    void inputIsAcceptedWhileOpenAndNotWhileClosing() {
        AttachmentScreenAnimation animation = AttachmentScreenAnimation.open();
        assertTrue(animation.acceptsInput());

        animation.close();
        assertFalse(animation.acceptsInput());

        AttachmentScreenAnimation finishing = AttachmentScreenAnimation.opening();
        finishing.advance(AttachmentScreenAnimation.OPEN_SECONDS * 0.2D);
        assertFalse(finishing.acceptsInput(), "the first frames of the opening take no input either");
        finishing.advance(AttachmentScreenAnimation.OPEN_SECONDS * 0.5D);
        assertTrue(finishing.acceptsInput(), "and the last part of the opening does, so the screen feels responsive");
    }

    @Test
    void aStalledOrNonsenseFrameAdvancesNothing() {
        AttachmentScreenAnimation animation = AttachmentScreenAnimation.opening();
        animation.advance(0.0D);
        animation.advance(-1.0D);
        animation.advance(Double.NaN);
        assertEquals(0.0F, animation.alpha(), 1.0E-6F);
        assertEquals(Phase.OPENING, animation.phase());
    }

    @Test
    void theSettleIsSmallAndDisappearsWhenTheFadeIsDone() {
        assertTrue(AttachmentScreenAnimation.RISE > 0.0F, "the composition does move");
        assertTrue(AttachmentScreenAnimation.RISE <= 10.0F, "but only a few design units");
        AttachmentScreenAnimation animation = AttachmentScreenAnimation.opening();
        animation.advance(AttachmentScreenAnimation.OPEN_SECONDS * 0.25D);
        assertTrue(animation.offsetY() > 0.0F, "it starts below its final position");
        animation.advance(AttachmentScreenAnimation.OPEN_SECONDS);
        assertEquals(0.0F, animation.offsetY(), 1.0E-6F);
    }

    @Test
    void theCurvesAreClampedAndMonotonic() {
        assertEquals(0.0F, AttachmentScreenAnimation.easeOut(-3.0F), 1.0E-6F);
        assertEquals(1.0F, AttachmentScreenAnimation.easeOut(4.0F), 1.0E-6F);
        assertEquals(0.0F, AttachmentScreenAnimation.easeIn(-3.0F), 1.0E-6F);
        assertEquals(1.0F, AttachmentScreenAnimation.easeIn(4.0F), 1.0E-6F);
        float previous = -1.0F;
        for (int step = 0; step <= 20; step++) {
            float value = AttachmentScreenAnimation.easeOut(step / 20.0F);
            assertTrue(value >= previous);
            previous = value;
        }
    }
}
