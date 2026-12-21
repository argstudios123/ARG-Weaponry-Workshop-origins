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
        // The display editor's and the attachment screen's preview panels. On Fabric the same two renderers are added by a
        // GuiRenderer mixin; NeoForge patches GuiRenderer to take its renderers from this event instead, so this is the
        // supported path there and the mixin is not loaded at all. Without it the NeoForge client fails to start.
        modEventBus.addListener(NeoForgeClientSetup::onRegisterPictureInPictureRenderers);
        // Which optional client renderers are installed, for the log and for bug reports. The probe for each one is only
        // registered when that mod is present, so no Iris, Sodium or Distant Horizons class is ever resolved without it.
        com.arg_studios.arg_weaponry.neoforge.compat.NeoForgeRendererCompat.register();
        // [render_optimization] The whole feature lives in the 'optimization' packages; this one call loads its settings and
        // registers the Sodium/Iris bridges only when those mods are present. Removing this line turns the feature off.
        com.arg_studios.arg_weaponry.neoforge.optimization.NeoForgeRenderOptimization.register();
        // One client provider per ARG-managed particle type; the type list was filled during common initialisation.
        modEventBus.addListener(NeoForgeClientSetup::onRegisterParticleProviders);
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
        // [Attachment hook] The attachment screen's five bindings, registered under the same category. The screen
        // resolves its four in-screen controls through KeyMapping#matches, so rebinding them works.
        for (KeyMapping attachmentBinding
                : com.arg_studios.arg_weaponry.attachment.client.input.AttachmentKeys.all()) {
            event.register(attachmentBinding);
        }
        // [Scope zoom hook] The zoom-cycle key, in the same category and drained by the shared attachment tick hook.
        event.register(com.arg_studios.arg_weaponry.attachment.client.input.ScopeZoomKey.KEY);
    }

    /**
     * Registers the two picture-in-picture renderers the mod's screens draw their isolated previews with.
     *
     * <p>NeoForge patches {@code GuiRenderer} to build its renderer pools from this event's registrations rather than from
     * the vanilla constructor list, which is why the Fabric-only {@code GuiRendererMixin} cannot be used here. The renderers
     * themselves are the same classes on both loaders.</p>
     *
     * @param event the picture-in-picture registration event, fired once on the client
     */
    private static void onRegisterPictureInPictureRenderers(
            net.neoforged.neoforge.client.event.RegisterPictureInPictureRenderersEvent event) {
        event.register(com.arg_studios.arg_weaponry.client.display.editor.preview.DisplayPreviewState.class,
                com.arg_studios.arg_weaponry.client.display.editor.preview.DisplayPreviewRenderer::new);
        event.register(
                com.arg_studios.arg_weaponry.attachment.client.gui.preview.AttachmentPreviewState.class,
                com.arg_studios.arg_weaponry.attachment.client.gui.preview.AttachmentPreviewRenderer::new);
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
        com.arg_studios.arg_weaponry.attachment.client.AttachmentClient.handleQueuedPresses();
    }

    /**
     * Submits the visible bullet-hole decals into the level's custom-geometry phase.
     *
     * @param event the level custom-geometry event
     */
    private static void onSubmitCustomGeometry(SubmitCustomGeometryEvent event) {
        com.arg_studios.arg_weaponry.client.bulletholes.BulletHoleDecals.submit(event.getLevelRenderState(),
                event.getSubmitNodeCollector(), event.getPoseStack());
        // Bullet trails share the phase: one collector, one pose stack, no second render event.
        com.arg_studios.arg_weaponry.client.bullettrails.BulletTrails.submit(event.getLevelRenderState(),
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
                // Effect documents are read from the content packs rather than the vanilla resource manager, so the reload
                // listener is also the moment edited effect JSON is picked up. New identifiers still need a restart.
                com.arg_studios.arg_weaponry.ArgWeaponry.reloadEnvironmentalEffects();
                com.arg_studios.arg_weaponry.client.effects.EnvironmentalEffectClient.onResourceReload();
            // The attachment interface's bundled face lives in a glyph atlas texture, and a reload replaces every texture:
            // drop it so the next frame rebuilds it against the new texture manager.
            com.arg_studios.arg_weaponry.attachment.client.gui.font.AttachmentFonts.invalidate();
            }
        });
    }

    /**
     * Registers the shared client provider for every ARG-managed particle type.
     *
     * @param event the provider-registration event, fired once on the client
     */
    private static void onRegisterParticleProviders(
            net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent event) {
        for (com.arg_studios.arg_weaponry.weapon.effects.EnvironmentalParticleType type
                : com.arg_studios.arg_weaponry.weapon.effects.EnvironmentalParticleRegistry.types().values()) {
            event.registerSpriteSet(type,
                    com.arg_studios.arg_weaponry.client.effects.EnvironmentalParticleProvider::new);
        }
    }
}
