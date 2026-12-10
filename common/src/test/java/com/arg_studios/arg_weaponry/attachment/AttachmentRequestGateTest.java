package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.networking.AttachmentRequestGate;
import org.junit.jupiter.api.Test;

/**
 * Duplicate, stale and too-fast attachment requests must be ignored before inventory is touched.
 */
class AttachmentRequestGateTest {

    @Test
    void theSameSequenceIsAReplay() {
        assertTrue(AttachmentRequestGate.isStale(4, 4));
        assertTrue(AttachmentRequestGate.isStale(1, 1));
    }

    @Test
    void anOlderSequenceIsStaleAndANewerOneIsNot() {
        assertTrue(AttachmentRequestGate.isStale(5, 4));
        assertFalse(AttachmentRequestGate.isStale(5, 6));
        assertFalse(AttachmentRequestGate.isStale(0, 1));
    }

    @Test
    void aWrappedSequenceAfterMaxIsAccepted() {
        assertFalse(AttachmentRequestGate.isStale(Integer.MAX_VALUE, 1));
        assertTrue(AttachmentRequestGate.isStale(Integer.MAX_VALUE, Integer.MAX_VALUE - 1));
    }

    @Test
    void aNonPositiveSequenceIsStale() {
        assertTrue(AttachmentRequestGate.isStale(0, 0));
        assertTrue(AttachmentRequestGate.isStale(3, -1));
    }

    @Test
    void cooldownBlocksABurstAndThenElapses() {
        long start = 1_000_000_000L;
        assertFalse(AttachmentRequestGate.inCooldown(0, start));
        assertTrue(AttachmentRequestGate.inCooldown(start, start + 1));
        assertTrue(AttachmentRequestGate.inCooldown(start, start + AttachmentRequestGate.COOLDOWN_NANOS - 1));
        assertFalse(AttachmentRequestGate.inCooldown(start, start + AttachmentRequestGate.COOLDOWN_NANOS));
    }
}
