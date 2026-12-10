package com.arg_studios.arg_weaponry.client.recoil.preview;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.client.animation.WeaponViewController;
import com.arg_studios.arg_weaponry.client.config.ArgConfigScreen;
import com.arg_studios.arg_weaponry.client.recoil.RecoilProfile;
import com.arg_studios.arg_weaponry.item.WeaponItem;
import com.arg_studios.arg_weaponry.item.WeaponRegistration;
import com.arg_studios.arg_weaponry.network.RecoilPreviewAuthRequestPayload;
import com.arg_studios.arg_weaponry.network.RecoilPreviewAuthResultPayload;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.platform.Services;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.arg_studios.arg_weaponry.weapon.animation.MovementState;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import com.arg_studios.arg_weaponry.weapon.fire.WeaponFireRuntime;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Client state of the in-game sustained-recoil previewer.
 *
 * <p>This is a development view, not a gameplay path. It owns:</p>
 * <ul>
 *   <li>a snapshot of the registered weapon items and their definitions, used to populate the selector;</li>
 *   <li>one {@link RecoilPreviewSession}, which owns the real sustained controller;</li>
 *   <li>one {@link WeaponViewController}, activated for the selected weapon, so the preview uses the real idle/aim
 *   animation pipeline instead of a static approximation.</li>
 * </ul>
 *
 * <p>Nothing here mutates a {@code WeaponDefinition}, the player's recoil state, the equipped weapon or another player's
 * state. The original block is kept as the session's immutable baseline, and {@link #resetSelectedConfig()} restores it.
 * Every preview object is dropped when the screen closes or the world changes.</p>
 *
 * <p>The tool opens from the {@code Ctrl + Alt + K} binding, or from the mod's own configuration screen. It never opens
 * automatically.</p>
 */
public final class RecoilPreview {

    /** The key that opens the previewer when both Ctrl and Alt are held. */
    public static final int SHORTCUT_KEY = InputConstants.KEY_K;

    /** Reported cadence for a weapon that declares no {@code rpm}; only the preview simulation uses this fallback. */
    private static final int FALLBACK_PREVIEW_RPM = 600;

    /** How long the client waits for a server authorization answer before reporting that nothing arrived. */
    private static final long AUTHORIZATION_TIMEOUT_NANOS = 5_000_000_000L;

    private static final RecoilPreview INSTANCE = new RecoilPreview();

    /** The local knowledge of the server's answer. It is display state only; every open is revalidated by the server. */
    public enum AccessState {
        UNKNOWN,
        PENDING,
        AUTHORIZED,
        DENIED
    }

    private List<Weapon> weapons = List.of();
    private RecoilPreviewWeaponSelection selection;
    private RecoilPreviewSession session;
    private final WeaponViewController animator = new WeaponViewController();
    private boolean active;
    private boolean animationFailed;

    private AccessState accessState = AccessState.UNKNOWN;
    private int nextSequence;
    private int pendingSequence;
    private boolean pendingOpenRequest;
    private boolean checkAttempted;
    private long pendingSinceNanos;

    private RecoilPreview() {
    }

    /** @return the shared preview state. */
    public static RecoilPreview instance() {
        return INSTANCE;
    }

    /**
     * One selectable registered weapon.
     *
     * @param item       the registered weapon item
     * @param pack       the content pack that owns it
     * @param definition its parsed definition, never modified
     * @param stack      a preview stack created once for animation selection
     * @param identifier the authoritative weapon id, or the registry id when none is declared
     */
    public record Weapon(WeaponItem item, ContentPack pack, WeaponDefinition definition, ItemStack stack,
                         String identifier) {

        /** @return the label shown in the selector. */
        public String label() {
            String name = definition.name();
            String readable = name == null || name.isBlank() ? identifier : name;
            return readable + "  [" + identifier + "]";
        }

        /** @return the translated item name from the language file. */
        public String displayName() {
            return item.getName(stack).getString();
        }

        /** @return the registered Minecraft item id, used for held-weapon detection. */
        public String itemId() {
            return String.valueOf(BuiltInRegistries.ITEM.getKey(item));
        }
    }

