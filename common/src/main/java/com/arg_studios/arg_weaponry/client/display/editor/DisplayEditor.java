package com.arg_studios.arg_weaponry.client.display.editor;

import com.arg_studios.arg_weaponry.client.display.AmmunitionDisplay;
import com.arg_studios.arg_weaponry.client.display.DisplayTransform;
import com.arg_studios.arg_weaponry.client.display.StaticWeaponPlacement;
import com.arg_studios.arg_weaponry.client.display.WeaponDisplay;
import com.arg_studios.arg_weaponry.client.recoil.preview.RecoilPreview;
import com.arg_studios.arg_weaponry.client.render.AmmunitionDisplayCache;
import com.arg_studios.arg_weaponry.client.render.AttachmentStaticRenderer;
import com.arg_studios.arg_weaponry.client.render.WeaponDisplayCache;
import com.arg_studios.arg_weaponry.client.render.WeaponModelCache;
import com.arg_studios.arg_weaponry.client.render.WeaponStaticRenderer;
import com.arg_studios.arg_weaponry.client.render.WeaponTextureCache;
import com.arg_studios.arg_weaponry.item.AmmunitionItem;
import com.arg_studios.arg_weaponry.item.AttachmentItem;
import com.arg_studios.arg_weaponry.item.WeaponItem;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.platform.Services;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.nio.file.Path;
import java.util.Set;

/**
 * Client state of the in-game ARG display editor.
 *
 * <p>It edits the ARG item the player is holding in the main hand: a weapon, an attachment or an ammunition item.
 * The selected item is re-resolved every client tick; if the held stack changes, the editor reloads that item's
 * authored {@code display_views}, and if no supported item is held the editor shows a message and refuses edits.</p>
 *
 * <h2>Access</h2>
 * <p>It opens only while the existing server-authorized development gate allows it
 * ({@link RecoilPreview#isAuthorizedForConfig()}): on a multiplayer server that is the server's own permission-level
 * check (OP, level 2), and in singleplayer the integrated-server host.</p>
 */
public final class DisplayEditor {

    private static final DisplayEditor INSTANCE = new DisplayEditor();

    /** The preview anchor in camera space, in blocks, to the right of the control panel. */
    public static final float PREVIEW_X = 0.95F;
    public static final float PREVIEW_Y = -0.02F;
    public static final float PREVIEW_Z = -3.4F;

    private final DisplayEditorValues values = new DisplayEditorValues();
    private DisplayEditorKind kind;
    private Item item;
    private ItemStack stack = ItemStack.EMPTY;
    private String itemId = "";
    private String identifier = "";
    private String label = "";
    private int contextIndex = 0;
    private boolean active;
    private boolean syncScale;
    private String status = "Ready";
    private Set<String> authoredContexts = Set.of();
    private static float[] clipboard;

    private DisplayEditor() {
    }

    /** @return the shared editor state. */
    public static DisplayEditor instance() {
        return INSTANCE;
    }

    // --- lifecycle ---

    /**
     * Opens the editor when the server-authorized development gate allows it and a supported ARG item is held.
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
            message("Display editor requires server authorization (OP, permission level 2)");
            return false;
        }
        if (!refreshHeldItem(true)) {
            return false;
        }
        active = true;
        minecraft.gui.setScreen(new DisplayEditorScreen());
        return true;
    }

    /** Drops the editor state; safe to call repeatedly. */
    public void deactivate() {
        active = false;
        clearSubject();
        com.arg_studios.arg_weaponry.client.display.editor.preview.DisplayPreviewArms.restoreGameplayArms();
    }

    /** @return whether the editor currently owns the preview. */
    public boolean isActive() {
        Minecraft minecraft = Minecraft.getInstance();
        return active && minecraft.gui.screen() instanceof DisplayEditorScreen;
    }

    /**
     * Re-checks the server authorization and the held item once per client tick.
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
                message("Display editor closed: server authorization is no longer valid");
            }
            return;
        }
        refreshHeldItem(false);
    }

    // --- the held item ---

    /** @return whether a supported ARG weapon, attachment or ammunition item is held. */
    public boolean hasSubject() {
        return kind != null && item != null;
    }

    /** @return whether the held item is a weapon. Kept for older call sites. */
    public boolean hasWeapon() {
        return hasSubject() && kind == DisplayEditorKind.WEAPON;
    }

