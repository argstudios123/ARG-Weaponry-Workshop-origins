package com.arg_studios.arg_weaponry.client.effects;

import com.arg_studios.arg_weaponry.config.ArgConfig;
import com.arg_studios.arg_weaponry.network.EnvironmentalImpactPayload;
import com.arg_studios.arg_weaponry.network.EnvironmentalSpawn;
import com.arg_studios.arg_weaponry.network.EnvironmentalTrailPayload;
import com.arg_studios.arg_weaponry.weapon.effects.EffectBudget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * The client end of the environmental effects.
 *
 * <p>It spawns exactly what the server resolved, at the position the server reported. Every spawn is charged against a
 * per-tick budget, which keeps a high-rate automatic weapon from flooding the particle engine: the budget is shared by
 * every impact and trail of the tick, so a burst of packets cannot multiply the effect.</p>
 *
 * <p>Nothing here reads the effect documents. The recipes arrived resolved, so a client whose content packs differ from the
 * server's cannot produce a different effect; at worst it reports the particle it cannot resolve and skips it.</p>
 */
public final class EnvironmentalEffectClient {

    /** The furthest an impact is spawned from the local player, in blocks. */
    private static final double MAX_DISTANCE = 96.0D;

    private static final EffectBudget TICK_BUDGET = new EffectBudget(EffectBudget.DEFAULT_MAX_PARTICLES_PER_TICK);
    private static long budgetTick = Long.MIN_VALUE;

    private EnvironmentalEffectClient() {
    }

