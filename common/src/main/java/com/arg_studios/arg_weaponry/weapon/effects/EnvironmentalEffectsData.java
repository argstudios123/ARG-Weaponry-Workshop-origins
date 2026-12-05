package com.arg_studios.arg_weaponry.weapon.effects;

/**
 * The complete environmental-effects configuration.
 *
 * <p>It is assembled from the three documents a content pack may provide, merged deterministically by
 * {@link EnvironmentalEffectLoader}. The object is immutable, so the server thread can read it without locking while a
 * resource reload produces a replacement instance.</p>
 *
 * @param blockEffects the block-impact document, including its own top-level {@code enabled} flag
 * @param water        the water document
 * @param lava         the lava document
 */
public record EnvironmentalEffectsData(DefaultEffects blockEffects, WaterEffects water, LavaEffects lava) {

    public EnvironmentalEffectsData {
        blockEffects = blockEffects == null ? DefaultEffects.disabled() : blockEffects;
        water = water == null ? WaterEffects.defaults() : water;
        lava = lava == null ? LavaEffects.defaults() : lava;
    }

    /** @return the documented Java defaults, used when a pack provides no document at all. */
    public static EnvironmentalEffectsData defaults() {
        return new EnvironmentalEffectsData(DefaultEffects.defaults(), WaterEffects.defaults(), LavaEffects.defaults());
    }

    /**
     * @param enabled whether the block-impact document is enabled
     * @param effects the block-impact configuration
     */
    public record DefaultEffects(boolean enabled, ImpactEffectSet effects) {

        public DefaultEffects {
            effects = effects == null ? ImpactEffectSet.EMPTY : effects;
        }

        /** @return a document that produces no block particles. */
        public static DefaultEffects disabled() {
            return new DefaultEffects(false, ImpactEffectSet.EMPTY);
        }

        /** @return the documented default document. */
        public static DefaultEffects defaults() {
            ImpactEffectSet effects = new ImpactEffectSet(
                    new ParticleSpec(true, "minecraft:block", 4, 0.12D, 0.12D, 1.0D, 0, 0.06D,
                            ParticleSpec.DEFAULT_FRICTION, ParticleSpec.Animation.RANDOM),
                    new ParticleSpec(true, "arg_pack:bullet_impact", 2, 0.06D, 0.09D, 0.5D, 8, 0.08D,
                            0.98D, ParticleSpec.Animation.RANDOM),
                    java.util.Map.of(),
                    java.util.Map.of(),
                    java.util.Map.of());
            return new DefaultEffects(true, effects);
        }
    }
}
