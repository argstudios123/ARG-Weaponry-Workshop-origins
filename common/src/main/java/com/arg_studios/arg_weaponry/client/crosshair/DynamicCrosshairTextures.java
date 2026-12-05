package com.arg_studios.arg_weaponry.client.crosshair;

import com.arg_studios.arg_weaponry.Constants;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Texture resolution for the dynamic crosshair.
 *
 * <p>A weapon's texture is used when the resource manager actually has it, whether it comes from a content pack or from a
 * resource pack. A missing or malformed one falls back to the shipped crosshair of the same mode, and a client whose own
 * default is missing draws nothing instead of the missing-texture checkerboard. Every lookup is cached because it happens once
 * per frame, and the cache is dropped on a resource reload.</p>
 *
 * <p>Resolution is per identifier, so one weapon's texture can never overwrite another's: two weapons with different textures
 * simply hold two different cache entries.</p>
 */
public final class DynamicCrosshairTextures {

    /** Resolved identifiers, keyed by the creator's spelling; identifiers are immutable, so a hit never goes stale. */
    private static final Map<String, Optional<Identifier>> RESOLVED = new ConcurrentHashMap<>();

    /** Textures already reported as missing, so a broken pack does not flood the log every frame. */
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();

    private DynamicCrosshairTextures() {
    }

    /**
     * Resolves the texture a weapon asks for, falling back to the shipped texture of the same mode.
     *
     * @param requested the configured texture, may be {@code null} or blank
     * @param fallback  the shipped texture of the selected mode, may be {@code null}
     * @return an existing texture, or {@code null} when even the fallback is unavailable
     */
    public static Identifier resolve(String requested, String fallback) {
        Optional<Identifier> primary = lookup(requested);
        if (primary.isPresent()) {
            return primary.get();
        }
        if (requested != null && !requested.isBlank() && WARNED.add(requested)) {
            Constants.LOG.warn("[ARG] Dynamic-crosshair texture '{}' is missing; the built-in crosshair is used",
                    requested);
        }
        return lookup(fallback).orElse(null);
    }

    /**
     * @param texture the declared texture identifier, may be {@code null}
     * @return the identifier when the resource manager has it
     */
    private static Optional<Identifier> lookup(String texture) {
        if (texture == null || texture.isBlank()) {
            return Optional.empty();
        }
        return RESOLVED.computeIfAbsent(texture, DynamicCrosshairTextures::resolveUncached);
    }

    private static Optional<Identifier> resolveUncached(String texture) {
        Identifier identifier = Identifier.tryParse(texture);
        if (identifier == null) {
            return Optional.empty();
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.getResourceManager() == null) {
            return Optional.empty();
        }
        return minecraft.getResourceManager().getResource(identifier).isPresent()
                ? Optional.of(identifier)
                : Optional.empty();
    }

    /** Drops every resolved texture; called on a resource reload. */
    public static void clear() {
        RESOLVED.clear();
    }
}
