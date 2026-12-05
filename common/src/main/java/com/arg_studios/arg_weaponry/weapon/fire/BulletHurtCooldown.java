package com.arg_studios.arg_weaponry.weapon.fire;

/**
 * The per-hit rule that keeps consecutive ARG bullets from being swallowed by vanilla's hurt cooldown.
 *
 * <h2>What vanilla does</h2>
 * <p>Minecraft 26.3 gates damage inside {@code LivingEntity.hurtServer}: when the target's {@code damageCooldownTime} is
 * above the invulnerability threshold and the damage source is not in {@code DamageTypeTags.BYPASSES_COOLDOWN}, a hit
 * whose damage does not exceed the previous hit is rejected outright, and a stronger hit is reduced to the difference.
 * A weapon that fires several rounds per second therefore lands only its first round on the same target; every following
 * round of equal damage is dropped by that gate, which is not what a bullet should do.</p>
 *
 * <h2>What a bullet does instead</h2>
 * <p>Each ARG bullet is its own hit, so the cooldown is cleared immediately before ARG's own hurt call and the ordinary
 * damage path then runs unchanged: armour, absorption, enchantments, attributes, death handling and attribution all behave
 * exactly as before. Nothing global is disabled - the field is only changed for the duration of that one call, and it is
 * restored when the hit was refused for another reason.</p>
 *
 * <p>The rule lives here as plain numbers rather than in the hurting code so the behaviour can be verified without a running
 * game.</p>
 */
public final class BulletHurtCooldown {

    /** The cooldown installed before an ARG bullet's hurt call: no cooldown, so the gate cannot reject or reduce it. */
    public static final int BULLET_COOLDOWN = 0;

    /**
     * Vanilla's invulnerability threshold, in ticks.
     *
     * <p>Only a cooldown above this value activates the rejection gate, which is why clearing the cooldown is enough and why
     * the fix does not depend on the exact threshold: a cooldown of zero is never above it.</p>
     */
    public static final int VANILLA_INVULNERABILITY_THRESHOLD = 10;

    private BulletHurtCooldown() {
    }

    /**
     * Mirrors vanilla's rejection gate, so the behaviour a bullet hit has to prevent is explicit and testable.
     *
     * @param cooldownTime     the target's hurt cooldown, in ticks
     * @param damage           the incoming damage
     * @param lastHurt         the damage of the target's previous hit
     * @param bypassesCooldown whether the damage type is in {@code DamageTypeTags.BYPASSES_COOLDOWN}
     * @return whether vanilla would reject the hit outright
     */
    public static boolean vanillaRejects(int cooldownTime, float damage, float lastHurt, boolean bypassesCooldown) {
        return !bypassesCooldown && cooldownTime > VANILLA_INVULNERABILITY_THRESHOLD && damage <= lastHurt;
    }
}
