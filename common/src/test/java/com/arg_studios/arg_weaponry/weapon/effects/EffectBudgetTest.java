package com.arg_studios.arg_weaponry.weapon.effects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The hard particle budget. */
class EffectBudgetTest {

    @Test
    void aRequestIsCappedByTheRemainingBudget() {
        EffectBudget budget = new EffectBudget(10);

        assertEquals(10, budget.consumeUpTo(25));
        assertTrue(budget.exhausted());
        assertEquals(0, budget.consumeUpTo(1));
    }

    @Test
    void tryConsumeRejectsAnUnfittingRequestWithoutSpendingIt() {
        EffectBudget budget = new EffectBudget(10);

        assertFalse(budget.tryConsume(11));
        assertEquals(10, budget.remaining());
        assertTrue(budget.tryConsume(6));
        assertFalse(budget.tryConsume(6));
        assertTrue(budget.tryConsume(4));
        assertTrue(budget.exhausted());
    }

    @Test
    void aNonPositiveRequestIsIgnored() {
        EffectBudget budget = new EffectBudget(5);

        assertEquals(0, budget.consumeUpTo(0));
        assertTrue(budget.tryConsume(0));
        assertEquals(5, budget.remaining());
    }

    @Test
    void resetRestoresTheWholeBudget() {
        EffectBudget budget = new EffectBudget(5);
        assertTrue(budget.tryConsume(5));

        budget.reset();

        assertEquals(5, budget.remaining());
        assertEquals(0, budget.used());
    }

    @Test
    void aNegativeMaximumIsTreatedAsZero() {
        assertTrue(new EffectBudget(-10).exhausted());
    }
}
