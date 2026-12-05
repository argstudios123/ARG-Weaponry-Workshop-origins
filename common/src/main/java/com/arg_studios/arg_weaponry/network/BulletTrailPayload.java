package com.arg_studios.arg_weaponry.network;

import com.arg_studios.arg_weaponry.Constants;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/**
 * Server to client: one shot's bullet trail.
 *
 * <p>It carries exactly the two points the server already used for the authoritative ray - the muzzle-side ray start and
 * the point where the ray stopped - and the weapon item id. The client resolves the trail's whole appearance from its own
 * copy of the weapon definition, so no configuration travels and a changed gunpack is picked up without a protocol change.</p>
 *
 * <p>This is presentation only. It cannot create, move or damage anything, and a missing or rejected packet only means no
 * streak is drawn.</p>
 *
 * @param weaponId the fired weapon's item id, used to resolve the content pack's configuration
 * @param start    the ray start, in world coordinates
 * @param end      the ray end (the entity hit, the block hit or the range limit), in world coordinates
 */
public record BulletTrailPayload(String weaponId, Vec3 start, Vec3 end) implements CustomPacketPayload {

    /** The payload identifier. */
    public static final Type<BulletTrailPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Constants.MOD_ID, "bullet_trail"));

    /** The longest trail accepted from the wire, in blocks; a longer one would be a malformed packet. */
    public static final double MAX_LENGTH = 512.0D;

    /** The codec: weapon id, then the two points. */
    public static final StreamCodec<FriendlyByteBuf, BulletTrailPayload> CODEC =
            StreamCodec.of(BulletTrailPayload::write, BulletTrailPayload::read);

    public BulletTrailPayload {
        if (weaponId == null || weaponId.isBlank() || Identifier.tryParse(weaponId) == null) {
            throw new IllegalArgumentException("A bullet trail must name a weapon identifier");
        }
        if (!isFinite(start) || !isFinite(end)) {
            throw new IllegalArgumentException("A bullet trail needs finite end points");
        }
        if (start.distanceToSqr(end) > MAX_LENGTH * MAX_LENGTH) {
            throw new IllegalArgumentException("A bullet trail may not be longer than " + MAX_LENGTH + " blocks");
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private static boolean isFinite(Vec3 vector) {
        return vector != null && Double.isFinite(vector.x) && Double.isFinite(vector.y) && Double.isFinite(vector.z);
    }

    private static void write(FriendlyByteBuf buffer, BulletTrailPayload payload) {
        buffer.writeUtf(payload.weaponId, 256);
        writeVec(buffer, payload.start);
        writeVec(buffer, payload.end);
    }

    private static BulletTrailPayload read(FriendlyByteBuf buffer) {
        String weaponId = buffer.readUtf(256);
        Vec3 start = readVec(buffer);
        Vec3 end = readVec(buffer);
        return new BulletTrailPayload(weaponId, start, end);
    }

    private static void writeVec(FriendlyByteBuf buffer, Vec3 vector) {
        buffer.writeDouble(vector.x);
        buffer.writeDouble(vector.y);
        buffer.writeDouble(vector.z);
    }

    private static Vec3 readVec(FriendlyByteBuf buffer) {
        return new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble());
    }
}
