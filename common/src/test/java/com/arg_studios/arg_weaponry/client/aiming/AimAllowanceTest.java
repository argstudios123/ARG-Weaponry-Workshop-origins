package com.arg_studios.arg_weaponry.client.aiming;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import org.junit.jupiter.api.Test;

/**
 * The Attachments screen's refusal of aim-down-sights, and the guarantee that every other aiming rule is untouched.
 *
 * <p>The screen owns the held weapon while it is open, so the aim transition must neither start nor continue for as long
 * as it is the current screen. Two things have to hold at the same time: a held or toggled aim the player already had
 * is left cleanly (the intent is cancelled, not suspended, so it cannot come back on its own), and once the screen is
 * gone aiming works exactly as it always did. Both are asserted here through the same two pieces the client tick
 * composes: {@link AimAllowance#evaluate} produces the reason and {@link AimInput#update} turns it into an aim request.
 *
 * <p>No game is needed: every fact the rule needs is a flag, which is the point of keeping the rule pure.</p>
 */
class AimAllowanceTest {

    /** A weapon that enables aiming and declares neither the inspection nor the reload restriction. */
    private static final WeaponDefinition.Aiming AIMING = new WeaponDefinition.Aiming(true, false, false);

    /** A weapon that additionally refuses aiming while it is reloaded. */
    private static final WeaponDefinition.Aiming AIMING_NO_RELOAD = new WeaponDefinition.Aiming(true, false, true);

    /**
     * Evaluates the rule for a healthy player holding an aimable weapon whose model and aiming bone resolve and who is
     * neither inspecting, reloading nor drawing it.
     *
     * @param inputFocused         whether the game reads world input
     * @param attachmentScreenOpen whether the Attachments screen is the current screen
     * @return the refusal, or {@link AimBlockReason#NONE}
     */
    private static AimBlockReason rule(boolean inputFocused, boolean attachmentScreenOpen) {
        return AimAllowance.evaluate(true, true, inputFocused, AIMING, true, true, false, false, false,
                attachmentScreenOpen);
    }

    /**
     * Mirrors the acceptance expression {@code WeaponAiming#clientTick} uses: the request the input state machine
     * yields, refused whenever the reason blocks.
     *
     * @param input      the input state machine under test
     * @param keyDown    whether the aim button is down
     * @param toggleMode whether the game is in toggle mode rather than hold mode
     * @param reason     the refusal of this tick
     * @return whether the player is aiming this tick
     */
    private static boolean aiming(AimInput input, boolean keyDown, boolean toggleMode, AimBlockReason reason) {
        boolean wanted = input.update(keyDown, toggleMode, reason);
        return wanted && !reason.blocks();
    }

    @Test
    void anOpenAttachmentsScreenRefusesAimingAndClearsTheAimIntent() {
        AimBlockReason refusal = rule(true, true);

        assertEquals(AimBlockReason.ATTACHMENT_SCREEN, refusal, "the screen names itself as the reason");
        assertTrue(refusal.blocks(), "aiming can neither start nor continue while the screen is open");
        assertTrue(refusal.clearsAimIntent(),
                "the refusal cancels the aim intent, so a latched toggle cannot survive the screen");
    }

    @Test
    void theAttachmentsScreenIsNamedEvenThoughItAlsoLosesWorldInputFocus() {
        assertEquals(AimBlockReason.ATTACHMENT_SCREEN, rule(false, true),
                "the specific screen is reported instead of the generic focus refusal");
        assertEquals(AimBlockReason.NO_INPUT_FOCUS, rule(false, false),
                "any other screen (pause, inventory, chat) still reports the generic refusal");
        assertEquals(AimBlockReason.NONE, rule(true, false), "an ordinary focused world is unchanged");
    }

