package com.arg_studios.arg_weaponry.weapon.blockdestruction;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.config.ArgConfig;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;


public final class BlockDestructionService {

    private static final Map<String, TagKey<Block>> TAG_CACHE = new ConcurrentHashMap<>();

    private BlockDestructionService() {
    }


    public static void onBlockHit(ServerPlayer shooter, WeaponDefinition definition, Identifier weaponItemId,
                                  BlockHitResult hit) {
        if (shooter == null || definition == null || weaponItemId == null || hit == null
                || hit.getType() != HitResult.Type.BLOCK) {
            return;
        }
        if (!ArgConfig.blockDestructionEnabled()) {
            return;
        }
        BlockDestructionConfig config = definition.blockDestruction();
        if (config == null) {
            config = BlockDestructionDefaults.defaults();
        }
        if (!config.isActive(true)) {
            return;
        }

        ServerLevel level = shooter.level();
        BlockPos pos = hit.getBlockPos();
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) {
            return;
        }

        String blockId = BlockDestructionTracker.blockId(state.getBlock());
        int threshold = config.requiredShots(blockId, tag -> state.is(tagKey(tag)));
        if (threshold <= 0) {
            return;
        }

        int hits = BlockDestructionTracker.recordHit(level, pos, weaponItemId.toString(), state.getBlock(),
                level.getGameTime());
        if (hits < threshold) {
            return;
        }

        boolean destroyed = level.destroyBlock(pos, false, shooter, 512);
        if (destroyed) {
            // The Level.setBlock hook also clears the position; doing it here is immediate and explicit.
            BlockDestructionTracker.clearPosition(level, pos);
        } else {
            Constants.LOG.debug("[ARG] Block destruction for '{}' at {} reached {} hit(s) but the block could not be "
                    + "removed", blockId, pos, hits);
        }
    }

    /**
     * Advances the stale-counter cleanup once per server tick.
     *
     * @param server the running server
     */
    public static void serverTick(MinecraftServer server) {
        if (!ArgConfig.blockDestructionEnabled()) {
            if (BlockDestructionTracker.trackedPositions() > 0) {
                BlockDestructionTracker.clearAll();
            }
            return;
        }
        BlockDestructionTracker.serverTick(server);
    }

    /** Clears every counter; called when a server starts or stops. */
    public static void clearAll() {
        BlockDestructionTracker.clearAll();
        TAG_CACHE.clear();
    }

    private static TagKey<Block> tagKey(String tag) {
        return TAG_CACHE.computeIfAbsent(tag, value -> TagKey.create(Registries.BLOCK, Identifier.parse(value)));
    }
}
