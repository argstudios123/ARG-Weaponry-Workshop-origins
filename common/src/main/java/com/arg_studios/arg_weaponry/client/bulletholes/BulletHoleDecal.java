package com.arg_studios.arg_weaponry.client.bulletholes;

import com.arg_studios.arg_weaponry.weapon.bulletholes.BulletHoleBudget;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;

/**
 * One bullet-hole decal.
 *
 * <p>A decal is a plain value: no entity is spawned, no block entity is created and no chunk data is written. It stores
 * the four world-space corners computed at impact time, the face normal, its stable depth layer and per-decal normal
 * offset, the packed light and its own lifetime and render distance, so the renderer can draw it without touching the
 * world.</p>
 */
final class BulletHoleDecal {

    private static final double BOX_EPSILON = 1.0E-6;

    final Block block;
    final BlockPos pos;
    final Direction face;
    final Identifier texture;
    final int depthLayer;
    final double depthOffset;
    final double[] corners;
    final float normalX;
    final float normalY;
    final float normalZ;
    final int light;
    final long expiresAt;
    final int fadeTicks;
    final double maxDistance;
    final AABB bounds;
    final AABB supportBox;

    BulletHoleDecal(Block block, BlockPos pos, Direction face, Identifier texture, int depthLayer,
                    double depthOffset, double[] corners, int light, long expiresAt, int fadeTicks,
                    double maxDistance, AABB supportBox) {
        this.block = block;
        this.pos = pos;
        this.face = face;
        this.texture = texture;
        this.depthLayer = depthLayer;
        this.depthOffset = depthOffset;
        this.corners = corners == null ? new double[0] : corners.clone();
        this.normalX = face.getStepX();
        this.normalY = face.getStepY();
        this.normalZ = face.getStepZ();
        this.light = light;
        this.expiresAt = expiresAt;
        this.fadeTicks = fadeTicks;
        this.maxDistance = maxDistance;
        this.supportBox = supportBox;

        double minX = this.corners[0];
        double minY = this.corners[1];
        double minZ = this.corners[2];
        double maxX = minX;
        double maxY = minY;
        double maxZ = minZ;
        for (int index = 3; index < this.corners.length; index += 3) {
            minX = Math.min(minX, this.corners[index]);
            minY = Math.min(minY, this.corners[index + 1]);
            minZ = Math.min(minZ, this.corners[index + 2]);
            maxX = Math.max(maxX, this.corners[index]);
            maxY = Math.max(maxY, this.corners[index + 1]);
            maxZ = Math.max(maxZ, this.corners[index + 2]);
        }
        this.bounds = new AABB(minX, minY, minZ, maxX, maxY, maxZ).inflate(0.01);
    }

    boolean isExpired(long gameTime) {
        return BulletHoleBudget.isExpired(gameTime, expiresAt);
    }

    int alpha(long gameTime) {
        return BulletHoleBudget.alpha(gameTime, expiresAt, fadeTicks);
    }

    double centerX() {
        return (bounds.minX + bounds.maxX) * 0.5;
    }

    double centerY() {
        return (bounds.minY + bounds.maxY) * 0.5;
    }

    double centerZ() {
        return (bounds.minZ + bounds.maxZ) * 0.5;
    }

    boolean supportBoxStillPresent(VoxelShape shape) {
        return shape != null && !shape.isEmpty() && supportBoxPresent(supportBox, shape.toAabbs());
    }

    /**
     * @return the local support box as {minX, minY, minZ, maxX, maxY, maxZ}, or {@code null}
     */
    double[] supportBoxBounds() {
        return supportBox == null ? null
                : new double[]{supportBox.minX, supportBox.minY, supportBox.minZ,
                supportBox.maxX, supportBox.maxY, supportBox.maxZ};
    }

    private static boolean supportBoxPresent(AABB supportBox, List<AABB> boxes) {
        if (supportBox == null || boxes == null || boxes.isEmpty()) {
            return false;
        }
        for (AABB box : boxes) {
            if (sameBox(box, supportBox)) {
                return true;
            }
        }
        return false;
    }

    private static boolean sameBox(AABB first, AABB second) {
        return Math.abs(first.minX - second.minX) <= BOX_EPSILON
                && Math.abs(first.minY - second.minY) <= BOX_EPSILON
                && Math.abs(first.minZ - second.minZ) <= BOX_EPSILON
                && Math.abs(first.maxX - second.maxX) <= BOX_EPSILON
                && Math.abs(first.maxY - second.maxY) <= BOX_EPSILON
                && Math.abs(first.maxZ - second.maxZ) <= BOX_EPSILON;
    }
}
