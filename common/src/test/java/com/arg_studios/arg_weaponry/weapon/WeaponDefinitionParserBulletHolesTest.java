package com.arg_studios.arg_weaponry.weapon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.bulletholes.BulletHoleConfiguration;
import com.arg_studios.arg_weaponry.weapon.bulletholes.BulletHoleDefaults;
import com.arg_studios.arg_weaponry.weapon.bulletholes.BulletHoleOverrides;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * The {@code advanced_features → bullet_holes} reader: absent, partial, complete, malformed and duplicated entries.
 */
class WeaponDefinitionParserBulletHolesTest {

    @Test
    void aWeaponWithoutAdvancedFeaturesHasNoOverrides() {
        ValidationReport report = new ValidationReport();

        assertNull(read("{}", report));
        assertTrue(report.diagnostics().isEmpty());
        assertEquals(BulletHoleConfiguration.defaults(), BulletHoleConfiguration.resolve(null));
    }

    @Test
    void anUnrelatedAdvancedFeatureIsLeftUntouched() {
        ValidationReport report = new ValidationReport();

        assertNull(read("""
                {"advanced_features": [{"feature_type": "some_other_feature", "some_other_feature": {}}]}
                """, report));
        assertTrue(report.diagnostics().isEmpty(), "a feature owned by another system must not be reported");
    }

    @Test
    void aPartialEntryInheritsTheJavaDefaults() {
        BulletHoleOverrides overrides = read("""
                {"advanced_features": [{"feature_type": "bullet_holes", "bullet_holes": {"max_per_chunk": 7}}]}
                """, new ValidationReport());

        assertNotNull(overrides);
        assertEquals(7, overrides.maxPerChunk());
        assertNull(overrides.size());
        assertNull(overrides.lifetime());
        assertNull(overrides.enabled());
        assertEquals(BulletHoleDefaults.LIFETIME_TICKS,
                BulletHoleConfiguration.resolve(overrides).lifetime());
    }

    @Test
    void aFeatureWithoutItsSettingsObjectStillMeansTheJavaDefaults() {
        ValidationReport report = new ValidationReport();

        BulletHoleOverrides overrides = read("""
                {"advanced_features": [{"feature_type": "bullet_holes"}]}
                """, report);

        assertNotNull(overrides);
        assertTrue(overrides.isEmpty());
        assertFalse(report.diagnostics().isEmpty(), "the missing object is explained");
        assertEquals(BulletHoleConfiguration.defaults(), BulletHoleConfiguration.resolve(overrides));
    }

    @Test
    void theCompleteSchemaIsReadAsWritten() {
        ValidationReport report = new ValidationReport();
        BulletHoleOverrides overrides = read("""
                {
                  "advanced_features": [
                    {
                      "feature_type": "bullet_holes",
                      "bullet_holes": {
                        "enabled": true,
                        "default_texture": "arg_weaponry:textures/bullet_holes/default.png",
                        "size": 0.12,
                        "lifetime": 1200,
                        "max_per_chunk": 128,
                        "max_block_particles": 22,
                        "max_distance": 16,
                        "sound_play_on_block_hit": {
                          "enabled": true,
                          "default": "arg_weaponry:bullet_holes.default",
                          "impact_volume": 1.9,
                          "surface_sounds": {
                            "minecraft:oak_planks": "minecraft:block.wood.hit",
                            "minecraft:stone": "minecraft:block.stone.hit"
                          },
                          "tag_sounds": {
                            "minecraft:logs": "minecraft:block.wood.hit",
                            "c:glass_blocks": "arg_weaponry:bullet_holes.glass"
                          }
                        },
                        "surface_textures": {
                          "minecraft:oak_planks": "arg_weaponry:textures/bullet_holes/wood.png",
                          "minecraft:stone": "arg_weaponry:textures/bullet_holes/stone.png"
                        },
                        "tag_textures": {
                          "minecraft:logs": "arg_weaponry:textures/bullet_holes/wood.png"
                        }
                      }
                    }
                  ]
                }
                """, report);

        assertNotNull(overrides);
        assertTrue(report.diagnostics().isEmpty(), "the supplied schema must parse without a finding");
        assertEquals(Boolean.TRUE, overrides.enabled());
        assertEquals("arg_weaponry:textures/bullet_holes/default.png", overrides.defaultTexture());
        assertEquals(0.12F, overrides.size(), 1.0E-6F);
        assertEquals(1200, overrides.lifetime());
        assertEquals(128, overrides.maxPerChunk());
        assertEquals(22, overrides.maxBlockParticles());
        assertEquals(16.0, overrides.maxDistance());
        assertTrue(overrides.sounds().enabled());
        assertEquals("arg_weaponry:bullet_holes.default", overrides.sounds().defaultSound());
        assertEquals(1.9F, overrides.sounds().impactVolume(), 1.0E-6F);
        assertEquals("minecraft:block.wood.hit", overrides.sounds().surfaceSounds().get("minecraft:oak_planks"));
        assertEquals("arg_weaponry:bullet_holes.glass", overrides.sounds().tagSounds().get("c:glass_blocks"));
        assertEquals("arg_weaponry:textures/bullet_holes/stone.png",
                overrides.surfaceTextures().get("minecraft:stone"));
        assertEquals("arg_weaponry:textures/bullet_holes/wood.png", overrides.tagTextures().get("minecraft:logs"));
    }

    @Test
    void aMalformedAdvancedFeaturesPropertyIsReportedAndIgnored() {
        ValidationReport report = new ValidationReport();

        assertNull(read("{\"advanced_features\": {}}", report));
        assertFalse(report.diagnostics().isEmpty());
        assertTrue(WeaponDefinitionParser.knownProperties().contains("advanced_features"));
    }

    @Test
    void theShippedAk74mBulletHolesEntryIsReadFromItsRealDocument() throws Exception {
        String path = "assets/arg_weaponry/weapon_packs/arg_default_pack/assets/arg_pack/"
                + "weapons_registry/weapons/assault_rifles/ak74m.json";
        JsonObject root;
        try (InputStream stream = getClass().getClassLoader().getResourceAsStream(path)) {
            assertNotNull(stream, "the bundled weapon document must be on the test classpath");
            root = JsoncReader.parse(new String(stream.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        }
        ValidationReport report = new ValidationReport();

        BulletHoleOverrides overrides = read(root, report);

        assertNotNull(overrides);
        assertTrue(report.diagnostics().isEmpty(), "the shipped bullet_holes block must parse cleanly: "
                + report.diagnostics());
        assertEquals(Boolean.TRUE, overrides.enabled());
        assertEquals(0.12F, overrides.size(), 1.0E-6F);
        assertEquals(1200, overrides.lifetime());
        assertEquals(128, overrides.maxPerChunk());
        assertEquals(22, overrides.maxBlockParticles());
        assertEquals(16.0, overrides.maxDistance());
        assertTrue(overrides.sounds().impactVolume() > 0.0F, "the shipped sound block declares a usable volume");
    }

    private static BulletHoleOverrides read(String json, ValidationReport report) {
        return read(JsonParser.parseString(json).getAsJsonObject(), report);
    }

    private static BulletHoleOverrides read(JsonObject root, ValidationReport report) {
        WeaponDefinitionParser parser = new WeaponDefinitionParser("arg_pack", "test.json",
                new ResourceId("arg_pack", "weapons/test"), report);
        return parser.readBulletHoles(root);
    }
}
