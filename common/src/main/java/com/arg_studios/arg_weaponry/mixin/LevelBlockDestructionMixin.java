package com.arg_studios.arg_weaponry.mixin;

import com.arg_studios.arg_weaponry.weapon.blockdestruction.BlockDestructionTracker;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Clears Block Destruction counters when a server-side block position changes.
 *
 * <p>Every server block replacement, destruction, piston move, explosion and modded {@code setBlock} goes through
 * {@link Level#setBlock(BlockPos, BlockState, int, int)}. Clearing by exact position here means a counter can never be
 * inherited by a different block placed at the same coordinates. The tracker is empty for weapons that do not enable the
 * feature, so the hook is effectively free in that case.</p>
 */
@Mixin(Level.class)
public abstract class LevelBlockDestructionMixin {

    @Inject(method = "setBlock", at = @At("RETURN"))
    private void argWeaponry$clearBlockDestructionCounters(BlockPos pos, BlockState state, int updateFlags,
                                                            int updateLimit,
                                                            CallbackInfoReturnable<Boolean> callback) {
        Level level = (Level) (Object) this;
        if (callback.getReturnValueZ() && !level.isClientSide()) {
            BlockDestructionTracker.clearPosition(level, pos);
        }
    }
}
