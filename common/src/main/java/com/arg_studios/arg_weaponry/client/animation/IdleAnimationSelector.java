package com.arg_studios.arg_weaponry.client.animation;

import com.arg_studios.arg_weaponry.features.conditions.WhenConditions;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Chooses an idle animation from the {@code idle_anims} entries a weapon definition declares.
 *
 * <p>Nothing here is hard-coded per weapon: the names, the order and the conditions all come from the
 * content pack. The selector only decides which declared entry currently applies.</p>
 *
 * <h2>Condition support (deliberately narrow)</h2>
 * <p>The schema stores {@code when} as a raw expression and the parser deliberately keeps it unevaluated
 * because the final condition vocabulary is not decided yet. This selector understands exactly one
 * shape:</p>
 * <pre>
 *     ammoCount &lt;op&gt; &lt;integer&gt;      op = == != &gt; &gt;= &lt; &lt;=
 * </pre>
 * <p>An absent or blank condition, or {@code *}, always applies. Several comparisons may be joined with
 * {@code &&} (every part must hold) - that is the spelling the parser normalizes an array {@code when} into, and the
 * one the reload grammar already reads. Anything else is reported as <em>unsupported</em> in
 * {@link Selection#unsupportedConditions()} and never matches — it is not silently treated as true, false, or as
 * another expression. That keeps the current limitation visible instead of pretending a condition language exists.</p>
 *
 * <h2>The {@code random} keyword</h2>
 * <p>The word {@code random} marks an entry as a random candidate (see
 * {@link com.arg_studios.arg_weaponry.features.conditions.WhenConditions}). It never rejects an entry: the entry is
 * eligible exactly while its other comparisons hold. An entry that does <em>not</em> declare {@code random} keeps its
 * existing priority (the first matching entry in file order wins); only when no such entry matches is one of the
 * eligible random entries picked, uniformly at random.</p>
 */
public final class IdleAnimationSelector {

    /** The only variable the condition evaluator understands. */
    public static final String AMMO_VARIABLE = "ammoCount";

    private IdleAnimationSelector() {
    }

    /**
     * The outcome of one selection pass.
     *
     * @param animation              the animation to play, or empty when no declared entry applies
     * @param unsupportedConditions  the {@code when} expressions this build cannot evaluate, in file order
     */
    public record Selection(Optional<String> animation, List<String> unsupportedConditions) {

        public Selection {
            animation = animation == null ? Optional.empty() : animation;
            unsupportedConditions = unsupportedConditions == null ? List.of() : List.copyOf(unsupportedConditions);
        }

        /** @return {@code true} when at least one declared condition could not be evaluated. */
        public boolean hasUnsupportedConditions() {
            return !unsupportedConditions.isEmpty();
        }
    }

    /**
     * @param idleAnimations the declared {@code idle_anims}, in file order; may be {@code null} or empty
     * @param ammoCount      the current ammunition count, the value of {@value #AMMO_VARIABLE}
     * @return the first entry whose condition applies, plus any conditions that could not be evaluated
     */
    public static Selection select(List<WeaponDefinition.AnimationSelection> idleAnimations, int ammoCount) {
        return select(idleAnimations, ammoCount, null);
    }

    /**
     * Selects one entry, remembering an already chosen random entry while it is still eligible.
     *
     * <p>The three-argument form is what keeps a random idle clip stable: the idle selection is re-evaluated whenever
     * the ammunition count changes (every shot), and a list whose idle clips use {@code random} must not re-roll and
     * restart the clip on each of those re-evaluations. When {@code preferredRandom} names an entry that is still a
     * matching random entry it is kept, so one idle clip plays for as long as it stays eligible; when its condition
     * stops holding a fresh pick is made. A matching entry that does not declare {@code random} always outranks the
     * random pool, so the preference can never keep a random clip over an entry that currently applies.</p>
     *
     * @param idleAnimations  the declared list, in file order; may be {@code null} or empty
     * @param ammoCount       the current ammunition count, the value of {@value #AMMO_VARIABLE}
     * @param preferredRandom the random entry currently playing, or {@code null} to pick afresh
     * @return the entry to play, plus any conditions that could not be evaluated
     */
    public static Selection select(List<WeaponDefinition.AnimationSelection> idleAnimations, int ammoCount,
                                   String preferredRandom) {
        return select(idleAnimations, ammoCount, preferredRandom,
                com.arg_studios.arg_weaponry.features.conditions.FittedAttachments.UNKNOWN);
    }

    /**
     * Selects one entry with the weapon's fitted attachments, so a {@code when} object written for specific attachments
     * applies here exactly as it does in {@code model_part_visibility} and the {@code sound} feature.
     *
     * @param idleAnimations  the declared list, in file order; may be {@code null} or empty
     * @param ammoCount       the current ammunition count, the value of {@value #AMMO_VARIABLE}
     * @param preferredRandom the random entry currently playing, or {@code null} to pick afresh
     * @param fitted          the attachments fitted right now, never {@code null} (use
     *                        {@code FittedAttachments.UNKNOWN} when they are not known)
     * @return the entry to play, plus any conditions that could not be evaluated
     */
    public static Selection select(List<WeaponDefinition.AnimationSelection> idleAnimations, int ammoCount,
                                   String preferredRandom,
                                   com.arg_studios.arg_weaponry.features.conditions.FittedAttachments fitted) {
        if (idleAnimations == null || idleAnimations.isEmpty()) {
            return new Selection(Optional.empty(), List.of());
        }

        List<String> unsupported = new ArrayList<>();
        String deterministic = null;
        List<String> randomPool = new ArrayList<>(2);
        for (WeaponDefinition.AnimationSelection selection : idleAnimations) {
            if (selection == null || selection.name() == null || selection.name().isBlank()) {
                continue;
            }
            Boolean matches = applies(selection, ammoCount, fitted);
            if (matches == null) {
                unsupported.add(selection.when() == null ? "<missing condition>" : selection.when());
                continue;
            }
            if (!matches) {
                continue;
            }
            if (WhenConditions.isRandom(selection.when())) {
                randomPool.add(selection.name());
            } else if (deterministic == null) {
                deterministic = selection.name();
            }
        }
        String selected;
        if (deterministic != null) {
            selected = deterministic;
        } else if (preferredRandom != null && randomPool.contains(preferredRandom)) {
            selected = preferredRandom;
        } else {
            selected = WhenConditions.pick(randomPool);
        }
        return new Selection(Optional.ofNullable(selected), unsupported);
    }

    /**
     * @param condition the raw {@code when} text
     * @param ammoCount the current ammunition count
     * @return {@code TRUE}/{@code FALSE} for an understood condition, or {@code null} when the expression
     *         is outside the supported grammar
     */
    /**
     * Evaluates one {@code when} expression.
     *
     * <p>Public since Milestone 10R so the inspection selector can use exactly the same condition grammar instead of
     * growing a second one. The semantics are unchanged: an absent, empty or {@code *} condition always applies, and an
     * expression outside the documented shape is reported as {@code null} (unsupported) rather than guessed.</p>
     *
     * <p>Several comparisons may be joined with {@code &&} - every part must hold - and the {@code random} keyword is a
     * marker that never rejects an entry. Both come from the array spelling of {@code when} that the parser normalizes,
     * and neither changes what a plain {@code ammoCount <op> <n>} expression answers.</p>
     *
     * @param condition the raw {@code when} text
     * @param ammoCount the current ammunition count
     * @return {@code TRUE}/{@code FALSE} for an understood condition, or {@code null} when it is unsupported
     */
    public static Boolean matches(String condition, int ammoCount) {
        return evaluate(condition, ammoCount);
    }

    /**
     * Whether one entry applies: its ammo expression (the string grammar) and its attachment condition (the
     * {@code when} object) must both hold. A condition this build cannot evaluate - an unsupported expression, or an
     * attachment condition with no fitted attachments supplied - answers {@code null} so the entry is skipped instead of
     * being guessed.
     *
     * @param selection the entry
     * @param ammoCount the current ammunition count
     * @param fitted    the attachments fitted right now, may be {@code null}
     * @return {@code TRUE}/{@code FALSE}, or {@code null} when unsupported
     */
    public static Boolean applies(WeaponDefinition.AnimationSelection selection, int ammoCount,
                                  com.arg_studios.arg_weaponry.features.conditions.FittedAttachments fitted) {
        Boolean text = evaluate(selection.when(), ammoCount);
        if (text == null) {
            return null;
        }
        Boolean attachments = selection.attachmentCondition().evaluate(fitted);
        if (attachments == null) {
            return null;
        }
        return text && attachments;
    }

    /**
     * The same test for a draw entry.
     *
     * @param entry     the entry
     * @param ammoCount the current ammunition count
     * @param fitted    the attachments fitted right now, may be {@code null}
     * @return {@code TRUE}/{@code FALSE}, or {@code null} when unsupported
     */
    public static Boolean applies(WeaponDefinition.DrawSelection entry, int ammoCount,
                                  com.arg_studios.arg_weaponry.features.conditions.FittedAttachments fitted) {
        Boolean text = evaluate(entry.when(), ammoCount);
        if (text == null) {
            return null;
        }
        Boolean attachments = entry.attachmentCondition().evaluate(fitted);
        if (attachments == null) {
            return null;
        }
        return text && attachments;
    }

    /**
     * @param condition the raw {@code when} text, may be {@code null}
     * @return {@code true} when the expression declares the {@code random} keyword as one of its parts
     */
    public static boolean declaresRandom(String condition) {
        return WhenConditions.isRandom(condition);
    }

    /**
     * Parses one {@code when} expression into the comparison it describes.
     *
     * <p>This is the <em>same</em> grammar {@link #matches(String, int)} evaluates - the tokenizer below is the one that
     * method has always used - split into "read once, compare many times". A caller that tests the same authored
     * expression every frame (the {@code model_part_visibility} feature does) compiles it once and then pays one integer
     * comparison, instead of re-splitting a string per frame. It compiles <em>one</em> comparison: a conjunction or a
     * {@code random} marker has no single compiled comparison and is answered by {@link #matches(String, int)} only, so
     * a per-frame visibility rule keeps treating those as outside its grammar instead of guessing.</p>
     *
     * @param condition the raw {@code when} text, may be {@code null}
     * @return the compiled comparison - {@link AmmoCondition#ALWAYS} for an absent, empty or {@code *} condition - or
     *         {@code null} when the expression is outside the documented grammar
     */
    public static AmmoCondition compile(String condition) {
        if (condition == null) {
            return AmmoCondition.ALWAYS;
        }
        String trimmed = condition.trim();
        if (trimmed.isEmpty() || "*".equals(trimmed)) {
            return AmmoCondition.ALWAYS;
        }
        String[] parts = trimmed.split("\\s+");
        if (parts.length != 3 || !AMMO_VARIABLE.equals(parts[0])) {
            return null;
        }
        int value;
        try {
            value = Integer.parseInt(parts[2]);
        } catch (NumberFormatException e) {
            return null;
        }
        return switch (parts[1]) {
            case "==", "!=", ">", ">=", "<", "<=" -> new AmmoCondition(parts[1], value);
            default -> null;
        };
    }

    /**
     * Evaluates one {@code when} expression: a conjunction of parts, every one of which must hold.
     *
     * <p>A {@code random} part never rejects the entry - the selectors read it as the random-pool marker - while a
     * part outside the comparison grammar makes the whole expression unsupported, exactly like before.</p>
     */
    private static Boolean evaluate(String condition, int ammoCount) {
        if (condition == null) {
            return Boolean.TRUE;
        }
        String trimmed = condition.trim();
        if (trimmed.isEmpty() || "*".equals(trimmed)) {
            return Boolean.TRUE;
        }
        for (String part : WhenConditions.parts(trimmed)) {
            if (WhenConditions.isRandomToken(part)) {
                continue;
            }
            AmmoCondition compiled = compile(part);
            if (compiled == null) {
                return null;
            }
            if (!compiled.matches(ammoCount)) {
                return Boolean.FALSE;
            }
        }
        return Boolean.TRUE;
    }

    /**
     * One compiled {@code ammoCount <op> <n>} condition.
     *
     * <p>Produced by {@link IdleAnimationSelector#compile(String)}, so every feature that reads the same condition
     * vocabulary compares the same way. {@link #ALWAYS} is the condition that carries no restriction - an absent, empty
     * or {@code *} expression - and matches every count.</p>
     *
     * @param operator the comparison operator, one of {@code == != > >= < <=}, or empty for "always"
     * @param value    the integer the ammunition count is compared with
     */
    public record AmmoCondition(String operator, int value) {

        /** The condition that matches every ammunition count: what an absent condition means. */
        public static final AmmoCondition ALWAYS = new AmmoCondition("", 0);

        /**
         * @param ammoCount the current ammunition count
         * @return whether this comparison holds for that count
         */
        public boolean matches(int ammoCount) {
            return switch (operator) {
                case "" -> true;
                case "==" -> ammoCount == value;
                case "!=" -> ammoCount != value;
                case ">" -> ammoCount > value;
                case ">=" -> ammoCount >= value;
                case "<" -> ammoCount < value;
                case "<=" -> ammoCount <= value;
                default -> false;
            };
        }

        /** @return whether this condition restricts nothing, i.e. it matches every count. */
        public boolean isAlways() {
            return operator.isEmpty();
        }
    }
}
