package com.arg_studios.arg_weaponry.weapon.fire;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/**
 * The single place an ARG bullet's damage is handed to a living entity.
 *
 * <p>Both damage paths use it - the ordinary single-ray shot and every shotgun pellet - so a bullet always lands the same
 * way.</p>
 *
 * <h2>Why the cooldown is cleared</h2>
 * <p>Vanilla closes a per-entity gate after a hit (see {@link BulletHurtCooldown}): for the next few ticks a hit of equal or
 * lower damage is rejected and a stronger one is reduced. That is right for a sword, whose user cannot swing again inside
 * the window, but wrong for a weapon firing several rounds per second against the same target. The gate is therefore
 * cleared immediately before ARG's own hurt call, so each bullet is resolved as its own hit.</p>
 *
 * <h2>What is not changed</h2>
 * <p>Everything after the gate is untouched: {@code hurtServer} still applies armour, absorption, enchantment and attribute
 * modifiers, armour durability, blocking, totems, death handling and damage attribution, and the source is still the
 * shooter's player attack. Only the cooldown check is bypassed, and only for the duration of this one call: a hit refused
 * for any other reason restores the cooldown the target had.</p>
 */
public final class BulletDamage {

    private BulletDamage() {
    }

    /**
     * Applies one bullet's damage.
     *
     * @param shooter the shooter, used for the damage source so attribution is unchanged
     * @param level   the server level
     * @param target  the entity that was hit
     * @param damage  the weapon's configured damage
     * @return whether the damage was applied
     */
    public static boolean apply(ServerPlayer shooter, ServerLevel level, LivingEntity target, double damage) {
        if (shooter == null || level == null || target == null || !(damage > 0.0D)) {
            return false;
        }
        int previousCooldown = target.damageCooldownTime;
        // Each bullet is its own hit: open the gate vanilla would otherwise have closed after the previous round.
        target.damageCooldownTime = BulletHurtCooldown.BULLET_COOLDOWN;
        boolean applied = false;
        try {
            applied = target.hurtServer(level, level.damageSources().playerAttack(shooter), (float) damage);
        } finally {
            if (!applied) {
                // Refused for another reason - dead, immune, invulnerable or blocked - so the target keeps the cooldown it
                // already had instead of losing protection to a hit that never happened.
                target.damageCooldownTime = previousCooldown;
            }
        }
        return applied;
    }
}