    @Test
    void theAttachmentsScreenDoesNotChangeAnyOtherReason() {
        assertEquals(AimBlockReason.NOT_ALIVE,
                AimAllowance.evaluate(false, true, true, AIMING, true, true, false, false, false, true));
        assertEquals(AimBlockReason.NO_WEAPON,
                AimAllowance.evaluate(true, false, true, AIMING, true, true, false, false, false, true));
        assertEquals(AimBlockReason.DISABLED,
                AimAllowance.evaluate(true, true, true, new WeaponDefinition.Aiming(false, false, false), true, true,
                        false, false, false, false));
        assertEquals(AimBlockReason.NO_MODEL,
                AimAllowance.evaluate(true, true, true, AIMING, false, true, false, false, false, false));
        assertEquals(AimBlockReason.NO_AIMING_BONE,
                AimAllowance.evaluate(true, true, true, AIMING, true, false, false, false, false, false));
        assertEquals(AimBlockReason.INSPECTING,
                AimAllowance.evaluate(true, true, true, AIMING, true, true, true, false, false, false));
        assertEquals(AimBlockReason.RELOADING,
                AimAllowance.evaluate(true, true, true, AIMING_NO_RELOAD, true, true, false, true, false, false));
        assertEquals(AimBlockReason.NONE,
                AimAllowance.evaluate(true, true, true, AIMING_NO_RELOAD, true, true, false, false, false, false),
                "a reload without no_aiming_on_reload still aims, exactly as before");
        assertEquals(AimBlockReason.EQUIPPING,
                AimAllowance.evaluate(true, true, true, AIMING, true, true, false, false, true, false));
    }

    @Test
    void theOldRuleIsExactlyTheNewRuleWithNoAttachmentsScreen() {
        for (boolean focused : new boolean[] {true, false}) {
            assertEquals(
                    AimAllowance.evaluate(true, true, focused, AIMING, true, true, false, false, false),
                    AimAllowance.evaluate(true, true, focused, AIMING, true, true, false, false, false, false),
                    "the nine-argument form delegates with no Attachments screen");
        }
    }

    @Test
    void aHeldAimCannotStartWhileTheScreenIsOpenAndWorksOnceItCloses() {
        AimInput input = new AimInput();
        AimBlockReason open = rule(false, true);

        assertFalse(aiming(input, true, false, open), "holding the aim button inside the screen does not aim");
        assertFalse(aiming(input, true, false, open), "and keeping it held still does not aim");

        assertTrue(aiming(input, true, false, rule(true, false)),
                "once the screen is gone the same held button aims again, exactly as before");
    }

    @Test
    void aToggledAimIsLeftCleanlyWhenTheScreenOpensAndNeverComesBackOnItsOwn() {
        AimInput input = new AimInput();

        assertTrue(aiming(input, true, true, rule(true, false)), "the toggle latches the aim in the world");
        assertTrue(input.latched());

        assertFalse(aiming(input, false, true, rule(false, true)), "the screen cancels the aim on its first tick");
        assertFalse(input.latched(), "the latch is dropped, not suspended");
        assertFalse(aiming(input, false, true, rule(true, false)),
                "so closing the screen does not re-arm the aim on its own");

        assertTrue(aiming(input, true, true, rule(true, false)), "a fresh press after closing latches it again");
        assertTrue(input.latched());
    }

    @Test
    void aPressWhileTheScreenIsOpenIsForgottenSoAimingNeedsAFreshPress() {
        AimInput input = new AimInput();

        assertFalse(aiming(input, true, true, rule(false, true)), "a press inside the screen cannot latch the aim");
        assertFalse(input.latched());
        assertFalse(aiming(input, false, true, rule(false, true)), "releasing inside the screen changes nothing");
        assertFalse(aiming(input, false, true, rule(true, false)), "and closing the screen leaves the aim off");
        assertTrue(aiming(input, true, true, rule(true, false)), "the next press aims, so aiming is normal again");
    }

    @Test
    void theCancelledAimDoesNotKeepSprintingBlocked() {
        AimInput input = new AimInput();

        assertTrue(aiming(input, true, true, rule(true, false)));
        assertTrue(AimInput.blocksSprint(true, input.latched()), "aiming blocks a sprint while it is on");

        assertFalse(aiming(input, false, true, rule(false, true)));
        assertFalse(AimInput.blocksSprint(false, input.latched(), false, false, false),
                "the screen's refusal leaves no aim intent, so sprinting is available again at once");
    }
}
