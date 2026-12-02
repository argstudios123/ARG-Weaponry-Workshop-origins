package com.arg_studios.arg_weaponry.client.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * When the HUD's origin eases and when it snaps.
 *
 * <p>The distinction is the difference between "the HUD settles into its new place" and "the HUD follows the GUI scale". A new
 * GUI area - another window size, another GUI scale, fullscreen - must be honoured on the first frame of that size, however
 * large the document's {@code inertia} is; easing it would slide the HUD across the screen and, for a moment, leave it short of
 * the corner it belongs in.</p>
 */
class WeaponHudOriginTest {

    private static final double FRAME = 1.0 / 60.0;

    @Test
    void theFirstPlacementSnapsToTheLayout() {
        WeaponHudOrigin origin = new WeaponHudOrigin();
        WeaponHudLayout layout = layout(1920, 1080, 1793, 958);

        WeaponHudLayout placed = origin.place(hud(10.0), layout, FRAME);

        assertEquals(1793, placed.x());
        assertEquals(958, placed.y());
    }

    @Test
    void aNewGuiAreaSnapsEvenWithALargeInertia() {
        WeaponHudOrigin origin = new WeaponHudOrigin();
        WeaponHudConfig config = hud(10.0);
        origin.place(config, layout(1920, 1080, 1793, 958), FRAME);

        // The player changes the GUI scale: the GUI area halves and the anchor moves far away.
        WeaponHudLayout scaled = origin.place(config, layout(960, 540, 833, 478), FRAME);

        assertEquals(833, scaled.x(), "the new GUI area is honoured on its first frame, not eased into");
        assertEquals(478, scaled.y());
    }

    @Test
    void aWindowResizeSnapsAndThenStaysPut() {
        WeaponHudOrigin origin = new WeaponHudOrigin();
        WeaponHudConfig config = hud(5.0);
        origin.place(config, layout(1280, 720, 1153, 638), FRAME);

        WeaponHudLayout resized = origin.place(config, layout(2560, 1440, 2433, 1358), FRAME);
        assertEquals(2433, resized.x(), "a resize is a new GUI area");

        // The following frames of the same size must not drift away from the anchor again.
        WeaponHudLayout next = origin.place(config, layout(2560, 1440, 2433, 1358), FRAME);
        assertEquals(2433, next.x());
        assertEquals(1358, next.y());
    }

    @Test
    void aDifferentHudSnapsToItsOwnAnchor() {
        WeaponHudOrigin origin = new WeaponHudOrigin();
        origin.place(hud(10.0), layout(1920, 1080, 1793, 958), FRAME);

        WeaponHudLayout other = origin.place(hud(10.0), layout(1920, 1080, 4, 4), FRAME);

        assertEquals(4, other.x(), "swapping the HUD document does not slide the old HUD across the screen");
        assertEquals(4, other.y());
    }

    @Test
    void withinOneGuiAreaTheOriginEasesTowardsTheTarget() {
        WeaponHudOrigin origin = new WeaponHudOrigin();
        WeaponHudConfig config = hud(2.5);
        origin.place(config, layout(1920, 1080, 1000, 500), FRAME);

        WeaponHudLayout moved = origin.place(config, layout(1920, 1080, 1100, 600), FRAME);

        assertTrue(moved.x() > 1000 && moved.x() < 1100, "same-area movement is smoothed: " + moved.x());
        assertTrue(moved.y() > 500 && moved.y() < 600, "and so is the vertical one: " + moved.y());
        assertNotEquals(1100, moved.x());

        double previous = moved.x();
        for (int frame = 0; frame < 120; frame++) {
            previous = origin.place(config, layout(1920, 1080, 1100, 600), FRAME).x();
        }
        assertEquals(1100.0, previous, 0.5, "and it converges, never overshooting");
    }

    @Test
    void zeroInertiaNeverEases() {
        WeaponHudOrigin origin = new WeaponHudOrigin();
        WeaponHudConfig config = hud(0.0);
        origin.place(config, layout(1920, 1080, 1000, 500), FRAME);

        WeaponHudLayout moved = origin.place(config, layout(1920, 1080, 1100, 600), FRAME);

        assertEquals(1100, moved.x());
        assertEquals(600, moved.y());
    }

    @Test
    void aResetForgetsTheSmoothedState() {
        WeaponHudOrigin origin = new WeaponHudOrigin();
        WeaponHudConfig config = hud(5.0);
        origin.place(config, layout(1920, 1080, 1000, 500), FRAME);
        origin.place(config, layout(1920, 1080, 1100, 600), FRAME);

        origin.reset();

        assertTrue(Double.isNaN(origin.x()));
        WeaponHudLayout placed = origin.place(config, layout(1920, 1080, 1100, 600), FRAME);
        assertEquals(1100, placed.x(), "the first frame after a reset is the layout itself");
    }

    @Test
    void aGuiAreaChangeDuringAnEaseStillSnaps() {
        WeaponHudOrigin origin = new WeaponHudOrigin();
        WeaponHudConfig config = hud(10.0);
        origin.place(config, layout(1920, 1080, 1000, 500), FRAME);
        origin.place(config, layout(1920, 1080, 1100, 600), FRAME);

        WeaponHudLayout afterScale = origin.place(config, layout(1280, 720, 1153, 638), FRAME);

        assertEquals(1153, afterScale.x());
        assertEquals(638, afterScale.y());
    }

    private static WeaponHudLayout layout(int screenWidth, int screenHeight, int x, int y) {
        return new WeaponHudLayout(screenWidth, screenHeight, x, y, 123, 50);
    }

    /** A minimal document carrying nothing but the inertia under test. */
    private static WeaponHudConfig hud(double inertia) {
        WeaponHudConfig base = WeaponHudConfig.defaults();
        return new WeaponHudConfig(base.enabled(), base.name(), base.id(), base.width(), base.height(),
                base.paddingX(), base.paddingY(), inertia, base.location(), base.background(), base.alphaLayer(),
                base.alphaOverlay(), base.reloading(), base.lowAmmo(), base.ammoCounter(), base.reserveAmmo(),
                base.fireMode(), base.fireModeLabels(), base.sourceName(), base.source());
    }
}
