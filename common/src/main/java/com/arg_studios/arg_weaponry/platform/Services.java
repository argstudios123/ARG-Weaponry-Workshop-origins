package com.arg_studios.arg_weaponry.platform;

import com.arg_studios.arg_weaponry.network.INetworkService;
import com.arg_studios.arg_weaponry.platform.services.IGameDirectory;
import com.arg_studios.arg_weaponry.platform.services.IModRoots;
import com.arg_studios.arg_weaponry.platform.services.IPlatformHelper;

/**
 * Service backed access to loader specific implementations.
 *
 * <p>The common module cannot reference loader APIs directly, so each loader module provides an implementation of these
 * interfaces and registers it in {@code META-INF/services/<interface name>}. {@link LoaderServices} resolves the
 * declaration to the provider of the running loader; this class only publishes the four resolved instances.</p>
 *
 * <h2>Why the lookup cannot be a plain {@code ServiceLoader}</h2>
 * <p>The standalone Fabric and NeoForge jars each declare exactly one provider per interface, so
 * {@link java.util.ServiceLoader} semantics would be enough. The universal jar declares both in one merged file, and
 * {@code ServiceLoader} is not usable there: before it can compare provider names it resolves every declared provider
 * class, and verifying the other loader's provider fails on the loader classes that provider names (on Fabric:
 * {@code NoClassDefFoundError: net/neoforged/neoforge/common/extensions/ICommonPacketListener}). The lookup therefore
 * reads the declaration files itself and instantiates only the provider whose package belongs to the loader that is
 * present in this process, skipping any candidate that cannot be linked.</p>
 */
public final class Services {

    /** Loader specific environment information. */
    public static final IPlatformHelper PLATFORM = load(IPlatformHelper.class);

    /** Loader specific access to this mod's content roots. */
    public static final IModRoots MOD_ROOTS = load(IModRoots.class);

    /** Loader specific access to the game directory. */
    public static final IGameDirectory GAME_DIRECTORY = load(IGameDirectory.class);

    /**
     * Loader specific custom-payload networking.
     *
     * <p>Implementations must be loadable on either physical side: a dedicated server never sends a
     * serverbound request, but the very same service object is what the shared protocol talks to.</p>
     */
    public static final INetworkService NETWORK = load(INetworkService.class);

    private Services() {
    }

    private static <T> T load(Class<T> clazz) {
        return LoaderServices.load(clazz, Services.class.getClassLoader());
    }
}
