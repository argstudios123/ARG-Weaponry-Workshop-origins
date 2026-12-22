package com.arg_studios.arg_weaponry.features.sounds;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.audio.WeaponSoundKey;
import com.arg_studios.arg_weaponry.weapon.audio.WeaponSoundSet;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

/**
 * The {@code random} keyword in a {@code sound} rule's {@code when}.
 *
 * <p>The keyword is read as the object key {@code {"random": true}}, as the string {@code "random"} and as an array
 * containing it, and it combines with the tag-group keys, which still all have to hold. A random rule only plays when
 * no rule without the keyword matches the sound; then one of the eligible random rules is picked at random, once per
 * {@link SoundRules#select} call - i.e. once per sound play. Existing rules keep their first-match priority and the
 * {@code sounds} variants of the chosen set are untouched.</p>
 */
class SoundRandomConditionTest {

    private static final int PLAYS = 400;

    @Test
    void everySpellingOfRandomIsAcceptedAndCombinesWithTheTagGroups() throws Exception {
        List<String> warnings = new ArrayList<>();
        SoundRules rules = SoundRules.parse(JsoncReader.parse("""
                {
                  "feature_type": "sound",
                  "fire_sounds": [
                    { "sounds": ["arg_pack:a"], "when": { "random": true } },
                    { "sounds": ["arg_pack:b"], "when": "random" },
                    { "sounds": ["arg_pack:c"], "when": ["random"] },
                    { "sounds": ["arg_pack:d"],
                      "when": { "supports_attachment_tag_groups": "arg_suppressors_default", "random": true } },
                    { "sounds": ["arg_pack:e"],
                      "when": { "does_not_supports_attachment_tag_groups": "arg_muzzle_default", "random": true } }
                  ]
                }
                """).getAsJsonObject(), (property, message) -> warnings.add(property + ": " + message));

        assertTrue(warnings.isEmpty(), "every spelling must read silently: " + warnings);
        List<SoundRule> entries = rules.rules(WeaponSoundKey.FIRE);
        assertEquals(5, entries.size());
        for (SoundRule rule : entries) {
            assertTrue(rule.usesRandom(), "the rule declares the random keyword: " + rule.set().primary());
            assertFalse(rule.alwaysMatches(), "a random candidate is not an unconditional rule");
        }
        assertEquals(Set.of("arg_suppressors_default"), entries.get(3).requiredGroups(),
                "the tag-group keys are still read next to the keyword");
        assertEquals(Set.of("arg_muzzle_default"), entries.get(4).excludedGroups());
    }

    @Test
    void eligibleRandomRulesArePickedAtRandomOverManyPlays() throws Exception {
        SoundRules rules = parse("""
                { "feature_type": "sound",
                  "fire_sounds": [
                    { "sounds": ["arg_pack:a"], "when": { "random": true } },
                    { "sounds": ["arg_pack:b"], "when": "random" },
                    { "sounds": ["arg_pack:c"],
                      "when": { "supports_attachment_tag_groups": "arg_suppressors_default", "random": true } }
                  ] }
                """);

        Set<String> seen = new HashSet<>();
        for (int play = 0; play < PLAYS; play++) {
            WeaponSoundSet set = rules.select(WeaponSoundKey.FIRE, Set.of());
            assertNotNull(set);
            String id = set.primary().asString();
            assertTrue(Set.of("arg_pack:a", "arg_pack:b").contains(id),
                    "the suppressed rule's group is not fitted, so only the other two are eligible, got " + id);
            seen.add(id);
        }
        assertEquals(Set.of("arg_pack:a", "arg_pack:b"), seen,
                "both eligible random rules are picked over many plays");
    }

