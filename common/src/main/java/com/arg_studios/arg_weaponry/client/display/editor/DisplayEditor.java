package com.arg_studios.arg_weaponry.client.display.editor;

import com.arg_studios.arg_weaponry.client.display.DisplayTransform;
import com.arg_studios.arg_weaponry.client.display.StaticWeaponPlacement;
import com.arg_studios.arg_weaponry.client.display.WeaponDisplay;
import com.arg_studios.arg_weaponry.client.recoil.preview.RecoilPreview;
import com.arg_studios.arg_weaponry.client.render.WeaponDisplayCache;
import com.arg_studios.arg_weaponry.client.render.WeaponModelCache;
import com.arg_studios.arg_weaponry.client.render.WeaponStaticRenderer;
import com.arg_studios.arg_weaponry.client.render.WeaponTextureCache;
import com.arg_studios.arg_weaponry.item.WeaponItem;
import com.arg_studios.arg_weaponry.platform.Services;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

import java.nio.file.Path;

/**
 * Client state of the in-game weapon display editor.
 *
 * <p>It edits the weapon the player is <strong>holding in the main hand</strong> - there is no weapon picker, so an edit can
 * never be applied to a weapon that is not in the player's hand. The selected weapon is re-resolved every client tick; if the
 * held stack changes, the editor reloads that weapon's authored values, and if no supported weapon is held the editor shows a
 * message and refuses edits, imports and exports.</p>
 *
 * <h2>Preview</h2>
 * <p>Third-person contexts are previewed by the real world renderer: the camera is switched to third person, the editor's
 * first-person preview pass stands down, and the actual player model is drawn holding the weapon through
 * {@code WeaponStaticItemModel}. While the editor is open, that item model uses {@link #liveTransform(String)} for the edited
 * weapon, so the real hand attachment and player model show the live values. Every other context keeps the camera-space item
 * preview drawn by {@link com.arg_studios.arg_weaponry.client.display.editor.preview.DisplayPreviewRenderer}.</p>
 *
 * <h2>Access</h2>
 * <p>It opens only while the existing server-authorized development gate allows it
 * ({@link RecoilPreview#isAuthorizedForConfig()}): on a multiplayer server that is the server's own permission-level check
 * (OP, level 2), and in singleplayer the integrated-server host. There is no client-side op guess and no second bypass.</p>
 */
public final class DisplayEditor {

    private static final DisplayEditor INSTANCE = new DisplayEditor();

    /** The preview anchor in camera space, in blocks, to the right of the control panel. */
    public static final float PREVIEW_X = 0.95F;
    public static final float PREVIEW_Y = -0.02F;
    public static final float PREVIEW_Z = -3.4F;

    private final DisplayEditorValues values = new DisplayEditorValues();
    private RecoilPreview.Weapon weapon;
    private String weaponItemId = "";
    private int contextIndex = 0;
    private boolean active;
    private boolean syncScale;
    private String status = "Ready";

    private DisplayEditor() {
    }

    /** @return the shared editor state. */
    public static DisplayEditor instance() {
        return INSTANCE;
    }

    // --- lifecycle ---

