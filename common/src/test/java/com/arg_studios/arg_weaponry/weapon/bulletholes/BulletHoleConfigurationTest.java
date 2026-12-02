package com.arg_studios.arg_weaponry.weapon.bulletholes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * The resolved Bullet Holes configuration: Java defaults, partial inheritance, full overrides, the two-tier texture and
 * sound resolution, and the independence of sounds from decals.
 */
class BulletHoleConfigurationTest {

    @Test
    void aWeaponWithoutTheFeatureGetsTheJavaDefaults() {
        BulletHoleConfiguration configuration = BulletHoleConfiguration.resolve(null);

        assertEquals(BulletHoleDefaults.ENABLED, configuration.enabled());
        assertEquals(BulletHoleDefaults.DEFAULT_TEXTURE, configuration.defaultTexture());
        assertEquals(BulletHoleDefaults.SIZE, configuration.size());
        assertEquals(BulletHoleDefaults.LIFETIME_TICKS, configuration.lifetime());
        assertEquals(BulletHoleDefaults.MAX_PER_CHUNK, configuration.maxPerChunk());
        assertEquals(BulletHoleDefaults.MAX_BLOCK_PARTICLES, configuration.maxBlockParticles());
        assertEquals(BulletHoleDefaults.MAX_DISTANCE, configuration.maxDistance());
        assertEquals(BulletHoleDefaults.DEFAULT_SOUND, configuration.sounds().defaultSound());
        assertTrue(configuration.soundsEnabled());
    }

    @Test
    void aPartialOverrideInheritsEveryMissingProperty() {
        BulletHoleConfiguration configuration = BulletHoleConfiguration.resolve(overrides("""
                {"size": 0.3}
                """));

        assertEquals(0.3F, configuration.size(), 1.0E-6F);
        assertEquals(BulletHoleDefaults.ENABLED, configuration.enabled());
        assertEquals(BulletHoleDefaults.LIFETIME_TICKS, configuration.lifetime());
        assertEquals(BulletHoleDefaults.MAX_PER_CHUNK, configuration.maxPerChunk());
        assertEquals(BulletHoleDefaults.MAX_BLOCK_PARTICLES, configuration.maxBlockParticles());
        assertEquals(BulletHoleDefaults.MAX_DISTANCE, configuration.maxDistance());
        assertEquals(BulletHoleDefaults.DEFAULT_TEXTURE, configuration.defaultTexture());
        assertEquals(BulletHoleDefaults.DEFAULT_SOUND, configuration.sounds().defaultSound());
    }

    @Test
    void aCompleteOverrideIsReadAsWritten() {
        BulletHoleConfiguration configuration = BulletHoleConfiguration.resolve(overrides("""
                {
                  "enabled": false,
                  "default_texture": "pack:textures/holes/custom.png",
                  "size": 0.4,
                  "lifetime": 400,
                  "max_per_chunk": 12,
                  "max_block_particles": 9,
                  "max_distance": 48.0,
                  "sound_play_on_block_hit": {
                    "enabled": false,
                    "default": "pack:impact.custom",
                    "impact_volume": 0.8
                  }
                }
                """));

        assertFalse(configuration.enabled());
        assertEquals("pack:textures/holes/custom.png", configuration.defaultTexture());
        assertEquals(0.4F, configuration.size(), 1.0E-6F);
        assertEquals(400, configuration.lifetime());
        assertEquals(12, configuration.maxPerChunk());
        assertEquals(9, configuration.maxBlockParticles());
        assertEquals(48.0, configuration.maxDistance());
        assertFalse(configuration.soundsEnabled());
        assertEquals("pack:impact.custom", configuration.sounds().defaultSound());
        assertEquals(0.8F, configuration.sounds().impactVolume(), 1.0E-6F);
    }

    @Test
    void exactBlockTextureWinsOverTagAndDefault() {
        BulletHoleConfiguration configuration = BulletHoleConfiguration.resolve(overrides("""
                {
                  "surface_textures": {"minecraft:oak_planks": "pack:textures/oak.png"},
                  "tag_textures": {"minecraft:planks": "pack:textures/planks.png"}
                }
                """));

        Predicate<String> planks = tag -> tag.equals("minecraft:planks");
        assertEquals("pack:textures/oak.png", configuration.textureFor("minecraft:oak_planks", planks));
        assertEquals("pack:textures/planks.png", configuration.textureFor("minecraft:birch_planks", planks));
        assertEquals(BulletHoleDefaults.DEFAULT_TEXTURE,
                configuration.textureFor("minecraft:diamond_block", tag -> false));
    }

    @Test
    void tagTextureResolutionUsesTheFirstMatchingDeclaredTag() {
        BulletHoleConfiguration configuration = BulletHoleConfiguration.resolve(overrides("""
                {
                  "tag_textures": {
                    "pack:first": "pack:textures/first.png",
                    "pack:second": "pack:textures/second.png"
                  }
                }
                """));

        Predicate<String> both = tag -> tag.startsWith("pack:");
        assertEquals("pack:textures/first.png", configuration.textureFor("pack:block", both));
    }

