package com.arg_studios.arg_weaponry.weapon;

import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.shotgun.ShotgunDamage;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The optional top-level {@code shotgun_damage} object and its safe fallbacks. */
class WeaponDefinitionParserShotgunTest {

    @Test
    void anAbsentPropertyKeepsOrdinaryHitscanBehavior() throws Exception {
        JsonObject root = parse("""
                {
                  "shotgun_damage": null
                }
                """);

        assertNull(parser(new ValidationReport()).readShotgunDamage(root, 40.0));
    }

    @Test
    void theCompletePropertyIsReadAsWritten() throws Exception {
        ValidationReport report = new ValidationReport();
        JsonObject root = parse("""
                {
                  "shotgun_damage": {
                    "pellet_count": 5,
                    "pellet_range": 40.0,
                    "spread": 5.0,
                    "damage_per_pellet": true
                  }
                }
                """);

        ShotgunDamage shotgun = parser(report).readShotgunDamage(root, 32.0);

        assertNotNull(shotgun);
        assertEquals(5, shotgun.pelletCount());
        assertEquals(40.0, shotgun.pelletRange());
        assertEquals(5.0, shotgun.spreadDegrees());
        assertTrue(shotgun.damagePerPellet());
        assertTrue(report.diagnostics().isEmpty(), report.diagnostics().toString());
    }

    @Test
    void omittedFieldsFallBackToSafeDefaults() throws Exception {
        JsonObject root = parse("""
                {
                  "shotgun_damage": {}
                }
                """);

        ShotgunDamage shotgun = parser(new ValidationReport()).readShotgunDamage(root, 40.0);

        assertNotNull(shotgun);
        assertEquals(ShotgunDamage.DEFAULT_PELLET_COUNT, shotgun.pelletCount());
        assertEquals(40.0, shotgun.pelletRange(), "an omitted pellet range uses the weapon range");
        assertEquals(0.0, shotgun.spreadDegrees());
        assertTrue(shotgun.damagePerPellet());
    }

    @Test
    void anOmittedPelletRangeUsesTheDefaultRangeWhenTheWeaponHasNone() throws Exception {
        JsonObject root = parse("""
                {
                  "shotgun_damage": {
                    "pellet_count": 3
                  }
                }
                """);

        ShotgunDamage shotgun = parser(new ValidationReport()).readShotgunDamage(root, null);

        assertNotNull(shotgun);
        assertEquals(WeaponDefinition.DEFAULT_RANGE, shotgun.pelletRange());
    }

    @Test
    void sharedDamageIsReadExplicitly() throws Exception {
        JsonObject root = parse("""
                {
                  "shotgun_damage": {
                    "pellet_count": 5,
                    "damage_per_pellet": false
                  }
                }
                """);

        ShotgunDamage shotgun = parser(new ValidationReport()).readShotgunDamage(root, 40.0);

        assertNotNull(shotgun);
        assertFalse(shotgun.damagePerPellet());
        assertEquals(5.0, shotgun.damageForPellet(25.0));
    }

    @Test
    void invalidValuesAreReportedAndReplacedSafely() throws Exception {
        ValidationReport report = new ValidationReport();
        JsonObject root = parse("""
                {
                  "shotgun_damage": {
                    "pellet_count": 500,
                    "pellet_range": 500.0,
                    "spread": 500.0,
                    "damage_per_pellet": "no"
                  }
                }
                """);

        ShotgunDamage shotgun = parser(report).readShotgunDamage(root, 40.0);

        assertNotNull(shotgun);
        assertTrue(shotgun.isValid());
        assertEquals(ShotgunDamage.DEFAULT_PELLET_COUNT, shotgun.pelletCount());
        assertEquals(40.0, shotgun.pelletRange());
        assertEquals(0.0, shotgun.spreadDegrees());
        assertTrue(shotgun.damagePerPellet());
        assertFalse(report.diagnostics().isEmpty(), "every invalid value is diagnosed");
    }

    @Test
    void aNonObjectPropertyLeavesOrdinaryHitscanBehavior() throws Exception {
        ValidationReport report = new ValidationReport();
        JsonObject root = parse("""
                {
                  "shotgun_damage": [5, 40]
                }
                """);

        assertNull(parser(report).readShotgunDamage(root, 40.0));
        assertFalse(report.diagnostics().isEmpty());
    }

    @Test
    void theShippedSpasUsesTheExpectedPelletKey() throws Exception {
        JsonObject root;
        try (java.io.InputStream stream = getClass().getResourceAsStream(
                "/assets/arg_weaponry/weapon_packs/arg_default_pack/assets/arg_pack/weapons_registry/"
                        + "weapons/shotguns/spas12.json")) {
            assertNotNull(stream, "the bundled SPAS document must be on the test classpath");
            root = JsoncReader.parse(new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8))
                    .getAsJsonObject();
        }
        ValidationReport report = new ValidationReport();

        ShotgunDamage shotgun = parser(report).readShotgunDamage(root, 195.0);

        assertNotNull(shotgun);
        assertEquals(5, shotgun.pelletCount());
        assertEquals(40.0, shotgun.pelletRange());
        assertEquals(5.0, shotgun.spreadDegrees());
        assertTrue(shotgun.damagePerPellet());
        assertEquals(25.0, root.get("damage").getAsDouble(),
                "the shipped SPAS must keep the required top-level damage property");

        assertTrue(report.diagnostics().isEmpty(), report.diagnostics().toString());
    }

    @Test
    void shotgunDamageInsideAdvancedFeaturesIsNotTheTopLevelProperty() throws Exception {
        JsonObject root = parse("""
                {
                  "advanced_features": [
                    {
                      "feature_type": "shotgun_damage",
                      "pellet_count": 5
                    }
                  ]
                }
                """);

        assertNull(parser(new ValidationReport()).readShotgunDamage(root, 40.0));
    }

    @Test
    void shotgunDamageIsARecognisedTopLevelProperty() {
        assertTrue(WeaponDefinitionParser.knownProperties().contains("shotgun_damage"));
    }

    private static JsonObject parse(String json) throws Exception {
        return JsoncReader.parse(json).getAsJsonObject();
    }

    private static WeaponDefinitionParser parser(ValidationReport report) {
        return new WeaponDefinitionParser("arg_pack", "weapons/test.json",
                new ResourceId("arg_pack", "weapons/test"), report);
    }
}
