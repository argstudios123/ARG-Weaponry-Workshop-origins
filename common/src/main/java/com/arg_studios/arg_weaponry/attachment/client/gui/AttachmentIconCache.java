package com.arg_studios.arg_weaponry.attachment.client.gui;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Answers "does this icon texture really exist?" for the list, once per id.
 *
 * <p>An authored attachment icon (the display document's {@code slot}) may not be shipped yet - the shipped scope names
 * {@code gui/attachments/slots/sassy_dmr_scope} and no such PNG exists. Asking the resource manager and remembering the answer
 * lets the list fall back to the category icon instead of drawing the missing-texture checkerboard, and keeps the check off the
 * per-frame path. {@link #invalidate()} drops the answers on a resource reload.</p>
 */
public final class AttachmentIconCache {

    private static final Map<String, Boolean> EXISTS = new ConcurrentHashMap<>();

    private AttachmentIconCache() {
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
        String path = definition.icon().path();
        Boolean cached = EXISTS.get(path);
        if (cached != null) {
            return cached;
        }
        boolean present = probe(path);
        EXISTS.put(path, present);
        return present;
    }

    /**
     * @param path a texture path relative to {@code textures/}, without an extension
     * @return the identifier for it
     */
    public static Identifier identifier(String path) {
        return Identifier.fromNamespaceAndPath(Constants.MOD_ID, "textures/" + path + ".png");
    }

    private static boolean probe(String path) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.getResourceManager() == null) {
            return false;
        }
        try {
            return minecraft.getResourceManager().getResource(identifier(path)).isPresent();
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Forgets the file-existence answers; called on a resource reload. */
    public static void invalidate() {
        EXISTS.clear();
    }
}
