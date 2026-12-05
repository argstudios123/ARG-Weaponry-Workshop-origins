package com.arg_studios.arg_weaponry.network;

import com.arg_studios.arg_weaponry.Constants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/**
 * Server to client: one fully resolved impact whose particles the client should spawn locally.
 *
 * <p>The payload carries the <em>resolved</em> recipes, not the effect documents. The server has already applied the
 * global master switch, the surface classification, the override priority and the budgets, so the client cannot disagree
 * with it or re-derive a different effect from a pack it happens to be missing.</p>
 *
 * <p>Particles are named by identifier and never by a registered object. Particle types are a built-in registry that is
 * not synchronised, so a numeric registry id would be unsafe as soon as one side has a gunpack the other does not. The
 * client resolves the identifier against its own registry and reports a missing one once, instead of crashing.</p>
 *
 * @param kind    what was hit
 * @param pos     the hit block position (the containing block for a fluid)
 * @param blockId the hit block's registry id, or an empty string for a fluid
 * @param face    the hit face ordinal, or {@code -1} for a fluid surface
 * @param x       the exact hit X
 * @param y       the exact hit Y
 * @param z       the exact hit Z
 * @param normalX the surface normal X
 * @param normalY the surface normal Y
 * @param normalZ the surface normal Z
 * @param spawns  the recipes to spawn, in order
 */
public record EnvironmentalImpactPayload(Kind kind, BlockPos pos, String blockId, byte face, double x, double y,
                                         double z, double normalX, double normalY, double normalZ,
                                         List<EnvironmentalSpawn> spawns) implements CustomPacketPayload {

    /** The payload identifier. */
    public static final Type<EnvironmentalImpactPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Constants.MOD_ID, "environmental_impact"));

    /** The maximum number of recipes one impact may carry. */
    public static final int MAX_SPAWNS = 8;

    /** The stream codec. */
    public static final StreamCodec<FriendlyByteBuf, EnvironmentalImpactPayload> CODEC =
            StreamCodec.of(EnvironmentalImpactPayload::write, EnvironmentalImpactPayload::read);

    public EnvironmentalImpactPayload {
        if (kind == null) {
            throw new IllegalArgumentException("An environmental impact must name its kind");
        }
        if (pos == null) {
            throw new IllegalArgumentException("An environmental impact must name a block position");
        }
        blockId = blockId == null ? "" : blockId;
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
            throw new IllegalArgumentException("An environmental impact needs a finite location");
        }
        if (!Double.isFinite(normalX) || !Double.isFinite(normalY) || !Double.isFinite(normalZ)) {
            throw new IllegalArgumentException("An environmental impact needs a finite normal");
        }
        List<EnvironmentalSpawn> safe = spawns == null ? List.of() : spawns;
        if (safe.size() > MAX_SPAWNS) {
            throw new IllegalArgumentException("An environmental impact may carry at most " + MAX_SPAWNS + " recipes");
        }
        spawns = List.copyOf(safe);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /** @return the hit face, or {@code null} when the impact is a fluid surface. */
    public Direction faceDirection() {
        return face < 0 || face >= Direction.values().length ? null : Direction.values()[face];
    }

    private static void write(FriendlyByteBuf buffer, EnvironmentalImpactPayload payload) {
        buffer.writeByte(payload.kind.ordinal());
        buffer.writeBlockPos(payload.pos);
        buffer.writeUtf(payload.blockId, 256);
        buffer.writeByte(payload.face);
        buffer.writeDouble(payload.x);
        buffer.writeDouble(payload.y);
        buffer.writeDouble(payload.z);
        buffer.writeDouble(payload.normalX);
        buffer.writeDouble(payload.normalY);
        buffer.writeDouble(payload.normalZ);
        buffer.writeByte(payload.spawns.size());
        for (EnvironmentalSpawn spawn : payload.spawns) {
            spawn.write(buffer);
        }
    }

    private static EnvironmentalImpactPayload read(FriendlyByteBuf buffer) {
        Kind kind = Kind.values()[Math.floorMod(buffer.readUnsignedByte(), Kind.values().length)];
        BlockPos pos = buffer.readBlockPos();
        String blockId = buffer.readUtf(256);
        byte face = buffer.readByte();
        double x = buffer.readDouble();
        double y = buffer.readDouble();
        double z = buffer.readDouble();
        double normalX = buffer.readDouble();
        double normalY = buffer.readDouble();
        double normalZ = buffer.readDouble();
        int count = Math.min(MAX_SPAWNS, buffer.readUnsignedByte());
        List<EnvironmentalSpawn> spawns = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            spawns.add(EnvironmentalSpawn.read(buffer));
        }
        return new EnvironmentalImpactPayload(kind, pos, blockId, face, x, y, z, normalX, normalY, normalZ, spawns);
    }

    /** What was hit. */
    public enum Kind {
        /** A solid block. */
        BLOCK,
        /** A water surface. */
        WATER,
        /** A lava surface. */
        LAVA
    }
}
