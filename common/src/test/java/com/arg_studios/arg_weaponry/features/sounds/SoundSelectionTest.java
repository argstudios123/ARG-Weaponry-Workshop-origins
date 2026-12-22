package com.arg_studios.arg_weaponry.features.sounds;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.definition.feature.FeatureContext;
import com.arg_studios.arg_weaponry.attachment.definition.feature.MuzzleFeature;
import com.arg_studios.arg_weaponry.attachment.muzzle.MuzzleProfile;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.features.conditions.AttachmentTagGroupCondition;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.arg_studios.arg_weaponry.weapon.audio.WeaponSoundKey;
import com.arg_studios.arg_weaponry.weapon.audio.WeaponSoundSet;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.util.Set;

/**
 * Which firing sound one shot plays, given the weapon, the fitted muzzle device and the fitted groups.
 *
 * <p>The client and the server both call this policy, so these cases are the contract that keeps them from playing two
 * different shots - and that keeps a normal and a suppressed sound from ever being heard together.</p>
 */
class SoundSelectionTest {

    private static final String WEAPON_WITH_CONDITIONAL = """
            {
              "weapon_name": "test_rifle",
              "display": "arg_pack:weapons/test_rifle",
              "damage": 25,
              "sounds": { "fire": "arg_pack:test.fire" },
              "advanced_features": [
                {
                  "feature_type": "sound",
                  "fire_sounds": [
                    {
                      "sound": "arg_pack:test.fire_suppressed",
                      "volume": 2.2,
                      "randomized_pitch": 5.0,
                      "when": { "supports_attachment_tag_groups": "arg_muzzle_default" }
                    }
                  ]
                }
              ]
            }
            """;

    private static final MuzzleProfile SILENCED = MuzzleProfile.of(parseFeature("""
            {"feature_type": "muzzles", "suppressor": true, "use_suppressor_sound": true}
            """));

    @Test
    void aConditionalEntryIsUsedOnlyWhileItsGroupIsFitted() {
        WeaponDefinition definition = weapon(WEAPON_WITH_CONDITIONAL);

        SoundSelection.Selection plain =
                SoundSelection.selectFire(definition, MuzzleProfile.NONE, Set.of());
        assertNotNull(plain);
        assertFalse(plain.suppressed());
        assertEquals("arg_pack:test.fire", plain.set().primary().asString(), "the weapon's normal shot");

        SoundSelection.Selection suppressed =
                SoundSelection.selectFire(definition, SILENCED, Set.of("arg_muzzle_default", "arg_suppressors_default"));
        assertNotNull(suppressed);
        assertTrue(suppressed.suppressed());
        assertEquals(WeaponSoundKey.FIRE_SUPPRESSED, suppressed.key());
        assertEquals("arg_pack:test.fire_suppressed", suppressed.set().primary().asString());
        assertEquals(2.0F, suppressed.set().volume(), 1.0E-6F, "the volume is clamped by the sound engine");
        assertEquals(0.05F, suppressed.set().pitchVariation(), 1.0E-6F, "5.0 is read as an amplitude of 5 %");
    }

    @Test
    void aConditionalEntryThatDoesNotMatchFallsBackToTheNormalShot() {
        WeaponDefinition definition = weapon(WEAPON_WITH_CONDITIONAL);

        SoundSelection.Selection selection =
                SoundSelection.selectFire(definition, SILENCED, Set.of("arg_stocks_default"));

        assertNotNull(selection);
        assertFalse(selection.suppressed(), "the silencer is fitted but the sound's condition does not match");
        assertEquals("arg_pack:test.fire", selection.set().primary().asString());
    }

    @Test
    void aSilencerWithoutAConditionalEntryUsesTheClassicSuppressedKey() {
        WeaponDefinition definition = weapon("""
                {
                  "weapon_name": "test_rifle",
                  "display": "arg_pack:weapons/test_rifle",
                  "damage": 25,
                  "sounds": { "fire": "arg_pack:test.fire", "fire_suppressed": "arg_pack:test.fire_suppressed" }
                }
                """);

        SoundSelection.Selection suppressed =
                SoundSelection.selectFire(definition, SILENCED, Set.of());
        assertNotNull(suppressed);
        assertEquals(WeaponSoundKey.FIRE_SUPPRESSED, suppressed.key());
        assertEquals("arg_pack:test.fire_suppressed", suppressed.set().primary().asString());

        SoundSelection.Selection plain =
                SoundSelection.selectFire(definition, MuzzleProfile.NONE, Set.of());
        assertNotNull(plain);
        assertEquals(WeaponSoundKey.FIRE, plain.key());
        assertEquals("arg_pack:test.fire", plain.set().primary().asString());
    }

