package com.arg_studios.arg_weaponry.attachment.modifier;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * The registry of the statistics an attachment may modify.
 *
 * <p>One entry per statistic, and adding a new one is one line: the {@code weapon_modifiers} feature parses whatever keys this
 * enum declares, the fold multiplies them, the gameplay reads them through {@link WeaponModifiers}, and the tooltip turns them
 * into a row. Nothing else has to learn the new key.</p>
 *
 * <h2>Which direction is good</h2>
 * <p>{@link #lowerIsBetter()} is what colours a tooltip row and what a future balance check would report: less recoil, less
 * spread and a faster aim are improvements, while more damage and more range are improvements. It never changes the
 * arithmetic - a multiplier is applied as `value * multiplier` either way.</p>
 */
public enum ModifierKey {

    /** {@code damage_multiplier} - scales the damage of one shot; more is better. */
    DAMAGE("damage_multiplier", "tooltip.arg_weaponry.modifier.damage", false),

    /** {@code recoil_multiplier} - scales the vertical kick; less is better. */
    RECOIL("recoil_multiplier", "tooltip.arg_weaponry.modifier.recoil", true),

    /** {@code horizontal_recoil_multiplier} - scales the sideways kick; less is better. */
    HORIZONTAL_RECOIL("horizontal_recoil_multiplier", "tooltip.arg_weaponry.modifier.horizontal_recoil", true),

    /** {@code spread_multiplier} - scales the pellet cone; less is better. */
    SPREAD("spread_multiplier", "tooltip.arg_weaponry.modifier.spread", true),

    /** {@code range_multiplier} - scales the distance a shot keeps its damage; more is better. */
    RANGE("range_multiplier", "tooltip.arg_weaponry.modifier.range", false),

    /** {@code aim_speed_multiplier} - scales how fast the weapon reaches full aim; more is faster and better. */
    AIM_SPEED("aim_speed_multiplier", "tooltip.arg_weaponry.modifier.aim_speed", false);

    /** The value a key takes when the pack does not declare it: no change. */
    public static final double DEFAULT = 1.0;

    /** The smallest accepted multiplier; zero would delete a statistic instead of modifying it. */
    public static final double MIN = 0.05;

    /** The largest accepted multiplier. */
    public static final double MAX = 10.0;

    /** Every key, in documentation order. */
    public static final List<ModifierKey> ALL = List.of(values());

    private final String key;
    private final String labelKey;
    private final boolean lowerIsBetter;

    ModifierKey(String key, String labelKey, boolean lowerIsBetter) {
        this.key = key;
        this.labelKey = labelKey;
        this.lowerIsBetter = lowerIsBetter;
    }

    /** @return the authored property name, e.g. {@code recoil_multiplier}. */
    public String key() {
        return key;
    }

    /** @return the translation key of the row label. */
    public String labelKey() {
        return labelKey;
    }

    /** @return whether a smaller multiplier is an improvement. */
    public boolean lowerIsBetter() {
        return lowerIsBetter;
    }

    /**
     * @param key an authored property name, in any letter case
     * @return the key it names; aliases such as {@code aim_speed} are accepted
     */
    public static Optional<ModifierKey> of(String key) {
        if (key == null || key.isBlank()) {
            return Optional.empty();
        }
        String normalised = key.trim().toLowerCase(Locale.ROOT);
        if ("aim_speed".equals(normalised)) {
            return Optional.of(AIM_SPEED);
        }
        for (ModifierKey candidate : ALL) {
            if (candidate.key.equals(normalised)) {
                return Optional.of(candidate);
            }
        }
        return Optional.empty();
    }

    /**
     * @param value an authored multiplier
     * @return it clamped into the usable range, or {@link #DEFAULT} when it is not a finite number
     */
    public static double sanitise(double value) {
        if (!Double.isFinite(value)) {
            return DEFAULT;
        }
        return Math.max(MIN, Math.min(MAX, value));
    }
}
