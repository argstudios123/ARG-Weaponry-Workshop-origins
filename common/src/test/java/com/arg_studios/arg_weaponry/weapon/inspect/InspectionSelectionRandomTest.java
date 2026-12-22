package com.arg_studios.arg_weaponry.weapon.inspect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

/**
 * The {@code random} keyword on the {@code inspect_anims} list.
 *
 * <p>{@link InspectionSelection#select(java.util.List, int)} is called once when an inspection starts, so the pick is
 * made once per inspection. The priority rule is the idle list's: the first matching entry without the keyword wins, and
 * the random entries are only consulted when none of those matches.</p>
 */
class InspectionSelectionRandomTest {

    private static final int PICKS = 400;

    @Test
    void randomInspectEntriesAreChosenWhenNoEntryWithoutRandomMatches() {
        List<WeaponDefinition.AnimationSelection> entries = List.of(
                selection("anim.model.inspect_a", "random"),
                selection("anim.model.inspect_b", "ammoCount > 0 && random"),
                selection("anim.model.inspect_empty", "ammoCount == 0"));

        Set<String> seen = new HashSet<>();
        for (int i = 0; i < PICKS; i++) {
            InspectionSelection.Result result = InspectionSelection.select(entries, 5);
            assertTrue(result.isPresent());
            String name = result.orElseNull().name();
            assertTrue(Set.of("anim.model.inspect_a", "anim.model.inspect_b").contains(name),
                    "only the eligible random entries may be chosen, got " + name);
            seen.add(name);
        }
        assertEquals(Set.of("anim.model.inspect_a", "anim.model.inspect_b"), seen);
    }

    @Test
    void anEntryWithoutRandomStillWinsAndTheEmptyInspectClipIsKept() {
        List<WeaponDefinition.AnimationSelection> entries = List.of(
                selection("anim.model.inspect_a", "random"),
                selection("anim.model.inspect_b", "random"),
                selection("anim.model.inspect_loaded", "ammoCount > 0"),
                selection("anim.model.inspect_empty", "ammoCount == 0"));

        for (int i = 0; i < PICKS; i++) {
            assertEquals("anim.model.inspect_loaded",
                    InspectionSelection.select(entries, 5).orElseNull().name());
            assertEquals("anim.model.inspect_empty",
                    InspectionSelection.select(entries, 0).orElseNull().name(),
                    "random entries must not replace the empty-magazine inspection clip");
        }
    }

    @Test
    void anUnsupportedConditionIsStillReportedAndNeverBecomesARandomPick() {
        List<WeaponDefinition.AnimationSelection> entries = List.of(
                selection("anim.model.inspect_bad", "health > 0"),
                selection("anim.model.inspect_a", "random"));

        InspectionSelection.Result result = InspectionSelection.select(entries, 5);

        assertEquals(List.of("health > 0"), result.unsupportedConditions());
        assertEquals("anim.model.inspect_a", result.orElseNull().name());
        assertFalse(InspectionSelection.select(List.of(selection("bad", "health > 0")), 5).isPresent());
    }

    private static WeaponDefinition.AnimationSelection selection(String name, String when) {
        return new WeaponDefinition.AnimationSelection(name, 8.5, when);
    }
}
