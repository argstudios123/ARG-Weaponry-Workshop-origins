package com.arg_studios.arg_weaponry.client.bulletholes;

import com.arg_studios.arg_weaponry.config.ArgConfig;
import com.arg_studios.arg_weaponry.weapon.bulletholes.BulletHoleConfiguration;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * The block-break particles of one bullet impact.
 *
 * <p>The count is the weapon's {@code max_block_particles} and is deliberately small; nothing is spawned when the global
 * switch is off, when the weapon disabled Bullet Holes or when the count is zero. Only the local client spawns particles,
 * so automatic fire cannot multiply them by the number of players nearby.</p>
 */
public final class BulletHoleParticles {

    private static final double SURFACE_OFFSET = 0.02;

    private BulletHoleParticles() {
    }

    /**
     * Spawns the configured particles at one impact.
     *
     * @param configuration the weapon configuration
     * @param pos           the hit block
     * @param face          the hit face
     * @param location      the exact hit location
     */
    public static void spawn(BulletHoleConfiguration configuration, BlockPos pos, Direction face, Vec3 location) {
        if (!ArgConfig.bulletHolesEnabled() || configuration == null || !configuration.enabled()
                || pos == null || face == null || location == null) {
            return;
        }
        int count = configuration.maxBlockParticles();
        if (count <= 0) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null || minecraft.player == null) {
            return;
        }
        if (Vec3.atCenterOf(pos).distanceToSqr(minecraft.player.position())
                > com.arg_studios.arg_weaponry.weapon.bulletholes.BulletHoleDefaults.MAX_IMPACT_DISTANCE
                * com.arg_studios.arg_weaponry.weapon.bulletholes.BulletHoleDefaults.MAX_IMPACT_DISTANCE) {
            return;
        }
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) {
            return;
        }

        BlockParticleOption particle = new BlockParticleOption(ParticleTypes.BLOCK, state);
        RandomSource random = level.getRandom();
        double normalX = face.getStepX();
        double normalY = face.getStepY();
        double normalZ = face.getStepZ();
        for (int index = 0; index < count; index++) {
            double x = location.x + (random.nextDouble() - 0.5) * 0.2 + normalX * SURFACE_OFFSET;
            double y = location.y + (random.nextDouble() - 0.5) * 0.2 + normalY * SURFACE_OFFSET;
            double z = location.z + (random.nextDouble() - 0.5) * 0.2 + normalZ * SURFACE_OFFSET;
            double speed = 0.05 + random.nextDouble() * 0.1;
            double velocityX = normalX * speed + (random.nextDouble() - 0.5) * 0.1;
            double velocityY = normalY * speed + (random.nextDouble() - 0.5) * 0.1 + 0.02;
            double velocityZ = normalZ * speed + (random.nextDouble() - 0.5) * 0.1;
            level.addParticle(particle, x, y, z, velocityX, velocityY, velocityZ);
        }
    }
}
