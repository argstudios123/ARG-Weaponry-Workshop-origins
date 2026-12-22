package com.arg_studios.arg_weaponry.client.audio;

import com.arg_studios.arg_weaponry.attachment.muzzle.MuzzleProfile;
import com.arg_studios.arg_weaponry.attachment.muzzle.MuzzleProfiles;
import com.arg_studios.arg_weaponry.features.sounds.EquippedSoundRules;
import com.arg_studios.arg_weaponry.features.sounds.SoundOverrides;
import com.arg_studios.arg_weaponry.features.sounds.SoundSelection;
import com.arg_studios.arg_weaponry.item.WeaponItem;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.arg_studios.arg_weaponry.weapon.audio.WeaponSoundKey;
import com.arg_studios.arg_weaponry.weapon.audio.WeaponSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Set;

/**
 * The per-action sound entry points.
 *
 * <p>Each method resolves the weapon held in a hand, asks {@link WeaponSounds} which key this action of this weapon uses and
 * hands the result to {@link WeaponAudio}. Nothing here knows a sound identifier, and nothing here decides whether the
 * action happened: every method is called <em>after</em> the server accepted the action, so a rejected action cannot
 * produce audio.</p>
 *
 * <h2>Local versus world</h2>
 * <p>The player's own gunshot is a positional world sound at their eyes; the view-model actions (reload, inspect, draw,
 * holster) and all hit feedback are non-positional UI sounds. Other players' shots are broadcast by the server and never
 * pass through this class, which is what keeps a shot from being heard twice.</p>
 */
public final class WeaponActionSounds {

    private WeaponActionSounds() {
    }

