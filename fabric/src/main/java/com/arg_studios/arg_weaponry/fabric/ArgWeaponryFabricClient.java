package com.arg_studios.arg_weaponry.fabric;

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
import com.arg_studios.arg_weaponry.fabric.network.FabricWeaponNetworking;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;



public final class ArgWeaponryFabricClient implements ClientModInitializer {

    /** Identifier of the reload listener, so other mods can order against it. */
    public static final Identifier RELOAD_LISTENER_ID =
            Identifier.fromNamespaceAndPath(Constants.MOD_ID, "weapon_render_caches");


    /** In-game sustained-recoil previewer; both loaders build the binding from the shared shortcut key. */
    private static final KeyMapping RECOIL_PREVIEW_KEY = new KeyMapping("key.arg_weaponry.recoil_preview",
            RecoilPreview.SHORTCUT_KEY, WeaponKeyCategory.CATEGORY);

    @Override
    public void onInitializeClient() {
        // Which optional client renderers are installed, for the log and for bug reports. The probe for each one is only
        // registered when that mod is present, so no Iris, Sodium or Distant Horizons class is ever resolved without it.
        com.arg_studios.arg_weaponry.fabric.compat.FabricRendererCompat.register();
        // [render_optimization] The whole feature lives in the 'optimization' packages; this one call loads its settings and
        // registers the Sodium/Iris bridges only when those mods are present. Removing this line turns the feature off.
        com.arg_studios.arg_weaponry.fabric.optimization.FabricRenderOptimization.register();

        // Fabric API 0.160+ moved reload listeners to the versioned ResourceLoader: its
        // ResourceManagerHelper/PackType API is deprecated. The listener id is the same one other mods can
        // order against, and the callback still runs on the client resource-reload thread.
        ResourceLoader.get(PackType.CLIENT_RESOURCES)
                .registerReloadListener(RELOAD_LISTENER_ID, new WeaponCacheReloadListener());

        // One client provider per ARG-managed particle type. The type list was filled during common initialisation, before
        // the particle registry closed, and each type's native particles/<id>.json supplies its sprites.
        registerEnvironmentalParticleProviders();

        // Client half of the weapon handshake and firing: the receiver that answers the server's manifest, the
        // receiver that animates accepted shots, and the reset of every world-scoped client object between worlds.
        FabricWeaponNetworking.registerClient();
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ClientWorldCleanup.onWorldUnload());

        // Bullet-hole decals are world-space geometry. Fabric's collect-submits phase exposes the same level render
        // state, submit collector and pose stack the NeoForge custom-geometry event does, so both loaders call the same
        // shared renderer.
        net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents.COLLECT_SUBMITS.register(context -> {
            com.arg_studios.arg_weaponry.client.bulletholes.BulletHoleDecals.submit(context.levelState(),
                    context.submitNodeCollector(), context.poseStack());
            // Bullet trails are world-space geometry too, and they use the very same submit phase.
            com.arg_studios.arg_weaponry.client.bullettrails.BulletTrails.submit(context.levelState(),
                    context.submitNodeCollector(), context.poseStack());
        });

        // Firing and aiming get their own rebindable bindings under the ARG Weaponry category. Firing drives the existing
        // 10Q trigger protocol (press, hold and release), aiming is hold-to-aim; vanilla's attack and use actions are
        // suppressed by the shared client mixins while a weapon is held, so a click is never processed twice.
        KeyMappingHelper.registerKeyMapping(WeaponFireKey.KEY);
        KeyMappingHelper.registerKeyMapping(WeaponAimKey.KEY);

