package com.arg_studios.arg_weaponry.weapon.effects;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

/**
 * The one ARG-managed particle type used for every effect document particle.
 *
 * <p>A content pack names a particle identifier such as {@code my_pack:titanium_sparks}; the ARG registry creates one
 * instance of this class for that identifier before the particle registry freezes. Every instance shares the same
 * implementation and the same client {@code ParticleProvider}, and the per-spawn appearance travels in
 * {@link EnvironmentalParticleOptions}.</p>
 *
 * <p>This is the only viable way to make a gunpack's arbitrary particle identifier behave like a native particle type:
 * Minecraft requires a registered {@code ParticleType} before it will even read the matching
 * {@code assets/<namespace>/particles/<path>.json} sprite list. Adding a <em>new</em> identifier therefore needs a game
 * restart (the registry is frozen), while changing its textures, sprite list or effect settings is picked up by the
 * normal resource reload and content-pack reload.</p>
 */
public final class EnvironmentalParticleType extends ParticleType<EnvironmentalParticleOptions> {

    private final MapCodec<EnvironmentalParticleOptions> codec;
    private final StreamCodec<? super RegistryFriendlyByteBuf, EnvironmentalParticleOptions> streamCodec;

    public EnvironmentalParticleType() {
        super(false);
        this.codec = EnvironmentalParticleOptions.codec(this);
        this.streamCodec = EnvironmentalParticleOptions.streamCodec(this);
    }

    @Override
    public MapCodec<EnvironmentalParticleOptions> codec() {
        return codec;
    }

    @Override
    public StreamCodec<? super RegistryFriendlyByteBuf, EnvironmentalParticleOptions> streamCodec() {
        return streamCodec;
    }
}
