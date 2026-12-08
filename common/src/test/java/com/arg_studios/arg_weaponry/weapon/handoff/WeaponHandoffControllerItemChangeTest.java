package com.arg_studios.arg_weaponry.weapon.handoff;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Issue 3 in the item-switching lifecycle: an inspection or a reload is cancelled on the transition that replaces the held
 * item, and a shot keeps its old rule.
 *
 * <h2>What went wrong</h2>
 * <p>The handoff rewrite replaced the old equip controller, and with it the step that ended an inspection or a reload when
 * the weapon was put away. The new machine instead <em>deferred</em> a hotbar switch while an action owned playback, and
 * skipped an externally observed switch entirely - so the old action kept playing, its clip kept being drawn (the "ghost"),
 * and the player could not use the new item until it finished on its own. Pressing Q never passed through the input path at
 * all, so the selection simply changed underneath a weapon that still owned the pose.</p>
 *
 * <p>These tests drive the state machine through both paths - a requested switch and an observed item change - and assert
 * that the action is cancelled first, that the slot is still committed exactly once at the boundary, and that a shot is not
 * cancelled (it is short and keeps its existing "wait for it" behaviour).</p>
 */
class WeaponHandoffControllerItemChangeTest {

    private static final WeaponIdentity RIFLE_A = new WeaponIdentity("arg:rifle_a", 0);
    private static final WeaponIdentity RIFLE_B = new WeaponIdentity("arg:rifle_b", 1);
    private static final WeaponIdentity SHOTGUN_C = new WeaponIdentity("arg:shotgun_c", 2);

    private FakeHandoffEnvironment env;
    private FakeHandoffVisuals visuals;
    private WeaponHandoffController controller;

    @BeforeEach
    void setUp() {
        env = new FakeHandoffEnvironment();
        visuals = new FakeHandoffVisuals();
        controller = new WeaponHandoffController(env, visuals);
        env.weapons.put(0, RIFLE_A.itemId());
        env.weapons.put(1, RIFLE_B.itemId());
        env.weapons.put(2, SHOTGUN_C.itemId());
        env.selectedSlot = 0;
        visuals.adopt(RIFLE_A);
        visuals.calls.clear();
        visuals.adoptions.clear();
    }

    @Test
    void aHotbarSwitchDuringAnInspectionCancelsItAndStartsTheHolster() {
        env.actionBusy = true;
        visuals.cancelActionResult = true;

        assertTrue(controller.requestSwitch(1), "the switch is taken over instead of waiting for the inspection");

        assertEquals(1, visuals.cancelActionCalls, "the inspection is cancelled on the same transition");
        assertEquals(HandoffStage.HOLSTERING, controller.stage(), "and the outgoing weapon plays its holster at once");
        assertEquals(1, visuals.holsterStarts);
        assertEquals(List.of(), env.committedSlots, "the slot still changes only at the boundary");
        assertEquals(RIFLE_A, visuals.visualIdentity(), "the outgoing weapon is drawn until the boundary");

        visuals.finishHolster();
        controller.tick();

        assertEquals(List.of(1), env.committedSlots, "exactly one slot commit");
        assertEquals(RIFLE_B, visuals.visualIdentity(), "the new item becomes the visual weapon");
        int cancelled = visuals.calls.indexOf("cancelAction");
        int holstered = visuals.calls.indexOf("holster");
        assertTrue(cancelled >= 0 && cancelled < holstered,
                "the cancellation happens before the holster starts, not after the clip finished");
        assertEquals(RIFLE_B, visuals.drawOwner(), "and the new weapon draws normally");
    }

    @Test
    void aHotbarSwitchDuringAReloadCancelsItAndStartsTheHolster() {
        env.actionBusy = true;
        visuals.cancelActionResult = true;

        assertTrue(controller.requestSwitch(2));
        assertEquals(1, visuals.cancelActionCalls, "the reload is cancelled on the same transition");
        assertEquals(HandoffStage.HOLSTERING, controller.stage());

        visuals.finishHolster();
        controller.tick();
        assertEquals(List.of(2), env.committedSlots);
        assertEquals(SHOTGUN_C, visuals.visualIdentity());
    }

    @Test
    void aHotbarSwitchDuringAShotStillWaitsForTheShot() {
        env.actionBusy = true;
        visuals.cancelActionResult = false;

        assertTrue(controller.requestSwitch(1));
        assertEquals(HandoffStage.IDLE, controller.stage(), "a shot keeps playing");
        assertEquals(0, visuals.holsterStarts, "and the switch waits for it");

        controller.tick();
        assertEquals(HandoffStage.IDLE, controller.stage(), "still waiting");

        env.actionBusy = false;
        controller.tick();
        assertEquals(HandoffStage.HOLSTERING, controller.stage(), "and then the switch proceeds");
        assertEquals(1, visuals.holsterStarts);
    }

    @Test
    void droppingTheHeldItemCancelsTheInspectionAndHolstersTheWeapon() {
        // Pressing Q removes the stack from the selected slot; the slot itself does not change.
        env.weapons.clear();
        env.actionBusy = true;
        visuals.cancelActionResult = true;

        controller.tick();
        assertEquals(1, visuals.cancelActionCalls, "the inspection of a dropped weapon is cancelled immediately");
        assertEquals(HandoffStage.HOLSTERING, controller.stage(), "and the weapon is put away");
        assertEquals(RIFLE_A, visuals.visualIdentity());

        visuals.finishHolster();
        controller.tick();
        assertEquals(WeaponIdentity.NONE, visuals.visualIdentity(),
                "once the holster is over, nothing is drawn - the item is on the ground");
        assertEquals(HandoffStage.IDLE, controller.stage());
        assertEquals(List.of(), env.committedSlots, "an external change never re-applies the slot");
    }

    @Test
    void aSelectionChangedBySomethingElseDuringAReloadCancelsIt() {
        // Another mod, a command or a hotbar slot bound to a mouse button: the slot changes without the input path.
        env.selectedSlot = 1;
        env.actionBusy = true;
        visuals.cancelActionResult = true;

        controller.tick();
        assertEquals(1, visuals.cancelActionCalls, "the reload is cancelled on the observation tick");
        assertEquals(HandoffStage.HOLSTERING, controller.stage(), "and the outgoing weapon is holstered");
        assertEquals(List.of(1), env.switchStarted,
                "the server is told that a holster started, so it can block actions for its window");
        assertEquals(List.of(), env.committedSlots, "but the slot itself is not re-applied by this controller");
    }

    @Test
    void aSelectionChangedBySomethingElseDuringAShotStillWaitsForIt() {
        env.selectedSlot = 1;
        env.actionBusy = true;
        visuals.cancelActionResult = false;

        controller.tick();
        assertEquals(HandoffStage.IDLE, controller.stage(), "a shot keeps its existing rule");
        assertEquals(0, visuals.holsterStarts);
    }

    @Test
    void theCancelledWeaponNeverDrawsOverTheNewItem() {
        env.actionBusy = true;
        visuals.cancelActionResult = true;
        controller.requestSwitch(1);
        visuals.finishHolster();
        controller.tick();

        // Everything the new weapon starts is started on the newly adopted visual weapon, and nothing of the old action can
        // be started afterwards: the only weapon the visuals still know is the incoming one.
        assertEquals(RIFLE_B, visuals.visualIdentity());
        assertFalse(visuals.adoptions.isEmpty());
        assertEquals(RIFLE_B, visuals.adoptions.get(visuals.adoptions.size() - 1),
                "the last adoption is the incoming weapon");
        assertEquals(RIFLE_B, visuals.drawOwner(), "and the draw belongs to it");
    }
}
