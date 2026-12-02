package com.arg_studios.arg_weaponry.client.input;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;


public final class WeaponAimKey {

    /** Translation key of the binding, resolved from the mod's own language file. */
    public static final String TRANSLATION_KEY = "key.arg_weaponry.aim";

    /** The binding itself; the loaders register this instance. */
    public static final KeyMapping KEY = new KeyMapping(TRANSLATION_KEY, InputConstants.Type.MOUSE,
            InputConstants.MOUSE_BUTTON_RIGHT, WeaponKeyCategory.CATEGORY);

    private WeaponAimKey() {
    }

    /**
     * @return whether the aim key is physically down, regardless of focus
     */
    public static boolean isDown() {
        return KEY.isDown();
    }
}
