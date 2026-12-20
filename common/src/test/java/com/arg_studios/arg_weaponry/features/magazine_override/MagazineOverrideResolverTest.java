package com.arg_studios.arg_weaponry.features.magazine_override;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.client.animation.IdleAnimationSelector;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.AmmoCapacity;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.arg_studios.arg_weaponry.weapon.WeaponType;
import com.arg_studios.arg_weaponry.weapon.equip.EquipAnimationResolver;
import com.arg_studios.arg_weaponry.weapon.inspect.InspectionSelection;
import com.arg_studios.arg_weaponry.weapon.reload.ReloadRules;
import com.arg_studios.arg_weaponry.weapon.reload.ReloadSequenceSelector;
import com.arg_studios.arg_weaponry.weapon.reload.ReloadTimeline;
import com.google.gson.JsonObject;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

/**
 * The effective view of one gun and one fitted magazine.
 *
 * <p>Every assertion is about the numbers the game actually uses: the capacity the rules validate against, the one bone
 * the renderer draws, and the lists the selectors read. The gun is hand-built (the definition is a plain record), and the
 * feature is built in code or parsed from a document, so the matching, the priority and every fallback are covered without
 * a running game.</p>
 */
class MagazineOverrideResolverTest {

    private static final String EXTENDED = "arg_pack:extended_mag_1";
    private static final String DRUM = "arg_pack:drum_mag";

    @Test
    void aGunWithoutTheFeatureKeepsItsOwnConfiguration() {
        WeaponDefinition definition = definition(null);

        MagazineOverrideResolver.Effective effective = MagazineOverrideResolver.resolve(definition);

        assertEquals(20, effective.ammoCapacity().rounds());
        assertNull(effective.visibleBone(), "no feature means no bone decision at all");
        assertFalse(effective.declaresMagazines());
        assertTrue(effective.hiddenBones().isEmpty(), "nothing may be hidden on a gun without the feature");
        assertFalse(effective.hasActiveOverride());
        assertEquals(definition.idleAnimations(), effective.idleAnimations());
        assertEquals(definition.reloadSequences(), effective.reloadSequences());
    }

    @Test
    void noMatchingOverrideShowsTheDefaultMagazineAndKeepsTheGunDefaults() {
        WeaponDefinition definition = definition(null);
        MagazineOverrideFeature feature = feature(List.of("default_magazine", "mag_extended_1", "mag_extended_2"),
                List.of(entry(EXTENDED, Set.of(), 25, "mag_extended_1")));

        MagazineOverrideResolver.Effective effective = MagazineOverrideResolver.resolve(feature, definition,
                Set.of("arg_pack:other_mag"), Set.of());

        assertEquals(20, effective.ammoCapacity().rounds(), "no match keeps the gun's own capacity");
        assertEquals("default_magazine", effective.visibleBone(), "the obvious default bone wins");
        assertEquals(List.of("mag_extended_1", "mag_extended_2"), effective.hiddenBones());
        assertEquals(definition.idleAnimations(), effective.idleAnimations());
        assertEquals(definition.reloadSequences(), effective.reloadSequences());
        assertFalse(effective.hasActiveOverride());
    }

    @Test
    void anAttachmentOverrideReplacesCapacityBoneAndReloadSequence() {
        WeaponDefinition definition = definition(null);
        MagazineOverrideEntry override = new MagazineOverrideEntry(EXTENDED, Set.of(), 25, "mag_extended_1",
                List.of(new WeaponDefinition.ReloadStep("reloading", "anim.model.reload_extended", 3.2,
                        "reload_count > 0", null)),
                null, null, null, null, null);
        MagazineOverrideFeature feature = feature(
                List.of("default_magazine", "mag_extended_1", "mag_extended_2"), List.of(override));

        MagazineOverrideResolver.Effective effective = MagazineOverrideResolver.resolve(feature, definition,
                Set.of(EXTENDED), Set.of());

        assertTrue(effective.hasActiveOverride());
        assertSame(override, effective.activeOverride());
        assertEquals(25, effective.ammoCapacity().rounds());
        assertEquals("mag_extended_1", effective.visibleBone());
        assertEquals(List.of("default_magazine", "mag_extended_2"), effective.hiddenBones(),
                "every other declared magazine is hidden");
        assertEquals(1, effective.reloadSequences().size());
        assertEquals("anim.model.reload_extended", effective.reloadSequences().get(0).animation());
        assertEquals(definition.drawAnimations(), effective.drawAnimations(),
                "a list the override does not declare falls back to the gun's own");
        assertEquals(definition.fireAnimations(), effective.fireAnimations());
    }


