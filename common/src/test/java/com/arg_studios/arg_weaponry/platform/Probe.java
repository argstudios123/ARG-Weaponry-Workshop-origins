package com.arg_studios.arg_weaponry.platform;

/**
 * Test-only service contract for {@link LoaderServicesTest}.
 *
 * <p>It mirrors the shape of the real services: one method, implemented by a provider in a loader specific package. The
 * lookup only cares about the declared class names, so a stand-in keeps the test independent of Minecraft types.</p>
 */
public interface Probe {

    /**
     * @return the name of the loader this provider answers for
     */
    String probeName();
}
