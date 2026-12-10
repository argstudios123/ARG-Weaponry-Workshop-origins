package com.arg_studios.arg_weaponry.attachment.client.gui;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.attachment.category.AttachmentCategoryCatalog;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRepository;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Answers "does this icon texture really exist?" for the list, the slot list and the details preview, once per id.
 *
 * <h2>Where the icons come from</h2>
 * <p>Two sources, both content: an authored attachment icon (the display document's {@code slot} texture, or an explicit
 * {@code attachment_icon}) and the category icon its pack declares with {@code attachment_category_icon}. This build ships
 * no table that maps a category to one of its own PNGs, so a category without a declared icon has no icon - not a
 * substitute one. Both ids live in the content pack's namespace and are read through the pack's own resources, exactly
 * like the display textures.</p>
 *
 * <h2>A missing PNG is silent on screen, once in the log</h2>
 * <p>A declared icon whose file is missing never draws the missing-texture checkerboard: the row draws no icon at all and
 * one warning names the category and the file. That is reported once per texture rather than once per frame, so a broken
 * path cannot flood the log.</p>
 */
public final class AttachmentIconCache {

    private static final Map<String, Probe> PROBES = new ConcurrentHashMap<>();

    /** The declared icons already reported as missing, so each file is warned about once. */
    private static final Set<String> MISSING_WARNED = ConcurrentHashMap.newKeySet();

    private record Probe(boolean exists, int width, int height) {
    }

    private AttachmentIconCache() {
    }

    /**
     * @param definition an attachment, may be {@code null}
     * @return the texture identifier to draw for it, or {@code null} when neither it nor its category declares one
     */
    public static Identifier icon(AttachmentDefinition definition) {
        return icon(definition, AttachmentRepository.registry().categoryCatalog());
    }

    /**
     * @param definition an attachment, may be {@code null}
     * @param catalog    what the packs declared about their categories, may be {@code null}
     * @return the texture identifier to draw for it, or {@code null} when neither it nor its category declares one
     */
    public static Identifier icon(AttachmentDefinition definition, AttachmentCategoryCatalog catalog) {
        if (definition == null) {
            return null;
        }
        if (definition.icon() != null) {
            Identifier authored = texture(definition.icon());
            if (exists(authored)) {
                return authored;
            }
        }
        return definition.category() == null ? null : categoryIcon(catalog, definition.category().id());
    }

    /**
     * The icon a pack declared for a category.
     *
     * @param catalog    what the packs declared about their categories, may be {@code null}
     * @param categoryId a category identifier, may be {@code null}
     * @return the declared icon, or {@code null} when the category declares none, or its PNG is missing
     */
    public static Identifier categoryIcon(AttachmentCategoryCatalog catalog, String categoryId) {
        ResourceId declared = catalog == null ? null : catalog.icon(categoryId);
        if (declared == null) {
            return null;
        }
        Identifier texture = texture(declared);
        if (exists(texture)) {
            return texture;
        }
        if (MISSING_WARNED.add(texture.toString())) {
            Constants.LOG.warn("[ARG] The attachment category '{}' declares the icon '{}', but that PNG is missing;"
                    + " the category is drawn without an icon", categoryId, declared.asString());
        }
        return null;
    }

    /**
     * The details-preview icon: the display document's {@code slot} texture when that PNG exists, otherwise the
     * category icon the pack declared, otherwise nothing.
     *
     * @param definition an attachment, may be {@code null}
     * @param catalog    what the packs declared about their categories, may be {@code null}
     * @return the texture identifier to draw in the preview square, or {@code null}
     */
    public static Identifier previewIcon(AttachmentDefinition definition, AttachmentCategoryCatalog catalog) {
        return icon(definition, catalog);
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
     * Turns a content id into the resource key a GUI blit needs.
     *
     * <p>Both spellings a pack may write are accepted: a bare path relative to {@code textures/} without an extension
     * ({@code arg_pack:gui/attachments/slots/skeleton_grip}, the display document's {@code slot} form) and the full
     * resource path ({@code arg_pack:textures/gui/attachments/category_icons/grip_category.png}, the form the category
     * icon is documented with). The result is always {@code <namespace>:textures/<path>.png}, which is exactly what
     * {@code TextureManager} resolves.</p>
     *
     * @param id a content id, never {@code null}
     * @return the texture identifier of that PNG
     */
    public static Identifier texture(ResourceId id) {
        String path = id.path().trim();
        boolean prefixed = path.startsWith("textures/");
        if (path.endsWith(".png")) {
            path = path.substring(0, path.length() - 4);
        }
        if (!prefixed) {
            path = "textures/" + path;
        }
        return Identifier.fromNamespaceAndPath(id.namespace(), path + ".png");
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
        MISSING_WARNED.clear();
    }
}
