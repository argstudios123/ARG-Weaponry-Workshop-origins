package com.arg_studios.arg_weaponry.network;

import com.arg_studios.arg_weaponry.Constants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/**
 * Server to client: one bullet impact that should leave a decal and its presentation effects.
 *
 * <p>One packet is sent per impact to each player close enough to see or hear it. It carries only the facts the client
 * cannot derive: which weapon fired, which block face was hit and where. The client resolves the texture, particle count,
 * size, lifetime, render distance and sound mapping from its own copy of the weapon definition, so no configuration is
 * duplicated on the wire.</p>
 *
 * <p>The sound id is resolved on the server and omitted when the weapon disabled its impact sound. It is therefore
 * possible to receive a packet with a {@code null} sound, which still creates the decal and the particles. The packet is
 * only sent when the global master switch and the weapon's own {@code enabled} flag allow it.</p>
 *
 * @param weaponId     the fired weapon's item id
 * @param pos          the hit block position
 * @param face         the hit face
 * @param location     the exact hit location
 * @param soundId      the resolved impact sound, or {@code null} when sounds are disabled
 * @param impactVolume the configured impact volume
 */
public record BulletHoleImpactPayload(String weaponId, BlockPos pos, Direction face, Vec3 location,
                                      String soundId, float impactVolume) implements CustomPacketPayload {

    /** The payload identifier. */
    public static final Type<BulletHoleImpactPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Constants.MOD_ID, "bullet_hole_impact"));

    /** The codec: weapon id, block position, face, hit location, optional sound and volume. */
    public static final StreamCodec<FriendlyByteBuf, BulletHoleImpactPayload> CODEC =
            StreamCodec.of(BulletHoleImpactPayload::write, BulletHoleImpactPayload::read);

    public BulletHoleImpactPayload {
        if (weaponId == null || weaponId.isBlank()) {
            throw new IllegalArgumentException("A bullet-hole impact must name a weapon");
        }
        if (pos == null) {
            throw new IllegalArgumentException("A bullet-hole impact must name a block position");
        }
        if (face == null) {
            throw new IllegalArgumentException("A bullet-hole impact must name a block face");
        }
        if (location == null || !Double.isFinite(location.x) || !Double.isFinite(location.y)
                || !Double.isFinite(location.z)) {
            throw new IllegalArgumentException("A bullet-hole impact needs a finite hit location");
        }
        if (!Float.isFinite(impactVolume) || impactVolume < 0.0F) {
            throw new IllegalArgumentException("A bullet-hole impact volume must be finite and non-negative");
        }
        if (soundId != null && (soundId.isBlank() || Identifier.tryParse(soundId) == null)) {
            throw new IllegalArgumentException("'" + soundId + "' is not a sound identifier");
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private static void write(FriendlyByteBuf buffer, BulletHoleImpactPayload payload) {
        buffer.writeUtf(payload.weaponId, 256);
        buffer.writeBlockPos(payload.pos);
        buffer.writeByte(payload.face.ordinal());
        buffer.writeDouble(payload.location.x);
        buffer.writeDouble(payload.location.y);
        buffer.writeDouble(payload.location.z);
        buffer.writeBoolean(payload.soundId != null);
        if (payload.soundId != null) {
            buffer.writeUtf(payload.soundId, 256);
        }
        buffer.writeFloat(payload.impactVolume);
    }

    private static BulletHoleImpactPayload read(FriendlyByteBuf buffer) {
        String weaponId = buffer.readUtf(256);
        BlockPos pos = buffer.readBlockPos();
        int faceId = buffer.readUnsignedByte();
        if (faceId >= Direction.values().length) {
            throw new IllegalArgumentException("Unknown face id " + faceId + " in a bullet-hole impact");
        }
        Vec3 location = new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble());
        String soundId = buffer.readBoolean() ? buffer.readUtf(256) : null;
        float volume = buffer.readFloat();
        return new BulletHoleImpactPayload(weaponId, pos, Direction.values()[faceId], location, soundId, volume);
    }
}
