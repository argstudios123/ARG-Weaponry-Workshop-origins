package com.arg_studios.arg_weaponry.client.recoil.preview;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Follow-held and manual weapon selection, including empty/unsupported hands. */
class RecoilPreviewWeaponSelectionTest {

    private static final List<RecoilPreviewWeaponSelection.Entry> WEAPONS = List.of(
            new RecoilPreviewWeaponSelection.Entry("arg_pack:ak74m", "arg_pack:ak74m"),
            new RecoilPreviewWeaponSelection.Entry("arg_pack:m1911", "arg_pack:m1911"),
            new RecoilPreviewWeaponSelection.Entry("arg_pack:m249", "arg_pack:m249"));

    @Test
    void openingFollowsTheHeldWeapon() {
        RecoilPreviewWeaponSelection selection = new RecoilPreviewWeaponSelection(WEAPONS);

        int index = selection.initialIndex("arg_pack:m1911");

        assertEquals(1, index);
        assertEquals("arg_pack:m1911", selection.selectedIdentifier());
        assertTrue(selection.followHeld());
    }

    @Test
    void emptyHandFallsBackToTheFirstRegisteredWeapon() {
        RecoilPreviewWeaponSelection selection = new RecoilPreviewWeaponSelection(WEAPONS);

        assertEquals(0, selection.initialIndex(null));
        assertTrue(selection.followHeld());
    }

    @Test
    void followModeSwitchesWithTheHeldWeapon() {
        RecoilPreviewWeaponSelection selection = new RecoilPreviewWeaponSelection(WEAPONS);
        selection.initialIndex("arg_pack:ak74m");

        RecoilPreviewWeaponSelection.Change change = selection.onHeldChanged("arg_pack:m249");

        assertTrue(change.changed());
        assertEquals(2, change.index());
        assertEquals("arg_pack:m249", selection.selectedIdentifier());
    }

    @Test
    void unsupportedAndEmptyHeldItemsDoNotClobberTheSelection() {
        RecoilPreviewWeaponSelection selection = new RecoilPreviewWeaponSelection(WEAPONS);
        selection.initialIndex("arg_pack:m1911");

        assertFalse(selection.onHeldChanged("minecraft:stick").changed());
        assertFalse(selection.onHeldChanged(null).changed());
        assertEquals(1, selection.selectedIndex());
    }

    @Test
    void manualSelectionTurnsFollowingOff() {
        RecoilPreviewWeaponSelection selection = new RecoilPreviewWeaponSelection(WEAPONS);
        selection.initialIndex("arg_pack:ak74m");

        assertTrue(selection.selectManual(2).changed());
        assertFalse(selection.followHeld());
        assertEquals("arg_pack:m249", selection.selectedIdentifier());

        assertFalse(selection.onHeldChanged("arg_pack:m1911").changed());
        assertEquals("arg_pack:m249", selection.selectedIdentifier());
    }

    @Test
    void switchingBetweenWeaponConfigurationsAlwaysSelectsTheNewEntry() {
        RecoilPreviewWeaponSelection selection = new RecoilPreviewWeaponSelection(WEAPONS);
        selection.initialIndex("arg_pack:ak74m");

        selection.onHeldChanged("arg_pack:m1911");
        assertEquals("arg_pack:m1911", selection.selectedIdentifier());
        selection.setFollow(false, "arg_pack:m1911");
        selection.setFollow(true, "arg_pack:m249");
        assertEquals("arg_pack:m249", selection.selectedIdentifier());

        assertFalse("arg_pack:ak74m".equals(selection.selectedIdentifier()));
        assertFalse("arg_pack:m1911".equals(selection.selectedIdentifier()));
    }

    @Test
    void exportedFileNameComesFromTheCurrentlySelectedIdentifier() {
        RecoilPreviewWeaponSelection selection = new RecoilPreviewWeaponSelection(WEAPONS);
        selection.initialIndex("arg_pack:m1911");

        assertEquals("m1911.json", RecoilPreviewExporter.fileNameFor(selection.selectedIdentifier()));

        selection.onHeldChanged("arg_pack:m249");
        assertEquals("m249.json", RecoilPreviewExporter.fileNameFor(selection.selectedIdentifier()));
    }

    @Test
    void selectingAnInvalidIndexNeverChangesTheSelection() {
        RecoilPreviewWeaponSelection selection = new RecoilPreviewWeaponSelection(WEAPONS);
        selection.initialIndex("arg_pack:ak74m");

        assertFalse(selection.select(99).changed());
        assertFalse(selection.select(-1).changed());
        assertEquals("arg_pack:ak74m", selection.selectedIdentifier());
    }
}
