package com.arg_studios.arg_weaponry.network;

import com.arg_studios.arg_weaponry.Constants;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;

/**
 * Client to server: "stop inspecting the weapon in this hand".
 *
 * <p>The aim input interrupts an inspection (a sight alignment outranks looking at the weapon), so the client ends the
 * clip the moment the button goes down and tells the server to end the session in the same instant. Without the message the
 * server would keep its authoritative session - and would refuse the player's next inspection request until the
 * interrupted one timed out - while the client had already released the weapon.</p>
 *
 * <p>Carries a hand and nothing else: a cancellation has no outcome to replay, so it needs no sequence number. The server
 * only cancels the session of the player that sent it.</p>
 *
 * @param hand the hand whose inspection must end
 */
public record WeaponInspectCancelPayload(InteractionHand hand) implements CustomPacketPayload {

    /** The payload identifier. */
    public static final Type<WeaponInspectCancelPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Constants.MOD_ID, "weapon_inspect_cancel"));

    /** The codec: one byte for the hand. */
    public static final StreamCodec<FriendlyByteBuf, WeaponInspectCancelPayload> CODEC =
            StreamCodec.of(WeaponInspectCancelPayload::write, WeaponInspectCancelPayload::read);

    public WeaponInspectCancelPayload {
        if (hand == null) {
            throw new IllegalArgumentException("An inspection cancellation must name a hand");
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private static void write(FriendlyByteBuf buffer, WeaponInspectCancelPayload payload) {
        buffer.writeByte(payload.hand().ordinal());
    }

    private static WeaponInspectCancelPayload read(FriendlyByteBuf buffer) {
        int hand = buffer.readUnsignedByte();
        if (hand >= InteractionHand.values().length) {
            throw new IllegalArgumentException("Unknown hand id " + hand + " in an inspection cancellation");
        }
        return new WeaponInspectCancelPayload(InteractionHand.values()[hand]);
    }
}
