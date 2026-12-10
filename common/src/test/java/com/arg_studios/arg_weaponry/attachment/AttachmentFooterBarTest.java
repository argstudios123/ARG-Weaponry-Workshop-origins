package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.gui.layout.AttachmentFooterBar;
import com.arg_studios.arg_weaponry.attachment.client.gui.layout.Rect;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * Clickable footer hints: hit testing, enabled rules, and the promise that a disabled action is not a hit that runs.
 */
class AttachmentFooterBarTest {

    @Test
    void aClickOnAHintResolvesToThatAction() {
        List<AttachmentFooterBar.Hint> hints = placed();
        AttachmentFooterBar.Hint apply = AttachmentFooterBar.hit(hints, hints.get(0).rect().x() + 2,
                hints.get(0).rect().y() + 2);
        assertNotNull(apply);
        assertEquals(AttachmentFooterBar.Action.APPLY, apply.action());
        assertTrue(apply.enabled());
    }

    @Test
    void aClickBetweenHintsHitsNothing() {
        List<AttachmentFooterBar.Hint> hints = placed();
        int gapX = hints.get(0).rect().right() + 1;
        assertNull(AttachmentFooterBar.hit(hints, gapX, hints.get(0).rect().y() + 2));
    }

    @Test
    void applyIsDisabledOnALockedOrInstalledAttachment() {
        assertFalse(AttachmentFooterBar.applyEnabled(true, true, false));
        assertFalse(AttachmentFooterBar.applyEnabled(true, false, true));
        assertFalse(AttachmentFooterBar.applyEnabled(false, false, false));
        assertTrue(AttachmentFooterBar.applyEnabled(true, false, false));
    }

    @Test
    void removeIsDisabledWhenTheSlotIsEmpty() {
        assertFalse(AttachmentFooterBar.removeEnabled(false));
        assertTrue(AttachmentFooterBar.removeEnabled(true));
    }

    @Test
    void aDisabledHintIsStillHittableSoTheClickCanBeSwallowed() {
        List<AttachmentFooterBar.Spec> specs = List.of(
                new AttachmentFooterBar.Spec(AttachmentFooterBar.Action.APPLY, "E", "Apply", 16, 30, false),
                new AttachmentFooterBar.Spec(AttachmentFooterBar.Action.REMOVE, "R", "Remove", 16, 40, false),
                new AttachmentFooterBar.Spec(AttachmentFooterBar.Action.PREVIEW, "F", "Preview", 16, 42, true),
                new AttachmentFooterBar.Spec(AttachmentFooterBar.Action.PRESETS, "P", "Presets", 16, 40, true),
                new AttachmentFooterBar.Spec(AttachmentFooterBar.Action.BACK, "Esc", "Back", 24, 28, true));
        List<AttachmentFooterBar.Hint> hints = AttachmentFooterBar.place(new Rect(0, 200, 400, 28), specs, 14, 6, 8,
                10, 4);
        AttachmentFooterBar.Hint apply = AttachmentFooterBar.hit(hints, hints.get(0).rect().x() + 1,
                hints.get(0).rect().y() + 1);
        assertNotNull(apply);
        assertFalse(apply.enabled(), "the screen swallows the click and does not apply");
    }

    @Test
    void toastOpacityFadesInHoldsAndFadesOut() {
        com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentToast toast =
                new com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentToast("ARG Suppressor installed",
                        true, 1_000_000_000L);
        assertEquals(0.0F, toast.alpha(1_000_000_000L), 0.001F);
        assertTrue(toast.alpha(1_000_000_000L + com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentToast.FADE_IN_NANOS / 2)
                > 0.4F);
        assertEquals(1.0F, toast.alpha(1_000_000_000L
                + com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentToast.FADE_IN_NANOS
                + com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentToast.HOLD_NANOS / 2), 0.001F);
        assertTrue(toast.expired(1_000_000_000L
                + com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentToast.LIFETIME_NANOS + 1));
    }

    private static List<AttachmentFooterBar.Hint> placed() {
        List<AttachmentFooterBar.Spec> specs = List.of(
                new AttachmentFooterBar.Spec(AttachmentFooterBar.Action.APPLY, "E", "Apply", 16, 30, true),
                new AttachmentFooterBar.Spec(AttachmentFooterBar.Action.REMOVE, "R", "Remove", 16, 40, true),
                new AttachmentFooterBar.Spec(AttachmentFooterBar.Action.PREVIEW, "F", "Preview", 16, 42, true),
                new AttachmentFooterBar.Spec(AttachmentFooterBar.Action.PRESETS, "P", "Presets", 16, 40, true),
                new AttachmentFooterBar.Spec(AttachmentFooterBar.Action.BACK, "Esc", "Back", 24, 28, true));
        return AttachmentFooterBar.place(new Rect(0, 200, 400, 28), specs, 14, 6, 8, 10, 4);
    }
}
