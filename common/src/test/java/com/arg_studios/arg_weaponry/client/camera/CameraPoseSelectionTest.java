package com.arg_studios.arg_weaponry.client.camera;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

/**
 * The camera reads the Attachments Menu pose only while the menu owns the weapon, and never because of any other screen.
 *
 * <p>This is the pure part of the camera pose selection: the camera hook samples the menu pose while the menu is open or
 * while its closing hand-off is still running with no screen open, but pause, inventory, chat and every other screen keep
 * the ordinary gameplay pose.</p>
 */
class CameraPoseSelectionTest {

    private static final WeaponPose SCREEN = new WeaponPose("anim.screen", 0.0, Map.of(), List.of());
    private static final WeaponPose GAMEPLAY = new WeaponPose("anim.gameplay", 0.0, Map.of(), List.of());

    @Test
    void theAttachmentsScreenMayDriveTheCamera() {
        assertTrue(CameraPoseSelection.screenMayDriveCamera(true, false, false),
                "the current attachment screen may drive the camera even before its timeline reports active");
        assertTrue(CameraPoseSelection.screenMayDriveCamera(true, true, false),
                "and while its timeline is active");
    }

    @Test
    void theClosingHandOffMayDriveTheCameraWithNoScreenOpen() {
        assertTrue(CameraPoseSelection.screenMayDriveCamera(false, true, false),
                "the closing hand-off continues to drive the camera after the screen is removed");
    }

    @Test
    void otherScreensNeverDriveTheCamera() {
        assertFalse(CameraPoseSelection.screenMayDriveCamera(false, true, true),
                "pause, inventory, chat and every other screen must leave the camera untouched");
        assertFalse(CameraPoseSelection.screenMayDriveCamera(false, false, true),
                "even when no attachment timeline is running");
        assertFalse(CameraPoseSelection.screenMayDriveCamera(false, false, false),
                "and an idle attachment timeline never drives the camera");
    }

    @Test
    void theMenuPoseWinsOnlyWhenAllowedAndPresent() {
        assertSame(SCREEN, CameraPoseSelection.choose(true, SCREEN, GAMEPLAY),
                "an allowed menu pose replaces the gameplay pose");
        assertSame(GAMEPLAY, CameraPoseSelection.choose(true, null, GAMEPLAY),
                "a missing menu pose falls back to the gameplay pose");
        assertSame(GAMEPLAY, CameraPoseSelection.choose(false, SCREEN, GAMEPLAY),
                "a disallowed menu pose is ignored");
        assertNull(CameraPoseSelection.choose(false, null, null),
                "no pose at all stays no pose");
    }
}
