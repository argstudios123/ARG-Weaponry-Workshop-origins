package com.arg_studios.arg_weaponry.attachment.networking;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentVerdict;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Server to client: the outcome of one attachment request.
 *
 * <p>The approved <em>state</em> is not part of this payload. It travels on the item stack, because the attachment tree
 * lives in a network-synchronized data component: when the server writes the new tree, vanilla sends it with the stack
 * and the client's own screen reads it from there. This payload only carries the verdict, so the screen can show why a
 * request was refused - and so the client can never mistake its own optimistic view for the server's decision.</p>
 *
 * @param action       the request's action
 * @param slotPath     the request's slot path
 * @param attachmentId the request's attachment id
 * @param verdict      the server's decision
 * @param sequence     the request's sequence number
 */
public record AttachmentResultPayload(AttachmentRequestPayload.Action action, String slotPath, String attachmentId,
                                      AttachmentVerdict verdict, int sequence) implements CustomPacketPayload {

    /** The payload identifier. */
    public static final Type<AttachmentResultPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Constants.MOD_ID, "attachment_result"));

    /** The codec: action, slot path, attachment id, verdict, sequence. */
    public static final StreamCodec<FriendlyByteBuf, AttachmentResultPayload> CODEC =
            StreamCodec.of(AttachmentResultPayload::write, AttachmentResultPayload::read);

    public AttachmentResultPayload {
        if (action == null || verdict == null) {
            throw new IllegalArgumentException("An attachment result needs an action and a verdict");
        }
        slotPath = slotPath == null ? "" : slotPath;
        attachmentId = attachmentId == null ? "" : attachmentId;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private static void write(FriendlyByteBuf buffer, AttachmentResultPayload payload) {
        buffer.writeByte(payload.action().networkId());
        buffer.writeUtf(payload.slotPath(), AttachmentRequestPayload.MAX_SLOT_PATH);
        buffer.writeUtf(payload.attachmentId(), AttachmentRequestPayload.MAX_ATTACHMENT_ID);
        buffer.writeVarInt(payload.verdict().networkId());
        buffer.writeVarInt(payload.sequence());
    }

    private static AttachmentResultPayload read(FriendlyByteBuf buffer) {
        AttachmentRequestPayload.Action action = AttachmentRequestPayload.Action.byNetworkId(buffer.readUnsignedByte());
        String path = buffer.readUtf(AttachmentRequestPayload.MAX_SLOT_PATH);
        String id = buffer.readUtf(AttachmentRequestPayload.MAX_ATTACHMENT_ID);
        AttachmentVerdict verdict = AttachmentVerdict.byNetworkId(buffer.readVarInt());
        return new AttachmentResultPayload(action, path, id, verdict, buffer.readVarInt());
    }
}
