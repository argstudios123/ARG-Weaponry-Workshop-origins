package com.arg_studios.arg_weaponry.attachment.client.gui.font;

import com.arg_studios.arg_weaponry.config.ArgConfig;

import java.util.Locale;

/**
 * The attachment interface's two font modes.
 *
 * <p>The configured value is a string in {@code attachments_ui.font} (the configuration is shared with the server and
 * knows nothing about client classes), and this enum is the client's reading of it. An unknown or missing value resolves
 * to {@link #MINECRAFT}, which is the behaviour the interface had before the setting existed - so a hand-edited file, a
 * file written by an older build, or a typo can never leave the screen without a font.</p>
 *
 * <p>The mode is never applied globally: {@link AttachmentFonts} hands the chosen {@code Font} to this screen, and
 * nothing else in the game reads it.</p>
 */
public enum AttachmentFontMode {

    /** The game's own font, exactly as every other screen draws it. */
    MINECRAFT(ArgConfig.ATTACHMENTS_FONT_MINECRAFT),

    /** The sans-serif face bundled in this mod's own resources. */
    ARG_CUSTOM(ArgConfig.ATTACHMENTS_FONT_ARG_CUSTOM);

    private final String id;

    AttachmentFontMode(String id) {
        this.id = id;
    }

    /** @return the identifier {@code attachments_ui.font} stores for this mode. */
    public String id() {
        return id;
    }

    /** @return the other mode, for the settings control's toggle. */
    public AttachmentFontMode toggled() {
        return this == MINECRAFT ? ARG_CUSTOM : MINECRAFT;
    }

    /** @return the label the settings control shows. */
    public String label() {
        return this == MINECRAFT ? "MINECRAFT" : "ARG SANS";
    }

    /**
     * @param id a configured font mode, may be {@code null}
     * @return the mode it names, or {@link #MINECRAFT} when it names none
     */
    public static AttachmentFontMode of(String id) {
        if (id != null) {
            String normalised = id.trim().toLowerCase(Locale.ROOT);
            for (AttachmentFontMode mode : values()) {
                if (mode.id.equals(normalised)) {
                    return mode;
                }
            }
        }
        return MINECRAFT;
    }

    /** @return the live mode, read from the configuration on every call so a change is visible immediately. */
    public static AttachmentFontMode current() {
        return of(ArgConfig.attachmentsFont());
    }
}
