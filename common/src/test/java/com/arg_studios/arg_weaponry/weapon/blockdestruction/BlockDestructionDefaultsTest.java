package com.arg_studios.arg_weaponry.weapon.blockdestruction;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The documented Java defaults, independent of any weapon document. */
class BlockDestructionDefaultsTest {

    @Test
    void theDefaultConfigurationMatchesTheDocumentedRules() {
        BlockDestructionConfig config = BlockDestructionDefaults.defaults();

        assertTrue(config.enabled());
        assertNull(config.globalShots(), "there is no default global threshold");
        assertEquals(Map.of("minecraft:glass", 5), config.singleBlocks());
        assertEquals(List.of(
                new BlockDestructionConfig.TagRule("minecraft:planks", 30),
                new BlockDestructionConfig.TagRule("minecraft:logs", 60)), config.tagBlocks());
        assertEquals(Set.of("minecraft:bedrock", "minecraft:barrier", "minecraft:command_block"),
                config.excludedBlocks());
        assertEquals(List.of("minecraft:unbreakable"), config.excludedTags());
    }

    @Test
    void theDefaultConfigurationResolvesTheExpectedThresholds() {
        BlockDestructionConfig config = BlockDestructionDefaults.defaults();

        assertEquals(5, config.requiredShots("minecraft:glass", tag -> false));
        assertEquals(30, config.requiredShots("minecraft:oak_planks", tag -> tag.equals("minecraft:planks")));
        assertEquals(60, config.requiredShots("minecraft:oak_log", tag -> tag.equals("minecraft:logs")));
        assertEquals(0, config.requiredShots("minecraft:bedrock", tag -> false));
        assertEquals(0, config.requiredShots("minecraft:barrier", tag -> false));
        assertEquals(0, config.requiredShots("minecraft:command_block", tag -> false));
        assertEquals(0, config.requiredShots("minecraft:dirt", tag -> false));
        assertTrue(config.hasRules());
        assertTrue(config.isActive(true));
        assertFalse(config.isActive(false), "the global switch always wins");
    }
}
