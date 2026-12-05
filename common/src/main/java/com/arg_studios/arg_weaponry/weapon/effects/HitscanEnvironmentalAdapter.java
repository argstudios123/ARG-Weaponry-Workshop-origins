package com.arg_studios.arg_weaponry.weapon.effects;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * The hitscan half of the shared environmental-effects pipeline.
 *
 * <p>It reuses the exact ray the firing service already computed: {@code end} is the block hit, the entity hit or the
 * range end, so nothing is sampled behind a wall or behind a target. The fluid traversal then reports every water segment
 * <em>and</em> the first air-to-fluid crossing, which are two different effects: a crossing produces a surface splash, a
 * segment produces bubbles.</p>
 *
 * <p>Lava only produces a surface splash. The schema defines no underwater lava trail, and a projectile would be destroyed
 * by the lava anyway.</p>
 */
public final class HitscanEnvironmentalAdapter {

    private HitscanEnvironmentalAdapter() {
    }

    /**
     * Processes one hitscan ray with its own budget.
     *
     * @param shooter the player who fired
     * @param start   the ray start
     * @param end     the authoritative ray limit
     */
    public static void onRay(ServerPlayer shooter, Vec3 start, Vec3 end) {
        onRay(shooter, start, end, EnvironmentalEffectsService.newTrailBudget());
    }

    /**
     * Processes one hitscan ray.
     *
     * @param shooter the player who fired
     * @param start   the ray start
     * @param end     the authoritative ray limit
     * @param budget  the trail budget shared by the trigger pull, or {@code null}
     */
    public static void onRay(ServerPlayer shooter, Vec3 start, Vec3 end, TrailBudget budget) {
        EnvironmentalEffectsData data = EnvironmentalEffects.current();
        boolean waterWanted = data.water().enabled()
                && (data.water().surfaceImpact().enabled() || data.water().underwaterTrail().enabled());
        boolean lavaWanted = data.lava().enabled() && data.lava().surfaceImpact().enabled();
        if (!waterWanted && !lavaWanted) {
            // Nothing could be produced, so the ray is not scanned at all.
            return;
        }
        ServerLevel level = shooter.level();
        HitscanFluidTraversal.Result result = HitscanFluidTraversal.traverse(level, start, end);

        if (result.hasSurfaceEntry()) {
            switch (result.entryKind()) {
                case WATER -> EnvironmentalImpactHandler.onWaterSurface(shooter, result.entryPoint());
                case LAVA -> EnvironmentalImpactHandler.onLavaSurface(shooter, result.entryPoint());
                case NONE -> {
                    // Nothing to do; the guard keeps the switch exhaustive.
                }
            }
        }

        if (budget == null || result.spans().isEmpty()) {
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
