package com.arg_studios.arg_weaponry.client.recoil;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The single global/ADS strength boundary for sustained recoil. */
class SustainedRecoilStrengthTest {

    private static final double EPSILON = 1.0E-9;

    @Test
    void hipFireUsesTheWeaponsOwnStrengthWithoutTheAimingModifier() {
        assertEquals(0.20, SustainedRecoilStrength.factor(0.0, 0.0, 0.20), EPSILON);
        assertEquals(0.20, SustainedRecoilStrength.factor(0.0, 0.5, 0.20), EPSILON);
        assertEquals(0.80, SustainedRecoilStrength.factor(0.0, 0.5, 0.80), EPSILON);
    }

    @Test
    void everyAimingModifierProducesTheDocumentedTable() {
        assertEquals(0.80, SustainedRecoilStrength.factor(1.0, 1.0, 0.80), EPSILON);
        assertEquals(0.40, SustainedRecoilStrength.factor(1.0, 0.5, 0.80), EPSILON);
        assertEquals(0.20, SustainedRecoilStrength.factor(1.0, 0.25, 0.80), EPSILON);
        assertEquals(0.0, SustainedRecoilStrength.factor(1.0, 0.0, 0.80), EPSILON);
    }

    @Test
    void differentWeaponsKeepDifferentStrengths() {
        assertEquals(0.20, SustainedRecoilStrength.factor(0.0, 0.5, 0.20), EPSILON);
        assertEquals(0.50, SustainedRecoilStrength.factor(0.0, 0.5, 0.50), EPSILON);
        assertEquals(1.0, SustainedRecoilStrength.factor(0.0, 0.5, 1.0), EPSILON);
    }

    @Test
    void theAdsFactorFollowsTheEasedTransitionInsteadOfSnapping() {
        double quarter = SustainedRecoilStrength.factor(0.25, 0.5, 0.20);
        double half = SustainedRecoilStrength.factor(0.5, 0.5, 0.20);
        double threeQuarters = SustainedRecoilStrength.factor(0.75, 0.5, 0.20);

        assertTrue(quarter > half && half > threeQuarters,
                "the strength must decrease continuously as the sights come up");
        assertEquals(0.175, quarter, EPSILON);
        assertEquals(0.15, half, EPSILON);
        assertEquals(0.125, threeQuarters, EPSILON);
    }

    @Test
    void allThreeChannelsUseTheSameFactorExactlyOnce() {
        SustainedRecoilController.Offsets raw =
                new SustainedRecoilController.Offsets(0.32F, 1.2F, 18.339542F);

        SustainedRecoilController.Offsets scaled = SustainedRecoilStrength.scale(raw, 1.0, 0.5, 0.20);

        assertEquals(0.032F, scaled.backwardBlocks(), 1.0E-6F);
        assertEquals(0.12F, scaled.verticalModelUnits(), 1.0E-6F);
        assertEquals(1.8339542F, scaled.pitchDegrees(), 1.0E-5F);
    }

    @Test
    void aWeaponSpecificStrengthScalesTheSameThreeChannels() {
        SustainedRecoilController.Offsets raw =
                new SustainedRecoilController.Offsets(0.08F, 0.12F, 4.0F);

        SustainedRecoilController.Offsets scaled = SustainedRecoilStrength.scale(raw, 0.0, 0.5, 0.80);

        assertEquals(0.064F, scaled.backwardBlocks(), 1.0E-6F);
        assertEquals(0.096F, scaled.verticalModelUnits(), 1.0E-6F);
        assertEquals(3.2F, scaled.pitchDegrees(), 1.0E-5F);
    }

    @Test
    void scalingOnceIsNotTheSameAsApplyingItTwice() {
        SustainedRecoilController.Offsets raw =
                new SustainedRecoilController.Offsets(0.32F, 1.2F, 18.339542F);
        double factor = SustainedRecoilStrength.factor(1.0, 0.5, 0.20);

        SustainedRecoilController.Offsets once = SustainedRecoilStrength.scale(raw, 1.0, 0.5, 0.20);
        SustainedRecoilController.Offsets twice =
                SustainedRecoilStrength.scale(once, 1.0, 0.5, 0.20);

        assertEquals(raw.backwardBlocks() * factor, once.backwardBlocks(), 1.0E-6F);
        assertTrue(twice.backwardBlocks() < once.backwardBlocks(),
                "a second application would silently reduce the result again");
    }

    @Test
    void outOfRangeAndNonFiniteInputsStaySafe() {
        assertEquals(0.0, SustainedRecoilStrength.factor(1.0, -2.0, 0.20), EPSILON);
        assertEquals(0.20, SustainedRecoilStrength.factor(1.0, 4.0, 0.20), EPSILON);
        assertEquals(0.20, SustainedRecoilStrength.factor(Double.NaN, 0.0, Double.NaN), EPSILON);
        assertEquals(1.0, SustainedRecoilStrength.factor(0.0, 0.5, 2.0), EPSILON);
        assertTrue(SustainedRecoilStrength.scale(SustainedRecoilController.Offsets.NONE, 1.0, 0.5, 0.20).isZero());
    }
}