    @Test
    void aMatchingRuleWithoutRandomKeepsItsPriority() throws Exception {
        SoundRules rules = parse("""
                { "feature_type": "sound",
                  "fire_sounds": [
                    { "sounds": ["arg_pack:a"], "when": { "random": true } },
                    { "sounds": ["arg_pack:b"], "when": "random" },
                    { "sounds": ["arg_pack:loaded"],
                      "when": { "does_not_supports_attachment_tag_groups": "arg_suppressors_default" } }
                  ] }
                """);

        for (int play = 0; play < PLAYS; play++) {
            assertEquals("arg_pack:loaded", rules.select(WeaponSoundKey.FIRE, Set.of()).primary().asString(),
                    "a matching rule without 'random' always wins");
            String picked = rules.select(WeaponSoundKey.FIRE, Set.of("arg_suppressors_default")).primary().asString();
            assertTrue(Set.of("arg_pack:a", "arg_pack:b").contains(picked),
                    "with the excluded group fitted the deterministic rule does not match, so the random pool plays");
        }
    }

    @Test
    void aRandomRuleOnlyMatchesWhileItsGroupsHold() throws Exception {
        SoundRules rules = parse("""
                { "feature_type": "sound",
                  "fire_sounds": [
                    { "sounds": ["arg_pack:suppressed"],
                      "when": { "supports_attachment_tag_groups": "arg_suppressors_default", "random": true } }
                  ] }
                """);

        assertNull(rules.select(WeaponSoundKey.FIRE, Set.of()),
                "the random rule's group is not fitted, so the random pool is empty");
        for (int play = 0; play < PLAYS; play++) {
            assertEquals("arg_pack:suppressed",
                    rules.select(WeaponSoundKey.FIRE, Set.of("arg_suppressors_default")).primary().asString(),
                    "the only eligible random rule is the one that plays");
        }
    }

    @Test
    void theClassicRulesStillWinAndTheirVariantsAreUntouched() throws Exception {
        SoundRules rules = parse("""
                { "feature_type": "sound",
                  "fire_sounds": [
                    { "sounds": ["arg_pack:a", "arg_pack:b"],
                      "when": { "supports_attachment_tag_groups": "arg_muzzle_default" } },
                    { "sounds": ["arg_pack:c"], "when": { "random": true } }
                  ] }
                """);

        for (int play = 0; play < 50; play++) {
            WeaponSoundSet set = rules.select(WeaponSoundKey.FIRE, Set.of("arg_muzzle_default"));
            assertNotNull(set);
            assertEquals(2, set.size(), "the chosen set keeps its 'sounds' variants");
            assertEquals("arg_pack:a", set.primary().asString());
        }
        assertEquals("arg_pack:c",
                rules.select(WeaponSoundKey.FIRE, Set.of()).primary().asString(),
                "with the deterministic rule's group absent the random rule plays");
    }

    @Test
    void anArrayCanCombineTheKeywordWithAnObjectThatDeclaresTheGroups() throws Exception {
        SoundRules rules = parse("""
                { "feature_type": "sound",
                  "fire_sounds": [
                    { "sounds": ["arg_pack:a"],
                      "when": ["random", { "supports_attachment_tag_groups": "arg_suppressors_default" }] }
                  ] }
                """);

        SoundRule entry = rules.rules(WeaponSoundKey.FIRE).get(0);
        assertTrue(entry.usesRandom());
        assertEquals(Set.of("arg_suppressors_default"), entry.requiredGroups(),
                "every group an item of the array declares still has to hold");
        assertNull(rules.select(WeaponSoundKey.FIRE, Set.of()),
                "the group is not fitted, so the random candidate is not eligible");
        assertEquals("arg_pack:a",
                rules.select(WeaponSoundKey.FIRE, Set.of("arg_suppressors_default")).primary().asString());
    }

    private static SoundRules parse(String json) throws Exception {
        List<String> warnings = new ArrayList<>();
        SoundRules rules = SoundRules.parse(JsoncReader.parse(json).getAsJsonObject(),
                (property, message) -> warnings.add(property + ": " + message));
        assertTrue(warnings.isEmpty(), "the document must read silently: " + warnings);
        return rules;
    }
}
