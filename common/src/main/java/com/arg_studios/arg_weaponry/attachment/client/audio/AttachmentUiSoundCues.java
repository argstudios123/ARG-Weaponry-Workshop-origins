package com.arg_studios.arg_weaponry.attachment.client.audio;

import java.util.Locale;

/**
 * The attachment screen's interface sounds: their ids, which interaction plays which, and the rule that keeps a hover sound
 * from repeating every frame.
 *
 * <p>Pure: the ids are the {@code sounds.json} keys, the hover gate is plain state, and the client-side player
 * ({@code AttachmentUiSounds}) only turns a decision into a sound. That split is what lets the audio behaviour be asserted
 * headlessly - the one thing that actually goes wrong with interface audio is a tick firing on every frame, and that is
 * exactly what {@link HoverGate} exists to prevent.</p>
 *
 * <h2>Resource layout</h2>
 * <pre>
 * assets/arg_weaponry/sounds/ui/attachment_open.ogg         -&gt; "ui.attachment_open"
 * assets/arg_weaponry/sounds/ui/attachment_close.ogg        -&gt; "ui.attachment_close"
 * assets/arg_weaponry/sounds/ui/attachment_slot_hover.ogg   -&gt; "ui.attachment_slot_hover"
 * assets/arg_weaponry/sounds/ui/attachment_card_hover.ogg   -&gt; "ui.attachment_card_hover"
 * assets/arg_weaponry/sounds/ui/attachment_select.ogg   -&gt; "ui.attachment_select"
 * assets/arg_weaponry/sounds/ui/attachment_apply.ogg    -&gt; "ui.attachment_apply"
 * assets/arg_weaponry/sounds/ui/attachment_remove.ogg   -&gt; "ui.attachment_remove"
 * assets/arg_weaponry/sounds/ui/attachment_back.ogg     -&gt; "ui.attachment_back"
 * assets/arg_weaponry/sounds/ui/attachment_preset.ogg   -&gt; "ui.attachment_preset"
 * </pre>
 */
public final class AttachmentUiSoundCues {

    /** The screen finished opening. */
    public static final String OPEN = "ui.attachment_open";

    /** The screen started closing. */
    public static final String CLOSE = "ui.attachment_close";

    /** Entering an attachment-slot card. */
    public static final String SLOT_HOVER = "ui.attachment_slot_hover";

    /** Entering an attachment card in the configuration column. */
    public static final String CARD_HOVER = "ui.attachment_card_hover";

    /** Highlighting a different slot, row, attachment or preset. */
    public static final String SELECT = "ui.attachment_select";

    /** A successful install request was accepted by the server. */
    public static final String APPLY = "ui.attachment_apply";

    /** A successful removal. */
    public static final String REMOVE = "ui.attachment_remove";

    /** Walking one level up the hierarchy. */
    public static final String BACK = "ui.attachment_back";

    /** A preset was saved, loaded or deleted. */
    public static final String PRESET = "ui.attachment_preset";

    /** Every cue this screen declares, in the order they are documented. */
    public static final java.util.List<String> ALL =
            java.util.List.of(OPEN, CLOSE, SLOT_HOVER, CARD_HOVER, SELECT, APPLY, REMOVE, BACK, PRESET);

    /** One thing the player did on the screen. */
    public enum Action {

        /** The screen opened. */
        OPEN,

        /** The screen closed. */
        CLOSE,

        /** Moved onto an attachment-slot card. */
        SLOT_HOVER,

        /** Moved onto an attachment card. */
        CARD_HOVER,

        /** Changed the highlighted slot, row, attachment or preset. */
        SELECT,

        /** The server accepted an install. */
        APPLY,

        /** The server accepted a removal. */
        REMOVE,

        /** The selection moved to the parent connector. */
        BACK,

        /** A preset was saved, loaded or deleted. */
        PRESET
    }

    private AttachmentUiSoundCues() {
    }

    /**
     * @param action an interaction
     * @return the cue it plays, or {@code null} for no sound
     */
    public static String cueFor(Action action) {
        if (action == null) {
            return null;
        }
        return switch (action) {
            case OPEN -> OPEN;
            case CLOSE -> CLOSE;
            case SLOT_HOVER -> SLOT_HOVER;
            case CARD_HOVER -> CARD_HOVER;
            case SELECT -> SELECT;
            case APPLY -> APPLY;
            case REMOVE -> REMOVE;
            case BACK -> BACK;
            case PRESET -> PRESET;
        };
    }

    /**
     * @param cue a cue id
     * @return the resource path below {@code sounds/}, without the extension
     */
    public static String resourcePath(String cue) {
        String path = cue == null ? SLOT_HOVER : cue.trim().toLowerCase(Locale.ROOT);
        return path.replace('.', '/');
    }

    /**
     * Plays a hover sound only when the pointer enters a <em>different</em> element.
     *
     * <p>Called once per frame with the key of whatever is under the pointer. The first frame over an element returns
     * {@code true} and every following frame over the same element returns {@code false}, so a stationary mouse is silent.
     * Leaving everything clears the key, so coming back plays again - which is what a player expects.</p>
     */
    public static final class HoverGate {

        private String current = "";

        /**
         * @param key the identity of the hovered element, {@code null} or empty when nothing is hovered
         * @return whether a hover sound should play this frame
         */
        public boolean enter(String key) {
            String next = key == null ? "" : key;
            if (next.equals(current)) {
                return false;
            }
            current = next;
            return !next.isEmpty();
        }

        /** @return the element the gate currently considers hovered. */
        public String current() {
            return current;
        }

        /** Forgets the hovered element, so the next entry plays again. */
        public void clear() {
            current = "";
        }
    }
}
