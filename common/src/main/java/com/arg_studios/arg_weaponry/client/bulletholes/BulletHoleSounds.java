package com.arg_studios.arg_weaponry.client.bulletholes;

import com.arg_studios.arg_weaponry.config.ArgConfig;
import com.arg_studios.arg_weaponry.weapon.bulletholes.BulletHoleConfiguration;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/**
 * Local playback of one bullet-hole impact sound.
 *
 * <p>The sound id and volume arrive resolved from the server, because only the authoritative side knows which block was
 * hit. Playback is still gated on the local client's global switch and on the weapon configuration's independent sound
 * flag; a disabled sound never affects decal or particle creation.</p>
 */
public final class BulletHoleSounds {

    private BulletHoleSounds() {
    }

    /**
     * Plays one impact sound at the hit location.
     *
     * @param configuration the weapon configuration
     * @param soundId       the resolved sound identifier, may be {@code null}
     * @param volume        the configured impact volume
     * @param location      the hit location
     */
    public static void play(BulletHoleConfiguration configuration, String soundId, float volume, Vec3 location) {
        if (!ArgConfig.bulletHolesEnabled() || configuration == null || !configuration.enabled()
                || !configuration.soundsEnabled() || soundId == null || soundId.isBlank()
                || location == null || !Float.isFinite(volume) || volume <= 0.0F) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null || minecraft.player == null) {
            return;
        }
        if (location.distanceToSqr(minecraft.player.position())
                > com.arg_studios.arg_weaponry.weapon.bulletholes.BulletHoleDefaults.MAX_IMPACT_DISTANCE
                * com.arg_studios.arg_weaponry.weapon.bulletholes.BulletHoleDefaults.MAX_IMPACT_DISTANCE) {
            return;
        }
        Identifier identifier = Identifier.tryParse(soundId);
        if (identifier == null) {
            return;
        }
        float clamped = Math.min(volume, com.arg_studios.arg_weaponry.weapon.bulletholes.BulletHoleDefaults.MAX_IMPACT_VOLUME);
        level.playLocalSound(location.x, location.y, location.z, SoundEvent.createVariableRangeEvent(identifier),
                SoundSource.BLOCKS, clamped, 1.0F, false);
    }
}
