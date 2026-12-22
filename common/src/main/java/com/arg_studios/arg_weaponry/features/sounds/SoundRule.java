package com.arg_studios.arg_weaponry.features.sounds;

import com.arg_studios.arg_weaponry.features.conditions.AttachmentTagGroupCondition;
import com.arg_studios.arg_weaponry.weapon.audio.WeaponSoundSet;

import java.util.Set;

/**
 * One conditional sound of the {@code sound} feature: the samples to play and the attachment groups that decide when
 * they apply.
 *
 * <p>The two group sets are the whole comparison vocabulary of the feature and both are optional:</p>
 * <ul>
 *   <li>{@link #requiredGroups} - {@code when.supports_attachment_tag_groups}: at least one of these groups must be
 *   fitted;</li>
 *   <li>{@link #excludedGroups} - {@code when.does_not_supports_attachment_tag_groups}: none of these groups may be
 *   fitted.</li>
 * </ul>
 * <p>An entry that declares neither always matches, which is how a pack states an unconditional alternative sound. Both
 * comparisons go through {@link AttachmentTagGroupCondition}, the same helper {@code model_part_visibility} uses, so the
 * two features can never disagree about what "supports" means.</p>
 *
 * <p>An entry whose {@code when} also declares the {@code random} keyword ({@code {"random": true}}, the string
 * {@code "random"} or an array containing it) is a <em>random candidate</em>: its group comparisons still have to hold,
 * but it only plays when no rule without the keyword matches the sound - then one of the eligible random rules is picked
 * at random, once per sound play (see {@link SoundRules#select}).</p>
 *
 * @param set            the samples and their tuning, never {@code null}
 * @param requiredGroups the groups one of which must be fitted, empty for "no requirement"
 * @param excludedGroups the groups none of which may be fitted, empty for "nothing excluded"
 * @param random         whether the {@code when} declares the {@code random} keyword
 */
public record SoundRule(WeaponSoundSet set, Set<String> requiredGroups, Set<String> excludedGroups,
                        boolean random) {

    public SoundRule {
        requiredGroups = requiredGroups == null ? Set.of() : Set.copyOf(requiredGroups);
        excludedGroups = excludedGroups == null ? Set.of() : Set.copyOf(excludedGroups);
        if (set == null) {
            throw new IllegalArgumentException("A sound rule needs a sound set");
        }
    }

    /**
     * @param set            the samples and their tuning
     * @param requiredGroups the groups one of which must be fitted
     * @param excludedGroups the groups none of which may be fitted
     * @return a rule that does not declare the {@code random} keyword
     */
    public SoundRule(WeaponSoundSet set, Set<String> requiredGroups, Set<String> excludedGroups) {
        this(set, requiredGroups, excludedGroups, false);
    }

    /**
     * @param set            the samples and their tuning
     * @param requiredGroups the groups one of which must be fitted
     * @return a rule with nothing excluded and no {@code random} keyword
     */
    public SoundRule(WeaponSoundSet set, Set<String> requiredGroups) {
        this(set, requiredGroups, Set.of(), false);
    }

    /**
     * @param equippedGroups the groups of the installed attachments, may be {@code null}
     * @return whether this rule's comparisons apply to that configuration
     */
    public boolean matches(Set<String> equippedGroups) {
        return AttachmentTagGroupCondition.anyFitted(requiredGroups, equippedGroups)
                && AttachmentTagGroupCondition.noneFitted(excludedGroups, equippedGroups);
    }

    /** @return whether the rule declares the {@code random} keyword, i.e. it is a random candidate. */
    public boolean usesRandom() {
        return random;
    }

    /**
     * @return whether the rule declares no condition at all, i.e. it matches every configuration without being a random
     *         candidate
     */
    public boolean alwaysMatches() {
        return requiredGroups.isEmpty() && excludedGroups.isEmpty() && !random;
    }
}
