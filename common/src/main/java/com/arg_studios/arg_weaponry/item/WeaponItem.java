package com.arg_studios.arg_weaponry.item;

import com.arg_studios.arg_weaponry.features.magazine_override.MagazineAmmoReturn;
import com.arg_studios.arg_weaponry.features.magazine_override.MagazineOverrideResolver;
import com.arg_studios.arg_weaponry.features.tooltip.GunTooltipBuilder;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.weapon.AmmoCapacity;
import com.arg_studios.arg_weaponry.weapon.AmmunitionPolicy;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.arg_studios.arg_weaponry.weapon.state.FireMode;
import com.arg_studios.arg_weaponry.weapon.state.WeaponComponents;
import com.arg_studios.arg_weaponry.weapon.state.WeaponState;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Item.TooltipContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

import java.util.function.Consumer;

/**
 * The Minecraft item that represents one weapon definition.
 *
 * <p>The item carries only what is shared by every stack of that weapon: the owning content pack and the
 * parsed definition. Per-stack values live in the {@code arg_weaponry:weapon_state} data component and
 * are read through the helpers below, so two stacks of the same weapon are independent and no mutable
 * ammunition or fire-mode field exists on the item.</p>
 *
 * <p>No gameplay behaviour is implemented yet; the helpers only read and construct state.</p>
 */
public class WeaponItem extends Item {

    private final ContentPack pack;
    private final WeaponDefinition definition;

    public WeaponItem(ContentPack pack, WeaponDefinition definition, Item.Properties properties) {
        super(properties);
        this.pack = pack;
        this.definition = definition;
    }

    /**
     * Seeds the stack with the weapon's declared {@code default_attachments} the first time the server sees it.
     *
     * <p>One call into the attachment subsystem, guarded inside it by a per-stack marker, so this method costs a component
     * lookup per tick and nothing else. It runs on the logical server only - {@code inventoryTick} with a
     * {@code ServerLevel} is never called on a client - which is what keeps the authoritative installation state on the
     * server.</p>
     *
     * @param stack  the stack being ticked
     * @param level  the server level
     * @param owner  the holder
     * @param slot   the equipment slot it occupies, may be {@code null}
     */
    @Override
    public void inventoryTick(ItemStack stack, net.minecraft.server.level.ServerLevel level,
                              net.minecraft.world.entity.Entity owner,
                              net.minecraft.world.entity.EquipmentSlot slot) {
        super.inventoryTick(stack, level, owner, slot);
        int seeded = com.arg_studios.arg_weaponry.attachment.weapon.AttachmentDefaults.seed(stack, pack, definition);
        // Trees written before the slot rule existed can still hold a duplicate (a second optic nested in the first
        // optic's mount). This drops only structurally impossible paths; it never touches an install whose definition
        // merely stopped loading. Cheap for the ordinary one-attachment weapon.
        boolean repaired = com.arg_studios.arg_weaponry.attachment.weapon.AttachmentTreeRepair.repairStack(stack);
        // [magazine_override] Both calls above can change the gun's fitted magazine, and therefore its effective
        // capacity. When they did, clamp the loaded rounds now - the server is the only side that may write ammunition,
        // and the owner is the player who has to get the excess back.
        if ((seeded > 0 || repaired) && owner instanceof net.minecraft.server.level.ServerPlayer player) {
            MagazineAmmoReturn.enforce(player, stack);
        }
    }

    /** @return the content pack that supplied this weapon. */
    public ContentPack pack() {
        return pack;
    }

    /** @return the identity of the content pack that supplied this weapon. */
    public String packId() {
        return pack.id();
    }

    /** @return the parsed definition behind this item. */
    public WeaponDefinition definition() {
        return definition;
    }

    /**
     * The item's display name.
     *
     * <p>Vanilla would ask for {@code item.<namespace>.<path>} directly and show the key when the content pack has no
     * translation for it. This override keeps the translation when there is one and otherwise shows the {@code weapon_name}
     * the definition already declares, so an untranslated pack is readable instead of showing a key.</p>
     *
     * @param itemStack the stack being named
     * @return the translated name, or a readable fallback built from the declared weapon name
     */
    @Override
    public Component getName(ItemStack itemStack) {
        return ItemNames.of(getDescriptionId(), definition == null ? null : definition.name());
    }

