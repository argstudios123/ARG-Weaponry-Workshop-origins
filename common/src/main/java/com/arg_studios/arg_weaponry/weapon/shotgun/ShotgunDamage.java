package com.arg_studios.arg_weaponry.weapon.shotgun;

/**
 * Optional top-level {@code shotgun_damage} configuration.
 *
 * <p>{@code spread} is the maximum angle in degrees between a pellet and the original aim direction. The generator samples
 * the cone uniformly by solid angle, so pellets are distributed evenly rather than clustering in the centre.</p>
 *
 * @param pelletCount      independent pellets fired per trigger pull
 * @param pelletRange      maximum hitscan distance of each pellet
 * @param spreadDegrees    maximum angular deviation from the aim direction
 * @param damagePerPellet  {@code true} applies {@code damage} per hit; {@code false} divides it across the pellets
 */
public record ShotgunDamage(int pelletCount, double pelletRange, double spreadDegrees, boolean damagePerPellet) {

    public static final int DEFAULT_PELLET_COUNT = 1;
    public static final int MIN_PELLET_COUNT = 1;
    public static final int MAX_PELLET_COUNT = 64;
    public static final double MAX_PELLET_RANGE = 256.0;
    public static final double MAX_SPREAD_DEGREES = 90.0;

    /** @return whether every value is finite and inside the supported safe bounds. */
    public boolean isValid() {
        return pelletCount >= MIN_PELLET_COUNT && pelletCount <= MAX_PELLET_COUNT
                && Double.isFinite(pelletRange) && pelletRange > 0.0 && pelletRange <= MAX_PELLET_RANGE
                && Double.isFinite(spreadDegrees) && spreadDegrees >= 0.0 && spreadDegrees <= MAX_SPREAD_DEGREES;
    }

    /**
     * @param weaponDamage the weapon's top-level {@code damage}
     * @return the damage one successful pellet applies; zero for an invalid configuration
     */
    public double damageForPellet(double weaponDamage) {
        if (!isValid() || !Double.isFinite(weaponDamage) || weaponDamage < 0.0) {
            return 0.0;
        }
        return damagePerPellet ? weaponDamage : weaponDamage / pelletCount;
    }
}
