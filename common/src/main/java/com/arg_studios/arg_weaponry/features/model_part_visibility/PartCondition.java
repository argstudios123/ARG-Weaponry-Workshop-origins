package com.arg_studios.arg_weaponry.features.model_part_visibility;

import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;

/**
 * One compiled {@code model_part_visibility} condition.
 *
 * <p>The JSON condition tree is read once per definition, at content load, and compiled into instances of this
 * interface; evaluating a bone's visibility per draw only walks the compiled nodes - set lookups and boolean
 * comparisons - and never touches JSON or splits a string. Every node carries its own
 * {@link #usesLiveState()} answer, which lets {@link ModelPartVisibilityResolver} keep caching the
 * attachment-only half per fitted configuration exactly as before.</p>
 *
 * <h2>Three truth values, not two</h2>
 * <p>A draw may not know a value a condition asks about - the ammunition count of a preview, the reload state of a
 * static ground item, the held context of the display editor. Treating such a value as {@code false} would hide
 * geometry nobody asked to hide, so evaluation yields {@link Truth#UNKNOWN} and the rule that owns the condition does
 * not speak at all. Logical combinators follow Kleene three-valued logic:</p>
 * <ul>
 *   <li>{@code all}: any {@code FALSE} is {@code FALSE}; otherwise any {@code UNKNOWN} is {@code UNKNOWN}; else
 *       {@code TRUE};</li>
 *   <li>{@code any}: any {@code TRUE} is {@code TRUE}; otherwise any {@code UNKNOWN} is {@code UNKNOWN}; else
 *       {@code FALSE};</li>
 *   <li>{@code not}: flips {@code TRUE} and {@code FALSE} and leaves {@code UNKNOWN} unknown.</li>
 * </ul>
 *
 * <p>The interface also offers a plain {@link #predicate()} view for callers that only need a boolean; it reads
 * {@code UNKNOWN} as {@code false} and must never be used to decide that geometry disappears.</p>
 */
public interface PartCondition {

    /** The answer of one condition in one draw: true, false, or not knowable from the context supplied. */
    enum Truth {
        TRUE,
        FALSE,
        UNKNOWN;

        /**
         * @param value a boolean
         * @return {@link #TRUE} or {@link #FALSE} for that value
         */
        public static Truth of(boolean value) {
            return value ? TRUE : FALSE;
        }

        /**
         * @return the negation of this truth value; {@link #UNKNOWN} stays unknown
         */
        public Truth negate() {
            return this == TRUE ? FALSE : this == FALSE ? TRUE : UNKNOWN;
        }
    }

    /** The live gun values a condition can read; the key a random roll is held against. */
    enum LiveInput {
        /** {@code ammo_count} */
        AMMO_COUNT,
        /** {@code in_hands} */
        IN_HANDS,
        /** {@code fire_mode} / {@code not_fire_mode} */
        FIRE_MODE,
        /** {@code is_reloading} */
        RELOADING,
        /** {@code is_empty_reload} */
        EMPTY_RELOAD,
        /** {@code is_aiming} */
        AIMING
    }

    /**
     * @param state the draw context, may be {@code null} (read as a standalone item)
     * @return the three-valued answer; never {@code null}
     */
    Truth evaluate(RenderState state);

    /**
     * @return whether this condition reads a value that can change between frames (fire mode, ammunition count,
     *         held context, reload or aiming state); {@code false} means the answer depends only on the fitted
     *         attachment configuration and can be cached per configuration
     */
    boolean usesLiveState();

    /**
     * @return the live values this condition reads; empty when it reads none. A random rule rolls once per state and
     *         holds the result until one of these values - or the fitted configuration - changes, so a value the
     *         condition does not read never re-rolls it
     */
    default Set<LiveInput> liveInputs() {
        return Set.of();
    }

    /**
     * @return whether this condition declares the {@code random} keyword. The keyword is a marker, not a comparison: it
     *         never rejects a rule by itself, and a rule that carries it only speaks when it is the random rule picked
     *         for its bone (see {@link ModelPartVisibilityResolver})
     */
    default boolean usesRandom() {
        return false;
    }

    /**
     * @return whether this condition reads the {@code is_attached_to_the_weapon} flag, which has no meaning on a gun's
     *         own model
     */
    default boolean usesAttachedFlag() {
        return false;
    }

    /** @return the attachment ids this condition names, for the one-shot typo explanation; never {@code null}. */
    default Set<String> declaredAttachmentIds() {
        return Set.of();
    }

    /** @return the attachment tag groups this condition names; never {@code null}. */
    default Set<String> declaredGroups() {
        return Set.of();
    }

    /** @return the attachment tag groups this condition names; a convenience view of {@link #declaredGroups()}. */
    default Set<String> supportedGroups() {
        return declaredGroups();
    }

    /** @return the attachment slots this condition names; never {@code null}. */
    default Set<String> declaredSlots() {
        return Set.of();
    }

    /** @return the attachment categories this condition names; never {@code null}. */
    default Set<String> declaredCategories() {
        return Set.of();
    }

    /** @return the slot-path prefixes this condition names; never {@code null}. */
    default Set<String> declaredPathPrefixes() {
        return Set.of();
    }

    /**
     * @return a boolean view of this compiled condition: {@link Truth#TRUE} is {@code true}, everything else is
     *         {@code false}; never use it to decide that geometry is hidden
     */
    default Predicate<RenderState> predicate() {
        return state -> evaluate(state) == Truth.TRUE;
    }

    /**
     * @param values a set of identifiers, may be {@code null}
     * @return the identifiers as an immutable set, or an empty set
     */
    static Set<String> copy(Set<String> values) {
        return values == null || values.isEmpty() ? Set.of() : Set.copyOf(values);
    }

    /**
     * @param modes fire-mode names
     * @return the names lower-cased and trimmed, for case-insensitive comparison
     */
    static Set<String> normaliseFireModes(Set<String> modes) {
        if (modes == null || modes.isEmpty()) {
            return Set.of();
        }
        java.util.Set<String> normalised = new java.util.LinkedHashSet<>();
        for (String mode : modes) {
            if (mode != null && !mode.isBlank()) {
                normalised.add(mode.trim().toLowerCase(Locale.ROOT));
            }
        }
        return normalised.isEmpty() ? Set.of() : Set.copyOf(normalised);
    }
}
