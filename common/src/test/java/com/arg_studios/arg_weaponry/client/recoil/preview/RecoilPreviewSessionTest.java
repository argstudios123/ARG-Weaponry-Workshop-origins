package com.arg_studios.arg_weaponry.client.recoil.preview;

import com.arg_studios.arg_weaponry.client.recoil.RecoilProfile;
import com.arg_studios.arg_weaponry.client.recoil.SustainedRecoilController;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The previewer's simulation, verified without a client.
 *
 * <p>The values are the documented example block from the user-facing schema. The assertions pin that the preview uses
 * the existing controller and strength boundary: one increment per shot, authored caps, recovery, one global/ADS scale
 * and the selected weapon's original block after Reset. No second recoil calculation is exercised here.</p>
 */
class RecoilPreviewSessionTest {

    private static final double TICK = 0.05;
    private static final double EPSILON = 1.0E-6;

    private static RecoilProfile.Sustained baseline() {
        return RecoilProfile.Sustained.of(new WeaponDefinition.SustainedRecoil(
                0.08, 0.02, 0.0, 0.03, 0.15, 0.6));
    }

    @Test
    void everyPropertyIsWrittenIndependentlyAndClampedByTheExistingRecord() {
        RecoilPreviewSession session = new RecoilPreviewSession(baseline());

        session.set(RecoilPreviewProperty.GLOBAL_STRENGTH, 4.0);
        session.set(RecoilPreviewProperty.POSITION_Z_CAP, -1.0);
        session.set(RecoilPreviewProperty.POSITION_Z_INCREMENT, 3.0);
        session.set(RecoilPreviewProperty.PITCH_INCREMENT, -3.0);
        session.set(RecoilPreviewProperty.POSITION_Y_INCREMENT, 100.0);
        session.set(RecoilPreviewProperty.AIMING_MODIFIER, -2.0);

        RecoilProfile.Sustained config = session.config();
        assertEquals(1.0, config.sustainedRecoilGlobalStrength(), 0.0);
        assertEquals(0.0, config.positionZCap(), 0.0);
        assertEquals(1.0, config.positionZIncrement(), 0.0);
        assertEquals(-1.0, config.pitchIncrement(), 0.0);
        assertEquals(16.0, config.positionYIncrement(), 0.0);
        assertEquals(0.0, config.aimingModifier(), 0.0);
    }

    @Test
    void resetRestoresTheSelectedWeaponsOriginalBlockAndClearsThePose() {
        RecoilPreviewSession session = new RecoilPreviewSession(baseline());
        session.set(RecoilPreviewProperty.POSITION_Z_INCREMENT, 0.5);
        session.fireSingleShot();
        session.advance(TICK);

        session.resetConfig();

        assertEquals(baseline(), session.config());
        assertEquals(0, session.shotsFired());
        assertEquals(0.0, session.rawBackwardBlocks(), 0.0);
        assertFalse(session.isControllerActive());
    }

    @Test
    void oneShotAddsExactlyOneIncrementAndIsScaledOnceByTheGlobalStrength() {
        RecoilPreviewSession session = new RecoilPreviewSession(baseline());

        session.fireSingleShot();
        session.advance(TICK);

        assertEquals(0.02, session.rawBackwardBlocks(), EPSILON);
        assertEquals(0.03, session.rawVerticalModelUnits(), EPSILON);
        assertEquals(0.0, session.rawPitchDegrees(), EPSILON);
        SustainedRecoilController.Offsets scaled = session.sample(1.0F);
        assertEquals(0.012, scaled.backwardBlocks(), EPSILON);
        assertEquals(0.018, scaled.verticalModelUnits(), EPSILON);
    }

