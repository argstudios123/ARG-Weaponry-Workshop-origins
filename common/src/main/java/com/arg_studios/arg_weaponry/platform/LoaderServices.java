package com.arg_studios.arg_weaponry.platform;

import com.arg_studios.arg_weaponry.Constants;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;


final class LoaderServices {

    /** The directory {@link java.util.ServiceLoader} reads provider lists from, and the one read here. */
    private static final String SERVICE_DIRECTORY = "META-INF/services/";

    /** A class that only exists when NeoForge is the running loader. */
    private static final String NEOFORGE_MARKER = "net.neoforged.fml.loading.FMLLoader";

    /** A class that only exists when Fabric Loader is the running loader. */
    private static final String FABRIC_MARKER = "net.fabricmc.loader.api.FabricLoader";

    /** The package fragment every provider of the NeoForge module declares. */
    private static final String NEOFORGE_PROVIDER_PACKAGE = ".neoforge.";

    /** The package fragment every provider of the Fabric module declares. */
    private static final String FABRIC_PROVIDER_PACKAGE = ".fabric.";

    private LoaderServices() {
    }

    /**
     * Resolves one service to the provider that belongs to the loader present in this process.
     *
     * @param service     the service interface to resolve
     * @param classLoader the class loader holding this mod, used for the declaration files and the provider classes
     * @param <T>         the service type
     * @return the instantiated provider, never {@code null}
     * @throws IllegalStateException when the service declares no provider, or no declared provider can be created
     */
    static <T> T load(Class<T> service, ClassLoader classLoader) {
        List<String> declared = providerNames(service, classLoader);
        if (declared.isEmpty()) {
            throw new IllegalStateException("No provider is declared for " + service.getName() + " in "
                    + SERVICE_DIRECTORY + service.getName());
        }

        String preferred = preferredPackage(classLoader);
        Throwable lastFailure = null;
        for (String providerName : providersInPreferenceOrder(declared, preferred)) {
            boolean belongsToRunningLoader = preferred != null && providerName.contains(preferred);
            try {
                T provider = instantiate(service, providerName, classLoader);
                Constants.LOG.debug("[ARG] Loaded {} for service {} (provider {})", provider, service.getName(),
                        providerName);
                return provider;
            } catch (ReflectiveOperationException | LinkageError | RuntimeException failure) {
                lastFailure = failure;
                if (belongsToRunningLoader) {
                    // The provider of the loader that is actually running should work; keep the trace in the log so a
                    // genuine problem stays diagnosable even though the lookup continues with the remaining candidates.
                    Constants.LOG.warn("[ARG] The provider {} of {} could not be created", providerName,
                            service.getName(), failure);
                } else {
                    // Expected in the universal jar: this provider names the other loader's classes, which do not exist
                    // in this process. Nothing is wrong with the archive, so this is a debug line, not a warning.
                    Constants.LOG.debug("[ARG] Skipping provider {} of {} (not usable on this loader): {}", providerName,
                            service.getName(), failure.toString());
                }
            }
        }

        IllegalStateException error = new IllegalStateException("Failed to load a provider for " + service.getName()
                + "; declared providers: " + declared);
        if (lastFailure != null) {
            error.initCause(lastFailure);
        }
        throw error;
    }

    /**
     * @param classLoader the class loader holding this mod
     * @return the package fragment of the provider of the running loader, or {@code null} when neither loader is present
     */
    private static String preferredPackage(ClassLoader classLoader) {
        if (present(NEOFORGE_MARKER, classLoader)) {
            return NEOFORGE_PROVIDER_PACKAGE;
        }
        if (present(FABRIC_MARKER, classLoader)) {
            return FABRIC_PROVIDER_PACKAGE;
        }
        return null;
    }

    /**
     * Orders the declared providers so the ones of the running loader are tried before the others, keeping the declared
     * order inside each group.
     *
     * @param declared  the provider class names, in declaration order
     * @param preferred the package fragment of the running loader, or {@code null} when it is unknown
     * @return the names in the order they should be attempted
     */
    private static List<String> providersInPreferenceOrder(List<String> declared, String preferred) {
        if (preferred == null) {
            return declared;
        }
        List<String> ordered = new ArrayList<>(declared.size());
        for (String providerName : declared) {
            if (providerName.contains(preferred)) {
                ordered.add(providerName);
            }
        }
        for (String providerName : declared) {
            if (!providerName.contains(preferred)) {
                ordered.add(providerName);
            }
        }
        return ordered;
    }

    /**
     * Reads every declaration file of one service through the given class loader.
     *
     * @param service     the service interface
     * @param classLoader the class loader holding this mod
     * @return the declared provider class names, de-duplicated, in declaration order
     */
    private static List<String> providerNames(Class<?> service, ClassLoader classLoader) {
        String resource = SERVICE_DIRECTORY + service.getName();
        Set<String> names = new LinkedHashSet<>();
        try {
            Enumeration<URL> declarations = classLoader.getResources(resource);
            while (declarations.hasMoreElements()) {
                readProviderNames(declarations.nextElement(), names);
            }
        } catch (IOException failure) {
            Constants.LOG.warn("[ARG] Could not read the service declarations for {}", service.getName(), failure);
        }
        return List.copyOf(names);
    }

    /**
     * Adds the provider names of one declaration file, following the {@code ServiceLoader} file format: one binary
     * class name per line, {@code #} starts a comment.
     *
     * @param declaration the declaration file to read
     * @param names       the collected provider names, in first-seen order
     */
    private static void readProviderNames(URL declaration, Set<String> names) {
        try (InputStream in = declaration.openStream();
             BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                int comment = line.indexOf('#');
                if (comment >= 0) {
                    line = line.substring(0, comment);
                }
                line = line.trim();
                if (!line.isEmpty()) {
                    names.add(line);
                }
            }
        } catch (IOException failure) {
            Constants.LOG.warn("[ARG] Could not read service declarations from {}", declaration, failure);
        }
    }

    /**
     * Loads and instantiates one declared provider.
     *
     * <p>Resolving the class is what fails for a provider of the other loader, and the caller treats that failure as an
     * ordinary candidate miss, so a merged declaration cannot abort startup.</p>
     *
     * @param service      the service interface
     * @param providerName the declared binary class name
     * @param classLoader  the class loader holding this mod
     * @param <T>          the service type
     * @return the instantiated provider
     * @throws ReflectiveOperationException when the class is absent, has no no-argument constructor or fails to construct
     */
    private static <T> T instantiate(Class<T> service, String providerName, ClassLoader classLoader)
            throws ReflectiveOperationException {
        Class<?> provider = Class.forName(providerName, true, classLoader);
        if (!service.isAssignableFrom(provider)) {
            throw new ClassCastException(providerName + " does not implement " + service.getName());
        }
        return service.cast(provider.getDeclaredConstructor().newInstance());
    }

    /**
     * @param className   the class whose presence marks a loader
     * @param classLoader the class loader holding this mod
     * @return whether that class can be loaded, which means the loader it belongs to is the running one
     */
    private static boolean present(String className, ClassLoader classLoader) {
        try {
            Class.forName(className, false, classLoader);
            return true;
        } catch (ClassNotFoundException | LinkageError ignored) {
            return false;
        }
    }
}
