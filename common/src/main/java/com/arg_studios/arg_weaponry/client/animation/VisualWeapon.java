package com.arg_studios.arg_weaponry.client.animation;

import com.arg_studios.arg_weaponry.attachment.persistence.AttachmentState;
import com.arg_studios.arg_weaponry.attachment.persistence.AttachmentStorage;
import com.arg_studios.arg_weaponry.features.magazine_override.MagazineOverrideResolver;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.arg_studios.arg_weaponry.weapon.animation.BoneInfluence;
import com.arg_studios.arg_weaponry.weapon.animation.MovementLayer;
import com.arg_studios.arg_weaponry.weapon.animation.MovementState;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import com.arg_studios.arg_weaponry.weapon.handoff.WeaponIdentity;
import net.minecraft.world.item.ItemStack;

/**
 * One weapon that is being drawn in a hand: a stack snapshot, its definition, and <strong>its own animator</strong>.
 *
 * <p>This is the central difference from the subsystem it replaces. Previously there was one animator per hand, so a weapon
 * switch reset the animator that belonged to the outgoing weapon - which both destroyed its final pose and forced the
 * incoming weapon to start from a clip that had never been rendered. Here every visual weapon owns an animator for as long as
 * it is the visual weapon, so:</p>
 * <ul>
 *     <li>the outgoing weapon keeps animating (and its holster clip keeps playing) while the player already asked for a
 *     different slot;</li>
 *     <li>the incoming weapon gets a brand new animator, whose idle clip has never been sampled, so its draw clip starts at its
 *     authored first frame instead of fading in from an idle pose that was invented in the same tick;</li>
 *     <li>losing either weapon simply discards that one animator; nothing is shared, so nothing can be reset from under
 *     another weapon.</li>
 * </ul>
 *
 * <p>The stack is a <em>snapshot</em>. The outgoing weapon therefore survives its stack being replaced or removed from the
 * inventory for the length of its holster, which is exactly what the renderer needs.</p>
 */
public final class VisualWeapon {

    private final ItemStack stack;
    private final ContentPack pack;
    private final WeaponDefinition definition;
    private final WeaponIdentity identity;
    private final WeaponViewController animator;

    /** The support-hand pose overlay of this weapon, with its own blend ramp. */
    private final com.arg_studios.arg_weaponry.client.render.GripPoseRuntime gripPose =
            new com.arg_studios.arg_weaponry.client.render.GripPoseRuntime();

    /** When the grip pose was last evaluated, in {@link System#nanoTime()} units. */
    private long lastGripNanos;
    private final int ammoAtAdoption;

    /** The attachment state the cached animation definition belongs to, or {@code null} before the first resolve. */
    private AttachmentState animationsState;

    /** The definition with the fitted magazine's animation lists applied, or {@code null} until resolved. */
    private WeaponDefinition animations;

    /**
     * The pose the weapon this one replaced was last drawn with, or {@code null}.
     *
     * <p>It is the cross-fade source of the armed draw clip, which is what keeps the hand-off continuous: the incoming weapon
     * is first drawn exactly where the outgoing one ended, and the raise eases in from there.</p>
     */
    private final WeaponPose carriedPose;

    /**
     * Creates a visual weapon and starts its idle playback immediately, so the weapon is renderable from the very first frame
     * after it is adopted.
     *
     * @param stack      the stack to draw; copied, never stored by reference
     * @param pack       the content pack that owns the weapon
     * @param definition the weapon definition
     * @param identity   the identity this visual weapon represents
     * @param ammoCount  the stack's ammunition count at adoption
     */
    VisualWeapon(ItemStack stack, ContentPack pack, WeaponDefinition definition, WeaponIdentity identity, int ammoCount) {
        this(stack, pack, definition, identity, ammoCount, null, null);
    }

    /**
     * Creates a visual weapon, optionally carrying the pose of the weapon it replaces.
     *
     * @param stack       the stack to draw; copied, never stored by reference
     * @param pack        the content pack that owns the weapon
     * @param definition  the weapon definition
     * @param identity    the identity this visual weapon represents
     * @param ammoCount   the stack's ammunition count at adoption
     * @param carriedPose the last drawn pose of the outgoing weapon, may be {@code null}
     */
    VisualWeapon(ItemStack stack, ContentPack pack, WeaponDefinition definition, WeaponIdentity identity, int ammoCount,
                 WeaponPose carriedPose) {
        this(stack, pack, definition, identity, ammoCount, carriedPose, null);
    }