    /**
     * Hands the client the planned gun tooltip, which it draws as one flat picture: background, header, columns, bars,
     * dividers, attachments and description.
     *
     * <p>A weapon without a {@code tooltip} block returns nothing here and adds no line in {@code appendHoverText}, so its
     * tooltip stays exactly the vanilla one.</p>
     *
     * @param stack the stack being hovered
     * @return the tooltip image, or empty when the weapon declares no tooltip block
     */
    @Override
    public java.util.Optional<net.minecraft.world.inventory.tooltip.TooltipComponent> getTooltipImage(ItemStack stack) {
        if (definition == null) {
            return java.util.Optional.empty();
        }
        GunTooltipBuilder.Plan plan = GunTooltipBuilder.plan(definition, ammoCapacity(stack), shiftDown(),
                net.minecraft.locale.Language.getInstance()::has, (key, fallback) -> ItemNames.of(key, fallback).getString());
        return plan == null ? java.util.Optional.empty()
                : java.util.Optional.of(new com.arg_studios.arg_weaponry.features.tooltip.GunTooltipImage(plan));
    }

    /**
     * @return whether the player is holding either Shift key; it reveals the tooltip's extra details
     */
    private static boolean shiftDown() {
        return InputConstants.isKeyDown(InputConstants.KEY_LSHIFT)
                || InputConstants.isKeyDown(InputConstants.KEY_RSHIFT);
    }

    // --- weapon state ---

    /**
     * Derives the ammunition capacity of a definition.
     *
     * <p>The definition is the only source of capacity; nothing here knows about a specific weapon. A
     * weapon type that declares no {@code ammo_capacity} (for example a melee weapon) deliberately yields
     * {@code null}: the fallback does not invent a magazine.</p>
     *
     * @param definition the definition to read, may be {@code null}
     * @return the declared capacity - finite or unlimited - or {@code null} when none is declared
     */
    public static AmmoCapacity ammoCapacity(WeaponDefinition definition) {
        return AmmunitionPolicy.capacityOf(definition);
    }

    /**
     * The numeric bound a stored ammunition count is clamped into.
     *
     * <p>Finite weapons report their magazine size, unlimited weapons report
     * {@link Integer#MAX_VALUE} (see {@link AmmoCapacity#clampBound()}) and a weapon without a declared capacity
     * reports {@code 0}, which keeps every stored count at zero. This is a clamping bound only: whether firing or
     * reloading is allowed is decided by {@code WeaponActionRules} from the {@link AmmoCapacity} itself, never from
     * this number.</p>
     *
     * @param definition the definition to read, may be {@code null}
     * @return the clamp bound, never negative
     */
    public static int magazineCapacity(WeaponDefinition definition) {
        return AmmunitionPolicy.clampBound(definition);
    }

    /**
     * @param definition the definition to derive the state from, may be {@code null}
     * @return the state a fresh stack of that weapon starts with (full magazine, {@link FireMode#SINGLE}); an
     *         unlimited weapon starts at zero rounds because it never needs any
     */
    public static WeaponState defaultStateFor(WeaponDefinition definition) {
        return AmmunitionPolicy.initialState(definition);
    }

    /**
     * The ammunition count an animation condition must see for a stack.
     *
     * <p>{@code idle_anims} and {@code fire_anims} are selected with {@code ammoCount <op> <n>} expressions. For a
     * finite weapon the count is the stored one; for an unlimited weapon - which can never be empty - it is
     * {@link AmmoCapacity#UNLIMITED_ANIMATION_COUNT}, so the non-empty clips are selected and the empty clips never
     * are. A weapon without a declared capacity reports its stored count, which is zero.</p>
     *
     * @param definition the definition of the held weapon, may be {@code null}
     * @param state      the stored state, may be {@code null}
     * @return the count to hand to the animation selectors
     */
    public static int animationAmmoCount(WeaponDefinition definition, WeaponState state) {
        return AmmunitionPolicy.animationCount(definition, state);
    }

    /** @return the ammunition capacity declared by this weapon's definition, or {@code null} when none is. */
    public AmmoCapacity ammoCapacity() {
        return ammoCapacity(definition);
    }

    /**
     * The ammunition capacity this stack's fitted magazine gives it.
     *
     * <p>A gun's definition declares the magazine it ships with. A fitted attachment may replace that through the
     * {@code magazine_override} feature, so every rule that depends on the capacity - firing, reloading, the HUD, the
     * animation conditions - has to read it from the stack, not from the definition. This method is that read:
     * {@code MagazineOverrideResolver} combines the definition with the stack's own attachment tree, exactly the same way
     * on the client and on the server, so both sides always agree.</p>
     *
     * <p>A weapon that does not declare the feature costs one cached lookup and gets its definition's capacity back
     * unchanged.</p>
     *
     * @param stack the stack to read, may be {@code null} (then the definition's own capacity is used)
     * @return the effective capacity - finite or unlimited - or {@code null} when none is declared
     */
    public AmmoCapacity ammoCapacity(ItemStack stack) {
        return ammoCapacity(definition, stack);
    }

