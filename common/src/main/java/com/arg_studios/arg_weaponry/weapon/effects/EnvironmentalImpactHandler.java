package com.arg_studios.arg_weaponry.weapon.effects;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.config.ArgConfig;
import com.arg_studios.arg_weaponry.network.EnvironmentalImpactPayload;
import com.arg_studios.arg_weaponry.network.EnvironmentalSpawn;
import com.arg_studios.arg_weaponry.platform.Services;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-authoritative resolution and broadcast of one impact.
 *
 * <p>This is the only place that turns an impact into particles. It checks the global master switch <em>before</em>
 * anything else, classifies the surface, applies the fixed override priority, deduplicates the pellets of one volley and
 * broadcasts one packet to the players close enough to see it. A client never decides whether an impact happened.</p>
 *
 * <p>Deduplication matters for shotguns: eight pellets can hit the same block in the same tick, and without it the block
 * would receive eight full bursts. The record is cleared whenever the game time changes, so it costs one entry per
 * distinct impact position and nothing accumulates.</p>
 */
public final class EnvironmentalImpactHandler {

    /** How far an impact is broadcast, in blocks. */
    private static final double BROADCAST_RADIUS = 96.0D;

    private static final Map<String, TagKey<Block>> TAG_CACHE = new ConcurrentHashMap<>();
    private static final Set<ImpactKey> IMPACTS_THIS_TICK = new HashSet<>();
    private static long dedupeTick = Long.MIN_VALUE;

    /** One distinct impact this tick; a record gives exact equality instead of a hash that could collide. */
    private record ImpactKey(long position, EnvironmentalImpactPayload.Kind kind) {
    }

    private EnvironmentalImpactHandler() {
    }

    /**
     * Handles a shot that ended on a solid block.
     *
     * @param shooter the player who fired; must be server-side
     * @param hit     the authoritative block hit
     * @param state   the hit block state
     */
    public static void onBlockHit(ServerPlayer shooter, BlockHitResult hit, BlockState state) {
        if (!ArgConfig.impactEffectsEnabled() || shooter == null || hit == null
                || hit.getType() != HitResult.Type.BLOCK || state == null || state.isAir()
                || !state.getFluidState().isEmpty()) {
            return;
        }
        EnvironmentalEffectsData data = EnvironmentalEffects.current();
        if (!data.blockEffects().enabled()) {
            return;
        }
        ServerLevel level = shooter.level();
        BlockPos pos = hit.getBlockPos();
        if (!claim(pos, EnvironmentalImpactPayload.Kind.BLOCK, level.getGameTime())) {
            return;
        }

        String blockId = String.valueOf(BuiltInRegistries.BLOCK.getKey(state.getBlock()));
        SurfaceCategory category = SurfaceClassification.classify(state);
        ImpactResolution resolution = ImpactOverrideResolver.resolve(data.blockEffects().effects(), blockId,
                tag -> state.is(tagKey(tag)), category);

        List<EnvironmentalSpawn> spawns = new ArrayList<>(2);
        add(spawns, data.blockEffects().effects().blockDebris());
        if (!resolution.isSuppressed()) {
            add(spawns, resolution.spec());
        }
        if (spawns.isEmpty()) {
            return;
        }

        Direction face = hit.getDirection();
        Vec3 location = sanitize(hit.getLocation(), pos, face);
        EnvironmentalImpactPayload payload = new EnvironmentalImpactPayload(EnvironmentalImpactPayload.Kind.BLOCK,
                pos, blockId, (byte) face.ordinal(), location.x, location.y, location.z, face.getStepX(),
                face.getStepY(), face.getStepZ(), spawns);
        broadcast(level, shooter, location, payload);
    }

    /**
     * Handles a ray that crossed an air-to-water surface.
     *
     * @param shooter the player who fired
     * @param point   the surface entry point
     */
    public static void onWaterSurface(ServerPlayer shooter, TrailSampler.Point point) {
        if (shooter == null || point == null || !ArgConfig.impactEffectsEnabled()) {
            return;
        }
        WaterEffects water = EnvironmentalEffects.current().water();
        if (!water.enabled() || !water.surfaceImpact().enabled()) {
            return;
        }
        WaterEffects.SurfaceImpact surface = water.surfaceImpact();
        sendFluid(shooter, point, EnvironmentalImpactPayload.Kind.WATER, surface.foam(), surface.splash(),
                surface.droplets());
    }

