package com.arg_studios.arg_weaponry.features.magazine_override;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.client.animation.IdleAnimationSelector;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinitionParser;
import com.arg_studios.arg_weaponry.weapon.reload.ReloadSequenceSelector;
import com.google.gson.JsonObject;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

/**
 * The {@code random} keyword inside a {@code magazine_override}'s own animation lists.
 *
 * <p>An override entry reuses the gun's top-level readers, so both spellings of {@code when} - the plain string and the
 * array - are read exactly as they are on the gun itself, and the selectors that read the effective lists pick among the
 * random entries by the same rule.</p>
 */
class MagazineOverrideRandomConditionTest {

    private static final int PICKS = 400;

    @Test
    void theOverrideListsReadBothWhenSpellingsAndSelectRandomly() throws Exception {
        JsonObject source = JsoncReader.parse("""
                {
                  "advanced_features": [
                    { "feature_type": "magazine_override",
                      "magazine_bones": ["default_magazine", "mag_extended_1"],
                      "magazine_overrides": [
                        { "attachment_id": "arg_pack:extended_mag_1", "ammo_capacity": 25,
                          "show_bone": "mag_extended_1",
                          "idle_anims": [
                            { "name": "anim.model.idle_a", "duration": 6.0, "when": "random" },
                            { "name": "anim.model.idle_b", "duration": 6.0,
                              "when": ["ammoCount > 0", "random"] }
                          ],
                          "fire_anims": [
                            { "name": "anim.model.fire_a", "duration": 0.36,
                              "when": ["ammoCount > 0", "random"] },
                            { "name": "anim.model.fire_last", "duration": 0.36, "when": "ammoCount == 0" }
                          ],
                          "reload_sequences": [
                            { "stage": "prepare", "animation": "anim.model.reload_a", "duration": 0.4,
                              "when": ["reload_count > 0", "random"] },
                            { "stage": "prepare", "animation": "anim.model.reload_b", "duration": 0.4,
                              "when": "random" }
                          ] }
                      ] }
                  ]
                }
                """).getAsJsonObject();
        ValidationReport report = new ValidationReport();

        MagazineOverrideFeature feature = WeaponDefinitionParser.readMagazineOverride(
                source, "arg_default_pack", "weapons/mag_override_test.json", report);

        assertNotNull(feature);
        assertTrue(report.diagnostics().isEmpty(),
                "a well-formed override must read silently: " + report.diagnostics());
        MagazineOverrideEntry entry = feature.overrides().get(0);
        assertEquals("ammoCount > 0 && random", entry.idleAnimations().get(1).when());
        assertEquals("ammoCount > 0 && random", entry.fireAnimations().get(0).when());
        assertEquals("reload_count > 0 && random", entry.reloadSequences().get(0).when());

        Set<String> idles = new HashSet<>();
        for (int i = 0; i < PICKS; i++) {
            idles.add(IdleAnimationSelector.select(entry.idleAnimations(), 5).animation().orElseThrow());
        }
        assertEquals(Set.of("anim.model.idle_a", "anim.model.idle_b"), idles,
                "both random idle entries of the override are picked");

        assertEquals("anim.model.fire_last",
                IdleAnimationSelector.select(entry.fireAnimations(), 0).animation().orElse(null),
                "the override's last-round clip still wins on an empty magazine");

        Set<String> reloads = new HashSet<>();
        for (int i = 0; i < PICKS; i++) {
            reloads.add(ReloadSequenceSelector.animationName(
                    ReloadSequenceSelector.select(entry.reloadSequences(), 10)));
        }
        assertEquals(Set.of("anim.model.reload_a", "anim.model.reload_b"), reloads,
                "both random reload entries of the override are picked");
        List<WeaponDefinition.ReloadStep> steps = entry.reloadSequences();
        assertEquals(2, steps.size());
    }
}
