package com.arg_studios.arg_weaponry.features.magazine_override;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.item.AmmunitionRegistration;
import com.arg_studios.arg_weaponry.item.WeaponItem;
import com.arg_studios.arg_weaponry.weapon.AmmoCapacity;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.arg_studios.arg_weaponry.weapon.ammo.AmmunitionEntries;
import com.arg_studios.arg_weaponry.weapon.ammo.AmmunitionRegistry;
import com.arg_studios.arg_weaponry.weapon.ammo.CreativeAmmunition;
import com.arg_studios.arg_weaponry.weapon.state.WeaponComponents;
import com.arg_studios.arg_weaponry.weapon.state.WeaponState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Returns the rounds an attachment change pushed out of a magazine to the player who owns it.
 *
 * <p>{@code magazine_override} makes the capacity a property of the stack, so removing or swapping the magazine can make
 * the stored count impossible: a gun loaded to 25 rounds whose extended magazine is removed now has a 20-round magazine.
 * {@link MagazineAmmoClamp} decides the split; this class performs it on the server.</p>
 *
 * <h2>What happens to the extra rounds</h2>
 * <p>They are never deleted silently. The stored count is clamped to the new capacity and the excess is returned as real
 * ammunition items of the weapon's own {@code ammo_to_use} declaration - the first entry that resolves to a registered
 * ammunition item, skipping the Creative fallback - merged into the player's existing stacks first, then into empty
 * slots, and dropped at their feet when the inventory is full. That keeps the arithmetic honest: the player ends up with
 * exactly the rounds they had before, minus none.</p>
 *
 * <p>The one exception is a magazine the Creative ammunition fallback could have filled: those rounds never came from an
 * inventory, so they are clamped away instead of being handed back. Handing them back would create ammunition.</p>
 *
 * <h2>When it runs</h2>
 * <p>Only on the server, and only at the moment a stack's attachment tree changes: the three write paths of
 * {@code AttachmentService} (install, remove, preset/whole-tree apply), the default-attachment seeding and the tree
 * repair.</p>
 */
public final class MagazineAmmoReturn {

    /** Weapon definitions already reported as having no returnable ammunition item, so the warning appears once. */
    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    private MagazineAmmoReturn() {
    }

    /**
     * Clamps one weapon stack's loaded rounds to the capacity its fitted magazine gives it, returning the excess.
     *
     * <p>When no returnable ammunition item can be resolved the magazine is deliberately <em>not</em> clamped: leaving an
     * over-full magazine is recoverable, while deleting rounds the player cannot get back is not.</p>
     *
     * @param player the player who owns the stack, may be {@code null} (then nothing is returned and nothing is clamped)
     * @param stack  the weapon stack, may be {@code null} or not a weapon
     * @return the rounds that had to leave the magazine, {@code 0} when nothing changed
     */
    public static int enforce(ServerPlayer player, ItemStack stack) {
        if (player == null || stack == null || stack.isEmpty() || !(stack.getItem() instanceof WeaponItem weapon)) {
            return 0;
        }
        WeaponDefinition definition = weapon.definition();
        WeaponState state = WeaponComponents.get(stack);
        if (definition == null || state == null) {
            return 0;
        }
        AmmoCapacity capacity = MagazineOverrideResolver.resolve(definition, stack).ammoCapacity();
        boolean creativeSupply = CreativeAmmunition.grantsUnlimited(player.hasInfiniteMaterials(),
                AmmunitionRegistry.declaresCreativeFallback(definition));
        MagazineAmmoClamp.Resolution resolution = MagazineAmmoClamp.resolve(state.ammo(),
                capacity != null && capacity.isFinite() ? capacity.rounds() : null, creativeSupply);
        if (!resolution.overflows()) {
            return 0;
        }
        if (!resolution.returnedAsItems()) {
            // Rounds the Creative fallback supplied never came from an inventory, so they are discarded rather than
            // handed back: returning them would mint ammunition out of nothing.
            stack.set(WeaponComponents.WEAPON_STATE, state.withAmmo(resolution.kept()));
            Constants.LOG.debug("[ARG] The magazine of '{}' now holds {} round(s); the {} round(s) supplied by the"
                    + " Creative fallback were discarded", definition.name(), resolution.kept(), resolution.returned());
            return resolution.returned();
        }
        Item ammunition = returnItem(definition);
        if (ammunition == null) {
            reportOnce(definition, "The " + resolution.returned() + " round(s) an attachment change pushed out of '"
                    + definition.name() + "' cannot be returned because none of its ammo_to_use entries resolves to a"
                    + " registered ammunition item; the magazine keeps them instead of losing them");
            return 0;
        }

        stack.set(WeaponComponents.WEAPON_STATE, state.withAmmo(resolution.kept()));
        int leftover = place(player, ammunition, resolution.returned());
        if (leftover > 0) {
            player.drop(new ItemStack(ammunition, leftover), false, Prediction.SERVER_ONLY);
        }
        player.getInventory().setChanged();
        if (player.containerMenu != null) {
            player.containerMenu.broadcastChanges();
        }
        Constants.LOG.debug("[ARG] The magazine of '{}' now holds {} round(s); the {} round(s) that no longer fit were"
                + " returned", definition.name(), resolution.kept(), resolution.returned());
        return resolution.returned();
    }

