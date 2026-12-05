package com.arg_studios.arg_weaponry.mixin.client;

import com.arg_studios.arg_weaponry.client.aiming.WeaponAiming;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Applies the aim-down-sights magnification to the world field of view.
 *
 * <h2>Where, and why there</h2>
 * <p>{@code Camera#calculateFov} is the single place vanilla computes the field of view it then hands to
 * {@code setupPerspective}, so replacing its result zooms the world projection and nothing else. The result also feeds
 * vanilla's own culling frustum and near-plane maths, which is why the magnification is applied here rather than by
 * scaling the projection matrix afterwards: culling stays correct at every zoom level.</p>
 *
 * <p>{@code calculateHudFov} is deliberately <em>not</em> touched. It is the field of view the first-person hand and the
 * weapon are drawn with, so leaving it alone means aiming changes how much of the world the player sees through the optic
 * without distorting the weapon they are looking through. That separation is what makes the scope readable at all: the
 * optic keeps its authored size while the world behind its transparent lens is magnified.</p>
 *
 * <p>The magnification is the exact optical relation (see {@link WeaponAiming#fovFor(float, float)}), eased with the
 * weapon's own zoom curve, so a 4x optic narrows the view by a factor of four in the tangent of the half angle rather than
 * by dividing the angle. {@code 1x}, a refused aim, a weapon without aiming and every non-weapon situation return the
 * game's own field of view unchanged.</p>
 *
 * <p>This is the whole scope-magnification implementation: no second camera, no render target, no additional world pass.
 * The lens shows the world the main camera already rendered.</p>
 */
@Mixin(Camera.class)
public abstract class CameraFovMixin {

    /**
     * Replaces the world field of view with the magnified one.
     *
     * @param partialTicks the frame's partial tick, also used to interpolate the transition
     * @param callbackInfo the injection callback
     */
    @Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
    private void argWeaponry$applyAimZoom(float partialTicks, CallbackInfoReturnable<Float> callbackInfo) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.options == null
                || !minecraft.options.getCameraType().isFirstPerson()) {
            return;
        }
        float base = callbackInfo.getReturnValueF();
        float fov = WeaponAiming.fovFor(base, partialTicks);
        if (fov != base) {
            callbackInfo.setReturnValue(fov);
        }
    }
}
