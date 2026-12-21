package com.arg_studios.arg_weaponry.optimization.vbo;

import com.arg_studios.arg_weaponry.Constants;

import java.util.HashSet;
import java.util.Set;

/**
 * Tells in the client log what the GPU path really did with static weapons, so a test can show where the time goes.
 *
 * <p>Each kind of event is reported once, and a short count is written every ten seconds for the first minute after the
 * first static weapon was seen. Nothing here changes what is drawn.</p>
 *
 * <p>Render thread only.</p>
 */
final class VboDiagnostics {

    private static final long SUMMARY_INTERVAL_NANOS = 10_000_000_000L;
    private static final int MAX_SUMMARIES = 6;

    private static final Set<String> REPORTED = new HashSet<>();

    private static long firstSeen;
    private static long lastSummary;
    private static int summaries;

    static int batchedOwnShader;
    static int batchedShaderPack;
    static int notBatched;
    static int drawnOnCpu;
    static int shaderPackBakes;
    static int shaderPackDraws;
    static int shaderPackDrawsSkipped;

    private VboDiagnostics() {
    }

    /** Logs {@code message} the first time {@code key} is reported this session. */
    static void once(String key, String message, Object... arguments) {
        if (REPORTED.add(key)) {
            Constants.LOG.info("[ARG] Render optimization: " + message, arguments);
        }
    }

    /**
     * @param key the message key
     * @return whether {@link #once} would report {@code key} now
     */
    static boolean wouldReport(String key) {
        return !REPORTED.contains(key);
    }

    /** Called for every static weapon seen; writes the periodic count. */
    static void tick() {
        long now = System.nanoTime();
        if (firstSeen == 0L) {
            firstSeen = now;
            lastSummary = now;
            return;
        }
        if (summaries >= MAX_SUMMARIES || now - lastSummary < SUMMARY_INTERVAL_NANOS) {
            return;
        }
        lastSummary = now;
        summaries++;
        Constants.LOG.info("[ARG] Render optimization (static weapons, last 10 s): batched with own shader {}, batched for "
                        + "shader pack {}, not batched {} (shadow pass, GPU path off or nested), drawn on the CPU after a "
                        + "failed bake {}, shader-pack bakes made {}, shader-pack draws {}, shader-pack draws skipped {}",
                batchedOwnShader, batchedShaderPack, notBatched, drawnOnCpu, shaderPackBakes, shaderPackDraws,
                shaderPackDrawsSkipped);
        batchedOwnShader = 0;
        batchedShaderPack = 0;
        notBatched = 0;
        drawnOnCpu = 0;
        shaderPackBakes = 0;
        shaderPackDraws = 0;
        shaderPackDrawsSkipped = 0;
    }
}
