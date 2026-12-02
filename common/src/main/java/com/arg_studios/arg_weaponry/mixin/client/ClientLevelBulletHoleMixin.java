package com.arg_studios.arg_weaponry.mixin.client;

import com.arg_studios.arg_weaponry.client.bulletholes.BulletHoleDecals;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Invalidates bullet-hole decals immediately when their supporting block changes.
 *
 * <p>Two entry points cover every client-side block update:</p>
 * <ul>
 *   <li>{@code ClientLevel.setBlock} handles local changes, prediction corrections and any modded call that changes the
 *   state through the normal client-level API;</li>
 *   <li>{@code ClientLevel.setServerVerifiedBlockState} handles packet-driven updates. Multi-block section updates call
 *   it once per changed position, so explosions, pistons and server-side destruction are covered as well. It bypasses the
 *   {@code setBlock} override by calling the superclass directly, which is why both hooks are needed.</li>
 * </ul>
 *
 * <p>The hook only runs after the state was actually written, and the decal store answers in constant time when it holds
 * no decals. Decals on neighbouring blocks are not touched because the store is indexed by exact block position.</p>
 */
@Mixin(ClientLevel.class)
public abstract class ClientLevelBulletHoleMixin {

    /**
     * Invalidates decals after a successful local/normal client block write.
     *
     * @param pos        the changed position
     * @param newState   the new state
     * @param updateFlag vanilla update flags
     * @param updateLimit vanilla update limit
     * @param callback   the return-value callback
     */
    @Inject(method = "setBlock", at = @At("RETURN"))
    private void argWeaponry$invalidateBulletHolesAfterSetBlock(BlockPos pos, BlockState newState, int updateFlag,
                                                                 int updateLimit,
                                                                 CallbackInfoReturnable<Boolean> callback) {
        if (callback.getReturnValueZ()) {
            BulletHoleDecals.onBlockChanged(pos, newState);
        }
    }

    /**
     * Invalidates decals after a packet-driven block update.
     *
     * @param pos        the changed position
     * @param newState   the new state
     * @param updateFlag vanilla update flags
     * @param callback   the injection callback
     */
    @Inject(method = "setServerVerifiedBlockState", at = @At("RETURN"))
    private void argWeaponry$invalidateBulletHolesAfterVerifiedUpdate(BlockPos pos, BlockState newState,
                                                                       int updateFlag, CallbackInfo callback) {
        BulletHoleDecals.onBlockChanged(pos, newState);
    }
}
