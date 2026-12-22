package com.arg_studios.arg_weaponry.client.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

/**
 * The {@code random} condition keyword and the array (conjunction) spelling of {@code when}.
 *
 * <p>Two pack versions are pinned here, exactly as the task states them. Version A writes the plain string
 * {@code "when": "random"} on the second and third firing entries and leaves the first one without the keyword;
 * Version B also puts the keyword inside an array - {@code "when": ["ammoCount > 0", "random"]} - which the parser
 * normalizes to {@code ammoCount > 0 && random}. The rule under test is the same for both: an entry that does not
 * declare {@code random} keeps its priority, and only when none of those matches is one of the eligible random entries
 * picked, once per selection call.</p>
 */
class IdleAnimationSelectorRandomConditionTest {

    /** How many picks a probabilistic assertion makes: the chance of a wrong verdict is (2/3)^400. */
    private static final int PICKS = 400;

    /** Version A: {@code anim.model.fire} carries no {@code random} keyword. */
    private static final List<WeaponDefinition.AnimationSelection> VERSION_A = List.of(
            selection("anim.model.fire", "ammoCount > 0"),
            selection("anim.model.fire2", "random"),
            selection("anim.model.fire3", "random"),
            selection("anim.model.fire_last", "ammoCount == 0"));

    /** Version B: the first entry declares the keyword inside an array, which the parser joins with {@code &&}. */
    private static final List<WeaponDefinition.AnimationSelection> VERSION_B = List.of(
            selection("anim.model.fire", "ammoCount > 0 && random"),
            selection("anim.model.fire2", "random"),
            selection("anim.model.fire3", "random"),
            selection("anim.model.fire_last", "ammoCount == 0"));

    // ---------------------------------------------------------------- the condition itself

    @Test
    void theRandomKeywordAloneHoldsForEveryAmmunitionCount() {
        for (int ammo = -1; ammo <= 8; ammo++) {
            assertEquals(Boolean.TRUE, IdleAnimationSelector.matches("random", ammo),
                    "'random' never rejects an entry it marks, at ammoCount " + ammo);
        }
        assertTrue(IdleAnimationSelector.declaresRandom("random"));
        assertFalse(IdleAnimationSelector.declaresRandom("ammoCount > 0"));
        assertFalse(IdleAnimationSelector.declaresRandom(null));
    }

    @Test
    void randomInsideAnArrayWithAmmoCountStillRequiresTheAmmoCount() {
        // The parser joins ["ammoCount > 0", "random"] into this one string.
        String joined = "ammoCount > 0 && random";

        assertEquals(Boolean.FALSE, IdleAnimationSelector.matches(joined, 0),
                "the random marker must not make the ammo comparison pass");
        assertEquals(Boolean.TRUE, IdleAnimationSelector.matches(joined, 1));
        assertEquals(Boolean.TRUE, IdleAnimationSelector.matches(joined, 30));
        assertTrue(IdleAnimationSelector.declaresRandom(joined));
        assertEquals(Boolean.FALSE, IdleAnimationSelector.matches("ammoCount == 0 && random", 4));
        assertEquals(Boolean.TRUE, IdleAnimationSelector.matches("ammoCount == 0 && random", 0));
    }

    @Test
    void theExistingConditionsAreUnchanged() {
        assertEquals(Boolean.TRUE, IdleAnimationSelector.matches("ammoCount > 0", 1));
        assertEquals(Boolean.FALSE, IdleAnimationSelector.matches("ammoCount > 0", 0));
        assertEquals(Boolean.TRUE, IdleAnimationSelector.matches("ammoCount == 0", 0));
        assertEquals(Boolean.TRUE, IdleAnimationSelector.matches("ammoCount >= 2", 2));
        assertEquals(Boolean.TRUE, IdleAnimationSelector.matches(null, 3), "an absent condition always applies");
        assertEquals(Boolean.TRUE, IdleAnimationSelector.matches("*", 3));
        assertNull(IdleAnimationSelector.matches("health > 0", 3), "an unknown expression is still unsupported");
        assertNull(IdleAnimationSelector.matches("ammoCount > 0 && nonsense", 3),
                "one unsupported part still makes the whole condition unsupported");

        List<WeaponDefinition.AnimationSelection> plain = List.of(
                selection("anim.model.idle", "ammoCount > 0"),
                selection("anim.model.idle_empty", "ammoCount == 0"));
        assertEquals("anim.model.idle", pick(plain, 5), "the first matching entry still wins");
        assertEquals("anim.model.idle_empty", pick(plain, 0));
        IdleAnimationSelector.Selection unsupported = IdleAnimationSelector.select(
                List.of(selection("anim.model.other", "health > 0")), 5);
        assertTrue(unsupported.animation().isEmpty());
        assertEquals(List.of("health > 0"), unsupported.unsupportedConditions());
    }

