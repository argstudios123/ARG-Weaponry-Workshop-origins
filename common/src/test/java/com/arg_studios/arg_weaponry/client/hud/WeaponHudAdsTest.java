package com.arg_studios.arg_weaponry.client.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig.AdsMode;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig.AdsVisibility;

/**
 * The {@code ads_visibility} transition and the opacity it contributes.
 *
 * <p>The renderer drives this class exactly as the tests do - one call per frame with the accepted aim state and the frame
 * time - so the numbers asserted here are the numbers a notification is drawn with: {@code hide} reaches zero, {@code fade}
 * reaches the configured percentage, {@code show} never moves, and a full transition takes exactly the configured duration at
 * any frame rate.</p>
 */
class WeaponHudAdsTest {

    private static final double DURATION = 0.15;
    private static final double FRAME_60 = 1.0 / 60.0;

    @Test
    void showIgnoresAimingCompletely() {
        AdsVisibility show = new AdsVisibility(AdsMode.SHOW, 25, DURATION);

        assertEquals(1.0, WeaponHudAds.opacityFactor(show, 0.0), 1.0E-9, "not aiming: normal opacity");
        assertEquals(1.0, WeaponHudAds.opacityFactor(show, 0.5), 1.0E-9);
        assertEquals(1.0, WeaponHudAds.opacityFactor(show, 1.0), 1.0E-9, "aiming: still normal opacity");
        assertTrue(!show.affectsAiming());
    }

    @Test
    void anAbsentConfigurationIsShow() {
        assertEquals(1.0, WeaponHudAds.opacityFactor(null, 1.0), 1.0E-9);
        assertEquals(1.0, WeaponHudAds.opacityFactor(AdsVisibility.SHOW, 1.0), 1.0E-9);
    }

    @Test
    void hideFadesToNothingWhileAiming() {
        AdsVisibility hide = new AdsVisibility(AdsMode.HIDE, 25, DURATION);

        assertEquals(1.0, WeaponHudAds.opacityFactor(hide, 0.0), 1.0E-9, "not aiming: rendered normally");
        assertEquals(0.5, WeaponHudAds.opacityFactor(hide, 0.5), 1.0E-9);
        assertEquals(0.0, WeaponHudAds.opacityFactor(hide, 1.0), 1.0E-9, "aiming: completely invisible");
        assertEquals(0, WeaponHudConfig.alphaOf(WeaponHudConfig.applyOpacity(0xFFFFFFFF, 0.0)),
                "zero factor means an alpha of zero, not almost zero");
    }

    @Test
    void fadeReachesTheConfiguredTransparency() {
        assertEquals(0.25, WeaponHudAds.opacityFactor(new AdsVisibility(AdsMode.FADE, 25, DURATION), 1.0), 1.0E-9);
        assertEquals(0.5, WeaponHudAds.opacityFactor(new AdsVisibility(AdsMode.FADE, 50, DURATION), 1.0), 1.0E-9);
        assertEquals(0.0, WeaponHudAds.opacityFactor(new AdsVisibility(AdsMode.FADE, 0, DURATION), 1.0), 1.0E-9);
        assertEquals(1.0, WeaponHudAds.opacityFactor(new AdsVisibility(AdsMode.FADE, 100, DURATION), 1.0), 1.0E-9,
                "fading to 100% is the same as show");
        assertEquals(0.625, WeaponHudAds.opacityFactor(new AdsVisibility(AdsMode.FADE, 25, DURATION), 0.5), 1.0E-9,
                "half way to a quarter is 62.5%");
    }

    @Test
    void notAimingRendersNormallyInEveryMode() {
        for (AdsMode mode : AdsMode.values()) {
            WeaponHudAds ads = new WeaponHudAds();
            double amount = ads.advance(false, DURATION, FRAME_60);

            assertEquals(0.0, amount, 1.0E-9, mode.key());
            assertEquals(1.0, WeaponHudAds.opacityFactor(new AdsVisibility(mode, 25, DURATION), amount), 1.0E-9,
                    mode.key());
        }
    }

    @Test
    void aFullTransitionTakesExactlyTheConfiguredTime() {
        WeaponHudAds aiming = new WeaponHudAds();
        double amount = 0.0;
        for (int frame = 0; frame < 5; frame++) {
            amount = aiming.advance(true, DURATION, DURATION / 10.0);
        }
        assertEquals(0.5, amount, 1.0E-9, "half the duration is half the transition");
        for (int frame = 0; frame < 5; frame++) {
            amount = aiming.advance(true, DURATION, DURATION / 10.0);
        }
        assertEquals(1.0, amount, 1.0E-9, "and the full duration completes it exactly");

        WeaponHudAds releasing = new WeaponHudAds();
        releasing.advance(true, DURATION, DURATION);
        for (int frame = 0; frame < 10; frame++) {
            amount = releasing.advance(false, DURATION, DURATION / 10.0);
        }
        assertEquals(0.0, amount, 1.0E-9, "leaving ADS takes the same time and also completes exactly");
    }

    @Test
    void theTransitionIsFrameRateIndependent() {
        // The same 0.15 s of aiming must reach the same place whether the client renders 30 or 240 frames in that second.
        assertEquals(1.0, amountAfter(30, DURATION, true), 1.0E-9, "30 fps");
        assertEquals(1.0, amountAfter(60, DURATION, true), 1.0E-9, "60 fps");
        assertEquals(1.0, amountAfter(240 * 2, DURATION, true), 1.0E-9, "240 fps");

        assertEquals(0.5, amountAfter(9, DURATION / 2, true), 0.02, "30 fps reaches half a transition after half the time");
        assertEquals(0.5, amountAfter(120, DURATION / 2, true), 0.02, "and so does 240 fps");
    }

