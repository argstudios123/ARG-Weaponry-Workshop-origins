package com.arg_studios.arg_weaponry.weapon.blockdestruction;

import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Parsing and threshold resolution for {@code advanced_features → block_destruction}. */
class BlockDestructionConfigTest {

    private static final String STONE = "minecraft:stone";
    private static final String DIRT = "minecraft:dirt";
    private static final String GLASS = "minecraft:glass";

    @Test
    void globalThresholdAppliesToUnconfiguredBlocks() {
        BlockDestructionConfig config = parse("""
                {
                  "feature_type": "block_destruction",
                  "destroy_after_shots": 44
                }
                """);

        assertEquals(44, config.requiredShots(DIRT, tag -> false));
        assertEquals(44, config.requiredShots("examplemod:custom_block", tag -> false));
    }

    @Test
    void individualBlockThresholdOverridesGlobalThreshold() {
        BlockDestructionConfig config = parse("""
                {
                  "feature_type": "block_destruction",
                  "destroy_after_shots": 44,
                  "single_blocks": [
                    { "block": "minecraft:glass", "destroy_after_shots": 5 }
                  ]
                }
                """);

        assertEquals(5, config.requiredShots(GLASS, tag -> false));
        assertEquals(44, config.requiredShots(DIRT, tag -> false));
    }

    @Test
    void matchingTagThresholdOverridesGlobalThreshold() {
        BlockDestructionConfig config = parse("""
                {
                  "feature_type": "block_destruction",
                  "destroy_after_shots": 44,
                  "tag_blocks": [
                    { "tag": "minecraft:planks", "destroy_after_shots": 30 }
                  ]
                }
                """);

        assertEquals(30, config.requiredShots("minecraft:oak_planks", tag -> tag.equals("minecraft:planks")));
        assertEquals(44, config.requiredShots(DIRT, tag -> false));
    }

    @Test
    void individualBlockTakesPriorityOverMatchingTag() {
        BlockDestructionConfig config = parse("""
                {
                  "feature_type": "block_destruction",
                  "destroy_after_shots": 44,
                  "single_blocks": [
                    { "block": "minecraft:oak_planks", "destroy_after_shots": 7 }
                  ],
                  "tag_blocks": [
                    { "tag": "minecraft:planks", "destroy_after_shots": 30 }
                  ]
                }
                """);

        assertEquals(7, config.requiredShots("minecraft:oak_planks", Set.of("minecraft:planks")::contains));
    }

    @Test
    void multipleIndividualBlocksHaveIndependentThresholds() {
        BlockDestructionConfig config = parse("""
                {
                  "feature_type": "block_destruction",
                  "single_blocks": [
                    { "block": "minecraft:glass", "destroy_after_shots": 5 },
                    { "block": "minecraft:stone", "destroy_after_shots": 150 },
                    { "block": "minecraft:obsidian", "destroy_after_shots": 500 }
                  ]
                }
                """);

        assertEquals(5, config.requiredShots(GLASS, tag -> false));
        assertEquals(150, config.requiredShots(STONE, tag -> false));
        assertEquals(500, config.requiredShots("minecraft:obsidian", tag -> false));
        assertEquals(0, config.requiredShots(DIRT, tag -> false), "no global fallback was declared");
    }

    @Test
    void multipleTagsResolveInDeclarationOrder() {
        BlockDestructionConfig config = parse("""
                {
                  "feature_type": "block_destruction",
                  "tag_blocks": [
                    { "tag": "minecraft:planks", "destroy_after_shots": 30 },
                    { "tag": "minecraft:logs", "destroy_after_shots": 60 }
                  ]
                }
                """);

        assertEquals(30, config.requiredShots("minecraft:oak_planks", Set.of("minecraft:planks")::contains));
        assertEquals(60, config.requiredShots("minecraft:oak_log", Set.of("minecraft:logs")::contains));
        assertEquals(30, config.requiredShots("minecraft:oak_planks",
                        Set.of("minecraft:planks", "minecraft:logs")::contains),
                "when two tags match, the first declared tag is authoritative");
    }

