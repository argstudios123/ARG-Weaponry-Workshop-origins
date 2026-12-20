package com.arg_studios.arg_weaponry.platform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.platform.fabric.FabricProbeProvider;
import com.arg_studios.arg_weaponry.platform.neoforge.BrokenNeoForgeProbeProvider;
import com.arg_studios.arg_weaponry.platform.neoforge.NeoForgeProbeProvider;
import com.arg_studios.arg_weaponry.platform.neoforge.NotAProbeProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The universal jar declares both loaders' providers in one service file, and the lookup has to answer for the loader that
 * is actually running.
 *
 * <p>These tests reproduce the reported crash without Minecraft: {@code BrokenNeoForgeProbeProvider} fails to construct
 * exactly like a NeoForge provider does on a Fabric runtime, and the lookup is expected to keep going instead of aborting
 * startup. A plain {@code ServiceLoader} cannot pass the first test: it resolves every declared provider before comparing
 * names.</p>
 */
class LoaderServicesTest {

    private static final String FABRIC_PROVIDER = FabricProbeProvider.class.getName();
    private static final String NEOFORGE_PROVIDER = NeoForgeProbeProvider.class.getName();
    private static final String BROKEN_NEOFORGE_PROVIDER = BrokenNeoForgeProbeProvider.class.getName();
    private static final String NOT_A_PROBE_PROVIDER = NotAProbeProvider.class.getName();

    /** A name that is declared but exists nowhere, as a stale or hand-edited declaration file can contain. */
    private static final String ABSENT_PROVIDER = "com.example.not.on.the.classpath.ProbeProvider";

    @Test
    void aFabricRuntimePicksTheFabricProviderEvenWhenNeoForgeIsDeclaredFirst(@TempDir Path declarations)
            throws IOException {
        ClassLoader runtime = runtime(declarations, "net.neoforged.", NEOFORGE_PROVIDER, FABRIC_PROVIDER);

        Probe probe = LoaderServices.load(Probe.class, runtime);

        assertInstanceOf(FabricProbeProvider.class, probe, "the Fabric provider belongs to this loader");
        assertEquals("fabric", probe.probeName());
    }

    @Test
    void aNeoForgeRuntimePicksTheNeoForgeProviderEvenWhenFabricIsDeclaredFirst(@TempDir Path declarations)
            throws IOException {
        ClassLoader runtime = runtime(declarations, "net.fabricmc.", FABRIC_PROVIDER, NEOFORGE_PROVIDER);

        Probe probe = LoaderServices.load(Probe.class, runtime);

        assertInstanceOf(NeoForgeProbeProvider.class, probe, "the NeoForge provider belongs to this loader");
        assertEquals("neoforge", probe.probeName());
    }

    @Test
    void aProviderThatCannotBeCreatedIsSkippedInsteadOfAbortingStartup(@TempDir Path declarations) throws IOException {
        // The NeoForge provider is the one this runtime should use, but it cannot link here; the Fabric provider still can.
        ClassLoader runtime = runtime(declarations, "net.fabricmc.", BROKEN_NEOFORGE_PROVIDER, FABRIC_PROVIDER);

        Probe probe = LoaderServices.load(Probe.class, runtime);

        assertEquals("fabric", probe.probeName(), "the unusable provider is skipped and the next candidate answers");
    }

    @Test
    void aDeclaredProviderThatDoesNotExistIsSkipped(@TempDir Path declarations) throws IOException {
        ClassLoader runtime = runtime(declarations, "net.neoforged.", ABSENT_PROVIDER, FABRIC_PROVIDER);

        Probe probe = LoaderServices.load(Probe.class, runtime);

        assertEquals("fabric", probe.probeName());
    }

    @Test
    void aDeclaredProviderThatDoesNotImplementTheServiceIsSkipped(@TempDir Path declarations) throws IOException {
        ClassLoader runtime = runtime(declarations, "net.neoforged.", NOT_A_PROBE_PROVIDER, FABRIC_PROVIDER);

        Probe probe = LoaderServices.load(Probe.class, runtime);

        assertEquals("fabric", probe.probeName());
    }

    @Test
    void theDeclaredOrderIsUsedWhenNoLoaderIsPresent(@TempDir Path declarations) throws IOException {
        ClassLoader runtime = runtimeWithoutLoaders(declarations, FABRIC_PROVIDER, NEOFORGE_PROVIDER);

        Probe probe = LoaderServices.load(Probe.class, runtime);

        assertEquals("fabric", probe.probeName(), "without a loader marker the first usable declaration wins");
    }

    @Test
    void aServiceWithoutAnyDeclarationFailsWithAMessageThatNamesTheService(@TempDir Path declarations)
            throws IOException {
        ClassLoader runtime = new URLClassLoader(new URL[]{declarations.toUri().toURL()},
                hiding("net.fabricmc."));

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> LoaderServices.load(Probe.class, runtime));

        assertTrue(failure.getMessage().contains(Probe.class.getName()),
                "the message names the service, so a broken build is diagnosable: " + failure.getMessage());
    }

    /**
     * Simulates a runtime of the loader whose marker is not hidden, with one declaration file holding every provider.
     *
     * @param declarations the directory the declaration file is written to
     * @param hiddenPrefix the loader marker package this simulated runtime does not have
     * @param providers    the provider class names to declare, in order
     * @return the class loader to resolve with
     */
    private static ClassLoader runtime(Path declarations, String hiddenPrefix, String... providers) throws IOException {
        return new URLClassLoader(declarationUrl(declarations, providers), hiding(hiddenPrefix));
    }

    /**
     * Simulates a process where neither loader is recognisable, which is the fallback path of the lookup.
     *
     * @param declarations the directory the declaration file is written to
     * @param providers    the provider class names to declare, in order
     * @return the class loader to resolve with
     */
    private static ClassLoader runtimeWithoutLoaders(Path declarations, String... providers) throws IOException {
        return new URLClassLoader(declarationUrl(declarations, providers),
                hiding("net.neoforged.", "net.fabricmc."));
    }

    /**
     * @param declarations the directory the declaration file is written to
     * @param providers    the provider class names to declare, in order
     * @return the class path entry holding the declaration file
     */
    private static URL[] declarationUrl(Path declarations, String... providers) throws IOException {
        Path file = declarations.resolve("META-INF").resolve("services").resolve(Probe.class.getName());
        Files.createDirectories(file.getParent());
        Files.writeString(file, String.join("\n", providers) + "\n", StandardCharsets.UTF_8);
        return new URL[]{declarations.toUri().toURL()};
    }

    /**
     * @param hiddenPrefixes the loader marker packages the returned class loader pretends not to have
     * @return a class loader that delegates to the test class loader but hides those packages
     */
    private static ClassLoader hiding(String... hiddenPrefixes) {
        return new ClassLoader(LoaderServicesTest.class.getClassLoader()) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                for (String hiddenPrefix : hiddenPrefixes) {
                    if (name.startsWith(hiddenPrefix)) {
                        throw new ClassNotFoundException(name);
                    }
                }
                return super.loadClass(name, resolve);
            }
        };
    }
}
