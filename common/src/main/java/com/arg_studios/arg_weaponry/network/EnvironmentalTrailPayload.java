package com.arg_studios.arg_weaponry.network;

import com.arg_studios.arg_weaponry.Constants;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/**
 * Server to client: the sampled underwater portion of one shot.
 *
 * <p>All spawn points travel in a single packet, capped by the payload itself, so a fast projectile or a long hitscan ray
 * cannot turn a trail into a burst of packets. The client only positions the particles: the counts, spread, scale and
 * lifetime are the server-resolved recipe, and a point is sent only when the server's own fluid traversal proved it lies
 * inside water.</p>
 *
 * @param spawn  the resolved bubble recipe
 * @param points the spawn points, in travel order
 */
public record EnvironmentalTrailPayload(EnvironmentalSpawn spawn, List<Point> points) implements CustomPacketPayload {

    /** The payload identifier. */
    public static final Type<EnvironmentalTrailPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Constants.MOD_ID, "environmental_trail"));

    /** The maximum number of spawn points one trail may carry. */
    public static final int MAX_POINTS = 128;

    /** The stream codec. */
    public static final StreamCodec<FriendlyByteBuf, EnvironmentalTrailPayload> CODEC =
            StreamCodec.of(EnvironmentalTrailPayload::write, EnvironmentalTrailPayload::read);

    public EnvironmentalTrailPayload {
        if (spawn == null) {
            throw new IllegalArgumentException("An environmental trail must carry a recipe");
        }
        List<Point> safe = points == null ? List.of() : points;
        if (safe.size() > MAX_POINTS) {
            throw new IllegalArgumentException("An environmental trail may carry at most " + MAX_POINTS + " points");
        }
        points = List.copyOf(safe);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /** @return whether this payload carries anything to spawn. */
    public boolean isEmpty() {
        return points.isEmpty() || spawn.count() <= 0;
    }

    private static void write(FriendlyByteBuf buffer, EnvironmentalTrailPayload payload) {
        payload.spawn.write(buffer);
        buffer.writeVarInt(payload.points.size());
        for (Point point : payload.points) {
            buffer.writeDouble(point.x());
            buffer.writeDouble(point.y());
            buffer.writeDouble(point.z());
        }
    }

    private static EnvironmentalTrailPayload read(FriendlyByteBuf buffer) {
        EnvironmentalSpawn spawn = EnvironmentalSpawn.read(buffer);
        int count = Math.min(MAX_POINTS, buffer.readVarInt());
        List<Point> points = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            points.add(new Point(buffer.readDouble(), buffer.readDouble(), buffer.readDouble()));
        }
        return new EnvironmentalTrailPayload(spawn, points);
    }

    /**
     * One spawn point on a trajectory.
     *
     * @param x the X coordinate
     * @param y the Y coordinate
     * @param z the Z coordinate
     */
    public record Point(double x, double y, double z) {
    }
}
