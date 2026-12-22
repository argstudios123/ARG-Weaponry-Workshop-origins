package com.arg_studios.arg_weaponry.network;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.platform.Services;
import com.arg_studios.arg_weaponry.weapon.audio.AnimationSoundRelay;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;


/**
 * The play-phase glue for sound keyframes: the client that reached a keyframe tells the server, and the server lets the
 * players around it hear the same sound.
 *
 * <p>The broadcast is the one the firing sound already uses ({@code WeaponSoundBroadcast}): vanilla's own sound packet
 * carrying a <em>direct</em> {@link SoundEvent}, played at the sender and excluding the sender, so the player whose
 * animation reached the keyframe never hears it twice and no new sound packet type is introduced.</p>
 *
 * <p>What is validated here is only what the server can know: the identifier is a well-formed {@code namespace:path},
 * the volume and pitch are clamped into the range a sound may play at, and each sender has a small per-second budget so
 * the relay cannot be used to flood other players with sounds. The effect itself is never looked up on the server - a
 * content-pack sound lives in the clients' registries.</p>
 */
public final class AnimationSoundKeyframeProtocol {

    /**
     * Declares the keyframe relay payload. One direction only: the client reports, the server broadcasts.
     *
     * @param network the loader's networking service
     * @param client  {@code true} on a physical client; the payload has no clientbound handler, so the flag is unused
     */
    public static void declarePayloads(INetworkService network, boolean client) {
        network.declareServerbound(INetworkService.Phase.PLAY, AnimationSoundKeyframePayload.TYPE,
                AnimationSoundKeyframePayload.CODEC, AnimationSoundKeyframeProtocol::onSoundKeyframe);
    }

    /**
     * Asks the server to play one sound keyframe to the players around its sender.
     *
     * @param effect the sound identifier as written in the animation
     * @param volume the volume the keyframe declared
     * @param pitch  the pitch the keyframe declared
     * @return {@code true} when the request was sent
     */
    public static boolean relay(ResourceId effect, float volume, float pitch) {
        if (effect == null) {
            return false;
        }
        try {
            Services.NETWORK.sendToServer(new AnimationSoundKeyframePayload(effect.asString(), volume, pitch));
            return true;
        } catch (RuntimeException exception) {
            // No connection (single player without a server channel, or a client still starting up): the local sound
            // has already played, so the relay is simply skipped.
            Constants.LOG.debug("[ARG] The sound keyframe '{}' could not be relayed: {}", effect.asString(),
                    exception.getMessage());
            return false;
        }
    }

    /**
     * Server side: broadcasts one keyframe sound to everyone except the player whose animation reached it.
     *
     * @param payload the reported keyframe
     * @param context the connection it arrived on
     */
    private static void onSoundKeyframe(AnimationSoundKeyframePayload payload, INetworkService.ServerContext context) {
        ServerPlayer player = context.player();
        if (player == null) {
            return;
        }
        Identifier location = Identifier.tryParse(AnimationSoundRelay.identifier(payload.effect()));
        if (location == null) {
            Constants.LOG.debug("[ARG] {} reported an unusable sound keyframe '{}'; nothing is broadcast",
                    player.getName().getString(), payload.effect());
            return;
        }
        if (!AnimationSoundRelay.takeBudget(player.getUUID(), System.currentTimeMillis())) {
            Constants.LOG.debug("[ARG] {} exceeded the sound keyframe budget ({} per second); the keyframe was dropped",
                    player.getName().getString(), AnimationSoundRelay.MAX_PER_SECOND);
            return;
        }
        player.level().playSound(player, player.getX(), player.getEyeY(), player.getZ(),
                SoundEvent.createVariableRangeEvent(location), SoundSource.PLAYERS,
                AnimationSoundRelay.volume(payload.volume()), AnimationSoundRelay.pitch(payload.pitch()));
    }
}
