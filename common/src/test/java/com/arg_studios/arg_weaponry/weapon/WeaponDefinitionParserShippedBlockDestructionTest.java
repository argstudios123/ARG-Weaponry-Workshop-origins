package com.arg_studios.arg_weaponry.weapon;

import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.blockdestruction.BlockDestructionConfig;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The shipped AK-74M document must retain its real block_destruction entry on the definition. */
class WeaponDefinitionParserShippedBlockDestructionTest {

    @Test
    void theShippedWeaponRetainsItsBlockDestructionConfiguration() throws Exception {
        JsonObject root;
        try (InputStream stream = getClass().getResourceAsStream(
                "/assets/arg_weaponry/weapon_packs/arg_default_pack/assets/arg_pack/weapons_registry/"
                        + "weapons/assault_rifles/ak74m.json")) {
            assertNotNull(stream, "the bundled weapon document must be on the test classpath");
            root = JsoncReader.parse(new String(stream.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        }
        ValidationReport report = new ValidationReport();

        BlockDestructionConfig config = new WeaponDefinitionParser("arg_pack", "ak74m.json",
                new ResourceId("arg_pack", "weapons/assault_rifles/ak74m"), report)
                .readBlockDestruction(root);

        assertNotNull(config, "the shipped block_destruction entry must reach the definition");
        assertTrue(config.enabled());
        assertEquals(5, config.requiredShots("minecraft:glass", tag -> false));
        assertEquals(30, config.requiredShots("minecraft:oak_planks", "minecraft:planks"::equals));
        assertEquals(60, config.requiredShots("minecraft:oak_log", "minecraft:logs"::equals));
        assertEquals(0, config.requiredShots("minecraft:bedrock", tag -> false));
    }

    @Test
    void aShippedWeaponWithoutTheFeatureGetsTheJavaDefaults() throws Exception {
        JsonObject root;
        try (InputStream stream = getClass().getResourceAsStream(
                "/assets/arg_weaponry/weapon_packs/arg_default_pack/assets/arg_pack/weapons_registry/"
                        + "weapons/dmrs/m100_dmr.json")) {
            assertNotNull(stream, "the bundled weapon document must be on the test classpath");
            root = JsoncReader.parse(new String(stream.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        }

        BlockDestructionConfig config = new WeaponDefinitionParser("arg_pack", "m100_dmr.json",
                new ResourceId("arg_pack", "weapons/dmrs/m100_dmr/m100_dmr"), new ValidationReport())
                .readBlockDestruction(root);

        assertNotNull(config);
        assertTrue(config.enabled());
        assertEquals(5, config.requiredShots("minecraft:glass", tag -> false));
        assertEquals(30, config.requiredShots("minecraft:oak_planks", tag -> tag.equals("minecraft:planks")));
        assertEquals(60, config.requiredShots("minecraft:oak_log", tag -> tag.equals("minecraft:logs")));
        assertEquals(0, config.requiredShots("minecraft:bedrock", tag -> false));
    }
}
