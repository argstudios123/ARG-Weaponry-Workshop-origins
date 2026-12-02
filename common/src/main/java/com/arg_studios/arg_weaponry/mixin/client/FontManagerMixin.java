package com.arg_studios.arg_weaponry.mixin.client;

import com.arg_studios.arg_weaponry.client.hud.WeaponHudHdFonts;
import net.minecraft.client.Options;
import net.minecraft.client.gui.font.FontManager;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Lets Minecraft's normal text lookup resolve the synthetic font ids of HD HUD variants, and keeps their lifecycle tied to the
 * font manager's.
 *
 * <p>Only {@code getFontSetRaw} changes behaviour: an id owned by {@link WeaponHudHdFonts} is answered with its cached font set.
 * Every other font id - including the game's own font - falls straight through to vanilla. The three lifecycle hooks close HD
 * variants after the manager has reloaded its fonts, changed font options or shut down, which releases their textures and
 * FreeType faces.</p>
 */
@Mixin(FontManager.class)
public abstract class FontManagerMixin {

    @Inject(method = "getFontSetRaw", at = @At("HEAD"), cancellable = true)
    private void argWeaponry$hdFontSet(Identifier id, CallbackInfoReturnable<FontSet> cir) {
        FontSet variant = WeaponHudHdFonts.fontSet(id);
        if (variant != null) {
            cir.setReturnValue(variant);
        }
    }

    @Inject(method = "apply", at = @At("TAIL"))
    private void argWeaponry$clearHdFontsAfterReload(CallbackInfo ci) {
        WeaponHudHdFonts.clearAll();
    }

    @Inject(method = "updateOptions", at = @At("TAIL"))
    private void argWeaponry$clearHdFontsAfterOptions(Options options, CallbackInfo ci) {
        WeaponHudHdFonts.clearAll();
    }

    @Inject(method = "close", at = @At("TAIL"))
    private void argWeaponry$clearHdFontsOnClose(CallbackInfo ci) {
        WeaponHudHdFonts.clearAll();
    }
}
