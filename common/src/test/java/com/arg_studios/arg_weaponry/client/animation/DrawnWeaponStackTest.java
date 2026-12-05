package com.arg_studios.arg_weaponry.client.animation;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.weapon.handoff.WeaponIdentity;
import org.junit.jupiter.api.Test;

/**
 * Which stack a rendered frame draws: the live one, or the handoff snapshot.
 *
 * <p>This is the regression guard for the defect that made a newly installed attachment invisible. The first-person pass
 * draws whatever {@code VisualWeapons.stackFor} answers, and that used to be the <em>snapshot</em> taken when the weapon
 * was adopted - so the renderer kept seeing the attachment tree the weapon had when it was drawn, while the customization
 * screen (which reads the player's live stack) already reported the attachment as installed. The rule is now: while the
 * hand still holds the weapon the visual weapon represents, the live stack is drawn; an outgoing weapon keeps its
 * snapshot so its holster is unaffected.</p>
 */
class DrawnWeaponStackTest {

    @Test
    void aHeldWeaponIsDrawnFromTheLiveStack() {
        WeaponIdentity held = new WeaponIdentity("arg_weaponry:m100_dmr", 2);

        assertTrue(VisualWeapons.tracksLiveStack(held, new WeaponIdentity("arg_weaponry:m100_dmr", 2)),
                "the live stack carries the components that change while the weapon is held - attachments included");
    }

    @Test
    void anOutgoingWeaponKeepsItsSnapshot() {
        WeaponIdentity outgoing = new WeaponIdentity("arg_weaponry:m100_dmr", 2);

        assertFalse(VisualWeapons.tracksLiveStack(outgoing, new WeaponIdentity("arg_weaponry:ak74m", 2)),
                "a different weapon is drawn by its own visual weapon");
        assertFalse(VisualWeapons.tracksLiveStack(outgoing, new WeaponIdentity("arg_weaponry:m100_dmr", 5)),
                "the same item moved to another slot is a different visual weapon");
        assertFalse(VisualWeapons.tracksLiveStack(outgoing, WeaponIdentity.NONE),
                "a hand that no longer holds a weapon cannot be the live source");
        assertFalse(VisualWeapons.tracksLiveStack(null, outgoing), "nothing is drawn without a visual weapon");
        assertFalse(VisualWeapons.tracksLiveStack(outgoing, null), "a missing live identity is never a match");
    }
}
