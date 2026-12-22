package com.arg_studios.arg_weaponry.weapon.equip;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

/**
 * The {@code random} keyword on the {@code draw_anims} and {@code holster_anims} lists.
 *
 * <p>The priority rule is the one every animation list shares: an entry without the keyword keeps its place (the first
 * matching one in the first-draw pass, then the first matching ordinary entry), and the random entries are only
 * consulted when none of those matches - then one of the eligible ones is picked, once per selection call, i.e. once
 * per draw or holster.</p>
 */
class EquipAnimationResolverRandomTest {

    private static final int PICKS = 400;

    @Test
    void randomDrawEntriesAreChosenWhenNoEntryWithoutRandomMatches() {
        List<WeaponDefinition.DrawSelection> draws = List.of(
                draw("anim.model.draw_a", "random"),
                draw("anim.model.draw_b", "ammoCount > 0 && random"),
                draw("anim.model.draw_empty", "ammoCount == 0"));

        Set<String> seen = new HashSet<>();
        for (int i = 0; i < PICKS; i++) {
            String clip = EquipAnimationResolver.selectDraw(draws, 5, false).clip();
            assertTrue(Set.of("anim.model.draw_a", "anim.model.draw_b").contains(clip),
                    "only the eligible random draw clips may be chosen, got " + clip);
            seen.add(clip);
        }
        assertEquals(Set.of("anim.model.draw_a", "anim.model.draw_b"), seen,
                "both random draw clips are picked over many draws");
    }

    @Test
    void anEntryWithoutRandomKeepsItsPriorityEvenWhenItFollowsRandomOnes() {
        List<WeaponDefinition.DrawSelection> draws = List.of(
                draw("anim.model.draw_a", "random"),
                draw("anim.model.draw_b", "random"),
                draw("anim.model.draw_loaded", "ammoCount > 0"));

        for (int i = 0; i < PICKS; i++) {
            assertEquals("anim.model.draw_loaded", EquipAnimationResolver.selectDraw(draws, 5, false).clip(),
                    "a matching entry without 'random' still wins");
        }
    }

    @Test
    void theEmptyMagazineDrawClipStillWinsAtZeroRounds() {
        List<WeaponDefinition.DrawSelection> draws = List.of(
                draw("anim.model.draw_a", "random"),
                draw("anim.model.draw_b", "random"),
                draw("anim.model.draw_empty", "ammoCount == 0"));

        for (int i = 0; i < PICKS; i++) {
            assertEquals("anim.model.draw_empty", EquipAnimationResolver.selectDraw(draws, 0, false).clip(),
                    "random clips must never replace the empty-magazine draw");
        }
    }

    @Test
    void theChosenRandomDrawClipLeadsTheCandidateList() {
        List<WeaponDefinition.DrawSelection> draws = List.of(
                draw("anim.model.draw_a", "random"),
                draw("anim.model.draw_b", "random"),
                draw("anim.model.draw_empty", "ammoCount == 0"));

        List<EquipAnimationResolver.Selection> candidates =
                EquipAnimationResolver.drawCandidates(draws, 5, false);

        assertEquals(3, candidates.size(), "both random clips and the unused empty clip stay available");
        assertTrue(Set.of("anim.model.draw_a", "anim.model.draw_b").contains(candidates.get(0).clip()),
                "the picked clip is the primary selection: " + candidates.get(0).clip());
        assertEquals(Set.of("anim.model.draw_a", "anim.model.draw_b"),
                Set.of(candidates.get(0).clip(), candidates.get(1).clip()),
                "the other random clip stays right behind it as the playback fallback");
    }

    @Test
    void randomHolsterEntriesAreChosenAndTheEmptyOneStillWins() {
        List<WeaponDefinition.AnimationSelection> holsters = List.of(
                selection("anim.model.holster_a", "random"),
                selection("anim.model.holster_b", "ammoCount > 0 && random"),
                selection("anim.model.holster_empty", "ammoCount == 0"));

        Set<String> seen = new HashSet<>();
        for (int i = 0; i < PICKS; i++) {
            String clip = EquipAnimationResolver.selectHolster(holsters, 5).clip();
            assertTrue(Set.of("anim.model.holster_a", "anim.model.holster_b").contains(clip),
                    "only the eligible random holster clips may be chosen, got " + clip);
            seen.add(clip);
        }
        assertEquals(Set.of("anim.model.holster_a", "anim.model.holster_b"), seen);
        for (int i = 0; i < PICKS; i++) {
            assertEquals("anim.model.holster_empty", EquipAnimationResolver.selectHolster(holsters, 0).clip(),
                    "an empty magazine still holsters with the empty clip");
        }
    }

    // ---------------------------------------------------------------- helpers

    private static WeaponDefinition.DrawSelection draw(String name, String when) {
        return new WeaponDefinition.DrawSelection(name, 0.9, when, false, false);
    }

    private static WeaponDefinition.AnimationSelection selection(String name, String when) {
        return new WeaponDefinition.AnimationSelection(name, 0.9, when);
    }
}
