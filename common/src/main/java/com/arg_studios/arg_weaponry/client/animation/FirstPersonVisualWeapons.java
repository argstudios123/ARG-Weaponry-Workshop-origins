package com.arg_studios.arg_weaponry.client.animation;

import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import com.arg_studios.arg_weaponry.weapon.equip.OffhandRestriction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/**
 * The rendering-facing face of the handoff subsystem: the one question the first-person pass and the camera hook ask.
 *
 * <p>Before the rewrite this class did not exist, and every renderer read {@code player.getItemInHand(hand)} directly. That
 * single line was the structural reason the outgoing weapon could not be drawn: the moment the player's slot changed, the
 * renderer had nothing left that described the weapon it was supposed to be playing the holster of. The visual weapon
 * registry answers the question instead, so the renderer keeps drawing the outgoing weapon until the handoff boundary and
 * the incoming weapon from the boundary on.</p>
 *
 * <p>Every method is a pure read of state that the client tick owns; nothing here ticks, adopts or mutates anything except
 * {@link #release(InteractionHand)}, which is the lifecycle call a hand that stops holding a weapon makes.</p>
 */
public final class FirstPersonVisualWeapons {

    private FirstPersonVisualWeapons() {
    }

    /**
     * @param hand the hand being rendered
     * @return the stack this mod must draw for that hand: the visual weapon's snapshot, the live stack when that hand draws
     *         no visual weapon, or {@link ItemStack#EMPTY} when nothing may be drawn at all
     */
    public static ItemStack stackFor(InteractionHand hand) {
        return VisualWeapons.instance().stackFor(hand);
    }

    /**
     * The stack a rendered frame must draw in one hand, including the rule that a weapon may not be shown in the offhand.
     *
     * <p>The offhand has no handoff of its own: nothing defers its slot change and nothing keeps an outgoing weapon alive
     * for it. A weapon this mod owns can therefore only appear there for the frame or two between a client-side prediction
     * (or a command, or another mod) and the server's correction, and drawing it would leave a fake weapon in the left hand
     * that outlives the stack - the visual weapon registry would keep it and the vanilla hand would keep showing its item.
     * While the offhand restriction is on, that hand draws nothing for such a stack, and the visual weapon it may have
     * adopted is released on the spot.</p>
     *
     * <p>Every other stack is returned untouched, so vanilla offhand items, shields, totems and other mods' weapons keep
     * exactly the behaviour they have without this class.</p>
     *
     * @param hand the hand being rendered
     * @return the stack to draw, or {@link ItemStack#EMPTY} when this hand must draw nothing
     */
    public static ItemStack renderStack(InteractionHand hand) {
        ItemStack stack = VisualWeapons.instance().stackFor(hand);
        if (hand == InteractionHand.OFF_HAND && OffhandRestriction.isEnabled() && OffhandRestriction.isRestricted(stack)) {
            release(hand);
            return ItemStack.EMPTY;
        }
        return stack;
    }

    /**
     * @param hand        the hand being rendered
     * @param partialTick the frame's partial tick
     * @return the pose the visual weapon must be drawn with, or {@code null} when it animates nothing
     */
    public static WeaponPose poseFor(InteractionHand hand, float partialTick) {
        return VisualWeapons.instance().poseFor(hand, partialTick);
    }

    /**
     * The authored gameplay pose of one hand, before the grip composition.
     *
     * @param hand        the hand
     * @param partialTick the frame's partial tick
     * @return the authored pose, or {@code null} when the hand draws no visual weapon
     */
    public static WeaponPose rawPoseFor(InteractionHand hand, float partialTick) {
        return VisualWeapons.instance().rawPoseFor(hand, partialTick);
    }

    /**
     * Composes the attachment screen's pose through the active weapon's grip runtime.
     *
     * @param hand       the hand being drawn
     * @param screenPose the pose the screen controller produced, may be {@code null}
     * @param influence  the screen clip's additive coverage of the arm channels on this frame
     * @return the composed pose, or {@code null} when there is no screen pose
     */
    public static WeaponPose composeScreenPose(InteractionHand hand, WeaponPose screenPose,
                                               com.arg_studios.arg_weaponry.weapon.animation.BoneInfluence influence) {
        return VisualWeapons.instance().composeScreenPose(hand, screenPose, influence);
    }

    /**
     * Drops the visual weapon of a hand that no longer holds one, so the next frame falls back to the live hand.
     *
     * @param hand the hand
     */
    public static void release(InteractionHand hand) {
        VisualWeapons.instance().release(hand);
    }
}
