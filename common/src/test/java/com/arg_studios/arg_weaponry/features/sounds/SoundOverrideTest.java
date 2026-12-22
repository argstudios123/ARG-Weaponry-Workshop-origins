package com.arg_studios.arg_weaponry.features.sounds;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinitionParser;
import com.arg_studios.arg_weaponry.attachment.definition.feature.FeatureContext;
import com.arg_studios.arg_weaponry.attachment.definition.feature.MuzzleFeature;
import com.arg_studios.arg_weaponry.attachment.muzzle.MuzzleProfile;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.arg_studios.arg_weaponry.weapon.audio.WeaponSoundKey;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The expanded {@code sound} feature: a weapon or a fitted attachment replaces any of the weapon's sounds, not only the
 * shot.
 */
class SoundOverrideTest {

    private static final Set<String> MAGAZINE_GROUPS = Set.of("arg_magazines_default", "arg_rifle_mags");

    @Test
    void aWeaponReloadRuleReplacesTheClassicReloadKey() {
        WeaponDefinition definition = weapon("""
                {
                  "weapon_name": "test_rifle",
                  "display": "arg_pack:weapons/test_rifle",
                  "damage": 25,
                  "sounds": { "reload": "arg_pack:test.reload" },
                  "advanced_features": [
                    {"feature_type": "sound", "reload_sounds": [
                      {"sound": "arg_pack:test.reload_heavy", "volume": 1.4}
                    ]}
                  ]
                }
                """);

        SoundOverrides overrides = SoundOverrides.of(definition);
        SoundSelection.Selection reload = SoundSelection.select(definition, overrides, WeaponSoundKey.RELOAD, Set.of());

        assertNotNull(reload);
        assertEquals(WeaponSoundKey.RELOAD, reload.key());
        assertEquals("arg_pack:test.reload_heavy", reload.set().primary().asString());
        assertEquals(1.4F, reload.set().volume(), 1.0E-6F);
        assertEquals("arg_pack:test.reload", definition.soundSet(WeaponSoundKey.RELOAD).primary().asString(),
                "the classic key is still declared, it is simply outranked");
    }

    @Test
    void aMagazineAttachmentReplacesTheReloadSoundOfTheGun() {
        WeaponDefinition definition = weapon("""
                {
                  "weapon_name": "test_rifle",
                  "display": "arg_pack:weapons/test_rifle",
                  "damage": 25,
                  "sounds": { "reload": "arg_pack:test.reload", "reload_empty": "arg_pack:test.reload_empty" }
                }
                """);
        AttachmentDefinition magazine = attachment("extended_mag", MAGAZINE_GROUPS, """
                "advanced_features": [
                  {"feature_type": "sound",
                   "reload_sounds": [{"sounds": ["arg_pack:mag.reload_a", "arg_pack:mag.reload_b"]}],
                   "reload_empty_sounds": [{"sound": "arg_pack:mag.reload_empty"}]}
                ]""");

        SoundOverrides overrides = SoundOverrides.of(definition, List.of(magazine));

        SoundSelection.Selection reload = SoundSelection.select(definition, overrides, WeaponSoundKey.RELOAD,
                MAGAZINE_GROUPS);
        assertNotNull(reload);
        assertEquals(2, reload.set().size(), "the attachment's variant array is kept");
        assertEquals("arg_pack:mag.reload_a", reload.set().primary().asString());

        SoundSelection.Selection empty = SoundSelection.select(definition, overrides, WeaponSoundKey.RELOAD_EMPTY,
                MAGAZINE_GROUPS);
        assertNotNull(empty);
        assertEquals("arg_pack:mag.reload_empty", empty.set().primary().asString(),
                "the empty reload has its own rule");
        assertEquals(1, overrides.attachmentRuleCount());
    }

