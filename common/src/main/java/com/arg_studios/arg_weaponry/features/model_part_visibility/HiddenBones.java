package com.arg_studios.arg_weaponry.features.model_part_visibility;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;


public record HiddenBones(Set<String> bones) {

    /** The answer of an item that hides nothing. */
    public static final HiddenBones NONE = new HiddenBones(Set.of());

    public HiddenBones {
        bones = bones == null || bones.isEmpty() ? Set.of() : Collections.unmodifiableSet(new LinkedHashSet<>(bones));
    }

    /**
     * @param boneName a bone of the model, may be {@code null}
     * @return whether that bone's geometry must be skipped
     */
    public boolean contains(String boneName) {
        return boneName != null && bones.contains(boneName);
    }

    /** @return whether nothing is hidden, i.e. the draw is identical to the object without the feature. */
    public boolean isEmpty() {
        return bones.isEmpty();
    }

    /**
     * The bones hidden by <em>either</em> of two independent features.
     *
     * <p>Two features can decide visibility of the same model: the gun's own {@code model_part_visibility} rules and the
     * {@code magazine_override} bone swap. Their answers are combined here with one documented precedence:
     * <strong>hiding wins</strong>. A bone that either feature hides is not drawn, and neither feature can make a bone
     * that the other hides appear again - a visibility rule is a statement that the geometry must not be drawn in this
     * configuration, which no static bone swap should overrule.</p>
     *
     * <p>The combination returns one of the arguments unchanged when the other is empty, so the ordinary case - only one
     * of the two features present - costs nothing.</p>
     *
     * @param first  one answer, may be {@code null} (read as nothing hidden)
     * @param second the other answer, may be {@code null} (read as nothing hidden)
     * @return the union, never {@code null}
     */
    public static HiddenBones combine(HiddenBones first, HiddenBones second) {
        if (first == null || first.isEmpty()) {
            return second == null ? NONE : second;
        }
        if (second == null || second.isEmpty()) {
            return first;
        }
        Set<String> union = new LinkedHashSet<>(first.bones);
        union.addAll(second.bones);
        return new HiddenBones(union);
    }
}
