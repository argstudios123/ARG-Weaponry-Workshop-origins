package com.arg_studios.arg_weaponry.platform.fabric;

import com.arg_studios.arg_weaponry.platform.Probe;

/**
 * Stands in for a Fabric provider: the package contains {@code .fabric.}, which is how the lookup recognises it.
 */
public final class FabricProbeProvider implements Probe {

    public FabricProbeProvider() {
    }

    @Override
    public String probeName() {
        return "fabric";
    }
}