    @Test
    void anAttachmentOutranksTheWeaponsOwnRuleAndTheClassicKey() {
        WeaponDefinition definition = weapon("""
                {
                  "weapon_name": "test_rifle",
                  "display": "arg_pack:weapons/test_rifle",
                  "damage": 25,
                  "sounds": { "reload": "arg_pack:test.reload" },
                  "advanced_features": [
                    {"feature_type": "sound", "reload_sounds": [{"sound": "arg_pack:test.reload_own"}]}
                  ]
                }
                """);
        AttachmentDefinition magazine = attachment("extended_mag", MAGAZINE_GROUPS, """
                "advanced_features": [
                  {"feature_type": "sound", "reload_sounds": [{"sound": "arg_pack:mag.reload"}]}
                ]""");

        assertEquals("arg_pack:test.reload_own",
                SoundSelection.select(definition, SoundOverrides.of(definition), WeaponSoundKey.RELOAD, Set.of())
                        .set().primary().asString(),
                "without the magazine the weapon's own rule wins over its classic key");
        assertEquals("arg_pack:mag.reload",
                SoundSelection.select(definition, SoundOverrides.of(definition, List.of(magazine)),
                        WeaponSoundKey.RELOAD, MAGAZINE_GROUPS).set().primary().asString(),
                "with the magazine fitted, the fitted attachment wins");
    }

    @Test
    void theAttachmentInstalledFirstWinsBetweenTwoAttachments() {
        WeaponDefinition definition = weapon("""
                {
                  "weapon_name": "test_rifle",
                  "display": "arg_pack:weapons/test_rifle",
                  "damage": 25,
                  "sounds": { "reload": "arg_pack:test.reload" }
                }
                """);
        AttachmentDefinition first = attachment("mag_a", Set.of("arg_rifle_mags"), """
                "advanced_features": [
                  {"feature_type": "sound", "reload_sounds": [{"sound": "arg_pack:mag_a.reload"}]}
                ]""");
        AttachmentDefinition second = attachment("mag_b", Set.of("arg_rifle_mags"), """
                "advanced_features": [
                  {"feature_type": "sound", "reload_sounds": [{"sound": "arg_pack:mag_b.reload"}]}
                ]""");

        assertEquals("arg_pack:mag_a.reload",
                SoundSelection.select(definition, SoundOverrides.of(definition, List.of(first, second)),
                        WeaponSoundKey.RELOAD, Set.of("arg_rifle_mags")).set().primary().asString());
        assertEquals("arg_pack:mag_b.reload",
                SoundSelection.select(definition, SoundOverrides.of(definition, List.of(second, first)),
                        WeaponSoundKey.RELOAD, Set.of("arg_rifle_mags")).set().primary().asString());
    }

    @Test
    void aVariantArrayOnAnySoundKeepsEverySampleVolumeAndPitch() {
        WeaponDefinition definition = weapon("""
                {
                  "weapon_name": "test_rifle",
                  "display": "arg_pack:weapons/test_rifle",
                  "damage": 25,
                  "sounds": { "inspect": "arg_pack:test.inspect" },
                  "advanced_features": [
                    {"feature_type": "sound", "inspect_sounds": [
                      {"sounds": ["arg_pack:test.i1", "arg_pack:test.i2", "arg_pack:test.i3"],
                       "volume": 1.25, "randomized_pitch": 3.0}
                    ]}
                  ]
                }
                """);

        SoundSelection.Selection inspect = SoundSelection.select(definition, SoundOverrides.of(definition),
                WeaponSoundKey.INSPECT, Set.of());

        assertNotNull(inspect);
        assertEquals(3, inspect.set().size());
        assertEquals("arg_pack:test.i1", inspect.set().primary().asString());
        assertEquals("arg_pack:test.i3", inspect.set().variant(2).asString());
        assertEquals(1.25F, inspect.set().volume(), 1.0E-6F);
        assertEquals(0.03F, inspect.set().pitchVariation(), 1.0E-6F, "3.0 is read as an amplitude of 3 %");
        assertTrue(inspect.set().varies());
    }

    @Test
    void aRuleAppliesOnlyWhileItsGroupsAreFitted() {
        AttachmentDefinition magazine = attachment("extended_mag", MAGAZINE_GROUPS, """
                "advanced_features": [
                  {"feature_type": "sound", "reload_sounds": [
                    {"sound": "arg_pack:mag.heavy_reload",
                     "when": {"supports_attachment_tag_groups": "arg_rifle_mags"}}
                  ]}
                ]""");
        WeaponDefinition definition = weapon("""
                {
                  "weapon_name": "test_rifle",
                  "display": "arg_pack:weapons/test_rifle",
                  "damage": 25,
                  "sounds": { "reload": "arg_pack:test.reload" }
                }
                """);
        SoundOverrides overrides = SoundOverrides.of(definition, List.of(magazine));

        assertEquals("arg_pack:mag.heavy_reload",
                SoundSelection.select(definition, overrides, WeaponSoundKey.RELOAD, Set.of("arg_rifle_mags"))
                        .set().primary().asString(),
                "the declared group is fitted");
        assertEquals("arg_pack:test.reload",
                SoundSelection.select(definition, overrides, WeaponSoundKey.RELOAD, Set.of("arg_grips_default"))
                        .set().primary().asString(),
                "no declared group is fitted, so the weapon's classic reload plays");
    }

