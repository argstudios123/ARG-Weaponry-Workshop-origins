package com.arg_studios.arg_weaponry.client.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * The optional-renderer matrix: absent, each one present on its own, all three present.
 *
 * <p>The absence cases matter most. A client with no Iris, no Sodium and no Distant Horizons is the default install, and it
 * must be described as such - not guessed at, not left blank, and never probed for an API it does not have.</p>
 */
class RendererCompatibilityTest {

    @AfterEach
    void clearProbes() {
        RendererCompatibility.reset();
    }

    @Test
    void aClientWithNoOptionalRendererIsDescribedAsSuch() {
        RendererCompatibility.Findings none = RendererCompatibility.of(false, false, false, null, null);
        String line = RendererCompatibility.describe(none);

        assertFalse(none.iris());
        assertFalse(none.sodium());
        assertFalse(none.distantHorizons());
        assertNull(none.irisShadersActive());
        assertNull(none.distantHorizonsApi());
        assertTrue(line.contains("Iris absent"), line);
        assertTrue(line.contains("Sodium absent"), line);
        assertTrue(line.contains("Distant Horizons absent"), line);
        assertTrue(line.contains("main camera"), "the line states how the scope renders, not only what is installed");
    }

    @Test
    void irisPresentReportsItsShaderState() {
        String active = RendererCompatibility.describe(RendererCompatibility.of(true, false, false, true, null));
        String inactive = RendererCompatibility.describe(RendererCompatibility.of(true, false, false, false, null));
        String unknown = RendererCompatibility.describe(RendererCompatibility.of(true, false, false, null, null));

        assertTrue(active.contains("Iris present") && active.contains("shader pack active"), active);
        assertTrue(inactive.contains("Iris present") && inactive.contains("no shader pack"), inactive);
        assertTrue(unknown.contains("Iris present") && unknown.contains("unknown"), unknown);
        assertTrue(active.contains("Sodium absent"), "Sodium is reported independently of Iris");
    }

    @Test
    void sodiumPresentOnItsOwnIsDescribed() {
        String line = RendererCompatibility.describe(RendererCompatibility.of(false, true, false, null, null));

        assertTrue(line.contains("Sodium present"), line);
        assertTrue(line.contains("Iris absent"), line);
    }

    @Test
    void distantHorizonsPresentReportsItsApiVersion() {
        String line = RendererCompatibility.describe(RendererCompatibility.of(false, false, true, null, "7.2.0"));

        assertTrue(line.contains("Distant Horizons present"), line);
        assertTrue(line.contains("API 7.2.0"), line);
    }

    @Test
    void irisAndDistantHorizonsTogetherAreDescribedTogether() {
        RendererCompatibility.Findings both = RendererCompatibility.of(true, true, true, true, "7.2.0");
        String line = RendererCompatibility.describe(both);

        assertTrue(both.iris() && both.sodium() && both.distantHorizons());
        assertTrue(line.contains("Iris present") && line.contains("shader pack active"), line);
        assertTrue(line.contains("Sodium present"), line);
        assertTrue(line.contains("Distant Horizons present") && line.contains("API 7.2.0"), line);
    }

    @Test
    void aProbeForAModThatIsNotLoadedIsIgnored() {
        RendererCompatibility.Findings findings = RendererCompatibility.of(false, false, false, true, "7.2.0");

        assertNull(findings.irisShadersActive(), "a shader state from an absent Iris is not reported");
        assertNull(findings.distantHorizonsApi(), "an API version from an absent Distant Horizons is not reported");
    }

    @Test
    void aBrokenProbeIsNeverACrash() {
        // The probes live in loader code that may be mid-initialisation; whatever they do, the answer is 'unknown'.
        RendererCompatibility.registerIrisProbe(() -> {
            throw new IllegalStateException("mid-initialisation");
        });
        RendererCompatibility.registerDistantHorizonsProbe(() -> {
            throw new NoClassDefFoundError("missing API class");
        });

        assertNotNull(RendererCompatibility.of(false, false, false, null, null));
        RendererCompatibility.reset();
        assertNotNull(RendererCompatibility.describe(RendererCompatibility.of(true, false, false, true, null)));
    }

    @Test
    void theLineIsNeverNull() {
        assertNotNull(RendererCompatibility.describe(null));
        assertEquals("renderer compatibility: unknown", RendererCompatibility.describe(null));
        assertNotNull(RendererCompatibility.of(false, false, false, null, null).toString());
    }
}
