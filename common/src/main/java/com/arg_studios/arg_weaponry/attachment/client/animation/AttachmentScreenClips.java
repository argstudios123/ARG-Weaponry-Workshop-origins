package com.arg_studios.arg_weaponry.attachment.client.animation;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The animation clips the attachment screen uses, by name.
 *
 * <h2>Authored, not generated</h2>
 * <p>Every clip here is created by a content creator in Blockbench and shipped inside the weapon's animation document.
 * The shipped M100 DMR already declares the three screen clips, which is why these names are not invented:</p>
 * <pre>
 * anim.model.attachments_screen_position_start
 * anim.model.attachments_screen_position_loop
 * anim.model.attachments_screen_position_end
 * </pre>
 *
 * <h2>The per-slot pose (provisional)</h2>
 * <p>For the creator-authored inspection pose of one slot the convention is
 * {@link #SLOT_PREFIX} + the slot name, for example {@code anim.model.attachments_screen_slot_scope} or
 * {@code anim.model.attachments_screen_slot_magazine}. This is a <em>clip name</em> convention, not a new JSON schema:
 * the clip lives in the weapon's existing animation document like every other clip, and a weapon that does not author it
 * simply keeps the loop pose. The convention is documented as provisional because the task leaves the final
 * naming/transition design open; changing it later means renaming clips in content, not changing code.</p>
 */
public final class AttachmentScreenClips {

    /** The clip played when the screen opens. */
    public static final String START = "anim.model.attachments_screen_position_start";

    /** The clip looped while the screen stays open. */
    public static final String LOOP = "anim.model.attachments_screen_position_loop";

    /** The clip played when the screen closes. */
    public static final String END = "anim.model.attachments_screen_position_end";

    /** The prefix of the optional per-slot pose clip. */
    public static final String SLOT_PREFIX = "anim.model.attachments_screen_slot_";

    /** A slot name as it may appear in a clip: lower case letters, digits and underscores. */
    private static final Pattern SLOT_PATTERN = Pattern.compile("[a-z0-9_]{1,40}");

    private AttachmentScreenClips() {
    }

    /**
     * @param slotName a connector slot name, for example {@code scope} or {@code scope_accessory}
     * @return the clip name for that slot, or {@code null} when the slot name cannot be part of a clip name
     */
    public static String slot(String slotName) {
        if (slotName == null || slotName.isBlank()) {
            return null;
        }
        String normalised = slotName.trim().toLowerCase(Locale.ROOT)
                .replace('-', '_')
                .replace('.', '_')
                .replace('/', '_');
        return SLOT_PATTERN.matcher(normalised).matches() ? SLOT_PREFIX + normalised : null;
    }

    /**
     * @param clip a clip name of this convention
     * @return whether it is one of the three screen position clips
     */
    public static boolean isScreenClip(String clip) {
        return START.equals(clip) || LOOP.equals(clip) || END.equals(clip);
    }
}
