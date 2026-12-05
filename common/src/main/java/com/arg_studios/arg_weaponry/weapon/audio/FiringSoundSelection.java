package com.arg_studios.arg_weaponry.weapon.audio;

import com.arg_studios.arg_weaponry.attachment.muzzle.MuzzleProfile;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;

import java.util.Set;

/**
 * Which firing sound one shot plays, resolved the same way on the server and on the client.
 *
 * <h2>One decision, one playback</h2>
 * <p>A shot always produces exactly one {@link Selection}: the shooter's own client plays it (see
 * {@code WeaponActionSounds}) and the server broadcasts the same one to everybody else (see {@link WeaponSoundBroadcast}).
 * Because both sides call this class with the same content and the same fitted attachments, they cannot disagree - and
 * because it returns one selection, a normal and a suppressed shot can never be heard at the same time.</p>
 *
 * <h2>Precedence</h2>
 * <ol>
 *   <li>the weapon's conditional {@link FireSoundRules} entry whose condition matches the fitted attachments;</li>
 *   <li>otherwise, when a silencer is fitted <em>and</em> it asks for a suppressed sound
 *   ({@link MuzzleProfile#prefersSuppressedSound()}), the {@code fire_suppressed} key of the classic {@code sounds}
 *   map;</li>
 *   <li>otherwise the weapon's normal firing sound.</li>
 * </ol>
 * <p>The classic {@code fire_suppressed} key keeps the meaning it always had: a weapon that declares it but no
 * {@code fire} is silenced by declaration ({@link WeaponSounds#firingKey}), and a weapon that declares both gets the
 * suppressed one only while a silencer is actually fitted. If a silencer is fitted but the weapon declares no suppressed
 * sound at all, the normal shot plays - the documented fallback, never silence.</p>
 *
 * <p>Pure: no Minecraft type, no playback, so the whole matrix is asserted headlessly.</p>
 */
public final class FiringSoundSelection {

    private FiringSoundSelection() {
    }

    /**
     * One firing sound, resolved.
     *
     * @param key        the {@code sounds} key the selection belongs to, for diagnostics and the variant rotation
     * @param set        the samples and their tuning, never {@code null}
     * @param suppressed whether this is the suppressed variant
     */
    public record Selection(WeaponSoundKey key, WeaponSoundSet set, boolean suppressed) {

        public Selection {
            if (key == null || set == null) {
                throw new IllegalArgumentException("A firing sound selection needs a key and a sound set");
            }
        }
    }

    /**
     * Resolves the firing sound of one shot.
     *
     * @param definition      the weapon that fired, may be {@code null}
     * @param profile         the effective muzzle profile of the weapon, may be {@code null}
     * @param equippedGroups  the groups of the installed attachments, may be {@code null}
     * @return the sound to play, or {@code null} when the weapon declares none at all
     */
    public static Selection select(WeaponDefinition definition, MuzzleProfile profile, Set<String> equippedGroups) {
        if (definition == null) {
            return null;
        }
        MuzzleProfile muzzle = profile == null ? MuzzleProfile.NONE : profile;
        WeaponSoundSet conditional = FireSoundRules.of(definition).select(equippedGroups);
        if (conditional != null) {
            boolean suppressed = muzzle.prefersSuppressedSound();
            return new Selection(suppressed ? WeaponSoundKey.FIRE_SUPPRESSED : WeaponSoundKey.FIRE, conditional,
                    suppressed);
        }
        if (muzzle.prefersSuppressedSound()) {
            WeaponSoundSet suppressed = definition.soundSet(WeaponSoundKey.FIRE_SUPPRESSED);
            if (suppressed != null) {
                return new Selection(WeaponSoundKey.FIRE_SUPPRESSED, suppressed, true);
            }
        }
        // The normal firing sound: also the fallback for a silenced weapon that declares no suppressed samples.
        WeaponSoundKey normal = WeaponSounds.firingKey(definition.sounds(), false);
        WeaponSoundSet set = normal == null ? null : definition.soundSet(normal);
        return set == null ? null : new Selection(normal, set, false);
    }
}
