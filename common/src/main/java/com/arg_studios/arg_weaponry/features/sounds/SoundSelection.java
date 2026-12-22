package com.arg_studios.arg_weaponry.features.sounds;

import com.arg_studios.arg_weaponry.attachment.muzzle.MuzzleProfile;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.arg_studios.arg_weaponry.weapon.audio.WeaponSoundKey;
import com.arg_studios.arg_weaponry.weapon.audio.WeaponSoundSet;
import com.arg_studios.arg_weaponry.weapon.audio.WeaponSounds;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Which sound one action of one weapon plays, resolved the same way on the server and on the client.
 *
 * <h2>One decision, one playback</h2>
 * <p>A sound always produces at most one {@link Selection}: the shooter's own client plays it (see {@code
 * WeaponActionSounds}) and the server broadcasts the same one to everybody else (see {@code WeaponSoundBroadcast} and
 * {@code EquipSoundBroadcast}). Because both sides call this class with the same content and the same fitted
 * attachments, they cannot disagree - and because it returns one selection, two variants can never be heard at once.</p>
 *
 * <h2>Precedence for every sound</h2>
 * <ol>
 *   <li>a matching rule of a fitted attachment, then of the weapon's own {@code sound} feature (see
 *   {@link SoundOverrides});</li>
 *   <li>otherwise the classic {@code sounds} key of the weapon, exactly as before the feature existed.</li>
 * </ol>
 * <p>A key the weapon does not declare and no rule covers stays silent: nothing is ever substituted, so a pack that does
 * not use the sound lists keeps precisely the behaviour it had.</p>
 *
 * <h2>The firing sound</h2>
 * <p>The gunshot keeps its own three-step rule, now with the attachment rules ahead of the weapon's:</p>
 * <ol>
 *   <li>a matching {@code fire} rule (attachment first, then weapon) - a suppressor that is fitted still selects the
 *   suppressed key of the classic map, so the variant rotation and the diagnostics stay attributable;</li>
 *   <li>otherwise, when a silencer is fitted and asks for a suppressed sound ({@link
 *   MuzzleProfile#prefersSuppressedSound()}), a matching {@code fire_suppressed} rule and then the classic
 *   {@code fire_suppressed} key;</li>
 *   <li>otherwise the weapon's normal firing sound ({@link WeaponSounds#firingKey}).</li>
 * </ol>
 * <p>The classic {@code fire_suppressed} key keeps the meaning it always had: a weapon that declares it but no
 * {@code fire} is silenced by declaration, and a weapon that declares both gets the suppressed one only while a silencer
 * is actually fitted. If a silencer is fitted but the weapon declares no suppressed sound at all, the normal shot plays -
 * the documented fallback, never silence.</p>
 *
 * <p>Pure: no Minecraft type, no playback, so the whole matrix is asserted headlessly.</p>
 */
public final class SoundSelection {

    private SoundSelection() {
    }

    /**
     * One weapon sound, resolved.
     *
     * @param key        the {@code sounds} key the selection belongs to, for diagnostics and the variant rotation
     * @param set        the samples and their tuning, never {@code null}
     * @param suppressed whether this is the suppressed variant
     */
    public record Selection(WeaponSoundKey key, WeaponSoundSet set, boolean suppressed) {

        public Selection {
            if (key == null || set == null) {
                throw new IllegalArgumentException("A sound selection needs a key and a sound set");
            }
        }
    }

    /**
     * Resolves the firing sound of one shot, with the weapon's own rules only.
     *
     * @param definition the weapon that fired, may be {@code null}
     * @param profile    the effective muzzle profile of the weapon, may be {@code null}
     * @param groups     the groups of the installed attachments, may be {@code null}
     * @return the sound to play, or {@code null} when the weapon declares none at all
     */
    public static Selection selectFire(WeaponDefinition definition, MuzzleProfile profile, Set<String> groups) {
        return selectFire(definition, profile, groups, definition == null ? null : SoundOverrides.of(definition));
    }

    /**
     * Resolves the firing sound of one shot.
     *
     * @param definition the weapon that fired, may be {@code null}
     * @param profile    the effective muzzle profile of the weapon, may be {@code null}
     * @param groups     the groups of the installed attachments, may be {@code null}
     * @param overrides  the sound rules of the weapon and its fitted attachments, may be {@code null}
     * @return the sound to play, or {@code null} when the weapon declares none at all
     */
    public static Selection selectFire(WeaponDefinition definition, MuzzleProfile profile, Set<String> groups,
                                       SoundOverrides overrides) {
        return selectFire(definition, profile, groups, Set.of(), overrides);
    }

    /**
     * Resolves the firing sound of one shot, with the fitted attachments' ids as well as their tag groups - which is
     * what a rule written with {@code when.supports_attachments} needs.
     *
     * @param definition the weapon that fired, may be {@code null}
     * @param profile    the effective muzzle profile of the weapon, may be {@code null}
     * @param groups     the tag groups of the installed attachments, may be {@code null}
     * @param ids        the ids of the installed attachments, may be {@code null}
     * @param overrides  the sound rules of the weapon and its fitted attachments, may be {@code null}
     * @return the sound to play, or {@code null} when the weapon declares none at all
     */
    public static Selection selectFire(WeaponDefinition definition, MuzzleProfile profile, Set<String> groups,
                                       Set<String> ids, SoundOverrides overrides) {
        if (definition == null) {
            return null;
        }
        MuzzleProfile muzzle = profile == null ? MuzzleProfile.NONE : profile;
        SoundOverrides rules = overrides == null ? SoundOverrides.of(definition) : overrides;
        WeaponSoundSet conditional = rules.select(WeaponSoundKey.FIRE, groups, ids);
        if (conditional != null) {
            boolean suppressed = muzzle.prefersSuppressedSound();
            return new Selection(suppressed ? WeaponSoundKey.FIRE_SUPPRESSED : WeaponSoundKey.FIRE, conditional,
                    suppressed);
        }
        if (muzzle.prefersSuppressedSound()) {
            WeaponSoundSet rule = rules.select(WeaponSoundKey.FIRE_SUPPRESSED, groups, ids);
            if (rule != null) {
                return new Selection(WeaponSoundKey.FIRE_SUPPRESSED, rule, true);
            }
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

    /**
     * Resolves one sound of the weapon: a matching rule of a fitted attachment or of the weapon, otherwise the classic
     * {@code sounds} key.
     *
     * @param definition the weapon, may be {@code null}
     * @param overrides  the sound rules of the weapon and its fitted attachments, may be {@code null}
     * @param key        the sound being played, may be {@code null}
     * @param groups     the groups of the installed attachments, may be {@code null}
     * @return the sound to play, or {@code null} when neither a rule nor the classic key declares one
     */
    public static Selection select(WeaponDefinition definition, SoundOverrides overrides, WeaponSoundKey key,
                                   Set<String> groups) {
        return select(definition, overrides, key, groups, Set.of());
    }

    /**
     * Resolves one sound of the weapon, with the fitted attachments' ids as well as their tag groups.
     *
     * @param definition the weapon, may be {@code null}
     * @param overrides  the sound rules of the weapon and its fitted attachments, may be {@code null}
     * @param key        the sound being played, may be {@code null}
     * @param groups     the tag groups of the installed attachments, may be {@code null}
     * @param ids        the ids of the installed attachments, may be {@code null}
     * @return the sound to play, or {@code null} when neither a rule nor the classic key declares one
     */
    public static Selection select(WeaponDefinition definition, SoundOverrides overrides, WeaponSoundKey key,
                                   Set<String> groups, Set<String> ids) {
        if (definition == null || key == null) {
            return null;
        }
        SoundOverrides rules = overrides == null ? SoundOverrides.of(definition) : overrides;
        WeaponSoundSet rule = rules.select(key, groups, ids);
        if (rule != null) {
            return new Selection(key, rule, false);
        }
        WeaponSoundSet classic = definition.soundSet(key);
        return classic == null ? null : new Selection(key, classic, false);
    }

    /**
     * Resolves a priority chain of keys - the draw and holster variants - keeping only the entries this weapon can
     * actually play, best first.
     *
     * <p>This is {@link WeaponSounds#drawKeys} generalised to the sound feature: a key enters the list when a rule covers
     * it <em>or</em> the classic map declares it, so an attachment can add the empty-magazine variant of a weapon that
     * never declared one, while a weapon without rules keeps exactly the chain it had.</p>
     *
     * @param definition the weapon, may be {@code null}
     * @param overrides  the sound rules of the weapon and its fitted attachments, may be {@code null}
     * @param groups     the groups of the installed attachments, may be {@code null}
     * @param candidates the keys of the action in priority order
     * @return the playable selections, best first; empty when the action is silent
     */
    public static List<Selection> chain(WeaponDefinition definition, SoundOverrides overrides, Set<String> groups,
                                        List<WeaponSoundKey> candidates) {
        return chain(definition, overrides, groups, Set.of(), candidates);
    }

    /**
     * @param definition the weapon, may be {@code null}
     * @param overrides  the sound rules of the weapon and its fitted attachments, may be {@code null}
     * @param groups     the tag groups of the installed attachments, may be {@code null}
     * @param ids        the ids of the installed attachments, may be {@code null}
     * @param candidates the keys of the action in priority order
     * @return the playable selections, best first; empty when the action is silent
     */
    public static List<Selection> chain(WeaponDefinition definition, SoundOverrides overrides, Set<String> groups,
                                        Set<String> ids, List<WeaponSoundKey> candidates) {
        if (definition == null || candidates == null || candidates.isEmpty()) {
            return List.of();
        }
        List<Selection> selections = new ArrayList<>(candidates.size());
        for (WeaponSoundKey key : candidates) {
            Selection selection = select(definition, overrides, key, groups, ids);
            if (selection != null) {
                selections.add(selection);
            }
        }
        return selections.isEmpty() ? List.of() : List.copyOf(selections);
    }

    /**
     * @param firstDraw     whether this is the weapon's first draw in this session
     * @param emptyMagazine whether the magazine is empty
     * @return the draw keys in priority order, before the declaration filter
     */
    public static List<WeaponSoundKey> drawCandidates(boolean firstDraw, boolean emptyMagazine) {
        List<WeaponSoundKey> keys = new ArrayList<>(3);
        if (firstDraw) {
            keys.add(WeaponSoundKey.DRAW_FIRST);
        }
        if (emptyMagazine) {
            keys.add(WeaponSoundKey.DRAW_EMPTY);
        }
        keys.add(WeaponSoundKey.DRAW);
        return List.copyOf(keys);
    }

    /**
     * @param emptyMagazine whether the magazine is empty
     * @return the holster keys in priority order, before the declaration filter
     */
    public static List<WeaponSoundKey> holsterCandidates(boolean emptyMagazine) {
        List<WeaponSoundKey> keys = new ArrayList<>(2);
        if (emptyMagazine) {
            keys.add(WeaponSoundKey.HOLSTER_EMPTY);
        }
        keys.add(WeaponSoundKey.HOLSTER);
        return List.copyOf(keys);
    }

    /**
     * The key a hit plays, chosen from the hit's own facts; see {@link WeaponSounds#hitKey} for the precedence.
     *
     * @param headshot whether the hit landed in the entity's head region
     * @param killed   whether the hit killed the entity
     * @return the key to resolve
     */
    public static WeaponSoundKey hitCandidate(boolean headshot, boolean killed) {
        if (killed) {
            return WeaponSoundKey.ENTITY_WASTED;
        }
        if (headshot) {
            return WeaponSoundKey.HEADSHOT;
        }
        return WeaponSoundKey.ENTITY_HIT;
    }

    /**
     * Resolves the hit feedback of one shot.
     *
     * @param definition the weapon, may be {@code null}
     * @param overrides  the sound rules of the weapon and its fitted attachments, may be {@code null}
     * @param groups     the groups of the installed attachments, may be {@code null}
     * @param headshot   whether the hit landed in the entity's head region
     * @param killed     whether the hit killed the entity
     * @return the sound to play, or {@code null} when the applicable key is neither ruled nor declared
     */
    public static Selection hit(WeaponDefinition definition, SoundOverrides overrides, Set<String> groups,
                                boolean headshot, boolean killed) {
        return hit(definition, overrides, groups, Set.of(), headshot, killed);
    }

    /**
     * Resolves the hit feedback of one shot, with the fitted attachments' ids as well as their tag groups.
     *
     * @param definition the weapon, may be {@code null}
     * @param overrides  the sound rules of the weapon and its fitted attachments, may be {@code null}
     * @param groups     the tag groups of the installed attachments, may be {@code null}
     * @param ids        the ids of the installed attachments, may be {@code null}
     * @param headshot   whether the hit landed in the entity's head region
     * @param killed     whether the hit killed the entity
     * @return the sound to play, or {@code null} when the applicable key is neither ruled nor declared
     */
    public static Selection hit(WeaponDefinition definition, SoundOverrides overrides, Set<String> groups,
                                Set<String> ids, boolean headshot, boolean killed) {
        return select(definition, overrides, hitCandidate(headshot, killed), groups, ids);
    }
}