    /**
     * Creates a visual weapon, optionally carrying the pose and the locomotion track of the weapon it replaces.
     *
     * <p>Both are continuations, and they are deliberately different things: {@code carriedPose} is a <em>single</em> base pose
     * the draw clip fades in from, while {@code locomotionTimeline} is the walking/running <em>state</em> - phase, direction
     * weights, playback rate and overlay weight. A player who swaps weapons while walking keeps walking, so the new weapon has
     * to continue that track instead of starting a fresh cycle at phase zero and fading its overlay in from nothing.</p>
     *
     * @param stack              the stack to draw; copied, never stored by reference
     * @param pack               the content pack that owns the weapon
     * @param definition         the weapon definition
     * @param identity           the identity this visual weapon represents
     * @param ammoCount          the stack's ammunition count at adoption
     * @param carriedPose        the last drawn pose of the outgoing weapon, may be {@code null}
     * @param locomotionTimeline the outgoing weapon's locomotion state, may be {@code null}
     */
    VisualWeapon(ItemStack stack, ContentPack pack, WeaponDefinition definition, WeaponIdentity identity, int ammoCount,
                 WeaponPose carriedPose, MovementLayer.Timeline locomotionTimeline) {
        this.stack = stack.copy();
        this.pack = pack;
        this.definition = definition;
        this.identity = identity;
        this.ammoAtAdoption = ammoCount;
        this.carriedPose = carriedPose;
        this.animator = new WeaponViewController();
        this.animator.activate(new WeaponViewController.Owner(identity.slot(), identity.itemId()), pack,
                animationDefinition(), ammoCount);
        // [Movement] The walk is the player's, not the weapon's: continue the track the outgoing weapon was playing.
        this.animator.carryLocomotionFrom(locomotionTimeline);
    }

    /** @return the snapshot the renderer must draw. Never mutated. */
    public ItemStack stack() {
        return stack;
    }

    /** @return the content pack that owns the weapon. */
    public ContentPack pack() {
        return pack;
    }

    /** @return the weapon definition. */
    public WeaponDefinition definition() {
        return definition;
    }

    /** @return the identity this visual weapon represents. */
    public WeaponIdentity identity() {
        return identity;
    }

    /** @return the ammunition count the weapon had when it was adopted. */
    public int ammoAtAdoption() {
        return ammoAtAdoption;
    }

    /** @return the animator that belongs to this weapon alone. */
    public WeaponViewController animator() {
        return animator;
    }

    /**
     * The definition with this weapon's fitted-magazine animation lists applied.
     *
     * <p>{@code magazine_override} may replace the reload sequence and the idle, firing, draw, holster and inspection
     * lists, and every one of those is read from a definition by the animator. Resolving the effective definition here -
     * once per attachment state, not once per frame - means the controller, the equip resolver and the inspection
     * selection all play exactly what the fitted magazine asks for, and a swap made while the weapon is held is picked up
     * on the next frame because the pose is sampled with the live stack.</p>
     *
     * @return the configured definition, or this weapon's own when nothing applies
     */
    public synchronized WeaponDefinition animationDefinition() {
        return animationDefinition(stack);
    }

    /**
     * @param liveStack the hand's current stack, or {@code null} to fall back to the adoption snapshot
     * @return the configured definition for that stack's fitted magazine
     */
    public synchronized WeaponDefinition animationDefinition(ItemStack liveStack) {
        AttachmentState state = AttachmentStorage.state(liveStack == null ? stack : liveStack);
        if (animations == null || !state.equals(animationsState)) {
            animationsState = state;
            animations = MagazineOverrideResolver.resolve(definition, state.tree()).configured(definition);
        }
        return animations;
    }

    /**
     * @param ammoCount    the ammunition count to select the idle clip with
     * @param deltaSeconds the time this tick covered
     */
    public void tick(int ammoCount, double deltaSeconds) {
        animator.setEquippedAttachments(
                com.arg_studios.arg_weaponry.attachment.muzzle.MuzzleProfiles.fittedOf(stack()));
        animator.tick(pack, animationDefinition(), ammoCount, deltaSeconds, MovementState.STILL);
    }

    /**
     * Advances this weapon's timeline by one client tick, including its movement overlay.
     *
     * @param ammoCount    the ammunition count to select the idle clip with
     * @param deltaSeconds the time the tick covered
     * @param movement     the local player's movement this tick, never {@code null}
     */
    public void tick(int ammoCount, double deltaSeconds, MovementState movement) {
        animator.setEquippedAttachments(
                com.arg_studios.arg_weaponry.attachment.muzzle.MuzzleProfiles.fittedOf(stack()));
        animator.tick(pack, animationDefinition(), ammoCount, deltaSeconds, movement);
    }