    @Test
    void aSustainedBurstReachesEveryAuthoredCapAndNeverExceedsIt() {
        RecoilPreviewSession session = new RecoilPreviewSession(baseline());
        session.setShotIntervalSeconds(0.1);
        session.startFiring();

        for (int tick = 0; tick < 60; tick++) {
            session.advance(TICK);
        }

        assertEquals(session.config().positionZCap(), session.rawBackwardBlocks(), EPSILON);
        assertEquals(session.config().positionYCap(), session.rawVerticalModelUnits(), EPSILON);
        assertTrue(session.backwardAtCap());
        assertTrue(session.verticalAtCap());
        assertTrue(session.shotsFired() > 4);
    }

    @Test
    void theAdsModifierIsAppliedThroughTheExistingStrengthBoundary() {
        RecoilPreviewSession session = new RecoilPreviewSession(baseline());
        session.setAdsMode(true);
        for (int tick = 0; tick < 20; tick++) {
            session.advance(TICK);
        }
        assertEquals(1.0, session.easedAimProgress(1.0F), EPSILON);

        session.fireSingleShot();
        session.advance(TICK);

        SustainedRecoilController.Offsets scaled = session.sample(1.0F);
        // 0.02 blocks * 0.6 global * 0.15 ADS modifier
        assertEquals(0.0018, scaled.backwardBlocks(), EPSILON);
        assertEquals(0.09, session.effectiveStrength(1.0F), EPSILON);
    }

    @Test
    void theAdsTransitionEasesInsteadOfSnapping() {
        RecoilPreviewSession session = new RecoilPreviewSession(baseline());
        session.setAdsMode(true);

        session.advance(0.045);
        double partial = session.easedAimProgress(1.0F);
        assertTrue(partial > 0.0 && partial < 1.0, "the transition is part-way through");

        session.setAdsMode(false);
        session.advance(0.045);
        assertTrue(session.easedAimProgress(1.0F) < partial, "releasing ADS moves the progress back down");
    }

    @Test
    void changingTheGlobalStrengthUpdatesTheScaledPreviewImmediately() {
        RecoilPreviewSession session = new RecoilPreviewSession(baseline());
        session.fireSingleShot();
        session.advance(TICK);
        float before = session.sample(1.0F).backwardBlocks();

        session.set(RecoilPreviewProperty.GLOBAL_STRENGTH, 0.2);
        float after = session.sample(1.0F).backwardBlocks();

        assertEquals(0.02F * 0.6F, before, EPSILON);
        assertEquals(0.02F * 0.2F, after, EPSILON);
        assertTrue(after < before);
    }

    @Test
    void changingTheIncrementAffectsLaterShotsWithoutRewritingTheAccumulatedValue() {
        RecoilPreviewSession session = new RecoilPreviewSession(baseline());
        session.fireSingleShot();
        double afterFirst = session.rawBackwardBlocks();

        session.set(RecoilPreviewProperty.POSITION_Z_INCREMENT, 0.01);
        assertEquals(afterFirst, session.rawBackwardBlocks(), 0.0);

        session.fireSingleShot();
        assertEquals(afterFirst + 0.01, session.rawBackwardBlocks(), EPSILON);
    }

    @Test
    void twoSessionsAreCompletelyIndependent() {
        RecoilPreviewSession first = new RecoilPreviewSession(baseline());
        RecoilPreviewSession second = new RecoilPreviewSession(baseline());

        first.fireSingleShot();
        first.advance(TICK);

        assertEquals(0.02, first.rawBackwardBlocks(), EPSILON);
        assertEquals(0.0, second.rawBackwardBlocks(), 0.0);
        assertEquals(0, second.shotsFired());
    }

    @Test
    void recoveryReachesExactlyZeroAfterTheAuthoredHoldAndDecay() {
        RecoilPreviewSession session = new RecoilPreviewSession(baseline());
        session.fireSingleShot();
        session.advance(TICK);
        assertTrue(session.rawBackwardBlocks() > 0.0);

        for (int tick = 0; tick < 20; tick++) {
            session.advance(TICK);
        }

        assertEquals(0.0, session.rawBackwardBlocks(), 0.0);
        assertEquals(0.0, session.rawVerticalModelUnits(), 0.0);
        assertFalse(session.isControllerActive());
    }
}

