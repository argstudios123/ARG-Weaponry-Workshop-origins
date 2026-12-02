package com.arg_studios.arg_weaponry.client.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * What the HUD shows, and the formatting rules behind it.
 *
 * <p>The reserve counter is deliberately pinned here: it prints the reserve count and nothing else. An earlier build appended
 * the magazine capacity as {@code reserve/capacity}; that is gone, and this test is what keeps it gone.</p>
 */
class WeaponHudDataTest {

    @Test
    void theAmmoCounterShowsTheLoadedRounds() {
        assertEquals("12", WeaponHudData.of(12, 30, 90, "auto", false).ammoText());
        assertEquals("0", WeaponHudData.of(0, 30, 90, "auto", false).ammoText());
        assertTrue(WeaponHudData.of(0, 30, 90, "auto", false).magazineEmpty());
        assertFalse(WeaponHudData.of(1, 30, 90, "auto", false).magazineEmpty());
    }

    @Test
    void anUnlimitedWeaponShowsTheInfinitySymbolAndIsNeverEmpty() {
        WeaponHudData unlimited = WeaponHudData.of(5, 0, 0, "auto", false);

        assertTrue(unlimited.unlimited());
        assertEquals(WeaponHudData.UNLIMITED_TEXT, unlimited.ammoText());
        assertEquals("\u221E", unlimited.ammoText());
        assertFalse(unlimited.magazineEmpty(), "an unlimited magazine is never empty");
    }

    @Test
    void theReserveCounterShowsOnlyTheReserve() {
        WeaponHudData data = WeaponHudData.of(12, 30, 256, "single", false);

        assertEquals("256", data.reserveText());
        assertFalse(data.reserveText().contains("/"), "the capacity is never appended");
        assertFalse(data.reserveText().contains("30"), "the capacity is never appended");
        assertFalse(data.reserveEmpty());
        assertTrue(WeaponHudData.of(12, 30, 0, "single", false).reserveEmpty());
        assertEquals("0", WeaponHudData.of(12, 30, 0, "single", false).reserveText());
    }

    @Test
    void theFireModeLabelComesFromTheWeaponsOwnMode() {
        WeaponHudData auto = WeaponHudData.of(12, 30, 90, "auto", false);

        assertEquals("AUTO", auto.fireModeLabel(WeaponHudConfig.defaultFireModeLabels()));
        assertEquals("FULL", auto.fireModeLabel(Map.of("auto", "FULL")));
        assertEquals("SEMI", WeaponHudData.of(1, 10, 0, "single", false)
                .fireModeLabel(WeaponHudConfig.defaultFireModeLabels()));
        assertEquals("BURST", WeaponHudData.of(1, 10, 0, "burst", false)
                .fireModeLabel(WeaponHudConfig.defaultFireModeLabels()));
        assertEquals("", WeaponHudData.of(1, 10, 0, null, false).fireModeLabel(null),
                "a weapon that reports no mode draws nothing");
    }

    @Test
    void negativeValuesCannotReachTheHud() {
        WeaponHudData data = WeaponHudData.of(-5, -1, -3, "auto", false);

        assertEquals(0, data.ammo());
        assertEquals(0, data.capacity());
        assertEquals(0, data.reserve());
        assertTrue(data.unlimited());
    }
}