    /**
     * Plays the firing sound the local player's weapon declares, plus the hit feedback for an accepted hit.
     *
     * @param hand      the hand that fired
     * @param hit       whether the shot hit an entity
     * @param headshot  whether the hit was a headshot
     * @param killed    whether the hit killed the entity
     */
    public static void shot(InteractionHand hand, boolean hit, boolean headshot, boolean killed) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft == null ? null : minecraft.player;
        WeaponDefinition definition = heldDefinition(hand);
        if (definition == null || player == null) {
            return;
        }
        // Which of the weapon's firing sounds this shot uses: a conditional entry that matches the fitted attachments, a
        // suppressed sound while a silencer is fitted and asks for one, or the normal shot. One selection, one playback.
        ItemStack stack = player.getItemInHand(hand);
        Set<String> groups = MuzzleProfiles.groupsOf(stack);
        // The fitted attachments' ids as well as their groups: a rule written with `when.supports_attachments` names
        // attachments, a rule written with `supports_attachment_tag_groups` names groups, and both are compared with what
        // is actually fitted.
        Set<String> fittedIds = MuzzleProfiles.attachmentIdsOf(stack);
        MuzzleProfile profile = MuzzleProfiles.of(stack);
        // [sound feature] The rules of the fitted attachments and of the weapon itself, read from the stack's own tree,
        // so a magazine or a barrel can replace any of the weapon's sounds - the shot included.
        SoundOverrides overrides = EquippedSoundRules.of(stack, definition);
        SoundSelection.Selection firing = SoundSelection.selectFire(definition, profile, groups, fittedIds, overrides);
        if (firing != null) {
            WeaponAudio.playWorld(definition, firing.key(), firing.set());
        }
        if (hit) {
            // Hit feedback follows the same precedence as every other sound: an attachment or weapon rule first, then the
            // declared classic key; with no rule anywhere this is exactly WeaponSounds.hitKey.
            SoundSelection.Selection feedback = SoundSelection.hit(definition, overrides, groups, fittedIds, headshot,
                    killed);
            if (feedback != null) {
                WeaponAudio.playFirstPerson(definition, feedback.key(), feedback.set());
            }
        }
    }

    /**
     * Plays the reload sound of the held weapon.
     *
     * @param hand          the hand that reloaded
     * @param emptyMagazine whether the magazine was empty when the reload started
     */
    public static void reload(InteractionHand hand, boolean emptyMagazine) {
        WeaponDefinition definition = heldDefinition(hand);
        if (definition == null) {
            return;
        }
        // Tracked: a reload cancelled by another action must stop its own remaining audio.
        ActionSoundHandles.track(ActionSoundHandles.Action.RELOAD, hand,
                playTracked(hand, definition, WeaponSounds.reloadKey(emptyMagazine)));
    }

    /**
     * Plays the inspection sound of the held weapon.
     *
     * @param hand          the hand that inspected
     * @param emptyMagazine whether the magazine was empty
     */
    public static void inspect(InteractionHand hand, boolean emptyMagazine) {
        WeaponDefinition definition = heldDefinition(hand);
        if (definition == null) {
            return;
        }
        // Tracked: firing, a reload or a weapon change interrupts an inspection, and the interrupted inspection must not
        // keep playing its remaining audio.
        ActionSoundHandles.track(ActionSoundHandles.Action.INSPECT, hand,
                playTracked(hand, definition, WeaponSounds.inspectKey(emptyMagazine)));
    }

    /**
     * Resolves one key for the weapon held in a hand - an attachment or weapon rule first, then the classic key - and
     * plays it as a tracked first-person sound.
     *
     * @param hand       the hand holding the weapon
     * @param definition the weapon held there
     * @param key        the sound of the action that just happened
     * @return the started instance, or {@code null} when the action is silent
     */
    private static SoundInstance playTracked(InteractionHand hand, WeaponDefinition definition, WeaponSoundKey key) {
        LocalPlayer player = Minecraft.getInstance().player;
        ItemStack stack = player == null ? ItemStack.EMPTY : player.getItemInHand(hand);
        SoundSelection.Selection selection = SoundSelection.select(definition, EquippedSoundRules.of(stack, definition),
                key, MuzzleProfiles.groupsOf(stack), MuzzleProfiles.attachmentIdsOf(stack));
        return selection == null ? null
                : WeaponAudio.playFirstPersonTracked(definition, selection.key(), selection.set());
    }

    /**
     * Stops the audio of the actions a shot or another dominating action just interrupted.
     *
     * @param hand the hand whose inspection ended
     */
    public static void stopInspection(InteractionHand hand) {
        ActionSoundHandles.stop(ActionSoundHandles.Action.INSPECT, hand);
    }

    /**
     * Stops the audio of a cancelled reload.
     *
     * @param hand the hand whose reload was cancelled
     */
    public static void stopReload(InteractionHand hand) {
        ActionSoundHandles.stop(ActionSoundHandles.Action.RELOAD, hand);
    }

    /**
     * Plays the draw sound of a weapon that has just been taken out.
     *
     * <p>The variants are tried in the order {@link WeaponSounds#drawKeys} declares: the first-draw sound, then the
     * empty-magazine sound, then the ordinary draw. A variant is only skipped when the weapon does not declare it - which
     * is silence by design - or when the declared audio cannot be played (a missing {@code .ogg}, an identifier the
     * client's sound registry does not know). Skipping an unplayable variant instead of stopping is what keeps a pack that
     * names a sound file it does not ship from muting the whole action while a usable variant is declared.</p>
     *
     * @param definition    the weapon being drawn, may be {@code null}
     * @param firstDraw     whether this is the stack's first draw
     * @param emptyMagazine whether its magazine is empty
     */
    public static void draw(WeaponDefinition definition, boolean firstDraw, boolean emptyMagazine) {
        draw(definition, ItemStack.EMPTY, firstDraw, emptyMagazine);
    }

    /**
     * Plays the draw sound of a weapon, letting its fitted attachments replace it.
     *
     * @param definition    the weapon being drawn, may be {@code null}
     * @param stack         the drawn stack, whose fitted attachments contribute their {@code sound} rules; may be
     *                      {@code null} or empty for a caller that has no stack
     * @param firstDraw     whether this is the stack's first draw
     * @param emptyMagazine whether its magazine is empty
     */
    public static void draw(WeaponDefinition definition, ItemStack stack, boolean firstDraw, boolean emptyMagazine) {
        if (definition == null) {
            return;
        }
        ItemStack source = stack == null ? ItemStack.EMPTY : stack;
        Set<String> groups = MuzzleProfiles.groupsOf(source);
        playFirstPlayable(definition, SoundSelection.chain(definition, EquippedSoundRules.of(source, definition), groups,
                MuzzleProfiles.attachmentIdsOf(source), SoundSelection.drawCandidates(firstDraw, emptyMagazine)));
    }

    /**
     * Plays the holster sound of a weapon that has just been put away, with the same variant fallback as {@link #draw}.
     *
     * @param definition    the weapon being holstered, may be {@code null}
     * @param emptyMagazine whether its magazine was empty
     */
    public static void holster(WeaponDefinition definition, boolean emptyMagazine) {
        holster(definition, ItemStack.EMPTY, emptyMagazine);
    }

    /**
     * Plays the holster sound of a weapon, letting its fitted attachments replace it.
     *
     * @param definition    the weapon being put away, may be {@code null}
     * @param stack         the stack being put away, whose fitted attachments contribute their {@code sound} rules; may
     *                      be {@code null} or empty for a caller that has no stack
     * @param emptyMagazine whether its magazine was empty
     */
    public static void holster(WeaponDefinition definition, ItemStack stack, boolean emptyMagazine) {
        if (definition == null) {
            return;
        }
        ItemStack source = stack == null ? ItemStack.EMPTY : stack;
        Set<String> groups = MuzzleProfiles.groupsOf(source);
        playFirstPlayable(definition, SoundSelection.chain(definition, EquippedSoundRules.of(source, definition), groups,
                MuzzleProfiles.attachmentIdsOf(source), SoundSelection.holsterCandidates(emptyMagazine)));
    }

    /**
     * Plays the first resolved selection that the client can actually start.
     *
     * <p>{@link WeaponAudio#playFirstPerson} already refuses an unconfigured, invalid or unregistered identifier (and
     * reports each one once), so this loop needs no knowledge of identifiers or of the sound registry: it simply asks the
     * next variant.</p>
     *
     * @param definition  the weapon whose sound to play
     * @param selections  the resolved selections, best first
     */
    private static void playFirstPlayable(WeaponDefinition definition, List<SoundSelection.Selection> selections) {
        for (SoundSelection.Selection selection : selections) {
            if (WeaponAudio.playFirstPerson(definition, selection.key(), selection.set())) {
                return;
            }
        }
    }

    /**
     * @param hand the hand to inspect
     * @return the definition of the weapon held there, or {@code null}
     */
    public static WeaponDefinition heldDefinition(InteractionHand hand) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || hand == null) {
            return null;
        }
        ItemStack stack = player.getItemInHand(hand);
        return stack.getItem() instanceof WeaponItem weapon ? weapon.definition() : null;
    }
}