    @Test
    void doesNotSupportsExcludesTheGroupsItNames() {
        // The shipped AKR-74U declares its plain firing variants with does_not_supports_attachment_tag_groups; the
        // condition has to mean "none of these groups is fitted", or that entry would also match a suppressed weapon.
        WeaponDefinition definition = weapon("""
                {
                  "weapon_name": "test_rifle",
                  "display": "arg_pack:weapons/test_rifle",
                  "damage": 25,
                  "sounds": { "fire": "arg_pack:test.fire" },
                  "advanced_features": [
                    {"feature_type": "sound", "fire_sounds": [
                      {"sound": "arg_pack:test.silenced",
                       "when": {"supports_attachment_tag_groups": "arg_suppressors_default"}},
                      {"sound": "arg_pack:test.plain",
                       "when": {"does_not_supports_attachment_tag_groups": "arg_suppressors_default"}}
                    ]}
                  ]
                }
                """);

        assertEquals("arg_pack:test.silenced",
                SoundSelection.selectFire(definition, MuzzleProfile.NONE, Set.of("arg_suppressors_default"))
                        .set().primary().asString());
        assertEquals("arg_pack:test.plain",
                SoundSelection.selectFire(definition, MuzzleProfile.NONE, Set.of("arg_muzzle_default"))
                        .set().primary().asString());

        // The second documented spelling of the same condition behaves identically.
        WeaponDefinition alternate = weapon("""
                {
                  "weapon_name": "test_rifle",
                  "display": "arg_pack:weapons/test_rifle",
                  "damage": 25,
                  "sounds": { "fire": "arg_pack:test.fire" },
                  "advanced_features": [
                    {"feature_type": "sound", "fire_sounds": [
                      {"sound": "arg_pack:test.plain",
                       "when": {"does_not_support_attachment_tag_groups": "arg_suppressors_default"}}
                    ]}
                  ]
                }
                """);
        assertEquals("arg_pack:test.plain",
                SoundSelection.selectFire(alternate, MuzzleProfile.NONE, Set.of("arg_muzzle_default"))
                        .set().primary().asString());
        assertEquals("arg_pack:test.fire",
                SoundSelection.selectFire(alternate, MuzzleProfile.NONE, Set.of("arg_suppressors_default"))
                        .set().primary().asString(),
                "a fitted suppressor excludes the plain variant");
    }

    @Test
    void aDrawRuleJoinsTheVariantChainInPriorityOrder() {
        WeaponDefinition definition = weapon("""
                {
                  "weapon_name": "test_rifle",
                  "display": "arg_pack:weapons/test_rifle",
                  "damage": 25,
                  "sounds": { "draw": "arg_pack:test.draw" },
                  "advanced_features": [
                    {"feature_type": "sound",
                     "draw_sounds": [{"sound": "arg_pack:test.draw_rule"}],
                     "draw_empty_sounds": [{"sound": "arg_pack:test.draw_empty_rule"}]}
                  ]
                }
                """);
        SoundOverrides overrides = SoundOverrides.of(definition);

        List<SoundSelection.Selection> empty = SoundSelection.chain(definition, overrides, Set.of(),
                SoundSelection.drawCandidates(false, true));
        assertEquals(2, empty.size(), "the empty variant and then the ordinary draw");
        assertEquals(WeaponSoundKey.DRAW_EMPTY, empty.get(0).key());
        assertEquals("arg_pack:test.draw_empty_rule", empty.get(0).set().primary().asString());
        assertEquals(WeaponSoundKey.DRAW, empty.get(1).key());
        assertEquals("arg_pack:test.draw_rule", empty.get(1).set().primary().asString());

        List<SoundSelection.Selection> loaded = SoundSelection.chain(definition, overrides, Set.of(),
                SoundSelection.drawCandidates(false, false));
        assertEquals(1, loaded.size());
        assertEquals(WeaponSoundKey.DRAW, loaded.get(0).key());
        assertEquals("arg_pack:test.draw_rule", loaded.get(0).set().primary().asString());

        List<SoundSelection.Selection> first = SoundSelection.chain(definition, overrides, Set.of(),
                SoundSelection.drawCandidates(true, false));
        assertEquals(1, first.size(), "no first-draw rule is declared, so the ordinary draw is the only entry");
        assertEquals(WeaponSoundKey.DRAW, first.get(0).key());
    }

