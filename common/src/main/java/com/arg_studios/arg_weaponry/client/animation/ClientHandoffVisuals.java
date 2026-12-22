package com.arg_studios.arg_weaponry.client.animation;

import java.util.List;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.client.audio.WeaponActionSounds;
import com.arg_studios.arg_weaponry.client.input.ClientReloadSequence;
import com.arg_studios.arg_weaponry.client.input.WeaponInspectInput;
import com.arg_studios.arg_weaponry.weapon.equip.EquipAnimationResolver;
import com.arg_studios.arg_weaponry.weapon.equip.FirstDrawFlag;
import com.arg_studios.arg_weaponry.weapon.equip.FirstDrawGuard;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.arg_studios.arg_weaponry.weapon.handoff.HandoffVisuals;
import com.arg_studios.arg_weaponry.weapon.handoff.WeaponIdentity;
import net.minecraft.world.InteractionHand;

/**
 * The client implementation of {@link HandoffVisuals}: the bridge between the handoff state machine and the visual weapon
 * registry.
 *
 * <p>Everything that is Minecraft-aware about the handoff lives here and in {@link ClientHandoffEnvironment}: resolving the
 * clip for a weapon, starting it on that weapon's own animator, and reporting whether it has finished. The state machine
 * itself never sees a stack.</p>
 */
public final class ClientHandoffVisuals implements HandoffVisuals {

    private final InteractionHand hand;

    /**
     * @param hand the hand this port drives
     */
    public ClientHandoffVisuals(InteractionHand hand) {
        this.hand = hand;
    }

    @Override
    public WeaponIdentity visualIdentity() {
        return VisualWeapons.instance().drawnIdentity(hand);
    }

    @Override
    public void adopt(WeaponIdentity identity) {
        VisualWeapons.instance().adopt(hand, identity);
    }

    @Override
    public void release() {
        VisualWeapons.instance().release(hand);
    }

    @Override
    public double playHolster() {
        // The weapon that is drawn, never the live stack: if nothing is drawn there is no holster to play, and adopting one
        // here would hide a weapon that was never on screen behind an animation the player cannot associate with anything.
        VisualWeapon weapon = VisualWeapons.instance().drawn(hand);
        if (weapon == null) {
            return 0.0;
        }
        // The sound belongs to the border of the transition, not to the inventory change: the outgoing weapon is still in the
        // hand while its holster plays, and the legacy held-item lifecycle stays silent for a weapon this feature owns. It is
        // played even when the weapon declares no holster clip, because the weapon is put away either way.
        WeaponActionSounds.holster(weapon.definition(), weapon.stack(), weapon.ammoAtAdoption() <= 0);
        EquipAnimationResolver.Selection played = playFirst(weapon,
                EquipAnimationResolver.holsterCandidates(weapon.definition(), weapon.ammoAtAdoption()));
        return played == null ? 0.0 : played.durationSeconds();
    }

    @Override
    public boolean holsterFinished() {
        VisualWeapon weapon = VisualWeapons.instance().drawn(hand);
        return weapon != null && weapon.equipClipFinished();
    }

    @Override
    public void stopHolster() {
        VisualWeapon weapon = VisualWeapons.instance().drawn(hand);
        if (weapon != null) {
            // Ends the holster clip and returns to idle through the animator's own cross-fade, so the weapon settles
            // instead of jumping back to its first idle frame.
            weapon.finishEquip();
        }
    }

    @Override
    public double playDraw() {
        VisualWeapon weapon = VisualWeapons.instance().drawn(hand);
        if (weapon == null) {
            Constants.LOG.debug("[ARG] Handoff playDraw: no visual weapon for {}", hand);
            return 0.0;
        }
        boolean firstDraw = FirstDrawFlag.shouldUseFirstDraw(weapon.stack(), weapon.identity().slot(),
                weapon.identity().itemId());
        EquipAnimationResolver.Selection played = armFirst(weapon,
                EquipAnimationResolver.drawCandidates(weapon.definition(), weapon.ammoAtAdoption(), firstDraw));
        if (played == null) {
            Constants.LOG.debug("[ARG] Handoff playDraw: no draw clip for '{}' ammo={} firstDraw={}",
                    weapon.identity().itemId(), weapon.ammoAtAdoption(), firstDraw);
            return 0.0;
        }
        WeaponActionSounds.draw(weapon.definition(), weapon.stack(), firstDrawSound(weapon.definition(), played),
                weapon.ammoAtAdoption() <= 0);
        if (played.firstDrawEntry()) {
            // The first-draw animation has been consumed on this client; the guard keeps a fast switch from replaying it
            // before the server's persistent flag arrives.
            FirstDrawGuard.markPlayed(weapon.identity().slot(), weapon.identity().itemId());
        }
        return played.durationSeconds();
    }

