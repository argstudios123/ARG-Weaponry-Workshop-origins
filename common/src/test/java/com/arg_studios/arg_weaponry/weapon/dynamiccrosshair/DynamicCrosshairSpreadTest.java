package com.arg_studios.arg_weaponry.weapon.dynamiccrosshair;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Behaviour of the animated crosshair expansion: idle, movement, sprint, airborne, firing and the smoothing between them.
 *
 * <p>All values are the production constants from {@link DynamicCrosshairDefaults}, so tuning a constant updates the
 * expectations instead of leaving the test asserting numbers nobody uses.</p>
 *
 * <p>The smoothing tests assert the properties the animation has to keep rather than exact frame values: every frame moves
 * towards its target without passing it, opening is quicker than closing, no frame jumps, and the same motion comes out of any
 * frame rate.</p>
 */
class DynamicCrosshairSpreadTest {

    /** A typical 60 frames per second frame time. */
    private static final double FRAME = 1.0D / 60.0D;

    /** Two ticks between two rounds of a fast automatic weapon. */
    private static final double AUTO_FIRE_INTERVAL = 2.0D / 20.0D;

    /** The walking speed a player reaches on flat ground, used as the movement reference. */
    private static final double WALK = DynamicCrosshairDefaults.WALK_SPEED;

    /** A sprinting player's horizontal speed, in blocks per tick. */
    private static final double SPRINT = 0.2806D;

    @Test
    void standingStillProducesTheTightestCrosshair() {
        DynamicCrosshairSpread spread = new DynamicCrosshairSpread();

        for (int frame = 0; frame < 120; frame++) {
            spread.update(FRAME, false, false, 0.0D, 1.0D);
        }

        assertEquals(0.0D, spread.expansion(), 1.0E-9D);
        assertEquals(DynamicCrosshairDefaults.IDLE_GAP, DynamicCrosshairLayout.gap(spread.expansion()), 1.0E-6D);
    }

    @Test
    void walkingExpandsTheArmsToTheMovementAmount() {
        DynamicCrosshairSpread spread = spreadFor(2.0D, false, false, WALK);

        assertEquals(DynamicCrosshairDefaults.MOVEMENT_EXPANSION, spread.expansion(), 0.05D);
        assertTrue(spread.movementExpansion() > 3.5D);
        assertTrue(DynamicCrosshairLayout.gap(spread.expansion()) > DynamicCrosshairLayout.gap(0.0D),
                "walking must open the crosshair");
    }

    @Test
    void sprintingExpandsFurtherThanWalking() {
        DynamicCrosshairSpread walking = spreadFor(2.0D, false, false, WALK);
        DynamicCrosshairSpread sprinting = spreadFor(2.0D, true, false, SPRINT);

        assertTrue(sprinting.expansion() > walking.expansion() + 2.0D,
                "sprinting must open the crosshair noticeably further than walking");
        assertTrue(sprinting.sprintExpansion() > DynamicCrosshairDefaults.SPRINT_EXPANSION - 0.05D);
    }

    @Test
    void beingAirborneExpandsTheArms() {
        DynamicCrosshairSpread airborne = spreadFor(2.0D, false, true, 0.0D);

        assertEquals(DynamicCrosshairDefaults.AIRBORNE_EXPANSION, airborne.airborneExpansion(), 0.05D);
        assertEquals(0.0D, airborne.movementExpansion(), 1.0E-6D);
        assertTrue(airborne.expansion() > 2.5D);
    }