    /**
     * @param definition the weapon
     * @return the ammunition item the excess is returned as: the first {@code ammo_to_use} entry that resolves to a
     *         registered ammunition item and is not the Creative fallback, or {@code null} when none does
     */
    private static Item returnItem(WeaponDefinition definition) {
        for (AmmunitionEntries entry : AmmunitionRegistry.entriesOf(definition)) {
            if (!entry.isItemId() || entry.itemId() == null || CreativeAmmunition.isFallback(entry)) {
                continue;
            }
            Identifier itemId = Identifier.fromNamespaceAndPath(entry.itemId().namespace(), entry.itemId().path());
            AmmunitionRegistration.RegisteredAmmunition registered = AmmunitionRegistration.byItemId(itemId);
            if (registered != null) {
                return registered.item();
            }
        }
        return null;
    }

    /**
     * Puts ammunition back into the player's inventory: existing compatible stacks first, then empty slots.
     *
     * <p>{@link Inventory#add(ItemStack)} is deliberately not used, for the same documented reason
     * {@code AttachmentItemTransfer} avoids it: in Creative a stack that did not actually land can be swallowed.</p>
     *
     * @param player the player
     * @param item   the ammunition item
     * @param rounds how many rounds to place
     * @return the rounds that did not fit anywhere, {@code 0} when everything was placed
     */
    private static int place(ServerPlayer player, Item item, int rounds) {
        Inventory inventory = player.getInventory();
        int remaining = rounds;
        for (int slot : searchableSlots()) {
            if (remaining <= 0) {
                break;
            }
            ItemStack existing = inventory.getItem(slot);
            if (existing.isEmpty() || !existing.is(item)) {
                continue;
            }
            int room = existing.getMaxStackSize() - existing.getCount();
            if (room <= 0) {
                continue;
            }
            int moved = Math.min(room, remaining);
            existing.grow(moved);
            remaining -= moved;
        }
        int perStack = Math.max(1, new ItemStack(item).getMaxStackSize());
        for (int slot : searchableSlots()) {
            if (remaining <= 0) {
                break;
            }
            if (!inventory.getItem(slot).isEmpty()) {
                continue;
            }
            int moved = Math.min(perStack, remaining);
            inventory.setItem(slot, new ItemStack(item, moved));
            remaining -= moved;
        }
        return Math.max(0, remaining);
    }

    /** Main inventory (0-35) and offhand (40). Armour, body and saddle never hold returned ammunition. */
    private static int[] searchableSlots() {
        int[] slots = new int[Inventory.INVENTORY_SIZE + 1];
        for (int index = 0; index < Inventory.INVENTORY_SIZE; index++) {
            slots[index] = index;
        }
        slots[Inventory.INVENTORY_SIZE] = Inventory.SLOT_OFFHAND;
        return slots;
    }

    /**
     * @param definition the weapon that could not return its excess
     * @param message    the warning, logged once per weapon
     */
    private static void reportOnce(WeaponDefinition definition, String message) {
        String key = String.valueOf(definition.authoritativeId());
        if (REPORTED.add(key)) {
            Constants.LOG.warn("[ARG] {}", message);
        }
    }
}
