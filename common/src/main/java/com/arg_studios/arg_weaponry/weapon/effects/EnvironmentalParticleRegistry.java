package com.arg_studios.arg_weaponry.weapon.effects;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.SortedSet;

/**
 * Registers one ARG-managed particle type for every custom particle identifier the loaded documents reference.
 *
 * <h2>Why registration happens here</h2>
 * <p>Minecraft's particle-type registry is a real registry that freezes before any resource reload runs, and a particle
 * JSON only supplies sprites for a type that already exists. The identifiers that need a type are therefore collected from
 * the effect documents, which are loaded during {@code ArgWeaponry.init()} — before item and particle registration on both
 * loaders. {@code register()} is then called from the same safe registration point as the weapon items.</p>
 *
 * <h2>Lifecycle limitation</h2>
 * <p>Introducing a <strong>new</strong> particle identifier changes the registry and therefore requires a game restart: the
 * registry cannot accept entries after it is frozen, and a server/client registry mismatch cannot be repaired at runtime.
 * Changing the sprite list of an existing identifier, its PNG files or any effect setting is a resource change and is
 * picked up by a resource reload and by the content-pack reload path. A missing reference is reported once and skipped;
 * nothing throws.</p>
 */
public final class EnvironmentalParticleRegistry {

    private static final Map<String, EnvironmentalParticleType> TYPES = new LinkedHashMap<>();

    private EnvironmentalParticleRegistry() {
    }

    /**
     * Registers every referenced custom particle identifier that is not a vanilla id and not already registered.
     *
     * <p>Vanilla identifiers are never re-registered: {@code minecraft:block} has a dedicated option type and every other
     * vanilla id already exists. Identifiers are registered in sorted order so both loaders produce the same registry
     * layout for the same content.</p>
     *
     * @param data   the loaded configuration
     * @param report the report to collect diagnostics in
     */
    public static void register(EnvironmentalEffectsData data, ValidationReport report) {
        SortedSet<String> references = ParticleReferences.collect(data);
        int registered = 0;
        for (String reference : references) {
            if (reference.startsWith("minecraft:")) {
                continue;
            }
            ResourceId.Result parsed = ResourceId.tryParse(reference);
            if (!parsed.isValid()) {
                report.warning(ValidationReport.frameworkScope(), "effects", reference,
                        "The particle identifier is not valid: " + parsed.error() + ". It is skipped");
                continue;
            }
            Identifier identifier = Identifier.tryParse(reference);
            if (identifier == null) {
                report.warning(ValidationReport.frameworkScope(), "effects", reference,
                        "The particle identifier could not be converted to a game identifier. It is skipped");
                continue;
            }
            if (BuiltInRegistries.PARTICLE_TYPE.containsKey(identifier)) {
                if (!TYPES.containsKey(reference)) {
                    report.info(ValidationReport.frameworkScope(), "effects", reference,
                            "A particle type already exists for this identifier; the ARG registry leaves it untouched");
                }
                continue;
            }
            EnvironmentalParticleType type = new EnvironmentalParticleType();
            try {
                Registry.register(BuiltInRegistries.PARTICLE_TYPE, identifier, type);
            } catch (IllegalStateException exception) {
                report.error(ValidationReport.frameworkScope(), "effects", reference,
                        "The particle registry is already frozen, so this identifier cannot be registered. "
                                + "Restart the game after adding a new particle identifier");
                continue;
            } catch (IllegalArgumentException exception) {
                report.warning(ValidationReport.frameworkScope(), "effects", reference,
                        "The particle type could not be registered: " + exception.getMessage());
                continue;
            }
            TYPES.put(reference, type);
            registered++;
            report.info(ValidationReport.frameworkScope(), "effects", reference,
                    "Registered the ARG-managed particle type for this identifier");
        }
        Constants.LOG.info("[ARG] Environmental particle types registered: {} ({} referenced identifier(s))",
                registered, references.size());
    }

    /** @return every ARG-managed particle type, keyed by identifier, in registration order. */
    public static Map<String, EnvironmentalParticleType> types() {
        return Collections.unmodifiableMap(TYPES);
    }

    /** @return whether the identifier was registered by this registry. */
    public static boolean isRegistered(String reference) {
        return reference != null && TYPES.containsKey(reference);
    }

    /** @return the registered type for an identifier, or {@code null}. */
    public static EnvironmentalParticleType type(String reference) {
        return reference == null ? null : TYPES.get(reference);
    }

    /** Forgets the recorded types. The registry entries themselves cannot be removed; used by tests only. */
    public static void clearRecordedTypes() {
        TYPES.clear();
    }
}
