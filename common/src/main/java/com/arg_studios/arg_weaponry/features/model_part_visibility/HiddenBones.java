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
}
