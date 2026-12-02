package com.arg_studios.arg_weaponry.client.recoil;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;

/**
 * The sustained-fire layer.
 *
 * <p>The values are the shipped M100 DMR configuration. The assertions pin the coordinate conventions established from
 * Point Blank: backward travel is in blocks, vertical travel is in model units, pitch is a quaternion component, and the
 * accumulated values are a weapon pose rather than a camera offset.</p>
 */
class SustainedRecoilControllerTest {

    private static final double TICK = 0.05;
    private static final double EPSILON = 1.0E-9;

    /** The exact block shipped in {@code m100_dmr.json}, {@code spas12.json} and {@code ak74m.json}. */
    private static final RecoilProfile.Sustained CONFIG = RecoilProfile.Sustained.of(
            new WeaponDefinition.SustainedRecoil(0.32, 0.05, -0.04, 0.3));

    private static final double EXPECTED_PITCH_PER_SHOT = Math.toDegrees(2.0 * Math.asin(0.04));

    @Test
    void aWeaponWithoutTheBlockNeverMoves() {
        SustainedRecoilController controller = new SustainedRecoilController();

        controller.shot(RecoilProfile.Sustained.NONE, false);
        controller.shot(null, true);
        controller.tick(TICK);

        assertTrue(controller.sample(1.0F).isZero());
        assertFalse(controller.isActive());
        assertEquals(0.0, controller.backwardBlocks(), 0.0);
        assertEquals(0.0, controller.verticalModelUnits(), 0.0);
        assertEquals(0.0, controller.pitchDegrees(), 0.0);
    }

    @Test
    void oneShotAddsExactlyOneIncrementPerChannel() {
        SustainedRecoilController controller = new SustainedRecoilController();

        controller.shot(CONFIG, false);

        assertEquals(0.05, controller.backwardBlocks(), EPSILON);
        assertEquals(0.3, controller.verticalModelUnits(), EPSILON);
        assertEquals(EXPECTED_PITCH_PER_SHOT, controller.pitchDegrees(), 1.0E-7);
        assertTrue(controller.backwardBlocks() < CONFIG.positionZCap(), "the first shot is not the cap");
    }

    @Test
    void theAuthoredPitchIsAQuaternionComponentNotDegreesOrRadians() {
        assertEquals(4.584_885_551_9, EXPECTED_PITCH_PER_SHOT, 1.0E-9);
        assertEquals(EXPECTED_PITCH_PER_SHOT, CONFIG.pitchDegrees(), EPSILON);
        assertEquals(EXPECTED_PITCH_PER_SHOT * 4.0, CONFIG.pitchCapDegrees(), EPSILON,
                "Point Blank caps pitch and vertical travel at four increments");
    }

    @Test
    void theVerticalChannelIsInModelUnitsAndUsesTheReferenceCapRatio() {
        assertEquals(0.3, CONFIG.positionYIncrement(), 0.0, "the shipped value is preserved");
        assertEquals(1.2, CONFIG.positionYCap(), EPSILON);
        assertEquals(0.007_875, CONFIG.positionYIncrement() * 0.42 / 16.0, EPSILON,
                "0.3 model units, not 0.3 blocks, when the renderer rescales it");
    }

    @Test
    void aBurstAccumulatesToEveryCapAndNeverPastIt() {
        SustainedRecoilController controller = new SustainedRecoilController();

        for (int shot = 0; shot < 40; shot++) {
            controller.shot(CONFIG, false);
            controller.tick(TICK);
        }

        assertEquals(CONFIG.positionZCap(), controller.backwardBlocks(), EPSILON);
        assertEquals(CONFIG.positionYCap(), controller.verticalModelUnits(), EPSILON);
        assertEquals(CONFIG.pitchCapDegrees(), controller.pitchDegrees(), 1.0E-7);
        assertTrue(controller.backwardBlocks() <= 1.0, "the backward channel has a hard schema limit");
    }

    @Test
    void partialAimingDoesNotDoubleApplyStrengthInTheController() {
        SustainedRecoilController controller = new SustainedRecoilController();

        controller.shot(CONFIG, false);
        controller.shot(CONFIG, true);

        assertEquals(0.10, controller.backwardBlocks(), EPSILON,
                "the raw accumulation stays full strength; the ADS factor is applied once at the pose boundary");
        assertEquals(0.6, controller.verticalModelUnits(), EPSILON);
        assertEquals(EXPECTED_PITCH_PER_SHOT * 2.0, controller.pitchDegrees(), 1.0E-7);
    }

