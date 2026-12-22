package com.arg_studios.arg_weaponry.features.model_part_visibility;

import com.arg_studios.arg_weaponry.client.animation.IdleAnimationSelector;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;

/**
 * The compiled nodes of the {@code model_part_visibility} condition language.
 *
 * <p>Every factory returns an immutable node; the parser compiles a JSON condition once and the resolver evaluates the
 * same nodes for every draw. Nothing here parses text, reads a file or touches a registry.</p>
 */
public final class PartConditions {

    /** Which part of the fitted configuration an attachment condition asks about. */
    public enum AttachmentTarget {
        /** An attachment id, for example {@code arg_pack:dmr_default_scope}. */
        ID,
        /** A connector slot name from the slot path of a fitted attachment, for example {@code scope}. */
        SLOT,
        /** The {@code attachment_category} of a fitted attachment, for example {@code scope}. */
        CATEGORY,
        /** An {@code attachment_tag_groups} entry declared by a fitted attachment. */
        GROUP,
        /** A slot-path prefix: {@code scope} matches {@code scope} and {@code scope/accessory}. */
        PATH_PREFIX
    }

    private static final PartCondition ALWAYS = new Always();
    private static final PartCondition NEVER = new Never();
    private static final PartCondition RANDOM_MARKER = new RandomMarker();

    private PartConditions() {
    }

    public static PartCondition always() {
        return ALWAYS;
    }

    public static PartCondition never() {
        return NEVER;
    }

    /**
     * The {@code random} keyword as a node: a marker that never restricts a condition.
     *
     * <p>It answers {@link PartCondition.Truth#TRUE} wherever it is evaluated, so a rule that declares it is eligible
     * exactly while its other conditions hold; {@link PartCondition#usesRandom()} is what tells the resolver the rule is
     * a random candidate. Negating the marker leaves the marker, because there is no comparison to negate - which is
     * what makes {@code not: { random: true }} mean "this rule is a random candidate", not "never".</p>
     *
     * @return the shared marker node
     */
    public static PartCondition random() {
        return RANDOM_MARKER;
    }

    /**
     * @param condition a compiled condition, may be {@code null}
     * @return whether it is the {@code random} marker itself
     */
    public static boolean isRandomMarker(PartCondition condition) {
        return condition instanceof RandomMarker;
    }

    /** @return whether the condition is the "always" node, i.e. restricts nothing */
    public static boolean isAlways(PartCondition condition) {
        return condition == null || condition instanceof Always;
    }

    /** @param children child conditions; an empty list is "always" (vacuous truth) */
    public static PartCondition allOf(List<PartCondition> children) {
        if (children == null || children.isEmpty()) {
            return ALWAYS;
        }
        return children.size() == 1 ? children.get(0) : new AllOf(List.copyOf(children));
    }

    /** @param children child conditions; an empty list is "never" */
    public static PartCondition anyOf(List<PartCondition> children) {
        if (children == null || children.isEmpty()) {
            return NEVER;
        }
        return children.size() == 1 ? children.get(0) : new AnyOf(List.copyOf(children));
    }

    public static PartCondition not(PartCondition child) {
        if (child == null) {
            return NEVER;
        }
        // The random keyword is a marker, not a comparison: there is nothing to negate, so `not: { random: true }`
        // keeps the marker and with it the random-candidate meaning.
        return isRandomMarker(child) ? child : new Not(child);
    }

    public static PartCondition attachedToWeapon(boolean expected) {
        return new AttachedToWeapon(expected);
    }

    public static PartCondition attachment(AttachmentTarget target, Set<String> values, boolean negate) {
        return new AttachmentCondition(target, PartCondition.copy(values), negate);
    }

    public static PartCondition inHands(boolean expected) {
        return new InHands(expected);
    }

    public static PartCondition fireMode(Set<String> modes, boolean negate) {
        return new FireMode(PartCondition.normaliseFireModes(modes), negate);
    }

    public static PartCondition ammoCount(IdleAnimationSelector.AmmoCondition condition) {
        return condition == null || condition.isAlways() ? ALWAYS : new AmmoCount(condition);
    }

    public static PartCondition reloading(boolean expected) {
        return new Reloading(expected);
    }

    public static PartCondition emptyReload(boolean expected) {
        return new EmptyReload(expected);
    }

    public static PartCondition aiming(boolean expected) {
        return new Aiming(expected);
    }

