package com.arg_studios.arg_weaponry.weapon.effects;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

import java.util.Locale;

/**
 * The options of one ARG-managed sprite particle.
 *
 * <p>Minecraft's {@code SimpleParticleType} carries no data, so it cannot express the {@code scale}, {@code lifetime},
 * {@code gravity} or {@code friction} an effect document configures. This type does, which is what lets a single
 * registered particle type serve every effect that names it while each spawn keeps its own appearance.</p>
 *
 * <p>The type reference is part of the options, exactly like {@code BlockParticleOption}: the registry id comes from the
 * type, and the codecs only describe the payload. The options are created on the client from the impact payload's plain
 * fields, so no particle option is ever decoded from an untrusted network stream for this feature.</p>
 *
 * @param type      the registered particle type these options belong to
 * @param scale     the quad size multiplier
 * @param lifetime  the lifetime in ticks; {@code 0} means "use the provider default"
 * @param gravity   the direct per-tick downward acceleration; a negative value rises
 * @param friction  the per-tick velocity damping factor
 * @param animation how the sprite is selected
 * @param waterBound whether the particle must be removed as soon as it leaves water (a bubble)
 */
public record EnvironmentalParticleOptions(ParticleType<EnvironmentalParticleOptions> type, float scale, int lifetime,
                                           float gravity, float friction, ParticleSpec.Animation animation,
                                           boolean waterBound)
        implements ParticleOptions {

    private static final Codec<ParticleSpec.Animation> ANIMATION_CODEC = Codec.STRING.xmap(
            key -> {
                ParticleSpec.Animation animation = ParticleSpec.Animation.fromJson(key);
                return animation == null ? ParticleSpec.Animation.AGE : animation;
            },
            animation -> animation.name().toLowerCase(Locale.ROOT));

    public EnvironmentalParticleOptions {
        scale = Float.isFinite(scale) ? Math.max(0.01F, Math.min(4.0F, scale)) : 1.0F;
        lifetime = Math.max(0, lifetime);
        gravity = Float.isFinite(gravity) ? Math.max(-4.0F, Math.min(4.0F, gravity)) : 0.0F;
        friction = Float.isFinite(friction) ? Math.max(0.0F, Math.min(1.0F, friction)) : 0.98F;
        animation = animation == null ? ParticleSpec.Animation.AGE : animation;
    }

    /**
     * @param type the registered type
     * @return the map codec used by the registry machinery
     */
    public static MapCodec<EnvironmentalParticleOptions> codec(ParticleType<EnvironmentalParticleOptions> type) {
        return RecordCodecBuilder.mapCodec(instance -> instance.group(
                Codec.FLOAT.optionalFieldOf("scale", 1.0F).forGetter(EnvironmentalParticleOptions::scale),
                Codec.INT.optionalFieldOf("lifetime", 0).forGetter(EnvironmentalParticleOptions::lifetime),
                Codec.FLOAT.optionalFieldOf("gravity", 0.0F).forGetter(EnvironmentalParticleOptions::gravity),
                Codec.FLOAT.optionalFieldOf("friction", 0.98F).forGetter(EnvironmentalParticleOptions::friction),
                ANIMATION_CODEC.optionalFieldOf("animation", ParticleSpec.Animation.AGE)
                        .forGetter(EnvironmentalParticleOptions::animation),
                Codec.BOOL.optionalFieldOf("water_bound", false)
                        .forGetter(EnvironmentalParticleOptions::waterBound)
        ).apply(instance, (scale, lifetime, gravity, friction, animation, waterBound) ->
                new EnvironmentalParticleOptions(type, scale, lifetime, gravity, friction, animation, waterBound)));
    }

    /**
     * @param type the registered type
     * @return the stream codec used by the registry machinery
     */
    public static StreamCodec<? super RegistryFriendlyByteBuf, EnvironmentalParticleOptions> streamCodec(
            ParticleType<EnvironmentalParticleOptions> type) {
        return StreamCodec.of(
                (buffer, options) -> {
                    buffer.writeFloat(options.scale());
                    buffer.writeVarInt(options.lifetime());
                    buffer.writeFloat(options.gravity());
                    buffer.writeFloat(options.friction());
                    buffer.writeByte(options.animation().ordinal());
                    buffer.writeBoolean(options.waterBound());
                },
                buffer -> new EnvironmentalParticleOptions(type, buffer.readFloat(), buffer.readVarInt(),
                        buffer.readFloat(), buffer.readFloat(),
                        ParticleSpec.Animation.values()[Math.floorMod(buffer.readUnsignedByte(),
                                ParticleSpec.Animation.values().length)],
                        buffer.readBoolean()));
    }

    @Override
    public ParticleType<EnvironmentalParticleOptions> getType() {
        return type;
    }
}
