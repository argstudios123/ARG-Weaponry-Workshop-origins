package com.arg_studios.arg_weaponry.weapon.blockdestruction;

import com.arg_studios.arg_weaponry.json.JsonValues;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Predicate;


public record BlockDestructionConfig(boolean enabled, Integer globalShots, Map<String, Integer> singleBlocks,
                                     List<TagRule> tagBlocks, Set<String> excludedBlocks,
                                     List<String> excludedTags) {

    /** The {@code feature_type} value this configuration is read from. */
    public static final String FEATURE_TYPE = "block_destruction";

    /** Every property the feature entry recognises, including {@code feature_type} itself. */
    public static final Set<String> KEYS = Set.of("feature_type", "enabled", "destroy_after_shots", "single_blocks",
            "tag_blocks", "exclude_blocks");

    private static final Set<String> EXCLUSION_KEYS = Set.of("single_blocks", "tag_blocks");
    private static final Set<String> SINGLE_BLOCK_KEYS = Set.of("block", "destroy_after_shots");
    private static final Set<String> TAG_BLOCK_KEYS = Set.of("tag", "destroy_after_shots");

    /** One ordered tag rule. */
    public record TagRule(String tag, int shots) {
    }

    public BlockDestructionConfig {
        singleBlocks = singleBlocks == null || singleBlocks.isEmpty() ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(singleBlocks));
        tagBlocks = tagBlocks == null ? List.of() : List.copyOf(tagBlocks);
        excludedBlocks = excludedBlocks == null || excludedBlocks.isEmpty() ? Set.of()
                : Collections.unmodifiableSet(new LinkedHashSet<>(excludedBlocks));
        excludedTags = excludedTags == null ? List.of() : List.copyOf(excludedTags);
    }


    public static BlockDestructionConfig fromJson(JsonObject entry, String scope,
                                                  BiConsumer<String, String> warning) {
        BlockDestructionConfig defaults = BlockDestructionDefaults.defaults();
        if (entry == null) {
            return defaults;
        }
        warnUnknownKeys(entry, KEYS, scope, warning);

        boolean enabled = readBoolean(entry, "enabled", scope, warning, defaults.enabled());
        Integer globalShots = defaults.globalShots();
        JsonElement globalElement = entry.get("destroy_after_shots");
        if (globalElement != null && !globalElement.isJsonNull()) {
            Integer read = readThreshold(entry, "destroy_after_shots", scope, warning, false);
            if (read != null) {
                globalShots = read;
            }
        }
        Map<String, Integer> singles = readSingleBlocks(entry, defaults.singleBlocks(), scope, warning);
        List<TagRule> tags = readTagBlocks(entry, defaults.tagBlocks(), scope, warning);
        Exclusions exclusions = readExclusions(entry,
                new Exclusions(defaults.excludedBlocks(), defaults.excludedTags()), scope, warning);
        return new BlockDestructionConfig(enabled, globalShots, singles, tags,
                exclusions.singleBlocks(), exclusions.tagBlocks());
    }

    private static Map<String, Integer> readSingleBlocks(JsonObject entry, Map<String, Integer> fallback,
                                                         String scope, BiConsumer<String, String> warning) {
        JsonElement element = entry.get("single_blocks");
        if (element == null || element.isJsonNull()) {
            return fallback;
        }
        if (!element.isJsonArray()) {
            warning.accept(scope + ".single_blocks", "Expected an array but found "
                    + JsonValues.describeType(element) + "; the Java defaults are used");
            return fallback;
        }
        Map<String, Integer> result = new LinkedHashMap<>();
        JsonArray array = element.getAsJsonArray();
        for (int index = 0; index < array.size(); index++) {
            String pointer = scope + ".single_blocks[" + index + "]";
            JsonElement value = array.get(index);
            if (!value.isJsonObject()) {
                warning.accept(pointer, "Expected an object with 'block' and 'destroy_after_shots' but found "
                        + JsonValues.describeType(value) + "; the entry is ignored");
                continue;
            }
            JsonObject object = value.getAsJsonObject();
            warnUnknownKeys(object, SINGLE_BLOCK_KEYS, pointer, warning);
            String block = readIdentifier(object, "block", pointer, warning);
            Integer shots = readThreshold(object, "destroy_after_shots", pointer, warning, true);
            if (block == null || shots == null) {
                continue;
            }
            if (result.putIfAbsent(block, shots) != null) {
                warning.accept(pointer, "A second entry for '" + block
                        + "' is ignored; the first declaration is authoritative");
            }
        }
        return result;
    }

    private static List<TagRule> readTagBlocks(JsonObject entry, List<TagRule> fallback, String scope,
                                                BiConsumer<String, String> warning) {
        JsonElement element = entry.get("tag_blocks");
        if (element == null || element.isJsonNull()) {
            return fallback;
        }
        if (!element.isJsonArray()) {
            warning.accept(scope + ".tag_blocks", "Expected an array but found "
                    + JsonValues.describeType(element) + "; the Java defaults are used");
            return fallback;
        }
        List<TagRule> result = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        JsonArray array = element.getAsJsonArray();
        for (int index = 0; index < array.size(); index++) {
            String pointer = scope + ".tag_blocks[" + index + "]";
            JsonElement value = array.get(index);
            if (!value.isJsonObject()) {
                warning.accept(pointer, "Expected an object with 'tag' and 'destroy_after_shots' but found "
                        + JsonValues.describeType(value) + "; the entry is ignored");
                continue;
            }
            JsonObject object = value.getAsJsonObject();
            warnUnknownKeys(object, TAG_BLOCK_KEYS, pointer, warning);
            String tag = readIdentifier(object, "tag", pointer, warning);
            Integer shots = readThreshold(object, "destroy_after_shots", pointer, warning, true);
            if (tag == null || shots == null) {
                continue;
            }
            if (!seen.add(tag)) {
                warning.accept(pointer, "A second entry for tag '" + tag
                        + "' is ignored; the first declaration is authoritative");
                continue;
            }
            result.add(new TagRule(tag, shots));
        }
        return result;
    }

    /**
     * @return whether at least one destruction rule can ever match
     */
    public boolean hasRules() {
        return enabled && (globalShots != null || !singleBlocks.isEmpty() || !tagBlocks.isEmpty());
    }

    /**
     * @param globalEnabled the main-mod global switch
     * @return whether this weapon's configuration may run at all; the global switch always wins
     */
    public boolean isActive(boolean globalEnabled) {
        return globalEnabled && hasRules();
    }

    /**
     * Resolves the required number of hits for one block.
     *
     * @param blockId the block registry id, for example {@code minecraft:stone}
     * @param tagTest tests whether the block belongs to a tag, may be {@code null}
     * @return the required hits, or {@code 0} when the block is indestructible under this configuration
     */
    public int requiredShots(String blockId, Predicate<String> tagTest) {
        if (!enabled) {
            return 0;
        }
        if (blockId != null && excludedBlocks.contains(blockId)) {
            return 0;
        }
        if (tagTest != null) {
            for (String tag : excludedTags) {
                if (tagTest.test(tag)) {
                    return 0;
                }
            }
        }
        if (blockId != null) {
            Integer exact = singleBlocks.get(blockId);
            if (exact != null) {
                return exact;
            }
        }
        if (tagTest != null) {
            for (TagRule rule : tagBlocks) {
                if (tagTest.test(rule.tag())) {
                    return rule.shots();
                }
            }
        }
        return globalShots == null ? 0 : globalShots;
    }

    private static Exclusions readExclusions(JsonObject entry, Exclusions fallback, String scope,
                                             BiConsumer<String, String> warning) {
        JsonElement element = entry.get("exclude_blocks");
        if (element == null || element.isJsonNull()) {
            return fallback;
        }
        Set<String> singles = new LinkedHashSet<>();
        List<String> tags = new ArrayList<>();
        if (element.isJsonArray()) {
            JsonArray array = element.getAsJsonArray();
            for (int index = 0; index < array.size(); index++) {
                String pointer = scope + ".exclude_blocks[" + index + "]";
                JsonElement value = array.get(index);
                if (!value.isJsonObject()) {
                    warning.accept(pointer, "Expected an object with 'single_blocks' or 'tag_blocks' but found "
                            + JsonValues.describeType(value) + "; the entry is ignored");
                    continue;
                }
                readExclusionObject(value.getAsJsonObject(), pointer, singles, tags, warning);
            }
        } else if (element.isJsonObject()) {
            readExclusionObject(element.getAsJsonObject(), scope + ".exclude_blocks", singles, tags, warning);
        } else {
            warning.accept(scope + ".exclude_blocks", "Expected an array of exclusion objects but found "
                    + JsonValues.describeType(element) + "; the Java defaults are used");
            return fallback;
        }
        return new Exclusions(singles, tags);
    }

    private static void readExclusionObject(JsonObject object, String pointer, Set<String> singles,
                                            List<String> tags, BiConsumer<String, String> warning) {
        warnUnknownKeys(object, EXCLUSION_KEYS, pointer, warning);
        readExclusionIds(object, "single_blocks", pointer, singles, warning);
        readExclusionIds(object, "tag_blocks", pointer, tags, warning);
    }

    private static void readExclusionIds(JsonObject object, String key, String pointer,
                                         Collection<String> target,
                                         BiConsumer<String, String> warning) {
        JsonElement element = object.get(key);
        if (element == null || element.isJsonNull()) {
            return;
        }
        if (!element.isJsonArray()) {
            warning.accept(pointer + "." + key, "Expected an array of identifiers but found "
                    + JsonValues.describeType(element) + "; the value is ignored");
            return;
        }
        JsonArray array = element.getAsJsonArray();
        for (int index = 0; index < array.size(); index++) {
            String entryPointer = pointer + "." + key + "[" + index + "]";
            JsonElement value = array.get(index);
            if (!JsonValues.isString(value)) {
                warning.accept(entryPointer, "Expected an identifier string but found "
                        + JsonValues.describeType(value) + "; the entry is ignored");
                continue;
            }
            String identifier = validIdentifier(value.getAsString(), entryPointer, key, warning);
            if (identifier != null) {
                target.add(identifier);
            }
        }
    }

    private static String readIdentifier(JsonObject object, String key, String pointer,
                                         BiConsumer<String, String> warning) {
        JsonElement element = object.get(key);
        if (element == null || element.isJsonNull()) {
            warning.accept(pointer + "." + key, "Required property '" + key + "' is missing; the entry is ignored");
            return null;
        }
        if (!JsonValues.isString(element)) {
            warning.accept(pointer + "." + key, "Expected an identifier string but found "
                    + JsonValues.describeType(element) + "; the entry is ignored");
            return null;
        }
        return validIdentifier(element.getAsString(), pointer + "." + key, key, warning);
    }

    private static String validIdentifier(String raw, String pointer, String key,
                                          BiConsumer<String, String> warning) {
        ResourceId.Result parsed = ResourceId.tryParse(raw == null ? null : raw.trim());
        if (!parsed.isValid()) {
            warning.accept(pointer, "'" + raw + "' is not a valid " + key + " identifier ("
                    + parsed.error() + "); the entry is ignored");
            return null;
        }
        return parsed.id().asString();
    }

    private static Integer readThreshold(JsonObject object, String key, String pointer,
                                         BiConsumer<String, String> warning, boolean required) {
        JsonElement element = object.get(key);
        if (element == null || element.isJsonNull()) {
            if (required) {
                warning.accept(pointer + "." + key, "Required property '" + key + "' is missing; the entry is ignored");
            }
            return null;
        }
        Integer value = JsonValues.asInt(element);
        if (value == null) {
            warning.accept(pointer + "." + key, "Expected a whole number but found "
                    + JsonValues.describeType(element) + "; the value is ignored");
            return null;
        }
        if (value < BlockDestructionDefaults.MIN_SHOTS) {
            warning.accept(pointer + "." + key, "The shot count must be at least "
                    + BlockDestructionDefaults.MIN_SHOTS + " but is " + value + "; the value is ignored");
            return null;
        }
        return value;
    }

    private static boolean readBoolean(JsonObject object, String key, String pointer,
                                       BiConsumer<String, String> warning, boolean fallback) {
        JsonElement element = object.get(key);
        if (element == null || element.isJsonNull()) {
            return fallback;
        }
        if (!JsonValues.isBoolean(element)) {
            warning.accept(pointer + "." + key, "Expected true or false but found "
                    + JsonValues.describeType(element) + "; the default is used");
            return fallback;
        }
        return element.getAsBoolean();
    }

    private static void warnUnknownKeys(JsonObject object, Set<String> known, String scope,
                                        BiConsumer<String, String> warning) {
        if (object == null) {
            return;
        }
        for (String key : object.keySet()) {
            if (!known.contains(key)) {
                warning.accept(scope + "." + key, "Unknown property; it is ignored");
            }
        }
    }

    private record Exclusions(Set<String> singleBlocks, List<String> tagBlocks) {
    }
}
