package com.arg_studios.arg_weaponry.client.recoil.preview;

import com.arg_studios.arg_weaponry.client.recoil.RecoilProfile;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A weapon switch must rebuild the preview state from the new weapon's own block. */
class RecoilPreviewWeaponSwitchingTest {

    private static final double TICK = 0.05;
    private static final double EPSILON = 1.0E-6;

    private static final Map<String, RecoilProfile.Sustained> CONFIGS = Map.of(
            "arg_pack:ak74m", RecoilProfile.Sustained.of(
                    new WeaponDefinition.SustainedRecoil(0.08, 0.02, 0.0, 0.03, 0.15, 0.6)),
            "arg_pack:m249", RecoilProfile.Sustained.of(
                    new WeaponDefinition.SustainedRecoil(0.30, 0.05, -0.04, 0.4, 0.35, 0.9)));

    @Test
    void switchingWeaponsUsesTheNewBaselineAndLeavesTheOldSessionUntouched() {
        List<RecoilPreviewWeaponSelection.Entry> entries = List.of(
                new RecoilPreviewWeaponSelection.Entry("arg_pack:ak74m", "arg_pack:ak74m"),
                new RecoilPreviewWeaponSelection.Entry("arg_pack:m249", "arg_pack:m249"));
        RecoilPreviewWeaponSelection selection = new RecoilPreviewWeaponSelection(entries);
        selection.initialIndex("arg_pack:ak74m");

        RecoilPreviewSession first = new RecoilPreviewSession(CONFIGS.get(selection.selectedIdentifier()));
        first.set(RecoilPreviewProperty.GLOBAL_STRENGTH, 0.1);
        first.fireSingleShot();
        first.advance(TICK);

        selection.onHeldChanged("arg_pack:m249");
        RecoilPreviewSession second = new RecoilPreviewSession(CONFIGS.get(selection.selectedIdentifier()));

        assertEquals(0.6, CONFIGS.get("arg_pack:ak74m").sustainedRecoilGlobalStrength(), 0.0);
        assertEquals(0.1, first.config().sustainedRecoilGlobalStrength(), EPSILON);
        assertEquals(0.9, second.config().sustainedRecoilGlobalStrength(), EPSILON);
        assertEquals(0.30, second.config().positionZCap(), EPSILON);
        assertEquals(0.0, second.rawBackwardBlocks(), 0.0);
        assertFalse(second.isControllerActive());
        assertTrue(first.rawBackwardBlocks() > 0.0);
    }

    @Test
    void aWeaponWithDifferentCadenceKeepsItsOwnShotInterval() {
        RecoilPreviewSession rifle = new RecoilPreviewSession(CONFIGS.get("arg_pack:ak74m"));
        RecoilPreviewSession machineGun = new RecoilPreviewSession(CONFIGS.get("arg_pack:m249"));
        rifle.setShotIntervalSeconds(0.1);
        machineGun.setShotIntervalSeconds(0.05);

        assertEquals(0.1, rifle.shotIntervalSeconds(), 0.0);
        assertEquals(0.05, machineGun.shotIntervalSeconds(), 0.0);
    }
}
