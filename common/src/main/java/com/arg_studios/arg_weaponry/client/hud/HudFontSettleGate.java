package com.arg_studios.arg_weaponry.client.hud;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Decides when a requested resolution has settled long enough to build an HD variant.
 *
 * <p>Dragging the editor's resolution slider requests many intermediate scales. Building a TTF atlas for every one of them would
 * waste CPU and atlas memory, so a scale is only accepted after it has been requested continuously for the settle window. The
 * base font stays visible in the meantime.</p>
 */
public final class HudFontSettleGate {

    /** Once this many requests are pending, entries older than the window are pruned. */
    private static final int PRUNE_THRESHOLD = 32;

    private final long settleNanos;
    private final Map<String, Long> firstSeen = new HashMap<>();

    /**
     * @param settleNanos how long a request must stay unchanged, in nanoseconds
     */
    public HudFontSettleGate(long settleNanos) {
        this.settleNanos = Math.max(0L, settleNanos);
    }

    /**
     * @param key       the requested variant identity
     * @param nowNanos  the current monotonic time
     * @return whether the same request has been pending for at least the settle window
     */
    public boolean ready(String key, long nowNanos) {
        if (key == null) {
            return false;
        }
        Long first = firstSeen.get(key);
        if (first == null) {
            firstSeen.put(key, nowNanos);
            prune(nowNanos);
            return settleNanos <= 0L;
        }
        if (nowNanos < first) {
            firstSeen.put(key, nowNanos);
            return false;
        }
        return nowNanos - first >= settleNanos;
    }

    /** @return how many requests are currently pending */
    public int pending() {
        return firstSeen.size();
    }

    /** Forgets every pending request. */
    public void clear() {
        firstSeen.clear();
    }

    private void prune(long nowNanos) {
        if (firstSeen.size() <= PRUNE_THRESHOLD) {
            return;
        }
        long expiry = settleNanos * 4L;
        Iterator<Map.Entry<String, Long>> iterator = firstSeen.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, Long> entry = iterator.next();
            if (nowNanos - entry.getValue() > expiry) {
                iterator.remove();
            }
        }
    }
}