    /** @return the kind of held item, or {@code null}. */
    public DisplayEditorKind kind() {
        return kind;
    }

    /** @return the held item's registry id. */
    public String itemId() {
        return itemId;
    }

    /** @return the held item's content identifier (weapon/attachment/ammo id). */
    public String identifier() {
        return identifier;
    }

    /** @return a short label for the header. */
    public String label() {
        return label;
    }

    /**
     * @return the tooltip name of the held item (the translated display name), or the fallback label
     */
    public String displayName() {
        if (item != null && stack != null && !stack.isEmpty()) {
            return item.getName(stack).getString();
        }
        return label;
    }

    /** Copies the current context's nine values. */
    public void copyContext() {
        if (!hasSubject()) {
            return;
        }
        clipboard = values.get(context()).clone();
        status = "Copied " + DisplayEditorValues.chipLabel(context());
    }

    /**
     * Pastes the copied values into the current context.
     *
     * <p>Vanilla stores left- and right-hand display entries as identical authored numbers and
     * mirrors TX/RY/RZ at view time. Paste therefore writes the copied numbers unchanged, including
     * when pasting between opposite hands.</p>
     */
    public void pasteContext() {
        if (!hasSubject() || clipboard == null || clipboard.length != DisplayEditorValues.FIELD_COUNT) {
            status = "Nothing to paste";
            return;
        }
        for (int field = 0; field < DisplayEditorValues.FIELD_COUNT; field++) {
            values.set(context(), field, clipboard[field], false);
        }
        status = "Pasted into " + DisplayEditorValues.chipLabel(context());
    }

    /**
     * Centre of the held item's geometry in item space (after static placement, before
     * {@code display_views}), or the origin when no model is loaded.
     *
     * @return the centre
     */
    public Vector3f geometryCenter() {
        float[] box = geometryBounds();
        return new Vector3f((box[0] + box[3]) * 0.5F, (box[1] + box[4]) * 0.5F, (box[2] + box[5]) * 0.5F);
    }

    /**
     * Axis-aligned bounds of the held item's geometry in item space.
     *
     * @return {minX, minY, minZ, maxX, maxY, maxZ}
     */
    public float[] geometryBounds() {
        float[] box = {0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F};
        com.arg_studios.arg_weaponry.weapon.model.WeaponModel model = null;
        WeaponStaticRenderer.Target weapon = previewWeaponTarget();
        if (weapon != null) {
            model = weapon.model();
        } else {
            AttachmentStaticRenderer.Target attachment = previewAttachmentTarget();
            if (attachment != null) {
                model = attachment.model();
            }
        }
        if (model == null) {
            return box;
        }
        Vector3fc[] corners = WeaponStaticRenderer.extentsOf(model);
        if (corners.length == 0) {
            return box;
        }
        float minX = Float.POSITIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY;
        float minZ = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;
        float maxZ = Float.NEGATIVE_INFINITY;
        for (Vector3fc corner : corners) {
            minX = Math.min(minX, corner.x());
            minY = Math.min(minY, corner.y());
            minZ = Math.min(minZ, corner.z());
            maxX = Math.max(maxX, corner.x());
            maxY = Math.max(maxY, corner.y());
            maxZ = Math.max(maxZ, corner.z());
        }
        box[0] = minX;
        box[1] = minY;
        box[2] = minZ;
        box[3] = maxX;
        box[4] = maxY;
        box[5] = maxZ;
        return box;
    }

    /**
     * Saves the current context as a named preset.
     *
     * @param name the preset name
     * @return whether it was stored
     */
    public boolean savePreset(String name) {
        if (!hasSubject()) {
            status = "Hold an item to save a preset";
            return false;
        }
        String requested = name == null ? "" : name.trim();
        final String trimmed = requested.isBlank()
                ? "Preset " + (DisplayEditorPresets.load().size() + 1) : requested;
        java.util.List<DisplayEditorPresets.Preset> presets = new java.util.ArrayList<>(DisplayEditorPresets.load());
        presets.removeIf(preset -> preset.name().equalsIgnoreCase(trimmed));
        presets.add(new DisplayEditorPresets.Preset(trimmed, values.get(context())));
        if (!DisplayEditorPresets.save(presets)) {
            status = "Could not write display presets";
            return false;
        }
        status = "Saved preset '" + trimmed + "'";
        return true;
    }

