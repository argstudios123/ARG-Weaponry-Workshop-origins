package com.arg_studios.arg_weaponry.features.model_part_visibility;

import com.arg_studios.arg_weaponry.attachment.definition.feature.AttachmentFeature;
import com.google.gson.JsonObject;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The {@code model_part_visibility} feature: which bones of this item's own model are hidden, and under which condition.
 *
 * <p>Authored as one entry of the definition's {@code advanced_features} array:</p>
 * <pre>
 * {
 *   "feature_type": "model_part_visibility",
 *   "model_parts": [
 *     {
 *       "part_name": "scope_overlay",
 *       "visible": false,
 *       "when": { "is_attached_to_the_weapon": false }
 *     }
 *   ]
 * }
 * </pre>
 *
 * <h2>What one rule means</h2>
 * <p>{@code part_name} is a bone of <em>this</em> item's own model (the attachment's, the ammunition's or the gun's).
 * When every condition in {@code when} holds, that bone takes the declared {@code visible} value; when they do not, the
 * bone keeps its ordinary visibility - the feature never reveals geometry, it only skips submission. A rule without a
 * {@code when} object (or with an empty one) always applies. Hiding a bone hides its cubes, its children and therefore
 * every child cube, and when several rules name the same bone the last matching one wins.</p>
 *
 * <p>The feature is optional and additive: a definition that does not declare it renders exactly as before, which is why
 * every consumer asks the compiled {@link ModelPartVisibilityResolver} rather than testing the feature's presence.</p>
 *
 * <p>This record is immutable data with no Minecraft types: it is parsed once per content load and can be compared and
 * tested without a game. The renderer-side decision lives in {@link ModelPartVisibilityResolver}.</p>
 *
 * @param rules  the declared rules, in declaration order
 * @param source the authored object
 */
public record ModelPartVisibilityFeature(List<ModelPartRule> rules, JsonObject source) implements AttachmentFeature {

    /** The documented {@code feature_type} value. */
    public static final String TYPE = "model_part_visibility";

    /** Every property this feature accepts. */
    public static final Set<String> KEYS = Set.of("feature_type", "model_parts");

    /** The property holding the rule list. */
    public static final String MODEL_PARTS = "model_parts";

    public ModelPartVisibilityFeature {
        rules = List.copyOf(rules);
        if (source == null) {
            throw new IllegalArgumentException("A model_part_visibility feature must keep its authored object");
        }
    }

    /**
     * @param source the authored object
     * @return a feature with no rules, which hides nothing
     */
    public static ModelPartVisibilityFeature empty(JsonObject source) {
        return new ModelPartVisibilityFeature(List.of(), source);
    }

    @Override
    public String type() {
        return TYPE;
    }

    /** @return whether this feature declares no usable rule, i.e. it cannot change any visibility. */
    public boolean isEmpty() {
        return rules.isEmpty();
    }

    /**
     * One {@code model_parts} entry: a bone of this item's model, the visibility it takes while its conditions hold, and
     * those conditions.
     *
     * <p>The conditions are stored as a state key mapped onto the value that state must equal, exactly as authored, so
     * the same object can be evaluated for every render state without knowing the state ahead of time. Add a new
     * supported key in one place - {@link #SUPPORTED_CONDITIONS} plus one case in {@link #matches(RenderState)} - and
     * every consumer of this feature supports it immediately.</p>
     *
     * @param partName   the bone name, as authored
     * @param visible    the visibility the bone takes while every condition holds
     * @param conditions the required state values, keyed by state name; empty means "always"
     */
    public record ModelPartRule(String partName, boolean visible, Map<String, Boolean> conditions) {

        /** The one condition key this build evaluates: whether the item is drawn as part of a gun's attachment stack. */
        public static final String IS_ATTACHED_TO_THE_WEAPON = "is_attached_to_the_weapon";

        /** The condition keys this build evaluates, in documentation order. */
        public static final Set<String> SUPPORTED_CONDITIONS = Set.of(IS_ATTACHED_TO_THE_WEAPON);

        public ModelPartRule {
            partName = partName == null ? "" : partName.trim();
            conditions = conditions == null ? Map.of()
                    : Collections.unmodifiableMap(new LinkedHashMap<>(conditions));
        }

        /** @return whether this rule applies in every render state. */
        public boolean isUnconditional() {
            return conditions.isEmpty();
        }

        /** @return whether this rule tests {@link #IS_ATTACHED_TO_THE_WEAPON}. */
        public boolean testsAttachmentState() {
            return conditions.containsKey(IS_ATTACHED_TO_THE_WEAPON);
        }

        /**
         * Evaluates every condition of this rule. All of them must hold; a rule without conditions always holds.
         *
         * @param state the state the bone is about to be drawn in, may be {@code null}
         * @return whether the rule applies
         */
        public boolean matches(RenderState state) {
            for (Map.Entry<String, Boolean> condition : conditions.entrySet()) {
                switch (condition.getKey()) {
                    case IS_ATTACHED_TO_THE_WEAPON -> {
                        if (RenderState.attached(state) != Boolean.TRUE.equals(condition.getValue())) {
                            return false;
                        }
                    }
                    // An unknown key never matches: the parser refuses such a rule, so this only guards data built in
                    // code. A rule that cannot be evaluated must not silently hide geometry.
                    default -> {
                        return false;
                    }
                }
            }
            return true;
        }
    }
}
