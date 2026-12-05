package com.arg_studios.arg_weaponry.client.bullettrails;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.weapon.bullettrails.BulletTrailDefaults;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Texture and render-type resolution for bullet trails.
 *
 * <p>A pack's texture is used when the resource manager actually has it. A missing or unusable one falls back to the tracer
 * ARG always ships, and a client whose own default is missing draws nothing instead of the missing-texture checkerboard.
 * Every lookup is cached because it happens per trail, and the cache is dropped on a resource reload.</p>
 *
 * <p>The render type is the emissive translucent entity type: the streak is drawn unlit, which is what makes a tracer read
 * as bright even at night or in a dark cave, with the vertex alpha doing the fading.</p>
 */
public final class BulletTrailTextures {

    private static final Map<Identifier, Optional<Identifier>> RESOLVED = new ConcurrentHashMap<>();
    private static final Map<Identifier, RenderType> RENDER_TYPES = new ConcurrentHashMap<>();
    private static final Set<Identifier> WARNED = ConcurrentHashMap.newKeySet();

    /** Whether the backend exposes vanilla's emissive entity render type; probed once, then reused. */
    private static volatile boolean EMISSIVE_AVAILABLE = true;

    private BulletTrailTextures() {
    }

    /**
     * Resolves a configured texture identifier.
     *
     * @param requested the configured value, for example {@code my_pack:textures/effects/tracers/blue.png}
     * @return an existing texture identifier, or {@code null} when even the built-in default is missing
     */
    public static Identifier resolve(String requested) {
        Identifier identifier = requested == null || requested.isBlank() ? null : Identifier.tryParse(requested);
        return RESOLVED.computeIfAbsent(identifier == null ? fallback() : identifier,
                BulletTrailTextures::resolveUncached).orElse(null);
    }

    private static Identifier fallback() {
        Identifier fallback = Identifier.tryParse(BulletTrailDefaults.TEXTURE);
        return fallback == null ? Identifier.fromNamespaceAndPath("minecraft", "missingno") : fallback;
    }

    private static Optional<Identifier> resolveUncached(Identifier requested) {
        if (exists(requested)) {
            return Optional.of(requested);
        }
        Identifier fallback = fallback();
        if (!fallback.equals(requested)) {
            if (WARNED.add(requested)) {
                Constants.LOG.warn("[ARG] Bullet-trail texture '{}' is missing; the built-in tracer is used", requested);
            }
            if (exists(fallback)) {
                return Optional.of(fallback);
            }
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
     * @return the cached render type for it
     */
    public static RenderType renderType(Identifier texture) {
        return RENDER_TYPES.computeIfAbsent(texture, BulletTrailTextures::createRenderType);
    }

    /**
     * Builds the material of one tracer texture.
     *
     * <p>The preferred type is vanilla's emissive translucent entity type. It is a plain {@code RenderType} built from a
     * public {@code RenderPipeline}, so the tracer is drawn as light rather than as a lit surface - visible in a cave, at
     * night and in daylight - and every pipeline that understands vanilla render types (Iris included) maps it like any
     * other entity type. No custom shader, framebuffer, blend state or post-processing is involved.</p>
     *
     * <p>If that type cannot be created on this backend the method degrades to the translucent entity type that the
     * bullet-hole decals already use, with full-bright vertices: the tracer then loses its emissive shading but stays
     * visible and correctly depth-tested, because the vertices already carry full-bright light.</p>
     *
     * @param texture a resolved, existing texture
     * @return the render type for that texture
     */
    private static RenderType createRenderType(Identifier texture) {
        if (EMISSIVE_AVAILABLE) {
            try {
                return RenderTypes.entityTranslucentEmissive(texture);
            } catch (RuntimeException | LinkageError | AssertionError exception) {
                EMISSIVE_AVAILABLE = false;
                Constants.LOG.warn("[ARG] The emissive bullet-trail render type is unavailable ({}); the translucent "
                        + "full-bright type is used instead", exception.toString());
            }
        }
        return RenderTypes.entityTranslucent(texture, false);
    }

    /** Drops every resolved texture and render type; called on a resource reload and when leaving a world. */
    public static void clear() {
        RESOLVED.clear();
        RENDER_TYPES.clear();
    }
}