    @Test
    void aZeroAimingModifierDoesNotAccumulateInvisibleRecoilAtAds() {
        RecoilProfile.Sustained zeroAim = RecoilProfile.Sustained.of(
                new WeaponDefinition.SustainedRecoil(0.32, 0.05, -0.04, 0.3, 0.0));
        SustainedRecoilController controller = new SustainedRecoilController();

        controller.shot(zeroAim, false);
        double hip = controller.backwardBlocks();
        controller.shot(zeroAim, true);

        assertEquals(hip, controller.backwardBlocks(), 0.0);
        assertTrue(SustainedRecoilStrength.scale(controller.sample(1.0F), 1.0, 0.0, 0.20).isZero(),
                "the final ADS factor is zero at full aim");
    }

    @Test
    void aimingModifierDefaultsToTheLegacyHalfAndIsClamped() {
        RecoilProfile.Sustained missing = RecoilProfile.Sustained.of(
                new WeaponDefinition.SustainedRecoil(0.32, 0.05, -0.04, 0.3));
        RecoilProfile.Sustained disabled = RecoilProfile.Sustained.of(
                new WeaponDefinition.SustainedRecoil(0.32, 0.05, -0.04, 0.3, -1.0));
        RecoilProfile.Sustained full = RecoilProfile.Sustained.of(
                new WeaponDefinition.SustainedRecoil(0.32, 0.05, -0.04, 0.3, 4.0));

        assertEquals(0.5, missing.aimingModifier(), EPSILON);
        assertEquals(0.0, disabled.aimingModifier(), EPSILON);
        assertEquals(1.0, full.aimingModifier(), EPSILON);
        assertEquals(0.20, missing.sustainedRecoilGlobalStrength(), EPSILON);
    }

    @Test
    void globalStrengthDefaultsToTwentyPercentAndClampsPerWeapon() {
        RecoilProfile.Sustained missing = RecoilProfile.Sustained.of(
                new WeaponDefinition.SustainedRecoil(0.08, 0.05, 0.0, 0.03));
        RecoilProfile.Sustained weak = RecoilProfile.Sustained.of(
                new WeaponDefinition.SustainedRecoil(0.08, 0.05, 0.0, 0.03, 0.5, -1.0));
        RecoilProfile.Sustained strong = RecoilProfile.Sustained.of(
                new WeaponDefinition.SustainedRecoil(0.08, 0.05, 0.0, 0.03, 0.5, 4.0));
        RecoilProfile.Sustained custom = RecoilProfile.Sustained.of(
                new WeaponDefinition.SustainedRecoil(0.08, 0.05, 0.0, 0.03, 0.5, 0.8));

        assertEquals(0.20, missing.sustainedRecoilGlobalStrength(), EPSILON);
        assertEquals(0.0, weak.sustainedRecoilGlobalStrength(), EPSILON);
        assertEquals(1.0, strong.sustainedRecoilGlobalStrength(), EPSILON);
        assertEquals(0.8, custom.sustainedRecoilGlobalStrength(), EPSILON);
    }

    @Test
    void aFasterFireRateAccumulatesFasterBecauseItAcceptsMoreShots() {
        SustainedRecoilController fast = new SustainedRecoilController();
        SustainedRecoilController slow = new SustainedRecoilController();

        for (int tick = 0; tick < 20; tick++) {
            if (tick % 1 == 0) {
                fast.shot(CONFIG, false);
            }
            if (tick % 4 == 0) {
                slow.shot(CONFIG, false);
            }
            fast.tick(TICK);
            slow.tick(TICK);
        }

        assertTrue(fast.backwardBlocks() > slow.backwardBlocks(),
                "20 Hz accepted more shots than 5 Hz and must accumulate more, not less");
    }

    @Test
    void releaseHoldsThenRecoversSmoothlyToExactlyZero() {
        SustainedRecoilController controller = new SustainedRecoilController();
        for (int shot = 0; shot < 14; shot++) {
            controller.shot(CONFIG, false);
            controller.tick(TICK);
        }
        double peak = controller.backwardBlocks();
        assertEquals(CONFIG.positionZCap(), peak, EPSILON);
        double previous = peak;
        double largestStep = 0.0;
        boolean started = false;

        for (int tick = 0; tick < 20; tick++) {
            controller.tick(TICK);
            double current = controller.backwardBlocks();
            if (current < previous) {
                assertTrue(started || tick <= 4, "recovery starts only after the 100 ms hold");
                started = true;
                largestStep = Math.max(largestStep, previous - current);
                assertTrue(current <= previous, "recovery must never reverse");
            }
            previous = current;
        }

        assertTrue(started, "the displacement must recover after the hold");
        assertEquals(0.0, controller.backwardBlocks(), 0.0);
        assertEquals(0.0, controller.verticalModelUnits(), 0.0);
        assertEquals(0.0, controller.pitchDegrees(), 0.0);
        assertFalse(controller.isActive());
        assertTrue(largestStep < peak * 0.20,
                "one 50 ms tick must not remove more than a smooth share of the recoil; step was " + largestStep);
    }

