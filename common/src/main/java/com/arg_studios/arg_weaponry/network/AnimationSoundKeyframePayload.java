package com.arg_studios.arg_weaponry.network;

import com.arg_studios.arg_weaponry.Constants;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Client to server: "my animation just reached this sound keyframe - let the players around me hear it too".
 *
 * <h2>Why the client reports it</h2>
 * <p>A keyframe is reached by an animation clock, and animation clocks live on the client: the clip that plays, and the
 * moment it reaches a keyframe, are decided by the view controller from the player's own input. The server has no clock
 * to consult, so the client that heard the keyframe says so, and the server broadcasts it to everyone <em>else</em>
 * with vanilla's sound packet - the same shape the firing sound already uses in {@code WeaponSoundBroadcast}, where the
 * shooter is excluded so the sound is never heard twice.</p>
 *
 * <h2>What the server trusts</h2>
 * <p>Nothing about the effect except the identifier, and that only as a direct sound event: the server does not look the
 * sound up in its own registry (a content-pack sound lives in the clients' registries, exactly as for a gunshot), and it
 * clamps the volume and pitch to the range a sound may play at. The identifier is validated, and each sender has a small
 * per-second budget so a client cannot use the relay as a sound spam amplifier.</p>
 *
 * @param effect the sound identifier as written in the animation, {@code namespace:path}
 * @param volume the playback volume the keyframe declared
 * @param pitch  the playback pitch the keyframe declared
 */
public record AnimationSoundKeyframePayload(String effect, float volume, float pitch) implements CustomPacketPayload {

    /** The payload identifier. */
    public static final Type<AnimationSoundKeyframePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Constants.MOD_ID, "animation_sound_keyframe"));

    /** The codec: the identifier, the volume and the pitch. */
    public static final StreamCodec<FriendlyByteBuf, AnimationSoundKeyframePayload> CODEC =
            StreamCodec.of(AnimationSoundKeyframePayload::write, AnimationSoundKeyframePayload::read);

    /** The longest identifier a keyframe may relay. */
    public static final int MAX_EFFECT_LENGTH = 128;

    public AnimationSoundKeyframePayload {
        if (effect == null) {
            throw new IllegalArgumentException("A sound keyframe must name a sound");
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private static void write(FriendlyByteBuf buffer, AnimationSoundKeyframePayload payload) {
        buffer.writeUtf(payload.effect(), MAX_EFFECT_LENGTH);
        buffer.writeFloat(payload.volume());
        buffer.writeFloat(payload.pitch());
    }

    private static AnimationSoundKeyframePayload read(FriendlyByteBuf buffer) {
        return new AnimationSoundKeyframePayload(buffer.readUtf(MAX_EFFECT_LENGTH), buffer.readFloat(),
                buffer.readFloat());
    }
}