    @Test
    void excludedIndividualBlocksAreNeverDestroyed() {
        BlockDestructionConfig config = parse("""
                {
                  "feature_type": "block_destruction",
                  "destroy_after_shots": 44,
                  "exclude_blocks": [
                    { "single_blocks": ["minecraft:bedrock"] }
                  ]
                }
                """);

        assertEquals(0, config.requiredShots("minecraft:bedrock", tag -> false));
        assertEquals(44, config.requiredShots(DIRT, tag -> false));
    }

    @Test
    void excludedTagMembersAreNeverDestroyedAndOutrankExplicitRules() {
        BlockDestructionConfig config = parse("""
                {
                  "feature_type": "block_destruction",
                  "destroy_after_shots": 44,
                  "single_blocks": [
                    { "block": "minecraft:bedrock", "destroy_after_shots": 1 }
                  ],
                  "exclude_blocks": [
                    { "single_blocks": ["minecraft:bedrock"] },
                    { "tag_blocks": ["minecraft:unbreakable"] }
                  ]
                }
                """);

        assertEquals(0, config.requiredShots("minecraft:bedrock", tag -> false),
                "the exclusion also covers an explicitly configured block");
        assertEquals(0, config.requiredShots("minecraft:bedrock", Set.of("minecraft:unbreakable")::contains));
        assertEquals(44, config.requiredShots(DIRT, tag -> false));
    }

    @Test
    void withoutGlobalThresholdTheDefaultRulesRemainDestructible() {
        BlockDestructionConfig config = parse("""
                {
                  "feature_type": "block_destruction",
                  "single_blocks": [
                    { "block": "minecraft:glass", "destroy_after_shots": 5 }
                  ]
                }
                """);

        assertEquals(5, config.requiredShots(GLASS, tag -> false));
        assertEquals(30, config.requiredShots("minecraft:oak_planks", tag -> tag.equals("minecraft:planks")));
        assertEquals(60, config.requiredShots("minecraft:oak_log", tag -> tag.equals("minecraft:logs")));
        assertEquals(0, config.requiredShots(STONE, tag -> false));
        assertEquals(0, config.requiredShots(DIRT, tag -> false));
    }

    @Test
    void missingOptionalArraysInheritTheJavaDefaults() {
        BlockDestructionConfig config = parse("""
                {
                  "feature_type": "block_destruction",
                  "enabled": true
                }
                """);

        assertTrue(config.enabled());
        assertTrue(config.hasRules());
        assertNull(config.globalShots());
        assertEquals(5, config.requiredShots(GLASS, tag -> false));
        assertEquals(30, config.requiredShots("minecraft:oak_planks", tag -> tag.equals("minecraft:planks")));
        assertEquals(60, config.requiredShots("minecraft:oak_log", tag -> tag.equals("minecraft:logs")));
        assertEquals(0, config.requiredShots("minecraft:bedrock", tag -> false));
        assertEquals(0, config.requiredShots(DIRT, null));
    }

    @Test
    void anExplicitNullGlobalThresholdRetainsTheDefaultAbsence() {
        BlockDestructionConfig config = parse("""
                {
                  "feature_type": "block_destruction",
                  "destroy_after_shots": null
                }
                """);

        assertNull(config.globalShots());
        assertEquals(5, config.requiredShots(GLASS, tag -> false));
        assertEquals(0, config.requiredShots(DIRT, tag -> false));
    }

    @Test
    void aPartialEntryInheritsTheArraysItDoesNotMention() {
        BlockDestructionConfig config = parse("""
                {
                  "feature_type": "block_destruction",
                  "single_blocks": [
                    { "block": "minecraft:stone", "destroy_after_shots": 7 }
                  ]
                }
                """);

        assertEquals(7, config.requiredShots(STONE, tag -> false));
        assertEquals(0, config.requiredShots(GLASS, tag -> false),
                "the explicit single_blocks array replaces the default glass entry");
        assertEquals(30, config.requiredShots("minecraft:oak_planks", tag -> tag.equals("minecraft:planks")),
                "omitted tag_blocks still inherit the default planks rule");
        assertEquals(60, config.requiredShots("minecraft:oak_log", tag -> tag.equals("minecraft:logs")),
                "omitted tag_blocks still inherit the default logs rule");
        assertEquals(0, config.requiredShots("minecraft:bedrock", tag -> false),
                "omitted exclusions still protect the default blocks");
    }