    // ---------------------------------------------------------------- Version A

    @Test
    void versionAFireAlwaysWinsWhileItsConditionHolds() {
        for (int i = 0; i < PICKS; i++) {
            assertEquals("anim.model.fire", pick(VERSION_A, 5),
                    "an entry without 'random' keeps its priority, so fire is always selected while ammoCount > 0");
        }
    }

    @Test
    void versionALastRoundClipWinsWhenTheMagazineIsEmpty() {
        for (int i = 0; i < PICKS; i++) {
            assertEquals("anim.model.fire_last", pick(VERSION_A, 0),
                    "random entries must never replace the last-round clip");
        }
    }

    // ---------------------------------------------------------------- Version B

    @Test
    void versionBChoosesAmongAllThreeRandomEntries() {
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < PICKS; i++) {
            String chosen = pick(VERSION_B, 5);
            assertTrue(Set.of("anim.model.fire", "anim.model.fire2", "anim.model.fire3").contains(chosen),
                    "only the eligible random entries may be chosen, got " + chosen);
            seen.add(chosen);
        }
        assertEquals(Set.of("anim.model.fire", "anim.model.fire2", "anim.model.fire3"), seen,
                "all three random entries are picked over many shots");
    }

    @Test
    void versionBStillPlaysTheLastRoundClipWhenTheMagazineIsEmpty() {
        for (int i = 0; i < PICKS; i++) {
            assertEquals("anim.model.fire_last", pick(VERSION_B, 0),
                    "the random entries are ineligible at ammo 0 and the deterministic clip still wins");
        }
    }

    // ---------------------------------------------------------------- pick once per action

    @Test
    void aChosenRandomEntryIsKeptWhileItStaysEligible() {
        for (int ammo = 1; ammo <= 12; ammo++) {
            assertEquals("anim.model.fire2",
                    IdleAnimationSelector.select(VERSION_B, ammo, "anim.model.fire2").animation().orElse(null),
                    "the idle re-evaluation on an ammunition change must not re-roll the chosen random clip");
        }
        assertEquals("anim.model.fire_last",
                IdleAnimationSelector.select(VERSION_B, 0, "anim.model.fire2").animation().orElse(null),
                "a deterministic entry still outranks the remembered random one");
    }

    @Test
    void aPreferredEntryThatIsNotInTheRandomPoolIsIgnored() {
        assertEquals("anim.model.fire_last",
                IdleAnimationSelector.select(VERSION_B, 0, "anim.model.fire").animation().orElse(null),
                "the remembered clip is no longer eligible, so the matching deterministic entry plays");
        String chosen = IdleAnimationSelector.select(VERSION_B, 5, "anim.model.fire_last")
                .animation().orElse(null);
        assertTrue(Set.of("anim.model.fire", "anim.model.fire2", "anim.model.fire3").contains(chosen),
                "a remembered clip that is not a random candidate cannot be kept, got " + chosen);
    }

    // ---------------------------------------------------------------- helpers

    private static String pick(List<WeaponDefinition.AnimationSelection> entries, int ammoCount) {
        return IdleAnimationSelector.select(entries, ammoCount).animation().orElse(null);
    }

    private static WeaponDefinition.AnimationSelection selection(String name, String when) {
        return new WeaponDefinition.AnimationSelection(name, 0.36, when);
    }
}
