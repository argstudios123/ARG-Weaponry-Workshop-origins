package com.arg_studios.arg_weaponry.features.model_part_visibility;

import com.arg_studios.arg_weaponry.attachment.definition.feature.AttachmentFeature;
import com.google.gson.JsonObject;

import java.util.List;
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
 *     },
 *     {
 *       "part_name": "sights",
 *       "visible": false,
 *       "when": {
 *         "supports_attachment_tag_groups": "arg_scope_default",
 *         "does_not_support_attachment": "arg_pack:dmr_default_scope",
 *         "ammo_count": "ammoCount &gt; 0"
 *       }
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
 * <h2>The condition vocabulary</h2>
 * <p>Every key of {@code when} must hold, and each one reads the configuration the item is drawn in: on a gun the gun's
 * fitted attachments and ammunition, on an attachment the parent gun's, and on a standalone item "nothing is fitted" and
 * the item's own ammunition count when it has one. {@link ModelPartConditions} owns that evaluation; this record only
 * keeps the parsed rule.</p>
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
     * <p>The conditions are a {@link ModelPartConditions} value, so the same rule can be evaluated for every render state
     * without knowing the state ahead of time. Add a new supported key in one place - the key constants below plus one
     * component of {@code ModelPartConditions} and its parser case - and every consumer of this feature supports it
     * immediately.</p>
     *
     * @param partName the bone name, as authored
     * @param visible  the visibility the bone takes while every condition holds
     * @param when     the required state values; {@link ModelPartConditions#ALWAYS} means "always"
     */
    public record ModelPartRule(String partName, boolean visible, ModelPartConditions when) {

        /** Whether the item is drawn as part of a gun's attachment stack: {@code true} or {@code false}. */
        public static final String IS_ATTACHED_TO_THE_WEAPON = "is_attached_to_the_weapon";

        /** At least one of these attachment tag groups is declared by a fitted attachment. */
        public static final String SUPPORTS_ATTACHMENT_TAG_GROUPS = "supports_attachment_tag_groups";

        /** None of these attachment tag groups is declared by a fitted attachment. */
        public static final String DOES_NOT_SUPPORT_ATTACHMENT_TAG_GROUPS = "does_not_support_attachment_tag_groups";

        /** The accepted alternate spelling of {@link #DOES_NOT_SUPPORT_ATTACHMENT_TAG_GROUPS}. */
        public static final String DOES_NOT_SUPPORTS_ATTACHMENT_TAG_GROUPS =
                "does_not_supports_attachment_tag_groups";

        /** At least one of these attachment ids is fitted to the gun. */
        public static final String SUPPORTS_ATTACHMENT = "supports_attachment";

        /** None of these attachment ids is fitted to the gun. */
        public static final String DOES_NOT_SUPPORT_ATTACHMENT = "does_not_support_attachment";

        /** The accepted alternate spelling of {@link #DOES_NOT_SUPPORT_ATTACHMENT}. */
        public static final String DOES_NOT_SUPPORTS_ATTACHMENT = "does_not_supports_attachment";

        /** An {@code ammoCount <op> <n>} expression, evaluated with the animation {@code when} grammar. */
        public static final String AMMO_COUNT = "ammo_count";

        /** The condition keys this build evaluates, in documentation order. */
        public static final Set<String> SUPPORTED_CONDITIONS = Set.of(IS_ATTACHED_TO_THE_WEAPON,
                SUPPORTS_ATTACHMENT_TAG_GROUPS, DOES_NOT_SUPPORT_ATTACHMENT_TAG_GROUPS,
                DOES_NOT_SUPPORTS_ATTACHMENT_TAG_GROUPS, SUPPORTS_ATTACHMENT, DOES_NOT_SUPPORT_ATTACHMENT,
                DOES_NOT_SUPPORTS_ATTACHMENT, AMMO_COUNT);

        public ModelPartRule {
            partName = partName == null ? "" : partName.trim();
            when = when == null ? ModelPartConditions.ALWAYS : when;
        }

        /** @return whether this rule applies in every render state. */
        public boolean isUnconditional() {
            return when.isEmpty();
        }

        /** @return whether this rule tests {@link #IS_ATTACHED_TO_THE_WEAPON}. */
        public boolean testsAttachmentState() {
            return when.testsAttachmentState();
        }

        /**
         * @param key an authored condition key
         * @return the canonical spelling of that key, so an accepted alias is reported as the key it means
         */
        public static String canonically(String key) {
            if (DOES_NOT_SUPPORTS_ATTACHMENT_TAG_GROUPS.equals(key)) {
                return DOES_NOT_SUPPORT_ATTACHMENT_TAG_GROUPS;
            }
            if (DOES_NOT_SUPPORTS_ATTACHMENT.equals(key)) {
                return DOES_NOT_SUPPORT_ATTACHMENT;
            }
            return key;
        }

        /**
         * Evaluates every condition of this rule. All of them must hold; a rule without conditions always holds.
         *
         * @param state the state the bone is about to be drawn in, may be {@code null}
         * @return whether the rule applies
         */
        public boolean matches(RenderState state) {
            return when.matches(state);
        }
    }
}
