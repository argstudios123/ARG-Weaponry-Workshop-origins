package com.arg_studios.arg_weaponry.network;

import com.arg_studios.arg_weaponry.Constants;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Server to client: the authoritative answer to a previewer authorization request.
 *
 * <p>The client opens the screen only when {@link #granted()} is {@code true} in a result whose sequence matches its own
 * pending request. The permission level is informational; it is not a client-side authority.</p>
 *
 * @param sequence        the request sequence being answered
 * @param granted         whether the server allows the tool
 * @param permissionLevel the server-resolved permission level, {@code 0..4}
 * @param openRequested   whether the request was an explicit open rather than a visibility probe
 * @param reason          a short server-generated explanation
 */
public record RecoilPreviewAuthResultPayload(int sequence, boolean granted, int permissionLevel, boolean openRequested,
                                             String reason) implements CustomPacketPayload {

    /** Longest reason string accepted by the codec. */
    public static final int MAX_REASON_LENGTH = 160;

    /** The payload identifier. */
    public static final Type<RecoilPreviewAuthResultPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Constants.MOD_ID, "recoil_preview_auth_result"));

    /** The codec: sequence, decision, level, request kind and reason. */
    public static final StreamCodec<FriendlyByteBuf, RecoilPreviewAuthResultPayload> CODEC =
            StreamCodec.of(RecoilPreviewAuthResultPayload::write, RecoilPreviewAuthResultPayload::read);

    public RecoilPreviewAuthResultPayload {
        if (sequence < 1) {
            throw new IllegalArgumentException("A preview authorization result sequence must be positive");
        }
        permissionLevel = Math.max(0, Math.min(PreviewAuthorizationPolicy.MAX_PERMISSION_LEVEL, permissionLevel));
        reason = reason == null ? "" : reason;
        if (reason.length() > MAX_REASON_LENGTH) {
            reason = reason.substring(0, MAX_REASON_LENGTH);
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private static void write(FriendlyByteBuf buffer, RecoilPreviewAuthResultPayload payload) {
        buffer.writeVarInt(payload.sequence());
        buffer.writeBoolean(payload.granted());
        buffer.writeVarInt(payload.permissionLevel());
        buffer.writeBoolean(payload.openRequested());
        buffer.writeUtf(payload.reason(), MAX_REASON_LENGTH);
    }

    private static RecoilPreviewAuthResultPayload read(FriendlyByteBuf buffer) {
        return new RecoilPreviewAuthResultPayload(buffer.readVarInt(), buffer.readBoolean(), buffer.readVarInt(),
                buffer.readBoolean(), buffer.readUtf(MAX_REASON_LENGTH));
    }
}
