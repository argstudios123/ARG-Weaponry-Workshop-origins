package com.arg_studios.arg_weaponry.weapon.effects;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.config.ArgConfig;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The shared environmental-effects entry point used by both firing pipelines.
 *
 * <p>Projectile entities and hitscan have different ways of producing a trajectory, but everything after that is the same:
 * one master switch, one surface classification, one override resolver, one particle dispatch. This service is that shared
 * boundary. It is called <em>after</em> the authoritative damage has been applied, and every call is wrapped so a
 * presentation failure can never abort a shot that has already been resolved.</p>
 */
public final class EnvironmentalEffectsService {

    private EnvironmentalEffectsService() {
    }

    /** @return whether the feature is globally enabled. */
    public static boolean enabled() {
        return ArgConfig.impactEffectsEnabled();
    }

    /**
     * Handles a hitscan shot that ended on a block.
     *
     * @param shooter      the player who fired
     * @param definition   the fired weapon, for diagnostics
     * @param weaponItemId the weapon's item id, for diagnostics
     * @param hit          the authoritative block hit
     */
    public static void onBlockHit(ServerPlayer shooter, WeaponDefinition definition, Identifier weaponItemId,
                                  BlockHitResult hit) {
        if (!enabled() || shooter == null || hit == null || definition == null) {
            return;
        }
        ServerLevel level = shooter.level();
        BlockState state = level.getBlockState(hit.getBlockPos());
        try {
            EnvironmentalImpactHandler.onBlockHit(shooter, hit, state);
        } catch (RuntimeException exception) {
            // Presentation must never break a shot whose damage is already applied.
            Constants.LOG.warn("[ARG] Environmental impact for '{}' could not be processed: {}", definition.name(),
                    exception.toString());
        }
    }

    /**
     * Handles one hitscan trajectory.
     *
     * <p>{@code end} must be the real ray limit (the block hit, the entity hit or the range end), so the traversal cannot
     * report a fluid segment behind a wall.</p>
     *
     * @param shooter the player who fired
     * @param start   the ray start
     * @param end     the ray limit
     */
    public static void onHitscan(ServerPlayer shooter, Vec3 start, Vec3 end) {
        onHitscan(shooter, start, end, newTrailBudget());
    }

    /**
     * Handles one hitscan trajectory with a budget shared by every ray of one trigger pull.
     *
     * <p>A shotgun fires several rays; sharing the budget is what keeps its trail from being multiplied by the pellet
     * count. A {@code null} budget disables the trail but keeps the surface impact.</p>
     *
     * @param shooter the player who fired
     * @param start   the ray start
     * @param end     the ray limit
     * @param budget  the shared trail budget, or {@code null}
     */
    public static void onHitscan(ServerPlayer shooter, Vec3 start, Vec3 end, TrailBudget budget) {
        if (!enabled() || shooter == null || start == null || end == null) {
            return;
        }
        try {
            HitscanEnvironmentalAdapter.onRay(shooter, start, end, budget);
        } catch (RuntimeException exception) {
            Constants.LOG.warn("[ARG] Environmental hitscan effects could not be processed: {}", exception.toString());
        }
    }

    /**
     * @return a fresh trail budget from the live water configuration, or {@code null} when the trail is disabled
     */
    public static TrailBudget newTrailBudget() {
        WaterEffects water = EnvironmentalEffects.current().water();
        WaterEffects.UnderwaterTrail trail = water.underwaterTrail();
        if (!water.enabled() || !trail.enabled() || !trail.bubble().isUsable()) {
            return null;
        }
        return new TrailBudget(trail.maxParticlesPerShot(), trail.maxTrailLength());
    }

    /**
     * Handles one movement segment of a projectile entity.
     *
     * @param projectile the projectile
     * @param from       its position at the previous tick
     * @param to         its position now
     */
    public static void onProjectileSegment(net.minecraft.world.entity.Entity projectile, Vec3 from, Vec3 to) {
        if (!enabled() || projectile == null) {
            return;
        }
        try {
            ProjectileEnvironmentalAdapter.onSegment(projectile, from, to);
        } catch (RuntimeException exception) {
            Constants.LOG.warn("[ARG] Environmental projectile effects could not be processed: {}",
                    exception.toString());
        }
    }

    /** Clears the per-tick impact record; called when a server or a world stops. */
    public static void reset() {
        EnvironmentalImpactHandler.reset();
    }
}