    @Test
    void theRenderedSampleIsContinuousAcrossTickBoundaries() {
        SustainedRecoilController controller = new SustainedRecoilController();
        controller.tick(TICK);
        controller.shot(CONFIG, false);

        float start = controller.sample(0.0F).backwardBlocks();
        float end = controller.sample(1.0F).backwardBlocks();
        float middle = controller.sample(0.5F).backwardBlocks();

        assertEquals(0.0F, start, 1.0E-6F, "the previous tick is the first frame");
        assertEquals(0.05F, end, 1.0E-6F);
        assertTrue(middle > start && middle < end, "the frame between ticks is interpolated");
        assertEquals(controller.verticalModelUnits(), controller.sample(1.0F).verticalModelUnits(), 1.0E-6F);
        assertEquals(controller.pitchDegrees(), controller.sample(1.0F).pitchDegrees(), 1.0E-4F);
    }

    @Test
    void firingAgainDuringRecoveryBuildsOnTheVisibleValueWithoutASnap() {
        SustainedRecoilController controller = new SustainedRecoilController();
        controller.shot(CONFIG, false);
        controller.tick(TICK);
        controller.tick(TICK);
        controller.tick(TICK);

        double before = controller.backwardBlocks();
        controller.shot(CONFIG, false);
        assertEquals(before + 0.05, controller.backwardBlocks(), EPSILON,
                "the new shot adds to the recovering value instead of resetting it");

        assertEquals(before, controller.sample(0.0F).backwardBlocks(), 1.0E-6F,
                "the interpolation starts from the last completed tick, so a new shot cannot teleport the model");
        assertTrue(controller.sample(1.0F).backwardBlocks() > before);
    }

    @Test
    void aPositivePitchComponentRotatesTheMuzzleDown() {
        RecoilProfile.Sustained down = RecoilProfile.Sustained.of(
                new WeaponDefinition.SustainedRecoil(0.32, 0.05, 0.04, 0.3));

        assertTrue(down.pitchDegrees() < 0.0);
        assertEquals(-EXPECTED_PITCH_PER_SHOT, down.pitchDegrees(), 1.0E-7);
    }

    @Test
    void missingBackwardCapUsesPointBlanksEightIncrementProportion() {
        RecoilProfile.Sustained noCap = RecoilProfile.Sustained.of(
                new WeaponDefinition.SustainedRecoil(null, 0.05, -0.04, 0.3));

        assertEquals(0.4, noCap.positionZCap(), EPSILON);
    }

    @Test
    void anExplicitZeroBackwardCapStaysZero() {
        RecoilProfile.Sustained disabled = RecoilProfile.Sustained.of(
                new WeaponDefinition.SustainedRecoil(0.0, 0.05, -0.04, 0.3));

        assertEquals(0.0, disabled.positionZCap(), 0.0,
                "a creator who writes zero must not be turned into a hidden default");
    }

    @Test
    void resetDropsEveryChannelAndEveryRecoverySample() {
        SustainedRecoilController controller = new SustainedRecoilController();
        controller.shot(CONFIG, false);
        controller.tick(TICK);
        controller.tick(TICK);
        controller.tick(TICK);

        controller.reset();

        assertFalse(controller.isActive());
        assertTrue(controller.sample(1.0F).isZero());
        assertEquals(0.0, controller.pitchDegrees(), 0.0);
    }

    @Test
    void aProfileWithOnlySustainedRecoilIsNotNeutral() {
        RecoilProfile profile = RecoilProfile.of(null,
                new WeaponDefinition.SustainedRecoil(0.32, 0.05, -0.04, 0.3));

        assertTrue(profile.hasSustained());
        assertFalse(profile.isNeutral(), "the sustained block alone must still reach the recoil layers");
        assertFalse(profile.hasKickback());
        assertFalse(profile.hasViewRecoil());
    }
}