    /**
     * Advances this weapon's timeline by one client tick, including its movement overlay and its aiming state.
     *
     * @param ammoCount    the ammunition count to select the idle clip with
     * @param deltaSeconds the time the tick covered
     * @param movement     the local player's movement this tick, never {@code null}
     * @param aiming       whether the player is holding aim right now
     */
    public void tick(int ammoCount, double deltaSeconds, MovementState movement, boolean aiming) {
        animator.setEquippedAttachments(
                com.arg_studios.arg_weaponry.attachment.muzzle.MuzzleProfiles.fittedOf(stack()));
        animator.tick(pack, animationDefinition(), ammoCount, deltaSeconds, movement, aiming);
    }

    /**
     * @param ammoCount   the ammunition count to select the idle clip with
     * @param partialTick the frame's partial tick
     * @return the pose this weapon must be drawn with, or {@code null} when it animates nothing
     */
    public WeaponPose poseFor(int ammoCount, float partialTick) {
        return poseFor(ammoCount, partialTick, stack, true);
    }

    /**
     * @param ammoCount   the ammunition count to select the idle clip with
     * @param partialTick the frame's partial tick
     * @param liveStack   the hand's current stack, or {@code null} to fall back to the adoption snapshot
     * @param gripAllowed whether the grip pose may be applied this frame: {@code true} in every state, including while
     *                    the Attachments screen owns the pose, so the grip pose IK keeps holding the support hand on the
     *                    installed grip
     * @return the pose this weapon must be drawn with, or {@code null} when it animates nothing
     */
    public WeaponPose poseFor(int ammoCount, float partialTick, ItemStack liveStack, boolean gripAllowed) {
        // The animation source follows the fitted magazine; the grip composition below keeps the raw definition because it
        // reads the attachment's own grip declaration, not an animation list.
        WeaponPose pose = animator.poseFor(pack, animationDefinition(liveStack), ammoCount, partialTick);
        // [GripPose hook] The support-hand base is the installed attachment's locator; every authored arm animation is composed
        // as an offset relative to the weapon's rest pose, so the hand never leaves the grip architecture - not while idle, not
        // during a reload or an inspect, and not after one. The rest pose comes from the animator, which owns the idle selection
        // and therefore knows exactly which clip the visible animation was authored against.
        // [Grip IK] The grip is applied in every state, including while the Attachments screen owns the pose: the base is
        // solved against the pose that is drawn, so the support hand keeps holding the installed grip.
        WeaponPose rest = animator.restPose(pack, animationDefinition(liveStack), ammoCount);
        // The stack passed here is the live one: an attachment installed during the session is not in the adoption snapshot.
        return gripPose.apply(pose, liveStack == null ? stack : liveStack, pack, definition, rest,
                animator.influenceAtPartialTick(partialTick), gripElapsedSeconds(), gripAllowed);
    }

    /**
     * The authored pose of this weapon's own controller, before the grip composition.
     *
     * <p>The attachment screen hands the arm back to gameplay through a pose cross-fade, and a fade between two poses has to
     * happen before the composition: blending an already-composed pose with a raw one and composing the result again would
     * apply the locator base twice to the gameplay side of the fade.</p>
     *
     * @param ammoCount   the ammunition count that selects the idle clip
     * @param partialTick the frame's partial tick
     * @param liveStack   the hand's current stack, or {@code null} for the adoption snapshot
     * @return the authored pose, or {@code null} when nothing is playing
     */
    public WeaponPose rawPoseFor(int ammoCount, float partialTick, ItemStack liveStack) {
        return animator.poseFor(pack, animationDefinition(liveStack), ammoCount, partialTick);
    }

    /**
     * Composes a pose produced by another controller through this weapon's own grip runtime.
     *
     * <p>The attachment screen owns its own playback object ({@code AttachmentScreenVisuals}), so its start/loop/end clips
     * do not come from {@link #animator}. The grip pose IK is <strong>not</strong> switched off for them: the base is
     * solved against the pose that is being drawn - the screen clip's own gun pose - so the IK keeps working and the
     * screen clips' authored {@code left_hand} / {@code right_hand} keyframes blend with it, exactly like a reload or an
     * inspection does during gameplay.</p>
     *
     * <p>The <em>screen</em> clip's arm coverage is the influence passed in: it is what lets the authored hand keyframes
     * reach the arms (<code>positionWeight</code> weights the authored offset, and the composition's own hand-over yields
     * the arm to the authored frame once it moves away from the rest pose), while the IK base is what the hand is drawn
     * with wherever the clip holds the rest pose - the grip locator, not the weapon's rest position. Passing
     * {@link BoneInfluence#NONE} instead would freeze the hands on the gun and the animations would not play at all; the
     * gameplay clip's influence would describe a pose that is not being drawn.</p>
     *
     * <p>The attachment's own {@code blend_in} / {@code blend_out} ramp is the one shared with the gameplay composition,
     * so installing or removing a grip during the screen fades instead of snapping.</p>
     *
     * @param screenPose the pose the screen controller produced, may be {@code null}
     * @param liveStack  the hand's current stack, or {@code null} to fall back to the adoption snapshot
     * @param ammoCount  the ammunition count that selects the rest pose
     * @param influence  the screen clip's additive coverage of the arm channels on this frame
     * @return the composed pose, or {@code null} when the screen pose is {@code null}
     */
    public WeaponPose composeScreenPose(WeaponPose screenPose, ItemStack liveStack, int ammoCount,
                                        BoneInfluence influence) {
        if (screenPose == null) {
            return null;
        }
        WeaponPose rest = animator.restPose(pack, animationDefinition(liveStack), ammoCount);
        return gripPose.apply(screenPose, liveStack == null ? stack : liveStack, pack, definition, rest, influence,
                gripElapsedSeconds(), true);
    }