    @Test
    void aSingleShotRisesSmoothlyToItsPeakAndFades() {
        DynamicCrosshairSpread spread = new DynamicCrosshairSpread();
        spread.onShot();
        spread.update(FRAME, false, false, 0.0D, 1.0D);

        double first = spread.firingExpansion();
        assertTrue(first > 0.0D, "the kick must start on the frame the shot lands on");
        assertTrue(first < DynamicCrosshairDefaults.FIRING_IMPULSE,
                "the kick must be interpolated, not applied as one whole step");

        double previous = first;
        double riseStep = first;
        double peak = first;
        for (int frame = 0; frame < 12; frame++) {
            spread.update(FRAME, false, false, 0.0D, 1.0D);
            double value = spread.firingExpansion();
            if (value > previous) {
                double step = value - previous;
                assertTrue(step <= riseStep + 1.0E-9D,
                        "each frame of the rise must cover less ground than the previous one");
                riseStep = step;
            }
            peak = Math.max(peak, value);
            previous = value;
        }

        assertTrue(peak > DynamicCrosshairDefaults.FIRING_IMPULSE * 0.75D,
                "the smoothed kick must still reach most of its impulse, but only reached " + peak);
        assertTrue(peak <= DynamicCrosshairDefaults.MAX_FIRING_EXPANSION + 1.0E-9D, "the impulse is capped");

        for (int frame = 0; frame < 120; frame++) {
            spread.update(FRAME, false, false, 0.0D, 1.0D);
            assertTrue(spread.firingExpansion() <= previous + 1.0E-9D, "after the peak the kick must only fade");
            assertTrue(spread.firingExpansion() >= 0.0D, "the kick must never invert");
            previous = spread.firingExpansion();
        }
        assertTrue(previous < 0.01D, "two seconds after a single round the kick must be gone, but was " + previous);
    }

    @Test
    void automaticFireBlendsIntoOneMotion() {
        DynamicCrosshairSpread spread = new DynamicCrosshairSpread();
        int framesPerRound = (int) Math.round(AUTO_FIRE_INTERVAL / FRAME);
        double previous = 0.0D;
        double peak = 0.0D;
        double largestStep = 0.0D;

        for (int frame = 0; frame < 120; frame++) {
            if (frame % framesPerRound == 0) {
                spread.onShot();
            }
            spread.update(FRAME, false, false, 0.0D, 1.0D);
            double value = spread.firingExpansion();
            peak = Math.max(peak, value);
            if (frame > 6) {
                // The first round is the sharp attack; from then on a burst must not step any further than a settle does.
                largestStep = Math.max(largestStep, Math.abs(value - previous));
            }
            previous = value;
        }

        assertTrue(peak > 3.0D, "a sustained burst must keep the crosshair open");
        assertTrue(peak <= DynamicCrosshairDefaults.MAX_FIRING_EXPANSION + 1.0E-9D,
                "the firing expansion is capped, but reached " + peak);
        assertTrue(previous > DynamicCrosshairDefaults.FIRING_IMPULSE * 0.9D,
                "a burst in progress must hold the crosshair open");
        assertTrue(largestStep < DynamicCrosshairDefaults.FIRING_IMPULSE / 4.0D,
                "rapid automatic fire must blend, but one frame moved " + largestStep + " pixels");
    }

    @Test
    void aBurstRecoversSoftlyAfterItsLastRound() {
        DynamicCrosshairSpread spread = new DynamicCrosshairSpread();
        int framesPerRound = (int) Math.round(AUTO_FIRE_INTERVAL / FRAME);
        for (int frame = 0; frame < 60; frame++) {
            if (frame % framesPerRound == 0) {
                spread.onShot();
            }
            spread.update(FRAME, false, false, 0.0D, 1.0D);
        }
        double open = spread.firingExpansion();
        double previous = open;
        double largestStep = 0.0D;

        for (int frame = 0; frame < 180; frame++) {
            spread.update(FRAME, false, false, 0.0D, 1.0D);
            double value = spread.firingExpansion();
            assertTrue(value <= open + 1.0E-9D, "the crosshair must not open again once the burst stopped");
            largestStep = Math.max(largestStep, previous - value);
            previous = value;
        }

        assertTrue(open > DynamicCrosshairDefaults.FIRING_IMPULSE, "the burst must have opened the crosshair");
        assertTrue(largestStep < open / 4.0D, "the tail must fade gradually, but one frame dropped " + largestStep);
        assertTrue(previous < 0.01D, "the burst must fully recover, but was " + previous);
    }

