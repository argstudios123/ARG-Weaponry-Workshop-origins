package com.arg_studios.arg_weaponry.weapon.equip;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.attachment.muzzle.MuzzleProfiles;
import com.arg_studios.arg_weaponry.features.sounds.EquippedSoundRules;
import com.arg_studios.arg_weaponry.features.sounds.SoundSelection;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.arg_studios.arg_weaponry.weapon.audio.WeaponSoundKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Set;

/**
 * Server-side broadcast of the draw and holster sounds other players are meant to hear.
 *
 * <p>Same shape as {@code WeaponSoundBroadcast}, which does this for the gunshot: the identifier the weapon declares for the
 * key is played at the player's eyes with the player excluded, so everyone nearby hears it positionally and the player
 * themselves - whose own client plays the view-model sound locally - never hears it twice.</p>
 *
 * <p>Nothing is substituted: an undeclared key is silent for everyone, and an identifier the clients cannot resolve is
 * simply not played there (a content pack is a resource pack; a client that lacks it hears nothing, exactly like a
 * vanilla resource pack it does not have).</p>
 */
public final class EquipSoundBroadcast {

    private EquipSoundBroadcast() {
    }

    /**
     * @param player        the player who drew the weapon
     * @param definition    the weapon being drawn, may be {@code null}
     * @param firstDraw     whether this is the stack's first draw, which selects {@code sounds.draw_first}
     * @param emptyMagazine whether the magazine is empty, which selects {@code sounds.draw_empty}
     * @return whether a sound was broadcast
     */
    public static boolean draw(ServerPlayer player, WeaponDefinition definition, boolean firstDraw,
                               boolean emptyMagazine) {
        return draw(player, definition, ItemStack.EMPTY, firstDraw, emptyMagazine);
    }

    /**
     * Broadcasts the draw sound, letting the weapon's fitted attachments replace it.
     *
     * @param player        the player who drew the weapon
     * @param definition    the weapon being drawn, may be {@code null}
     * @param stack         the drawn stack, whose fitted attachments contribute their {@code sound} rules; may be
     *                      {@code null} or empty
     * @param firstDraw     whether this is the stack's first draw
     * @param emptyMagazine whether the magazine is empty
     * @return whether a sound was broadcast
     */
    public static boolean draw(ServerPlayer player, WeaponDefinition definition, ItemStack stack, boolean firstDraw,
                               boolean emptyMagazine) {
        return play(player, definition, stack, SoundSelection.drawCandidates(firstDraw, emptyMagazine));
    }

    /**
     * @param player        the player who holstered the weapon
     * @param definition    the weapon being holstered, may be {@code null}
     * @param emptyMagazine whether the magazine is empty, which selects {@code sounds.holster_empty}
     * @return whether a sound was broadcast
     */
    public static boolean holster(ServerPlayer player, WeaponDefinition definition, boolean emptyMagazine) {
        return holster(player, definition, ItemStack.EMPTY, emptyMagazine);
    }

    /**
     * Broadcasts the holster sound, letting the weapon's fitted attachments replace it.
     *
     * @param player        the player who holstered the weapon
     * @param definition    the weapon being holstered, may be {@code null}
     * @param stack         the stack being put away, whose fitted attachments contribute their {@code sound} rules; may
     *                      be {@code null} or empty
     * @param emptyMagazine whether the magazine is empty
     * @return whether a sound was broadcast
     */
    public static boolean holster(ServerPlayer player, WeaponDefinition definition, ItemStack stack,
                                  boolean emptyMagazine) {
        return play(player, definition, stack, SoundSelection.holsterCandidates(emptyMagazine));
    }

    /**
     * Plays the best playable entry of a chain to everyone except the given player.
     *
     * <p>The entry is resolved exactly like the shooter's own client resolves it - attachment rules first, then the
     * weapon's rules, then the classic key - while the mix stays at the broadcaster's 1.0/1.0, which is what other
     * players have always heard.</p>
     *
     * @param player     the player to exclude, may be {@code null}
     * @param definition the weapon, may be {@code null}
     * @param stack      the weapon stack, may be {@code null} or empty
     * @param candidates the keys of the action, best first
     * @return whether a sound was broadcast
     */
    private static boolean play(ServerPlayer player, WeaponDefinition definition, ItemStack stack,
                                List<WeaponSoundKey> candidates) {
        if (player == null || definition == null) {
            return false;
        }
        ItemStack source = stack == null ? ItemStack.EMPTY : stack;
        Set<String> groups = MuzzleProfiles.groupsOf(source);
        List<SoundSelection.Selection> selections = SoundSelection.chain(definition,
                EquippedSoundRules.of(source, definition), groups, MuzzleProfiles.attachmentIdsOf(source), candidates);
        if (selections.isEmpty()) {
            return false;
        }
        SoundSelection.Selection selection = selections.get(0);
        ResourceId configured = selection.set().primary();
        Identifier location = Identifier.tryParse(configured.asString());
        if (location == null) {
            Constants.LOG.debug("[ARG] Weapon '{}' declares an invalid '{}' sound '{}'; nothing is broadcast",
                    definition.name(), selection.key().jsonName(), configured);
            return false;
        }
        player.level().playSound(player, player.getX(), player.getEyeY(), player.getZ(),
                SoundEvent.createVariableRangeEvent(location), SoundSource.PLAYERS, 1.0F, 1.0F);
        return true;
    }
}