    @Test
    void aTagGroupSelectorMatchesAnyFittedAttachmentDeclaringIt() {
        WeaponDefinition definition = definition(null);
        MagazineOverrideEntry override = new MagazineOverrideEntry(null, Set.of("rifle_mags", "arg_magazines_default"),
                30, "mag_extended_1", null, null, null, null, null, null);
        MagazineOverrideFeature feature = feature(List.of("default_magazine", "mag_extended_1"), List.of(override));

        MagazineOverrideResolver.Effective byGroup = MagazineOverrideResolver.resolve(feature, definition,
                Set.of(DRUM), Set.of("rifle_mags"));
        assertEquals(30, byGroup.ammoCapacity().rounds(), "a fitted attachment declaring the group matches");

        MagazineOverrideResolver.Effective byOtherGroup = MagazineOverrideResolver.resolve(feature, definition,
                Set.of(DRUM), Set.of("arg_magazines_default"));
        assertEquals(30, byOtherGroup.ammoCapacity().rounds(), "any of the declared groups matches");

        MagazineOverrideResolver.Effective noMatch = MagazineOverrideResolver.resolve(feature, definition,
                Set.of(DRUM), Set.of("pistol_mags"));
        assertEquals(20, noMatch.ammoCapacity().rounds(), "an unrelated group matches nothing");
        assertFalse(noMatch.hasActiveOverride());
    }

    @Test
    void theFirstMatchingEntryWinsWhateverItsSelectorKind() {
        WeaponDefinition definition = definition(null);
        MagazineOverrideEntry broadGroup = new MagazineOverrideEntry(null, Set.of("rifle_mags"), 60, "mag_extended_2",
                null, null, null, null, null, null);
        MagazineOverrideEntry exactId = new MagazineOverrideEntry(EXTENDED, Set.of(), 25, "mag_extended_1",
                null, null, null, null, null, null);
        // Declaration order is the priority rule: the group entry is first, so it wins even though the second entry
        // names the fitted attachment exactly.
        MagazineOverrideFeature feature = feature(List.of("default_magazine", "mag_extended_1", "mag_extended_2"),
                List.of(broadGroup, exactId));

        MagazineOverrideResolver.Effective effective = MagazineOverrideResolver.resolve(feature, definition,
                Set.of(EXTENDED), Set.of("rifle_mags"));

        assertSame(broadGroup, effective.activeOverride());
        assertEquals(60, effective.ammoCapacity().rounds());
        assertEquals("mag_extended_2", effective.visibleBone());
    }

    @Test
    void aDeclaredEmptyListReplacesTheGunListAndAnAbsentOneFallsBack() {
        WeaponDefinition definition = definition(null);
        MagazineOverrideEntry override = new MagazineOverrideEntry(EXTENDED, Set.of(), null, null, null,
                List.of(), null, null, List.of(), null);
        MagazineOverrideFeature feature = feature(List.of("default_magazine", "mag_extended_1"), List.of(override));

        MagazineOverrideResolver.Effective effective = MagazineOverrideResolver.resolve(feature, definition,
                Set.of(EXTENDED), Set.of());

        assertTrue(effective.drawAnimations().isEmpty(), "a declared empty draw list removes the draw clip");
        assertTrue(effective.idleAnimations().isEmpty(), "a declared empty idle list removes the idle clip");
        assertEquals(definition.holsterAnimations(), effective.holsterAnimations(), "an absent list falls back");
        assertEquals(20, effective.ammoCapacity().rounds(), "an absent capacity keeps the gun's own");
        assertEquals("default_magazine", effective.visibleBone(),
                "an override without show_bone keeps the default magazine visible");
    }

