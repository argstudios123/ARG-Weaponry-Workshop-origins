package com.arg_studios.arg_weaponry.features.sounds;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.features.conditions.AttachmentIdCondition;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.audio.WeaponSoundKey;

/**
 * Attachment-<em>id</em> conditions of the {@code sound} feature: {@code when.supports_attachments} and its spellings.
 *
 * <p>This is how a pack says "this sound is for these two magazines": a rule names one or more attachment ids, and it
 * applies while at least one of them is fitted. The group conditions stay what they were - the two vocabularies are
 * independent and combine as AND.</p>
 */
class SoundAttachmentIdConditionTest {

    private static final String EXTENDED = "arg_pack:extended_mag_1";
    private static final String DRUM = "arg_pack:drum_mag";

    @Test
    void supportsAttachmentsMatchesWhenAnyOfTheNamedAttachmentsIsFitted() throws Exception {
        List<String> warnings = new ArrayList<>();
        SoundRules rules = SoundRules.parse(JsoncReader.parse("""
                {
                  "feature_type": "sound",
                  "reload_empty_sounds": [
                    { "sounds": ["arg_pack:weapons/assault_rifles/akr74ru/reload_empty_ext"], "volume": 1.6,
                      "when": { "supports_attachments": ["arg_pack:extended_mag_1", "arg_pack:drum_mag"] } }
                  ]
                }
                """).getAsJsonObject(), (property, message) -> warnings.add(property + ": " + message));

        assertTrue(warnings.isEmpty(), "the shape from the pack must read silently: " + warnings);
        SoundRule rule = rules.rules(WeaponSoundKey.RELOAD_EMPTY).get(0);
        assertEquals(Set.of(EXTENDED, DRUM), rule.requiredAttachments());
        assertEquals(1.6F, rule.set().volume(), 1.0E-6F);

        assertNotNull(rules.select(WeaponSoundKey.RELOAD_EMPTY, Set.of(), Set.of(EXTENDED)),
                "the extended magazine matches");
        assertNotNull(rules.select(WeaponSoundKey.RELOAD_EMPTY, Set.of(), Set.of("arg_pack:other", DRUM)),
                "so does the drum magazine, fitted alongside anything else");
        assertNull(rules.select(WeaponSoundKey.RELOAD_EMPTY, Set.of(), Set.of()),
                "nothing fitted means the rule does not apply");
        assertNull(rules.select(WeaponSoundKey.RELOAD_EMPTY, Set.of(), Set.of("arg_pack:other")),
                "an unrelated attachment does not match");
        assertNull(rules.select(WeaponSoundKey.RELOAD_EMPTY, Set.of("arg_rifle_mags")),
                "ids are not groups: the group form without ids cannot satisfy an id condition");
    }

    @Test
    void everySpellingOfTheAttachmentIdKeysIsAccepted() throws Exception {
        List<String> warnings = new ArrayList<>();
        SoundRules rules = SoundRules.parse(JsoncReader.parse("""
                {
                  "feature_type": "sound",
                  "fire_sounds": [
                    { "sounds": ["arg_pack:a"], "when": { "supports_attachment": "arg_pack:a" } },
                    { "sounds": ["arg_pack:b"], "when": { "supports_attachments": ["arg_pack:b"] } },
                    { "sounds": ["arg_pack:c"], "when": { "has_attachment": "arg_pack:c" } },
                    { "sounds": ["arg_pack:d"], "when": { "has_attachments": ["arg_pack:d"] } }
                  ],
                  "reload_sounds": [
                    { "sounds": ["arg_pack:e"], "when": { "does_not_supports_attachments": "arg_pack:x" } },
                    { "sounds": ["arg_pack:f"], "when": { "does_not_support_attachments": "arg_pack:x" } },
                    { "sounds": ["arg_pack:g"], "when": { "missing_attachment": "arg_pack:x" } },
                    { "sounds": ["arg_pack:h"], "when": { "missing_attachments": ["arg_pack:x"] } },
                    { "sounds": ["arg_pack:i"], "when": { "does_not_supports_attachment": "arg_pack:x" } },
                    { "sounds": ["arg_pack:j"], "when": { "does_not_support_attachment": "arg_pack:x" } }
                  ]
                }
                """).getAsJsonObject(), (property, message) -> warnings.add(property + ": " + message));

        assertTrue(warnings.isEmpty(), "every spelling must read silently: " + warnings);
        List<SoundRule> fire = rules.rules(WeaponSoundKey.FIRE);
        assertEquals(4, fire.size());
        for (SoundRule rule : fire) {
            assertEquals(1, rule.requiredAttachments().size(), "each spelling requires its one id");
            assertTrue(rule.requiredAttachments().contains(rule.set().primary().asString()),
                    "the id is read from the key the rule used: " + rule.set().primary());
        }
        assertEquals(Set.of("arg_pack:a"), fire.get(0).requiredAttachments());
        assertEquals(Set.of("arg_pack:d"), fire.get(3).requiredAttachments());

        List<SoundRule> reload = rules.rules(WeaponSoundKey.RELOAD);
        assertEquals(6, reload.size());
        for (SoundRule rule : reload) {
            assertEquals(Set.of("arg_pack:x"), rule.excludedAttachments(),
                    "every negative spelling excludes the same id: " + rule.set().primary());
        }
        assertNotNull(rules.select(WeaponSoundKey.RELOAD, Set.of(), Set.of()));
        assertNull(rules.select(WeaponSoundKey.RELOAD, Set.of(), Set.of("arg_pack:x")),
                "a fitted excluded id silences the rule");
    }

