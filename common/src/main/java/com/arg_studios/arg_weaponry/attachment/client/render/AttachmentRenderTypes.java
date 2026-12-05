package com.arg_studios.arg_weaponry.attachment.client.render;

import com.arg_studios.arg_weaponry.Constants;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;

/**
 * The two pipelines attachment geometry is drawn with, resolved once per texture.
 *
 * <p>It mirrors {@code WeaponRenderTypes}: the mod never builds a pipeline of its own, it asks a vanilla factory and
 * memoizes the result, so a rendering mod that replaces the entity pipelines keeps working and Iris maps one texture to
 * one render type instead of one per frame.</p>
 *
 * <ul>
 *   <li>{@link #body} - the attachment's own atlas, {@code entity_cutout}, exactly what the weapon body uses. An
 *   attachment is weapon geometry and is shaded the same way.</li>
 *   <li>{@link #overlay} - a translucent, depth-tested, depth-writing entity pipeline. This is what the configured scope
 *   texture is drawn with: it has to blend, and it has to take part in depth testing so the overlay cube in front of it
 *   hides it where it overlaps.</li>
 *   <li>{@link #glow} - the same translucent blending, but <em>emissive</em>: a reticle that declares {@code "glow": true}
 *   is light, not lit artwork. It samples no lightmap, writes no depth and is drawn after the optic (see
 *   {@link ReticleGlow}), so a red dot stays bright in a dark room and cannot be composited over by the glass.</li>
 * </ul>
 */
public final class AttachmentRenderTypes {

    private static final Map<Identifier, RenderType> BODY = new HashMap<>();
    private static final Map<Identifier, RenderType> OVERLAY = new HashMap<>();
    private static final Map<Identifier, RenderType> GLOW = new HashMap<>();

    private AttachmentRenderTypes() {
    }

    /**
     * @param texture the attachment atlas
     * @return the cutout pipeline used for attachment geometry
     */
    public static RenderType body(Identifier texture) {
        synchronized (BODY) {
            return BODY.computeIfAbsent(texture, key -> RenderTypes.entityCutout(key));
        }
    }

    /**
     * @param texture the configured scope texture
     * @return the translucent pipeline used for a scope overlay quad
     */
    public static RenderType overlay(Identifier texture) {
        synchronized (OVERLAY) {
            RenderType cached = OVERLAY.get(texture);
            if (cached != null) {
                return cached;
            }
            RenderType resolved;
            try {
                resolved = RenderTypes.entityTranslucent(texture);
            } catch (RuntimeException e) {
                // A backend that cannot build the translucent entity type still has to draw something rather than crash
                // the frame; the finding is reported once per texture.
                Constants.LOG.warn("[ARG] The translucent pipeline for the scope texture '{}' could not be created ({});"
                        + " the cutout pipeline is used instead", texture, e.getMessage());
                resolved = RenderTypes.entityCutout(texture);
            }
            OVERLAY.put(texture, resolved);
            return resolved;
        }
    }

    /**
     * @param texture the configured reticle texture
     * @return the emissive translucent pipeline used for a reticle that declares {@code "glow": true}
     */
    public static RenderType glow(Identifier texture) {
        synchronized (GLOW) {
            RenderType cached = GLOW.get(texture);
            if (cached != null) {
                return cached;
            }
            RenderType resolved;
            try {
                // The vanilla emissive entity type: translucent blending, EMISSIVE, no lightmap and no depth write. A
                // backend without it still gets the ordinary translucent overlay rather than a missing reticle.
                resolved = RenderTypes.entityTranslucentEmissive(texture);
            } catch (RuntimeException e) {
                Constants.LOG.warn("[ARG] The emissive pipeline for the reticle texture '{}' could not be created ({});"
                        + " the ordinary translucent overlay pipeline is used instead", texture, e.getMessage());
                resolved = overlay(texture);
            }
            GLOW.put(texture, resolved);
            return resolved;
        }
    }

    /** Drops every resolved pipeline; called on a resource reload, together with the texture caches. */
    public static void invalidate() {
        synchronized (BODY) {
            BODY.clear();
        }
        synchronized (OVERLAY) {
            OVERLAY.clear();
        }
        synchronized (GLOW) {
            GLOW.clear();
        }
    }

    /** @return the number of memoized body pipelines, for diagnostics. */
    public static int bodyCount() {
        synchronized (BODY) {
            return BODY.size();
        }
    }

    /** @return the number of memoized overlay pipelines, for diagnostics. */
    public static int overlayCount() {
        synchronized (OVERLAY) {
            return OVERLAY.size();
        }
    }

    /** @return the number of memoized glow pipelines, for diagnostics. */
    public static int glowCount() {
        synchronized (GLOW) {
            return GLOW.size();
        }
    }
}
