package com.arg_studios.arg_weaponry.network;

import com.arg_studios.arg_weaponry.weapon.effects.ParticleSpec;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;

/**
 * One resolved particle recipe on the wire.
 *
 * <p>It is a separate top-level record so both the impact and the trail payload can carry the exact same recipe without
 * duplicating the validation or the encoding. Every numeric value is clamped here as well as on the sender, so a malformed
 * or hostile payload can never ask the client for an unbounded spawn.</p>
 *
 * @param particle  the particle identifier
 * @param count     how many particles one spawn point produces
 * @param spread    positional jitter, in blocks
 * @param velocity  initial speed along the surface normal
 * @param scale     the quad scale
 * @param lifetime  the lifetime in ticks; {@code 0} means the provider default
 * @param gravity   the gravity factor
 * @param friction  the friction factor
 * @param animation the sprite animation mode ordinal
 */
public record EnvironmentalSpawn(String particle, int count, float spread, float velocity, float scale, int lifetime,
                                 float gravity, float friction, byte animation) {

    public EnvironmentalSpawn {
        if (particle == null || Identifier.tryParse(particle) == null) {
            throw new IllegalArgumentException("'" + particle + "' is not a particle identifier");
        }
        count = Math.max(0, Math.min(ParticleSpec.MAX_COUNT, count));
        spread = sanitize(spread, 0.0F, (float) ParticleSpec.MAX_SPREAD, (float) ParticleSpec.DEFAULT_SPREAD);
        velocity = sanitize(velocity, 0.0F, (float) ParticleSpec.MAX_VELOCITY, (float) ParticleSpec.DEFAULT_VELOCITY);
        scale = sanitize(scale, (float) ParticleSpec.MIN_SCALE, (float) ParticleSpec.MAX_SCALE,
                (float) ParticleSpec.DEFAULT_SCALE);
        lifetime = Math.max(0, Math.min(ParticleSpec.MAX_LIFETIME, lifetime));
        gravity = sanitize(gravity, (float) -ParticleSpec.MAX_GRAVITY, (float) ParticleSpec.MAX_GRAVITY, 0.0F);
        friction = sanitize(friction, 0.0F, 1.0F, (float) ParticleSpec.DEFAULT_FRICTION);
        animation = (byte) Math.floorMod(animation, ParticleSpec.Animation.values().length);
    }

    /**
     * @param spec the recipe
     * @return the wire form, or {@code null} when the recipe is not usable
     */
    public static EnvironmentalSpawn of(ParticleSpec spec) {
        if (spec == null || !spec.isUsable()) {
            return null;
        }
        return new EnvironmentalSpawn(spec.particle(), spec.count(), (float) spec.spread(), (float) spec.velocity(),
                (float) spec.scale(), spec.lifetime(), (float) spec.gravity(), (float) spec.friction(),
                (byte) spec.animation().ordinal());
    }

    /** @return the resolved animation mode. */
    public ParticleSpec.Animation animationMode() {
        return ParticleSpec.Animation.values()[Math.floorMod(animation, ParticleSpec.Animation.values().length)];
    }

    private static float sanitize(float value, float min, float max, float fallback) {
        return Float.isFinite(value) ? Math.max(min, Math.min(max, value)) : fallback;
    }

    void write(FriendlyByteBuf buffer) {
        buffer.writeUtf(particle, 256);
        buffer.writeVarInt(count);
        buffer.writeFloat(spread);
        buffer.writeFloat(velocity);
        buffer.writeFloat(scale);
        buffer.writeVarInt(lifetime);
        buffer.writeFloat(gravity);
        buffer.writeFloat(friction);
        buffer.writeByte(animation);
    }

    static EnvironmentalSpawn read(FriendlyByteBuf buffer) {
        return new EnvironmentalSpawn(buffer.readUtf(256), buffer.readVarInt(), buffer.readFloat(),
                buffer.readFloat(), buffer.readFloat(), buffer.readVarInt(), buffer.readFloat(), buffer.readFloat(),
                buffer.readByte());
    }
}
