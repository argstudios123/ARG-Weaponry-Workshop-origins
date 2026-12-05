package com.arg_studios.arg_weaponry.attachment.client.input;

import com.arg_studios.arg_weaponry.client.input.WeaponKeyCategory;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;

/**
 * The attachment key bindings.
 *
 * <p>Nine bindings, all in the mod's own category, all rebindable in the vanilla Controls screen and all registered by
 * both loaders through the established per-loader registration point:</p>
 * <ul>
 *   <li>{@link #OPEN} - opens the attachment screen (default <strong>G</strong>);</li>
 *   <li>{@link #APPLY} - installs the highlighted attachment (default <strong>E</strong>);</li>
 *   <li>{@link #REMOVE} - removes the attachment in the selected slot, with everything on it (default
 *   <strong>R</strong>);</li>
 *   <li>{@link #PREVIEW} - shows the highlighted attachment as a ghost on the weapon, without installing it (default
 *   <strong>F</strong>);</li>
 *   <li>{@link #CLOSE} - closes the screen (default <strong>C</strong>);</li>
 *   <li>{@link #BACK} - selects the parent connector (default <strong>Backspace</strong>);</li>
 *   <li>{@link #PRESET_SAVE}, {@link #PRESET_LOAD}, {@link #PRESET_DELETE} - the preset controls (defaults
 *   <strong>P</strong>, <strong>L</strong>, <strong>Delete</strong>).</li>
 * </ul>
 *
 * <p>The four in-screen controls are compared with {@link KeyMapping#matches(net.minecraft.client.input.KeyEvent)}, so a
 * rebind is honoured without the screen knowing any key code. Escape keeps working through the vanilla screen, because
 * {@code shouldCloseOnEsc()} is left at its default.</p>
 */
public final class AttachmentKeys {

    /** The default key that opens the screen. */
    public static final int DEFAULT_OPEN_KEY = InputConstants.KEY_G;

    /** The default key that installs the highlighted attachment. */
    public static final int DEFAULT_APPLY_KEY = InputConstants.KEY_E;

    /** The default key that removes the selected slot's attachment. */
    public static final int DEFAULT_REMOVE_KEY = InputConstants.KEY_R;

    /** The default key that previews the highlighted attachment. */
    public static final int DEFAULT_PREVIEW_KEY = InputConstants.KEY_F;

    /** The default key that closes the screen. */
    public static final int DEFAULT_CLOSE_KEY = InputConstants.KEY_C;

    /** Opens the attachment screen. */
    public static final KeyMapping OPEN = new KeyMapping("key.arg_weaponry.attachments",
            DEFAULT_OPEN_KEY, WeaponKeyCategory.CATEGORY);

    /** Installs the highlighted attachment. */
    public static final KeyMapping APPLY = new KeyMapping("key.arg_weaponry.attachments_apply",
            DEFAULT_APPLY_KEY, WeaponKeyCategory.CATEGORY);

    /** Removes the selected slot's attachment. */
    public static final KeyMapping REMOVE = new KeyMapping("key.arg_weaponry.attachments_remove",
            DEFAULT_REMOVE_KEY, WeaponKeyCategory.CATEGORY);

    /** Previews the highlighted attachment. */
    public static final KeyMapping PREVIEW = new KeyMapping("key.arg_weaponry.attachments_preview",
            DEFAULT_PREVIEW_KEY, WeaponKeyCategory.CATEGORY);

    /** Closes the attachment screen. */
    public static final KeyMapping CLOSE = new KeyMapping("key.arg_weaponry.attachments_close",
            DEFAULT_CLOSE_KEY, WeaponKeyCategory.CATEGORY);

    /** The default key that saves the current configuration as a preset. */
    public static final int DEFAULT_PRESET_SAVE_KEY = InputConstants.KEY_P;

    /** The default key that loads the selected preset. */
    public static final int DEFAULT_PRESET_LOAD_KEY = InputConstants.KEY_L;

    /** The default key that deletes the selected preset. */
    public static final int DEFAULT_PRESET_DELETE_KEY = InputConstants.KEY_DELETE;

    /** The default key that walks back to the parent connector. */
    public static final int DEFAULT_BACK_KEY = InputConstants.KEY_BACKSPACE;

    /** Saves the current configuration as a preset. */
    public static final KeyMapping PRESET_SAVE = new KeyMapping("key.arg_weaponry.attachments_preset_save",
            DEFAULT_PRESET_SAVE_KEY, WeaponKeyCategory.CATEGORY);

    /** Loads the selected preset. */
    public static final KeyMapping PRESET_LOAD = new KeyMapping("key.arg_weaponry.attachments_preset_load",
            DEFAULT_PRESET_LOAD_KEY, WeaponKeyCategory.CATEGORY);

    /** Deletes the selected preset. */
    public static final KeyMapping PRESET_DELETE = new KeyMapping("key.arg_weaponry.attachments_preset_delete",
            DEFAULT_PRESET_DELETE_KEY, WeaponKeyCategory.CATEGORY);

    /** Selects the parent connector of the current slot. */
    public static final KeyMapping BACK = new KeyMapping("key.arg_weaponry.attachments_back",
            DEFAULT_BACK_KEY, WeaponKeyCategory.CATEGORY);

    private AttachmentKeys() {
    }

    /** @return every binding this subsystem owns, in registration order. */
    public static KeyMapping[] all() {
        return new KeyMapping[] {OPEN, APPLY, REMOVE, PREVIEW, CLOSE, PRESET_SAVE, PRESET_LOAD,
                PRESET_DELETE, BACK};
    }
}
