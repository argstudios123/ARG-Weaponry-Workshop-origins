package com.arg_studios.arg_weaponry.network;

import com.arg_studios.arg_weaponry.Constants;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Client to server: "may I open the recoil previewer?".
 *
 * <p>The packet carries only a request sequence and whether the player asked to open the tool now. It carries no username,
 * permission level, op flag or client verdict. The server answers with {@link RecoilPreviewAuthResultPayload} after
 * resolving the real player and its permission level itself.</p>
 *
 * @param sequence      a strictly increasing request number, echoed in the result
 * @param openRequested {@code true} for a keybind/config-screen open, {@code false} for a silent config-visibility probe
 */
public record RecoilPreviewAuthRequestPayload(int sequence, boolean openRequested) implements CustomPacketPayload {

    /** The payload identifier. */
    public static final Type<RecoilPreviewAuthRequestPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Constants.MOD_ID, "recoil_preview_auth_request"));

    /** The codec: sequence, then the open/probe flag. */
    public static final StreamCodec<FriendlyByteBuf, RecoilPreviewAuthRequestPayload> CODEC =
            StreamCodec.of(RecoilPreviewAuthRequestPayload::write, RecoilPreviewAuthRequestPayload::read);

    public RecoilPreviewAuthRequestPayload {
        if (sequence < 1) {
            throw new IllegalArgumentException("A preview authorization sequence must be positive");
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private static void write(FriendlyByteBuf buffer, RecoilPreviewAuthRequestPayload payload) {
        buffer.writeVarInt(payload.sequence());
        buffer.writeBoolean(payload.openRequested());
    }

    private static RecoilPreviewAuthRequestPayload read(FriendlyByteBuf buffer) {
        return new RecoilPreviewAuthRequestPayload(buffer.readVarInt(), buffer.readBoolean());
    }
}
