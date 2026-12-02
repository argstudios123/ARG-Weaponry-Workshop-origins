package com.arg_studios.arg_weaponry.client.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig.Animation;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig.AnimationType;

/**
 * The notification animation arithmetic.
 *
 * <p>Every effect is a function of elapsed seconds, so the assertions are exact numbers at exact times rather than "it ran":
 * a blinking notification is at its maximum at the start of a cycle, {@code dots} appends one dot per step, {@code slide}
 * arrives after its entrance, and no type ever produces an opacity outside the configured range.</p>
 */
class WeaponHudAnimationTest {

    private static final String TEXT = "RELOADING...";

    @Test
    void aMissingAnimationIsStatic() {
        WeaponHudAnimation.Frame frame = WeaponHudAnimation.frame(null, TEXT, 3.7);

        assertEquals(1.0, frame.alpha(), 1.0E-9);
        assertEquals(TEXT, frame.text());
        assertEquals(0, frame.offsetX());
    }

    @Test
    void aDisabledAnimationIsStatic() {
        Animation animation = new Animation(false, AnimationType.BLINKING, 1.0, 0.25, 1.0);

        WeaponHudAnimation.Frame frame = WeaponHudAnimation.frame(animation, TEXT, 0.5);

        assertTrue(animation.isStatic());
        assertEquals(1.0, frame.alpha(), 1.0E-9, "a disabled animation never dims the notification");
        assertEquals(TEXT, frame.text());
    }

    @Test
    void theNoneTypeIsStatic() {
        Animation animation = new Animation(true, AnimationType.NONE, 1.0, 0.25, 1.0);

        assertEquals(1.0, WeaponHudAnimation.frame(animation, TEXT, 0.5).alpha(), 1.0E-9);
        assertTrue(animation.isStatic());
    }

    @Test
    void blinkingAlternatesBetweenTheTwoAlphas() {
        Animation animation = new Animation(true, AnimationType.BLINKING, 1.0, 0.25, 1.0);

        assertEquals(1.0, WeaponHudAnimation.frame(animation, TEXT, 0.0).alpha(), 1.0E-9, "visible at the start");
        assertEquals(0.25, WeaponHudAnimation.frame(animation, TEXT, 0.5).alpha(), 1.0E-9, "dimmed at half a cycle");
        assertEquals(1.0, WeaponHudAnimation.frame(animation, TEXT, 1.0).alpha(), 1.0E-9, "visible again after a cycle");
        assertEquals(0.25, WeaponHudAnimation.frame(animation, TEXT, 1.5).alpha(), 1.0E-9);
    }

    @Test
    void blinkingUsesTheConfiguredAlphas() {
        Animation animation = new Animation(true, AnimationType.BLINKING, 1.0, 0.4, 0.9);

        assertEquals(0.9, WeaponHudAnimation.frame(animation, TEXT, 0.0).alpha(), 1.0E-9);
        assertEquals(0.4, WeaponHudAnimation.frame(animation, TEXT, 0.5).alpha(), 1.0E-9);
    }

    @Test
    void speedChangesHowFastTheEffectRuns() {
        Animation normal = new Animation(true, AnimationType.BLINKING, 1.0, 0.25, 1.0);
        Animation fast = new Animation(true, AnimationType.BLINKING, 2.0, 0.25, 1.0);

        assertEquals(0.25, WeaponHudAnimation.frame(normal, TEXT, 0.5).alpha(), 1.0E-9);
        assertEquals(0.25, WeaponHudAnimation.frame(fast, TEXT, 0.25).alpha(), 1.0E-9,
                "at twice the speed the same point is reached at half the time");
        assertNotEquals(WeaponHudAnimation.frame(normal, TEXT, 0.25).alpha(),
                WeaponHudAnimation.frame(fast, TEXT, 0.25).alpha());
    }

    @Test
    void pulseMovesSmoothlyBetweenTheTwoAlphas() {
        Animation animation = new Animation(true, AnimationType.PULSE, 1.0, 0.25, 1.0);

        assertEquals(1.0, WeaponHudAnimation.frame(animation, TEXT, 0.0).alpha(), 1.0E-6);
        assertEquals(0.625, WeaponHudAnimation.frame(animation, TEXT, 0.25).alpha(), 1.0E-6);
        assertEquals(0.25, WeaponHudAnimation.frame(animation, TEXT, 0.5).alpha(), 1.0E-6);

        double previous = Double.MAX_VALUE;
        for (int step = 0; step <= 20; step++) {
            double alpha = WeaponHudAnimation.frame(animation, TEXT, step * 0.025).alpha();
            assertTrue(alpha >= 0.25 - 1.0E-9 && alpha <= 1.0 + 1.0E-9, "inside the range: " + alpha);
            assertTrue(alpha <= previous + 1.0E-9, "eases down over the first half: " + alpha);
            previous = alpha;
        }
    }

