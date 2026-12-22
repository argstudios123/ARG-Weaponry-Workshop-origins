package com.arg_studios.arg_weaponry.client.camera;

import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;

/**
 * Decides which pose the camera-bone animation reads for one frame.
 *
 * <p>The first-person pass draws the Attachments Menu's own pose while the menu is open, and keeps drawing its closing
 * hand-off after the screen is gone. The camera must read the <strong>same</strong> pose the weapon is drawn with, or a
 * camera-bone animation in that pose would be ignored while the weapon visibly plays it. This class holds that decision
 * as pure predicates so it is testable without a client, and the camera hook is the only caller.</p>
 *
 * <h2>Other screens are untouched</h2>
 * <p>Only the Attachments Menu may substitute its pose. While the menu is the current screen it always may; after the
 * menu is dismissed its closing hand-off may keep driving the camera while no screen is open; any other screen (pause,
 * inventory, chat, ...) never qualifies, so its camera stays exactly as it was before.</p>
 *
 * <p>No animation name is ever inspected: whichever pose the menu's timeline produces (opening, loop, slot, locomotion,
 * jump, closing or anything authored in the future) drives the camera through the ordinary
 * {@link CameraBoneAnimation} pipeline.</p>
 */
public final class CameraPoseSelection {

    private CameraPoseSelection() {
    }

    /**
     * @param attachmentScreenCurrent    whether the Attachments Menu is the current screen
     * @param attachmentScreenVisualActive whether the menu's pose timeline is active (open, looping or closing)
     * @param otherScreenOpen            whether a screen other than the Attachments Menu is open
     * @return whether the menu pose may drive the camera this frame
     */
    public static boolean screenMayDriveCamera(boolean attachmentScreenCurrent,
                                               boolean attachmentScreenVisualActive,
                                               boolean otherScreenOpen) {
        if (attachmentScreenCurrent) {
            return true;
        }
        return attachmentScreenVisualActive && !otherScreenOpen;
    }

    /**
     * @param screenMayDrive whether the menu pose may drive the camera this frame
     * @param screenPose     the pose the menu produced, may be {@code null}
     * @param gameplayPose   the ordinary gameplay pose, may be {@code null}
     * @return the pose the camera reads; the menu pose wins only when allowed and present
     */
    public static WeaponPose choose(boolean screenMayDrive, WeaponPose screenPose, WeaponPose gameplayPose) {
        return screenMayDrive && screenPose != null ? screenPose : gameplayPose;
    }
}
