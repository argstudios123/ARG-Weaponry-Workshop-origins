package com.arg_studios.arg_weaponry.client.hud;

import java.util.Map;

/**
 * The weapon facts a HUD draws, and the formatting rules applied to them.
 *
 * <h2>Why a separate value</h2>
 * <p>The renderer is the only place that knows about item stacks, inventories and the client's reload tracker; this record is
 * what it hands to the formatting rules. Every string the HUD shows is therefore produced by a pure function that can be
 * asserted headlessly, and the future HUD Creator can show a live preview from the same values.</p>
 *
 * <h2>The reserve counter shows the reserve, and only the reserve</h2>
 * <p>There is no magazine capacity in any of the strings: reserve ammunition is the number of rounds available to reload with,
 * and the counter prints exactly that number. The capacity is kept on this record only because the legacy
 * {@code low_ammo} condition reads it as a fraction.</p>
 *
 * @param ammo         rounds currently in the magazine
 * @param capacity     the magazine capacity, {@code 0} when the weapon's magazine is unlimited
 * @param reserve      compatible rounds in the player's inventory
 * @param fireModeName the selected fire mode under the name the weapon state stores ({@code single}, {@code burst},
 *                     {@code auto}), or {@code null} when the weapon reports none. A name rather than the enum keeps this value
 *                     free of the game's codecs, so the whole HUD model stays testable without a client
 * @param reloading    whether a reload is in flight or running, according to the server's answers
 * @param unlimited    whether the weapon draws from an unlimited capacity rather than a magazine
 */
public record WeaponHudData(int ammo, int capacity, int reserve, String fireModeName, boolean reloading,
                            boolean unlimited) {

    /** The text an unlimited weapon's ammo counter shows. */
    public static final String UNLIMITED_TEXT = "\u221E";

    public WeaponHudData {
        ammo = Math.max(0, ammo);
        capacity = Math.max(0, capacity);
        reserve = Math.max(0, reserve);
    }

    /**
     * @param ammo         rounds in the magazine
     * @param capacity     the magazine capacity, or {@code 0} / a negative value for an unlimited magazine
     * @param reserve      compatible rounds in the inventory
     * @param fireModeName the selected fire mode's stored name, may be {@code null}
     * @param reloading    whether a reload is running
     * @return the data a HUD draws, never {@code null}
     */
    public static WeaponHudData of(int ammo, int capacity, int reserve, String fireModeName, boolean reloading) {
        return new WeaponHudData(ammo, capacity, reserve, fireModeName, reloading, capacity <= 0);
    }

    /**
     * @return the ammunition currently loaded, as the ammo counter draws it; {@code \u221E} for an unlimited weapon
     */
    public String ammoText() {
        return unlimited ? UNLIMITED_TEXT : Integer.toString(ammo);
    }

    /**
     * @return the reserve ammunition, as the reserve counter draws it - the count alone, never a capacity
     */
    public String reserveText() {
        return Integer.toString(reserve);
    }

    /** @return whether the ammo counter is showing an empty magazine. */
    public boolean magazineEmpty() {
        return !unlimited && ammo <= 0;
    }

    /** @return whether the reserve counter is showing an empty pool. */
    public boolean reserveEmpty() {
        return reserve <= 0;
    }

    /**
     * @param labels the configured fire-mode labels, may be {@code null}
     * @return the label of the selected fire mode, or an empty string when the weapon reports none
     */
    public String fireModeLabel(Map<String, String> labels) {
        if (fireModeName == null || fireModeName.isEmpty()) {
            return "";
        }
        Map<String, String> source = labels == null || labels.isEmpty()
                ? WeaponHudConfig.defaultFireModeLabels() : labels;
        return source.getOrDefault(fireModeName, fireModeName);
    }
}
