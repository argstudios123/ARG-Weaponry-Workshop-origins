package com.arg_studios.arg_weaponry.weapon.fluidimpacts;

/**
 * One configured fluid-impact sound: the sound event to play, its volume and its pitch.
 *
 * <p>The sound is a plain identifier rather than a {@code SoundEvent}, because the configuration is read and validated
 * before any registry exists. The runtime turns it into a variable-range sound event, the same way every other ARG
 * identifier-driven sound is played, so a vanilla sound, a sound registered by ARG Weaponry Workshop Origins and a sound
 * registered by another mod are all addressed identically.</p>
 *
 * <p>The volume and pitch are clamped into the accepted range here as well as in the parser, so a value built in code
 * can never escape the documented bounds.</p>
 *
 * @param sound  the sound event identifier, for example {@code minecraft:entity.generic.splash}
 * @param volume the playback volume
 * @param pitch  the playback pitch
 */
public record FluidImpactSound(String sound, float volume, float pitch) {

    public FluidImpactSound {
        sound = sound == null ? "" : sound.trim();
        volume = Float.isFinite(volume)
                ? Math.max(FluidImpactConfig.MIN_VOLUME, Math.min(FluidImpactConfig.MAX_VOLUME, volume))
                : FluidImpactDefaults.VOLUME;
        pitch = Float.isFinite(pitch)
                ? Math.max(FluidImpactConfig.MIN_PITCH, Math.min(FluidImpactConfig.MAX_PITCH, pitch))
                : FluidImpactDefaults.PITCH;
    }

    /** @return whether this entry names a sound at all */
    public boolean isUsable() {
        return !this.sound.isEmpty();
    }
}