    @Test
    void theFeatureIsReadFromTheDefinitionSource() throws Exception {
        JsonObject source = JsoncReader.parse("""
                {
                  "advanced_features": [
                    { "feature_type": "magazine_override",
                      "magazine_bones": ["default_magazine", "mag_extended_1"],
                      "magazine_overrides": [
                        { "attachment_id": "arg_pack:extended_mag_1", "ammo_capacity": 25,
                          "show_bone": "mag_extended_1" }
                      ] }
                  ]
                }
                """).getAsJsonObject();
        WeaponDefinition definition = definition(source);

        MagazineOverrideFeature first = MagazineOverrideResolver.featureOf(definition);
        assertNotNull(first, "the runtime reader finds the feature in the retained document");
        assertSame(first, MagazineOverrideResolver.featureOf(definition),
                "the document is parsed once and remembered");

        MagazineOverrideResolver.Effective effective = MagazineOverrideResolver.resolve(definition, Set.of(EXTENDED),
                Set.of());
        assertEquals(25, effective.ammoCapacity().rounds());
        assertEquals("mag_extended_1", effective.visibleBone());
    }

    @Test
    void aReloadFillsUpToTheEffectiveCapacity() {
        WeaponDefinition definition = definition(null);
        MagazineOverrideFeature feature = feature(List.of("default_magazine", "mag_extended_1"),
                List.of(entry(EXTENDED, Set.of(), 25, "mag_extended_1")));

        MagazineOverrideResolver.Effective withExtended = MagazineOverrideResolver.resolve(feature, definition,
                Set.of(EXTENDED), Set.of());
        assertEquals(25, withExtended.ammoCapacity().rounds());
        assertEquals(5, ReloadRules.room(25, 20), "a gun loaded to 20 can take five more with the extended magazine");
        assertEquals(5, ReloadRules.transfer(25, 20, 30));
        assertEquals(25, ReloadRules.transfer(25, 0, 30), "an empty extended magazine fills to 25");

        MagazineOverrideResolver.Effective without = MagazineOverrideResolver.resolve(feature, definition,
                Set.of(), Set.of());
        assertEquals(20, without.ammoCapacity().rounds(), "without the attachment the gun's own 20 rounds apply");
        assertEquals(0, ReloadRules.room(20, 20), "the standard magazine is already full");
        assertEquals(20, ReloadRules.transfer(20, 0, 30), "an empty standard magazine fills to 20, not 25");
    }

    @Test
    void removingTheExtendedMagazineClampsTheLoadedRounds() {
        WeaponDefinition definition = definition(null);
        MagazineOverrideFeature feature = feature(List.of("default_magazine", "mag_extended_1"),
                List.of(entry(EXTENDED, Set.of(), 25, "mag_extended_1")));

        MagazineOverrideResolver.Effective fitted = MagazineOverrideResolver.resolve(feature, definition,
                Set.of(EXTENDED), Set.of());
        MagazineOverrideResolver.Effective removed = MagazineOverrideResolver.resolve(feature, definition,
                Set.of(), Set.of());
        assertEquals(25, fitted.ammoCapacity().rounds());
        assertEquals(20, removed.ammoCapacity().rounds());

        MagazineAmmoClamp.Clamp clamp = MagazineAmmoClamp.clamp(25, removed.ammoCapacity().rounds());
        assertEquals(20, clamp.kept());
        assertEquals(5, clamp.returned(), "the five rounds that no longer fit are handed back");
        assertEquals(0, MagazineAmmoClamp.clamp(20, removed.ammoCapacity().rounds()).returned(),
                "a magazine that is already inside the new capacity overflows nothing");
    }

    @Test
    void theExtendedMagazineFlagGatesTheReloadSteps() {
        WeaponDefinition.ReloadStep extended = step("anim.model.reload_extended", "reload_count > 0", Boolean.TRUE);
        WeaponDefinition.ReloadStep standard = step("anim.model.reload_std", "reload_count > 0", Boolean.FALSE);
        WeaponDefinition.ReloadStep always = step("anim.model.reload_always", "reload_count == 0", null);
        // The gun's own list carries the steps authored for its default magazine; the override's list the extended ones.
        WeaponDefinition definition = definition(null)
                .withAnimations(List.of(standard, always), null, null, null, null, null);
        MagazineOverrideEntry override = new MagazineOverrideEntry(EXTENDED, Set.of(), 25, "mag_extended_1",
                List.of(extended, always), null, null, null, null, null);
        MagazineOverrideFeature feature = feature(List.of("default_magazine", "mag_extended_1"), List.of(override));

        List<WeaponDefinition.ReloadStep> withMagazine = MagazineOverrideResolver
                .resolve(feature, definition, Set.of(EXTENDED), Set.of()).reloadSequences();
        assertEquals(List.of(extended, always), withMagazine,
                "a true step is eligible only with the override magazine; an unflagged step is always eligible");
        assertEquals("anim.model.reload_extended", ReloadSequenceSelector.animationName(
                ReloadSequenceSelector.select(withMagazine, 10)), "'when' decides among the eligible steps");
        assertEquals("anim.model.reload_always", ReloadSequenceSelector.animationName(
                ReloadSequenceSelector.select(withMagazine, 0)));

        List<WeaponDefinition.ReloadStep> withoutMagazine = MagazineOverrideResolver
                .resolve(feature, definition, Set.of(), Set.of()).reloadSequences();
        assertEquals(List.of(standard, always), withoutMagazine,
                "the gun's own list applies, and a false step is eligible only without the override magazine");
        assertEquals("anim.model.reload_std", ReloadSequenceSelector.animationName(
                ReloadSequenceSelector.select(withoutMagazine, 10)), "'when' still decides which step plays");
    }