    @Test
    void enteringAndLeavingAimingIsMonotonicAndSmooth() {
        WeaponHudAds ads = new WeaponHudAds();
        double previous = 0.0;
        double largestStep = 0.0;
        for (int frame = 0; frame < 6; frame++) {
            double amount = ads.advance(true, DURATION, FRAME_60);
            assertTrue(amount >= previous - 1.0E-9, "never falls while aiming: " + amount);
            largestStep = Math.max(largestStep, amount - previous);
            previous = amount;
        }
        for (int frame = 0; frame < 12; frame++) {
            double amount = ads.advance(false, DURATION, FRAME_60);
            assertTrue(amount <= previous + 1.0E-9, "never rises while releasing: " + amount);
            largestStep = Math.max(largestStep, previous - amount);
            previous = amount;
        }
        assertEquals(0.0, previous, 1.0E-9, "and it ends exactly at not aiming");
        assertTrue(largestStep < 0.2, "no step bigger than a fraction of the transition: " + largestStep);
    }

    @Test
    void reversingHalfWayWalksBackInsteadOfJumping() {
        WeaponHudAds ads = new WeaponHudAds();
        for (int frame = 0; frame < 5; frame++) {
            ads.advance(true, DURATION, DURATION / 10.0);
        }
        assertEquals(0.5, ads.amount(), 1.0E-9);

        double afterRelease = ads.advance(false, DURATION, DURATION / 10.0);

        assertEquals(0.4, afterRelease, 1.0E-9, "it walks back from where it is, it does not snap to zero");
    }

    @Test
    void aPausedFrameHoldsTheTransition() {
        WeaponHudAds ads = new WeaponHudAds();
        for (int frame = 0; frame < 3; frame++) {
            ads.advance(true, DURATION, DURATION / 10.0);
        }
        double held = ads.amount();

        assertEquals(held, ads.advance(true, DURATION, 0.0), 1.0E-9, "no frame time, no change");
        assertEquals(held, ads.advance(false, DURATION, Double.NaN), 1.0E-9, "a broken frame time cannot jump it");
    }

    @Test
    void anUnusableDurationFallsBackToTheDocumentedOne() {
        assertEquals(FRAME_60 / AdsVisibility.DEFAULT_TRANSITION_SECONDS,
                new WeaponHudAds().advance(true, 0.0, FRAME_60), 1.0E-9, "a zero duration cannot divide by zero");
        assertEquals(FRAME_60 / AdsVisibility.DEFAULT_TRANSITION_SECONDS,
                new WeaponHudAds().advance(true, Double.NaN, FRAME_60), 1.0E-9, "nor can a broken one");
    }

    @Test
    void resetGoesBackToNotAiming() {
        WeaponHudAds ads = new WeaponHudAds();
        ads.advance(true, DURATION, DURATION);

        ads.reset();

        assertEquals(0.0, ads.amount(), 1.0E-9);
        assertEquals(1.0, WeaponHudAds.opacityFactor(new AdsVisibility(AdsMode.HIDE, 25, DURATION), ads.amount()),
                1.0E-9, "a freshly reset notification is fully visible again");
    }

    @Test
    void theThreeOpacitySourcesMultiply() {
        // The example from the specification: 100% configured opacity, 25% while aiming, 50% from the animation.
        int color = WeaponHudConfig.applyTransparency(0xFFFFFFFF, 100);
        color = WeaponHudConfig.applyOpacity(color, 0.5);
        color = WeaponHudConfig.applyOpacity(color, WeaponHudAds.opacityFactor(
                new AdsVisibility(AdsMode.FADE, 25, DURATION), 1.0));

        assertEquals(32, WeaponHudConfig.alphaOf(color), "12.5% of 255 is 31.875, rounded to 32");
        assertEquals(0xFFFFFF, color & 0x00FFFFFF, "and the colour itself is never touched");
    }

    @Test
    void theAimAmountDoesNotDisturbTheAnimationFrame() {
        // The animation is a function of elapsed time only; the ADS factor is a separate, independent number.
        WeaponHudConfig.Animation blinking = new WeaponHudConfig.Animation(true,
                WeaponHudConfig.AnimationType.BLINKING, 1.0, 0.25, 1.0);

        assertEquals(0.25, WeaponHudAnimation.frame(blinking, "RELOADING...", 0.5).alpha(), 1.0E-9);
        assertEquals(1.0, WeaponHudAnimation.frame(blinking, "RELOADING...", 0.0).alpha(), 1.0E-9);
        assertEquals(0.0625, WeaponHudAds.opacityFactor(new AdsVisibility(AdsMode.FADE, 25, DURATION), 1.0)
                * WeaponHudAnimation.frame(blinking, "RELOADING...", 0.5).alpha(), 1.0E-9,
                "a dim blink while aiming is 25% of 25%, whatever the animation is doing");
    }

    /**
     * @param frames       how many frames are rendered in that time, i.e. the frame rate times the elapsed seconds
     * @param elapsed      the total time the player has been aiming, in seconds
     * @param aiming       the aim state fed to every frame
     * @return the aim amount after that many frames over that much time
     */
    private static double amountAfter(int frames, double elapsed, boolean aiming) {
        WeaponHudAds ads = new WeaponHudAds();
        double amount = 0.0;
        for (int frame = 0; frame < frames; frame++) {
            amount = ads.advance(aiming, DURATION, elapsed / frames);
        }
        return amount;
    }
}
