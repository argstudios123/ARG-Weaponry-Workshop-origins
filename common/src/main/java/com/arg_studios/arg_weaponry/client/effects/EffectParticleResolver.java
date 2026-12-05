package com.arg_studios.arg_weaponry.client.effects;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.network.EnvironmentalSpawn;
import com.arg_studios.arg_weaponry.weapon.effects.EnvironmentalParticleOptions;
import com.arg_studios.arg_weaponry.weapon.effects.EnvironmentalParticleType;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Resolves a particle identifier from a payload into a spawnable {@link ParticleOptions}.
 *
 * <p>Three cases are supported, and each one is explicit:</p>
 * <ul>
 *     <li>{@code minecraft:block} becomes a {@link BlockParticleOption} carrying the <em>actual</em> impacted block state,
 *     which is what makes block debris look like the block that was hit;</li>
 *     <li>an ARG-managed identifier becomes {@link EnvironmentalParticleOptions} with the recipe's parameters;</li>
 *     <li>a vanilla simple particle such as {@code minecraft:smoke} is used as it is.</li>
 * </ul>
 *
 * <p>A missing or unsupported identifier is reported once and skipped. It never throws, because a payload naming a
 * particle a client does not have must not disconnect that client.</p>
 */
public final class EffectParticleResolver {

    private static final String BLOCK_PARTICLE = "minecraft:block";

    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();

    private EffectParticleResolver() {
    }

    /**
     * @param spawn       the resolved recipe
     * @param debrisState the impacted block state, used by {@code minecraft:block}; may be {@code null}
     * @return the options to spawn, or {@code null} when this client cannot render the recipe
     */
    public static ParticleOptions resolve(EnvironmentalSpawn spawn, BlockState debrisState, boolean waterBound) {
        if (spawn == null || spawn.count() <= 0) {
            return null;
        }
        String reference = spawn.particle();
        if (BLOCK_PARTICLE.equals(reference)) {
            if (debrisState == null || debrisState.isAir()) {
                return null;
            }
            return new BlockParticleOption(ParticleTypes.BLOCK, debrisState);
        }
        Identifier identifier = Identifier.tryParse(reference);
        if (identifier == null) {
            warnOnce(reference, "is not a valid identifier");
            return null;
        }
        ParticleType<?> type = BuiltInRegistries.PARTICLE_TYPE.getValue(identifier);
        if (type == null) {
            warnOnce(reference, "is not registered on this client; the effect is skipped");
            return null;
        }
        if (type instanceof EnvironmentalParticleType argType) {
            return new EnvironmentalParticleOptions(argType, spawn.scale(), spawn.lifetime(), spawn.gravity(),
                    spawn.friction(), spawn.animationMode(), waterBound);
        }
        if (type instanceof SimpleParticleType simple) {
            return simple;
        }
        warnOnce(reference, "uses a particle option type this feature cannot construct; the effect is skipped");
        return null;
    }

    /** Forgets the reported identifiers; called on a resource reload and when leaving a world. */
    public static void clear() {
        WARNED.clear();
    }

    private static void warnOnce(String reference, String message) {
        if (WARNED.add(reference)) {
            Constants.LOG.warn("[ARG] Particle '{}' {}", reference, message);
        }
    }
}
