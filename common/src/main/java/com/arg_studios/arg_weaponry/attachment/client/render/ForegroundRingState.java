package com.arg_studios.arg_weaponry.attachment.client.render;

import com.arg_studios.arg_weaponry.Constants;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The frame ledger of foreground aperture rings: what was lifted this frame, and the one-time load report.
 *
 * <h2>There is no geometry to go stale, on purpose</h2>
 * <p>The reference implementation captures the ring into an immutable snapshot, keeps it in a pending list and replays it after
 * the level composite, because its optical contents are composited in a separate post-level pass. ARG's ring is never captured:
 * it is submitted inside the ordinary attachment walk, in the very pose it is drawn in, into the foreground pass's own storage
 * (see {@link ForegroundRingPass}), and that pass executes it in the same frame. Nothing survives the frame that could replay a
 * removed optic's ring, and there is no captured projection to invalidate and no pending list to clear.</p>
 *
 * <p>What is kept here is therefore a <em>ledger</em>, not a queue of work: which rings were lifted in the current frame, how
 * much geometry they carry, and a report that is logged once per content generation so an in-game session can confirm the layer
 * is active. The frame boundary is inferred from a monotonic time window - the same pass draws within microseconds, separate
 * frames are milliseconds apart - and is reset explicitly on a resource reload. Losing that inference would only affect a
 * diagnostic count, never the picture.</p>
 */
public final class ForegroundRingState {

    /** One rendered frame is far longer than this; two draws in the same pass are far shorter. */
    public static final long FRAME_WINDOW_NANOS = 2_000_000L;

    private static final Set<String> LIFTED = ConcurrentHashMap.newKeySet();
    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();
    private static volatile long frameStart;
    private static volatile int lastFrameTriangles;

    private ForegroundRingState() {
    }

    /**
     * Records that one optic's ring was lifted into the foreground in the current frame.
     *
     * @param key       a stable key, normally {@code attachmentId @ slotPath}
     * @param triangles how many triangles that ring carries
     * @param nowNanos  the current monotonic time, for the frame window
     */
    public static void record(String key, int triangles, long nowNanos) {
        if (key == null || key.isBlank()) {
            return;
        }
        if (nowNanos - frameStart > FRAME_WINDOW_NANOS) {
            frameStart = nowNanos;
            LIFTED.clear();
        }
        LIFTED.add(key);
        lastFrameTriangles = triangles;
        if (REPORTED.add(key)) {
            Constants.LOG.info("[ARG] '{}' draws its '{}' ring in the foreground while aiming ({} triangles)",
                    key, "scope_aperture_ring", triangles);
        }
    }

    /** @return whether the given optic's ring was lifted in the current frame. */
    public static boolean isLifted(String key) {
        return key != null && LIFTED.contains(key);
    }

    /** @return how many optics have had a ring lifted in the current frame. */
    public static int lifted() {
        return LIFTED.size();
    }

    /** @return the triangle count of the most recently lifted ring. */
    public static int lastFrameTriangles() {
        return lastFrameTriangles;
    }

    /** @return the keys lifted in the current frame, for diagnostics. */
    public static List<String> keys() {
        return List.copyOf(LIFTED);
    }

    /** Forgets the ledger and the reports; called with the other caches on a resource reload and on a world change. */
    public static void clear() {
        LIFTED.clear();
        REPORTED.clear();
        frameStart = 0L;
        lastFrameTriangles = 0;
    }
}
