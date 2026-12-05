package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.input.AttachmentMovementState;
import com.arg_studios.arg_weaponry.attachment.client.input.AttachmentMovementState.Intent;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * The forwarded-input bookkeeping: what can be held, and that every release path really lets go.
 *
 * <p>Pure, so the "no stuck movement key" guarantee and the "movement never triggers a weapon action" rule are asserted
 * without a client.</p>
 */
class AttachmentMovementStateTest {

    @Test
    void exactlyTheSevenMovementIntentsExist() {
        Set<Intent> intents = EnumSet.allOf(Intent.class);

        assertEquals(7, intents.size());
        assertEquals(Set.of(Intent.FORWARD, Intent.BACKWARD, Intent.LEFT, Intent.RIGHT, Intent.JUMP, Intent.SNEAK,
                Intent.SPRINT), intents);
        // Nothing that could fire, reload, switch a mode or inspect a weapon may be forwarded by this class.
        List<String> names = Arrays.stream(Intent.values()).map(Enum::name).toList();
        for (String forbidden : List.of("FIRE", "ATTACK", "AIM", "RELOAD", "INSPECT", "FIRE_MODE", "DROP",
                "INVENTORY", "APPLY", "REMOVE", "PRESET")) {
            assertFalse(names.contains(forbidden), "movement must not forward '" + forbidden + "'");
        }
    }

    @Test
    void pressingAndReleasingTracksTheHeldSet() {
        AttachmentMovementState state = new AttachmentMovementState();
        assertTrue(state.isEmpty());

        assertTrue(state.press(Intent.FORWARD));
        assertFalse(state.press(Intent.FORWARD), "a repeated press of a held key changes nothing");
        assertTrue(state.press(Intent.SPRINT));
        assertEquals(Set.of(Intent.FORWARD, Intent.SPRINT), state.held());

        assertTrue(state.release(Intent.FORWARD));
        assertFalse(state.release(Intent.FORWARD), "releasing an unheld key changes nothing");
        assertEquals(Set.of(Intent.SPRINT), state.held());
    }

    @Test
    void clearingReportsExactlyWhatMustBeReleased() {
        AttachmentMovementState state = new AttachmentMovementState();
        state.press(Intent.FORWARD);
        state.press(Intent.LEFT);

        Set<Intent> released = state.clear();

        assertEquals(Set.of(Intent.FORWARD, Intent.LEFT), released, "the caller releases exactly these bindings");
        assertTrue(state.isEmpty(), "nothing stays held after a close, a removal or a world unload");
        assertTrue(state.clear().isEmpty(), "clearing twice is harmless");
    }

    @Test
    void nullAndUnknownInputIsIgnored() {
        AttachmentMovementState state = new AttachmentMovementState();

        assertFalse(state.press(null));
        assertFalse(state.release(null));
        assertFalse(state.isHeld(null));
        assertTrue(state.isEmpty());
    }

    @Test
    void theHeldViewIsACopyThatCannotMutateTheState() {
        AttachmentMovementState state = new AttachmentMovementState();
        state.press(Intent.JUMP);

        Set<Intent> view = state.held();

        assertTrue(view.contains(Intent.JUMP));
        assertEquals(1, view.size());
        assertFalse(view == state.held(), "a caller never holds the live set");
    }
}
