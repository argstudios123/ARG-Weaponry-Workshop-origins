package com.arg_studios.arg_weaponry.weapon.effects;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.config.ArgConfig;
import com.arg_studios.arg_weaponry.network.EnvironmentalSpawn;
import com.arg_studios.arg_weaponry.network.EnvironmentalTrailPayload;
import com.arg_studios.arg_weaponry.platform.Services;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;

/**
 * Server-authoritative conversion of one underwater segment into a batched bubble trail.
 *
 * <p>A segment is sampled at the configured <strong>distance</strong> interval and every point travels in one payload, so
 * a fast projectile cannot produce a gap and cannot produce a packet per particle. The two limits of the schema are
 * enforced here: {@code max_particles_per_shot} through a shared {@link TrailBudget} and {@code max_trail_length} through
 * the same budget's remaining length.</p>
 */
public final class EnvironmentalTrailHandler {

    /** How far a trail is broadcast, in blocks. Matches the impact radius. */
    private static final double BROADCAST_RADIUS = 96.0D;

    private EnvironmentalTrailHandler() {
    }

    /**
     * Handles one water segment.
     *
     * @param shooter the player who fired
     * @param span    the segment the fluid traversal found
     * @param budget  the shot's shared trail budget
     */
    public static void onWaterSpan(ServerPlayer shooter, HitscanFluidTraversal.Span span, TrailBudget budget) {
        if (shooter == null || span == null || budget == null
                || span.kind() != HitscanFluidTraversal.FluidKind.WATER || !ArgConfig.impactEffectsEnabled()) {
            return;
        }
        WaterEffects water = EnvironmentalEffects.current().water();
        WaterEffects.UnderwaterTrail trail = water.underwaterTrail();
        if (!water.enabled() || !trail.enabled() || !trail.bubble().isUsable()) {
            return;
        }
        int perPoint = trail.bubble().count();
        double length = budget.clampLength(span.length());
        if (length <= 0.0D) {
            return;
        }
        budget.consumeLength(length);

        int pointLimit = Math.min(trail.spawnPointLimit(length), budget.remainingParticles() / perPoint);
        if (pointLimit <= 0) {
            return;
        }
        List<TrailSampler.Point> sampled = TrailSampler.sample(span.from(), span.to(), trail.spawnInterval(),
                pointLimit);
        if (sampled.isEmpty()) {
            return;
        }
        int particles = budget.consumeParticles(sampled.size() * perPoint);
        int points = particles / perPoint;
        if (points <= 0) {
            return;
        }
        EnvironmentalSpawn spawn = EnvironmentalSpawn.of(trail.bubble());
        if (spawn == null) {
            return;
        }
        List<EnvironmentalTrailPayload.Point> payloadPoints = new ArrayList<>(points);
        for (int index = 0; index < points; index++) {
            TrailSampler.Point point = sampled.get(index);
            payloadPoints.add(new EnvironmentalTrailPayload.Point(point.x(), point.y(), point.z()));
        }
        EnvironmentalTrailPayload payload = new EnvironmentalTrailPayload(spawn, payloadPoints);
        broadcast(shooter.level(), shooter, span, payload);
    }

    private static void broadcast(ServerLevel level, ServerPlayer shooter, HitscanFluidTraversal.Span span,
                                  EnvironmentalTrailPayload payload) {
        double midX = (span.from().x() + span.to().x()) * 0.5D;
        double midY = (span.from().y() + span.to().y()) * 0.5D;
        double midZ = (span.from().z() + span.to().z()) * 0.5D;
        double radiusSqr = BROADCAST_RADIUS * BROADCAST_RADIUS;
        int sent = 0;
        for (ServerPlayer target : level.players()) {
            if (target != shooter && target.distanceToSqr(midX, midY, midZ) > radiusSqr) {
                continue;
            }
            if (!Services.NETWORK.canSendToPlayer(target, EnvironmentalTrailPayload.TYPE)) {
                continue;
            }
            Services.NETWORK.sendToPlayer(target, payload);
            sent++;
        }
        Constants.LOG.debug("[ARG] Underwater trail of {} point(s) sent to {} player(s)", payload.points().size(),
                sent);
    }
}