    @Test
    void aSilencerOnAWeaponWithoutASuppressedSoundKeepsTheNormalShot() {
        WeaponDefinition definition = weapon("""
                {
                  "weapon_name": "test_rifle",
                  "display": "arg_pack:weapons/test_rifle",
                  "damage": 25,
                  "sounds": { "fire": "arg_pack:test.fire" }
                }
                """);

        SoundSelection.Selection selection = SoundSelection.selectFire(definition, SILENCED, Set.of());

        assertNotNull(selection, "the documented fallback, never silence");
        assertFalse(selection.suppressed());
        assertEquals("arg_pack:test.fire", selection.set().primary().asString());
    }

    @Test
    void aSilencerThatDoesNotAskForASuppressedSoundKeepsTheNormalShot() {
        WeaponDefinition definition = weapon("""
                {
                  "weapon_name": "test_rifle",
                  "display": "arg_pack:weapons/test_rifle",
                  "damage": 25,
                  "sounds": { "fire": "arg_pack:test.fire", "fire_suppressed": "arg_pack:test.fire_suppressed" }
                }
                """);
        MuzzleProfile quietSilencer = MuzzleProfile.of(parseFeature("""
                {"feature_type": "muzzles", "suppressor": true, "use_suppressor_sound": false}
                """));

        SoundSelection.Selection selection =
                SoundSelection.selectFire(definition, quietSilencer, Set.of());

        assertNotNull(selection);
        assertEquals(WeaponSoundKey.FIRE, selection.key());
        assertTrue(quietSilencer.silenced(), "it is still a silencer, it just does not change the sound");
    }

    @Test
    void aWeaponWithNoFiringSoundSelectsNothing() {
        WeaponDefinition definition = weapon("""
                {
                  "weapon_name": "test_rifle",
                  "display": "arg_pack:weapons/test_rifle",
                  "damage": 25
                }
                """);

        assertNull(SoundSelection.selectFire(definition, MuzzleProfile.NONE, Set.of()));
        assertNull(SoundSelection.selectFire(null, SILENCED, Set.of()));
    }

    @Test
    void severalSamplesAndAVolumeArePreserved() {
        WeaponDefinition definition = weapon("""
                {
                  "weapon_name": "test_rifle",
                  "display": "arg_pack:weapons/test_rifle",
                  "damage": 25,
                  "advanced_features": [
                    {"feature_type": "sound", "fire_sounds": [
                      {"sounds": ["arg_pack:test.a", "arg_pack:test.b"], "volume": 1.5,
                       "when": {"supports_attachment_tag_groups": "arg_muzzle_default"}}
                    ]}
                  ]
                }
                """);

        SoundSelection.Selection selection =
                SoundSelection.selectFire(definition, SILENCED, Set.of("arg_muzzle_default"));

        assertNotNull(selection);
        assertEquals(2, selection.set().size(), "multiple samples keep working");
        assertTrue(selection.suppressed());
        assertEquals(1.5F, selection.set().volume(), 1.0E-6F);
    }

    /**
     * A weapon whose suppressed sample is gated on the group only a suppressor declares, exactly like the shipped DMR.
     */
    private static final String SUPPRESSOR_RULE = """
            {
              "weapon_name": "test_rifle",
              "display": "arg_pack:weapons/test_rifle",
              "damage": 25,
              "sounds": {"fire": "arg_pack:test.fire", "fire_suppressed": "arg_pack:test.fire_suppressed"},
              "advanced_features": [
                {"feature_type": "sound", "fire_sounds": [
                  {"sound": "arg_pack:test.silenced", "volume": 0.2, "randomized_pitch": 5.0,
                   "when": {"supports_attachment_tag_groups": "arg_suppressors_default"}}
                ]}
              ]
            }
            """;

    /** The groups a plain muzzle device declares: the shared muzzle group only. */
    private static final Set<String> PLAIN_DEVICE = Set.of("arg_muzzle_default");

    /** The groups a suppressor declares: the shared one and its own. */
    private static final Set<String> SUPPRESSOR_DEVICE = Set.of("arg_muzzle_default", "arg_suppressors_default");

    @Test
    void caseANoAttachmentPlaysTheNormalSound() {
        SoundSelection.Selection selection =
                SoundSelection.selectFire(weapon(SUPPRESSOR_RULE), MuzzleProfile.NONE, Set.of());

        assertNotNull(selection);
        assertFalse(selection.suppressed());
        assertEquals("arg_pack:test.fire", selection.set().primary().asString());
    }

