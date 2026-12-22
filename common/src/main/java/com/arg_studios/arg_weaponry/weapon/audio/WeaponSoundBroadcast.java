package com.arg_studios.arg_weaponry.weapon.audio;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.attachment.muzzle.MuzzleProfile;
import com.arg_studios.arg_weaponry.features.sounds.SoundOverrides;
import com.arg_studios.arg_weaponry.features.sounds.SoundSelection;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

import java.util.Set;

/**
 * Server-side broadcast of the weapon sounds other players are meant to hear.
 *
 * <h2>Which sounds, and to whom</h2>
 * <p>Only the gunshot is broadcast. It is played at the shooter's eyes, with the shooter excluded, so every nearby player
 * hears it positionally and the shooter - whose own client plays the same shot locally, from the accepted-shot result -
 * never hears it twice. Everything that belongs to the view model (reload, inspect, draw, holster) and all hit feedback
 * stays local to the shooter, which is both cheaper and the conventional behaviour.</p>
 *
 * <h2>How a content-pack sound reaches another client</h2>
 * <p>The identifier is sent as a <em>direct</em> {@link SoundEvent} ({@link SoundEvent#createVariableRangeEvent}), not as
 * a registry holder. The client resolves it against its own sound registry, which contains the content packs mounted by
 * {@code PackRepositoryMixin}; a client that cannot resolve it plays nothing, exactly like a vanilla resource pack it
 * does not have. No new packet type is needed: vanilla's own sound packet carries the identifier.</p>
 */
public final class WeaponSoundBroadcast {

    /** The volume of the normal shot when a silencer is fitted but the pack declares no suppressed sample. */
    public static final float QUIET_FALLBACK_VOLUME = 0.6F;

    /** The pitch of that fallback, a little lower so it is audibly not the plain shot. */
    public static final float QUIET_FALLBACK_PITCH = 0.92F;

    private WeaponSoundBroadcast() {
    }

    /**
     * Plays the weapon's firing sound to every player except the shooter.
     *
     * <p>The sound is resolved by {@link SoundSelection} from the same inputs the shooter's own client uses - the
     * weapon definition, the fitted attachments' effective muzzle profile and their groups - so both sides play the same
     * take, and a suppressed shot can never be broadcast alongside the normal one.</p>
     *
     * @param shooter    the player who fired
     * @param definition the weapon definition of the fired weapon
     * @param profile    the effective muzzle profile of the fired weapon, may be {@code null}
     * @param groups     the groups of the attachments fitted to the fired weapon, may be {@code null}
     * @return {@code true} when a sound was broadcast
     */
    public static boolean shot(ServerPlayer shooter, WeaponDefinition definition, MuzzleProfile profile,
                               Set<String> groups) {
        return shot(shooter, definition, profile, groups, definition == null ? null : SoundOverrides.of(definition));
    }

    /**
     * Plays the weapon's firing sound to every player except the shooter, with the sound rules of the fitted
     * attachments taken into account.
     *
     * <p>The {@code overrides} are the {@code sound} feature rules of the stack the shot came from - the server reads
     * them from the same installed tree the client does, so a magazine or a barrel that replaces the firing sound
     * replaces it for every listener, not only for the shooter.</p>
     *
     * @param shooter    the player who fired
     * @param definition the weapon definition of the fired weapon
     * @param profile    the effective muzzle profile of the fired weapon, may be {@code null}
     * @param groups     the groups of the attachments fitted to the fired weapon, may be {@code null}
     * @param overrides  the sound rules of the weapon and its fitted attachments, may be {@code null}
     * @return {@code true} when a sound was broadcast
     */
    public static boolean shot(ServerPlayer shooter, WeaponDefinition definition, MuzzleProfile profile,
                               Set<String> groups, SoundOverrides overrides) {
        return shot(shooter, definition, profile, groups, Set.of(), overrides);
    }

    /**
     * Plays the weapon's firing sound to every player except the shooter, with the fitted attachments' ids as well as
     * their tag groups - which is what a rule written with {@code when.supports_attachments} needs so that every listener
     * hears the same take the shooter does.
     *
     * @param shooter   the player who fired
     * @param definition the weapon definition of the fired weapon
     * @param profile   the effective muzzle profile of the fired weapon, may be {@code null}
     * @param groups    the tag groups of the attachments fitted to the fired weapon, may be {@code null}
     * @param ids       the ids of the attachments fitted to the fired weapon, may be {@code null}
     * @param overrides the sound rules of the weapon and its fitted attachments, may be {@code null}
     * @return {@code true} when a sound was broadcast
     */
    public static boolean shot(ServerPlayer shooter, WeaponDefinition definition, MuzzleProfile profile,
                               Set<String> groups, Set<String> ids, SoundOverrides overrides) {
        if (shooter == null || definition == null) {
            return false;
        }
        SoundSelection.Selection selection = SoundSelection.selectFire(definition, profile, groups, ids, overrides);
        if (selection == null) {
            // Documented: no firing entry means the weapon is silent for everyone, never a substitute.
            return false;
        }
        WeaponSoundSet set = selection.set();
        // One variant per shot, chosen from the same shuffle bag and with the same arithmetic the shooter's own client
        // uses, so every other player hears the identical take at the identical pitch and volume. The jitter is applied
        // here, on the authoritative side, rather than per listener: two players standing next to each other must hear the
        // same shot, not two different recordings of it.
        int index = set.size() == 1 ? 0 : shooter.getRandom().nextInt(set.size());
        Identifier location = Identifier.tryParse(set.variant(index).asString());
        if (location == null) {
            Constants.LOG.debug("[ARG] Weapon '{}' declares an invalid firing sound '{}'; nothing is broadcast",
                    definition.name(), set.variant(index));
            return false;
        }
        // A silencer that found no suppressed sample still sounds different: the normal shot is played quieter and a little
        // lower, which is the documented fallback rather than silence. A declared suppressed sample keeps its own mix.
        boolean quietFallback = profile != null && profile.prefersSuppressedSound() && !selection.suppressed();
        shooter.level().playSound(shooter, shooter.getX(), shooter.getEyeY(), shooter.getZ(),
                SoundEvent.createVariableRangeEvent(location), SoundSource.PLAYERS,
                set.volumeAt(shooter.getRandom().nextFloat()) * (quietFallback ? QUIET_FALLBACK_VOLUME : 1.0F),
                set.pitchAt(shooter.getRandom().nextFloat()) * (quietFallback ? QUIET_FALLBACK_PITCH : 1.0F));
        return true;
    }
}
