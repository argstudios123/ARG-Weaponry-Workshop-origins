package com.arg_studios.arg_weaponry.weapon.effects;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.pack.ContentPackResources;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Discovers and merges the environmental-effects documents of every content pack.
 *
 * <p>Documents are read through {@link ContentPackResources}, i.e. from the pack folder the content-pack loader already
 * discovered. Nothing is copied into the mod's resources and the namespace of a document always belongs to the pack that
 * ships it, so a gunpack's effects and textures stay inside the gunpack.</p>
 *
 * <h2>Merge rule</h2>
 * <ul>
 *     <li>a document that declares a {@code default} object replaces the two default recipes;</li>
 *     <li>the three override maps are always merged, a later pack replacing the same key;</li>
 *     <li>water and lava documents replace the whole document, because they describe global tuning rather than a map;</li>
 *     <li>packs are visited in the deterministic order the scanner produced.</li>
 * </ul>
 * <p>When no pack provides a document the documented Java defaults are used, so a missing file never silently switches the
 * feature off.</p>
 */
public final class EnvironmentalEffectLoader {

    /** The document locations that contribute block-impact settings, in the order they are consulted. */
    public static final List<Document> DEFAULT_DOCUMENTS = List.of(
            new Document("effects", "default_effects"),
            new Document("effects/environmental_effects", "default_effects"),
            new Document("effects", "block_impact_effects"),
            new Document("effects/environmental_effects", "block_impact_effects"));

    /** The document locations that define water settings. */
    public static final List<Document> WATER_DOCUMENTS = List.of(
            new Document("effects/environmental_effects", "water_effects"),
            new Document("effects", "water_effects"));

    /** The document locations that define lava settings. */
    public static final List<Document> LAVA_DOCUMENTS = List.of(
            new Document("effects/environmental_effects", "lava_effects"),
            new Document("effects", "lava_effects"));

    private EnvironmentalEffectLoader() {
    }

    /**
     * @param directory the directory below {@code assets/<namespace>}
     * @param path      the path below that directory, without the {@code .json} suffix
     */
    public record Document(String directory, String path) {

        /** @return the human readable location, for diagnostics. */
        public String describe() {
            return directory + "/" + path + ".json";
        }
    }

    /**
     * Loads the configuration from every pack.
     *
     * @param packs  the discovered content packs
     * @param report the report to collect diagnostics in
     * @return the merged configuration, never {@code null}
     */
    public static EnvironmentalEffectsData load(List<ContentPack> packs, ValidationReport report) {
        if (packs == null || packs.isEmpty()) {
            return EnvironmentalEffectsData.defaults();
        }
        EnvironmentalEffectsData defaults = EnvironmentalEffectsData.defaults();
        ImpactEffectSet merged = defaults.blockEffects().effects();
        boolean documentEnabled = defaults.blockEffects().enabled();
        boolean sawDefaultDocument = false;
        WaterEffects water = defaults.water();
        boolean sawWaterDocument = false;
        LavaEffects lava = defaults.lava();
        boolean sawLavaDocument = false;
        for (ContentPack pack : packs) {
            for (String namespace : pack.resourceNamespaces()) {
                MergedState state = mergePack(pack, namespace, merged, documentEnabled, water, lava, report);
                merged = state.effects();
                documentEnabled = state.documentEnabled();
                water = state.water();
                lava = state.lava();
                sawDefaultDocument |= state.sawDefault();
                sawWaterDocument |= state.sawWater();
                sawLavaDocument |= state.sawLava();
            }
        }
        if (!sawDefaultDocument) {
            Constants.LOG.info("[ARG] No block-impact effect document was found; the built-in defaults are used");
        }
        if (!sawWaterDocument) {
            Constants.LOG.info("[ARG] No water-effect document was found; the built-in defaults are used");
        }
        if (!sawLavaDocument) {
            Constants.LOG.info("[ARG] No lava-effect document was found; the built-in defaults are used");
        }
        return new EnvironmentalEffectsData(new EnvironmentalEffectsData.DefaultEffects(documentEnabled, merged), water,
                lava);
    }

    /** The running state of one pack iteration. */
    private record MergedState(ImpactEffectSet effects, boolean documentEnabled, WaterEffects water, LavaEffects lava,
                               boolean sawDefault, boolean sawWater, boolean sawLava) {
    }

