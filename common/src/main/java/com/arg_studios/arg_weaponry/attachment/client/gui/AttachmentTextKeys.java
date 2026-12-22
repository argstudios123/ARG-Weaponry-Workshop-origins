package com.arg_studios.arg_weaponry.attachment.client.gui;

import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.weapon.ResourceId;

/**
 * The translation keys of the attachment interface, and the readable fallback used when one is missing.
 *
 * <p>Pure on purpose: the keys, the identifier prettifier and the fallback rules are asserted headlessly, and
 * {@link AttachmentDisplayNames} only has to add the two Minecraft calls that look a key up. That split matters because
 * the failure this class exists to prevent - an internal identifier such as {@code skeleton_grip} reaching the player -
 * is decided entirely by these rules.</p>
 *
 * <h2>Key layout</h2>
 * <pre>
 * attachment.&lt;namespace&gt;.&lt;path&gt;                        the attachment's name
 * attachment.&lt;namespace&gt;.&lt;path&gt;.description            its one-line description
 * </pre>
 *
 * <p>A category has no key of its own here: the pack declares it, with {@code attachment_category_name}
 * (see {@link com.arg_studios.arg_weaponry.attachment.category.AttachmentCategoryCatalog}). That catalog owns the single
 * rule that turns the declaration into a label, and it is what both the details panel and the slot list use.</p>
 *
 * <p>The keys live under the attachment's own namespace, so a content pack that ships {@code arg_pack} attachments owns
 * {@code attachment.arg_pack.*} and cannot collide with another pack. They are ordinary language entries - a resource
 * pack or a language file can translate them - because a translated name is content, not artwork, and nothing about it is
 * worth isolating from resource packs.</p>
 */
public final class AttachmentTextKeys {

    /** The translation key of the label shown on the attachment installed in the selected slot. */
    public static final String EQUIPPED_KEY = "gui.arg_weaponry.attachments.equipped";

    /** The English used when {@link #EQUIPPED_KEY} is missing from the language file. */
    public static final String EQUIPPED_FALLBACK = "Equipped";

    private AttachmentTextKeys() {
    }

    /**
     * @param id an attachment id
     * @return the key of its display name, or {@code null} when the id is missing
     */
    public static String nameKey(ResourceId id) {
        return id == null ? null : "attachment." + id.namespace() + "." + id.path();
    }

    /**
     * @param id an attachment id
     * @return the key of its description, or {@code null} when the id is missing
     */
    public static String descriptionKey(ResourceId id) {
        return id == null ? null : nameKey(id) + ".description";
    }

    /**
     * The label of one attachment category, never a raw language key.
     *
     * <p>A pack names a category through {@code attachment_category_name}, which is a language key. The label is the
     * active language's entry for that key when it has one; when it does not - or when the lookup echoes the key back,
     * which is what the game's language manager does for a missing key - the readable form of the category identifier
     * is shown instead, exactly as for a category that declared no key at all. A raw key such as
     * {@code arg_pack.category.stocks.name} must never reach the player: the screen's other labels already fall back
     * this way (see {@link #fallbackName(AttachmentDefinition)} and the weapon selector), and this is the one path that
     * used to show the declared key as written.</p>
     *
     * @param categoryId  the category identifier, may be {@code null}
     * @param declaredKey the language key the pack declared, or {@code null} when it declared none
     * @param translated  the value the language returned for {@code declaredKey}, or {@code null} when it has no entry
     * @return the label, or an empty string when there is no category
     */
    public static String categoryLabel(String categoryId, String declaredKey, String translated) {
        if (categoryId == null || categoryId.isBlank()) {
            return "";
        }
        if (declaredKey == null || declaredKey.isBlank()) {
            return categoryId;
        }
        if (translated == null || translated.isBlank() || translated.equals(declaredKey)) {
            return pretty(categoryId);
        }
        return translated;
    }

    /**
     * Turns any identifier into something a player can read: separators become spaces and each word is capitalised.
     *
     * <p>This is the fallback, not the preferred path. It is deliberately predictable rather than clever - no word is
     * dropped and no abbreviation is invented - so a missing translation still reads as a name instead of as a broken
     * identifier, and so two different ids never render as the same string by accident.</p>
     *
     * @param identifier an id path or authored name, may be {@code null}
     * @return the readable form, or an empty string when there is nothing to show
     */
    public static String pretty(String identifier) {
        if (identifier == null) {
            return "";
        }
        String trimmed = identifier.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        // A namespaced id ("arg_pack:arg_suppressor") is prettified by its path: the namespace is a pack name, not a word
        // the player needs in a label.
        int colon = trimmed.indexOf(':');
        if (colon >= 0) {
            trimmed = trimmed.substring(colon + 1).trim();
            if (trimmed.isEmpty()) {
                return "";
            }
        }
        StringBuilder out = new StringBuilder(trimmed.length());
        boolean startOfWord = true;
        for (int index = 0; index < trimmed.length(); index++) {
            char character = trimmed.charAt(index);
            if (character == '_' || character == '-' || character == '.' || character == '/'
                    || Character.isWhitespace(character)) {
                if (out.length() > 0 && out.charAt(out.length() - 1) != ' ') {
                    out.append(' ');
                }
                startOfWord = true;
                continue;
            }
            out.append(startOfWord ? Character.toUpperCase(character) : character);
            startOfWord = false;
        }
        return out.toString().trim();
    }

    /**
     * @param definition an attachment
     * @return the fallback name used when its translation is missing: the authored name when it is readable, otherwise
     *         the id path, both prettified
     */
    public static String fallbackName(AttachmentDefinition definition) {
        if (definition == null) {
            return "";
        }
        String authored = pretty(definition.name());
        if (!authored.isBlank()) {
            return authored;
        }
        return pretty(definition.id() == null ? null : definition.id().path());
    }
}
