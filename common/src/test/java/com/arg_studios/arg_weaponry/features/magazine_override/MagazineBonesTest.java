package com.arg_studios.arg_weaponry.features.magazine_override;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.features.model_part_visibility.HiddenBones;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import com.google.gson.JsonObject;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The magazine bone swap, compiled against a real model hierarchy.
 *
 * <p>The model mirrors the shipped DMR: a {@code magazine_with_ammo} group that holds the {@code ammo} cube next to a
 * {@code magazines} bone whose children are the magazine variants. That shape is what keeps the test honest about the one
 * dangerous mistake - listing a group as if it were a magazine, which would hide the ammunition with it.</p>
 */
class MagazineBonesTest {

    private static final String ITEM_KEY = "weapon|arg_pack:m100_dmr";
    private static final String DEFAULT_MAG = "default_magazine";
    private static final String EXTENDED_MAG = "mag_extended_1";
    private static final String EXTENDED = "arg_pack:extended_mag_1";

    @BeforeEach
    void forgetCompiledResolvers() {
        MagazineBones.invalidate();
    }

    @Test
    void theDefaultMagazineIsShownAndTheOtherVariantsAreHidden() {
        MagazineBones bones = compile(feature(List.of(DEFAULT_MAG, EXTENDED_MAG)));

        assertEquals(DEFAULT_MAG, bones.visibleBone(Set.of(), Set.of()));
        assertEquals(Set.of(EXTENDED_MAG), bones.resolve(Set.of(), Set.of()).bones());
        assertTrue(bones.resolve(Set.of(), Set.of()).contains(EXTENDED_MAG));
    }

    @Test
    void aMatchingOverrideShowsItsOwnBoneAndHidesTheOthers() {
        MagazineBones bones = compile(feature(List.of(DEFAULT_MAG, EXTENDED_MAG),
                entry(EXTENDED, EXTENDED_MAG)));

        assertEquals(EXTENDED_MAG, bones.visibleBone(Set.of(EXTENDED), Set.of()));
        assertEquals(Set.of(DEFAULT_MAG), bones.resolve(Set.of(EXTENDED), Set.of()).bones());
    }

    @Test
    void aGroupListedAsAMagazineBoneIsNeverHiddenSoTheAmmoStaysVisible() {
        MagazineBones bones = compile(feature(List.of("magazine_with_ammo", DEFAULT_MAG, EXTENDED_MAG)));

        HiddenBones hidden = bones.resolve(Set.of(), Set.of());
        assertEquals(Set.of(EXTENDED_MAG), hidden.bones(), "the group that contains the ammunition is a group, not a"
                + " magazine, and must never be hidden");
        assertFalse(hidden.contains("ammo"), "the ammunition beside the magazines stays visible");
        assertFalse(hidden.contains("magazines"));
    }

    @Test
    void aBoneTheModelDoesNotContainIsIgnored() {
        MagazineBones bones = compile(feature(List.of(DEFAULT_MAG, EXTENDED_MAG, "extended_mag")));

        assertEquals(Set.of(EXTENDED_MAG), bones.resolve(Set.of(), Set.of()).bones(),
                "a misspelt bone cannot be hidden and cannot hide anything");
    }

    @Test
    void aShowBoneTheModelLacksFallsBackToTheDefaultMagazine() {
        MagazineBones bones = compile(feature(List.of(DEFAULT_MAG, EXTENDED_MAG),
                entry(EXTENDED, "mag_not_in_the_model")));

        assertEquals(DEFAULT_MAG, bones.visibleBone(Set.of(EXTENDED), Set.of()));
        assertEquals(Set.of(EXTENDED_MAG), bones.resolve(Set.of(EXTENDED), Set.of()).bones());
    }

    @Test
    void aSingleUsableMagazineHidesNothing() {
        MagazineBones bones = compile(feature(List.of(DEFAULT_MAG)));

        assertTrue(bones.isEmpty());
        assertNull(bones.visibleBone(Set.of(), Set.of()));
        assertSame(HiddenBones.NONE, bones.resolve(Set.of(), Set.of()));
    }