    @Test
    void caseBAttachmentThatIsNotASuppressorPlaysTheNormalSound() {
        SoundSelection.Selection selection =
                SoundSelection.selectFire(weapon(SUPPRESSOR_RULE), plainDevice(), PLAIN_DEVICE);

        assertNotNull(selection, "the shot is never silent because a device is fitted");
        assertFalse(selection.suppressed(), "a plain muzzle device is not a suppressor");
        assertEquals("arg_pack:test.fire", selection.set().primary().asString(),
                "and it must not trigger the sample the pack reserved for suppressors");
    }

    @Test
    void caseCAnActualSuppressorPlaysTheConfiguredSuppressedSound() {
        SoundSelection.Selection selection =
                SoundSelection.selectFire(weapon(SUPPRESSOR_RULE), SILENCED, SUPPRESSOR_DEVICE);

        assertNotNull(selection);
        assertTrue(selection.suppressed());
        assertEquals(WeaponSoundKey.FIRE_SUPPRESSED, selection.key());
        assertEquals("arg_pack:test.silenced", selection.set().primary().asString(),
                "the matching rule outranks the classic key, and only one of the two is selected");
    }

    @Test
    void caseDAssuppressorThatDoesNotAskForTheSoundUsesTheClassicKey() {
        MuzzleProfile quietSilencer = MuzzleProfile.of(parseFeature("""
                {"feature_type": "muzzles", "suppressor": true, "use_suppressor_sound": false}
                """));

        // A weapon with no conditional rule: the classic key is only used when the device asks for it.
        WeaponDefinition classic = weapon("""
                {
                  "weapon_name": "test_rifle",
                  "display": "arg_pack:weapons/test_rifle",
                  "damage": 25,
                  "sounds": {"fire": "arg_pack:test.fire", "fire_suppressed": "arg_pack:test.fire_suppressed"}
                }
                """);
        SoundSelection.Selection selection =
                SoundSelection.selectFire(classic, quietSilencer, SUPPRESSOR_DEVICE);
        assertNotNull(selection);
        assertEquals(WeaponSoundKey.FIRE, selection.key(), "no request, no silenced sound");

        // A weapon that *does* configure a suppressor rule keeps the documented exception: an explicit rule wins.
        SoundSelection.Selection conditional =
                SoundSelection.selectFire(weapon(SUPPRESSOR_RULE), quietSilencer, SUPPRESSOR_DEVICE);
        assertNotNull(conditional);
        assertEquals("arg_pack:test.silenced", conditional.set().primary().asString());
    }

    @Test
    void caseEaPlainDevicePlaysItsOwnConditionalSound() {
        WeaponDefinition definition = weapon("""
                {
                  "weapon_name": "test_rifle",
                  "display": "arg_pack:weapons/test_rifle",
                  "damage": 25,
                  "sounds": {"fire": "arg_pack:test.fire"},
                  "advanced_features": [
                    {"feature_type": "sound", "fire_sounds": [
                      {"sound": "arg_pack:test.braked",
                       "when": {"supports_attachment_tag_groups": "arg_muzzle_default"}}
                    ]}
                  ]
                }
                """);

        SoundSelection.Selection selection =
                SoundSelection.selectFire(definition, plainDevice(), PLAIN_DEVICE);

        assertNotNull(selection);
        assertFalse(selection.suppressed(), "the device is not a suppressor");
        assertEquals("arg_pack:test.braked", selection.set().primary().asString(),
                "but its own configured condition matched, and that is the whole point of the rule");
    }

    @Test
    void aSuppressorGroupNeverMatchesAPlainDevice() {
        // The group is what distinguishes the two devices, so the same weapon plays a different shot for each of them.
        WeaponDefinition definition = weapon(SUPPRESSOR_RULE);

        assertEquals("arg_pack:test.fire",
                SoundSelection.selectFire(definition, plainDevice(), PLAIN_DEVICE).set().primary().asString());
        assertEquals("arg_pack:test.silenced",
                SoundSelection.selectFire(definition, SILENCED, SUPPRESSOR_DEVICE).set().primary().asString());
    }

    @Test
    void aGroupListMatchesWhenAnyOfItsGroupsIsFitted() {
        // The same 'when' object, declaring two groups instead of one. The shared group reader must keep meaning "any of
        // them is fitted", or a pack that lists a fallback group would silently stop selecting its sound.
        WeaponDefinition definition = weapon("""
                {
                  "weapon_name": "test_rifle",
                  "display": "arg_pack:weapons/test_rifle",
                  "damage": 25,
                  "sounds": {"fire": "arg_pack:test.fire"},
                  "advanced_features": [
                    {"feature_type": "sound", "fire_sounds": [
                      {"sound": "arg_pack:test.braked",
                       "when": {"supports_attachment_tag_groups": ["arg_muzzle_default", "arg_brakes_default"]}}
                    ]}
                  ]
                }
                """);

        assertEquals("arg_pack:test.braked",
                SoundSelection.selectFire(definition, plainDevice(), Set.of("arg_muzzle_default"))
                        .set().primary().asString(), "the first declared group is fitted");
        assertEquals("arg_pack:test.braked",
                SoundSelection.selectFire(definition, plainDevice(), Set.of("arg_brakes_default"))
                        .set().primary().asString(), "the second declared group is fitted");
        assertEquals("arg_pack:test.fire",
                SoundSelection.selectFire(definition, plainDevice(), Set.of("arg_stocks_default"))
                        .set().primary().asString(), "no declared group is fitted, so the normal shot plays");
    }

