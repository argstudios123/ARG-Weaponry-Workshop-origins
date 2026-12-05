package com.arg_studios.arg_weaponry.client.effects;

import com.arg_studios.arg_weaponry.weapon.effects.EnvironmentalParticleOptions;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

/**
 * The one client provider every ARG-managed particle type uses.
 *
 * <p>Minecraft builds the provider once per particle type and hands it that type's {@link SpriteSet}, which is filled from
 * the type's own native {@code particles/<id>.json} sprite list. A gunpack therefore only has to ship the sprite list and
 * the PNGs; no provider, registry entry or Java class is needed per texture.</p>
 *
 * <p>Two renderers are chosen by the identifier alone, so a pack never needs Java to pick one:</p>
 * <ul>
 *     <li>an identifier ending in {@code _foam} is the flat foam disk left on a fluid surface;</li>
 *     <li>everything else is the ordinary 2D sprite particle, including the animated splash sheets, the droplets, the
 *     block debris and the underwater bubbles.</li>
 * </ul>
 * <p>Because the provider is created per particle type, the decision is taken once and reused for every spawn of that
 * type instead of being recomputed for each particle. A foam identifier that resolves no sprite falls back to the 2D
 * particle instead of vanishing, so the effect always stays visible.</p>
 */
public final class EnvironmentalParticleProvider implements ParticleProvider<EnvironmentalParticleOptions> {

    /** The suffix that selects the flat foam disk renderer. */
    private static final String FOAM_SUFFIX = "_foam";

    private final SpriteSet sprites;

    /** Resolved on the first spawn: this provider instance belongs to exactly one particle type. */
    private boolean foam;
    private boolean classified;

    /**
     * @param sprites the sprite set of the type this provider belongs to
     */
    public EnvironmentalParticleProvider(SpriteSet sprites) {
        this.sprites = sprites;
    }

    @Override
    public Particle createParticle(EnvironmentalParticleOptions options, ClientLevel level, double x, double y,
                                   double z, double xAux, double yAux, double zAux, RandomSource random) {
        if (options == null || sprites == null) {
            return null;
        }
        if (isFoam(options)) {
            FoamDiskParticle foamDisk = FoamDiskParticle.create(level, x, y, z, sprites, options);
            if (foamDisk != null) {
                return foamDisk;
            }
        }
        // The fallback is the original 2D sprite animation, used by the splash, the droplets and every other effect.
        return new ImpactParticle(level, x, y, z, xAux, yAux, zAux, sprites, options, random);
    }

    private boolean isFoam(EnvironmentalParticleOptions options) {
        if (!classified) {
            Identifier id = BuiltInRegistries.PARTICLE_TYPE.getKey(options.type());
            foam = id != null && id.getPath().endsWith(FOAM_SUFFIX);
            classified = true;
        }
        return foam;
    }
}

