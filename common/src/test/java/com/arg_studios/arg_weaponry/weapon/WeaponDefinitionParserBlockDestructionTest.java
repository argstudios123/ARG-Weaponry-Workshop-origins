package com.arg_studios.arg_weaponry.weapon;

import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.blockdestruction.BlockDestructionConfig;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/** The advanced-feature reader integration: flat {@code block_destruction} entries and JSONC comments. */
class WeaponDefinitionParserBlockDestructionTest {

    @Test
    void readsTheFlatFeatureEntryAndItsCommentedJsonc() throws Exception {
        JsonObject root = JsoncReader.parse("""
                {
                  "advanced_features": [
                    {
                      "feature_type": "block_destruction", // flat, beside feature_type
                      "enabled": true,
                      "destroy_after_shots": 44,
                      "single_blocks": [
                        { "block": "minecraft:glass", "destroy_after_shots": 5 }
                      ],
                      "tag_blocks": [
                        { "tag": "minecraft:planks", "destroy_after_shots": 30 }
                      ],
                      "exclude_blocks": [
                        { "single_blocks": ["minecraft:bedrock"] }
                      ]
                    }
                  ]
                }
                """).getAsJsonObject();

        BlockDestructionConfig config = parser().readBlockDestruction(root);

        assertNotNull(config);
        assertEquals(5, config.requiredShots("minecraft:glass", tag -> false));
        assertEquals(30, config.requiredShots("minecraft:oak_planks", "minecraft:planks"::equals));
        assertEquals(44, config.requiredShots("minecraft:dirt", tag -> false));
        assertEquals(0, config.requiredShots("minecraft:bedrock", tag -> false));
    }

    @Test
    void aWeaponDocumentWithoutAnyAdvancedFeaturesGetsTheDefaults() {
        BlockDestructionConfig config = parser().readBlockDestruction(new JsonObject());

        assertNotNull(config);
        assertEquals(5, config.requiredShots("minecraft:glass", tag -> false));
        assertEquals(30, config.requiredShots("minecraft:oak_planks", "minecraft:planks"::equals));
        assertEquals(60, config.requiredShots("minecraft:oak_log", "minecraft:logs"::equals));
        assertEquals(0, config.requiredShots("minecraft:bedrock", tag -> false));
    }

    @Test
    void absentFeatureReturnsTheJavaDefaults() throws Exception {
        JsonObject root = JsoncReader.parse("""
                {
                  "advanced_features": [
                    { "feature_type": "bullet_holes", "bullet_holes": { "enabled": true } }
                  ]
                }
                """).getAsJsonObject();

        BlockDestructionConfig config = parser().readBlockDestruction(root);

        assertNotNull(config);
        assertEquals(5, config.requiredShots("minecraft:glass", tag -> false));
        assertEquals(30, config.requiredShots("minecraft:oak_planks", "minecraft:planks"::equals));
        assertEquals(60, config.requiredShots("minecraft:oak_log", "minecraft:logs"::equals));
        assertEquals(0, config.requiredShots("minecraft:bedrock", tag -> false));
    }

    @Test
    void aSecondBlockDestructionEntryIsIgnored() throws Exception {
        ValidationReport report = new ValidationReport();
        JsonObject root = JsoncReader.parse("""
                {
                  "advanced_features": [
                    { "feature_type": "block_destruction", "destroy_after_shots": 10 },
                    { "feature_type": "block_destruction", "destroy_after_shots": 99 }
                  ]
                }
                """).getAsJsonObject();

        BlockDestructionConfig config = new WeaponDefinitionParser("arg_pack", "weapons/test.json",
                new ResourceId("arg_pack", "weapons/test"), report).readBlockDestruction(root);

        assertNotNull(config);
        assertEquals(10, config.requiredShots("minecraft:dirt", tag -> false));
        assertFalse(report.diagnostics().isEmpty(), "the duplicate declaration is reported");
    }

    private static WeaponDefinitionParser parser() {
        return new WeaponDefinitionParser("arg_pack", "weapons/test.json",
                new ResourceId("arg_pack", "weapons/test"), new ValidationReport());
    }
}