    @Test
    void aWeaponWithoutRulesKeepsTheClassicChainAndTheClassicHitKeys() {
        WeaponDefinition definition = weapon("""
                {
                  "weapon_name": "test_rifle",
                  "display": "arg_pack:weapons/test_rifle",
                  "damage": 25,
                  "sounds": {
                    "draw": "arg_pack:test.draw",
                    "draw_first": "arg_pack:test.draw_first",
                    "draw_empty": "arg_pack:test.draw_empty",
                    "holster": "arg_pack:test.holster",
                    "holster_empty": "arg_pack:test.holster_empty",
                    "headshot": "arg_pack:test.headshot"
                  }
                }
                """);
        SoundOverrides overrides = SoundOverrides.of(definition);
        assertTrue(overrides.isEmpty(), "a pack that declares no sound feature overrides nothing");

        List<SoundSelection.Selection> draw = SoundSelection.chain(definition, overrides, Set.of(),
                SoundSelection.drawCandidates(true, true));
        assertEquals(List.of(WeaponSoundKey.DRAW_FIRST, WeaponSoundKey.DRAW_EMPTY, WeaponSoundKey.DRAW),
                draw.stream().map(SoundSelection.Selection::key).toList(),
                "exactly the chain WeaponSounds.drawKeys builds");
        assertEquals("arg_pack:test.draw_first", draw.get(0).set().primary().asString());

        List<SoundSelection.Selection> holster = SoundSelection.chain(definition, overrides, Set.of(),
                SoundSelection.holsterCandidates(true));
        assertEquals(List.of(WeaponSoundKey.HOLSTER_EMPTY, WeaponSoundKey.HOLSTER),
                holster.stream().map(SoundSelection.Selection::key).toList());

        assertEquals("arg_pack:test.headshot",
                SoundSelection.hit(definition, overrides, Set.of(), true, false).set().primary().asString());
        assertNull(SoundSelection.hit(definition, overrides, Set.of(), false, true),
                "a kill with no entity_wasted key stays silent, exactly as before the feature");
    }

    @Test
    void aHitRuleReplacesTheHitFeedback() {
        WeaponDefinition definition = weapon("""
                {
                  "weapon_name": "test_rifle",
                  "display": "arg_pack:weapons/test_rifle",
                  "damage": 25,
                  "sounds": { "entity_wasted": "arg_pack:test.wasted" },
                  "advanced_features": [
                    {"feature_type": "sound", "entity_wasted_sounds": [
                      {"sounds": ["arg_pack:test.kill_a", "arg_pack:test.kill_b"], "volume": 0.8}
                    ]}
                  ]
                }
                """);

        SoundSelection.Selection feedback = SoundSelection.hit(definition, SoundOverrides.of(definition), Set.of(),
                false, true);

        assertNotNull(feedback);
        assertEquals(WeaponSoundKey.ENTITY_WASTED, feedback.key());
        assertEquals(2, feedback.set().size());
        assertEquals("arg_pack:test.kill_a", feedback.set().primary().asString());
        assertEquals(0.8F, feedback.set().volume(), 1.0E-6F);
    }

    @Test
    void aSuppressedRuleIsUsedWhenASilencerAsksForIt() {
        WeaponDefinition definition = weapon("""
                {
                  "weapon_name": "test_rifle",
                  "display": "arg_pack:weapons/test_rifle",
                  "damage": 25,
                  "sounds": { "fire": "arg_pack:test.fire", "fire_suppressed": "arg_pack:test.fire_suppressed" },
                  "advanced_features": [
                    {"feature_type": "sound", "fire_suppressed_sounds": [
                      {"sound": "arg_pack:test.suppressed_rule"}
                    ]}
                  ]
                }
                """);
        MuzzleProfile silenced = MuzzleProfile.of(MuzzleFeature.parse(parse("""
                {"feature_type": "muzzles", "suppressor": true, "use_suppressor_sound": true}
                """), new FeatureContext("arg_pack", "attachment.json", "$"), new ValidationReport()));

        SoundSelection.Selection suppressed = SoundSelection.selectFire(definition, silenced, Set.of());
        assertNotNull(suppressed);
        assertTrue(suppressed.suppressed());
        assertEquals(WeaponSoundKey.FIRE_SUPPRESSED, suppressed.key());
        assertEquals("arg_pack:test.suppressed_rule", suppressed.set().primary().asString());

        assertEquals("arg_pack:test.fire",
                SoundSelection.selectFire(definition, MuzzleProfile.NONE, Set.of()).set().primary().asString(),
                "without a silencer the ordinary shot plays");
    }

