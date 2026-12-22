package com.arg_studios.arg_weaponry.features.sounds;

import com.arg_studios.arg_weaponry.features.conditions.AttachmentIdCondition;
import com.arg_studios.arg_weaponry.features.conditions.AttachmentTagGroupCondition;
import com.arg_studios.arg_weaponry.weapon.audio.WeaponSoundSet;

import java.util.Set;

/**
 * One conditional sound of the {@code sound} feature: the samples to play and the attachments that decide when they
 * apply.
 *
 * <p>Four sets are the comparison vocabulary of the feature and all of them are optional:</p>
 * <ul>
 *   <li>{@link #requiredGroups} - {@code when.supports_attachment_tag_groups}: at least one of these tag groups must be
 *   fitted;</li>
 *   <li>{@link #excludedGroups} - {@code when.does_not_supports_attachment_tag_groups}: none of these groups may be
 *   fitted;</li>
 *   <li>{@link #requiredAttachments} - {@code when.supports_attachment(s)} / {@code has_attachment}: at least one of
 *   these attachment ids must be fitted - "this magazine <em>or</em> that one";</li>
 *   <li>{@link #excludedAttachments} - {@code when.does_not_supports_attachment(s)} / {@code missing_attachment}: none of
 *   these attachment ids may be fitted.</li>
 * </ul>
 * <p>An entry that declares none of them always matches, which is how a pack states an unconditional alternative sound.
 * Every comparison goes through the same helpers {@code model_part_visibility} uses
 * ({@link AttachmentTagGroupCondition} for groups, {@link AttachmentIdCondition} for ids), so the features can never
 * disagree about what "fitted" means.</p>
 *
 * <p>An entry whose {@code when} also declares the {@code random} keyword ({@code {"random": true}}, the string
 * {@code "random"} or an array containing it) is a <em>random candidate</em>: its attachment comparisons still have to
 * hold, but it only plays when no rule without the keyword matches the sound - then one of the eligible random rules is
 * picked at random, once per sound play (see {@link SoundRules#select}).</p>
 *
 * @param set                  the samples and their tuning, never {@code null}
 * @param requiredGroups       the tag groups one of which must be fitted, empty for "no requirement"
 * @param excludedGroups       the tag groups none of which may be fitted, empty for "nothing excluded"
 * @param requiredAttachments  the attachment ids one of which must be fitted, empty for "no requirement"
 * @param excludedAttachments  the attachment ids none of which may be fitted, empty for "nothing excluded"
 * @param random               whether the {@code when} declares the {@code random} keyword
 */
public record SoundRule(WeaponSoundSet set, Set<String> requiredGroups, Set<String> excludedGroups,
                        Set<String> requiredAttachments, Set<String> excludedAttachments, boolean random) {

    public SoundRule {
        requiredGroups = requiredGroups == null ? Set.of() : Set.copyOf(requiredGroups);
        excludedGroups = excludedGroups == null ? Set.of() : Set.copyOf(excludedGroups);
        requiredAttachments = requiredAttachments == null ? Set.of() : Set.copyOf(requiredAttachments);
        excludedAttachments = excludedAttachments == null ? Set.of() : Set.copyOf(excludedAttachments);
        if (set == null) {
            throw new IllegalArgumentException("A sound rule needs a sound set");
        }
    }

    /**
     * @param set            the samples and their tuning
     * @param requiredGroups the tag groups one of which must be fitted
     * @param excludedGroups the tag groups none of which may be fitted
     * @param random         whether the {@code when} declares the {@code random} keyword
     */
    public SoundRule(WeaponSoundSet set, Set<String> requiredGroups, Set<String> excludedGroups, boolean random) {
        this(set, requiredGroups, excludedGroups, Set.of(), Set.of(), random);
    }

    /**
     * @param set            the samples and their tuning
     * @param requiredGroups the tag groups one of which must be fitted
     * @param excludedGroups the tag groups none of which may be fitted
     * @return a rule that does not declare the {@code random} keyword
     */
    public SoundRule(WeaponSoundSet set, Set<String> requiredGroups, Set<String> excludedGroups) {
        this(set, requiredGroups, excludedGroups, false);
    }

    /**
     * @param set            the samples and their tuning
     * @param requiredGroups the tag groups one of which must be fitted
     * @return a rule with nothing excluded and no {@code random} keyword
     */
    public SoundRule(WeaponSoundSet set, Set<String> requiredGroups) {
        this(set, requiredGroups, Set.of(), false);
    }

    /**
     * @param equippedGroups the groups of the installed attachments, may be {@code null}
     * @return whether this rule's group comparisons apply to that configuration; a rule that also names attachment ids
     *         never matches through this form, because no ids were supplied - use {@link #matches(Set, Set)}
     */
    public boolean matches(Set<String> equippedGroups) {
        return matches(equippedGroups, Set.of());
    }

    /**
     * @param equippedGroups      the tag groups of the installed attachments, may be {@code null}
     * @param equippedAttachments the ids of the installed attachments, may be {@code null}
     * @return whether this rule's comparisons apply to that configuration: every requirement holds and nothing excluded
     *         is fitted
     */
    public boolean matches(Set<String> equippedGroups, Set<String> equippedAttachments) {
        return AttachmentTagGroupCondition.anyFitted(requiredGroups, equippedGroups)
                && AttachmentTagGroupCondition.noneFitted(excludedGroups, equippedGroups)
                && AttachmentIdCondition.anyFitted(requiredAttachments, equippedAttachments)
                && AttachmentIdCondition.noneFitted(excludedAttachments, equippedAttachments);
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
        return requiredGroups.isEmpty() && excludedGroups.isEmpty() && requiredAttachments.isEmpty()
                && excludedAttachments.isEmpty() && !random;
    }
}
