package com.arg_studios.arg_weaponry.mixin.client;

import com.arg_studios.arg_weaponry.client.aiming.WeaponAiming;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/**
 * Applies the scope's aiming sensitivity multiplier to the mouse look delta.
 *
 * <p>Vanilla computes the sensitivity in {@code MouseHandler.turnPlayer(double)} and hands the result to
 * {@link net.minecraft.client.player.LocalPlayer#turn(double, double)}. Scaling those two arguments is the only place
 * that changes mouse look without touching the player's options or any other input path. The multiplier is composed by
 * {@link WeaponAiming#scopeSensitivityMultiplier(float)} from the same ADS progress the FOV uses.</p>
 *
 * <p>The partial tick is the render partial tick the client is currently drawing with, read from the same
 * {@code DeltaTracker} the render path uses.</p>
 */
@Mixin(MouseHandler.class)
public class MouseLookSensitivityMixin {

    @ModifyArgs(method = "turnPlayer",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
    private void argWeaponry$applyScopeSensitivity(Args args) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.level == null) {
            return;
        }
        // `true` ignores the frozen-game state: the tracker must not query minecraft.level.tickRateManager(), which
        // throws during world loading/teardown when the level is momentarily null.
        float partialTick = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        double multiplier = WeaponAiming.scopeSensitivityMultiplier(partialTick);
        if (multiplier != 1.0D) {
            args.set(0, (Double) args.get(0) * multiplier);
            args.set(1, (Double) args.get(1) * multiplier);
        }
    }
}
