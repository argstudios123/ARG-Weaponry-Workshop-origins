package com.arg_studios.arg_weaponry.weapon.fluidimpacts;

import com.arg_studios.arg_weaponry.json.JsonValues;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/**
 * One weapon's {@code advanced_features → fluid_impacts} configuration.
 *
 * <p>The record is the complete, already-resolved recipe: the impact handler never reads JSON, and Java owns the defaults
 * ({@link FluidImpactDefaults}), so a weapon that declares nothing still reacts to water and lava.</p>
 *
 * <p>Two lookups exist and they are deliberately separate:</p>
 * <ul>
 *     <li>{@link #fluids()} maps exact fluid registry identifiers - {@code minecraft:water}, {@code examplemod:oil} - to a
 *     sound. Nothing about the fluids is hardcoded; any registered fluid can be named.</li>
 *     <li>{@link #tags()} maps fluid tags to a sound, so one entry can cover a whole family of fluids without listing
 *     them.</li>
 * </ul>
 *
 * <p>{@link #match(String, Predicate)} implements the documented priority: an exact fluid identifier always wins over a
 * tag, and tags are tried in the order the document declares them.</p>
 *
 * <p>Every property is optional and parsed independently. A malformed entry is reported and skipped rather than accepted
 * silently, which is the same leniency every other advanced feature uses: the weapon still loads, the broken entry does
 * nothing.</p>
 *
 * <p>The values only describe presentation. Nothing here can change what a shot hits or how much damage it deals.</p>
 *
 * @param enabled whether fluid impacts are handled for this weapon
 * @param fluids  exact fluid identifier to sound, in declaration order
 * @param tags    fluid tag identifier to sound, in declaration order
 */