    /**
     * Applies a stored preset to the current context.
     *
     * @param name the preset name
     * @return whether it was applied
     */
    public boolean applyPreset(String name) {
        if (!hasSubject()) {
            return false;
        }
        for (DisplayEditorPresets.Preset preset : DisplayEditorPresets.load()) {
            if (preset.name().equals(name)) {
                for (int field = 0; field < DisplayEditorValues.FIELD_COUNT; field++) {
                    values.set(context(), field, preset.values()[field], false);
                }
                status = "Applied preset '" + name + "'";
                return true;
            }
        }
        status = "Unknown preset";
        return false;
    }

    /**
     * Deletes a stored preset.
     *
     * @param name the preset name
     * @return whether it was removed
     */
    public boolean deletePreset(String name) {
        java.util.List<DisplayEditorPresets.Preset> presets = new java.util.ArrayList<>(DisplayEditorPresets.load());
        boolean removed = presets.removeIf(preset -> preset.name().equals(name));
        if (!removed) {
            status = "Unknown preset";
            return false;
        }
        DisplayEditorPresets.save(presets);
        status = "Deleted preset '" + name + "'";
        return true;
    }

    /** @return the held item, or {@code null}. */
    public Item item() {
        return item;
    }

    /** @return the held stack, never {@code null}. */
    public ItemStack stack() {
        return stack == null ? ItemStack.EMPTY : stack;
    }

    /** @return the contexts the held item may edit. */
    public java.util.List<String> contexts() {
        return DisplayEditorValues.contextsFor(kind);
    }

    /** @return the edited context name. */
    public String context() {
        java.util.List<String> contexts = contexts();
        if (contexts.isEmpty()) {
            return "";
        }
        return contexts.get(Math.max(0, Math.min(contextIndex, contexts.size() - 1)));
    }

    /** @return the edited context index. */
    public int contextIndex() {
        java.util.List<String> contexts = contexts();
        if (contextIndex >= contexts.size()) {
            contextIndex = 0;
        }
        return contextIndex;
    }

    /**
     * @param index the context to edit
     */
    public void selectContext(int index) {
        java.util.List<String> contexts = contexts();
        if (index >= 0 && index < contexts.size()) {
            contextIndex = index;
            refreshFallbackStatus();
        }
    }

    /**
     * @return whether 1st Right/Left is showing the matching third-person {@code display_views}
     *         because the document has no first-person key
     */
    public boolean usingThirdPersonFallback() {
        if (kind == DisplayEditorKind.WEAPON) {
            return false;
        }
        String ctx = context();
        if (authoredContexts.contains(ctx)) {
            return false;
        }
        String third = com.arg_studios.arg_weaponry.attachment.client.display.AttachmentStaticContexts
                .firstPersonFallback(ctx);
        return third != null && authoredContexts.contains(third);
    }