    @Test
    void explicitArraysReplaceTheDefaultArraysEntirely() {
        BlockDestructionConfig config = parse("""
                {
                  "feature_type": "block_destruction",
                  "destroy_after_shots": 44,
                  "single_blocks": [],
                  "tag_blocks": [],
                  "exclude_blocks": []
                }
                """);

        assertEquals(44, config.requiredShots(GLASS, tag -> false),
                "the default glass rule was replaced by an empty array");
        assertEquals(44, config.requiredShots("minecraft:oak_planks", tag -> tag.equals("minecraft:planks")),
                "the default planks rule was replaced by an empty array");
        assertEquals(44, config.requiredShots("minecraft:bedrock", tag -> false),
                "the default bedrock exclusion was replaced by an empty array");
        assertTrue(config.excludedBlocks().isEmpty());
        assertTrue(config.excludedTags().isEmpty());
    }


    @Test
    void theMainModGlobalSwitchOutranksTheWeaponEntry() {
        BlockDestructionConfig active = parse("""
                {
                  "feature_type": "block_destruction",
                  "enabled": true,
                  "destroy_after_shots": 2
                }
                """);
        BlockDestructionConfig disabledWeapon = parse("""
                {
                  "feature_type": "block_destruction",
                  "enabled": false,
                  "destroy_after_shots": 2
                }
                """);

        assertTrue(active.isActive(true));
        assertFalse(active.isActive(false), "the global switch overrides an enabled weapon");
        assertFalse(disabledWeapon.isActive(true), "the weapon switch still applies when the global switch is on");
        assertFalse(disabledWeapon.isActive(false));
        assertTrue(parse("""
                {
                  "feature_type": "block_destruction",
                  "enabled": true
                }
                """).isActive(true), "a configuration without arrays inherits the Java defaults");
        assertFalse(parse("""
                {
                  "feature_type": "block_destruction",
                  "enabled": true,
                  "single_blocks": [],
                  "tag_blocks": []
                }
                """).isActive(true), "replacing every rule with an empty array leaves nothing to destroy");
    }

    @Test
    void disabledFeatureProducesNoDestruction() {
        BlockDestructionConfig config = parse("""
                {
                  "feature_type": "block_destruction",
                  "enabled": false,
                  "destroy_after_shots": 1,
                  "single_blocks": [
                    { "block": "minecraft:glass", "destroy_after_shots": 1 }
                  ]
                }
                """);

        assertFalse(config.hasRules());
        assertEquals(0, config.requiredShots(GLASS, tag -> false));
        assertEquals(0, config.requiredShots(DIRT, tag -> false));
    }

    @Test
    void invalidIdentifiersAreReportedAndSkipped() throws Exception {
        List<String> warnings = new ArrayList<>();
        JsonObject entry = JsoncReader.parse("""
                {
                  "feature_type": "block_destruction",
                  "destroy_after_shots": 12,
                  "single_blocks": [
                    { "block": "not an id", "destroy_after_shots": 5 },
                    { "block": "minecraft:glass", "destroy_after_shots": 0 },
                    { "block": "minecraft:stone", "destroy_after_shots": 4 }
                  ],
                  "tag_blocks": [
                    { "tag": "bad tag", "destroy_after_shots": 5 },
                    { "tag": "minecraft:logs", "destroy_after_shots": 6 }
                  ],
                  "exclude_blocks": [
                    { "single_blocks": ["also invalid"], "tag_blocks": ["bad tag"] }
                  ]
                }
                """).getAsJsonObject();

        BlockDestructionConfig config = BlockDestructionConfig.fromJson(entry, "$", (path, message) -> warnings.add(path));

        assertNotNull(config);
        assertFalse(warnings.isEmpty(), "invalid identifiers must be diagnosed");
        assertTrue(config.singleBlocks().containsKey(STONE));
        assertFalse(config.singleBlocks().containsKey(GLASS), "a zero threshold is not accepted");
        assertEquals(4, config.requiredShots(STONE, tag -> false));
        assertEquals(12, config.requiredShots(GLASS, tag -> false), "the global fallback still applies");
        assertEquals(6, config.requiredShots("minecraft:oak_log", Set.of("minecraft:logs")::contains));
        assertTrue(config.excludedBlocks().isEmpty());
        assertTrue(config.excludedTags().isEmpty());
    }

