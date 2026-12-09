package com.arg_studios.arg_weaponry.features.model_part_visibility;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * The answer of one {@code model_part_visibility} resolution: the bones whose geometry must be skipped in one draw.
 *
 * <p>The renderer asks the {@link ModelPartVisibilityResolver} for this once per draw - not once per bone - and then asks
 * {@link #contains(String)} for every bone it walks. It is therefore the cheapest question in the whole feature: a set
 * lookup, with no rule, string or JSON work behind it.</p>
 *
 * <p>A hidden bone means its cubes, its meshes, its overlay quad, a nested attachment mounted on it and every child bone:
 * the resolver has already expanded the closure along the model's hierarchy, so a descendant appears in this set in its
 * own right and no second walk is needed here.</p>
 *
 * @param bones the hidden bone names, never {@code null}
 */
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
}
