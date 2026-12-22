package com.arg_studios.arg_weaponry.features.sounds;

import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.arg_studios.arg_weaponry.weapon.audio.WeaponSoundKey;
import com.arg_studios.arg_weaponry.weapon.audio.WeaponSoundSet;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The {@code sound} feature rules of one equipped weapon: the rules of its fitted attachments, then its own.
 *
 * <h2>Precedence</h2>
 * <p>A sound is resolved in this order, and the first source that answers wins:</p>
 * <ol>
 *   <li>a rule of a <strong>fitted attachment</strong>, in installation order, whose {@code when} condition matches the
 *   equipped groups;</li>
 *   <li>a rule of the <strong>weapon's own</strong> {@code sound} feature whose condition matches;</li>
 *   <li>the classic {@code sounds} key of the weapon (handled by {@link SoundSelection}, not here).</li>
 * </ol>
 * <p>An attachment outranks the gun because installing one is the more specific statement - "with this magazine fitted,
 * the reload sounds like this" - and the same rule applies between two attachments, where the one installed first wins so
 * a configuration can never produce two different answers. The weapon's own rules stay the fallback for a weapon
 * carrying no attachment that speaks about that sound.</p>
 *
 * <p>Nothing is cached: a component write changes the installed tree, so the very next sound already reflects what is
 * fitted. The pure overloads hold no Minecraft type, so the precedence matrix is asserted headlessly.</p>
 */
public final class SoundOverrides {

    private static final SoundOverrides NONE = new SoundOverrides(null, List.of(), SoundRules.none());

    private final WeaponDefinition definition;
    private final List<SoundRules> attachments;
    private final SoundRules weapon;

    private SoundOverrides(WeaponDefinition definition, List<SoundRules> attachments, SoundRules weapon) {
        this.definition = definition;
        this.attachments = attachments;
        this.weapon = weapon;
    }

    /** @return the overrides of something that has neither a weapon nor attachments. */
    public static SoundOverrides none() {
        return NONE;
    }

    /**
     * @param definition a weapon, may be {@code null}
     * @return its own rules, with no attachment fitted
     */
    public static SoundOverrides of(WeaponDefinition definition) {
        return of(definition, List.of());
    }

    /**
     * @param definition the weapon being played, may be {@code null}
     * @param fitted     the fitted attachments, in installation order; may be {@code null}
     * @return the combined rules
     */
    public static SoundOverrides of(WeaponDefinition definition, List<AttachmentDefinition> fitted) {
        List<SoundRules> attachmentRules = new ArrayList<>();
        if (fitted != null) {
            for (AttachmentDefinition attachment : fitted) {
                SoundRules rules = SoundRules.of(attachment);
                if (!rules.isEmpty()) {
                    attachmentRules.add(rules);
                }
            }
        }
        SoundRules own = SoundRules.of(definition);
        if (attachmentRules.isEmpty() && own.isEmpty() && definition == null) {
            return NONE;
        }
        return new SoundOverrides(definition, List.copyOf(attachmentRules), own);
    }

    /**
     * @param soundKey the weapon sound being played, may be {@code null}
     * @param groups   the tag groups of the installed attachments, may be {@code null}
     * @return the set the first matching rule declares, or {@code null} when no rule applies; a rule that names
     *         attachment ids never matches through this form - use {@link #select(WeaponSoundKey, Set, Set)}
     */
    public WeaponSoundSet select(WeaponSoundKey soundKey, Set<String> groups) {
        return select(soundKey, groups, Set.of());
    }

    /**
     * @param soundKey the weapon sound being played, may be {@code null}
     * @param groups   the tag groups of the installed attachments, may be {@code null}
     * @param ids      the ids of the installed attachments, may be {@code null}
     * @return the set the first matching rule declares, or {@code null} when no rule applies
     */
    public WeaponSoundSet select(WeaponSoundKey soundKey, Set<String> groups, Set<String> ids) {
        for (SoundRules rules : attachments) {
            WeaponSoundSet set = rules.select(soundKey, groups, ids);
            if (set != null) {
                return set;
            }
        }
        return weapon.select(soundKey, groups, ids);
    }

    /** @return whether nothing at all is overridden, so the classic keys alone decide every sound. */
    public boolean isEmpty() {
        return attachments.isEmpty() && weapon.isEmpty();
    }

    /** @return the weapon these rules belong to, or {@code null}. */
    public WeaponDefinition definition() {
        return definition;
    }

    /** @return how many fitted attachments contribute at least one rule. */
    public int attachmentRuleCount() {
        return attachments.size();
    }
}
