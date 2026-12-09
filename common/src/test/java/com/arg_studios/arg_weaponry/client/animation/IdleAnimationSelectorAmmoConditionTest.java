package com.arg_studios.arg_weaponry.client.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * The compiled form of the {@code when} expression grammar.
 *
 * <p>{@code model_part_visibility} evaluates an {@code ammo_count} condition on every draw, so it compiles the authored
 * expression once instead of splitting the string per frame. The compiled form must answer <em>exactly</em> what the
 * string evaluator answers - including refusing the expressions the grammar does not cover - or a visibility rule and
 * the animation it sits next to would disagree about the same text.</p>
 *
 * <p>The comparison is exhaustive over a small count range and a list of well-formed and malformed expressions, so a
 * future change to either half fails here instead of in game.</p>
 */
class IdleAnimationSelectorAmmoConditionTest {

    private static final List<String> EXPRESSIONS = List.of(
            // The documented shape, every operator.
            "ammoCount == 0", "ammoCount != 0", "ammoCount > 0", "ammoCount >= 0",
            "ammoCount < 0", "ammoCount <= 0", "ammoCount == 5", "ammoCount >= 10", "ammoCount < 2",
            "  ammoCount   ==   3  ",
            // The "no restriction" spellings.
            "", "   ", "*",
            // Outside the grammar: a different variable, no spaces, an unknown variable, a non-number, too many tokens.
            "ammoCount", "ammoCount==0", "ammo_count == 0", "ammoCount == many", "ammoCount == 1 2",
            "health > 0", "null");

    @Test
    void theCompiledConditionAnswersExactlyWhatTheStringEvaluatorAnswers() {
        for (String expression : EXPRESSIONS) {
            IdleAnimationSelector.AmmoCondition compiled = IdleAnimationSelector.compile(expression);
            for (int count = -2; count <= 12; count++) {
                Boolean fromText = IdleAnimationSelector.matches(expression, count);
                boolean fromCompiled = compiled != null && compiled.matches(count);
                assertEquals(fromText != null && fromText, fromCompiled,
                        "'" + expression + "' at ammoCount " + count);
            }
        }
    }

    @Test
    void anAbsentEmptyOrStarConditionCompilesToAlways() {
        assertNull(IdleAnimationSelector.compile("ammoCount == many"), "an unparseable expression has no compiled form");
        for (String always : new String[] {null, "", "   ", "*"}) {
            IdleAnimationSelector.AmmoCondition condition = IdleAnimationSelector.compile(always);
            assertNotNull(condition);
            assertTrue(condition.isAlways(), "'" + always + "' restricts nothing");
            assertTrue(condition.matches(0));
            assertTrue(condition.matches(Integer.MAX_VALUE));
        }
    }

    @Test
    void aComparisonKeepsItsOperatorAndValue() {
        IdleAnimationSelector.AmmoCondition condition = IdleAnimationSelector.compile("ammoCount <= 7");

        assertNotNull(condition);
        assertEquals("<=", condition.operator());
        assertEquals(7, condition.value());
        assertTrue(condition.matches(7));
        assertTrue(condition.matches(6));
        assertEquals(false, condition.matches(8));
    }
}