    /**
     * Compiles one {@code ammo_count <operator> <integer>} expression.
     *
     * <p>Both spellings are accepted for content compatibility: {@code ammo_count == 0} (the documented spelling) and
     * {@code ammoCount == 0} (what the shipped packs already write). An absent, blank or {@code *} expression is
     * {@link IdleAnimationSelector.AmmoCondition#ALWAYS}; anything outside the documented grammar returns
     * {@code null}, so the caller can report it and skip the rule.</p>
     *
     * @param text the authored expression, may be {@code null}
     * @return the compiled comparison, or {@code null} when it is outside the grammar
     */
    public static IdleAnimationSelector.AmmoCondition compileAmmoExpression(String text) {
        if (text == null) {
            return IdleAnimationSelector.AmmoCondition.ALWAYS;
        }
        String trimmed = text.trim();
        if (trimmed.isEmpty() || "*".equals(trimmed)) {
            return IdleAnimationSelector.AmmoCondition.ALWAYS;
        }
        String variable = "ammo_count";
        String normalised = trimmed;
        if (trimmed.startsWith(variable)
                && (trimmed.length() == variable.length()
                || Character.isWhitespace(trimmed.charAt(variable.length())))) {
            normalised = IdleAnimationSelector.AMMO_VARIABLE + trimmed.substring(variable.length());
        }
        return IdleAnimationSelector.compile(normalised);
    }

    private static final class Always implements PartCondition {
        @Override
        public Truth evaluate(RenderState state) {
            return Truth.TRUE;
        }

        @Override
        public boolean usesLiveState() {
            return false;
        }
    }

    private static final class Never implements PartCondition {
        @Override
        public Truth evaluate(RenderState state) {
            return Truth.FALSE;
        }

        @Override
        public boolean usesLiveState() {
            return false;
        }
    }

    /** The {@code random} keyword: always true, and marks its rule a random candidate. */
    private static final class RandomMarker implements PartCondition {
        @Override
        public Truth evaluate(RenderState state) {
            return Truth.TRUE;
        }

        @Override
        public boolean usesLiveState() {
            return false;
        }

        @Override
        public boolean usesRandom() {
            return true;
        }
    }

    private record AllOf(List<PartCondition> children) implements PartCondition {
        @Override
        public Truth evaluate(RenderState state) {
            boolean unknown = false;
            for (PartCondition child : children) {
                Truth truth = child.evaluate(state);
                if (truth == Truth.FALSE) {
                    return Truth.FALSE;
                }
                if (truth == Truth.UNKNOWN) {
                    unknown = true;
                }
            }
            return unknown ? Truth.UNKNOWN : Truth.TRUE;
        }

        @Override
        public boolean usesLiveState() {
            return any(children, PartCondition::usesLiveState);
        }

        @Override
        public boolean usesRandom() {
            return any(children, PartCondition::usesRandom);
        }

        @Override
        public Set<PartCondition.LiveInput> liveInputs() {
            return liveInputsOf(children);
        }

        @Override
        public boolean usesAttachedFlag() {
            return any(children, PartCondition::usesAttachedFlag);
        }

        @Override
        public Set<String> declaredAttachmentIds() {
            return union(children, PartCondition::declaredAttachmentIds);
        }

        @Override
        public Set<String> declaredGroups() {
            return union(children, PartCondition::declaredGroups);
        }

        @Override
        public Set<String> declaredSlots() {
            return union(children, PartCondition::declaredSlots);
        }

        @Override
        public Set<String> declaredCategories() {
            return union(children, PartCondition::declaredCategories);
        }

        @Override
        public Set<String> declaredPathPrefixes() {
            return union(children, PartCondition::declaredPathPrefixes);
        }
    }

    private record AnyOf(List<PartCondition> children) implements PartCondition {
        @Override
        public Truth evaluate(RenderState state) {
            boolean unknown = false;
            for (PartCondition child : children) {
                Truth truth = child.evaluate(state);
                if (truth == Truth.TRUE) {
                    return Truth.TRUE;
                }
                if (truth == Truth.UNKNOWN) {
                    unknown = true;
                }
            }
            return unknown ? Truth.UNKNOWN : Truth.FALSE;
        }

        @Override
        public boolean usesLiveState() {
            return any(children, PartCondition::usesLiveState);
        }

