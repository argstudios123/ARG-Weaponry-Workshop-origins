package com.arg_studios.arg_weaponry.weapon.effects;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Classifies a hit block into a {@link SurfaceCategory}.
 *
 * <p>The classification is derived from the block's <strong>sound type</strong>, not from a table of block identifiers.
 * That is a property every block already has, it covers vanilla and modded blocks alike, and a modded block that reuses a
 * vanilla material is classified exactly like the vanilla block it imitates. Nothing is hardcoded, so a pack does not have
 * to register its blocks with ARG for the material effects to work.</p>
 *
 * <p>The break sound is checked in addition to the shared {@link SoundType} instance, because a mod may construct its own
 * {@code SoundType} that reuses a vanilla break sound instead of referencing the vanilla constant.</p>
 *
 * <p>Classification never spawns anything and never mutates the world: it is a pure query used by the impact handler after
 * the authoritative shot has already been resolved.</p>
 */
public final class SurfaceClassification {

    private SurfaceClassification() {
    }

    /**
     * @param state the hit block state, may be {@code null}
     * @return the material family, never {@code null}
     */
    @SuppressWarnings("deprecation")
    // NeoForge marks BlockState#getSoundType() deprecated in favour of its positional extension
    // (IBlockStateExtension#getSoundType(LevelReader, BlockPos, Entity)). That extension does not exist on Fabric and this
    // class is shared common code, so the vanilla method is the only cross-loader query. It returns the block's own sound
    // type, which is exactly what the classification needs.
    public static SurfaceCategory classify(BlockState state) {
        if (state == null) {
            return SurfaceCategory.DEFAULT;
        }
        SoundType sound = state.getSoundType();
        if (sound == null) {
            return SurfaceCategory.DEFAULT;
        }
        if (sound == SoundType.GLASS || sound.getBreakSound() == SoundEvents.GLASS_BREAK) {
            return SurfaceCategory.GLASS;
        }
        if (sound == SoundType.METAL || sound.getBreakSound() == SoundEvents.METAL_BREAK) {
            return SurfaceCategory.METAL;
        }
        if (sound == SoundType.WOOD || sound.getBreakSound() == SoundEvents.WOOD_BREAK) {
            return SurfaceCategory.WOOD;
        }
        if (sound == SoundType.STONE || sound.getBreakSound() == SoundEvents.STONE_BREAK) {
            return SurfaceCategory.STONE;
        }
        return SurfaceCategory.DEFAULT;
    }
}