    @Test
    void theSoundFeatureAndTheSharedGroupConditionAgreeOnEveryConfiguration() {
        // SoundRules now asks the shared AttachmentTagGroupCondition, the same helper the model_part_visibility
        // feature uses. This asserts the two agree for every configuration, which is what makes "one implementation" a
        // fact rather than a claim - and that the sound feature's own answers are the ones it always gave.
        WeaponDefinition definition = weapon(SUPPRESSOR_RULE);
        SoundRules rules = SoundRules.of(definition);
        assertFalse(rules.isEmpty());

        java.util.List<java.util.Set<String>> configurations = java.util.List.of(
                java.util.Set.of(),
                java.util.Set.of("arg_muzzle_default"),
                java.util.Set.of("arg_suppressors_default"),
                java.util.Set.of("arg_muzzle_default", "arg_suppressors_default"),
                java.util.Set.of("arg_stocks_default"),
                java.util.Set.of("arg_scope_default", "arg_stocks_default"));
        for (java.util.Set<String> fitted : configurations) {
            boolean sharedSaysYes = AttachmentTagGroupCondition.anyFitted(
                    java.util.Set.of("arg_suppressors_default"), fitted);
            WeaponSoundSet selected = rules.select(WeaponSoundKey.FIRE, fitted);
            assertEquals(sharedSaysYes, selected != null, "the sound rule and the shared condition disagree for " + fitted);
            if (selected != null) {
                assertEquals("arg_pack:test.silenced", selected.primary().asString());
            }
        }
    }

    private static MuzzleProfile plainDevice() {
        return MuzzleProfile.of(parseFeature("""
                {"feature_type": "muzzles", "suppressor": false, "use_suppressor_sound": false}
                """));
    }

    private static WeaponDefinition weapon(String json) {
        com.google.gson.JsonObject source = parse(json);
        return new WeaponDefinition(
                new ResourceId("arg_pack", "weapons/test"),
                new ResourceId("arg_pack", "weapons/test"),
                "arg_pack:test_rifle",
                source.get("weapon_name").getAsString(),
                com.arg_studios.arg_weaponry.weapon.WeaponType.GUN,
                new ResourceId("arg_pack", "weapons/test_rifle"),
                java.util.List.of(),
                source.get("damage").getAsDouble(),
                null,
                java.util.List.of(),
                1,
                false,
                WeaponDefinition.DEFAULT_TIME_BETWEEN_BURSTS,
                600,
                null,
                null,
                null,
                null,
                null,
                java.util.List.of(),
                java.util.List.of(),
                null,
                sounds(source),
                java.util.Map.of(),
                null,
                null,
                java.util.List.of(),
                java.util.List.of(),
                java.util.List.of(),
                java.util.List.of(),
                java.util.List.of(),
                java.util.List.of(),
                null,
                null,
                source);
    }

    /**
     * @param source a test document
     * @return its {@code sounds} object as the map the definition keeps, so the classic keys behave as in a pack
     */
    private static java.util.Map<String, ResourceId> sounds(com.google.gson.JsonObject source) {
        if (!source.has("sounds") || !source.get("sounds").isJsonObject()) {
            return java.util.Map.of();
        }
        java.util.Map<String, ResourceId> sounds = new java.util.LinkedHashMap<>();
        for (java.util.Map.Entry<String, com.google.gson.JsonElement> entry
                : source.getAsJsonObject("sounds").entrySet()) {
            com.google.gson.JsonElement value = entry.getValue();
            if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
                ResourceId.Result parsed = ResourceId.tryParse(value.getAsString());
                if (parsed.isValid()) {
                    sounds.put(entry.getKey(), parsed.id());
                }
            }
        }
        return java.util.Map.copyOf(sounds);
    }

    private static MuzzleFeature parseFeature(String json) {
        return MuzzleFeature.parse(parse(json), new FeatureContext("arg_pack", "attachment.json", "$"),
                new ValidationReport());
    }

    private static JsonObject parse(String json) {
        try {
            return JsoncReader.parse(json).getAsJsonObject();
        } catch (JsoncReader.JsoncException e) {
            throw new AssertionError("the test document is not valid JSON: " + e.getMessage(), e);
        }
    }
}