    @Test
    void openingRespondsFasterThanClosing() {
        DynamicCrosshairSpread opening = new DynamicCrosshairSpread();
        opening.update(FRAME, false, false, WALK, 1.0D);
        double opened = opening.expansion();

        DynamicCrosshairSpread closing = spreadFor(2.0D, false, false, WALK);
        double settled = closing.expansion();
        closing.update(FRAME, false, false, 0.0D, 1.0D);
        double closed = settled - closing.expansion();

        assertEquals(DynamicCrosshairDefaults.MOVEMENT_EXPANSION, settled, 0.05D,
                "the walking target must be settled before the closing step is measured");
        assertTrue(opened > 0.0D && closed > 0.0D, "one frame must move the arms in both directions");
        assertTrue(opened > closed * 1.8D,
                "expansion must be the snappier of the two, but it was only " + (opened / closed) + " times the recovery");
    }

    @Test
    void theExpansionIsInterpolatedRatherThanRepositioned() {
        DynamicCrosshairSpread spread = new DynamicCrosshairSpread();

        spread.update(FRAME, false, false, WALK, 1.0D);
        double first = spread.expansion();
        assertTrue(first > 0.0D, "the first frame must already move towards the target");
        assertTrue(first < DynamicCrosshairDefaults.MOVEMENT_EXPANSION / 2.0D,
                "but it must not jump to the target in a single frame");

        double previous = first;
        double previousStep = first;
        for (int frame = 0; frame < 60; frame++) {
            spread.update(FRAME, false, false, WALK, 1.0D);
            assertTrue(spread.expansion() >= previous, "the expansion must grow towards the target");
            double step = spread.expansion() - previous;
            assertTrue(step <= previousStep + 1.0E-9D, "each frame must cover less ground than the previous one");
            previous = spread.expansion();
            previousStep = step;
        }
        assertEquals(DynamicCrosshairDefaults.MOVEMENT_EXPANSION, spread.expansion(), 0.01D);
    }

    @Test
    void aStalledFrameNeverJumpsTheCrosshair() {
        DynamicCrosshairSpread spread = new DynamicCrosshairSpread();

        spread.update(5.0D, false, false, WALK, 1.0D);

        assertTrue(spread.expansion() < DynamicCrosshairDefaults.MOVEMENT_EXPANSION,
                "a long frame must be clamped instead of snapping to the target");
    }

    @Test
    void walkingSprintingAndJumpingBlendWithoutJumps() {
        double walkTarget = expectedMovementTarget(WALK);
        double sprintTarget = expectedMovementTarget(SPRINT) + DynamicCrosshairDefaults.SPRINT_EXPANSION;
        double airborneTarget = sprintTarget + DynamicCrosshairDefaults.AIRBORNE_EXPANSION;

        DynamicCrosshairSpread spread = new DynamicCrosshairSpread();
        double largestStep = runPhase(spread, 1.0D, false, false, WALK);
        assertEquals(walkTarget, spread.expansion(), 0.05D, "walking settles on the movement target");

        largestStep = Math.max(largestStep, runPhase(spread, 1.0D, true, false, SPRINT));
        assertEquals(sprintTarget, spread.expansion(), 0.1D, "sprinting settles on movement plus sprint");

        largestStep = Math.max(largestStep, runPhase(spread, 1.0D, true, true, SPRINT));
        assertEquals(airborneTarget, spread.expansion(), 0.1D, "jumping settles on top of the sprint target");

        largestStep = Math.max(largestStep, runPhase(spread, 2.0D, false, false, 0.0D));
        assertTrue(spread.expansion() < 0.01D,
                "standing still must close the crosshair, but it was still at " + spread.expansion());

        assertTrue(largestStep < 1.0D, "a state change must be blended, but one frame moved " + largestStep + " pixels");
    }

