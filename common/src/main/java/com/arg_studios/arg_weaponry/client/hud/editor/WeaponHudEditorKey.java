package com.arg_studios.arg_weaponry.client.hud.editor;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.client.input.WeaponKeyCategory;
import com.arg_studios.arg_weaponry.item.WeaponItem;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/**
 * The key binding that opens the Ammo HUD Editor.
 *
 * <p>Same convention as the other development editors: the binding supplies the key and the shortcut needs Ctrl and Alt as
 * well, so it cannot be pressed by accident in a fight. The editor edits the HUD document the <em>held</em> weapon selects, which
 * is how every pack already ties a weapon to a HUD ({@code hud_id} / {@code custom_hud_ui}); no world state beyond the held item
 * is read, and the preview itself uses controlled values.</p>
 */
public final class WeaponHudEditorKey {

    /** The key that opens the editor when both Ctrl and Alt are held. */
    public static final int SHORTCUT_KEY = InputConstants.KEY_H;

    /** The rebindable binding, registered under the mod's own key category by both loaders. */
    public static final KeyMapping KEY = new KeyMapping("key.arg_weaponry.hud_editor", SHORTCUT_KEY,
            WeaponKeyCategory.CATEGORY);

    /**
     * The preview's pan binding. Middle mouse by default, and rebindable in the vanilla controls screen, so a creator
     * whose mouse has no middle button (or whose mouse driver claims it) can still pan.
     */
    public static final KeyMapping PAN_KEY = new KeyMapping("key.arg_weaponry.hud_editor_pan",
            InputConstants.Type.MOUSE, InputConstants.MOUSE_BUTTON_MIDDLE, WeaponKeyCategory.CATEGORY);

    private WeaponHudEditorKey() {
    }

    /**
     * @param button a mouse button
     * @return whether that button should start a preview pan; the middle button always works, and the rebound mouse
     *         button works as well
     */
    public static boolean isPanButton(int button) {
        if (PAN_KEY.matches(InputConstants.Type.MOUSE.getOrCreate(button))) {
            return true;
        }
        return button == InputConstants.MOUSE_BUTTON_MIDDLE;
    }

    /** Drains the binding's queued presses once per client tick and opens the editor for each Ctrl+Alt press. */
    public static void handleQueuedPresses() {
        while (KEY.consumeClick()) {
            if (areShortcutModifiersDown()) {
                open();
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

    /**
     * Opens the editor for the HUD the held weapon selects, or reports why it cannot.
     *
     * @return {@code true} when the screen was opened
     */
    public static boolean open() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.player == null) {
            return false;
        }
        if (minecraft.gui.screen() instanceof WeaponHudEditorScreen) {
            // The shortcut never replaces an editor that is already open: an accidental second press must not lose edits.
            return true;
        }
        WeaponItem item = held(minecraft);
        if (item == null) {
            // The editor is independent of an equipped weapon: the start screen offers Create New HUD and Open Existing.
            minecraft.setScreenAndShow(new WeaponHudEditorScreen(null));
            Constants.LOG.info("[ARG] Ammo HUD Editor opened without a held weapon: create a new HUD or open an existing one");
            return true;
        }
        ContentPack pack = item.pack();
        String reference = item.definition() == null ? null : item.definition().customHudUi();
        return WeaponHudDocument.load(pack, reference).map(document -> {
            minecraft.setScreenAndShow(new WeaponHudEditorScreen(document));
            Constants.LOG.info("[ARG] Ammo HUD Editor opened on {} ({})", document.file(), document.packId());
            return true;
        }).orElseGet(() -> {
            Constants.LOG.info("[ARG] The held weapon's HUD has no editable document on disk (reference '{}', pack {}); "
                    + "opening the editor start screen instead", reference, pack == null ? "none" : pack.id());
            minecraft.setScreenAndShow(new WeaponHudEditorScreen(null));
            return true;
        });
    }

    private static WeaponItem held(Minecraft minecraft) {
        for (InteractionHand hand : new InteractionHand[]{InteractionHand.MAIN_HAND, InteractionHand.OFF_HAND}) {
            ItemStack stack = minecraft.player.getItemInHand(hand);
            if (stack.getItem() instanceof WeaponItem weapon) {
                return weapon;
            }
        }
        return null;
    }
}
