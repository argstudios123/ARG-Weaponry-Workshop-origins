package com.arg_studios.arg_weaponry.weapon.blockdestruction;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-side storage and cleanup for Block Destruction hit counters.
 *
 * <p>The tracker is server-thread owned. It caches block registry ids so a shot does not repeatedly resolve them, and it
 * never scans the world: block replacements clear one position through the {@code Level.setBlock} hook, while a periodic
 * server-tick sweep only walks the bounded counter map.</p>
 */
public final class BlockDestructionTracker {

    private static final BlockDestructionCounters COUNTERS =
            new BlockDestructionCounters(BlockDestructionDefaults.MAX_TRACKED_POSITIONS);
    private static final Map<Block, String> BLOCK_IDS = new ConcurrentHashMap<>();

    private static long nextCleanupGameTime;

    private BlockDestructionTracker() {
    }

    /**
     * Records one successful bullet impact.
     *
     * @param level    the server level the block belongs to
     * @param position the block position
     * @param weaponId the weapon item id
     * @param block    the hit block
     * @param gameTime current server game time
     * @return the accumulated hit count for this position and weapon
     */
    public static int recordHit(ServerLevel level, BlockPos position, String weaponId, Block block, long gameTime) {
        return COUNTERS.increment(dimensionId(level), position.asLong(), weaponId, blockId(block), gameTime);
    }

    /**
     * @param block a block
     * @return its registry id, cached for the lifetime of the process
     */
    public static String blockId(Block block) {
        if (block == null) {
            return "";
        }
        return BLOCK_IDS.computeIfAbsent(block, value -> String.valueOf(BuiltInRegistries.BLOCK.getKey(value)));
    }

    /**
     * Clears every weapon counter at one block position.
     *
     * @param level the level whose dimension scopes the position
     * @param pos   the changed block position
     */
    public static void clearPosition(Level level, BlockPos pos) {
        if (level == null || pos == null || COUNTERS.positionCount() == 0) {
            return;
        }
        COUNTERS.clearPosition(dimensionId(level), pos.asLong());
    }

    /**
     * @param level a level
     * @return the dimension registry id used in counter keys
     */
    public static String dimensionId(Level level) {
        return level == null ? "" : level.dimension().identifier().toString();
    }

    /** Drops every counter, the cleanup deadline and the id cache. */
    public static void clearAll() {
        COUNTERS.clearAll();
        BLOCK_IDS.clear();
        nextCleanupGameTime = 0L;
    }

    /**
     * Runs the bounded stale-counter cleanup, at most once every
     * {@link BlockDestructionDefaults#CLEANUP_INTERVAL_TICKS} ticks.
     *
     * @param server the running server
     */
    public static void serverTick(MinecraftServer server) {
        if (server == null) {
            return;
        }
        ServerLevel overworld = server.overworld();
        if (overworld == null) {
            return;
        }
        long gameTime = overworld.getGameTime();
        if (gameTime < nextCleanupGameTime) {
            return;
        }
        nextCleanupGameTime = gameTime + BlockDestructionDefaults.CLEANUP_INTERVAL_TICKS;
        COUNTERS.cleanup(gameTime, BlockDestructionDefaults.COUNTER_TTL_TICKS);
    }

    /** @return the number of tracked positions, for diagnostics. */
    public static int trackedPositions() {
        return COUNTERS.positionCount();
    }
}