    @Test
    void aGunWithoutTheFeatureHidesNothing() {
        MagazineBones bones = MagazineBones.of(ITEM_KEY, model(), () -> null);

        assertSame(MagazineBones.NONE, bones);
        assertSame(HiddenBones.NONE, bones.resolve(Set.of(EXTENDED), Set.of()));
    }

    @Test
    void theAnswerForOneConfigurationIsResolvedOnceAndReused() {
        MagazineBones bones = compile(feature(List.of(DEFAULT_MAG, EXTENDED_MAG),
                entry(EXTENDED, EXTENDED_MAG)));

        HiddenBones first = bones.resolve(Set.of(EXTENDED), Set.of());
        HiddenBones second = bones.resolve(Set.of(EXTENDED), Set.of());
        assertSame(first, second, "a frame that redraws the same magazine must reuse the resolved answer");
        assertEquals(1, bones.resolvedCount());

        bones.resolve(Set.of(), Set.of());
        assertEquals(2, bones.resolvedCount(), "a different magazine is one more cached answer");
    }

    @Test
    void hidingWinsOverShowingWhenBothFeaturesSpeakAboutOneBone() {
        HiddenBones visibility = new HiddenBones(Set.of(DEFAULT_MAG));
        HiddenBones magazine = new HiddenBones(Set.of(EXTENDED_MAG));

        HiddenBones combined = HiddenBones.combine(visibility, magazine);

        assertTrue(combined.contains(DEFAULT_MAG), "a model_part_visibility hiding stays in force");
        assertTrue(combined.contains(EXTENDED_MAG));
        assertSame(magazine, HiddenBones.combine(HiddenBones.NONE, magazine), "an empty answer costs nothing");
    }

    /** @return the compiled resolver of the test gun and its model */
    private static MagazineBones compile(MagazineOverrideFeature feature) {
        MagazineBones bones = MagazineBones.of(ITEM_KEY, model(), () -> feature);
        assertNotNull(bones);
        return bones;
    }

    /** @return a feature with one throwaway source object */
    private static MagazineOverrideFeature feature(List<String> bones, MagazineOverrideEntry... overrides) {
        return new MagazineOverrideFeature(bones, List.of(overrides), new JsonObject());
    }

    /** @return an override that shows one bone for one attachment */
    private static MagazineOverrideEntry entry(String attachment, String showBone) {
        return new MagazineOverrideEntry(attachment, Set.of(), null, showBone, null, null, null, null, null, null);
    }

    /**
     * @return a model shaped like the shipped DMR: the {@code magazine_with_ammo} group holds the {@code ammo} cube next
     *         to the {@code magazines} bone whose children are the variants
     */
    private static WeaponModel model() {
        ModelBone ammo = new ModelBone("ammo", "magazine_with_ammo", Vec3.ZERO, Vec3.ZERO, List.of(), List.of());
        ModelBone defaultMag = new ModelBone(DEFAULT_MAG, "magazines", Vec3.ZERO, Vec3.ZERO, List.of(), List.of());
        ModelBone extendedMagazineBone = new ModelBone(EXTENDED_MAG, "magazines", Vec3.ZERO, Vec3.ZERO, List.of(), List.of());
        ModelBone magazines = new ModelBone("magazines", "magazine_with_ammo", Vec3.ZERO, Vec3.ZERO, List.of(),
                List.of(defaultMag, extendedMagazineBone));
        ModelBone withAmmo = new ModelBone("magazine_with_ammo", null, Vec3.ZERO, Vec3.ZERO, List.of(),
                List.of(ammo, magazines));
        return new WeaponModel(new ResourceId("arg_pack", "models/test_magazine"), "geometry.test_magazine", "1.12.0",
                64, 64, List.of(withAmmo, ammo, magazines, defaultMag, extendedMagazineBone), List.of(withAmmo), 0, 0);
    }
}
