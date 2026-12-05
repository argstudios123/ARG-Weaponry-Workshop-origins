package com.arg_studios.arg_weaponry.attachment.client.render;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.definition.feature.BoneOverlayFeature;
import com.arg_studios.arg_weaponry.attachment.definition.feature.ScopeViewFeature;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.client.render.WeaponTextureCache;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.pack.ContentPackResources;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import net.minecraft.resources.Identifier;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Resolves the two textures an attachment can draw with, through the existing upload cache.
 *
 * <p>No second texture pipeline: {@link WeaponTextureCache} already uploads a content-pack PNG into a
 * {@code DynamicTexture}, remembers the upload and replaces it on a reload, so attachments use it and inherit that
 * behaviour (including its remembered misses). This class only turns a definition into the resource identifier the cache
 * expects.</p>
 *
 * <h2>Two spellings of a texture path</h2>
 * <p>{@code attachment_texture}, {@code scope_overlay_texture} and {@code reticle_overlay} may be written the way a
 * Minecraft texture reference is written ({@code arg_pack:textures/gui/overlay}) or the way the file actually sits in the
 * pack ({@code textures/gui/overlay.png}). Both resolve to the same file: an identifier without a namespace is resolved
 * inside the attachment's own namespace, a leading {@code textures/} is removed (the cache adds it back), and the cache
 * already tolerates a trailing {@code .png}.</p>
 */
public final class AttachmentTextures {

    /** Reported once per identifier, so a broken pack cannot flood the log per frame. */
    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    private AttachmentTextures() {
    }

    /**
     * @param registry the current registry
     * @param id       an installed attachment id
     * @return the uploaded texture of that attachment, or {@code null} when it cannot be resolved
     */
    public static Identifier model(AttachmentRegistry registry, ResourceId id) {
        if (registry == null || id == null) {
            return null;
        }
        AttachmentDefinition definition = registry.find(id).orElse(null);
        if (definition == null) {
            return null;
        }
        return textureOf(registry, definition, definition.texture());
    }

    /**
     * @param registry  the current registry
     * @param id        an installed attachment id
     * @param feature   any bone overlay feature of that attachment
     * @return the uploaded overlay texture, or {@code null} when the configured value cannot be resolved
     */
    public static Identifier overlay(AttachmentRegistry registry, ResourceId id, BoneOverlayFeature feature) {
        if (registry == null || id == null || feature == null) {
            return null;
        }
        AttachmentDefinition definition = registry.find(id).orElse(null);
        if (definition == null) {
            return null;
        }
        ResourceId resolved = resolve(definition, feature.overlayTexture());
        if (resolved == null) {
            return null;
        }
        return textureOf(registry, definition, resolved);
    }

    /**
     * @param registry  the current registry
     * @param id        an installed attachment id
     * @param feature   its {@code scope_view} feature
     * @return the uploaded overlay texture, or {@code null} when the configured value cannot be resolved
     */
    public static Identifier scopeOverlay(AttachmentRegistry registry, ResourceId id, ScopeViewFeature feature) {
        return overlay(registry, id, feature);
    }

    private static Identifier textureOf(AttachmentRegistry registry, AttachmentDefinition definition, ResourceId id) {
        if (id == null) {
            return null;
        }
        ContentPack pack = registry.packOf(definition.id());
        if (pack == null) {
            return null;
        }
        return WeaponTextureCache.instance().get(pack, id);
    }

    /**
     * Turns a configured texture value into a resource identifier.
     *
     * @param definition the definition the value belongs to
     * @param raw        the value as written, may be {@code null}
     * @return the identifier, or {@code null} when the value is not usable (reported once)
     */
    public static ResourceId resolve(AttachmentDefinition definition, String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.trim();
        String namespace = definition.id().namespace();
        String path = value;
        int separator = value.indexOf(':');
        if (separator >= 0) {
            namespace = value.substring(0, separator);
            path = value.substring(separator + 1);
        }
        if (path.startsWith("textures/")) {
            path = path.substring("textures/".length());
        }
        try {
            ResourceId id = new ResourceId(namespace, path);
            // One file must produce one cache entry, whichever way the creator spelled it, so the extension is dropped
            // here rather than being tolerated downstream.
            ResourceId stripped = ContentPackResources.stripTextureSuffix(id);
            return stripped == null ? id : stripped;
        } catch (IllegalArgumentException e) {
            if (REPORTED.add(namespace + ":" + path)) {
                Constants.LOG.warn("[ARG] The scope overlay texture '{}' of '{}' is not a usable resource: {}",
                        raw, definition.idString(), e.getMessage());
            }
            return null;
        }
    }

    /** Forgets the reported identifiers; called on a resource reload. */
    public static void invalidate() {
        REPORTED.clear();
    }
}
