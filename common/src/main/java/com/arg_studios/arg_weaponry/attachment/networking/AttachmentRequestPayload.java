package com.arg_studios.arg_weaponry.attachment.networking;

import com.arg_studios.arg_weaponry.Constants;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Client to server: "install or remove this attachment on the weapon I am holding".
 *
 * <p>An intent, and nothing else. It names an <em>action</em>, a slot path, an attachment id and a request sequence. It
 * carries no definition, no compatibility result, no zoom, no model and no verdict: the server resolves the held stack,
 * the definition, the host's connectors and its policy from its own registries and decides on its own. That is the same
 * contract {@code WeaponInspectPayload} follows, and it is what makes a modified client unable to install anything the
 * content does not allow.</p>
 *
 * @param action       what to do
 * @param slotPath     the slot path the request refers to, for example {@code scope} or {@code scope/accessory}
 * @param attachmentId the attachment to install, as written; empty for a removal
 * @param sequence     a strictly increasing request number, used for replay protection
 */
public record AttachmentRequestPayload(Action action, String slotPath, String attachmentId, int sequence)
        implements CustomPacketPayload {

    /** The payload identifier. */
    public static final Type<AttachmentRequestPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Constants.MOD_ID, "attachment_request"));

    /** The longest slot path the codec reads. */
    public static final int MAX_SLOT_PATH = 512;

    /** The longest attachment id the codec reads. */
    public static final int MAX_ATTACHMENT_ID = 255;

    /** The codec: one byte for the action, two strings, a var-int sequence. */
    public static final StreamCodec<FriendlyByteBuf, AttachmentRequestPayload> CODEC =
            StreamCodec.of(AttachmentRequestPayload::write, AttachmentRequestPayload::read);

    public AttachmentRequestPayload {
        if (action == null) {
            throw new IllegalArgumentException("An attachment request must name an action");
        }
        slotPath = slotPath == null ? "" : slotPath.trim();
        attachmentId = attachmentId == null ? "" : attachmentId.trim();
        if (sequence < 1) {
            throw new IllegalArgumentException("An attachment request sequence must be positive but is " + sequence);
        }
        if (slotPath.length() > MAX_SLOT_PATH) {
            throw new IllegalArgumentException("The slot path is longer than " + MAX_SLOT_PATH + " characters");
        }
        if (attachmentId.length() > MAX_ATTACHMENT_ID) {
            throw new IllegalArgumentException("The attachment id is longer than " + MAX_ATTACHMENT_ID
                    + " characters");
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /**
     * The preset name a preset action refers to.
     *
     * <p>The three preset actions reuse the request's attachment id field for it rather than adding a second payload type:
     * the field is already the request's free-text argument and a preset is never combined with an attachment id.</p>
     *
     * @return the preset name, or an empty string for an install or a removal
     */
    public String presetName() {
        return action.isPreset() ? attachmentId : "";
    }

    /** @return whether this request is about a preset rather than an installation. */
    public boolean isPreset() {
        return action.isPreset();
    }

    /** What the client asks for. */
    public enum Action {

        /** Install {@link #attachmentId()} at {@link #slotPath()}. */
        INSTALL(1),

        /** Remove whatever is installed at {@link #slotPath()}, including everything on it. */
        REMOVE(2),

        /**
         * Store the weapon's current configuration as a preset named {@link #presetName()}.
         *
         * <p>The client names the preset and nothing else: the server snapshots its own authoritative tree, so a modified
         * client cannot save a configuration the weapon does not actually have.</p>
         */
        SAVE_PRESET(3),

        /**
         * Apply the preset named {@link #presetName()}. The server replays every entry through the authority before it
         * writes anything, so a stale preset is refused whole rather than half-applied.
         */
        LOAD_PRESET(4),

        /** Forget the preset named {@link #presetName()}. */
        DELETE_PRESET(5);

        private final int networkId;

        Action(int networkId) {
            this.networkId = networkId;
        }

        /** @return the stable wire value. */
        public int networkId() {
            return networkId;
        }

        /** @return whether this action concerns a preset instead of one installed attachment. */
        public boolean isPreset() {
            return this == SAVE_PRESET || this == LOAD_PRESET || this == DELETE_PRESET;
        }

        /**
         * @param id a wire value
         * @return the action
         * @throws IllegalArgumentException when the id belongs to no action
         */
        public static Action byNetworkId(int id) {
            for (Action action : values()) {
                if (action.networkId == id) {
                    return action;
                }
            }
            throw new IllegalArgumentException("Unknown attachment action id " + id);
        }
    }

    private static void write(FriendlyByteBuf buffer, AttachmentRequestPayload payload) {
        buffer.writeByte(payload.action().networkId());
        buffer.writeUtf(payload.slotPath(), MAX_SLOT_PATH);
        buffer.writeUtf(payload.attachmentId(), MAX_ATTACHMENT_ID);
        buffer.writeVarInt(payload.sequence());
    }

    private static AttachmentRequestPayload read(FriendlyByteBuf buffer) {
        Action action = Action.byNetworkId(buffer.readUnsignedByte());
        String path = buffer.readUtf(MAX_SLOT_PATH);
        String id = buffer.readUtf(MAX_ATTACHMENT_ID);
        return new AttachmentRequestPayload(action, path, id, buffer.readVarInt());
    }
}