    // --- lifecycle and server authorization ---

    /**
     * Asks the server for permission to open the previewer.
     *
     * <p>No client-side op check is used. The request is sent even when the cached access state says the player is
     * authorized, so a revoked permission is caught by the server on the next attempt.</p>
     */
    public void requestOpen() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || active) {
            return;
        }
        if (pendingSequence != 0 && pendingOpenRequest) {
            sendMessage("Recoil previewer authorization is already pending");
            return;
        }
        sendAuthorizationRequest(true);
    }

    /**
     * Sends a silent authorization probe if none has succeeded yet. Used once per world so the configuration screen can
     * hide the preview entry from unauthorized multiplayer players without ever trusting a client-side flag.
     */
    public void requestAuthorizationCheckIfUnknown() {
        if (Minecraft.getInstance().player == null) {
            return;
        }
        if (checkAttempted || pendingSequence != 0 || accessState == AccessState.AUTHORIZED) {
            return;
        }
        checkAttempted = true;
        sendAuthorizationRequest(false);
    }

    /**
     * Advances the client-side authorization state. Called once per client tick from the shared client tick.
     */
    public void clientTick() {
        if (Minecraft.getInstance().player == null) {
            return;
        }
        if (pendingSequence != 0) {
            if (System.nanoTime() - pendingSinceNanos > AUTHORIZATION_TIMEOUT_NANOS) {
                boolean open = pendingOpenRequest;
                pendingSequence = 0;
                pendingOpenRequest = false;
                pendingSinceNanos = 0L;
                accessState = AccessState.UNKNOWN;
                if (open) {
                    sendMessage("The server did not answer the previewer authorization request");
                }
            }
            return;
        }
        if (accessState == AccessState.UNKNOWN) {
            requestAuthorizationCheckIfUnknown();
        }
    }

    /**
     * Client handler for the server's authoritative answer.
     *
     * @param result the result payload
     */
    public void onAuthorizationResult(RecoilPreviewAuthResultPayload result) {
        if (result == null || result.sequence() != pendingSequence) {
            return;
        }
        boolean open = pendingOpenRequest;
        pendingSequence = 0;
        pendingOpenRequest = false;
        pendingSinceNanos = 0L;
        accessState = result.granted() ? AccessState.AUTHORIZED : AccessState.DENIED;
        if (open) {
            if (result.granted()) {
                openAuthorizedScreen();
            } else {
                sendMessage("Recoil previewer denied: " + result.reason());
            }
        }
        notifyConfigScreen();
    }

    private void sendAuthorizationRequest(boolean openRequested) {
        pendingSequence = ++nextSequence;
        pendingOpenRequest = openRequested;
        pendingSinceNanos = System.nanoTime();
        accessState = AccessState.PENDING;
        try {
            Services.NETWORK.sendToServer(new RecoilPreviewAuthRequestPayload(pendingSequence, openRequested));
        } catch (RuntimeException exception) {
            pendingSequence = 0;
            pendingOpenRequest = false;
            pendingSinceNanos = 0L;
            accessState = AccessState.UNKNOWN;
            checkAttempted = false;
            if (openRequested) {
                sendMessage("Could not contact the server for previewer authorization");
            }
            Constants.LOG.warn("[ARG] Could not send the recoil previewer authorization request: {}",
                    exception.getMessage());
        }
    }

    /**
     * The only path that opens the screen. It is private so the keybind and configuration button cannot bypass the
     * server result by calling a client-side opener.
     */
    private void openAuthorizedScreen() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return;
        }
        List<Weapon> discovered = discover();
        if (discovered.isEmpty()) {
            minecraft.player.sendSystemMessage(Component.literal("[ARG] No loaded weapon definitions to preview"));
            return;
        }
        weapons = discovered;
        List<RecoilPreviewWeaponSelection.Entry> entries = new ArrayList<>(discovered.size());
        for (Weapon weapon : discovered) {
            entries.add(new RecoilPreviewWeaponSelection.Entry(weapon.identifier(), weapon.itemId()));
        }
        selection = new RecoilPreviewWeaponSelection(entries);
        selection.initialIndex(heldItemId());
        active = true;
        session = null;
        select(selection.selectedIndex());
        minecraft.gui.setScreen(new RecoilPreviewScreen());
    }

    private void applySelectionChange(RecoilPreviewWeaponSelection.Change change) {
        if (change != null && change.changed()) {
            select(change.index());
        }
    }

    /**
     * Opens the previewer only when Ctrl and Alt are held. The actual opening still requires the server result.
     *
     * @return {@code true} when the shortcut modifiers were held and a request was sent
     */
    public boolean openScreenFromShortcut() {
        if (!areShortcutModifiersDown()) {
            return false;
        }
        requestOpen();
        return true;
    }

    /** @return whether both Ctrl and Alt are currently held. */
    public static boolean areShortcutModifiersDown() {
        boolean control = InputConstants.isKeyDown(InputConstants.KEY_LCONTROL)
                || InputConstants.isKeyDown(InputConstants.KEY_RCONTROL);
        boolean alt = InputConstants.isKeyDown(InputConstants.KEY_LALT)
                || InputConstants.isKeyDown(InputConstants.KEY_RALT);
        return control && alt;
    }

    /** @return whether the server last said this player may use the previewer. */
    public boolean isAuthorizedForConfig() {
        return accessState == AccessState.AUTHORIZED;
    }

    /** @return the cached, display-only access state. */
    public AccessState accessState() {
        return accessState;
    }

    private void notifyConfigScreen() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.gui.screen() instanceof ArgConfigScreen configScreen) {
            configScreen.onPreviewAuthorizationChanged();
        }
    }

    private static void sendMessage(String text) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) {
            player.sendSystemMessage(Component.literal("[ARG] " + text));
        }
    }

    /**
     * @return whether the preview currently owns the first-person pass: its screen must really be open, so a missed
     *         cleanup can never leave the preview affecting normal gameplay
     */
    public boolean isActive() {
        return active && session != null
                && Minecraft.getInstance().gui.screen() instanceof RecoilPreviewScreen;
    }

    /** Drops every preview object; safe to call repeatedly and from the world-cleanup path. */
    public void deactivate() {
        active = false;
        session = null;
        selection = null;
        weapons = List.of();
        animationFailed = false;
        animator.reset();
    }

    /** Called when the player leaves the world: releases the selected pack and definition references. */
    public void resetForWorldChange() {
        deactivate();
        accessState = AccessState.UNKNOWN;
        pendingSequence = 0;
        pendingOpenRequest = false;
        pendingSinceNanos = 0L;
        checkAttempted = false;
    }

    /**
     * Selects one weapon and rebuilds every weapon-specific part of the preview state.
     *
     * @param index the index in {@link #weapons()}
     */
    public void select(int index) {
        if (index < 0 || index >= weapons.size()) {
            return;
        }
        Weapon weapon = weapons.get(index);
        RecoilProfile.Sustained baseline = RecoilProfile.Sustained.of(weapon.definition().sustainedFiringRecoil());
        session = new RecoilPreviewSession(baseline);
        WeaponDefinition.Aiming aiming = weapon.definition().aiming();
        session.setAimConfiguration(aiming == null ? null : aiming.animationCurve(),
                aiming == null ? 1.0 : aiming.animationSpeed());
        session.setShotIntervalSeconds(shotIntervalSeconds(weapon.definition()));
        animationFailed = false;
        animator.reset();
        try {
            animator.activate(new WeaponViewController.Owner(0, itemId(weapon)), weapon.pack(), weapon.definition(),
                    ammoCount(weapon));
        } catch (RuntimeException exception) {
            // A selected weapon with an unreadable animation document must not take the previewer (or the game) down.
            // The static model still renders; only the animated pose is unavailable.
            animationFailed = true;
            Constants.LOG.warn("[ARG] Recoil previewer could not start the animation of '{}': {}",
                    weapon.identifier(), exception.getMessage());
        }
    }

    /**
     * @param follow whether the selected weapon should follow the player's held weapon
     */
    public void setFollowHeldWeapon(boolean follow) {
        if (selection != null) {
            applySelectionChange(selection.setFollow(follow, heldItemId()));
        }
    }

    /** @return whether the preview is following the held weapon. */
    public boolean followHeldWeapon() {
        return selection != null && selection.followHeld();
    }

    /**
     * Selects a weapon manually from the list, which switches follow mode off.
     *
     * @param index the chosen index
     */
    public void selectWeaponManually(int index) {
        if (selection != null) {
            applySelectionChange(selection.selectManual(index));
        }
    }

    /** Applies a held-weapon change while follow mode is active. */
    private void updateFollowedWeapon() {
        if (selection != null) {
            applySelectionChange(selection.onHeldChanged(heldItemId()));
        }
    }


    // --- per-frame state ---

    /**
     * Advances the preview by one client tick: the session's controller, its aim transition and the selected weapon's
     * own animation controller. Called only by the preview screen, so gameplay can never tick it.
     *
     * @param deltaSeconds the time since the previous client tick
     */
    public void tick(double deltaSeconds) {
        if (!isActive() || session == null || selectedWeapon() == null) {
            return;
        }
        updateFollowedWeapon();
        if (session == null || selectedWeapon() == null) {
            return;
        }
        Weapon weapon = selectedWeapon();
        session.setShotIntervalSeconds(shotIntervalSeconds(weapon.definition()));
        int shotsBefore = session.shotsFired();
        session.advance(deltaSeconds);
        int shotsAfter = session.shotsFired();
        if (animationFailed) {
            return;
        }
        try {
            if (shotsAfter > shotsBefore) {
                // One firing clip for the tick, exactly like an accepted shot: several accepted shots in one tick can only
                // restart the same declared clip, and the clip is selected by the same animation document.
                animator.playFire(weapon.pack(), weapon.definition(), ammoCount(weapon));
            }
            animator.tick(weapon.pack(), weapon.definition(), ammoCount(weapon), deltaSeconds, MovementState.STILL,
                    session.isAiming());
        } catch (RuntimeException exception) {
            animationFailed = true;
            Constants.LOG.warn("[ARG] Recoil previewer stopped the animation of '{}': {}",
                    weapon.identifier(), exception.getMessage());
        }
    }

    /**
     * @param partialTick the frame's partial tick
     * @return the selected weapon's animated pose, or {@code null} when it declares no animation or its animation
     *         could not be started
     */
    public WeaponPose poseFor(float partialTick) {
        Weapon weapon = selectedWeapon();
        if (weapon == null || animationFailed) {
            return null;
        }
        try {
            return animator.poseFor(weapon.pack(), weapon.definition(), ammoCount(weapon), partialTick);
        } catch (RuntimeException exception) {
            animationFailed = true;
            Constants.LOG.warn("[ARG] Recoil previewer stopped the animation of '{}': {}",
                    weapon.identifier(), exception.getMessage());
            return null;
        }
    }

    // --- accessors used by the screen and renderer ---

    /** @return the discoverable weapons, in label order. */
    public List<Weapon> weapons() {
        return weapons;
    }

    /** @return the selected weapon, or {@code null} when nothing is selected. */
    public Weapon selectedWeapon() {
        int index = selectedIndex();
        return index < 0 || index >= weapons.size() ? null : weapons.get(index);
    }

    /** @return the selected index, or {@code -1}. */
    public int selectedIndex() {
        return selection == null ? -1 : selection.selectedIndex();
    }

    /** @return the selected weapon identifier, or {@code null}. */
    public String selectedIdentifier() {
        return selection == null ? null : selection.selectedIdentifier();
    }

    /** @return the entry selected in the current registry order, or {@code null}. */
    public RecoilPreviewWeaponSelection selection() {
        return selection;
    }

    /** @return a readable description of the item currently in the main hand. */
    public String heldWeaponDescription() {
        Weapon held = heldWeapon();
        if (held != null) {
            return held.displayName();
        }
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return "no player";
        }
        ItemStack stack = player.getMainHandItem();
        if (stack.isEmpty()) {
            return "empty hand";
        }
        return stack.getHoverName().getString();
    }

    /** @return the registered ARG weapon in the main hand, or {@code null} when the hand is empty or unsupported. */
    public Weapon heldWeapon() {
        String id = heldItemId();
        if (id == null) {
            return null;
        }
        for (Weapon weapon : weapons) {
            if (id.equals(weapon.itemId())) {
                return weapon;
            }
        }
        return null;
    }

    /** @return the live preview session, or {@code null} when the preview is not open. */
    public RecoilPreviewSession session() {
        return session;
    }

    /**
     * @param property the property to edit
     * @param value    the requested value
     */
    public void set(RecoilPreviewProperty property, double value) {
        if (session != null) {
            session.set(property, value);
        }
    }

    /** Restores the selected weapon's original block and clears the accumulated pose. */
    public void resetSelectedConfig() {
        if (session != null) {
            session.resetConfig();
        }
    }

    /** @param ads whether the preview should ease into the ADS stance. */
    public void setAdsMode(boolean ads) {
        if (session != null) {
            session.setAdsMode(ads);
        }
    }

    /** @return whether the preview is in the ADS stance. */
    public boolean adsMode() {
        return session != null && session.adsMode();
    }

    /**
     * Exports the live block into {@code <game directory>/weapon_data/<weapon>.json}.
     *
     * @return the export result, or a failure when nothing is selected
     */
    public RecoilPreviewExporter.Result exportSelected() {
        Weapon weapon = selectedWeapon();
        if (weapon == null || session == null) {
            return new RecoilPreviewExporter.Result(false, null, false, "Export failed: no weapon is selected");
        }
        return RecoilPreviewExporter.export(
                com.arg_studios.arg_weaponry.platform.Services.GAME_DIRECTORY.getGameDirectory(),
                weapon.identifier(), session.config());
    }

    // --- discovery and small conversions ---

    private static List<Weapon> discover() {
        List<Weapon> found = new ArrayList<>();
        for (WeaponRegistration.RegisteredWeapon registered : WeaponRegistration.registeredWeapons()) {
            if (!(registered.item() instanceof WeaponItem item) || item.definition() == null) {
                continue;
            }
            WeaponDefinition definition = item.definition();
            String identifier = definition.authoritativeId() != null
                    ? definition.authoritativeId().asString() : String.valueOf(registered.itemId());
            found.add(new Weapon(item, item.pack(), definition, new ItemStack(item), identifier));
        }
        found.sort(Comparator.comparing(Weapon::label, String.CASE_INSENSITIVE_ORDER));
        return List.copyOf(found);
    }

    private static String itemId(Weapon weapon) {
        return String.valueOf(BuiltInRegistries.ITEM.getKey(weapon.item()));
    }

    /** @return the held registered item id, or {@code null} for an empty or unsupported hand. */
    private static String heldItemId() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return null;
        }
        ItemStack held = player.getMainHandItem();
        if (!(held.getItem() instanceof WeaponItem item)) {
            return null;
        }
        return String.valueOf(BuiltInRegistries.ITEM.getKey(item));
    }

    private static int ammoCount(Weapon weapon) {
        try {
            return weapon.item().animationAmmoCount(weapon.stack());
        } catch (RuntimeException exception) {
            // Components can only be unbound before the first data load; the preview is only reachable in a world.
            return 0;
        }
    }

    private static double shotIntervalSeconds(WeaponDefinition definition) {
        Integer configured = definition.rpm();
        int rpm = configured == null || configured <= 0 ? FALLBACK_PREVIEW_RPM : configured;
        return Math.max(RecoilPreviewSession.MIN_SHOT_INTERVAL_SECONDS, WeaponFireRuntime.cooldownTicks(rpm) * 0.05);
    }
}

