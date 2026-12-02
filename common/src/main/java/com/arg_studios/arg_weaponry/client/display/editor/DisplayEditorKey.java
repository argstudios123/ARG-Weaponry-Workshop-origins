package com.arg_studios.arg_weaponry.client.display.editor;

import com.arg_studios.arg_weaponry.client.input.WeaponKeyCategory;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;

/**
 * The key binding that opens the weapon display editor.
 *
 * <p>The binding supplies only the {@code D} key; {@link #handleQueuedPresses()} requires Ctrl and Alt to be held, exactly like
 * the animation tester (Ctrl+Alt+J) and the recoil previewer (Ctrl+Alt+K). Both loaders build their binding from
 * {@link #SHORTCUT_KEY}, so the combo cannot drift, and the editor itself still enforces the server-authorized gate
 * ({@link DisplayEditor#openIfAuthorized()}), so the key can never bypass the OP check.</p>
 */
public final class DisplayEditorKey {

    /** The key that opens the editor when both Ctrl and Alt are held. */
    public static final int SHORTCUT_KEY = InputConstants.KEY_D;

    /** The rebindable binding, registered under the mod's own key category by both loaders. */
    public static final KeyMapping KEY = new KeyMapping("key.arg_weaponry.display_editor",
            SHORTCUT_KEY, WeaponKeyCategory.CATEGORY);

    private DisplayEditorKey() {
    }

    /**
     * Drains the binding's queued presses once per client tick and opens the editor for each Ctrl+Alt press.
     *
     * <p>Consuming the queue every tick also means holding the key cannot repeat the open request: vanilla queues at most
     * one click per press.</p>
     */
    public static void handleQueuedPresses() {
        while (KEY.consumeClick()) {
            if (areShortcutModifiersDown()) {
                DisplayEditor.instance().openIfAuthorized();
            }
        }
    }

    /** @return whether both Ctrl and Alt are currently held. */
    public static boolean areShortcutModifiersDown() {
        boolean control = InputConstants.isKeyDown(InputConstants.KEY_LCONTROL)
                || InputConstants.isKeyDown(InputConstants.KEY_RCONTROL);
        boolean alt = InputConstants.isKeyDown(InputConstants.KEY_LALT)
                || InputConstants.isKeyDown(InputConstants.KEY_RALT);
        return control && alt;
    }
}