    private void refreshFallbackStatus() {
        if (usingThirdPersonFallback()) {
            status = "using 3rd person values";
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
        if (!hasSubject()) {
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
        if (syncScale && hasSubject()) {
            float x = value(DisplayEditorValues.SCALE);
            values.set(context(), DisplayEditorValues.SCALE, x, true);
        }
        status = "Scale X/Y/Z " + (syncScale ? "synchronized" : "independent");
    }

    /** Restores the edited context to its neutral values. */
    public void resetContext() {
        if (!hasSubject()) {
            return;
        }
        values.reset(context());
        status = "Reset " + context();
    }

    /** Restores every context to its neutral values. */
    public void resetAll() {
        if (!hasSubject()) {
            return;
        }
        values.resetAll();
        status = "Reset all contexts";
    }

    /** @return the preview's local transform: exactly the authored display transform of the edited context. */
    public Matrix4f localTransform() {
        String context = context();
        boolean leftHand = context != null && context.endsWith("_lefthand");
        DisplayTransform transform = values.transform(context);
        return StaticWeaponPlacement.localTransform(transform, leftHand);
    }

    /**
     * @param held an item being rendered
     * @return whether this item is the one the editor is currently editing
     */
    public boolean isEditing(Item held) {
        return isActive() && held != null && item == held;
    }

    /**
     * The live transform the preview (and any world renderer that asks) must use while the editor is open.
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

    // --- preview targets ---

    /**
     * Resolves the camera-space weapon preview through the same caches the world renderer uses.
     *
     * @return the target, or {@code null} when the held item is not a drawable weapon
     */
    public WeaponStaticRenderer.Target previewWeaponTarget() {
        if (kind != DisplayEditorKind.WEAPON || !(item instanceof WeaponItem weapon)) {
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
        return new WeaponStaticRenderer.Target(weapon, model, texture,
                com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree.EMPTY);
    }

    /**
     * @return the standalone attachment preview, or {@code null}
     */
    public AttachmentStaticRenderer.Target previewAttachmentTarget() {
        if (kind != DisplayEditorKind.ATTACHMENT || !(item instanceof AttachmentItem attachment)) {
            return null;
        }
        ResourceId displayId = attachment.definition().displayDocument();
        WeaponDisplay display = displayId == null ? null
                : WeaponDisplayCache.instance().get(attachment.pack(), displayId).orElse(null);
        if (display == null || !display.isRenderable()) {
            return null;
        }
        WeaponModel model = WeaponModelCache.instance().get(attachment.pack(), display.model());
        Identifier texture = WeaponTextureCache.instance().get(attachment.pack(), display.texture());
        if (model == null || texture == null) {
            return null;
        }
        return new AttachmentStaticRenderer.Target(attachment, model, texture);
    }

    /**
     * @return a weapon preview target when the held item is a weapon, otherwise {@code null}
     */
    public WeaponStaticRenderer.Target previewTarget() {
        return previewWeaponTarget();
    }

    // --- import / export ---

    /** @return the export target shown in the panel. */
    public String exportPathLabel() {
        if (!hasSubject()) {
            return "no supported item held";
        }
        Path file = DisplayDataExporter.pathFor(Path.of("."), identifier);
        return DisplayDataExporter.DIRECTORY + "/" + file.getFileName();
    }

    /**
     * The outcome of one Export JSON click.
     *
     * @param success whether the file was written
     * @param file    the written file, or {@code null}
     * @param title   dialog title
     * @param body    dialog body lines
     */
    public record ExportOutcome(boolean success, Path file, String title, String body) {
    }

    /**
     * Writes the edited document and copies it to the clipboard.
     *
     * @return {@code true} when the file was written
     */
    public boolean exportSelected() {
        return exportOutcome().success();
    }

    /**
     * Writes the edited document and returns a dialog description.
     *
     * @return the outcome
     */
    public ExportOutcome exportOutcome() {
        if (!hasSubject()) {
            status = "Export disabled: hold a supported ARG item";
            return new ExportOutcome(false, null, "Export failed", status);
        }
        Path game = Services.GAME_DIRECTORY.getGameDirectory();
        if (game == null) {
            status = "Export failed (see log)";
            return new ExportOutcome(false, null, "Export failed", "The game directory is unknown.");
        }
        Path file = DisplayDataExporter.pathFor(game, identifier);
        JsonObject views = values.document(kind).getAsJsonObject("display_views");
        JsonObject document = DisplayPackExporter.withDisplayViews(DisplayPackExporter.readOriginal(this), views);
        String written = DisplayDataExporter.write(game, identifier, document);
        if (written == null) {
            status = "Export failed (see log)";
            return new ExportOutcome(false, file, "Export failed",
                    "Could not write " + (file == null ? "the display file" : file.toAbsolutePath()));
        }
        Minecraft.getInstance().keyboardHandler.setClipboard(written);
        status = "Exported " + exportPathLabel() + " (also copied to clipboard)";
        String path = file == null ? exportPathLabel() : file.toAbsolutePath().toString();
        return new ExportOutcome(true, file, "Display JSON exported", displayName() + "\n" + path);
    }

    /**
     * Loads the held item's exported document, falling back to the clipboard when no file exists.
     *
     * @return {@code true} when a document was imported
     */
    public boolean importJson() {
        if (!hasSubject()) {
            status = "Import disabled: hold a supported ARG item";
            return false;
        }
        String text = DisplayDataExporter.read(Services.GAME_DIRECTORY.getGameDirectory(), identifier);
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
     * Re-resolves the main-hand item and reloads its values when it changed.
     *
     * @param announceMissing whether to send a chat message when no supported item is held
     * @return whether a supported item is held
     */
    private boolean refreshHeldItem(boolean announceMissing) {
        Held held = resolveHeld();
        String nextId = held == null ? "" : held.itemId;
        boolean changed = item == null ? held != null : held == null || !itemId.equals(nextId);
        if (held == null) {
            clearSubject();
            if (changed) {
                values.resetAll();
                status = "Hold a supported ARG weapon, attachment or ammo item";
            } else if (status.isBlank()) {
                status = "Hold a supported ARG weapon, attachment or ammo item";
            }
            if (announceMissing) {
                message("Hold a supported ARG weapon, attachment or ammo item to edit its display");
            }
            return false;
        }
        kind = held.kind;
        item = held.item;
        stack = held.stack;
        itemId = held.itemId;
        identifier = held.identifier;
        label = held.label;
        if (contextIndex >= contexts().size()) {
            contextIndex = 0;
        }
        if (changed) {
            loadSelected();
        }
        return true;
    }

    private void loadSelected() {
        if (!hasSubject()) {
            status = "No item";
            return;
        }
        // Load from the same lookup the in-game renderer uses. Presets, arg_display_data
        // exports and the clipboard are never applied here; those stay on Import / Apply.
        if (kind == DisplayEditorKind.AMMO && item instanceof AmmunitionItem ammo) {
            AmmunitionDisplay display = AmmunitionDisplayCache.instance()
                    .get(ammo.pack(), ammo.definition()).orElse(null);
            authoredContexts = display == null ? Set.of() : Set.copyOf(display.transforms().keySet());
            values.loadTransforms(context -> DisplayEditorSource.ammo(display, context));
        } else if (kind == DisplayEditorKind.ATTACHMENT && item instanceof AttachmentItem attachment) {
            ResourceId displayId = attachment.definition().displayDocument();
            WeaponDisplay display = displayId == null ? null
                    : WeaponDisplayCache.instance().get(attachment.pack(), displayId).orElse(null);
            authoredContexts = display == null ? Set.of() : Set.copyOf(display.transforms().keySet());
            values.loadTransforms(context -> DisplayEditorSource.attachment(display, context));
        } else if (item instanceof WeaponItem weapon) {
            WeaponDisplay display = WeaponDisplayCache.instance().get(weapon.pack(), weapon.definition()).orElse(null);
            authoredContexts = display == null ? Set.of() : Set.copyOf(display.transforms().keySet());
            values.loadTransforms(context -> DisplayEditorSource.weapon(display, context));
        } else {
            authoredContexts = Set.of();
            values.resetAll();
        }
        status = "Editing " + kind.label() + "  " + identifier;
        refreshFallbackStatus();
    }

    private void clearSubject() {
        kind = null;
        item = null;
        stack = ItemStack.EMPTY;
        itemId = "";
        identifier = "";
        label = "";
        authoredContexts = Set.of();
    }

    private static Held resolveHeld() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return null;
        }
        ItemStack held = player.getMainHandItem();
        Item raw = held.getItem();
        if (raw instanceof WeaponItem weapon && weapon.definition() != null) {
            String id = weapon.definition().authoritativeId() != null
                    ? weapon.definition().authoritativeId().asString()
                    : String.valueOf(BuiltInRegistries.ITEM.getKey(weapon));
            String name = weapon.definition().name();
            return new Held(DisplayEditorKind.WEAPON, weapon.pack(), weapon, held, registryId(weapon), id,
                    readable(name, id));
        }
        if (raw instanceof AttachmentItem attachment && attachment.definition() != null) {
            String id = attachment.attachmentId();
            String name = attachment.definition().name();
            return new Held(DisplayEditorKind.ATTACHMENT, attachment.pack(), attachment, held, registryId(attachment),
                    id, readable(name, id));
        }
        if (raw instanceof AmmunitionItem ammo && ammo.definition() != null) {
            ResourceId ammoId = ammo.definition().ammoId();
            String id = ammoId == null ? registryId(ammo) : ammoId.asString();
            return new Held(DisplayEditorKind.AMMO, ammo.pack(), ammo, held, registryId(ammo), id,
                    readable(ammo.ammoName(), id));
        }
        return null;
    }

    private static String registryId(Item item) {
        return String.valueOf(BuiltInRegistries.ITEM.getKey(item));
    }

    private static String readable(String name, String id) {
        return name == null || name.isBlank() ? id : name;
    }

    private void message(String text) {
        status = text;
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) {
            player.sendSystemMessage(Component.literal("[ARG] " + text));
        }
    }

    private record Held(DisplayEditorKind kind, ContentPack pack, Item item, ItemStack stack, String itemId,
                        String identifier, String label) {
    }
}