    @Test
    void theAnimationIsFrameRateIndependent() {
        double reference = walkedFor(60, 0.5D);
        assertEquals(reference, walkedFor(20, 0.5D), 1.0E-9D);
        assertEquals(reference, walkedFor(144, 0.5D), 1.0E-9D);
        assertEquals(walkedFor(60, 2.0D), walkedFor(30, 2.0D), 1.0E-9D);

        double peak = shotPeakAt(60);
        assertEquals(peak, shotPeakAt(20), 0.05D, "a single kick must peak at the same height whatever the frame rate");
        assertEquals(peak, shotPeakAt(144), 0.05D);
        assertEquals(recoveredAfter(60, 1.0D), recoveredAfter(144, 1.0D), 1.0E-4D,
                "a kick must have faded by the same amount after the same time");
    }

    @Test
    void noChannelOvershootsItsTarget() {
        DynamicCrosshairSpread spread = spreadFor(3.0D, false, false, WALK);

        for (int frame = 0; frame < 60; frame++) {
            spread.update(FRAME, false, false, WALK, 1.0D);
            assertTrue(spread.expansion() <= DynamicCrosshairDefaults.MOVEMENT_EXPANSION + 1.0E-9D,
                    "the arms must never pass the walking target");
        }

        double previous = spread.expansion();
        for (int frame = 0; frame < 300; frame++) {
            spread.update(FRAME, false, false, 0.0D, 1.0D);
            assertTrue(spread.expansion() <= previous + 1.0E-9D, "the arms must close monotonically");
            assertTrue(spread.expansion() >= 0.0D, "the arms must never close past the idle gap");
            previous = spread.expansion();
        }
    }

    @Test
    void aNonFiniteFrameTimeFreezesTheAnimation() {
        DynamicCrosshairSpread spread = spreadFor(1.0D, false, false, WALK);
        double before = spread.expansion();

        spread.update(Double.NaN, false, false, 0.0D, 1.0D);
        spread.update(Double.POSITIVE_INFINITY, false, true, WALK, 1.0D);

        assertEquals(before, spread.expansion(), 1.0E-12D);
    }

    @Test
    void theWeaponSpreadScalesTheMovementAndFiringExpansion() {
        DynamicCrosshairSpread tight = spreadFor(2.0D, false, false, WALK, 0.5D);
        DynamicCrosshairSpread loose = spreadFor(2.0D, false, false, WALK, 2.0D);

        assertTrue(loose.expansion() > tight.expansion() * 3.0D,
                "a weapon authored as less accurate must open more");

        double tightPeak = singleShotPeak(0.5D);
        double loosePeak = singleShotPeak(1.0D);
        assertTrue(tightPeak > 0.0D && loosePeak > tightPeak);
        assertEquals(loosePeak / 2.0D, tightPeak, 0.05D, "the kick must scale with the weapon's spread");
    }

    @Test
    void resettingReturnsEveryChannelToRest() {
        DynamicCrosshairSpread spread = spreadFor(1.0D, true, true, SPRINT);
        spread.onShot();
        spread.update(FRAME, false, false, 0.0D, 1.0D);

        spread.reset();

        assertEquals(0.0D, spread.expansion(), 1.0E-9D);
        assertEquals(0.0D, spread.firingTargetExpansion(), 1.0E-9D);
        assertEquals(0, spread.pendingShots());

        spread.update(FRAME, false, false, 0.0D, 1.0D);
        assertEquals(0.0D, spread.expansion(), 1.0E-9D,
                "a reset crosshair must restart from rest, not from a leftover target");
    }

