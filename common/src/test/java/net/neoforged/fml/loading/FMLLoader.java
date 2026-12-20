package net.neoforged.fml.loading;

/**
 * Test-only stand-in for NeoForge's {@code FMLLoader}.
 *
 * <p>{@code LoaderServices} decides which loader is running by asking whether that class can be loaded, so the tests need
 * the name to exist on the test classpath. The real class is never on it, and this stub is never instantiated: only its
 * presence matters.</p>
 */
public final class FMLLoader {

    private FMLLoader() {
    }
}