    @Test
    void arbitrarilyManyMappingsAreSupported() {
        StringBuilder mappings = new StringBuilder();
        for (int index = 0; index < 500; index++) {
            if (index > 0) {
                mappings.append(',');
            }
            mappings.append('"').append("pack:block_").append(index).append("\":\"pack:textures/t_")
                    .append(index).append(".png\"");
        }
        BulletHoleConfiguration configuration = BulletHoleConfiguration.resolve(overrides(
                "{\"surface_textures\": {" + mappings + "}}"));

        assertEquals(500 + BulletHoleDefaults.surfaceTextures().size(), configuration.surfaceTextures().size());
        assertEquals("pack:textures/t_499.png", configuration.textureFor("pack:block_499"));
    }

    @Test
    void exactBlockSoundWinsOverTagAndDefault() {
        BulletHoleConfiguration configuration = BulletHoleConfiguration.resolve(overrides("""
                {
                  "sound_play_on_block_hit": {
                    "default": "pack:sound.default",
                    "surface_sounds": {"minecraft:oak_planks": "pack:sound.oak"},
                    "tag_sounds": {"minecraft:planks": "pack:sound.planks"}
                  }
                }
                """));

        Predicate<String> planks = tag -> tag.equals("minecraft:planks");
        assertEquals("pack:sound.oak", configuration.soundFor("minecraft:oak_planks", planks));
        assertEquals("pack:sound.planks", configuration.soundFor("minecraft:birch_planks", planks));
        assertEquals("pack:sound.default", configuration.soundFor("minecraft:diamond_block", tag -> false));
    }

    @Test
    void disablingSoundsDoesNotChangeAnyDecalSetting() {
        BulletHoleConfiguration withSound = BulletHoleConfiguration.resolve(overrides("""
                {"enabled": true, "size": 0.2}
                """));
        BulletHoleConfiguration withoutSound = BulletHoleConfiguration.resolve(overrides("""
                {"enabled": true, "size": 0.2, "sound_play_on_block_hit": {"enabled": false}}
                """));

        assertFalse(withoutSound.soundsEnabled());
        assertNull(withoutSound.soundFor("minecraft:stone"));
        assertEquals(withSound.enabled(), withoutSound.enabled());
        assertEquals(withSound.size(), withoutSound.size());
        assertEquals(withSound.lifetime(), withoutSound.lifetime());
        assertEquals(withSound.maxPerChunk(), withoutSound.maxPerChunk());
        assertEquals(withSound.maxBlockParticles(), withoutSound.maxBlockParticles());
        assertEquals(withSound.maxDistance(), withoutSound.maxDistance());
        assertEquals(withSound.textureFor("minecraft:stone"), withoutSound.textureFor("minecraft:stone"));
    }

    @Test
    void aSoundOverrideKeepsTheDefaultVolumeWhenOnlyTheMappingChanges() {
        BulletHoleConfiguration configuration = BulletHoleConfiguration.resolve(overrides("""
                {"sound_play_on_block_hit": {"surface_sounds": {"minecraft:stone": "pack:sound.stone"}}}
                """));

        assertEquals(BulletHoleDefaults.IMPACT_VOLUME, configuration.sounds().impactVolume(), 1.0E-6F);
        assertEquals("pack:sound.stone", configuration.soundFor("minecraft:stone"));
        assertTrue(configuration.soundsEnabled());
    }

    @Test
    void outOfRangeValuesFallBackToTheDefaultsAndAreReported() {
        List<String> warnings = new ArrayList<>();
        BulletHoleOverrides overrides = BulletHoleOverrides.fromJson(JsonParser.parseString("""
                {"size": 99.0, "lifetime": 0, "max_per_chunk": 0, "max_block_particles": -1,
                 "max_distance": 999.0, "sound_play_on_block_hit": {"impact_volume": 99.0}}
                """).getAsJsonObject(), "$", (pointer, message) -> warnings.add(pointer));

        BulletHoleConfiguration configuration = BulletHoleConfiguration.resolve(overrides);

        assertEquals(BulletHoleDefaults.SIZE, configuration.size());
        assertEquals(BulletHoleDefaults.LIFETIME_TICKS, configuration.lifetime());
        assertEquals(BulletHoleDefaults.MAX_PER_CHUNK, configuration.maxPerChunk());
        assertEquals(BulletHoleDefaults.MAX_BLOCK_PARTICLES, configuration.maxBlockParticles());
        assertEquals(BulletHoleDefaults.MAX_DISTANCE, configuration.maxDistance());
        assertEquals(BulletHoleDefaults.IMPACT_VOLUME, configuration.sounds().impactVolume(), 1.0E-6F);
        assertEquals(6, warnings.size(), "every unusable value is reported: " + warnings);
    }

    @Test
    void anEmptyObjectIsEquivalentToTheJavaDefaults() {
        BulletHoleOverrides overrides = BulletHoleOverrides.fromJson(new JsonObject(), "$", (pointer, message) -> {
        });

        assertTrue(overrides.isEmpty());
        assertNotNull(BulletHoleConfiguration.resolve(overrides));
        assertEquals(BulletHoleConfiguration.defaults(), BulletHoleConfiguration.resolve(overrides));
    }

    private static BulletHoleOverrides overrides(String json) {
        return BulletHoleOverrides.fromJson(JsonParser.parseString(json).getAsJsonObject(), "$",
                (pointer, message) -> {
                });
    }
}
