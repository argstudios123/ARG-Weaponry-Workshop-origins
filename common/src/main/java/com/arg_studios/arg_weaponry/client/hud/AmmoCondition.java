package com.arg_studios.arg_weaponry.client.hud;

import com.arg_studios.arg_weaponry.features.conditions.WhenConditions;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The ammunition condition that shows a low-ammunition notification and tints the elements.
 *
 * <h2>A grammar, not an expression language</h2>
 * <p>The document writes {@code "condition": "ammoCount < 5"}. That is the whole language: one variable ({@code ammoCount}),
 * one comparison operator ({@code >}, {@code >=}, {@code <}, {@code <=}, {@code ==}, {@code !=}) and one integer. Anything
 * else - a second term, a function call, a property, JavaScript - is rejected when the document is read, reported with the
 * pointer of the property and remembered as a condition that never matches. Nothing is ever evaluated with a script engine,
 * and nothing is parsed per frame: {@link #parse} runs once per HUD load and the result is cached in
 * {@link WeaponHudConfig}.</p>
 *
 * <h2>The legacy keyword</h2>
 * <p>{@code low_ammo} - the spelling the previous schema used - is still accepted and means "at or below the configured
 * {@code threshold}", read the way that property always was: a value up to {@code 1} is a fraction of the magazine, a larger
 * value is an absolute number of rounds, so a pack written against the older schema keeps its behaviour.</p>
 *
 * <h2>What it refers to</h2>
 * <p>The condition always reads the rounds <em>in the magazine</em> ({@link WeaponHudData#ammo()}), never the reserve, and a
 * weapon with an unlimited magazine never matches: its counter shows {@code \u221E}, so "low on ammo" cannot be true.</p>
 *
 * <h2>The random keyword</h2>
 * <p>The condition may also declare the {@code random} keyword, alone ({@code "condition": "random"}) or combined with a
 * comparison through {@code &&} ({@code "condition": "ammoCount < 5 && random"}); {@code low_ammo} works the same way
 * as a part. The notification schema has <em>no list of alternatives</em> to choose between, so the keyword keeps the
 * meaning it has in the other {@code when} places - "this is a random candidate" - and, because there is nothing to pick
 * against, it gates the notification with a fair coin flip: the condition holds while its comparison holds (the
 * configured threshold when it declares none) and a random draw says so.</p>
 *
 * <p>The draw is made once per magazine state (the rounds in the magazine and its capacity) and is kept until that
 * state changes, so the HUD never flickers between frames: a shot or a reload rolls again, a redraw of the same state
 * answers with the same result. A weapon with an unlimited magazine still never matches.</p>
 */
public sealed interface AmmoCondition {

    /**
     * @param data the weapon facts to test
     * @return whether the condition holds right now
     */
    boolean matches(WeaponHudData data);

    /** @return whether this condition can match at all; a rejected expression cannot. */
    default boolean isUsable() {
        return true;
    }

    /** One comparison operator. */
    enum Operator {

        /** {@code >} */
        GREATER(">"),

        /** {@code >=} */
        GREATER_OR_EQUAL(">="),

        /** {@code <} */
        LESS("<"),

        /** {@code <=} */
        LESS_OR_EQUAL("<="),

        /** {@code ==} */
        EQUAL("=="),

        /** {@code !=} */
        NOT_EQUAL("!=");

        private final String symbol;

        Operator(String symbol) {
            this.symbol = symbol;
        }

        /** @return the operator as the document writes it. */
        public String symbol() {
            return symbol;
        }

        /**
         * @param left  the ammunition count
         * @param right the configured threshold
         * @return whether the comparison holds
         */
        boolean test(int left, int right) {
            return switch (this) {
                case GREATER -> left > right;
                case GREATER_OR_EQUAL -> left >= right;
                case LESS -> left < right;
                case LESS_OR_EQUAL -> left <= right;
                case EQUAL -> left == right;
                case NOT_EQUAL -> left != right;
            };
        }

        /** @return every accepted symbol, for diagnostics. */
        public static String accepted() {
            StringBuilder builder = new StringBuilder();
            for (Operator operator : values()) {
                if (!builder.isEmpty()) {
                    builder.append(", ");
                }
                builder.append(operator.symbol);
            }
            return builder.toString();
        }
    }

    /**
     * {@code ammoCount <op> value}.
     *
     * @param operator the comparison
     * @param value    the integer the count is compared with
     */
    record Threshold(Operator operator, int value) implements AmmoCondition {

        @Override
        public boolean matches(WeaponHudData data) {
            return data != null && !data.unlimited() && operator.test(data.ammo(), value);
        }
    }

    /**
     * The legacy {@code low_ammo} keyword: at or below a threshold that may be a fraction of the magazine.
     *
     * @param threshold the configured threshold, exactly as earlier builds read it
     */
    record CapacityThreshold(double threshold) implements AmmoCondition {

        /** The fraction the legacy keyword used when the document declared none. */
        public static final double DEFAULT_FRACTION = 0.25;

        @Override
        public boolean matches(WeaponHudData data) {
            if (data == null || data.unlimited()) {
                return false;
            }
            return data.ammo() <= limit(data.capacity());
        }

        /**
         * @param capacity the magazine capacity
         * @return the absolute round count the threshold stands for; {@code 0} when it is unusable
         */
        public int limit(int capacity) {
            if (capacity <= 0 || !(threshold > 0.0) || !Double.isFinite(threshold)) {
                return 0;
            }
            return threshold <= 1.0
                    ? Math.max(1, (int) Math.floor(capacity * threshold))
                    : Math.max(1, (int) Math.floor(threshold));
        }
    }

    /**
     * A condition that can never hold, used for a malformed expression so the HUD keeps drawing.
     *
     * @param reason why the expression was rejected, for the diagnostic that was already emitted
     */
    record Never(String reason) implements AmmoCondition {

        @Override
        public boolean matches(WeaponHudData data) {
            return false;
        }

        @Override
        public boolean isUsable() {
            return false;
        }
    }

    /**
     * A comparison gated by a per-magazine-state random draw, for a condition that declares the {@code random} keyword.
     *
     * <p>The schema has no list of alternatives, so the keyword is a coin flip rather than a choice: this condition holds
     * while its comparison holds and the flip is in favour. The flip is drawn once for a magazine state (its round count
     * and capacity) and kept until that state changes, so every frame drawn of the same magazine shows the same notice -
     * no flicker - while the next shot or reload rolls again. A weapon with an unlimited magazine never matches, exactly
     * like every other condition of this interface.</p>
     */
    final class RandomCondition implements AmmoCondition {

        private final AmmoCondition comparison;

        private volatile long stateKey = Long.MIN_VALUE;
        private volatile boolean holds;

        /**
         * @param comparison the comparison the draw gates, never {@code null}
         */
        RandomCondition(AmmoCondition comparison) {
            this.comparison = comparison == null
                    ? new CapacityThreshold(CapacityThreshold.DEFAULT_FRACTION) : comparison;
        }

        /** @return the comparison the random draw gates. */
        public AmmoCondition comparison() {
            return comparison;
        }

        @Override
        public boolean matches(WeaponHudData data) {
            if (data == null || data.unlimited() || !comparison.matches(data)) {
                return false;
            }
            long key = stateKeyOf(data);
            if (key != stateKey) {
                holds = WhenConditions.nextBoolean();
                stateKey = key;
            }
            return holds;
        }

        @Override
        public boolean isUsable() {
            return comparison.isUsable();
        }

        /**
         * @param data the weapon facts of this draw
         * @return one key per magazine state: the rounds in the magazine and its capacity
         */
        private static long stateKeyOf(WeaponHudData data) {
            return ((long) data.ammo() << 32) ^ (data.capacity() & 0xFFFF_FFFFL);
        }
    }

    /** The result of reading a condition: the condition itself plus the problem that was found, if any. */
    record Parsed(AmmoCondition condition, String problem) {

        /** @return whether the document's value was usable. */
        public boolean isValid() {
            return problem == null;
        }
    }

    /** {@code ammoCount <op> integer}, with any amount of whitespace and an optionally signed integer. */
    Pattern EXPRESSION = Pattern.compile("^ammoCount\\s*(>=|<=|==|!=|>|<)\\s*(-?[0-9]+)$");

    /** The legacy keyword. */
    String LEGACY_KEYWORD = "low_ammo";

    /**
     * Reads a condition.
     *
     * @param raw       the value the document wrote, may be {@code null}
     * @param threshold the legacy {@code threshold} property, used only for {@code low_ammo}
     * @return the condition and the problem that was found, never {@code null}
     */
    static Parsed parse(String raw, double threshold) {
        if (raw == null || raw.isBlank()) {
            return new Parsed(new CapacityThreshold(threshold), null);
        }
        String value = raw.trim();
        List<String> parts = WhenConditions.parts(value);
        if (parts.isEmpty()) {
            return new Parsed(new CapacityThreshold(threshold), null);
        }
        boolean random = false;
        List<String> comparisons = new ArrayList<>(parts.size());
        for (String part : parts) {
            if (WhenConditions.isRandomToken(part)) {
                random = true;
            } else {
                comparisons.add(part);
            }
        }
        Parsed base;
        if (comparisons.isEmpty()) {
            // 'random' alone keeps the meaning a condition with no comparison has always had - the configured
            // low-ammunition threshold - and the draw gates it.
            base = new Parsed(new CapacityThreshold(threshold), null);
        } else if (comparisons.size() == 1) {
            base = parseComparison(comparisons.get(0), raw, threshold);
        } else {
            base = new Parsed(new Never(value), "The condition '" + raw + "' combines " + comparisons.size()
                    + " comparisons; only one comparison may be combined with '" + WhenConditions.RANDOM + "'");
        }
        if (!random || !base.isValid()) {
            return base;
        }
        return new Parsed(new RandomCondition(base.condition()), null);
    }

    /**
     * Reads the one comparison of a condition (or the legacy keyword).
     *
     * @param value     the trimmed comparison
     * @param raw       the authored condition, for diagnostics
     * @param threshold the legacy {@code threshold} property, used only for {@code low_ammo}
     * @return the parsed comparison, never {@code null}
     */
    private static Parsed parseComparison(String value, String raw, double threshold) {
        if (LEGACY_KEYWORD.equals(value)) {
            return new Parsed(new CapacityThreshold(threshold), null);
        }
        Matcher matcher = EXPRESSION.matcher(value);
        if (!matcher.matches()) {
            return new Parsed(new Never(value), "The condition '" + raw + "' is not supported; expected 'ammoCount' "
                    + Operator.accepted() + " <integer> (for example 'ammoCount < 5') or '" + LEGACY_KEYWORD + "'");
        }
        Operator operator = switch (matcher.group(1)) {
            case ">" -> Operator.GREATER;
            case ">=" -> Operator.GREATER_OR_EQUAL;
            case "<" -> Operator.LESS;
            case "<=" -> Operator.LESS_OR_EQUAL;
            case "==" -> Operator.EQUAL;
            default -> Operator.NOT_EQUAL;
        };
        try {
            return new Parsed(new Threshold(operator, Integer.parseInt(matcher.group(2))), null);
        } catch (NumberFormatException e) {
            return new Parsed(new Never(value), "The threshold '" + matcher.group(2) + "' of the condition '" + raw
                    + "' is not a 32-bit integer");
        }
    }
}