    /**
     * Opens the editor when the server-authorized development gate allows it and a supported weapon is held.
     *
     * @return {@code true} when the screen was opened
     */
    public boolean openIfAuthorized() {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null) {
            return false;
        }
        if (!RecoilPreview.instance().isAuthorizedForConfig()) {
            RecoilPreview.instance().requestAuthorizationCheckIfUnknown();
            message("Weapon display editor requires server authorization (OP, permission level 2)");
            return false;
        }
        if (!refreshHeldWeapon(true)) {
            return false;
        }
        active = true;
        minecraft.gui.setScreen(new DisplayEditorScreen());
        return true;
    }

    /** Drops the editor state; safe to call repeatedly. */
    public void deactivate() {
        active = false;
        weapon = null;
        weaponItemId = "";
    }

    /** @return whether the editor currently owns the preview. */
    public boolean isActive() {
        Minecraft minecraft = Minecraft.getInstance();
        return active && minecraft.gui.screen() instanceof DisplayEditorScreen;
    }

    /**
     * Re-checks the server authorization and the held weapon once per client tick.
     *
     * @param minecraft the client
     */
    public void tick(Minecraft minecraft) {
        if (!active) {
            return;
        }
        if (!RecoilPreview.instance().isAuthorizedForConfig()) {
            deactivate();
            if (minecraft.gui.screen() instanceof DisplayEditorScreen) {
                minecraft.gui.setScreen(null);
                message("Weapon display editor closed: server authorization is no longer valid");
            }
            return;
        }
        refreshHeldWeapon(false);
    }

    // --- the held weapon ---

    /** @return the weapon currently held in the main hand, or {@code null}. */
    public RecoilPreview.Weapon weapon() {
        return weapon;
    }

    /** @return whether a supported weapon is held; editing, import and export require it. */
    public boolean hasWeapon() {
        return weapon != null;
    }

    /** @return the edited context name. */
    public String context() {
        return DisplayEditorValues.CONTEXTS.get(contextIndex);
    }

    /** @return the edited context index. */
    public int contextIndex() {
        return contextIndex;
    }

    /**
     * @param index the context to edit; third-person contexts switch the camera to third person so the real player model is
     *              visible, every other context returns to the camera-space item preview
     */
    public void selectContext(int index) {
        if (index >= 0 && index < DisplayEditorValues.CONTEXTS.size()) {
            contextIndex = index;
        }
    }

    // --- values ---

    /** @return the value store. */
    public DisplayEditorValues values() {
        return values;
    }

    /**
     * @param field a field index {@code 0..8}
     * @return the value of the edited context
     */
    public float value(int field) {
        return values.get(context(), field);
    }

    /**
     * @param field a field index {@code 0..8}
     * @param value the new value
     */
    public void set(int field, float value) {
        if (!hasWeapon()) {
            return;
        }
        values.set(context(), field, value, syncScale);
    }

    /** @return whether the three scale axes are edited together. */
    public boolean syncScale() {
        return syncScale;
    }

    /** Flips the scale lock and, when enabling it, makes the axes uniform at once. */
    public void toggleSyncScale() {
        syncScale = !syncScale;
        if (syncScale && hasWeapon()) {
            float x = value(DisplayEditorValues.SCALE);
            values.set(context(), DisplayEditorValues.SCALE, x, true);
        }
        status = "Scale X/Y/Z " + (syncScale ? "synchronized" : "independent");
    }

    /** Restores the edited context to its neutral values. */
    public void resetContext() {
        if (!hasWeapon()) {
            return;
        }
        values.reset(context());
        status = "Reset " + context();
    }

    /** Restores every context to its neutral values. */
    public void resetAll() {
        if (!hasWeapon()) {
            return;
        }
        values.resetAll();
        status = "Reset all contexts";
    }

    /** @return the preview's local transform: exactly the authored display transform of the edited context. */
    public Matrix4f localTransform() {
        String context = context();
        boolean leftHand = "thirdperson_lefthand".equals(context);
        DisplayTransform transform = values.transform(context);
        return StaticWeaponPlacement.localTransform(transform, leftHand);
    }

    /**
     * @param item an item being rendered
     * @return whether this item is the weapon the editor is currently editing
     */
    public boolean isEditing(WeaponItem item) {
        return isActive() && item != null && weapon != null && weapon.item() == item;
    }

    /**
     * The live transform the world renderer must use for the edited weapon while the editor is open.
     *
     * @param contextName the serialized display context being rendered
     * @return the editor's current values for that context
     */
    public DisplayTransform liveTransform(String contextName) {
        return values.transform(contextName);
    }

    /** @return the latest short status line. */
    public String status() {
        return status;
    }

    // --- preview target ---

    /**
     * Resolves the camera-space preview target through the same caches the world renderer uses.
     *
     * @return the target, or {@code null} when the held weapon cannot be drawn
     */
    public WeaponStaticRenderer.Target previewTarget() {
        if (weapon == null) {
            return null;
        }
        WeaponDisplay display = WeaponDisplayCache.instance().get(weapon.pack(), weapon.definition()).orElse(null);
        if (display == null || !display.isRenderable()) {
            return null;
        }
        WeaponModel model = WeaponModelCache.instance().get(weapon.pack(), display.model());
        Identifier texture = WeaponTextureCache.instance().get(weapon.pack(), display.texture());
        if (model == null || texture == null) {
            return null;
        }
        // The editor previews the authored display transform of a weapon, not a stack, so it shows the bare model.
        return new WeaponStaticRenderer.Target(weapon.item(), model, texture,
                com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree.EMPTY);
    }

    // --- import / export ---

    /** @return the export target shown in the panel. */
    public String exportPathLabel() {
        if (weapon == null) {
            return "no weapon held";
        }
        Path file = DisplayDataExporter.pathFor(Path.of("."), weapon.identifier());
        return DisplayDataExporter.DIRECTORY + "/" + file.getFileName();
    }

    /**
     * Writes the edited document and copies it to the clipboard.
     *
     * @return {@code true} when the file was written
     */
    public boolean exportSelected() {
        if (weapon == null) {
            status = "Export disabled: hold a supported weapon";
            return false;
        }
        String written = DisplayDataExporter.write(Services.GAME_DIRECTORY.getGameDirectory(),
                weapon.identifier(), values.document());
        if (written == null) {
            status = "Export failed (see log)";
            return false;
        }
        Minecraft.getInstance().keyboardHandler.setClipboard(written);
        status = "Exported " + exportPathLabel() + " (also copied to clipboard)";
        return true;
    }

    /**
     * Loads the held weapon's exported document, falling back to the clipboard when no file exists.
     *
     * @return {@code true} when a document was imported
     */
    public boolean importJson() {
        if (weapon == null) {
            status = "Import disabled: hold a supported weapon";
            return false;
        }
        String text = DisplayDataExporter.read(Services.GAME_DIRECTORY.getGameDirectory(), weapon.identifier());
        if (text == null) {
            text = Minecraft.getInstance().keyboardHandler.getClipboard();
        }
        if (!values.loadJson(text)) {
            status = "Import failed: no display_views document in the export file or clipboard";
            return false;
        }
        status = "Imported display_views";
        return true;
    }

    // --- helpers ---

    /**
     * Re-resolves the main-hand weapon and reloads its values when it changed.
     *
     * @param announceMissing whether to send a chat message when no supported weapon is held
     * @return whether a supported weapon is held
     */
    private boolean refreshHeldWeapon(boolean announceMissing) {
        RecoilPreview.Weapon held = resolveHeldWeapon();
        String itemId = held == null ? "" : held.itemId();
        boolean changed = weapon == null ? held != null : held == null || !weaponItemId.equals(itemId);
        weapon = held;
        weaponItemId = itemId;
        if (changed) {
            if (held == null) {
                values.resetAll();
                status = "Hold a supported weapon: editing and export are disabled";
            } else {
                loadSelected();
            }
        } else if (held == null && status.isBlank()) {
            status = "Hold a supported weapon: editing and export are disabled";
        }
        if (held == null && announceMissing) {
            message("Hold a supported ARG weapon to edit its display");
        }
        return held != null;
    }

    private void loadSelected() {
        WeaponDisplay display = weapon == null ? null
                : WeaponDisplayCache.instance().get(weapon.pack(), weapon.definition()).orElse(null);
        values.load(display);
        status = weapon == null ? "No weapon" : "Editing " + weapon.label();
    }

    private static RecoilPreview.Weapon resolveHeldWeapon() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return null;
        }
        ItemStack held = player.getMainHandItem();
        if (!(held.getItem() instanceof WeaponItem item) || item.definition() == null) {
            return null;
        }
        WeaponDefinition definition = item.definition();
        String identifier = definition.authoritativeId() != null
                ? definition.authoritativeId().asString()
                : String.valueOf(BuiltInRegistries.ITEM.getKey(item));
        return new RecoilPreview.Weapon(item, item.pack(), definition, held, identifier);
    }

    private void message(String text) {
        status = text;
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) {
            player.sendSystemMessage(Component.literal("[ARG] " + text));
        }
    }
}
