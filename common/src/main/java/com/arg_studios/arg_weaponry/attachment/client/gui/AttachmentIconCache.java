package com.arg_studios.arg_weaponry.attachment.client.gui;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Answers "does this icon texture really exist?" for the list and the details preview, once per id.
 *
 * <p>An authored attachment icon is the display document's {@code slot} texture (or an explicit {@code attachment_icon}).
 * Those live in the content pack's namespace, so the probe uses that namespace rather than this mod's. A missing PNG
 * never draws the missing-texture checkerboard: the category icon in this mod's namespace is used instead.</p>
 */
public final class AttachmentIconCache {

    private static final Map<String, Probe> PROBES = new ConcurrentHashMap<>();

    private record Probe(boolean exists, int width, int height) {
    }

    private AttachmentIconCache() {
    }

    /**
     * @param definition an attachment, may be {@code null}
     * @return the texture identifier to draw for it
     */
    public static Identifier icon(AttachmentDefinition definition) {
        if (definition != null && definition.icon() != null) {
            Identifier authored = texture(definition.icon());
            if (exists(authored)) {
                return authored;
            }
        }
        String path = AttachmentGuiAssets.iconPath(AttachmentGuiAssets.iconKeyFor(
                definition == null || definition.category() == null ? null : definition.category().id()));
        return Identifier.fromNamespaceAndPath(Constants.MOD_ID, "textures/" + path + ".png");
    }

    /**
     * The details-preview icon: the display document's {@code slot} texture when that PNG exists, otherwise the
     * same icon the list row already uses.
     *
     * @param definition an attachment, may be {@code null}
     * @return the texture identifier to draw in the preview square
     */
    public static Identifier previewIcon(AttachmentDefinition definition) {
        return icon(definition);
    }

    /**
     * @param id a texture identifier, may be {@code null}
     * @return the PNG's larger edge in pixels, or {@code 0} when the size is unknown
     */
    public static int size(Identifier id) {
        Probe probe = probeCached(id);
        if (probe == null || !probe.exists()) {
            return 0;
        }
        return Math.max(probe.width(), probe.height());
    }

    /**
     * @param definition an attachment, may be {@code null}
     * @return the texture path to draw for its row icon, relative to {@code textures/} and without an extension
     */
    public static String iconPath(AttachmentDefinition definition) {
        return AttachmentListIcons.iconPathFor(definition, exists(definition));
    }

    /**
     * @param definition an attachment, may be {@code null}
     * @return whether its authored icon texture is available
     */
    public static boolean exists(AttachmentDefinition definition) {
        if (!AttachmentListIcons.hasAuthoredIcon(definition)) {
            return false;
        }
        return exists(texture(definition.icon()));
    }

    /**
     * @param path a texture path relative to {@code textures/}, without an extension, in this mod's namespace
     * @return the identifier for it
     */
    public static Identifier identifier(String path) {
        return Identifier.fromNamespaceAndPath(Constants.MOD_ID, "textures/" + path + ".png");
    }

    private static Identifier texture(ResourceId id) {
        return Identifier.fromNamespaceAndPath(id.namespace(), "textures/" + id.path() + ".png");
    }

    private static boolean exists(Identifier id) {
        Probe probe = probeCached(id);
        return probe != null && probe.exists();
    }

    private static Probe probeCached(Identifier id) {
        if (id == null) {
            return null;
        }
        Probe cached = PROBES.get(id.toString());
        if (cached != null) {
            return cached;
        }
        Probe probed = probe(id);
        PROBES.put(id.toString(), probed);
        return probed;
    }

    private static Probe probe(Identifier id) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.getResourceManager() == null) {
            return new Probe(false, 0, 0);
        }
        try {
            var resource = minecraft.getResourceManager().getResource(id);
            if (resource.isEmpty()) {
                return new Probe(false, 0, 0);
            }
            try (java.io.InputStream stream = resource.get().open()) {
                int[] size = pngSize(stream);
                return new Probe(true, size[0], size[1]);
            }
        } catch (Exception e) {
            return new Probe(false, 0, 0);
        }
    }

    /**
     * Reads a PNG's IHDR width and height without decoding the pixels.
     *
     * @param stream the PNG bytes
     * @return {@code {width, height}}, or zeros when the header is not a PNG
     */
    private static int[] pngSize(java.io.InputStream stream) throws java.io.IOException {
        byte[] header = stream.readNBytes(24);
        if (header.length < 24 || header[0] != (byte) 0x89 || header[1] != 0x50 || header[2] != 0x4E
                || header[3] != 0x47) {
            return new int[] {0, 0};
        }
        int width = ((header[16] & 0xFF) << 24) | ((header[17] & 0xFF) << 16) | ((header[18] & 0xFF) << 8)
                | (header[19] & 0xFF);
        int height = ((header[20] & 0xFF) << 24) | ((header[21] & 0xFF) << 16) | ((header[22] & 0xFF) << 8)
                | (header[23] & 0xFF);
        return new int[] {Math.max(0, width), Math.max(0, height)};
    }

    /** Forgets the file-existence answers; called on a resource reload. */
    public static void invalidate() {
        PROBES.clear();
    }
}