        // The sustained-recoil previewer is a developer view but has no gameplay effect unless its own screen is open, so
        // its binding is always present and both loaders register the same shortcut.
        KeyMappingHelper.registerKeyMapping(RECOIL_PREVIEW_KEY);
        // The weapon display editor uses the same pattern: its own rebindable binding, Ctrl+Alt gated, and the editor still
        // checks the server's authorization before it opens.
        KeyMappingHelper.registerKeyMapping(DisplayEditorKey.KEY);
        KeyMappingHelper.registerKeyMapping(WeaponHudEditorKey.KEY);
        KeyMappingHelper.registerKeyMapping(WeaponHudEditorKey.PAN_KEY);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (RECOIL_PREVIEW_KEY.consumeClick()) {
                RecoilPreview.instance().openScreenFromShortcut();
            }
            DisplayEditorKey.handleQueuedPresses();
            WeaponHudEditorKey.handleQueuedPresses();
        });

        // Reloading input: the R binding is always registered, and its queued presses are drained once per
        // client tick so holding the key cannot repeat a request.
        KeyMappingHelper.registerKeyMapping(WeaponReloadKey.KEY);
        ClientTickEvents.END_CLIENT_TICK.register(client -> WeaponReloadKey.handleQueuedPresses());

        // Firing-mode selection: B cycles the held weapon's authored firing modes. The queued presses are drained once
        // per client tick, and the trigger safety net runs every tick so a lost input never leaves a weapon firing.
        KeyMappingHelper.registerKeyMapping(WeaponFireModeKey.KEY);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            WeaponFireModeKey.handleQueuedPresses();
            WeaponFireInput.clientTick(client);
        });

        // Inspection (I) and the weapon lifecycle that the draw/holster sounds hang off, plus the camera-animation
        // staleness check. None of these touch the reload (R), fire-mode (B) or animation-tester bindings.
        KeyMappingHelper.registerKeyMapping(WeaponInspectKey.KEY);
        // [Attachment hook] The attachment screen's five bindings, in the mod's own key category, plus the drain of the
        // open key once per client tick. The four in-screen controls are resolved by the screen through
        // KeyMapping#matches, so a rebind is honoured without the screen knowing a key code.
        for (KeyMapping attachmentBinding
                : com.arg_studios.arg_weaponry.attachment.client.input.AttachmentKeys.all()) {
            KeyMappingHelper.registerKeyMapping(attachmentBinding);
        }
        ClientTickEvents.END_CLIENT_TICK.register(client ->
                com.arg_studios.arg_weaponry.attachment.client.AttachmentClient.handleQueuedPresses());
        // [Scope zoom hook] The zoom-cycle key is registered next to the attachment bindings and drained by the same tick
        // hook above, so both loaders wire it identically.
        KeyMappingHelper.registerKeyMapping(
                com.arg_studios.arg_weaponry.attachment.client.input.ScopeZoomKey.KEY);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            WeaponInspectKey.handleQueuedPresses();
            WeaponHeldLifecycle.clientTick(client);
            FirstPersonCamera.clientTick(client);
            // [DrawHolster hook] The equip state machine runs before the shared tick, so its clip is already playing when the
            // animation controller advances.
            com.arg_studios.arg_weaponry.weapon.equip.DrawHolsterManager.clientTick(client);
            // The shared tick: held-weapon animation timelines, the camera-bone transform, the aim transition, recoil
            // recovery and the fire key's edges. Both loaders call this same method, in the same order.
            WeaponClientTick.tick(client);
        });

    }

    /**
     * Registers the shared client provider for every ARG-managed particle type.
     *
     * <p>Fabric's provider registry accepts a {@code PendingParticleProvider}, so the provider is built per type once the
     * type's native sprite list has been read. A pack therefore needs no provider, class or registry entry of its own.</p>
     */
    private static void registerEnvironmentalParticleProviders() {
        for (com.arg_studios.arg_weaponry.weapon.effects.EnvironmentalParticleType type
                : com.arg_studios.arg_weaponry.weapon.effects.EnvironmentalParticleRegistry.types().values()) {
            net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry.getInstance().register(type,
                    spriteSet -> new com.arg_studios.arg_weaponry.client.effects.EnvironmentalParticleProvider(
                            spriteSet));
        }
    }

    /**
     * Drops the parsed model, display, texture and animation caches whenever client resources are reloaded.
     *
     * <p>Content packs are read from their own directory rather than through the vanilla resource
     * manager, so this listener is the single point at which edited pack files are picked up.</p>
     *
     * <p>It implements vanilla's {@link ResourceManagerReloadListener} rather than the retired Fabric
     * {@code SimpleSynchronousResourceReloadListener}: the identifier now comes from
     * {@link ResourceLoader#registerReloadListener(Identifier, net.minecraft.server.packs.resources.PreparableReloadListener)},
     * which is the supported API in Fabric API 0.160+.</p>
     */
    private static final class WeaponCacheReloadListener
            implements net.minecraft.server.packs.resources.ResourceManagerReloadListener {

        @Override
        public void onResourceManagerReload(ResourceManager resourceManager) {
            // Single shared entry point: it also clears the animation cache and resets development playback.
            WeaponRenderer.invalidateCaches();
            // Effect documents are read from the content packs rather than the vanilla resource manager, so the reload
            // listener is also the moment edited effect JSON is picked up. New particle identifiers still need a restart.
            com.arg_studios.arg_weaponry.ArgWeaponry.reloadEnvironmentalEffects();
            com.arg_studios.arg_weaponry.client.effects.EnvironmentalEffectClient.onResourceReload();
            // The attachment interface's bundled face lives in a glyph atlas texture, and a reload replaces every texture:
            // drop it so the next frame rebuilds it against the new texture manager.
            com.arg_studios.arg_weaponry.attachment.client.gui.font.AttachmentFonts.invalidate();
        }
    }

}