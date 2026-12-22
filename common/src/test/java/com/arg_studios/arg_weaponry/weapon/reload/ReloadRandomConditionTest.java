package com.arg_studios.arg_weaponry.weapon.reload;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

/**
 * The {@code random} keyword on the reload lists: the legacy single-clip selector and the staged planner.
 *
 * <p>The reload grammar already reads {@code &&} and several variables; the keyword joins them as a marker that never
 * rejects an entry. The priority rule is the reload list's own: a single-clip reload keeps its first match and a staged
 * stage keeps its <em>last</em> match, and the random entries of the list (or of that stage) are only consulted when no
 * entry without the keyword matches.</p>
 */
class ReloadRandomConditionTest {

    private static final int PICKS = 400;

    @Test
    void theRandomKeywordHoldsWithoutChangingTheComparisonItIsJoinedWith() {
        assertEquals(Boolean.TRUE, ReloadConditions.evaluate("random", 0, 0));
        assertEquals(Boolean.TRUE, ReloadConditions.evaluate("random", 5, 3));
        assertEquals(Boolean.TRUE, ReloadConditions.evaluate("ammo_count == -1 && random", 0, 0),
                "the staged empty-magazine spelling still decides eligibility next to the keyword");
        assertEquals(Boolean.FALSE, ReloadConditions.evaluate("ammo_count == -1 && random", 3, 0),
                "the comparison next to the keyword still decides eligibility");
        assertEquals(Boolean.TRUE, ReloadConditions.evaluate("reload_count > 0 && random", 4, 0));
        assertTrue(ReloadConditions.declaresRandom("random"));
        assertTrue(ReloadConditions.declaresRandom("reload_count > 0 && random"));
        assertFalse(ReloadConditions.declaresRandom("reload_count > 0"));
        assertTrue(ReloadConditions.variables("ammo_count == 0 && random").equals(List.of("ammo_count")),
                "the keyword is not a variable");
    }

    @Test
    void theLegacySelectorPicksAmongRandomStepsWhenNoOtherStepMatches() {
        List<WeaponDefinition.ReloadStep> steps = List.of(
                step("anim.model.reload_a", "random"),
                step("anim.model.reload_b", "reload_count > 0 && random"),
                step("anim.model.reload_empty", "reload_count == 0"));

        Set<String> seen = new HashSet<>();
        for (int i = 0; i < PICKS; i++) {
            String animation = ReloadSequenceSelector.animationName(ReloadSequenceSelector.select(steps, 5));
            assertTrue(Set.of("anim.model.reload_a", "anim.model.reload_b").contains(animation),
                    "only the eligible random steps may be chosen, got " + animation);
            seen.add(animation);
        }
        assertEquals(Set.of("anim.model.reload_a", "anim.model.reload_b"), seen,
                "both random steps are picked over many reloads");
        for (int i = 0; i < PICKS; i++) {
            assertEquals("anim.model.reload_empty",
                    ReloadSequenceSelector.animationName(ReloadSequenceSelector.select(steps, 0)),
                    "the empty-magazine step still wins when its condition holds");
        }
    }

    @Test
    void aStepWithoutRandomKeepsItsPriorityEvenWhenItFollowsRandomOnes() {
        List<WeaponDefinition.ReloadStep> steps = List.of(
                step("anim.model.reload_a", "random"),
                step("anim.model.reload_b", "random"),
                step("anim.model.reload_loaded", "reload_count > 0"));

        for (int i = 0; i < PICKS; i++) {
            ReloadSequenceSelector.Selection selection = ReloadSequenceSelector.select(steps, 5);
            assertFalse(selection.usedFallback());
            assertEquals("anim.model.reload_loaded", ReloadSequenceSelector.animationName(selection));
        }
    }

    @Test
    void theStagedPlannerPicksAmongRandomStageEntriesAndKeepsTheEmptyPrepareClip() {
        List<WeaponDefinition.ReloadStep> steps = List.of(
                staged("prepare", "anim.model.prepare_a", "random"),
                staged("prepare", "anim.model.prepare_b", "ammo_count >= 0 && random"),
                staged("prepare", "anim.model.prepare_empty", "ammo_count == -1"),
                staged("initial_load", "anim.model.load_first", "reload_inserted_count == 0"),
                staged("repeat_load", "anim.model.load_loop", "reload_inserted_count > 0"),
                staged("finish", "anim.model.finish", null));

        Set<String> seen = new HashSet<>();
        for (int i = 0; i < PICKS; i++) {
            String opening = ReloadTimeline.plan(steps, 3, 8, 28, 1).stages().getFirst().animation();
            assertTrue(Set.of("anim.model.prepare_a", "anim.model.prepare_b").contains(opening),
                    "only the eligible random prepare entries may be chosen, got " + opening);
            seen.add(opening);
        }
        assertEquals(Set.of("anim.model.prepare_a", "anim.model.prepare_b"), seen,
                "both random prepare entries are picked over many reloads");

        for (int i = 0; i < PICKS; i++) {
            assertEquals("anim.model.prepare_empty",
                    ReloadTimeline.plan(steps, 0, 8, 28, 1).stages().getFirst().animation(),
                    "the empty-magazine opening clip still wins when its condition holds");
        }
    }

    // ---------------------------------------------------------------- helpers

    private static WeaponDefinition.ReloadStep step(String animation, String when) {
        return new WeaponDefinition.ReloadStep("reloading", animation, 3.0, when, null);
    }

    private static WeaponDefinition.ReloadStep staged(String stage, String animation, String when) {
        return new WeaponDefinition.ReloadStep(stage, animation, 0.5, when, null);
    }
}
