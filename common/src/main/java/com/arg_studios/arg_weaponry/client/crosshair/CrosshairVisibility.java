package com.arg_studios.arg_weaponry.client.crosshair;

/**
 * Where the held weapon's custom crosshair may be drawn.
 *
 * <p>A weapon crosshair is a first-person aiming aid: it marks where the weapon points from the player's own eye. In third
 * person the camera is somewhere else entirely, so a crosshair pinned to the middle of the screen no longer means anything - it
 * just floats over the player's back. ARG's custom crosshair is therefore drawn in the first-person camera only.</p>
 *
 * <p>Pure, so the four cases are asserted headlessly. The rule is deliberately about the <em>camera</em>, not about the
 * player's settings: no option is read or written, and vanilla's own crosshair keeps its own rules untouched.</p>
 */
public final class CrosshairVisibility {

    private CrosshairVisibility() {
    }

    /**
     * @param firstPersonCamera      whether the camera is in a first-person mode
     * @param attachmentScreenOpen   whether the attachment screen replaced the gameplay HUD
     * @return whether ARG's custom crosshair may be drawn this frame
     */
    public static boolean allowsCustomCrosshair(boolean firstPersonCamera, boolean attachmentScreenOpen) {
        return firstPersonCamera && !attachmentScreenOpen;
    }
}
