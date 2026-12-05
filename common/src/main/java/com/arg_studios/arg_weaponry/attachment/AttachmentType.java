package com.arg_studios.arg_weaponry.attachment;

/**
 * The declared {@code type} of an attachment definition.
 *
 * <p>The content schema spells the value {@code "Attachment"} (the shipped scope definition writes it with a capital
 * A). The lookup is tolerant about case because a creator typing {@code "attachment"} means the same thing, but an
 * <em>unknown</em> type is never guessed: {@link #lookup(String)} returns {@code null} for it, and the parser rejects the
 * definition instead of treating a future type as an ordinary attachment.</p>
 *
 * <p>The enum exists so that a later milestone can add {@code "AttachmentPart"} or {@code "Ammunition"} without touching
 * the definitions that only use {@code "Attachment"}.</p>
 */
public enum AttachmentType {

    /** An installable attachment: the only type this build understands. */
    ATTACHMENT("Attachment");

    private final String jsonName;

    AttachmentType(String jsonName) {
        this.jsonName = jsonName;
    }

    /** @return the value as written in a definition file. */
    public String jsonName() {
        return jsonName;
    }

    /**
     * Resolves a declared type without throwing.
     *
     * @param raw the value as written, may be {@code null} or blank
     * @return the matching type, or {@code null} when the value is absent or not a type this build knows
     */
    public static AttachmentType lookup(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        for (AttachmentType type : values()) {
            if (type.jsonName.equalsIgnoreCase(trimmed)) {
                return type;
            }
        }
        return null;
    }
}