    @Test
    void inertiaChangesTheResponseButNeverTheDistance() {
        double early0 = expansionAfterWalking(0.1D, 0.0D);
        double early2 = expansionAfterWalking(0.1D, DynamicCrosshairDefaults.DYNAMIC_INERTIA);
        double early5 = expansionAfterWalking(0.1D, DynamicCrosshairConfig.MAX_INERTIA);

        assertTrue(early0 > early2 && early2 > early5,
                "a heavier crosshair must open more slowly: " + early0 + ", " + early2 + ", " + early5);

        double settled0 = expansionAfterWalking(2.0D, 0.0D);
        double settled5 = expansionAfterWalking(2.0D, DynamicCrosshairConfig.MAX_INERTIA);
        assertEquals(DynamicCrosshairDefaults.MOVEMENT_EXPANSION, settled0, 0.01D);
        assertEquals(settled0, settled5, 0.01D, "inertia must never change how far the arms open");
    }

    @Test
    void aHeavierCrosshairClosesMoreSlowly() {
        double step0 = closingStep(0.0D);
        double step2 = closingStep(DynamicCrosshairDefaults.DYNAMIC_INERTIA);
        double step5 = closingStep(DynamicCrosshairConfig.MAX_INERTIA);

        assertTrue(step0 > step2 && step2 > step5,
                "a heavier crosshair must settle more slowly: " + step0 + ", " + step2 + ", " + step5);
    }

    @Test
    void theFiringKickKeepsItsAttackWhileItsTailScales() {
        double peakLight = shotPeakWith(0.0D);
        double peakHeavy = shotPeakWith(DynamicCrosshairConfig.MAX_INERTIA);

        assertTrue(peakLight > DynamicCrosshairDefaults.FIRING_IMPULSE * 0.6D, "the kick must still read as a kick");
        assertTrue(peakHeavy > peakLight, "a heavier crosshair keeps more of the kick while it fades");
        assertTrue(peakHeavy <= DynamicCrosshairDefaults.MAX_FIRING_EXPANSION + 1.0E-9D, "the impulse is capped");

        double tailLight = shotTailWith(0.0D);
        double tailHeavy = shotTailWith(DynamicCrosshairConfig.MAX_INERTIA);
        assertTrue(tailLight < 0.05D, "a light crosshair must have settled after 1.2 s");
        assertTrue(tailHeavy > tailLight, "a heavy crosshair must still be fading after 1.2 s");
    }

    @Test
    void automaticFireStaysCappedAndBlendedAtEveryInertia() {
        for (int inertia = 0; inertia <= (int) DynamicCrosshairConfig.MAX_INERTIA; inertia++) {
            DynamicCrosshairConfig config = inertiaConfig(inertia);
            DynamicCrosshairSpread spread = new DynamicCrosshairSpread();
            int framesPerRound = (int) Math.round(AUTO_FIRE_INTERVAL / FRAME);
            double previous = 0.0D;
            double peak = 0.0D;
            double largestStep = 0.0D;

            for (int frame = 0; frame < 120; frame++) {
                if (frame % framesPerRound == 0) {
                    spread.onShot();
                }
                spread.update(FRAME, false, false, 0.0D, 1.0D, config);
                double value = spread.firingExpansion();
                peak = Math.max(peak, value);
                if (frame > 10) {
                    largestStep = Math.max(largestStep, Math.abs(value - previous));
                }
                previous = value;
            }

            assertTrue(peak <= DynamicCrosshairDefaults.MAX_FIRING_EXPANSION + 1.0E-9D,
                    "inertia " + inertia + " broke the cap at " + peak);
            assertTrue(peak > DynamicCrosshairDefaults.FIRING_IMPULSE,
                    "inertia " + inertia + " must still accumulate a burst");
            assertTrue(largestStep < 2.0D,
                    "inertia " + inertia + " stepped " + largestStep + " pixels in one frame");
        }
    }