    @Test
    void duplicateIndividualEntriesKeepTheFirstDeclaration() throws Exception {
        List<String> warnings = new ArrayList<>();
        JsonObject entry = JsoncReader.parse("""
                {
                  "feature_type": "block_destruction",
                  "single_blocks": [
                    { "block": "minecraft:glass", "destroy_after_shots": 5 },
                    { "block": "minecraft:glass", "destroy_after_shots": 99 }
                  ]
                }
                """).getAsJsonObject();

        BlockDestructionConfig config = BlockDestructionConfig.fromJson(entry, "$", (path, message) -> warnings.add(path));

        assertEquals(5, config.requiredShots(GLASS, tag -> false));
        assertEquals(1, warnings.size(), "the duplicate is reported once");
    }

    @Test
    void nonPositiveGlobalThresholdDoesNotBecomeAHiddenDefault() throws Exception {
        List<String> warnings = new ArrayList<>();
        JsonObject entry = JsoncReader.parse("""
                {
                  "feature_type": "block_destruction",
                  "destroy_after_shots": 0
                }
                """).getAsJsonObject();

        BlockDestructionConfig config = BlockDestructionConfig.fromJson(entry, "$", (path, message) -> warnings.add(path));

        assertNull(config.globalShots());
        assertEquals(0, config.requiredShots(DIRT, tag -> false));
        assertEquals(1, warnings.size());
    }

    @Test
    void documentedCommentedJsoncParsesSuccessfully() {
        BlockDestructionConfig config = parse("""
                {
                  "feature_type": "block_destruction",
                  "enabled": true,

                  "destroy_after_shots": 44, // This is for all Blocks.
                  // A missing global value leaves the default per-block and tag rules in place.

                  "single_blocks": [
                    { "block": "minecraft:glass", "destroy_after_shots": 5 },
                    { "block": "minecraft:stone", "destroy_after_shots": 150 }, // trailing docs comment
                    { "block": "minecraft:obsidian", "destroy_after_shots": 500 }
                  ],

                  "tag_blocks": [
                    { "tag": "minecraft:planks", "destroy_after_shots": 30 },
                    { "tag": "minecraft:logs", "destroy_after_shots": 60 }
                  ],

                  /* The exclusions are documented as an array of category objects. */
                  "exclude_blocks": [
                    {
                      "single_blocks": [
                        "minecraft:bedrock",
                        "minecraft:barrier",
                        "minecraft:command_block"
                      ]
                    },
                    {
                      "tag_blocks": [
                        "minecraft:unbreakable"
                      ]
                    }
                  ]
                }
                """);

        assertTrue(config.enabled());
        assertEquals(44, config.globalShots());
        assertEquals(5, config.requiredShots(GLASS, tag -> false));
        assertEquals(150, config.requiredShots(STONE, tag -> false));
        assertEquals(500, config.requiredShots("minecraft:obsidian", tag -> false));
        assertEquals(30, config.requiredShots("minecraft:oak_planks", Set.of("minecraft:planks")::contains));
        assertEquals(60, config.requiredShots("minecraft:oak_log", Set.of("minecraft:logs")::contains));
        assertEquals(0, config.requiredShots("minecraft:bedrock", tag -> false));
        assertEquals(0, config.requiredShots("minecraft:barrier", tag -> false));
        assertEquals(0, config.requiredShots("minecraft:command_block", tag -> false));
        assertEquals(0, config.requiredShots("minecraft:bedrock", Set.of("minecraft:unbreakable")::contains));
    }


    private static BlockDestructionConfig parse(String json) {
        try {
            JsonObject entry = JsoncReader.parse(json).getAsJsonObject();
            return BlockDestructionConfig.fromJson(entry, "$", (path, message) -> {
            });
        } catch (JsoncReader.JsoncException exception) {
            throw new AssertionError("test JSONC must parse", exception);
        }
    }
}

