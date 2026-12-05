package com.arg_studios.arg_weaponry.client.compat;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.platform.Services;

import java.util.function.Supplier;

/**
 * Which optional client renderers are installed, and what ARG does about them.
 *
 * <h2>Why there is no Iris/Sodium/Distant Horizons code in the scope path</h2>
 * <p>ARG's scope is a see-through optic: the world is rendered once by the main camera with a magnified field of view, the
 * lens plate's opaque cube is not submitted, and the overlay and reticle are translucent quads in the lens bone's frame.
 * That means the scope uses only vanilla render types ({@code entityCutout}, {@code entityTranslucent}) and the vanilla
 * world pass. There is no custom core shader for a shader pack to replace, no render target to wrap and no second world
 * pass to coordinate - which is exactly why Iris, Sodium and Distant Horizons need no special handling from this mod.
 * Their own pipelines keep running untouched; the overlays are simply submitted through the pipelines those mods already
 * know how to draw.</p>
 *
 * <p>What is left is diagnostics: knowing which of them is present (and whether Iris is currently running a shader pack)
 * makes a bug report actionable, and it is the only thing this class does. It answers the question from a mod-id predicate
 * and two optional probes, so it never references a renderer's classes itself: a probe is only ever <em>registered</em>
 * when that mod is loaded, and the loader-side bridge it points at is what touches the API.</p>
 *
 * <p>Pure: no Minecraft type and no renderer type, so the presence matrix is unit tested with fake predicates - including
 * the "nothing installed" case that must stay the default.</p>
 */
public final class RendererCompatibility {

    /** The mod id of Iris. */
    public static final String IRIS = "iris";

    /** The mod id of Sodium. */
    public static final String SODIUM = "sodium";

    /** The mod id of Distant Horizons. */
    public static final String DISTANT_HORIZONS = "distanthorizons";

    /** Answers whether Iris currently draws a shader pack; only used when Iris is loaded. */
    private static volatile Supplier<Boolean> irisProbe;

    /** Answers the Distant Horizons API version; only used when Distant Horizons is loaded. */
    private static volatile Supplier<String> distantHorizonsProbe;

    private RendererCompatibility() {
    }

    /**
     * The facts one diagnostic line reports.
     *
     * @param iris               whether Iris is loaded
     * @param sodium             whether Sodium is loaded
     * @param distantHorizons    whether Distant Horizons is loaded
     * @param irisShadersActive  whether Iris reports a shader pack in use, or {@code null} when unknown/not loaded
     * @param distantHorizonsApi the Distant Horizons API version, or {@code null} when unknown/not loaded
     */
    public record Findings(boolean iris, boolean sodium, boolean distantHorizons, Boolean irisShadersActive,
                           String distantHorizonsApi) {
    }

    /**
     * Builds the findings from already-known facts, ignoring probes for mods that are not loaded.
     *
     * @param iris    whether Iris is loaded
     * @param sodium  whether Sodium is loaded
     * @param distant whether Distant Horizons is loaded
     * @param shaders Iris' shader state, or {@code null}
     * @param dhApi   the Distant Horizons API version, or {@code null}
     * @return the findings, never {@code null}
     */
    public static Findings of(boolean iris, boolean sodium, boolean distant, Boolean shaders, String dhApi) {
        return new Findings(iris, sodium, distant, iris ? shaders : null, distant ? dhApi : null);
    }

    /**
     * Describes the findings in one line, naming the absence of a mod instead of staying silent about it.
     *
     * @param findings the findings, may be {@code null}
     * @return a single line suitable for the log
     */
    public static String describe(Findings findings) {
        if (findings == null) {
            return "renderer compatibility: unknown";
        }
        StringBuilder line = new StringBuilder("renderer compatibility: ");
        line.append(findings.iris() ? "Iris present" : "Iris absent");
        if (findings.iris()) {
            if (findings.irisShadersActive() == null) {
                line.append(" (shader state unknown)");
            } else {
                line.append(findings.irisShadersActive() ? " (shader pack active)" : " (no shader pack)");
            }
        }
        line.append("; ").append(findings.sodium() ? "Sodium present" : "Sodium absent");
        line.append("; ").append(findings.distantHorizons() ? "Distant Horizons present" : "Distant Horizons absent");
        if (findings.distantHorizons()) {
            line.append(" (API ").append(findings.distantHorizonsApi() == null ? "unknown"
                    : findings.distantHorizonsApi()).append(')');
        }
        line.append("; scope rendering uses the main camera and vanilla render types only");
        return line.toString();
    }

    /**
     * Registers the Iris probe. Called by a loader only when Iris is actually loaded, so the bridge class - and through it
     * the Iris API - is never resolved on a client without Iris.
     *
     * @param probe the probe, may be {@code null} to clear it
     */
    public static void registerIrisProbe(Supplier<Boolean> probe) {
        irisProbe = probe;
    }

    /**
     * Registers the Distant Horizons probe. Called by a loader only when Distant Horizons is loaded.
     *
     * @param probe the probe, may be {@code null} to clear it
     */
    public static void registerDistantHorizonsProbe(Supplier<String> probe) {
        distantHorizonsProbe = probe;
    }

    /**
     * Reads the running install's findings.
     *
     * @return the findings, never {@code null}
     */
    public static Findings current() {
        boolean iris = Services.PLATFORM.isModLoaded(IRIS);
        boolean sodium = Services.PLATFORM.isModLoaded(SODIUM);
        boolean distant = Services.PLATFORM.isModLoaded(DISTANT_HORIZONS);
        Boolean shaders = iris ? probe(irisProbe) : null;
        String dhApi = distant ? probe(distantHorizonsProbe) : null;
        return of(iris, sodium, distant, shaders, dhApi);
    }

    /** Logs {@link #current()} once, at client initialisation. */
    public static void logCurrent() {
        Constants.LOG.info("[ARG] {}", describe(current()));
    }

    /** Forgets the probes; used by tests so one case cannot see another's registration. */
    public static void reset() {
        irisProbe = null;
        distantHorizonsProbe = null;
    }

    private static <T> T probe(Supplier<T> probe) {
        if (probe == null) {
            return null;
        }
        try {
            return probe.get();
        } catch (RuntimeException | LinkageError e) {
            // A renderer that is mid-initialisation, a mismatched API version, a probe whose mod vanished: all of them are
            // "unknown", never a crash in the mod that only wanted to log a line.
            return null;
        }
    }
}