    /**
     * @param definition the definition to read, may be {@code null}
     * @param stack      the stack whose fitted attachments decide the magazine, may be {@code null}
     * @return the effective capacity - finite or unlimited - or {@code null} when none is declared
     */
    public static AmmoCapacity ammoCapacity(WeaponDefinition definition, ItemStack stack) {
        return MagazineOverrideResolver.resolve(definition, stack).ammoCapacity();
    }

    /**
     * @param stack the stack to read, may be {@code null}
     * @return the clamp bound of this stack's effective capacity; see {@link #magazineCapacity(WeaponDefinition)}
     */
    public int magazineCapacity(ItemStack stack) {
        AmmoCapacity capacity = ammoCapacity(stack);
        return capacity == null ? 0 : capacity.clampBound();
    }

    /**
     * The definition this stack's fitted magazine configures.
     *
     * <p>It is the gun's own definition with the effective {@code reload_sequences} and the five effective animation
     * lists, so every selector that already reads a {@link WeaponDefinition} - the reload planner, idle and firing
     * selection, draw and holster, inspection - automatically plays what the fitted magazine asks for. The same instance
     * is returned when nothing differs, so a gun without the feature (or a configuration that matches no override) pays
     * no allocation.</p>
     *
     * @param stack the stack whose fitted attachments decide the animations, may be {@code null}
     * @return the configured definition, or the definition itself when nothing applies
     */
    public WeaponDefinition configuredDefinition(ItemStack stack) {
        return MagazineOverrideResolver.resolve(definition, stack).configured(definition);
    }

    /** @return the clamp bound of this weapon's capacity; see {@link #magazineCapacity(WeaponDefinition)}. */
    public int magazineCapacity() {
        return magazineCapacity(definition);
    }

    /** @return the ammunition count the animation selectors should see for this stack. */
    public int animationAmmoCount(ItemStack stack) {
        return animationAmmoCount(definition, state(stack), ammoCapacity(stack));
    }

    /**
     * @param definition the definition to read, may be {@code null}
     * @param state      the stored state, may be {@code null}
     * @param capacity   the stack's effective capacity, may be {@code null}
     * @return the ammunition count the animation selectors should see
     */
    public static int animationAmmoCount(WeaponDefinition definition, WeaponState state, AmmoCapacity capacity) {
        return AmmunitionPolicy.animationCount(definition, state, capacity);
    }

    /** @return the state a fresh stack of this weapon starts with. */
    public WeaponState defaultState() {
        return defaultStateFor(definition);
    }

    /**
     * Reads the stored state of a stack.
     *
     * <p>Uses the registered component, so the value is whatever the stack carries; when the stack has no
     * stored component, vanilla resolves the item's declared default, which is exactly the state this
     * weapon was registered with. The result is never {@code null} for a weapon item.</p>
     *
     * @param stack the stack to read
     * @return the current state, or this weapon's default when the stack carries none
     */
    public WeaponState state(ItemStack stack) {
        WeaponState stored = WeaponComponents.get(stack);
        return stored == null ? defaultState() : stored;
    }

    /**
     * Builds a replacement state with a different ammunition count.
     *
     * <p>The count is clamped into {@code [0, magazineCapacity()]}, i.e. into the declared magazine size for a finite
     * weapon and into the whole {@code int} range for an unlimited one. This constructs a value; it does not write to
     * the stack.</p>
     *
     * @param stack the stack whose other state fields are kept
     * @param ammo  the requested ammunition count
     * @return the replacement state
     */
    public WeaponState stateWithAmmo(ItemStack stack, int ammo) {
        return state(stack).withAmmo(Math.clamp(ammo, 0, magazineCapacity(stack)));
    }

    /**
     * Builds a replacement state with a different fire mode.
     *
     * @param stack    the stack whose other state fields are kept
     * @param fireMode the new fire mode
     * @return the replacement state
     */
    public WeaponState stateWithFireMode(ItemStack stack, FireMode fireMode) {
        return state(stack).withFireMode(fireMode);
    }
}
