package com.arg_studios.arg_weaponry.neoforge.compat;

import com.seibel.distanthorizons.api.DhApi;

/**
 * The only class in the NeoForge module that names a Distant Horizons type.
 *
 * <p>It reads the public API version for the diagnostic line and nothing else. Distant Horizons renders its LODs inside the
 * ordinary world pass with the camera projection ARG already magnifies, so there is no ARG-side DH renderer, no override
 * and no state to restore when an aim starts or ends: the scope simply does not interfere with the pass the LODs use.</p>
 *
 * <p>Like {@link NeoForgeIrisBridge} it is only referenced when Distant Horizons is loaded.</p>
 */
final class NeoForgeDistantHorizonsBridge {

    private NeoForgeDistantHorizonsBridge() {
    }

    /**
     * @return the Distant Horizons API version, or {@code null} when the API cannot answer
     */
    static String apiVersion() {
        try {
            return DhApi.getApiMajorVersion() + "." + DhApi.getApiMinorVersion() + "." + DhApi.getApiPatchVersion();
        } catch (RuntimeException | LinkageError e) {
            // The API is present but not ready yet; a version string is never worth a crash.
            return null;
        }
    }
}
