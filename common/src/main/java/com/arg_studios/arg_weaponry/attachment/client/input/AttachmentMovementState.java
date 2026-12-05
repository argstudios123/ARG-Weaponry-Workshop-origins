package com.arg_studios.arg_weaponry.attachment.client.input;

import java.util.EnumSet;
import java.util.Set;

/**
 * Which movement intents the attachment screen is currently holding down.
 *
 * <p>A screen swallows key events, so vanilla never marks its own movement bindings as pressed while one is open. The screen
 * therefore forwards the movement keys itself - and anything that forwards input has to be able to let go of it again. This is
 * that bookkeeping, kept pure so every path that must not leave a key stuck (release, close, removed, death, disconnect, world
 * unload) is asserted headlessly.</p>
 *
 * <p>Only movement exists here. Firing, aiming, reloading, fire-mode switching, inspecting and the screen's own controls are
 * deliberately absent: a click or a key meant for the interface can never reach a weapon action through this class.</p>
 */
public final class AttachmentMovementState {

    /** One forwarded movement intent. */
    public enum Intent {

        /** Forwards A. */
        BACKWARD,

        /** Forward W-A-S-D left. */
        LEFT,

        /** Forwards D. */
        RIGHT,

        /** Forwards W. */
        FORWARD,

        /** Forwards space. */
        JUMP,

        /** Forwards shift. */
        SNEAK,

        /** Forwards the sprint modifier. */
        SPRINT
    }

    private final Set<Intent> held = EnumSet.noneOf(Intent.class);

    /**
     * @param intent the intent being pressed
     * @return {@code true} when the state changed, so the caller knows whether it must set the binding
     */
    public boolean press(Intent intent) {
        return intent != null && held.add(intent);
    }

    /**
     * @param intent the intent being released
     * @return {@code true} when the state changed
     */
    public boolean release(Intent intent) {
        return intent != null && held.remove(intent);
    }

    /**
     * @param intent an intent
     * @return whether it is currently forwarded
     */
    public boolean isHeld(Intent intent) {
        return intent != null && held.contains(intent);
    }

    /** @return the held intents, as an immutable copy. */
    public Set<Intent> held() {
        return Set.copyOf(held);
    }

    /** @return whether nothing is forwarded. */
    public boolean isEmpty() {
        return held.isEmpty();
    }

    /**
     * Forgets every held intent.
     *
     * @return the intents that were held, so the caller can release exactly those bindings and no others
     */
    public Set<Intent> clear() {
        Set<Intent> released = Set.copyOf(held);
        held.clear();
        return released;
    }
}