    private static MergedState mergePack(ContentPack pack, String namespace, ImpactEffectSet current,
                                         boolean documentEnabled, WaterEffects water, LavaEffects lava,
                                         ValidationReport report) {
        ImpactEffectSet merged = current;
        boolean enabled = documentEnabled;
        boolean sawDefault = false;
        boolean sawWater = false;
        boolean sawLava = false;

        Optional<JsonObject> defaultDocument = firstDocument(pack, namespace, DEFAULT_DOCUMENTS, report);
        if (defaultDocument.isPresent()) {
            JsonObject root = defaultDocument.get();
            String source = describeSource(pack, namespace, DEFAULT_DOCUMENTS);
            EnvironmentalEffectsData.DefaultEffects parsed =
                    EffectDefinitionParser.parseDefault(pack.id(), source, root, report);
            if (root.has("enabled")) {
                enabled = parsed.enabled();
            }
            ParticleSpec debris = merged.blockDebris();
            ParticleSpec impact = merged.defaultImpact();
            if (root.has("default")) {
                debris = parsed.effects().blockDebris();
                impact = parsed.effects().defaultImpact();
            }
            merged = new ImpactEffectSet(debris, impact,
                    merge(merged.surfaceOverrides(), parsed.effects().surfaceOverrides()),
                    merge(merged.blockOverrides(), parsed.effects().blockOverrides()),
                    merge(merged.tagOverrides(), parsed.effects().tagOverrides()));
            sawDefault = true;
        }

        Optional<JsonObject> waterDocument = firstDocument(pack, namespace, WATER_DOCUMENTS, report);
        if (waterDocument.isPresent()) {
            String source = describeSource(pack, namespace, WATER_DOCUMENTS);
            report.info(pack.id(), source, "Water-effects document loaded");
            water = EffectDefinitionParser.parseWater(pack.id(), source, waterDocument.get(), report);
            sawWater = true;
        }

        Optional<JsonObject> lavaDocument = firstDocument(pack, namespace, LAVA_DOCUMENTS, report);
        if (lavaDocument.isPresent()) {
            String source = describeSource(pack, namespace, LAVA_DOCUMENTS);
            report.info(pack.id(), source, "Lava-effects document loaded");
            lava = EffectDefinitionParser.parseLava(pack.id(), source, lavaDocument.get(), report);
            sawLava = true;
        }

        return new MergedState(merged, enabled, water, lava, sawDefault, sawWater, sawLava);
    }

    /**
     * Reads the first document of one kind that the namespace provides.
     *
     * <p>Only one file per kind is read from a namespace: two documents of the same kind in the same namespace would make
     * the result depend on directory iteration order. A file that exists but is not valid JSON is reported once and the
     * namespace contributes nothing, rather than silently falling back to a different path.</p>
     */
    private static Optional<JsonObject> firstDocument(ContentPack pack, String namespace, List<Document> documents,
                                                      ValidationReport report) {
        for (Document document : documents) {
            Optional<ContentPackResources.Resolved> resolved = ContentPackResources.find(pack,
                    new ResourceId(namespace, document.path()), document.directory(),
                    ContentPackResources.JSON_SUFFIXES);
            if (resolved.isEmpty()) {
                continue;
            }
            String source = namespace + ":" + document.describe();
            Optional<String> text = ContentPackResources.readText(resolved.get());
            if (text.isEmpty()) {
                report.error(pack.id(), source, "The document could not be read");
                return Optional.empty();
            }
            JsonElement root;
            try {
                root = JsoncReader.parse(text.get());
            } catch (JsoncReader.JsoncException exception) {
                report.error(pack.id(), source, exception.describeLocation(),
                        "Invalid JSON: " + exception.getMessage());
                return Optional.empty();
            }
            if (!root.isJsonObject()) {
                report.error(pack.id(), source, "$", "Expected a JSON object at the document root");
                return Optional.empty();
            }
            return Optional.of(root.getAsJsonObject());
        }
        return Optional.empty();
    }

    private static String describeSource(ContentPack pack, String namespace, List<Document> documents) {
        return namespace + ":" + documents.getFirst().describe();
    }

    private static Map<String, ParticleSpecOverride> merge(Map<String, ParticleSpecOverride> base,
                                                           Map<String, ParticleSpecOverride> addition) {
        if (addition == null || addition.isEmpty()) {
            return base;
        }
        Map<String, ParticleSpecOverride> merged = new LinkedHashMap<>(base);
        merged.putAll(addition);
        return merged;
    }
}

