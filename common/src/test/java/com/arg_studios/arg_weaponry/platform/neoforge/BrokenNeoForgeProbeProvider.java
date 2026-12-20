package com.arg_studios.arg_weaponry.platform.neoforge;

import com.arg_studios.arg_weaponry.platform.Probe;

/**
 * Reproduces the universal-jar crash in miniature: the class itself is present, but constructing it fails the way the
 * real NeoForge provider fails on a Fabric runtime, where the loader classes it names do not exist.
 */
public final class BrokenNeoForgeProbeProvider implements Probe {

    public BrokenNeoForgeProbeProvider() {
        throw new NoClassDefFoundError(
                "simulated net/neoforged/neoforge/common/extensions/ICommonPacketListener");
    }

    @Override
    public String probeName() {
        return "broken-neoforge";
    }
}
