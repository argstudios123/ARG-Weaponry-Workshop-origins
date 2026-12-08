package com.arg_studios.arg_weaponry.attachment.client.gui;

import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import net.minecraft.locale.Language;

import java.util.List;

/**
 * The attachment screen's player-facing text, resolved through the game's own language files.
 *
 * <p>Every label the screen shows for an attachment comes from here: its name, its category and its description. The
 * rules are the same for all three - use the translation when the language has one, otherwise fall back to something
 * readable - so the interface can never show a Java identifier, an object reference or a broken key.</p>
 *
 * <h2>Why the fallback is not the authored name</h2>
 * <p>The authored {@code attachment_name} is content, not a translation: it may be a marketing name
 * ({@code ARG Suppressor}) or, in a pack that never thought about presentation, an identifier
 * ({@code arg_suppressor}). {@link AttachmentTextKeys#pretty(String)} normalises both, and the description falls back to
 * an empty string so the details box simply omits the line instead of inventing copy.</p>
 *
 * <p>Nothing here caches: a language file, a resource pack or a {@code /reload} can change a name at any time, and the
 * screen resolves it on the frame it draws.</p>
 */
public final class AttachmentDisplayNames {

    private AttachmentDisplayNames() {
    }

    /**
     * @param definition an attachment, may be {@code null}
     * @return its translated name, or a readable fallback, or an empty string when there is nothing to show
     */
    public static String name(AttachmentDefinition definition) {
        if (definition == null) {
            return "";
        }
        String key = AttachmentTextKeys.nameKey(definition.id());
        if (key != null) {
            String translated = translated(key);
            if (translated != null) {
                return translated;
            }
        }
        return AttachmentTextKeys.fallbackName(definition);
    }

    /**
     * @param definition an attachment, may be {@code null}
     * @return its translated category label, or a readable fallback, or an empty string when it has no category
     */
    public static String category(AttachmentDefinition definition) {
        if (definition == null || definition.category() == null) {
            return "";
        }
        String key = AttachmentTextKeys.categoryKey(definition.category());
        if (key != null) {
            String translated = translated(key);
            if (translated != null) {
                return translated;
            }
        }
        return AttachmentTextKeys.pretty(definition.category().id());
    }

    /**
     * The attachment's description.
     *
     * <p>Order: the authored {@code attachment_description}, then the translated string, then nothing. The authored
     * document wins because a content pack that bothered to write one means it - the language entry is the mod's own
     * copy, and only fills in when the pack did not.</p>
     *
     * @param definition an attachment, may be {@code null}
     * @return the description, or an empty string when neither source has one
     */
    public static String description(AttachmentDefinition definition) {
        if (definition == null) {
            return "";
        }
        String authored = definition.description();
        if (authored != null && !authored.isBlank()) {
            return authored.trim();
        }
        String key = AttachmentTextKeys.descriptionKey(definition.id());
        if (key != null) {
            String translated = translated(key);
            if (translated != null) {
                return translated;
            }
        }
        return "";
    }

    /**
     * @param definition an attachment, may be {@code null}
     * @return its translated name as a component, so a caller can carry the translation into a tooltip
     */
    public static net.minecraft.network.chat.Component component(AttachmentDefinition definition) {
        return net.minecraft.network.chat.Component.literal(name(definition));
    }

    /**
     * Resolves one key, refusing the two outputs that mean "the lookup failed": a missing key and a key echoed back.
     *
     * @param key a language key
     * @return the translated text, or {@code null} when the language has no entry for it
     */
    private static String translated(String key) {
        try {
            Language language = Language.getInstance();
            if (language == null || !language.has(key)) {
                return null;
            }
            String value = language.getOrDefault(key, null);
            if (value == null || value.isBlank() || value.equals(key)) {
                return null;
            }
            return value;
        } catch (RuntimeException unavailable) {
            // A language manager that is not ready yet (or is being reloaded) must never break a screen frame.
            return null;
        }
    }

    /**
     * @param keys language keys, most specific first
     * @return the first translated value, or {@code null} when none of them resolves
     */
    public static String firstTranslated(List<String> keys) {
        if (keys == null) {
            return null;
        }
        for (String key : keys) {
            if (key == null) {
                continue;
            }
            String value = translated(key);
            if (value != null) {
                return value;
            }
        }
        return null;
    }
}
