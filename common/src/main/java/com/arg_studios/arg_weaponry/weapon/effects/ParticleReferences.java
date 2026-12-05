package com.arg_studios.arg_weaponry.weapon.effects;

import java.util.Map;
import java.util.SortedSet;
import java.util.TreeSet;

/**
 * Collects every particle identifier a configuration refers to.
 *
 * <p>This is the bridge between data and the particle registry. Minecraft's particle-type registry freezes before any
 * resource reload runs, so the identifiers that need a registered type must be known <em>before</em> registration closes.
 * Collecting them from the already-loaded effect documents is what makes that possible without guessing at file names.</p>
 *
 * <p>The class is pure and returns a sorted set, so the registration order is deterministic on both loaders even when the
 * pack scan order or the map iteration order changes.</p>
 */
public final class ParticleReferences {

    private ParticleReferences() {
    }

    /**
     * @param data the loaded configuration, may be {@code null}
     * @return every distinct particle identifier the configuration names, sorted; never {@code null}
     */
    public static SortedSet<String> collect(EnvironmentalEffectsData data) {
        SortedSet<String> references = new TreeSet<>();
        if (data == null) {
            return references;
        }
        EnvironmentalEffectsData.DefaultEffects defaults = data.blockEffects();
        if (defaults != null) {
            collect(references, defaults.effects());
        }
        WaterEffects water = data.water();
        if (water != null) {
            add(references, water.surfaceImpact().foam());
            add(references, water.surfaceImpact().splash());
            add(references, water.surfaceImpact().droplets());
            add(references, water.underwaterTrail().bubble());
        }
        LavaEffects lava = data.lava();
        if (lava != null) {
            add(references, lava.surfaceImpact().foam());
            add(references, lava.surfaceImpact().splash());
            add(references, lava.surfaceImpact().droplets());
            add(references, lava.surfaceImpact().smoke());
        }
        return references;
    }

    private static void collect(SortedSet<String> references, ImpactEffectSet set) {
        if (set == null) {
            return;
        }
        add(references, set.blockDebris());
        add(references, set.defaultImpact());
        collect(references, set.surfaceOverrides());
        collect(references, set.blockOverrides());
        collect(references, set.tagOverrides());
    }

    private static void collect(SortedSet<String> references, Map<String, ParticleSpecOverride> overrides) {
        for (ParticleSpecOverride override : overrides.values()) {
            if (override != null && override.particle() != null) {
                references.add(override.particle());
            }
        }
    }

    private static void add(SortedSet<String> references, ParticleSpec spec) {
        if (spec != null && spec.particle() != null) {
            references.add(spec.particle());
        }
    }
}
