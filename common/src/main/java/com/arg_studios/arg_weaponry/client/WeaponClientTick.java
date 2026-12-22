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
        // Where the weapon's locators are in the world this tick. In first person the render pass supplies the exact
        // matrix it draws with; outside it (third person), the same model and pose are hung at the player's eye and
        // turned by their view, so a particle keyframe's locator keeps following the animation and the aim.
        com.arg_studios.arg_weaponry.client.render.WeaponLocatorPositions.advanceTick();
        captureThirdPersonLocators(minecraft, player, cameraType);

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
        com.arg_studios.arg_weaponry.client.render.WeaponLocatorPositions.clear();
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


    /**
     * Supplies the locator frame outside first person.
     *
     * <p>Third person draws the held weapon as an ordinary item, so the first-person pass has no matrix to hand over.
     * The same model, the same pose the weapon is animating with and the same view placement are used instead, hung at
     * the player's eye and turned by the player's view - which keeps a locator on the weapon where the player is
     * looking, following the animation, instead of dropping back to the player's feet.</p>
     *
     * @param minecraft  the client
     * @param player     the local player
     * @param cameraType the current camera type
     */
    private static void captureThirdPersonLocators(Minecraft minecraft, LocalPlayer player,
                                                   net.minecraft.client.CameraType cameraType) {
        if (cameraType == null || cameraType.isFirstPerson() || minecraft.level == null) {
            return;
        }
        net.minecraft.world.item.ItemStack held = player.getMainHandItem();
        if (!(held.getItem() instanceof com.arg_studios.arg_weaponry.item.WeaponItem weaponItem)) {
            return;
        }
        com.arg_studios.arg_weaponry.weapon.model.WeaponModel model =
                com.arg_studios.arg_weaponry.client.aiming.WeaponAiming.modelFor(weaponItem);
        if (model == null) {
            return;
        }
        com.arg_studios.arg_weaponry.weapon.animation.WeaponPose pose =
                com.arg_studios.arg_weaponry.client.animation.FirstPersonVisualWeapons
                        .poseFor(net.minecraft.world.InteractionHand.MAIN_HAND, 1.0F);
        org.joml.Matrix4f placement = com.arg_studios.arg_weaponry.client.render.ViewPlacement.placement(model,
                com.arg_studios.arg_weaponry.weapon.model.ModelBoneNames.DEFAULT_VIEW);
        net.minecraft.world.phys.Vec3 look = player.getViewVector(1.0F);
        org.joml.Matrix4f cameraToWorld = new org.joml.Matrix4f()
                .lookAlong(new org.joml.Vector3f((float) look.x, (float) look.y, (float) look.z),
                        new org.joml.Vector3f(0.0F, 1.0F, 0.0F))
                .invert();
        org.joml.Matrix4f modelToCamera = new org.joml.Matrix4f(cameraToWorld).mul(placement);
        net.minecraft.world.phys.Vec3 eye = player.getEyePosition();
        com.arg_studios.arg_weaponry.client.render.WeaponLocatorPositions.captureAtPlayer(model, pose,
                modelToCamera, new com.arg_studios.arg_weaponry.weapon.model.Vec3((float) eye.x, (float) eye.y, (float) eye.z));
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
