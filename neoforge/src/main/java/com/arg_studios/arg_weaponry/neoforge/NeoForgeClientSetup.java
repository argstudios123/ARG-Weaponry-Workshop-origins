package com.arg_studios.arg_weaponry.neoforge;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.client.ClientWorldCleanup;
import com.arg_studios.arg_weaponry.client.WeaponClientTick;
import com.arg_studios.arg_weaponry.client.input.WeaponAimKey;
import com.arg_studios.arg_weaponry.client.input.WeaponFireInput;
import com.arg_studios.arg_weaponry.client.input.WeaponFireKey;
import com.arg_studios.arg_weaponry.client.audio.WeaponHeldLifecycle;
import com.arg_studios.arg_weaponry.client.camera.FirstPersonCamera;
import com.arg_studios.arg_weaponry.client.input.WeaponInspectKey;
import com.arg_studios.arg_weaponry.client.input.WeaponKeyCategory;
import com.arg_studios.arg_weaponry.client.input.WeaponFireModeKey;
import com.arg_studios.arg_weaponry.client.input.WeaponReloadKey;
import com.arg_studios.arg_weaponry.client.display.editor.DisplayEditorKey;
import com.arg_studios.arg_weaponry.client.hud.editor.WeaponHudEditorKey;
import com.arg_studios.arg_weaponry.client.recoil.preview.RecoilPreview;
import com.arg_studios.arg_weaponry.client.render.WeaponRenderer;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * NeoForge client-only setup.
 *
 * <p>This class is only loaded when the game runs as a client, so no client-only type is touched on a
 * dedicated server. It registers the resource-reload hook that invalidates the weapon render caches and the
 * animation resource cache, mirroring the Fabric client entry point.</p>
 */
public final class NeoForgeClientSetup {

    /** Identifier of the reload listener, so other mods can order against it. */
    public static final Identifier RELOAD_LISTENER_ID =
            Identifier.fromNamespaceAndPath(Constants.MOD_ID, "weapon_render_caches");

    /** In-game sustained-recoil previewer; both loaders build the binding from the shared shortcut key. */
    private static final KeyMapping RECOIL_PREVIEW_KEY = new KeyMapping("key.arg_weaponry.recoil_preview",
            RecoilPreview.SHORTCUT_KEY, WeaponKeyCategory.CATEGORY);

    private NeoForgeClientSetup() {
    }

    /**
     * Subscribes the client reload listener and, when the development tester is enabled, its key binding.
     *
     * @param modEventBus the mod event bus of this mod
     */
    public static void register(IEventBus modEventBus) {
        modEventBus.addListener(NeoForgeClientSetup::onAddReloadListeners);
        NeoForge.EVENT_BUS.addListener(NeoForgeClientSetup::onLoggingOut);
        modEventBus.addListener(NeoForgeClientSetup::onRegisterKeyMappings);
        NeoForge.EVENT_BUS.addListener(NeoForgeClientSetup::onClientTick);
        // Bullet-hole decals are world-space geometry; they are submitted once per frame from the same event other
        // world renderers use, never from an entity renderer.
        NeoForge.EVENT_BUS.addListener(NeoForgeClientSetup::onSubmitCustomGeometry);
    }

    private static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        // The mod's own category is registered before the bindings that use it. NeoForge replaced
        // KeyMapping.Category.register(Identifier) with this event so it can order modded categories after the vanilla
        // ones; Fabric needs no equivalent call, its key-mapping API appends the bindings directly.
        event.registerCategory(WeaponKeyCategory.CATEGORY);
        event.register(WeaponReloadKey.KEY);
        event.register(WeaponFireModeKey.KEY);
        event.register(WeaponInspectKey.KEY);
        // The two dedicated combat bindings: fire on the left button and aim on the right, both under the mod's own
        // category and both rebindable. Vanilla's attack and use actions are suppressed by the shared client mixins while a
        // weapon is held, so one click can never be processed by two paths.
        event.register(WeaponFireKey.KEY);
        event.register(WeaponAimKey.KEY);
        // The previewer binding is always registered: the tool only takes over while its own screen is open.
        event.register(RECOIL_PREVIEW_KEY);
        event.register(DisplayEditorKey.KEY);
        event.register(WeaponHudEditorKey.KEY);
        event.register(WeaponHudEditorKey.PAN_KEY);
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        WeaponReloadKey.handleQueuedPresses();
        WeaponFireModeKey.handleQueuedPresses();
        WeaponFireInput.clientTick(net.minecraft.client.Minecraft.getInstance());
        WeaponInspectKey.handleQueuedPresses();
        WeaponHeldLifecycle.clientTick(net.minecraft.client.Minecraft.getInstance());
        FirstPersonCamera.clientTick(net.minecraft.client.Minecraft.getInstance());
        // [DrawHolster hook] The equip state machine runs before the shared tick, so its clip is already playing when the
        // animation controller advances.
        com.arg_studios.arg_weaponry.weapon.equip.DrawHolsterManager.clientTick(
                net.minecraft.client.Minecraft.getInstance());
        // The shared tick: held-weapon animation timelines, the camera-bone transform, the aim transition, recoil recovery
        // and the fire key's edges. Fabric calls the same method from its own client tick.
        WeaponClientTick.tick(net.minecraft.client.Minecraft.getInstance());
        while (RECOIL_PREVIEW_KEY.consumeClick()) {
            RecoilPreview.instance().openScreenFromShortcut();
        }
        DisplayEditorKey.handleQueuedPresses();
        WeaponHudEditorKey.handleQueuedPresses();
    }

    /**
     * Submits the visible bullet-hole decals into the level's custom-geometry phase.
     *
     * @param event the level custom-geometry event
     */
    private static void onSubmitCustomGeometry(SubmitCustomGeometryEvent event) {
        com.arg_studios.arg_weaponry.client.bulletholes.BulletHoleDecals.submit(event.getLevelRenderState(),
                event.getSubmitNodeCollector(), event.getPoseStack());
    }

    /**
     * Forgets the client-side firing state when leaving a world.
     *
     * @param event the disconnect event
     */
    private static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientWorldCleanup.onWorldUnload();
    }

    private static void onAddReloadListeners(AddClientReloadListenersEvent event) {
        event.addListener(RELOAD_LISTENER_ID, new ResourceManagerReloadListener() {
            @Override
            public void onResourceManagerReload(ResourceManager resourceManager) {
                // Single shared entry point: it also clears the animation cache and resets development playback.
                WeaponRenderer.invalidateCaches();
            }
        });
    }
}
