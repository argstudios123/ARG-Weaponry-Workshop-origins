package com.arg_studios.arg_weaponry.attachment.networking;

/**
 * Pure rules for ignoring duplicate, stale, or too-fast attachment requests.
 *
 * <p>The server processes one mutation at a time per player. A replay of the same sequence, a packet that arrived
 * after a later sequence, or a click inside the cooldown window must not touch the inventory or the weapon.</p>
 */
public final class AttachmentRequestGate {

    /** Minimum time between two mutations for one player. */
    public static final long COOLDOWN_NANOS = 50_000_000L;

    private AttachmentRequestGate() {
    }

    /**
     * @param last     the last processed sequence, or {@code 0} when none
     * @param sequence the incoming sequence
     * @return whether this packet is a replay or arrived out of order
     */
    public static boolean isStale(int last, int sequence) {
        if (sequence < 1) {
            return true;
        }
        if (last <= 0) {
            return false;
        }
        if (sequence == last) {
            return true;
        }
        if (sequence > last) {
            return false;
        }
        // Wrap: the client restarts at 1 after Integer.MAX_VALUE.
        return last <= Integer.MAX_VALUE / 2 || sequence >= 1000;
    }

    /**
     * @param lastNanos the nanoTime of the last processed mutation, or {@code 0}
     * @param nowNanos  the current nanoTime
     * @return whether the cooldown has not yet elapsed
     */
    public static boolean inCooldown(long lastNanos, long nowNanos) {
        return lastNanos > 0 && nowNanos - lastNanos < COOLDOWN_NANOS;
    }
}