    @Test
    void theAuthoredExpansionsDriveTheArms() {
        DynamicCrosshairConfig wide = withExpansions(9.0F, DynamicCrosshairDefaults.SPRINT_EXPANSION,
                DynamicCrosshairDefaults.AIRBORNE_EXPANSION, DynamicCrosshairDefaults.FIRING_IMPULSE);
        DynamicCrosshairSpread spread = new DynamicCrosshairSpread();
        run(spread, 2.0D, false, false, WALK, wide);
        assertEquals(9.0D, spread.expansion(), 0.05D, "the authored movement expansion is what the arms reach");

        DynamicCrosshairConfig closed = withExpansions(0.0F, 0.0F, 0.0F, 0.0F);
        DynamicCrosshairSpread still = new DynamicCrosshairSpread();
        run(still, 1.0D, true, true, SPRINT, closed);
        assertEquals(0.0D, still.expansion(), 1.0E-9D, "an authored zero keeps the arms at the idle gap");
    }

    /** @return the expansion after walking for a while at a given inertia */
    private static double expansionAfterWalking(double seconds, double inertia) {
        DynamicCrosshairSpread spread = new DynamicCrosshairSpread();
        run(spread, seconds, false, false, WALK, inertiaConfig(inertia));
        return spread.expansion();
    }

    /** @return how far the arms move on the first frame of closing, at a given inertia */
    private static double closingStep(double inertia) {
        DynamicCrosshairConfig config = inertiaConfig(inertia);
        DynamicCrosshairSpread spread = new DynamicCrosshairSpread();
        run(spread, 2.0D, false, false, WALK, config);
        double before = spread.expansion();
        spread.update(FRAME, false, false, 0.0D, 1.0D, config);
        return before - spread.expansion();
    }

    /** @return the highest point one kick reaches at a given inertia */
    private static double shotPeakWith(double inertia) {
        DynamicCrosshairConfig config = inertiaConfig(inertia);
        DynamicCrosshairSpread spread = new DynamicCrosshairSpread();
        spread.onShot();
        double peak = 0.0D;
        for (int frame = 0; frame < 72; frame++) {
            spread.update(FRAME, false, false, 0.0D, 1.0D, config);
            peak = Math.max(peak, spread.firingExpansion());
        }
        return peak;
    }

    /** @return the kick still left 1.2 s after one round, at a given inertia */
    private static double shotTailWith(double inertia) {
        DynamicCrosshairConfig config = inertiaConfig(inertia);
        DynamicCrosshairSpread spread = new DynamicCrosshairSpread();
        spread.onShot();
        run(spread, 1.2D, false, false, 0.0D, config);
        return spread.firingExpansion();
    }

    /** Advances a spread for a while with a weapon configuration. */
    private static void run(DynamicCrosshairSpread spread, double seconds, boolean sprinting, boolean airborne,
                            double speed, DynamicCrosshairConfig config) {
        int frames = (int) Math.round(seconds / FRAME);
        for (int frame = 0; frame < frames; frame++) {
            spread.update(FRAME, sprinting, airborne, speed, 1.0D, config);
        }
    }

    /** @return the Java default configuration with one inertia */
    private static DynamicCrosshairConfig inertiaConfig(double inertia) {
        DynamicCrosshairConfig defaults = DynamicCrosshairConfig.defaults();
        return new DynamicCrosshairConfig(defaults.enabled(), defaults.crosshairType(), defaults.dynamicTexture(),
                defaults.staticSize(), defaults.staticTexture(), (float) inertia, defaults.staticInertia(),
                defaults.cameraInertia(), defaults.defaultExpansion(), defaults.movementExpansion(),
                defaults.sprintExpansion(), defaults.airborneExpansion(), defaults.firingExpansion(),
                defaults.maxFiringExpansion());
    }

    /** @return the Java default configuration with four authored expansions */
    private static DynamicCrosshairConfig withExpansions(float movement, float sprint, float airborne, float firing) {
        DynamicCrosshairConfig defaults = DynamicCrosshairConfig.defaults();
        return new DynamicCrosshairConfig(defaults.enabled(), defaults.crosshairType(), defaults.dynamicTexture(),
                defaults.staticSize(), defaults.staticTexture(), defaults.dynamicInertia(), defaults.staticInertia(),
                defaults.cameraInertia(), defaults.defaultExpansion(), movement, sprint, airborne, firing,
                defaults.maxFiringExpansion());
    }

