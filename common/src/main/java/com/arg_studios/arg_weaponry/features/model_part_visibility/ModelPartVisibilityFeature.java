package com.arg_studios.arg_weaponry.features.model_part_visibility;

import com.arg_studios.arg_weaponry.attachment.definition.feature.AttachmentFeature;
import com.google.gson.JsonObject;

import java.util.List;
import java.util.Set;

/**
 * The {@code model_part_visibility} feature: which bones of this item's own model are visible, and under which condition.
 *
 * <p>Authored as one entry of the definition's {@code advanced_features} array. The schema is one unified,
 * snake_case design built directly into {@code part_name} + {@code visible} + {@code when}:</p>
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
 *       "part_name": "sight_*",
 *       "visible": true,
 *       "when": {
 *         "all": [
 *           "ammo_count &gt; 0",
 *           { "not": { "has_attachment_group": "arg_scope_default" } }
 *         ]
 *       }
 *     }
 *   ]
 * }
 * </pre>
 *
 * <h2>What one rule means</h2>
 * <p>{@code part_name} names a bone of <em>this</em> item's own model (the attachment's, the ammunition's or the gun's).
 * A {@code *} in the name is a simple wildcard: {@code sight_*} matches {@code sight_front} and {@code sight_rear},
 * {@code *} matches every bone. {@code visible} defaults to {@code true}. Hiding a bone hides its cubes, its children
 * and therefore every child cube, and when several rules name the same bone the last rule that speaks wins.</p>
 *
 * <h2>How {@code visible} and {@code when} work together</h2>
 * <ul>
 *   <li>No {@code when} (or an empty object / {@code "*"}): the bone always takes the declared {@code visible} value.</li>
 *   <li>{@code when} holds: the rule speaks and the bone takes the declared {@code visible} value - {@code true}
 *       shows it, {@code false} hides it. A later rule that speaks for the same bone replaces an earlier one.</li>
 *   <li>{@code when} does not hold: the rule stays silent and the bone keeps its ordinary visibility, exactly as if
 *       the rule had not been written. A false condition never flips or hides geometry; the feature only hides through
 *       a rule that speaks with {@code visible: false}.</li>
 *   <li>When the condition asks about a value the current draw does not know (a preview's ammunition count, a static
 *       item's reload or aiming state), the condition is {@code UNKNOWN} and the rule does not speak either, so missing
 *       context never hides geometry.</li>
 * </ul>
 *
 * <h2>The unified condition vocabulary (all inside {@code when})</h2>
 * <ul>
 *   <li>Combinators: {@code all} (array, AND), {@code any} (array, OR), {@code not} (single condition). Each child may be
 *       an object or a shorthand string; several keys in one object are an implicit AND.</li>
 *   <li>Attachment checks, each accepting a string or an array of strings: {@code has_attachment} /
 *       {@code missing_attachment}, {@code has_attachment_group} / {@code missing_attachment_group},
 *       {@code has_attachment_in_slot} / {@code missing_attachment_in_slot}, {@code has_attachment_in_category} /
 *       {@code missing_attachment_in_category}, {@code has_attachment_at_path} / {@code missing_attachment_at_path},
 *       plus {@code is_attached_to_the_weapon} (boolean). The shipped spellings {@code supports_attachment},
 *       {@code does_not_support_attachment}, {@code does_not_supports_attachment},
 *       {@code supports_attachment_tag_groups}, {@code does_not_support_attachment_tag_groups} and
 *       {@code does_not_supports_attachment_tag_groups} are accepted as aliases.</li>
 *   <li>Live gun state: {@code in_hands}, {@code fire_mode} / {@code not_fire_mode} (case-insensitive names),
 *       {@code ammo_count} (an exact integer or an {@code "ammo_count <op> <n>"} string), {@code is_reloading},
 *       {@code is_empty_reload}, {@code is_aiming}.</li>
 *   <li>The random marker: {@code random} (a boolean key {@code {"random": true}}, the string {@code "random"}, or an
 *       item of an {@code all}/{@code any} array). It never restricts the rule - the other conditions still decide
 *       eligibility - and marks the rule as one of the random candidates for its bone. When no rule without the keyword
 *       declares a bone and several random rules for it are eligible, one of them is picked at random, once per
 *       relevant state (the fitted attachments and the live values the rules read), so the visibility never flickers
 *       between frames.</li>
 * </ul>
 *
 * <p>{@link PartCondition} owns the compiled tree and {@link ModelPartVisibilityParser} reports any malformed key
 * against the exact pack file and ignores only that rule. The feature is optional and additive: a definition that does
 * not declare it renders exactly as before.</p>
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

    public boolean isEmpty() {
        return rules.isEmpty();
    }

    /**
     * One declared rule: a bone (or wildcard), the visibility it declares and the compiled condition that decides it.
     *
     * @param partName the bone name or simple {@code *} wildcard
     * @param visible  the visibility the rule declares
     * @param when     the compiled condition; {@link PartConditions#always()} when the rule is unconditional
     */
    public record ModelPartRule(String partName, boolean visible, PartCondition when) {

        /** The rule name property. */
        public static final String PART_NAME = "part_name";
        /** The rule visibility property. */
        public static final String VISIBLE = "visible";
        /** The rule condition property. */
        public static final String WHEN = "when";

        /** AND of an array of child conditions. */
        public static final String ALL = "all";
        /** OR of an array of child conditions. */
        public static final String ANY = "any";
        /** Negation of one child condition. */
        public static final String NOT = "not";

        /** Item is drawn as part of a gun's attachment stack (meaningless on a gun's own model). */
        public static final String IS_ATTACHED_TO_THE_WEAPON = "is_attached_to_the_weapon";

        /** At least one named attachment id is fitted. */
        public static final String HAS_ATTACHMENT = "has_attachment";
        /** No named attachment id is fitted. */
        public static final String MISSING_ATTACHMENT = "missing_attachment";
        /** Shipped alias of {@link #HAS_ATTACHMENT}. */
        public static final String SUPPORTS_ATTACHMENT = "supports_attachment";
        /** Shipped alias of {@link #MISSING_ATTACHMENT}. */
        public static final String DOES_NOT_SUPPORT_ATTACHMENT = "does_not_support_attachment";
        /** Shipped alternate spelling of {@link #MISSING_ATTACHMENT}. */
        public static final String DOES_NOT_SUPPORTS_ATTACHMENT = "does_not_supports_attachment";

        /** Plural alias of {@link #HAS_ATTACHMENT} - the spelling the {@code sound} feature uses for a list of ids. */
        public static final String HAS_ATTACHMENTS = "has_attachments";
        /** Plural alias of {@link #MISSING_ATTACHMENT}. */
        public static final String MISSING_ATTACHMENTS = "missing_attachments";
        /** Plural alias of {@link #SUPPORTS_ATTACHMENT}. */
        public static final String SUPPORTS_ATTACHMENTS = "supports_attachments";
        /** Plural alias of {@link #DOES_NOT_SUPPORT_ATTACHMENT}. */
        public static final String DOES_NOT_SUPPORT_ATTACHMENTS = "does_not_support_attachments";
        /** Plural alias of {@link #DOES_NOT_SUPPORTS_ATTACHMENT}. */
        public static final String DOES_NOT_SUPPORTS_ATTACHMENTS = "does_not_supports_attachments";

        /** At least one named attachment tag group is declared by a fitted attachment. */
        public static final String HAS_ATTACHMENT_GROUP = "has_attachment_group";
        /** No named attachment tag group is declared by a fitted attachment. */
        public static final String MISSING_ATTACHMENT_GROUP = "missing_attachment_group";
        /** Shipped alias of {@link #HAS_ATTACHMENT_GROUP}. */
        public static final String SUPPORTS_ATTACHMENT_TAG_GROUPS = "supports_attachment_tag_groups";
        /** Shipped alias of {@link #MISSING_ATTACHMENT_GROUP}. */
        public static final String DOES_NOT_SUPPORT_ATTACHMENT_TAG_GROUPS =
                "does_not_support_attachment_tag_groups";
        /** Shipped alternate spelling of {@link #MISSING_ATTACHMENT_GROUP}. */
        public static final String DOES_NOT_SUPPORTS_ATTACHMENT_TAG_GROUPS =
                "does_not_supports_attachment_tag_groups";

        /** An attachment is fitted in the named slot. */
        public static final String HAS_ATTACHMENT_IN_SLOT = "has_attachment_in_slot";
        /** No attachment is fitted in the named slot. */
        public static final String MISSING_ATTACHMENT_IN_SLOT = "missing_attachment_in_slot";
        /** An attachment of the named category is fitted. */
        public static final String HAS_ATTACHMENT_IN_CATEGORY = "has_attachment_in_category";
        /** No attachment of the named category is fitted. */
        public static final String MISSING_ATTACHMENT_IN_CATEGORY = "missing_attachment_in_category";
        /** An attachment is installed at the named slot-path prefix. */
        public static final String HAS_ATTACHMENT_AT_PATH = "has_attachment_at_path";
        /** No attachment is installed at the named slot-path prefix. */
        public static final String MISSING_ATTACHMENT_AT_PATH = "missing_attachment_at_path";

        /** The gun is drawn held in a hand (or, for {@code false}, not held in a hand). */
        public static final String IN_HANDS = "in_hands";
        /** The selected fire mode matches one of the named modes. */
        public static final String FIRE_MODE = "fire_mode";
        /** The selected fire mode matches none of the named modes. */
        public static final String NOT_FIRE_MODE = "not_fire_mode";
        /** Exact ammunition count or an {@code ammo_count <op> <n>} expression. */
        public static final String AMMO_COUNT = "ammo_count";
        /** A reload is (or is not) in flight. */
        public static final String IS_RELOADING = "is_reloading";
        /** The running reload started (or did not start) on an empty magazine. */
        public static final String IS_EMPTY_RELOAD = "is_empty_reload";
        /** The gun is (or is not) aiming down its sights. */
        public static final String IS_AIMING = "is_aiming";
        /** Marks the rule as a random candidate: {@code "random": true} (or the string {@code "random"}). */
        public static final String RANDOM = "random";

        /** Every key a {@code when} object accepts, including the shipped aliases. */
        public static final Set<String> SUPPORTED_CONDITIONS = Set.of(ALL, ANY, NOT, IS_ATTACHED_TO_THE_WEAPON,
                HAS_ATTACHMENT, MISSING_ATTACHMENT, SUPPORTS_ATTACHMENT, DOES_NOT_SUPPORT_ATTACHMENT,
                DOES_NOT_SUPPORTS_ATTACHMENT, HAS_ATTACHMENTS, MISSING_ATTACHMENTS, SUPPORTS_ATTACHMENTS,
                DOES_NOT_SUPPORT_ATTACHMENTS, DOES_NOT_SUPPORTS_ATTACHMENTS,
                HAS_ATTACHMENT_GROUP, MISSING_ATTACHMENT_GROUP,
                SUPPORTS_ATTACHMENT_TAG_GROUPS, DOES_NOT_SUPPORT_ATTACHMENT_TAG_GROUPS,
                DOES_NOT_SUPPORTS_ATTACHMENT_TAG_GROUPS, HAS_ATTACHMENT_IN_SLOT, MISSING_ATTACHMENT_IN_SLOT,
                HAS_ATTACHMENT_IN_CATEGORY, MISSING_ATTACHMENT_IN_CATEGORY, HAS_ATTACHMENT_AT_PATH,
                MISSING_ATTACHMENT_AT_PATH, IN_HANDS, FIRE_MODE, NOT_FIRE_MODE, AMMO_COUNT, IS_RELOADING,
                IS_EMPTY_RELOAD, IS_AIMING, RANDOM);

        public ModelPartRule {
            partName = partName == null ? "" : partName.trim();
            when = when == null ? PartConditions.always() : when;
        }

        /** @return whether this rule declares no condition at all. */
        public boolean isUnconditional() {
            return PartConditions.isAlways(when);
        }

        /** @return whether this rule reads {@code is_attached_to_the_weapon}, meaningless on a gun's own model. */
        public boolean testsAttachmentState() {
            return when.usesAttachedFlag();
        }

        /** @return whether this rule reads a value that can change between frames. */
        public boolean isDynamic() {
            return when.usesLiveState();
        }

        /**
         * @return whether this rule declares the {@code random} keyword. A random rule is a candidate: it speaks only
         *         when it is the random rule picked for its bone, and only while no rule without the keyword declares
         *         that bone (see {@link ModelPartVisibilityResolver})
         */
        public boolean usesRandom() {
            return when.usesRandom();
        }

        /** @return the live values this rule reads, which is what a random roll is held against. */
        public Set<PartCondition.LiveInput> liveInputs() {
            return when.liveInputs();
        }

        /**
         * Evaluates whether the condition holds as a plain boolean; {@code UNKNOWN} reads as {@code false}.
         *
         * @param state the draw context
         * @return whether the condition holds
         */
        public boolean matches(RenderState state) {
            return when.evaluate(state) == PartCondition.Truth.TRUE;
        }

        /**
         * The visibility this rule declares in one draw, or {@code null} when the rule does not speak.
         *
         * <p>A rule speaks only while its {@code when} condition holds: when the condition is
         * {@link PartCondition.Truth#TRUE} the rule declares the authored {@code visible} value. When the condition is
         * {@code FALSE} - or {@code UNKNOWN} because this draw cannot answer it - the rule is silent and the bone
         * keeps its ordinary visibility, exactly as if the rule had not been written; a false condition never flips or
         * hides geometry.</p>
         *
         * @param state the draw context, may be {@code null}
         * @return the declared visibility, or {@code null} when the condition does not hold or is unknown for this draw
         */
        public Boolean declaredVisible(RenderState state) {
            return when.evaluate(state) == PartCondition.Truth.TRUE ? visible : null;
        }

        /** @return every attachment id this rule names, for the one-shot typo explanation. */
        public Set<String> declaredAttachmentIds() {
            return when.declaredAttachmentIds();
        }

        /** @return every tag group this rule names, for the one-shot typo explanation. */
        public Set<String> declaredGroups() {
            return when.declaredGroups();
        }

        /** @return every slot this rule names. */
        public Set<String> declaredSlots() {
            return when.declaredSlots();
        }

        /** @return every category this rule names. */
        public Set<String> declaredCategories() {
            return when.declaredCategories();
        }

        /** @return every slot-path prefix this rule names. */
        public Set<String> declaredPathPrefixes() {
            return when.declaredPathPrefixes();
        }
    }
}
