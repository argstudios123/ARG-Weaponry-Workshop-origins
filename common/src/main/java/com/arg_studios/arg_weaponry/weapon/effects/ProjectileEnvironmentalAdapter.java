package com.arg_studios.arg_weaponry.weapon.effects;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * The projectile half of the shared environmental-effects pipeline.
 *
 * <p><strong>Current status.</strong> ARG Weaponry Workshop Origins has no projectile entity yet: every weapon is hitscan.
 * This adapter therefore has no caller inside the mod today. It is implemented as a reusable, self-contained API so the
 * future projectile entity can report its movement without re-implementing sampling, budgets or packet shape, and so both
 * pipelines provably share one classification and one dispatch path.</p>
 *
 * <p>A projectile calls {@link #onSegment} once per tick with its previous and current position. The adapter samples the
 * whole segment, so a projectile that moves several blocks in one tick still produces a continuous trail. Entering,
 * leaving and re-entering water are three separate segments and are handled independently.</p>
 *
 * <p>No surface splash is produced here: a projectile already has its own collision result, and the owner decides whether
 * that collision is an impact. The adapter only produces the underwater trail.</p>
 */
public final class ProjectileEnvironmentalAdapter {

    private ProjectileEnvironmentalAdapter() {
    }

    /**
     * Processes one movement segment.
     *
     * @param projectile the projectile entity; any live entity may report a segment
     * @param from       the previous position
     * @param to         the current position
     */
    public static void onSegment(Entity projectile, Vec3 from, Vec3 to) {
        if (projectile == null || from == null || to == null || !projectile.isAlive()) {
            return;
        }
        if (!(projectile.level() instanceof ServerLevel level)) {
            return;
        }
        if (!EnvironmentalEffectsService.enabled()) {
            return;
        }
        WaterEffects water = EnvironmentalEffects.current().water();
        WaterEffects.UnderwaterTrail trail = water.underwaterTrail();
        if (!water.enabled() || !trail.enabled() || !trail.bubble().isUsable()) {
            return;
        }
        HitscanFluidTraversal.Result result = HitscanFluidTraversal.traverse(level, from, to);
        if (result.spans().isEmpty()) {
            return;
        }
        TrailBudget budget = new TrailBudget(trail.maxParticlesPerShot(), trail.maxTrailLength());
        if (!(projectile instanceof net.minecraft.world.entity.projectile.Projectile owner)) {
            return;
        }
        if (!(owner.getOwner() instanceof net.minecraft.server.level.ServerPlayer shooter)) {
            return;
        }
        for (HitscanFluidTraversal.Span span : result.spans()) {
            if (budget.exhausted()) {
                break;
            }
            if (span.kind() == HitscanFluidTraversal.FluidKind.WATER) {
                EnvironmentalTrailHandler.onWaterSpan(shooter, span, budget);
            }
        }
    }
}
