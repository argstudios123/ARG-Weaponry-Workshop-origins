package com.arg_studios.arg_weaponry.client;

import com.arg_studios.arg_weaponry.client.audio.WeaponHeldLifecycle;
import com.arg_studios.arg_weaponry.client.camera.FirstPersonCamera;
import com.arg_studios.arg_weaponry.client.diagnostics.TransformDiagnostics;
import com.arg_studios.arg_weaponry.client.input.WeaponFireInput;
import com.arg_studios.arg_weaponry.client.input.WeaponFireModeInput;
import com.arg_studios.arg_weaponry.client.input.WeaponInspectInput;
import com.arg_studios.arg_weaponry.client.input.WeaponReloadInput;
import com.arg_studios.arg_weaponry.client.recoil.preview.RecoilPreview;
import com.arg_studios.arg_weaponry.client.render.DevelopmentAnimationPlayback;
import com.arg_studios.arg_weaponry.client.render.DevelopmentAnimationPose;
import com.arg_studios.arg_weaponry.weapon.equip.DrawHolsterManager;


public final class ClientWorldCleanup {

    private ClientWorldCleanup() {
    }

    /** Drops every world-scoped client object; safe to call when no world is loaded. */
    public static void onWorldUnload() {
        // Input and action trackers first: nothing may keep a reference to the old hand or weapon while the rest is reset.
        WeaponFireInput.reset();
        WeaponReloadInput.reset();
        WeaponFireModeInput.reset();
        WeaponInspectInput.reset();
        WeaponHeldLifecycle.reset();
        DrawHolsterManager.clearClient();

        // Playback owners, visual weapons, handoff sessions, sway/locomotion, aim transition, recoil and sound handles.
        WeaponClientTick.reset();

        FirstPersonCamera.reset();
        TransformDiagnostics.resetRateLimits();
        RecoilPreview.instance().resetForWorldChange();
        com.arg_studios.arg_weaponry.client.render.DevelopmentAnimationPlayback.reset();
        com.arg_studios.arg_weaponry.client.render.DevelopmentAnimationPose.reset();
        // The optical parallax state belongs to the old world's optics; a new world must start from a centred reticle.
        com.arg_studios.arg_weaponry.attachment.client.scope.ScopeParallaxController.instance().reset();

        // Impact particles and the per-tick spawn budget belong to the old world.
        com.arg_studios.arg_weaponry.client.effects.EnvironmentalEffectClient.reset();
    }
}
