package com.arg_studios.arg_weaponry.features.model_part_visibility;

import com.arg_studios.arg_weaponry.client.animation.IdleAnimationSelector;
import com.arg_studios.arg_weaponry.features.conditions.AttachmentTagGroupCondition;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * The {@code when} object of one {@code model_parts} rule: everything a bone's visibility can depend on.
 *
 * <p>Every declared key must hold, exactly like before - the object is a conjunction, not alternatives. Each key fills one
 * component, and a component nobody declared restricts nothing:</p>
 * <ul>
 *   <li>{@code is_attached_to_the_weapon} - whether the item is drawn as part of a gun's attachment stack;</li>
 *   <li>{@code supports_attachment_tag_groups} - at least one of these groups is declared by a fitted attachment;</li>
 *   <li>{@code does_not_support_attachment_tag_groups} (alias {@code does_not_supports_attachment_tag_groups}) - none of
 *       these groups is declared by a fitted attachment;</li>
 *   <li>{@code supports_attachment} - at least one of these attachment ids is fitted;</li>
 *   <li>{@code does_not_support_attachment} (alias {@code does_not_supports_attachment}) - none of these ids is
 *       fitted;</li>
 *   <li>{@code ammo_count} - an {@code ammoCount <op> <n>} expression, compiled once by the very evaluator
 *       {@code idle_anims} / {@code fire_anims} use.</li>
 * </ul>
 *
 * <h2>Two halves, because they change at different rates</h2>
 * <p>Everything except {@code ammo_count} is a function of the fitted configuration, so a resolver caches its answer per
 * attachment set. {@code ammo_count} changes with every shot, so it is kept as a compiled comparison and evaluated per
 * draw with one integer comparison - never by re-reading JSON or re-splitting a string.</p>
 *
 * @param attachedToWeapon        the required {@code is_attached_to_the_weapon} value, or {@code null} for "not tested"
 * @param supportedGroups         the groups at least one of which must be fitted, empty for "not tested"
 * @param unsupportedGroups       the groups none of which may be fitted, empty for "not tested"
 * @param supportedAttachments    the attachment ids at least one of which must be fitted, empty for "not tested"
 * @param unsupportedAttachments  the attachment ids none of which may be fitted, empty for "not tested"
 * @param ammoCount               the compiled ammunition comparison, or {@code null} for "not tested"
 */
public record ModelPartConditions(Boolean attachedToWeapon,
                                  Set<String> supportedGroups, Set<String> unsupportedGroups,
                                  Set<String> supportedAttachments, Set<String> unsupportedAttachments,
                                  IdleAnimationSelector.AmmoCondition ammoCount) {

    /** The condition of a rule that applies in every render state. */
    public static final ModelPartConditions ALWAYS =
            new ModelPartConditions(null, Set.of(), Set.of(), Set.of(), Set.of(), null);

    public ModelPartConditions {
        supportedGroups = immutable(supportedGroups);
        unsupportedGroups = immutable(unsupportedGroups);
        supportedAttachments = immutable(supportedAttachments);
        unsupportedAttachments = immutable(unsupportedAttachments);
        if (ammoCount != null && ammoCount.isAlways()) {
            // An empty or '*' expression restricts nothing, so it is not a condition at all.
            ammoCount = null;
        }
    }

    /** @return whether this object restricts nothing, i.e. the rule applies in every render state. */
    public boolean isEmpty() {
        return attachedToWeapon == null && supportedGroups.isEmpty() && unsupportedGroups.isEmpty()
                && supportedAttachments.isEmpty() && unsupportedAttachments.isEmpty() && ammoCount == null;
    }

    /** @return whether this object tests {@code is_attached_to_the_weapon}. */
    public boolean testsAttachmentState() {
        return attachedToWeapon != null;
    }

    /** @return whether this object carries an {@code ammo_count} comparison, i.e. needs the ammunition count. */
    public boolean hasAmmoCondition() {
        return ammoCount != null;
    }

    /**
     * @return the attachment ids this object names, fitted ones and excluded ones; used only to explain an id that no
     *         loaded attachment declares
     */
    public Set<String> declaredAttachmentIds() {
        Set<String> ids = new LinkedHashSet<>(supportedAttachments);
        ids.addAll(unsupportedAttachments);
        return ids.isEmpty() ? Set.of() : Collections.unmodifiableSet(ids);
    }

    /**
     * @return the tag groups this object names, required ones and forbidden ones; used only to explain a group that no
     *         loaded attachment declares
     */
    public Set<String> declaredGroups() {
        Set<String> groups = new LinkedHashSet<>(supportedGroups);
        groups.addAll(unsupportedGroups);
        return groups.isEmpty() ? Set.of() : Collections.unmodifiableSet(groups);
    }

    /**
     * Evaluates every condition except {@code ammo_count}: the half a resolver can cache per attachment set.
     *
     * @param state the state the item is drawn in, may be {@code null} (read as standalone)
     * @return whether every attachment condition holds
     */
    public boolean attachmentMatches(RenderState state) {
        RenderState effective = state == null ? RenderState.STANDALONE : state;
        if (attachedToWeapon != null && attachedToWeapon != effective.isAttachedToWeapon()) {
            return false;
        }
        if (!AttachmentTagGroupCondition.anyFitted(supportedGroups, effective.attachmentGroups())) {
            return false;
        }
        if (!AttachmentTagGroupCondition.noneFitted(unsupportedGroups, effective.attachmentGroups())) {
            return false;
        }
        if (!supportedAttachments.isEmpty() && !anyFitted(supportedAttachments, effective)) {
            return false;
        }
        return unsupportedAttachments.isEmpty() || !anyFitted(unsupportedAttachments, effective);
    }

    /**
     * Evaluates the {@code ammo_count} comparison: one integer comparison, no parsing.
     *
     * <p>A rule that asks about the ammunition count is <em>skipped</em> when the draw does not know one - a value nobody
     * supplied must never decide that geometry disappears.</p>
     *
     * @param state the state the item is drawn in, may be {@code null}
     * @return whether the ammunition condition holds
     */
    public boolean ammoMatches(RenderState state) {
        if (ammoCount == null) {
            return true;
        }
        return state != null && state.hasAmmoCount() && ammoCount.matches(state.ammoCount());
    }

    /**
     * Evaluates every declared condition, {@code ammo_count} included.
     *
     * @param state the state the item is drawn in, may be {@code null} (read as standalone)
     * @return whether the rule applies
     */
    public boolean matches(RenderState state) {
        return attachmentMatches(state) && ammoMatches(state);
    }

    private static boolean anyFitted(java.util.Set<String> ids, RenderState state) {
        for (String id : ids) {
            if (state.hasAttachment(id)) {
                return true;
            }
        }
        return false;
    }

    private static Set<String> immutable(Set<String> values) {
        if (values == null || values.isEmpty()) {
            return Set.of();
        }
        return Collections.unmodifiableSet(new LinkedHashSet<>(values));
    }
}