    @Test
    void aGunWithoutTheFeatureIgnoresTheMagazineFlag() {
        WeaponDefinition.ReloadStep flagged = step("anim.model.reload_extended", null, Boolean.TRUE);
        WeaponDefinition definition = definition(null)
                .withAnimations(List.of(flagged), null, null, null, null, null);

        List<WeaponDefinition.ReloadStep> steps = MagazineOverrideResolver.resolve(definition, Set.of(), Set.of())
                .reloadSequences();

        assertEquals(List.of(flagged), steps, "the gate belongs to the feature, not to the key");
    }

    @Test
    void theConfiguredDefinitionCarriesTheEffectiveAnimationLists() {
        WeaponDefinition definition = definition(null);
        MagazineOverrideEntry override = new MagazineOverrideEntry(EXTENDED, Set.of(), 25, "mag_extended_1", null,
                List.of(new WeaponDefinition.DrawSelection("anim.model.draw_ext", 1.1, "ammoCount > 0", false, false)),
                List.of(new WeaponDefinition.AnimationSelection("anim.model.inspect_ext", 12.0, "ammoCount > 0")),
                List.of(new WeaponDefinition.AnimationSelection("anim.model.holster_ext", 0.9, "ammoCount > 0")),
                List.of(new WeaponDefinition.AnimationSelection("anim.model.idle_ext", 2.2, "ammoCount > 0")),
                List.of(new WeaponDefinition.AnimationSelection("anim.model.fire_ext", 0.5, "ammoCount >= 0")));
        MagazineOverrideFeature feature = feature(List.of("default_magazine", "mag_extended_1"), List.of(override));

        WeaponDefinition configured = MagazineOverrideResolver.resolve(feature, definition, Set.of(EXTENDED), Set.of())
                .configured(definition);

        assertEquals(20, configured.ammoCapacity().rounds(), "the copy only changes animations, never the definition");
        assertEquals("anim.model.idle_ext",
                IdleAnimationSelector.select(configured.idleAnimations(), 10).animation().orElse(null));
        assertEquals("anim.model.fire_ext",
                IdleAnimationSelector.select(configured.fireAnimations(), 0).animation().orElse(null));
        assertEquals("anim.model.inspect_ext", InspectionSelection.select(configured, 10).orElseNull().name());
        assertEquals("anim.model.draw_ext", EquipAnimationResolver.drawCandidates(configured, 10, false).get(0).clip());
        assertEquals("anim.model.holster_ext", configured.holsterAnimations().get(0).name());
        assertEquals(definition.reloadSequences(), configured.reloadSequences(),
                "an absent reload list keeps the gun's own");
        assertSame(definition, MagazineOverrideResolver.resolve(definition).configured(definition),
                "nothing to replace means no copy");
    }