    /**
     * [FirstDraw] Whether the draw <em>sound</em> may be the first-draw one.
     *
     * <p>The first-draw sound and the first-draw clip are one action and must never disagree: if a weapon declares a
     * first-draw clip but its animation resource cannot provide it, the ordinary draw clip plays - and the first-draw sound
     * on top of it was exactly the "the sound plays, the animation does not" report. The sound therefore follows the entry
     * that really played.</p>
     *
     * <p>The one exception keeps the documented sound-only behaviour: a weapon that declares a first-draw <em>sound</em> but
     * no first-draw <em>clip</em> still plays that sound on the first draw, because then there is no clip for it to disagree
     * with.</p>
     *
     * @param definition the weapon definition
     * @param played     the selection that actually played
     * @return whether the first-draw sound should be used
     */
    public static boolean firstDrawSound(WeaponDefinition definition, EquipAnimationResolver.Selection played) {
        if (played == null) {
            return false;
        }
        return played.firstDrawEntry()
                || (played.firstDraw() && !EquipAnimationResolver.hasFirstDrawEntry(definition));
    }

    @Override
    public boolean releaseDraw() {
        VisualWeapon weapon = VisualWeapons.instance().drawn(hand);
        return weapon != null && weapon.releaseDrawPlayback();
    }

    @Override
    public boolean drawFinished() {
        VisualWeapon weapon = VisualWeapons.instance().drawn(hand);
        return weapon != null && weapon.equipClipFinished();
    }

    @Override
    public void settleDraw() {
        VisualWeapon weapon = VisualWeapons.instance().drawn(hand);
        if (weapon != null) {
            weapon.finishEquip();
        }
    }

    /**
     * Cancels the inspection or the reload the drawn weapon is playing, on the transition that takes it out of the hand.
     *
     * <p>Four things belong to the outgoing weapon and must not survive the switch:</p>
     * <ol>
     *     <li>the clip, released through the weapon's own animator (it hands the pose back and clears its action flags);</li>
     *     <li>the staged reload sequence, which would otherwise keep starting the reload's remaining clips - on whatever
     *     weapon the hand holds by then;</li>
     *     <li>the accepted inspection session, which is keyed on the <em>hand</em> and would keep the newly selected item
     *     treated as inspecting (no aiming) until its own timer ran out;</li>
     *     <li>the two looping action sounds, which would ring out over the new item.</li>
     * </ol>
     *
     * @return {@code true} when an inspection or a reload was running and has been cancelled
     */
    @Override
    public boolean cancelAction() {
        VisualWeapon weapon = VisualWeapons.instance().drawn(hand);
        if (weapon == null) {
            return false;
        }
        boolean cancelled = weapon.cancelAction();
        if (cancelled) {
            ClientReloadSequence.cancel(hand);
            WeaponInspectInput.cancelActive();
            WeaponActionSounds.stopInspection(hand);
            WeaponActionSounds.stopReload(hand);
        }
        return cancelled;
    }

    /**
     * Starts the first candidate the weapon's animation resource can actually play.
     *
     * <p>This mirrors the previous working implementation's {@code playFirst}: each declared clip is tried directly on the
     * weapon's animator, so a clip the animation document does not contain simply falls through to the next candidate. The
     * failed rewrite instead resolved the clip first ({@code EquipClips}) and only then played it, which let the incoming
     * weapon stay in idle when the resolve step silently disagreed with playback.</p>
     *
     * <p>Every caller here is the holster path, so the animator is told this is a holster; the draw path uses
     * {@link #armFirst}. That distinction is what selects the holster permission set instead of the draw one.</p>
     */
    private static EquipAnimationResolver.Selection playFirst(VisualWeapon weapon,
                                                              List<EquipAnimationResolver.Selection> candidates) {
        for (EquipAnimationResolver.Selection candidate : candidates) {
            if (candidate == null || candidate.clip() == null || candidate.clip().isBlank()) {
                continue;
            }
            if (weapon.playHolster(candidate.clip(), candidate.durationSeconds())) {
                return candidate;
            }
        }
        return null;
    }

    /**
     * Arms the first candidate the weapon's animation resource can actually play.
     *
     * <p>The armed clip is paused at its first frame and fades in from the pose the outgoing weapon was last drawn with, so
     * the frame in which the weapon is first drawn is the frame the raise starts from.</p>
     */
    private static EquipAnimationResolver.Selection armFirst(VisualWeapon weapon,
                                                             List<EquipAnimationResolver.Selection> candidates) {
        for (EquipAnimationResolver.Selection candidate : candidates) {
            if (candidate == null || candidate.clip() == null || candidate.clip().isBlank()) {
                continue;
            }
            if (weapon.armDraw(candidate.clip(), candidate.durationSeconds())) {
                return candidate;
            }
        }
        return null;
    }
}
