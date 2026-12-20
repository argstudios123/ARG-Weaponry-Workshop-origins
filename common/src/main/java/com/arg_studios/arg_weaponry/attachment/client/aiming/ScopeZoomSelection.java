package com.arg_studios.arg_weaponry.attachment.client.aiming;

import com.arg_studios.arg_weaponry.attachment.definition.feature.AimingFeature;
import com.arg_studios.arg_weaponry.attachment.persistence.AttachmentStorage;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRepository;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

/**
 * Which magnification level the held weapon is set to, and how the zoom key advances it.
 *
 * <p>The selection itself is {@link ScopeZoomStore}'s business; this class only answers the two questions the game
 * asks - "which stack is this" and "which optic is on it" - and hands the answer to the pure store. Keeping the split
 * means every cycling and clamping rule is unit tested without a client.</p>
 *
 * <h2>Which optic supplies the levels</h2>
 * <p>It is resolved from the stack's installed attachment tree through {@code AttachmentAimZoom}, so it is the optic that
 * is actually fitted to the weapon in hand - never an attachment that happens to be loaded, and never the weapon's own
 * configuration. A weapon with no optical attachment, or with one that declares no {@code Aiming} feature, has no levels
 * at all and therefore aims exactly as it did before this class existed.</p>
 *
 * <h2>Lifetime</h2>
 * <p>The selection survives stack-object replacement (inventory synchronization) and weapon switching, because it is keyed
 * on the slot and the item id rather than on the stack instance. It does <strong>not</strong> survive leaving the world or
 * restarting the game: nothing is written to the item, so it is not part of inventory serialization.</p>
 */
public final class ScopeZoomSelection {

    private static final ScopeZoomStore STORE = new ScopeZoomStore();

    private ScopeZoomSelection() {
    }

    /**
     * The result of one zoom-key press.
     *
     * @param index      the new zero-based level index
     * @param zoom       the magnification factor of that level
     * @param levelCount how many levels the optic offers
     */
    public record CycleResult(int index, double zoom, int levelCount) {

        /** @return the factor as the player reads it, for example {@code "4"}. */
        public String label() {
            return ScopeZoomStore.label(zoom);
        }
    }

    /**
     * @param player the local player, may be {@code null}
     * @param stack  the stack in the main hand, may be {@code null}
     * @return the identity the selection is stored under
     */
    public static ScopeZoomStore.StackKey keyOf(LocalPlayer player, ItemStack stack) {
        int slot = player == null ? -1 : player.getInventory().getSelectedSlot();
        String itemId = stack == null || stack.isEmpty() ? ""
                : String.valueOf(BuiltInRegistries.ITEM.getKey(stack.getItem()));
        // Which optic supplies the levels is part of the identity: two scopes with the same number of levels must not share
        // a selection, or fitting a different optic would silently keep the previous one's level.
        com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall optic =
                com.arg_studios.arg_weaponry.attachment.client.aiming.AttachmentAimZoom.aimingInstallFor(
                        com.arg_studios.arg_weaponry.attachment.persistence.AttachmentStorage.tree(stack),
                        com.arg_studios.arg_weaponry.attachment.registry.AttachmentRepository.registry());
        String opticId = optic == null ? "" : optic.attachmentId().asString();
        return new ScopeZoomStore.StackKey(slot, itemId, opticId);
    }

    /**
     * @param player  the local player
     * @param stack   the held stack
     * @param feature the optic's {@code Aiming} feature
     * @return the level index the aim should use, always valid for that feature
     */
    public static int indexFor(LocalPlayer player, ItemStack stack, AimingFeature feature) {
        if (feature == null) {
            return 0;
        }
        return STORE.index(keyOf(player, stack), feature.levelCount());
    }

    /**
     * @param player  the local player
     * @param stack   the held stack
     * @param feature the optic's {@code Aiming} feature
     * @return the magnification factor of the selected level, or the feature's first level when it offers only one
     */
    public static double zoomFor(LocalPlayer player, ItemStack stack, AimingFeature feature) {
        return feature == null ? 0.0D : feature.zoomAt(indexFor(player, stack, feature));
    }

    /**
     * Advances the held weapon to the next magnification level of its optic.
     *
     * @param player the local player
     * @param stack  the held stack
     * @return the new selection, or {@code null} when there is nothing to cycle (no optic, no {@code Aiming} feature, or a
     *         single level)
     */
    public static CycleResult cycle(LocalPlayer player, ItemStack stack) {
        AimingFeature feature = AttachmentAimZoom.aimingFor(AttachmentStorage.tree(stack),
                AttachmentRepository.registry());
        if (feature == null || !feature.hasMultipleLevels()) {
            return null;
        }
        int index = STORE.cycle(keyOf(player, stack), feature.levelCount());
        return new CycleResult(index, feature.zoomAt(index), feature.levelCount());
    }

    /**
     * Advances the held weapon by one clamped scroll step.
     *
     * <p>Unlike {@link #cycle(LocalPlayer, ItemStack)} this never wraps: at the first or last level it returns
     * {@code null}, which lets the scroll handler consume the event without changing the selection.</p>
     *
     * @param player    the local player
     * @param direction the step direction; only its sign is used
     * @return the new selection, or {@code null} when the step was clamped at an end or there is nothing to step
     */
    public static CycleResult step(LocalPlayer player, int direction) {
        if (player == null || direction == 0) {
            return null;
        }
        ItemStack stack = player.getMainHandItem();
        AimingFeature feature = AttachmentAimZoom.aimingFor(AttachmentStorage.tree(stack),
                AttachmentRepository.registry());
        if (feature == null || !feature.hasMultipleLevels()) {
            return null;
        }
        ScopeZoomStore.StackKey key = keyOf(player, stack);
        int levelCount = feature.levelCount();
        int current = STORE.index(key, levelCount);
        int next = ScopeZoomStore.step(current, levelCount, direction);
        if (next == current) {
            return null;
        }
        STORE.set(key, next);
        return new CycleResult(next, feature.zoomAt(next), levelCount);
    }

    /**
     * The selected magnification of a stack, for a HUD readout that does not want to know about indices.
     *
     * @param player the local player
     * @param stack  the held stack
     * @return the factor, or {@code 0} when the weapon carries no optical attachment
     */
    public static double selectedZoom(LocalPlayer player, ItemStack stack) {
        AimingFeature feature = AttachmentAimZoom.aimingFor(AttachmentStorage.tree(stack),
                AttachmentRepository.registry());
        return zoomFor(player, stack, feature);
    }

    /** Forgets every selection; called when the world unloads or the content reloads. */
    public static void reset() {
        STORE.clear();
    }

    /**
     * Forgets the selection of one stack, because the optic installed on it changed.
     *
     * <p>Called when the server accepts an install, a removal or a preset load: the magnification levels belong to the
     * optic that was fitted, so the next optic starts at its own first level instead of inheriting a level index that
     * happened to exist on its predecessor.</p>
     *
     * @param player the local player, may be {@code null}
     * @param stack  the stack whose optic changed, may be {@code null}
     */
    public static void forget(LocalPlayer player, ItemStack stack) {
        STORE.forget(keyOf(player, stack));
    }

    /** @return the number of stacks with a recorded selection, for diagnostics and tests. */
    public static int trackedStacks() {
        return STORE.size();
    }
}