    @Test
    void dotsAppendAndRemoveTrailingDots() {
        Animation animation = new Animation(true, AnimationType.DOTS, 1.0, 0.25, 1.0);

        assertEquals(TEXT, WeaponHudAnimation.frame(animation, TEXT, 0.0).text());
        assertEquals(TEXT + ".", WeaponHudAnimation.frame(animation, TEXT, 0.5).text());
        assertEquals(TEXT + "..", WeaponHudAnimation.frame(animation, TEXT, 1.0).text());
        assertEquals(TEXT + "...", WeaponHudAnimation.frame(animation, TEXT, 1.5).text());
        assertEquals(TEXT, WeaponHudAnimation.frame(animation, TEXT, 2.0).text(), "and starts over");
    }

    @Test
    void dotsKeepTheConfiguredOpacity() {
        Animation animation = new Animation(true, AnimationType.DOTS, 1.0, 0.25, 0.8);

        for (double seconds = 0.0; seconds < 3.0; seconds += 0.25) {
            assertEquals(0.8, WeaponHudAnimation.frame(animation, TEXT, seconds).alpha(), 1.0E-9);
        }
    }

    @Test
    void slideFadesInWhileItArrives() {
        Animation animation = new Animation(true, AnimationType.SLIDE, 1.0, 0.25, 1.0);

        WeaponHudAnimation.Frame start = WeaponHudAnimation.frame(animation, TEXT, 0.0);
        assertEquals(0.25, start.alpha(), 1.0E-9, "it starts at the minimum opacity");
        assertEquals(WeaponHudAnimation.SLIDE_DISTANCE, start.offsetX(), "and displaced by the full distance");

        double half = WeaponHudAnimation.SLIDE_DURATION / 2;
        WeaponHudAnimation.Frame middle = WeaponHudAnimation.frame(animation, TEXT, half);
        assertEquals(0.625, middle.alpha(), 1.0E-9);
        assertEquals(WeaponHudAnimation.SLIDE_DISTANCE / 2, middle.offsetX());

        WeaponHudAnimation.Frame arrived = WeaponHudAnimation.frame(animation, TEXT, WeaponHudAnimation.SLIDE_DURATION);
        assertEquals(1.0, arrived.alpha(), 1.0E-9);
        assertEquals(0, arrived.offsetX(), "and it stays in its configured place afterwards");
        assertEquals(0, WeaponHudAnimation.frame(animation, TEXT, 10.0).offsetX());
    }

    @Test
    void aFasterSlideArrivesSooner() {
        Animation fast = new Animation(true, AnimationType.SLIDE, 4.0, 0.25, 1.0);

        assertEquals(0, WeaponHudAnimation.frame(fast, TEXT, WeaponHudAnimation.SLIDE_DURATION / 4).offsetX());
        assertEquals(0, WeaponHudAnimation.frame(fast, TEXT, 5.0).offsetX());
    }

    @Test
    void noTypeEverLeavesTheConfiguredRange() {
        for (AnimationType type : AnimationType.values()) {
            if (type == AnimationType.NONE) {
                // "no animation" is static by definition: it is never dimmed, so it is always fully opaque.
                assertEquals(1.0, WeaponHudAnimation.frame(new Animation(true, type, 1.7, 0.2, 0.9), TEXT, 0.0).alpha(),
                        1.0E-9);
                continue;
            }
            Animation animation = new Animation(true, type, 1.7, 0.2, 0.9);
            for (double seconds = 0.0; seconds < 6.0; seconds += 0.01) {
                double alpha = WeaponHudAnimation.frame(animation, TEXT, seconds).alpha();
                assertTrue(alpha >= 0.2 - 1.0E-9 && alpha <= 0.9 + 1.0E-9,
                        type.key() + " at " + seconds + " produced " + alpha);
            }
        }
    }

    @Test
    void theFrameDependsOnlyOnTheElapsedTime() {
        // No state, no clock and no frame counter: the same moment always produces the same frame, which is what keeps the
        // effect identical at 30 and at 240 fps and stops it restarting every frame.
        Animation animation = new Animation(true, AnimationType.PULSE, 1.0, 0.25, 1.0);

        double first = WeaponHudAnimation.frame(animation, TEXT, 0.37).alpha();
        double second = WeaponHudAnimation.frame(animation, TEXT, 0.37).alpha();

        assertEquals(first, second, 0.0);
    }

    @Test
    void aNegativeOrNonFiniteTimeIsTreatedAsTheStart() {
        Animation animation = new Animation(true, AnimationType.BLINKING, 1.0, 0.25, 1.0);

        assertEquals(1.0, WeaponHudAnimation.frame(animation, TEXT, -5.0).alpha(), 1.0E-9);
        assertEquals(1.0, WeaponHudAnimation.frame(animation, TEXT, Double.NaN).alpha(), 1.0E-9);
    }
}
