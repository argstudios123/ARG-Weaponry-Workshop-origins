package com.arg_studios.arg_weaponry.weapon.effects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The age-to-frame mapping of an animated particle. */
class ParticleAnimationTest {

    @Test
    void sixteenFramesAreEachShownExactlyOnce() {
        boolean[] seen = new boolean[16];
        for (int age = 0; age < 16; age++) {
            int frame = ParticleAnimation.frame(age, 16, 16);
            assertTrue(frame >= 0 && frame < 16, "frame out of range at age " + age + ": " + frame);
            seen[frame] = true;
        }
        for (int frame = 0; frame < 16; frame++) {
            assertTrue(seen[frame], "frame " + frame + " was never displayed");
        }
    }

    @Test
    void theLastFrameIsAlwaysReached() {
        for (int lifetime : new int[] {8, 12, 16, 20, 32}) {
            assertEquals(15, ParticleAnimation.frame(lifetime - 1, lifetime, 16),
                    "lifetime " + lifetime + " must end on the last frame");
        }
    }

    @Test
    void theSequenceNeverGoesBackwardsAndNeverWraps() {
        int previous = -1;
        for (int age = 0; age < 16; age++) {
            int frame = ParticleAnimation.frame(age, 16, 16);
            assertTrue(frame >= previous, "frame went backwards at age " + age);
            previous = frame;
        }
    }

    @Test
    void aSingleFrameSequenceAlwaysUsesFrameZero() {
        assertEquals(0, ParticleAnimation.frame(0, 16, 1));
        assertEquals(0, ParticleAnimation.frame(15, 16, 1));
    }

    @Test
    void theAgeIsClampedToTheSequence() {
        ParticleAnimation.Step step = ParticleAnimation.step(999, 16);
        assertEquals(15, step.index());
        assertEquals(15, step.max());
        assertEquals(15, ParticleAnimation.frame(999, 16, 16));
    }

    @Test
    void aOneTickLifetimeDoesNotDivideByZero() {
        ParticleAnimation.Step step = ParticleAnimation.step(0, 1);
        assertEquals(0, step.index());
        assertEquals(1, step.max());
        assertEquals(0, ParticleAnimation.frame(0, 1, 16));
    }
}