    @Test
    void aPackWithoutTheSoundFeatureKeepsItsClassicNonFireSounds() {
        WeaponDefinition definition = weapon("""
                {
                  "weapon_name": "test_rifle",
                  "display": "arg_pack:weapons/test_rifle",
                  "damage": 25,
                  "sounds": { "reload": "arg_pack:test.reload", "inspect": "arg_pack:test.inspect" }
                }
                """);
        SoundOverrides overrides = SoundOverrides.of(definition);
        assertTrue(overrides.isEmpty());
        assertTrue(SoundRules.of(definition).isEmpty());

        assertEquals("arg_pack:test.reload",
                SoundSelection.select(definition, overrides, WeaponSoundKey.RELOAD, Set.of()).set().primary()
                        .asString());
        assertEquals("arg_pack:test.inspect",
                SoundSelection.select(definition, overrides, WeaponSoundKey.INSPECT, Set.of()).set().primary()
                        .asString());
        assertNull(SoundSelection.select(definition, overrides, WeaponSoundKey.HOLSTER, Set.of()),
                "an undeclared key with no rule stays silent");
        assertEquals(0, overrides.attachmentRuleCount());
        assertFalse(SoundSelection.select(definition, overrides, WeaponSoundKey.RELOAD, Set.of()).suppressed());
    }

    // --- helpers -----------------------------------------------------------------------------------------------------

    private static JsonObject parse(String json) {
        try {
            return JsoncReader.parse(json).getAsJsonObject();
        } catch (JsoncReader.JsoncException e) {
            throw new AssertionError("the test document is not valid JSON: " + e.getMessage(), e);
        }
    }

    private static AttachmentDefinition attachment(String id, Set<String> groups, String extra) {
        String groupList = groups.stream().map(group -> "\"" + group + "\"")
                .reduce((left, right) -> left + "," + right).orElse("");
        String json = "{\"attachment_name\": \"" + id + "\", \"attachment_id\": \"arg_pack:" + id + "\","
                + " \"attachment_category\": \"magazines\", \"attachment_tag_groups\": [" + groupList + "],"
                + " \"display\": \"arg_pack:attachments/" + id + "\", " + extra + "}";
        return new AttachmentDefinitionParser("arg_pack", "attachments/x/" + id + ".json",
                new ResourceId("arg_pack", "attachments/x/" + id), new ValidationReport()).parse(parse(json));
    }

    private static WeaponDefinition weapon(String json) {
        JsonObject source = parse(json);
        return new WeaponDefinition(
                new ResourceId("arg_pack", "weapons/test"),
                new ResourceId("arg_pack", "weapons/test"),
                "arg_pack:test_rifle",
                source.get("weapon_name").getAsString(),
                com.arg_studios.arg_weaponry.weapon.WeaponType.GUN,
                new ResourceId("arg_pack", "weapons/test_rifle"),
                List.of(),
                source.get("damage").getAsDouble(),
                null,
                List.of(),
                1,
                false,
                WeaponDefinition.DEFAULT_TIME_BETWEEN_BURSTS,
                600,
                null,
                null,
                null,
                null,
                null,
                List.of(),
                List.of(),
                null,
                sounds(source),
                Map.of(),
                null,
                null,
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                null,
                null,
                source);
    }

    private static Map<String, ResourceId> sounds(JsonObject source) {
        if (!source.has("sounds") || !source.get("sounds").isJsonObject()) {
            return Map.of();
        }
        Map<String, ResourceId> sounds = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : source.getAsJsonObject("sounds").entrySet()) {
            JsonElement value = entry.getValue();
            if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
                ResourceId.Result parsed = ResourceId.tryParse(value.getAsString());
                if (parsed.isValid()) {
                    sounds.put(entry.getKey(), parsed.id());
                }
            }
        }
        return Map.copyOf(sounds);
    }
}