    /** @return the seconds since the previous grip evaluation, clamped so a stalled frame cannot jump the ramp */
    private double gripElapsedSeconds() {
        long now = System.nanoTime();
        double elapsed = lastGripNanos == 0L ? 0.0 : (now - lastGripNanos) / 1.0E9D;
        lastGripNanos = now;
        return Math.max(0.0, Math.min(0.25, elapsed));
    }

    /**
     * Starts a draw clip on this weapon's animator, at its authored speed.
     *
     * <p>This is the draw path; {@link #playHolster} starts a holster, which uses its own permission set.</p>
     *
     * @param clipName the resolved clip
     * @param seconds  the authored length of that clip, used as the window so the playback rate is exactly one
     * @return {@code true} when the clip started
     */
    public boolean playEquip(String clipName, double seconds) {
        return animator.playEquip(pack, animationDefinition(), clipName, seconds);
    }
    /**
     * Starts a holster clip on this weapon's animator, at its authored speed.
     *
     * <p>Separate from {@link #playEquip} because the holster permissions are a different set from the draw ones; the
     * animator is told which kind of clip this is.</p>
     *
     * @param clipName the resolved clip
     * @param seconds  the authored length of that clip, used as the window so the playback rate is exactly one
     * @return {@code true} when the clip started
     */
    public boolean playHolster(String clipName, double seconds) {
        return animator.playHolster(pack, animationDefinition(), clipName, seconds);
    }

    /**
     * Arms the draw clip on this weapon's animator: it is started at its first frame, faded in from the pose the weapon this
     * one replaced was last drawn with, and paused until the weapon is really drawn.
     *
     * @param clipName the resolved clip
     * @param seconds  the authored length of that clip
     * @return {@code true} when the clip was armed
     */
    public boolean armDraw(String clipName, double seconds) {
        return animator.armEquip(pack, animationDefinition(), clipName, seconds, carriedPose);
    }

    /**
     * Starts playback of an armed draw clip, from the frame in which this weapon is first drawn.
     *
     * @return {@code true} when this call started the playback
     */
    public boolean releaseDrawPlayback() {
        return animator.releaseEquipPlayback();
    }

    /** @return {@code true} while the draw clip is armed and waiting for its first rendered frame. */
    public boolean isAwaitingFirstFrame() {
        return animator.isEquipAwaitingFirstFrame();
    }

    /** @return the pose the last rendered frame of this weapon had, or {@code null}. */
    public WeaponPose lastDisplayedPose() {
        return animator.lastDisplayedPose();
    }

    /** @return {@code true} when the running equip clip reached its end. */
    public boolean equipClipFinished() {
        return animator.isEquipClipFinished();
    }

    /** Ends the running equip clip and continues this weapon's idle playback. */
    public void finishEquip() {
        animator.finishEquip(pack, animationDefinition());
    }

    /**
     * Cancels this weapon's inspection or reload, if it has one running.
     *
     * <p>The weapon's own animator owns the clip, so the cancellation has to go through it: it is the only object that can
     * hand the pose back, drop the action flags and invalidate the snapshot the next clip would otherwise fade from. A
     * weapon with nothing inspecting or reloading answers {@code false}, which lets the caller keep its existing
     * "wait for the clip" behaviour for a shot.</p>
     *
     * @return {@code true} when an inspection or a reload was running and has been cancelled
     */
    public boolean cancelAction() {
        return animator.cancelAction(pack, animationDefinition());
    }

    /** Stops playback; the weapon is no longer drawn after this call. */
    public void dispose() {
        animator.reset();
    }
}