    /** @return the total expansion a moving player settles on, from the production constants */
    private static double expectedMovementTarget(double speed) {
        double factor = Math.min(DynamicCrosshairDefaults.MAX_SPEED_FACTOR, speed / DynamicCrosshairDefaults.WALK_SPEED);
        return DynamicCrosshairDefaults.MOVEMENT_EXPANSION * factor;
    }

    /**
     * Runs one movement state for a while.
     *
     * @return the largest single-frame movement of the total expansion during that state
     */
    private static double runPhase(DynamicCrosshairSpread spread, double seconds, boolean sprinting, boolean airborne,
                                   double speed) {
        int frames = (int) Math.round(seconds / FRAME);
        double previous = spread.expansion();
        double largest = 0.0D;
        for (int frame = 0; frame < frames; frame++) {
            spread.update(FRAME, sprinting, airborne, speed, 1.0D);
            largest = Math.max(largest, Math.abs(spread.expansion() - previous));
            previous = spread.expansion();
        }
        return largest;
    }

    /** @return the expansion after walking for a given time at a given frame rate */
    private static double walkedFor(int framesPerSecond, double seconds) {
        double frame = 1.0D / framesPerSecond;
        DynamicCrosshairSpread spread = new DynamicCrosshairSpread();
        int frames = (int) Math.round(seconds / frame);
        for (int index = 0; index < frames; index++) {
            spread.update(frame, false, false, WALK, 1.0D);
        }
        return spread.expansion();
    }

    /** @return the highest point a single kick reaches at a given frame rate */
    private static double shotPeakAt(int framesPerSecond) {
        double frame = 1.0D / framesPerSecond;
        DynamicCrosshairSpread spread = new DynamicCrosshairSpread();
        spread.onShot();
        double peak = 0.0D;
        for (int index = 0; index < framesPerSecond / 2; index++) {
            spread.update(frame, false, false, 0.0D, 1.0D);
            peak = Math.max(peak, spread.firingExpansion());
        }
        return peak;
    }

    /** @return the kick left after recovering for a given time at a given frame rate */
    private static double recoveredAfter(int framesPerSecond, double seconds) {
        double frame = 1.0D / framesPerSecond;
        DynamicCrosshairSpread spread = new DynamicCrosshairSpread();
        spread.onShot();
        int frames = (int) Math.round(seconds / frame);
        for (int index = 0; index < frames; index++) {
            spread.update(frame, false, false, 0.0D, 1.0D);
        }
        return spread.firingExpansion();
    }

    /** @return the highest point a single kick reaches with a weapon spread scale */
    private static double singleShotPeak(double spreadScale) {
        DynamicCrosshairSpread spread = new DynamicCrosshairSpread();
        spread.onShot();
        double peak = 0.0D;
        for (int frame = 0; frame < 60; frame++) {
            spread.update(FRAME, false, false, 0.0D, spreadScale);
            peak = Math.max(peak, spread.firingExpansion());
        }
        return peak;
    }

    private static DynamicCrosshairSpread spreadFor(double seconds, boolean sprinting, boolean airborne, double speed) {
        return spreadFor(seconds, sprinting, airborne, speed, 1.0D);
    }

    private static DynamicCrosshairSpread spreadFor(double seconds, boolean sprinting, boolean airborne, double speed,
                                                    double spreadScale) {
        DynamicCrosshairSpread spread = new DynamicCrosshairSpread();
        int frames = (int) Math.round(seconds / FRAME);
        for (int frame = 0; frame < frames; frame++) {
            spread.update(FRAME, sprinting, airborne, speed, spreadScale);
        }
        return spread;
    }
}