    /**
     * Handles one server-confirmed impact.
     *
     * @param payload the impact
     */
    public static void onImpact(EnvironmentalImpactPayload payload) {
        if (payload == null || !ArgConfig.impactEffectsEnabled()) {
            return;
        }
        ClientLevel level = activeLevel();
        if (level == null) {
            return;
        }
        chargeBudget(level);
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.player.position().distanceToSqr(payload.x(), payload.y(),
                payload.z()) > MAX_DISTANCE * MAX_DISTANCE) {
            return;
        }
        Vec3 normal = new Vec3(payload.normalX(), payload.normalY(), payload.normalZ());
        BlockState debris = debrisState(level, payload);
        for (EnvironmentalSpawn spawn : payload.spawns()) {
            spawn(level, spawn, payload.x(), payload.y(), payload.z(), normal, debris, false);
        }
    }

    /**
     * Handles one server-confirmed underwater trail.
     *
     * @param payload the trail
     */
    public static void onTrail(EnvironmentalTrailPayload payload) {
        if (payload == null || payload.isEmpty() || !ArgConfig.impactEffectsEnabled()) {
            return;
        }
        ClientLevel level = activeLevel();
        if (level == null) {
            return;
        }
        chargeBudget(level);
        Vec3 normal = new Vec3(0.0D, 1.0D, 0.0D);
        for (EnvironmentalTrailPayload.Point point : payload.points()) {
            if (TICK_BUDGET.exhausted()) {
                return;
            }
            // A trail is always inside water, so its particles are water-bound and pop at the surface.
            spawn(level, payload.spawn(), point.x(), point.y(), point.z(), normal, null, true);
        }
    }

    /** Drops the per-tick budget and the reported identifiers; called when leaving a world. */
    public static void reset() {
        TICK_BUDGET.reset();
        budgetTick = Long.MIN_VALUE;
        EffectParticleResolver.clear();
    }

    /** Re-resolves particle types after a resource reload. */
    public static void onResourceReload() {
        EffectParticleResolver.clear();
        TICK_BUDGET.reset();
    }

    private static void chargeBudget(ClientLevel level) {
        if (level.getGameTime() != budgetTick) {
            budgetTick = level.getGameTime();
            TICK_BUDGET.reset();
        }
    }

    private static void spawn(ClientLevel level, EnvironmentalSpawn spawn, double x, double y, double z, Vec3 normal,
                              BlockState debris, boolean waterBound) {
        if (spawn == null || TICK_BUDGET.exhausted()) {
            return;
        }
        int allowed = TICK_BUDGET.consumeUpTo(spawn.count());
        if (allowed <= 0) {
            return;
        }
        ParticleOptions options = EffectParticleResolver.resolve(spawn, debris, waterBound);
        if (options == null) {
            return;
        }
        RandomSource random = level.getRandom();
        double spread = spawn.spread();
        double speed = spawn.velocity();
        boolean surface = normal.y > 0.5D;
        for (int index = 0; index < allowed; index++) {
            double offsetX;
            double offsetY;
            double offsetZ;
            double velocityX;
            double velocityY;
            double velocityZ;
            if (waterBound) {
                // A bubble: a tiny isotropic drift and a very slow rise. Vanilla bubbles move this little.
                offsetX = (random.nextDouble() - 0.5D) * 2.0D * spread;
                offsetY = (random.nextDouble() - 0.5D) * 2.0D * spread;
                offsetZ = (random.nextDouble() - 0.5D) * 2.0D * spread;
                velocityX = (random.nextDouble() - 0.5D) * speed;
                velocityY = 0.005D + random.nextDouble() * 0.01D;
                velocityZ = (random.nextDouble() - 0.5D) * speed;
            } else if (surface) {
                // A splash: droplets thrown up and outward on their own arcs. Direction, speed and the small tangential
                // drift are all drawn per particle, so two impacts of the same weapon never produce the same spray.
                double angle = random.nextDouble() * Math.PI * 2.0D;
                double radial = speed * (0.30D + random.nextDouble() * 0.78D);
                double tangent = radial * (random.nextDouble() - 0.5D) * 0.35D;
                double horizontal = (random.nextDouble() - 0.5D) * 2.0D * spread;
                offsetX = Math.cos(angle) * horizontal;
                offsetY = (random.nextDouble() - 0.5D) * 2.0D * spread * 0.15D;
                offsetZ = Math.sin(angle) * horizontal;
                velocityX = Math.cos(angle) * radial - Math.sin(angle) * tangent;
                velocityY = speed * (0.70D + random.nextDouble() * 0.75D);
                velocityZ = Math.sin(angle) * radial + Math.cos(angle) * tangent;
            } else {
                // A block face: a small tangent burst around the impact normal.
                double angle = random.nextDouble() * Math.PI * 2.0D;
                double radial = speed * (0.25D + random.nextDouble() * 0.75D);
                double horizontal = (random.nextDouble() - 0.5D) * 2.0D * spread;
                offsetX = Math.cos(angle) * horizontal;
                offsetY = (random.nextDouble() - 0.5D) * 2.0D * spread;
                offsetZ = Math.sin(angle) * horizontal;
                velocityX = normal.x * speed + Math.cos(angle) * radial * 0.5D;
                velocityY = normal.y * speed + (random.nextDouble() - 0.5D) * radial * 0.5D;
                velocityZ = normal.z * speed + Math.sin(angle) * radial * 0.5D;
            }
            level.addParticle(options, x + offsetX, y + offsetY, z + offsetZ, velocityX, velocityY, velocityZ);
        }
    }

    private static BlockState debrisState(ClientLevel level, EnvironmentalImpactPayload payload) {
        BlockPos pos = payload.pos();
        BlockState state = level.getBlockState(pos);
        if (!state.isAir() && (payload.blockId().isEmpty() || payload.blockId().equals(blockId(state)))) {
            return state;
        }
        String id = payload.blockId();
        if (id.isEmpty()) {
            return state;
        }
        Identifier identifier = Identifier.tryParse(id);
        if (identifier == null || !BuiltInRegistries.BLOCK.containsKey(identifier)) {
            return null;
        }
        Block block = BuiltInRegistries.BLOCK.getValue(identifier);
        return block == null ? null : block.defaultBlockState();
    }

    private static String blockId(BlockState state) {
        return String.valueOf(BuiltInRegistries.BLOCK.getKey(state.getBlock()));
    }

    private static ClientLevel activeLevel() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.level;
    }
}