    /**
     * Handles a ray that crossed an air-to-lava surface.
     *
     * @param shooter the player who fired
     * @param point   the surface entry point
     */
    public static void onLavaSurface(ServerPlayer shooter, TrailSampler.Point point) {
        if (shooter == null || point == null || !ArgConfig.impactEffectsEnabled()) {
            return;
        }
        LavaEffects lava = EnvironmentalEffects.current().lava();
        if (!lava.enabled() || !lava.surfaceImpact().enabled()) {
            return;
        }
        LavaEffects.SurfaceImpact surface = lava.surfaceImpact();
        sendFluid(shooter, point, EnvironmentalImpactPayload.Kind.LAVA, surface.foam(), surface.splash(),
                surface.droplets(), surface.smoke());
    }

    /** Clears the per-tick deduplication record; called when a world unloads or a server stops. */
    public static void reset() {
        IMPACTS_THIS_TICK.clear();
        dedupeTick = Long.MIN_VALUE;
    }

    private static void sendFluid(ServerPlayer shooter, TrailSampler.Point point, EnvironmentalImpactPayload.Kind kind,
                                  ParticleSpec... specs) {
        ServerLevel level = shooter.level();
        BlockPos pos = BlockPos.containing(point.x(), point.y(), point.z());
        // Deliberately no per-tick deduplication here. Every bullet that crosses the surface must produce its own splash,
        // including every pellet of one shotgun volley that lands on the same water block.
        List<EnvironmentalSpawn> spawns = new ArrayList<>(specs.length);
        for (ParticleSpec spec : specs) {
            add(spawns, spec);
        }
        if (spawns.isEmpty()) {
            return;
        }
        Vec3 location = new Vec3(point.x(), point.y(), point.z());
        EnvironmentalImpactPayload payload = new EnvironmentalImpactPayload(kind, pos, "", (byte) -1,
                location.x, location.y, location.z, 0.0D, 1.0D, 0.0D, spawns);
        broadcast(level, shooter, location, payload);
    }

    private static void broadcast(ServerLevel level, ServerPlayer shooter, Vec3 location,
                                  EnvironmentalImpactPayload payload) {
        double radiusSqr = BROADCAST_RADIUS * BROADCAST_RADIUS;
        int sent = 0;
        for (ServerPlayer target : level.players()) {
            if (target != shooter && target.distanceToSqr(location.x, location.y, location.z) > radiusSqr) {
                continue;
            }
            if (!Services.NETWORK.canSendToPlayer(target, EnvironmentalImpactPayload.TYPE)) {
                continue;
            }
            Services.NETWORK.sendToPlayer(target, payload);
            sent++;
        }
        Constants.LOG.debug("[ARG] Environmental {} impact at {} sent to {} player(s)", payload.kind(),
                payload.pos(), sent);
    }

    private static void add(List<EnvironmentalSpawn> spawns, ParticleSpec spec) {
        EnvironmentalSpawn spawn = EnvironmentalSpawn.of(spec);
        if (spawn != null && spawns.size() < EnvironmentalImpactPayload.MAX_SPAWNS) {
            spawns.add(spawn);
        }
    }

    private static boolean claim(BlockPos pos, EnvironmentalImpactPayload.Kind kind, long gameTime) {
        if (gameTime != dedupeTick) {
            dedupeTick = gameTime;
            IMPACTS_THIS_TICK.clear();
        }
        return IMPACTS_THIS_TICK.add(new ImpactKey(pos.asLong(), kind));
    }

    private static Vec3 sanitize(Vec3 location, BlockPos pos, Direction face) {
        if (location != null && Double.isFinite(location.x) && Double.isFinite(location.y)
                && Double.isFinite(location.z)) {
            return location;
        }
        return Vec3.atCenterOf(pos).relative(face, 0.5D);
    }

    private static TagKey<Block> tagKey(String tag) {
        return TAG_CACHE.computeIfAbsent(tag, id -> TagKey.create(Registries.BLOCK, Identifier.parse(id)));
    }
}