        @Override
        public boolean usesRandom() {
            return any(children, PartCondition::usesRandom);
        }

        @Override
        public Set<PartCondition.LiveInput> liveInputs() {
            return liveInputsOf(children);
        }

        @Override
        public boolean usesAttachedFlag() {
            return any(children, PartCondition::usesAttachedFlag);
        }

        @Override
        public Set<String> declaredAttachmentIds() {
            return union(children, PartCondition::declaredAttachmentIds);
        }

        @Override
        public Set<String> declaredGroups() {
            return union(children, PartCondition::declaredGroups);
        }

        @Override
        public Set<String> declaredSlots() {
            return union(children, PartCondition::declaredSlots);
        }

        @Override
        public Set<String> declaredCategories() {
            return union(children, PartCondition::declaredCategories);
        }

        @Override
        public Set<String> declaredPathPrefixes() {
            return union(children, PartCondition::declaredPathPrefixes);
        }
    }

    private record Not(PartCondition child) implements PartCondition {
        @Override
        public Truth evaluate(RenderState state) {
            return child.evaluate(state).negate();
        }

        @Override
        public boolean usesLiveState() {
            return child.usesLiveState();
        }

        @Override
        public boolean usesRandom() {
            return child.usesRandom();
        }

        @Override
        public Set<PartCondition.LiveInput> liveInputs() {
            return child.liveInputs();
        }

        @Override
        public boolean usesAttachedFlag() {
            return child.usesAttachedFlag();
        }

        @Override
        public Set<String> declaredAttachmentIds() {
            return child.declaredAttachmentIds();
        }

        @Override
        public Set<String> declaredGroups() {
            return child.declaredGroups();
        }

        @Override
        public Set<String> declaredSlots() {
            return child.declaredSlots();
        }

        @Override
        public Set<String> declaredCategories() {
            return child.declaredCategories();
        }

        @Override
        public Set<String> declaredPathPrefixes() {
            return child.declaredPathPrefixes();
        }
    }

    private record AttachedToWeapon(boolean expected) implements PartCondition {
        @Override
        public Truth evaluate(RenderState state) {
            RenderState effective = state == null ? RenderState.STANDALONE : state;
            return Truth.of(effective.isAttachedToWeapon() == expected);
        }

        @Override
        public boolean usesLiveState() {
            return false;
        }

        @Override
        public boolean usesAttachedFlag() {
            return true;
        }
    }

    private record AttachmentCondition(AttachmentTarget target, Set<String> values, boolean negate)
            implements PartCondition {
        @Override
        public Truth evaluate(RenderState state) {
            RenderState effective = state == null ? RenderState.STANDALONE : state;
            boolean present = switch (target) {
                case ID -> any(effective.attachmentIds(), values);
                case SLOT -> any(effective.attachmentSlots(), values);
                case CATEGORY -> any(effective.attachmentCategories(), values);
                case GROUP -> any(effective.attachmentGroups(), values);
                case PATH_PREFIX -> anyPrefix(effective, values);
            };
            return Truth.of(present != negate);
        }

        @Override
        public boolean usesLiveState() {
            return false;
        }

        @Override
        public Set<String> declaredAttachmentIds() {
            return target == AttachmentTarget.ID ? values : Set.of();
        }

        @Override
        public Set<String> declaredGroups() {
            return target == AttachmentTarget.GROUP ? values : Set.of();
        }

        @Override
        public Set<String> declaredSlots() {
            return target == AttachmentTarget.SLOT ? values : Set.of();
        }

        @Override
        public Set<String> declaredCategories() {
            return target == AttachmentTarget.CATEGORY ? values : Set.of();
        }

        @Override
        public Set<String> declaredPathPrefixes() {
            return target == AttachmentTarget.PATH_PREFIX ? values : Set.of();
        }

        private static boolean any(Set<String> present, Set<String> wanted) {
            for (String value : wanted) {
                if (present.contains(value)) {
                    return true;
                }
            }
            return false;
        }

        private static boolean anyPrefix(RenderState state, Set<String> prefixes) {
            for (String prefix : prefixes) {
                if (state.hasAttachmentAtPathPrefix(prefix)) {
                    return true;
                }
            }
            return false;
        }
    }

    private record InHands(boolean expected) implements PartCondition {
        @Override
        public Truth evaluate(RenderState state) {
            Boolean value = state == null ? null : state.inHands();
            return value == null ? Truth.UNKNOWN : Truth.of(value == expected);
        }