public record FluidImpactConfig(boolean enabled, Map<String, FluidImpactSound> fluids,
                                Map<String, FluidImpactSound> tags) {

    /** The {@code feature_type} this configuration belongs to. */
    public static final String FEATURE_TYPE = "fluid_impacts";

    /** Every property the entry understands, so the parser can report the ones it does not. */
    public static final Set<String> KNOWN_KEYS = Set.of("feature_type", "enabled", "fluids", "tags");

    /** Every property one sound object understands. */
    public static final Set<String> SOUND_KEYS = Set.of("sound", "volume", "pitch");

    /** The smallest and largest accepted volume. */
    public static final float MIN_VOLUME = 0.0F;
    public static final float MAX_VOLUME = 16.0F;

    /** The smallest and largest accepted pitch; the same bounds vanilla applies to a played sound. */
    public static final float MIN_PITCH = 0.5F;
    public static final float MAX_PITCH = 2.0F;

    public FluidImpactConfig {
        fluids = copyOf(fluids, FluidImpactDefaults.defaultFluids());
        tags = copyOf(tags, FluidImpactDefaults.defaultTags());
    }

    /** @return the Java default configuration, taken from {@link FluidImpactDefaults}. */
    public static FluidImpactConfig defaults() {
        return new FluidImpactConfig(FluidImpactDefaults.ENABLED, FluidImpactDefaults.defaultFluids(),
                FluidImpactDefaults.defaultTags());
    }

    /** @return whether this configuration can produce any sound at all */
    public boolean hasSounds() {
        return !this.fluids.isEmpty() || !this.tags.isEmpty();
    }

    /**
     * Resolves the sound for one fluid.
     *
     * <p>An exact fluid identifier is authoritative: when it is present the tags are never consulted. Otherwise the tags
     * are tried in declaration order and the first match wins, so a document controls its own precedence.</p>
     *
     * @param fluidId the fluid's registry identifier, for example {@code minecraft:water}
     * @param tagTest tests whether the fluid belongs to the given tag identifier
     * @return the sound to play, or empty when the weapon is disabled, the fluid identifier is missing or nothing matches
     */
    public Optional<FluidImpactSound> match(String fluidId, Predicate<String> tagTest) {
        if (!this.enabled || fluidId == null || fluidId.isBlank()) {
            return Optional.empty();
        }
        FluidImpactSound exact = this.fluids.get(fluidId);
        if (exact != null && exact.isUsable()) {
            return Optional.of(exact);
        }
        if (tagTest == null) {
            return Optional.empty();
        }
        for (Map.Entry<String, FluidImpactSound> entry : this.tags.entrySet()) {
            if (entry.getValue().isUsable() && tagTest.test(entry.getKey())) {
                return Optional.of(entry.getValue());
            }
        }
        return Optional.empty();
    }

    /**
     * Decides whether a round that came to rest in a fluid actually <em>entered</em> it.
     *
     * <p>A weapon fired while already submerged must not splash against the medium it never left: the sound belongs to a
     * round crossing from air (or from another fluid) into this one. The starting medium is the fluid at the shot's origin,
     * so a shot fired with the muzzle above the surface still counts as entering the water.</p>
     *
     * <p>The decision is expressed on fluid identifiers, which keeps it independent of any particular fluid - vanilla,
     * ARG's or another mod's - and testable without a running game. A fluid and its flowing form are the same medium,
     * which the caller reports through {@code sameFluid}: their registry identifiers differ
     * ({@code minecraft:water} versus {@code minecraft:flowing_water}), so the identifier comparison alone would miss it.
     * </p>
     *
     * @param impactFluidId   the fluid identified at the impact, {@code null} when the impact is not in a fluid
     * @param shooterFluidId  the fluid the shot started in, {@code null} or blank for air
     * @param sameFluid       whether the runtime already determined that both states are the same fluid, including its
     *                        source and flowing forms
     * @return whether the sound for this impact should play
     */
    public static boolean entersFromDifferentMedium(String impactFluidId, String shooterFluidId, boolean sameFluid) {
        if (impactFluidId == null || impactFluidId.isBlank()) {
            // Not a fluid impact at all.
            return false;
        }
        if (sameFluid) {
            // The round never left the medium it started in.
            return false;
        }
        if (shooterFluidId == null || shooterFluidId.isBlank()) {
            // Started in air: every fluid impact is an entry.
            return true;
        }
        return !impactFluidId.equals(shooterFluidId);
    }

    /**
     * Reads one {@code fluid_impacts} entry. Its properties sit beside {@code feature_type}, like the other inline
     * advanced features.
     *
     * <p>A document that declares {@code fluids} replaces the default fluid set, so a pack can also remove the vanilla
     * water or lava entry; a document that omits the property keeps the defaults. Inside one sound object a missing
     * {@code volume} or {@code pitch} falls back to the Java default, exactly like a missing property anywhere else.</p>
     *
     * @param entry        the advanced-feature object
     * @param entryPointer the JSON pointer of the entry, used for diagnostics
     * @param warning      sink for a rejected value; it receives the path and the message
     * @return the configuration, never {@code null}
     */
    public static FluidImpactConfig fromJson(JsonObject entry, String entryPointer,
                                             BiConsumer<String, String> warning) {
        FluidImpactConfig defaults = defaults();

        boolean enabled = defaults.enabled();
        JsonElement enabledElement = entry.get("enabled");
        if (enabledElement != null && !enabledElement.isJsonNull()) {
            if (JsonValues.isBoolean(enabledElement)) {
                enabled = enabledElement.getAsBoolean();
            } else {
                warning.accept(entryPointer + ".enabled", "Expected true or false but found "
                        + JsonValues.describeType(enabledElement) + "; fluid impacts stay "
                        + (defaults.enabled() ? "enabled" : "disabled"));
            }
        }

        Map<String, FluidImpactSound> fluids =
                readSounds(entry, "fluids", entryPointer, defaults.fluids(), "fluid", warning);
        Map<String, FluidImpactSound> tags =
                readSounds(entry, "tags", entryPointer, defaults.tags(), "fluid tag", warning);
        return new FluidImpactConfig(enabled, fluids, tags);
    }

    /**
     * Reads one {@code identifier → sound} object.
     *
     * @param entry    the advanced-feature object
     * @param key      {@code fluids} or {@code tags}
     * @param pointer  the JSON pointer of the entry
     * @param fallback the default map to keep when the property is absent
     * @param kind     the human readable kind used in diagnostics
     * @param warning  the diagnostic sink
     * @return the parsed map, in declaration order
     */
    private static Map<String, FluidImpactSound> readSounds(JsonObject entry, String key, String pointer,
                                                            Map<String, FluidImpactSound> fallback, String kind,
                                                            BiConsumer<String, String> warning) {
        JsonElement element = entry.get(key);
        if (element == null || element.isJsonNull()) {
            return fallback;
        }
        String propertyPointer = pointer + "." + key;
        if (!element.isJsonObject()) {
            warning.accept(propertyPointer, "Expected an object mapping a " + kind + " identifier to a sound but found "
                    + JsonValues.describeType(element) + "; the Java defaults are used");
            return fallback;
        }
        Map<String, FluidImpactSound> parsed = new LinkedHashMap<>();
        JsonObject object = element.getAsJsonObject();
        for (Map.Entry<String, JsonElement> candidate : object.entrySet()) {
            String identifier = candidate.getKey() == null ? "" : candidate.getKey().trim();
            String entryPointer = propertyPointer + "." + identifier;
            if (!ResourceId.tryParse(identifier).isValid()) {
                warning.accept(entryPointer, "'" + identifier + "' is not a " + kind
                        + " identifier; the entry is ignored");
                continue;
            }
            if (parsed.containsKey(identifier)) {
                warning.accept(entryPointer, "A second '" + identifier + "' entry is ignored; the first one is "
                        + "authoritative");
                continue;
            }
            FluidImpactSound sound = readSound(candidate.getValue(), entryPointer, warning);
            if (sound != null) {
                parsed.put(identifier, sound);
            }
        }
        return parsed;
    }

    /**
     * Reads one sound object: a required {@code sound} identifier and the optional {@code volume} and {@code pitch}.
     *
     * @param element the value of one entry
     * @param pointer the JSON pointer of that entry
     * @param warning the diagnostic sink
     * @return the sound, or {@code null} when the entry cannot produce one and has been reported
     */
    private static FluidImpactSound readSound(JsonElement element, String pointer,
                                              BiConsumer<String, String> warning) {
        if (!element.isJsonObject()) {
            warning.accept(pointer, "Expected an object with a 'sound' identifier but found "
                    + JsonValues.describeType(element) + "; the entry is ignored");
            return null;
        }
        JsonObject object = element.getAsJsonObject();
        for (String key : object.keySet()) {
            if (!SOUND_KEYS.contains(key)) {
                warning.accept(pointer + "." + key, "'" + key + "' is not a fluid-impact sound property; it is ignored");
            }
        }
        JsonElement soundElement = object.get("sound");
        if (soundElement == null || soundElement.isJsonNull() || !JsonValues.isString(soundElement)
                || soundElement.getAsString().isBlank()) {
            warning.accept(pointer + ".sound", "Expected a sound-event identifier but found "
                    + JsonValues.describeType(soundElement) + "; the entry is ignored");
            return null;
        }
        String sound = soundElement.getAsString().trim();
        if (!ResourceId.tryParse(sound).isValid()) {
            warning.accept(pointer + ".sound", "'" + sound + "' is not a sound-event identifier; the entry is ignored");
            return null;
        }
        float volume = bounded(object, "volume", pointer, FluidImpactDefaults.VOLUME, MIN_VOLUME, MAX_VOLUME, warning);
        float pitch = bounded(object, "pitch", pointer, FluidImpactDefaults.PITCH, MIN_PITCH, MAX_PITCH, warning);
        return new FluidImpactSound(sound, volume, pitch);
    }

    /**
     * Reads one optional bounded number: any finite value inside the range, otherwise the documented default with one
     * diagnostic at the property's path.
     *
     * @param object   the sound object
     * @param key      {@code volume} or {@code pitch}
     * @param pointer  the JSON pointer of the sound object
     * @param fallback the documented default
     * @param min      the smallest accepted value
     * @param max      the largest accepted value
     * @param warning  the diagnostic sink
     * @return the value to use
     */
    private static float bounded(JsonObject object, String key, String pointer, float fallback, float min, float max,
                                 BiConsumer<String, String> warning) {
        JsonElement element = object.get(key);
        if (element == null || element.isJsonNull()) {
            return fallback;
        }
        Double value = JsonValues.asDouble(element);
        if (value == null || !Double.isFinite(value) || value < min || value > max) {
            warning.accept(pointer + "." + key, "Expected a number from " + min + " to " + max + " but found "
                    + JsonValues.describeType(element) + "; " + fallback + " is used");
            return fallback;
        }
        return value.floatValue();
    }

    /**
     * @param source   the declared map, may be {@code null}
     * @param fallback the default map, used when nothing was declared
     * @return an unmodifiable insertion-ordered copy, so tag precedence is deterministic
     */
    private static Map<String, FluidImpactSound> copyOf(Map<String, FluidImpactSound> source,
                                                        Map<String, FluidImpactSound> fallback) {
        Map<String, FluidImpactSound> copy = new LinkedHashMap<>();
        Map<String, FluidImpactSound> chosen = source == null ? fallback : source;
        if (chosen != null) {
            for (Map.Entry<String, FluidImpactSound> entry : chosen.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    copy.put(entry.getKey(), entry.getValue());
                }
            }
        }
        return Collections.unmodifiableMap(copy);
    }
}

