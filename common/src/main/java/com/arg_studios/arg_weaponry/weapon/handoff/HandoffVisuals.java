package com.arg_studios.arg_weaponry.weapon.handoff;

/**
 * The visual weapon side of a handoff: what is being drawn, and how its animation is started, observed and ended.
 *
 * <p>One implementation exists per hand and owns the visual weapon registry; the state machine never touches a stack, a
 * model or a pose. The contract is intentionally narrow:</p>
 * <ul>
 *     <li>{@link #adopt(WeaponIdentity)} and {@link #release()} are the <em>only</em> two ways the visual weapon can change,
 *     and both are called only at the handoff boundary or on a reset - never mid-frame from a renderer;</li>
 *     <li>{@link #playHolster()} and {@link #playDraw()} report whether the weapon actually has a usable clip, so a
 *     missing animation is a decision the state machine makes, not a silently stuck weapon;</li>
 *     <li>{@link #holsterFinished()} and {@link #drawFinished()} are the only completion signals. They are polled, so a
 *     completion cannot arrive twice or after its session was superseded;</li>
 *     <li>{@link #settleDraw()} returns the incoming weapon to its idle playback using that weapon's own animator.</li>
 * </ul>
 * <p>Every method is called from the client tick thread only.</p>
 */
public interface HandoffVisuals {

    /**
     * The identity of the weapon this hand is <em>drawing</em>, which is not necessarily the one the inventory selects.
     *
     * <p>This is a pure query, and it must stay one: an implementation that adopts the live stack while answering it
     * destroys the only fact the state machine needs in order to tell "nothing is drawn yet, so a weapon that becomes held
     * has to be drawn" apart from "the drawn weapon is already the selected one". The previous implementation did exactly
     * that, and the consequence was that a weapon picked up from a non-weapon slot never played its draw clip.</p>
     *
     * @return the identity of the weapon currently drawn, or {@link WeaponIdentity#NONE} when nothing is drawn
     */
    WeaponIdentity visualIdentity();

    /**
     * Retires the outgoing visual weapon and makes the given one active, with its own animator, before the next frame is
     * rendered. {@link WeaponIdentity#NONE} releases the visual weapon entirely, so rendering falls back to the live hand.
     *
     * @param identity the weapon that becomes the visual weapon
     */
    void adopt(WeaponIdentity identity);

    /** Drops the visual weapon; rendering falls back to the live hand. */
    void release();

    /**
     * Starts the active weapon's holster clip from its first frame.
     *
     * @return the authored length of the clip that started, or {@code 0} when the weapon declares no holster clip that the
     *         animation resource can provide
     */
    double playHolster();

    /** @return {@code true} when the running holster clip has reached its end. */
    boolean holsterFinished();

    /** Stops the running holster clip and returns the weapon to idle playback, without changing the visual weapon. */
    void stopHolster();

    /**
     * Arms the active weapon's draw clip: it is started at its first frame and paused there, so no frame of it is consumed
     * before the weapon is actually drawn.
     *
     * <p>The weapon must have been adopted before this call. The clip fades in from the pose the outgoing weapon was last
     * drawn with, which is what makes the boundary continuous. The owner releases it with {@link #releaseDraw()} from the
     * frame in which the weapon is really drawn, so the first drawn frame is the clip's first frame.</p>
     *
     * @return the authored length of the clip that was armed, or {@code 0} when the weapon declares no draw clip that the
     *         animation resource can provide
     */
    double playDraw();

    /**
     * Starts playback of the draw clip armed with {@link #playDraw()}.
     *
     * @return {@code true} when this call started a paused clip
     */
    boolean releaseDraw();

    /** @return {@code true} when the running draw clip has reached its end. */
    boolean drawFinished();

    /** Ends the draw clip and continues the weapon's idle playback. */
    void settleDraw();

    /**
     * Cancels the weapon action - an inspection or a reload - that currently owns the drawn weapon's playback.
     *
     * <p>This is what makes an item change an <em>interrupt</em> instead of a wait. The player pressing Q, selecting
     * another hotbar slot, or any other path that replaces the held weapon ends the old action on that transition; without
     * it the outgoing weapon kept its inspection or reload clip - and the client-side state that goes with it - and the
     * player could not use the newly selected item until the clip had finished on its own.</p>
     *
     * <p>The caller then starts the holster (or, with no holster clip, the boundary) as usual, so the cancelled action is
     * replaced by the weapon's own put-away animation. A shot is <em>not</em> cancelled: it is short, and the existing
     * behaviour of letting it finish is unchanged.</p>
     *
     * @return {@code true} when an inspection or a reload was running and has been cancelled, {@code false} when nothing
     *         was cancelled (so the caller decides whether to wait, as it did before)
     */
    default boolean cancelAction() {
        return false;
    }
}