    @Test
    void theServerPlanUsesTheOverrideClipAndItsAuthoredDuration() {
        WeaponDefinition definition = definition(null);
        WeaponDefinition.ReloadStep extended = new WeaponDefinition.ReloadStep("reloading",
                "anim.model.reload_extended", 3.2, "reload_count > 0", null, null, null, Boolean.TRUE);
        MagazineOverrideEntry override = new MagazineOverrideEntry(EXTENDED, Set.of(), 25, "mag_extended_1",
                List.of(extended), null, null, null, null, null);
        MagazineOverrideFeature feature = feature(List.of("default_magazine", "mag_extended_1"), List.of(override));

        MagazineOverrideResolver.Effective effective = MagazineOverrideResolver.resolve(feature, definition,
                Set.of(EXTENDED), Set.of());
        ReloadTimeline timeline = ReloadTimeline.plan(effective.reloadSequences(), 10, 25, 30, 1);

        assertEquals(ReloadRules.ticksFor(3.2), timeline.totalTicks(),
                "the server runs exactly the clip's authored duration, which is what it tells the client to play");
        assertEquals("anim.model.reload_extended", timeline.animatedClips().get(0).animation());
        assertEquals(ReloadRules.ticksFor(3.2), timeline.animatedClips().get(0).durationTicks());
    }

    @Test
    void anOverrideThatDeclaresNoReloadClipStillReloads() {
        WeaponDefinition definition = definition(null);
        MagazineOverrideEntry override = new MagazineOverrideEntry(EXTENDED, Set.of(), 25, "mag_extended_1", List.of(),
                null, null, null, null, null);
        MagazineOverrideFeature feature = feature(List.of("default_magazine", "mag_extended_1"), List.of(override));

        MagazineOverrideResolver.Effective effective = MagazineOverrideResolver.resolve(feature, definition,
                Set.of(EXTENDED), Set.of());
        assertTrue(effective.reloadSequences().isEmpty(), "a declared empty sequence replaces the gun's own");

        ReloadTimeline timeline = ReloadTimeline.plan(effective.reloadSequences(), 10, 25, 30, 1);
        assertEquals(ReloadRules.ticksFor(ReloadRules.DEFAULT_RELOAD_SECONDS), timeline.totalTicks(),
                "with no clip the reload still takes the documented default");
        assertTrue(timeline.insertsAnything(), "and still inserts its rounds, so nothing gets stuck");
    }

    /** @return a reload step of the {@code reloading} stage */
    private static WeaponDefinition.ReloadStep step(String animation, String when, Boolean usingAttachment) {
        return new WeaponDefinition.ReloadStep("reloading", animation, 3.0, when, null, null, null,
                usingAttachment);
    }

    private static MagazineOverrideFeature feature(List<String> bones, List<MagazineOverrideEntry> overrides) {
        return new MagazineOverrideFeature(bones, overrides, new JsonObject());
    }

    /** @return an override that only selects and shows a magazine */
    private static MagazineOverrideEntry entry(String attachment, Set<String> groups, Integer capacity, String bone) {
        return new MagazineOverrideEntry(attachment, groups, capacity, bone, null, null, null, null, null, null);
    }

    /**
     * A hand-built gun with a finite magazine, one clip per selection list and one reload step, so every fallback has
     * something distinct to fall back to.
     */
    static WeaponDefinition definition(JsonObject source) {
        return new WeaponDefinition(
                new ResourceId("arg_pack", "weapons/dmrs/m100_dmr"),
                new ResourceId("arg_pack", "m100_dmr"),
                "arg_pack:m100_dmr",
                "m100_dmr",
                WeaponType.GUN,
                new ResourceId("arg_pack", "weapons/dmrs/m100_dmr/m100_dmr"),
                List.of("dmr_ammo"),
                25.0,
                AmmoCapacity.of(20),
                List.of(),
                3,
                false,
                WeaponDefinition.DEFAULT_TIME_BETWEEN_BURSTS,
                300,
                null,
                null,
                null,
                null,
                List.of(),
                List.of(),
                null,
                Map.of(),
                Map.of(),
                null,
                null,
                List.of(new WeaponDefinition.AnimationSelection("anim.model.idle", 2.0, "ammoCount > 0")),
                List.of(new WeaponDefinition.AnimationSelection("anim.model.holster", 0.84, "ammoCount > 0")),
                List.of(new WeaponDefinition.DrawSelection("anim.model.draw", 0.97, "ammoCount > 0", false, false)),
                List.of(new WeaponDefinition.AnimationSelection("anim.model.inspect", 11.46, "ammoCount > 0")),
                List.of(new WeaponDefinition.ReloadStep("reloading", "anim.model.reload", 2.9,
                        "reload_count > 0", null)),
                List.of(new WeaponDefinition.AnimationSelection("anim.model.fire", 0.48, "ammoCount > 0")),
                null,
                null,
                source);
    }



}
