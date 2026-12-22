package com.arg_studios.arg_weaponry.client;

import com.arg_studios.arg_weaponry.client.aiming.WeaponAiming;
import com.arg_studios.arg_weaponry.client.animation.WeaponViewControllers;
import com.arg_studios.arg_weaponry.client.audio.ActionSoundHandles;
import com.arg_studios.arg_weaponry.client.camera.FirstPersonCamera;
import com.arg_studios.arg_weaponry.client.input.ClientReloadSequence;
import com.arg_studios.arg_weaponry.client.input.WeaponFireKey;
import com.arg_studios.arg_weaponry.client.recoil.WeaponRecoil;
import com.arg_studios.arg_weaponry.client.recoil.preview.RecoilPreview;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;


public final class WeaponClientTick {

    private static long lastTickNanos;

    /** The perspective of the previous tick, so a change can clear state that belongs to the old one. */
    private static net.minecraft.client.CameraType lastCameraType;

    private WeaponClientTick() {
    }


    public static void tick(Minecraft minecraft) {
        // One movement projection per tick: the gameplay controllers and the attachment screen both consume it.
        com.arg_studios.arg_weaponry.client.animation.PlayerLocomotion.beginTick();
        // Effect keyframes: one listener for every animation the mod plays, installed before any clip can reach a cue.
        com.arg_studios.arg_weaponry.client.audio.AnimationKeyframePlayer.install();
        double delta = elapsed();
        LocalPlayer player = minecraft == null ? null : minecraft.player;
        if (player == null) {
            reset();
            return;
        }
        if (!player.isAlive()) {
            // Death ends every action: the clips, the tracked audio, the aim transition and the recoil response.
            ActionSoundHandles.reset();
            WeaponAiming.reset();
            WeaponRecoil.reset();
            FirstPersonCamera.clear();
            return;
        }
        // A perspective change must not leave a stale recoil transform or aim transition behind: entering or leaving first
        // person resets both layers, and the weapon repaints from the ordinary pose.
        net.minecraft.client.CameraType cameraType = minecraft.options.getCameraType();
        if (lastCameraType != null && lastCameraType != cameraType) {
            WeaponRecoil.reset();
        }
        lastCameraType = cameraType;

        // Bullet-hole decals expire, follow block removals and are dropped when the global switch is turned off. The same
        // shared tick runs on both loaders.
        com.arg_studios.arg_weaponry.client.bulletholes.BulletHoleClient.tick(minecraft);
        // Bullet trails lose their streaks on their own lifetime; they belong to the same shared client tick.
        com.arg_studios.arg_weaponry.client.bullettrails.BulletTrails.tick(minecraft);

        WeaponViewControllers.instance().tickHeldWeapons();
        // [Attachment hook] The attachment screen's authored clips advance on the same shared client tick; the reset
        // below is the existing world-unload hook, so nothing outlives the world.
        com.arg_studios.arg_weaponry.attachment.client.AttachmentClient.clientTick(minecraft, delta);
        RecoilPreview.instance().clientTick();
        com.arg_studios.arg_weaponry.client.display.editor.DisplayEditor.instance().tick(minecraft);
        ClientReloadSequence.tick();
        WeaponAiming.clientTick(minecraft, delta);
        WeaponRecoil.clientTick(minecraft, delta);

        WeaponFireKey.handleQueuedPresses();
        WeaponFireKey.handleHeld();
        WeaponFireKey.handleReleased();
        // Development-only: inert unless -Darg_weaponry.grip_verify=true.
        com.arg_studios.arg_weaponry.client.dev.GripVerifyHarness.tick(minecraft);
        // Development-only: inert unless -Darg_weaponry.attachment_capture=<directory>.
        com.arg_studios.arg_weaponry.client.dev.AttachmentUiCaptureHarness.tick(minecraft);
    }


    public static void reset() {
        lastTickNanos = 0L;
        lastCameraType = null;
        WeaponViewControllers.instance().reset();
        WeaponAiming.reset();
        WeaponRecoil.reset();
        ActionSoundHandles.reset();
        FirstPersonCamera.clear();
        com.arg_studios.arg_weaponry.client.bulletholes.BulletHoleClient.reset();
        com.arg_studios.arg_weaponry.client.bullettrails.BulletTrails.reset();
        // [Attachment hook] Nothing client-side may outlive the world: the screen pose, the preview ghost, the request
        // sequence and the attachment render caches.
        com.arg_studios.arg_weaponry.attachment.client.AttachmentClient.reset();
        // The scope scroll debounce belongs to the old world as well; a new world starts with no pending wheel step.
        com.arg_studios.arg_weaponry.attachment.client.input.ScopeScrollInput.reset();
    }


    private static double elapsed() {
        long now = System.nanoTime();
        long previous = lastTickNanos;
        lastTickNanos = now;
        if (previous == 0L) {
            return 0.05;
        }
        double delta = (now - previous) / 1_000_000_000.0;
        return Double.isFinite(delta) && delta > 0.0 ? Math.min(delta, 0.25) : 0.05;
    }

}
