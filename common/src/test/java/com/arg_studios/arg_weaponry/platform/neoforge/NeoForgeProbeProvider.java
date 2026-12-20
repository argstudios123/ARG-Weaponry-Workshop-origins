package com.arg_studios.arg_weaponry.platform.neoforge;

import com.arg_studios.arg_weaponry.platform.Probe;

/**
 * Stands in for a NeoForge provider: the package contains {@code .neoforge.}, which is how the lookup recognises it.
 */
public final class NeoForgeProbeProvider implements Probe {

    public NeoForgeProbeProvider() {
    }

    @Override
    public String probeName() {
        return "neoforge";
    }
}