        @Override
        public boolean usesLiveState() {
            return true;
        }

        @Override
        public Set<PartCondition.LiveInput> liveInputs() {
            return Set.of(PartCondition.LiveInput.IN_HANDS);
        }
    }

    private record FireMode(Set<String> modes, boolean negate) implements PartCondition {
        @Override
        public Truth evaluate(RenderState state) {
            String selected = state == null ? null : state.fireMode();
            if (selected == null || selected.isBlank()) {
                return Truth.UNKNOWN;
            }
            boolean match = modes.contains(selected.trim().toLowerCase(Locale.ROOT));
            return Truth.of(match != negate);
        }

        @Override
        public boolean usesLiveState() {
            return true;
        }

        @Override
        public Set<PartCondition.LiveInput> liveInputs() {
            return Set.of(PartCondition.LiveInput.FIRE_MODE);
        }
    }

    private record AmmoCount(IdleAnimationSelector.AmmoCondition condition) implements PartCondition {
        @Override
        public Truth evaluate(RenderState state) {
            if (state == null || !state.hasAmmoCount()) {
                return Truth.UNKNOWN;
            }
            return Truth.of(condition.matches(state.ammoCount()));
        }

        @Override
        public boolean usesLiveState() {
            return true;
        }

        @Override
        public Set<PartCondition.LiveInput> liveInputs() {
            return Set.of(PartCondition.LiveInput.AMMO_COUNT);
        }
    }

    private record Reloading(boolean expected) implements PartCondition {
        @Override
        public Truth evaluate(RenderState state) {
            Boolean value = state == null ? null : state.reloading();
            return value == null ? Truth.UNKNOWN : Truth.of(value == expected);
        }

        @Override
        public boolean usesLiveState() {
            return true;
        }

        @Override
        public Set<PartCondition.LiveInput> liveInputs() {
            return Set.of(PartCondition.LiveInput.RELOADING);
        }
    }

    private record EmptyReload(boolean expected) implements PartCondition {
        @Override
        public Truth evaluate(RenderState state) {
            Boolean value = state == null ? null : state.emptyReload();
            return value == null ? Truth.UNKNOWN : Truth.of(value == expected);
        }

        @Override
        public boolean usesLiveState() {
            return true;
        }

        @Override
        public Set<PartCondition.LiveInput> liveInputs() {
            return Set.of(PartCondition.LiveInput.EMPTY_RELOAD);
        }
    }

    private record Aiming(boolean expected) implements PartCondition {
        @Override
        public Truth evaluate(RenderState state) {
            Boolean value = state == null ? null : state.aiming();
            return value == null ? Truth.UNKNOWN : Truth.of(value == expected);
        }

        @Override
        public boolean usesLiveState() {
            return true;
        }

        @Override
        public Set<PartCondition.LiveInput> liveInputs() {
            return Set.of(PartCondition.LiveInput.AIMING);
        }
    }

    private static boolean any(List<PartCondition> children,
                               java.util.function.Predicate<PartCondition> test) {
        for (PartCondition child : children) {
            if (test.test(child)) {
                return true;
            }
        }
        return false;
    }

    /**
     * @param children the children of a combinator
     * @return every live value any child reads, in child order; empty when none does
     */
    private static Set<PartCondition.LiveInput> liveInputsOf(List<PartCondition> children) {
        Set<PartCondition.LiveInput> inputs = null;
        for (PartCondition child : children) {
            Set<PartCondition.LiveInput> childInputs = child.liveInputs();
            if (childInputs.isEmpty()) {
                continue;
            }
            if (inputs == null) {
                inputs = new LinkedHashSet<>();
            }
            inputs.addAll(childInputs);
        }
        return inputs == null || inputs.isEmpty() ? Set.of() : Set.copyOf(inputs);
    }

    private static Set<String> union(List<PartCondition> children, Function<PartCondition, Set<String>> extractor) {
        Set<String> union = null;
        for (PartCondition child : children) {
            Set<String> values = extractor.apply(child);
            if (values == null || values.isEmpty()) {
                continue;
            }
            if (union == null) {
                union = new LinkedHashSet<>();
            }
            union.addAll(values);
        }
        return union == null || union.isEmpty() ? Set.of() : Set.copyOf(union);
    }
}