    @Test
    void idsAndGroupsCombineAsAnd() throws Exception {
        SoundRules rules = parse("""
                { "feature_type": "sound",
                  "fire_sounds": [
                    { "sounds": ["arg_pack:a"],
                      "when": { "supports_attachments": "arg_pack:extended_mag_1",
                                "supports_attachment_tag_groups": "arg_rifle_mags" } }
                  ] }
                """);

        assertNotNull(rules.select(WeaponSoundKey.FIRE, Set.of("arg_rifle_mags"), Set.of(EXTENDED)));
        assertNull(rules.select(WeaponSoundKey.FIRE, Set.of(), Set.of(EXTENDED)),
                "the group must be fitted as well");
        assertNull(rules.select(WeaponSoundKey.FIRE, Set.of("arg_rifle_mags"), Set.of()),
                "and so must the id");
    }

    @Test
    void severalSpellingsOfTheSameConditionAreCombined() throws Exception {
        SoundRules rules = parse("""
                { "feature_type": "sound",
                  "fire_sounds": [
                    { "sounds": ["arg_pack:a"],
                      "when": { "supports_attachment": "arg_pack:extended_mag_1",
                                "supports_attachments": "arg_pack:drum_mag" } }
                  ] }
                """);

        assertEquals(Set.of(EXTENDED, DRUM), rules.rules(WeaponSoundKey.FIRE).get(0).requiredAttachments());
        assertNotNull(rules.select(WeaponSoundKey.FIRE, Set.of(), Set.of(DRUM)));
        assertNotNull(rules.select(WeaponSoundKey.FIRE, Set.of(), Set.of(EXTENDED)));
    }

    @Test
    void aTagGroupNameUnderAnIdKeyIsReportedAndNeverMatches() throws Exception {
        List<String> warnings = new ArrayList<>();
        SoundRules rules = SoundRules.parse(JsoncReader.parse("""
                { "feature_type": "sound",
                  "fire_sounds": [
                    { "sounds": ["arg_pack:a"], "when": { "supports_attachments": "arg_rifle_mags" } }
                  ] }
                """).getAsJsonObject(), (property, message) -> warnings.add(property + ": " + message));

        assertEquals(1, warnings.size(), "one warning for the value that is not an id: " + warnings);
        assertTrue(warnings.get(0).contains("supports_attachment_tag_groups"),
                "the warning points at the key that takes groups: " + warnings);
        assertNull(rules.select(WeaponSoundKey.FIRE, Set.of("arg_rifle_mags"), Set.of(EXTENDED)),
                "a group name written as an id never matches a fitted attachment");
    }

    @Test
    void theFittedAttachmentIdsComeFromTheInstalledTree() {
        AttachmentTree tree = AttachmentTree.of(List.of(
                new AttachmentInstall(ResourceId.tryParse(EXTENDED).id(), List.of("magazine")),
                new AttachmentInstall(ResourceId.tryParse(DRUM).id(), List.of("drum_magazine"))));

        assertEquals(Set.of(EXTENDED, DRUM), AttachmentIdCondition.idsOf(tree));
        assertEquals(Set.of(), AttachmentIdCondition.idsOf(AttachmentTree.EMPTY));
    }

    private static SoundRules parse(String document) throws Exception {
        return SoundRules.parse(JsoncReader.parse(document).getAsJsonObject(), (property, message) -> {
        });
    }
}
