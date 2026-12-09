package com.arg_studios.arg_weaponry.features.model_part_visibility;

/**
 * The render context one bone is about to be drawn in.
 *
 * <p>A {@code model_part_visibility} rule is a condition on the context, and the context is what the renderer knows: it
 * knows whether it is walking an item on its own or the attachment stack of a gun. Keeping that knowledge in one small
 * value means the rules never inspect a renderer, a stack or a player - they only compare a declared value with a state
 * value, which is why the whole decision can be asserted headlessly.</p>
 *
 * <p>Today the only state a rule can test is {@link #isAttachedToWeapon()}; a future state (in hand, aiming, first
 * person, …) is added here as one more component plus one more case in
 * {@link ModelPartVisibilityFeature.ModelPartRule#matches(RenderState)}, and nothing else changes.</p>
 *
 * @param isAttachedToWeapon {@code true} when the item is drawn as part of a gun's attachment stack, {@code false} when
 *                           it is drawn on its own
 */
public record RenderState(boolean isAttachedToWeapon) {

    /**
     * The item is drawn on its own: any display context of the item itself - first and third person hand, GUI/inventory,
     * ground, item frame/fixed, shelf, head - and the display editor's standalone preview.
     */
    public static final RenderState STANDALONE = new RenderState(false);

    /**
     * The item is drawn as part of a gun's attachment stack: on the gun, in hand, in the GUI, everywhere the gun renders.
     */
    public static final RenderState ON_WEAPON = new RenderState(true);

    /**
     * @param isAttachedToWeapon whether the item is drawn as part of a gun's attachment stack
     * @return the shared instance of that state
     */
    public static RenderState of(boolean isAttachedToWeapon) {
        return isAttachedToWeapon ? ON_WEAPON : STANDALONE;
    }

    /**
     * @param state a state, may be {@code null}
     * @return whether that state means "part of a gun's attachment stack"; a missing state is read as standalone
     */
    public static boolean attached(RenderState state) {
        return state != null && state.isAttachedToWeapon();
    }
}
