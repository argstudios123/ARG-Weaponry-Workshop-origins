package com.arg_studios.arg_weaponry.client.bulletholes;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.mixin.client.RenderTypeInvoker;
import com.arg_studios.arg_weaponry.weapon.bulletholes.BulletHoleDefaults;
import com.arg_studios.arg_weaponry.weapon.bulletholes.BulletHoleDepthLayers;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.LayeringTransform;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Texture and render-type resolution for bullet-hole decals.
 *
 * <p>A requested texture is used when it exists in the current resource manager. A missing texture falls back to the
 * built-in default once, and a missing default skips the decal instead of drawing the missing-texture checkerboard. The
 * resolved identifiers and the {@link RenderType} instances are cached, because both are looked up per frame.</p>
 *
 * <p>Bullet holes use a normal vanilla {@link RenderType} built from the public
 * {@link RenderPipelines#ENTITY_TRANSLUCENT} pipeline. It uses the same blending, lightmap, overlay and OIT set as
 * {@link RenderTypes#entityTranslucent(Identifier)}, but adds a vanilla layering transform. Every depth layer receives its
 * own transform, so overlapping decals do not share one rendering layer: layer zero uses the standard
 * {@link LayeringTransform#VIEW_OFFSET_Z_LAYERING} bias and each next layer gets a slightly larger bias. That view-space
 * depth bias is the z-fighting fix; the per-decal geometric offset remains the independent fallback. If the accessor for
 * vanilla's package-private render-type factory is unavailable, the code falls back to
 * {@link RenderTypes#entityTranslucent(Identifier, boolean)} so a missing optimisation never removes the feature.</p>
 */
public final class BulletHoleTextures {

    private static final String BUILT_IN_DEFAULT = BulletHoleDefaults.DEFAULT_TEXTURE;

    private static final Map<Identifier, Optional<Identifier>> RESOLVED = new ConcurrentHashMap<>();
    private static final Map<TextureLayer, RenderType> RENDER_TYPES = new ConcurrentHashMap<>();
    private static final Map<Integer, LayeringTransform> LAYERING = new ConcurrentHashMap<>();
    private static final Set<Identifier> WARNED = ConcurrentHashMap.newKeySet();
    private static volatile boolean LAYERED_RENDER_TYPE_AVAILABLE = true;

    /** One render type per texture and depth layer, so every layer has its own view-space bias. */
    private record TextureLayer(Identifier texture, int layer) {
    }

    private BulletHoleTextures() {
    }

    /**
     * Resolves a configured texture identifier.
     *
     * @param requested the configured value, for example {@code arg_weaponry:textures/bullet_holes/wood.png}
     * @return an existing texture identifier, or {@code null} when even the built-in default is missing
     */
    public static Identifier resolve(String requested) {
        if (requested == null || requested.isBlank()) {
            return resolveIdentifier(null);
        }
        Identifier identifier = Identifier.tryParse(requested);
        return resolveIdentifier(identifier);
    }

    private static Identifier resolveIdentifier(Identifier requested) {
        if (requested == null) {
            Identifier fallback = Identifier.tryParse(BUILT_IN_DEFAULT);
            return fallback != null && exists(fallback) ? fallback : null;
        }
        Optional<Identifier> cached = RESOLVED.computeIfAbsent(requested, BulletHoleTextures::resolveUncached);
        return cached.orElse(null);
    }

    private static Optional<Identifier> resolveUncached(Identifier requested) {
        if (exists(requested)) {
            return Optional.of(requested);
        }
        if (WARNED.add(requested)) {
            Constants.LOG.warn("[ARG] Bullet-hole texture '{}' is missing; the built-in default is used", requested);
        }
        Identifier fallback = Identifier.tryParse(BUILT_IN_DEFAULT);
        if (fallback != null && !fallback.equals(requested) && exists(fallback)) {
            return Optional.of(fallback);
        }
        return Optional.empty();
    }

    private static boolean exists(Identifier texture) {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.getResourceManager() != null
                && minecraft.getResourceManager().getResource(texture).isPresent();
    }

    /**
     * @param texture a resolved, existing texture
     * @return the cached layer-zero render type for it
     */
    public static RenderType renderType(Identifier texture) {
        return renderType(texture, 0);
    }

    /**
     * @param texture    a resolved, existing texture
     * @param depthLayer the decal's stored depth layer
     * @return the cached render type for that texture and layer
     */
    public static RenderType renderType(Identifier texture, int depthLayer) {
        int layer = Math.max(0, Math.min(BulletHoleDepthLayers.MAX_LAYERS - 1, depthLayer));
        return RENDER_TYPES.computeIfAbsent(new TextureLayer(texture, layer),
                BulletHoleTextures::createRenderType);
    }

    private static RenderType createRenderType(TextureLayer key) {
        if (LAYERED_RENDER_TYPE_AVAILABLE) {
            try {
                RenderSetup setup = RenderSetup.builder(RenderPipelines.ENTITY_TRANSLUCENT)
                        .setOitPipelines(RenderPipelines.OIT_ENTITY)
                        .withTexture("Sampler0", key.texture())
                        .useLightmap()
                        .useOverlay()
                        .sortOnUpload()
                        .setLayeringTransform(layering(key.layer()))
                        .setOutline(RenderSetup.OutlineProperty.NONE)
                        .createRenderSetup();
                return RenderTypeInvoker.argWeaponry$create(
                        "arg_weaponry_bullet_hole_layer_" + key.layer(), setup);
            } catch (RuntimeException | LinkageError | AssertionError exception) {
                LAYERED_RENDER_TYPE_AVAILABLE = false;
                Constants.LOG.warn("[ARG] The layered bullet-hole render type could not be created ({}); "
                        + "falling back to the vanilla translucent entity type", exception.toString());
            }
        }
        // affectsOutline=false: decals must not make their supporting block glow when the block is outlined.
        return RenderTypes.entityTranslucent(key.texture(), false);
    }

    private static LayeringTransform layering(int layer) {
        return LAYERING.computeIfAbsent(layer, value -> new LayeringTransform(
                "arg_weaponry_bullet_hole_layer_" + value,
                matrix -> RenderSystem.getProjectionType()
                        .applyLayeringTransform(matrix, BulletHoleDepthLayers.biasFor(value))));
    }

    /** Drops every resolved texture and render type; called on a resource reload and when leaving a world. */
    public static void clear() {
        RESOLVED.clear();
        RENDER_TYPES.clear();
        LAYERING.clear();
    }
}
