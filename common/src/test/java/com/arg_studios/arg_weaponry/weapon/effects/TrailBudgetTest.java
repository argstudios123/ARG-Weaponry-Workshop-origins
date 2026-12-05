package com.arg_studios.arg_weaponry.weapon.effects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The shared per-shot trail limits. */
class TrailBudgetTest {

    @Test
    void theLengthLimitIsSharedByEverySegment() {
        TrailBudget budget = new TrailBudget(64, 10.0D);

        assertEquals(6.0D, budget.clampLength(6.0D));
        budget.consumeLength(6.0D);
        assertEquals(4.0D, budget.remainingLength());
        assertEquals(4.0D, budget.clampLength(9.0D), "the second segment cannot exceed what is left");
    }

    @Test
    void theParticleLimitIsSharedByEverySegment() {
        TrailBudget budget = new TrailBudget(10, 100.0D);

        assertEquals(6, budget.consumeParticles(6));
        assertEquals(4, budget.remainingParticles());
        assertEquals(4, budget.consumeParticles(50));
        assertEquals(0, budget.consumeParticles(1));
    }

    @Test
    void theBudgetIsExhaustedWhenEitherLimitRunsOut() {
        TrailBudget particles = new TrailBudget(2, 100.0D);
        assertEquals(2, particles.consumeParticles(2));
        assertTrue(particles.exhausted());

        TrailBudget length = new TrailBudget(64, 1.0D);
        length.consumeLength(1.0D);
        assertTrue(length.exhausted());
    }

    @Test
    void aZeroLengthSegmentYieldsNothing() {
        TrailBudget budget = new TrailBudget(64, 10.0D);

        assertEquals(0.0D, budget.clampLength(0.0D));
        assertEquals(0.0D, budget.clampLength(-2.0D));
        assertFalse(budget.exhausted());
    }
}
