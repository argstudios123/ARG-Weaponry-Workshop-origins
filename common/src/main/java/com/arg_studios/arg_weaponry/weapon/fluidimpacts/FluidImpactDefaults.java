package com.arg_studios.arg_weaponry.weapon.fluidimpacts;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The Java defaults of the Fluid Impacts feature.
 *
 * <p>Every value a weapon may leave out of its {@code advanced_features → fluid_impacts} entry lives here, and
 * {@link FluidImpactConfig#defaults()} reads them from this one place, so changing a default never touches the parser.
 * These are defaults, not limits: a content pack overrides each of them per weapon, and the accepted ranges stay with the
 * validation in {@link FluidImpactConfig}.</p>
 *
 * <p>The class deliberately uses strings rather than Minecraft types. The configuration is parsed, merged and tested
 * headlessly before any game object exists, so the defaults must not depend on registry or client classes. The fluid
 * identifiers are registry keys that the runtime resolves, not a hardcoded list of fluids the detector understands.</p>
 */
public final class FluidImpactDefaults {

    /** Whether fluid impacts are handled for a weapon that does not declare the feature. */
    public static final boolean ENABLED = true;

    /** The volume of one fluid-impact sound when the entry does not state one. */
    public static final float VOLUME = 1.0F;

    /** The pitch of one fluid-impact sound when the entry does not state one. */
    public static final float PITCH = 1.0F;

    /** The vanilla water fluid the default configuration covers. */
    public static final String WATER_FLUID = "minecraft:water";

    /** The splash played for water by default. */
    public static final String WATER_SOUND = "minecraft:entity.generic.splash";

    /** The vanilla lava fluid the default configuration covers. */
    public static final String LAVA_FLUID = "minecraft:lava";

    /** The hiss played for lava by default. */
    public static final String LAVA_SOUND = "minecraft:block.lava.extinguish";

    private FluidImpactDefaults() {
    }

    /**
     * @return the fluid entries a weapon that declares none receives: vanilla water and lava, at the default volume and
     *         pitch
     */
    public static Map<String, FluidImpactSound> defaultFluids() {
        Map<String, FluidImpactSound> fluids = new LinkedHashMap<>();
        fluids.put(WATER_FLUID, new FluidImpactSound(WATER_SOUND, VOLUME, PITCH));
        fluids.put(LAVA_FLUID, new FluidImpactSound(LAVA_SOUND, VOLUME, PITCH));
        return Collections.unmodifiableMap(fluids);
    }

    /**
     * @return the tag entries a weapon that declares none receives: none, because the default configuration already names
     *         the two vanilla fluids explicitly
     */
    public static Map<String, FluidImpactSound> defaultTags() {
        return Map.of();
    }
}
