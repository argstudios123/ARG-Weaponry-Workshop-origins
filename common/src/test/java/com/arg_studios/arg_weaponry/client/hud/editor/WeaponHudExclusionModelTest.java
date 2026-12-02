package com.arg_studios.arg_weaponry.client.hud.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

/**
 * The exclusion selector's supported ids, unknown-id preservation and document serialization.
 */
class WeaponHudExclusionModelTest {

    @Test
    void choicesContainTheFiveSupportedHudIds() {
        List<WeaponHudExclusionModel.Choice> choices = WeaponHudExclusionModel.choices(WeaponHudConfig.defaults());

        assertEquals(List.of("reloading_text", "low_ammo_text_on_crosshair", "ammo_counter", "reserve_ammo",
                "fireModeText"), choices.stream().map(WeaponHudExclusionModel.Choice::id).toList());
    }

    @Test
    void legacyIdsAreAppendedAndPreservedWhenTheSelectionIsApplied() {
        WeaponHudDocument document = WeaponHudDocument.createNew("Exclusion Test", "test_pack");
        document.setGlobalRotation(new WeaponHudConfig.Rotation(WeaponHudConfig.RotationType.THREE_D, 1.0, 2.0,
                3.0, Set.of("ammo_counter", "legacy_element_id")));

        List<WeaponHudExclusionModel.Choice> choices = WeaponHudExclusionModel.choices(document.config());
        assertTrue(choices.stream().anyMatch(choice -> "legacy_element_id".equals(choice.id())
                && choice.label().contains("Legacy")));

        Set<String> draft = WeaponHudExclusionModel.copy(document.config().rotation().excludeElements());
        draft = WeaponHudExclusionModel.toggle(draft, "reserve_ammo");
        document.setGlobalRotation(document.config().rotation().withExcludeElements(new LinkedHashSet<>(draft)));

        JsonArray excluded = document.toJson().getAsJsonObject("rotation").getAsJsonArray("exclude_elements");
        assertTrue(contains(excluded, "ammo_counter"));
        assertTrue(contains(excluded, "reserve_ammo"));
        assertTrue(contains(excluded, "legacy_element_id"), "an unknown id must survive Apply");
    }

    @Test
    void toggleAndSummaryBehaveWithoutMutatingTheInput() {
        Set<String> original = Set.of("reloading_text");
        Set<String> toggled = WeaponHudExclusionModel.toggle(original, "ammo_counter");
        assertEquals(Set.of("reloading_text"), original);
        assertEquals(Set.of("reloading_text", "ammo_counter"), toggled);
        assertEquals("None", WeaponHudExclusionModel.summary(Set.of()));
        assertEquals("2 selected", WeaponHudExclusionModel.summary(toggled));
        assertEquals(Set.of(), WeaponHudExclusionModel.toggle(Set.of(), null));
    }

    @Test
    void clearWritesNoExclusions() {
        WeaponHudDocument document = WeaponHudDocument.createNew("Exclusion Clear Test", "test_pack");
        document.setGlobalRotation(new WeaponHudConfig.Rotation(WeaponHudConfig.RotationType.TWO_D, 0.0, 0.0,
                15.0, Set.of("ammo_counter", "legacy_element_id")));

        document.setGlobalRotation(document.config().rotation().withExcludeElements(Set.of()));

        JsonObject rotation = document.toJson().getAsJsonObject("rotation");
        assertFalse(rotation.has("exclude_elements"));
        assertTrue(document.config().rotation().excludeElements().isEmpty());
    }

    private static boolean contains(JsonArray array, String value) {
        for (int index = 0; index < array.size(); index++) {
            if (value.equals(array.get(index).getAsString())) {
                return true;
            }
        }
        return false;
    }
}
