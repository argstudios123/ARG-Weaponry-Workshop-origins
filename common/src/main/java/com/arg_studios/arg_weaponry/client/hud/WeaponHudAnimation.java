package com.arg_studios.arg_weaponry.client.hud;

import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig.Animation;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig.AnimationType;

/**
 * What a notification looks like at a given moment of its animation.
 *
 * <h2>Why it takes seconds</h2>
 * <p>Every effect here is a function of <em>elapsed seconds since the notification appeared</em> and of the document's
 * {@code speed}, so the result is identical on a 30 fps and a 240 fps client, it never restarts mid-animation, and it does not
 * depend on the weapon's animation system, on a reload being in flight or on the ammunition condition still holding. The
 * renderer owns the clock; this class owns the arithmetic, which is why every effect can be asserted headlessly.</p>
 *
 * <h2>Opacities</h2>
 * <p>An animation only ever produces a <em>factor</em> between {@code minimum_alpha} and {@code maximum_alpha}. The
 * renderer multiplies that factor into the notification's colour, which already carries the document's {@code transparency}:
 * the two therefore stack instead of one overriding the other.</p>
 */
public final class WeaponHudAnimation {

    /** Seconds one {@code blinking} cycle takes at {@code speed: 1.0}. */
    public static final double BLINK_PERIOD = 1.0;

    /** Seconds one {@code dots} step takes at {@code speed: 1.0}. */
    public static final double DOTS_STEP = 0.5;

    /** How many trailing dots {@code dots} cycles through. */
    public static final int DOTS_COUNT = 3;

    /** Seconds the {@code slide} entrance takes at {@code speed: 1.0}. */
    public static final double SLIDE_DURATION = 0.25;

    /** GUI pixels the {@code slide} entrance starts to the right of the notification's place. */
    public static final int SLIDE_DISTANCE = 8;

    private WeaponHudAnimation() {
    }

    /**
     * One frame of an animation.
     *
     * @param alpha   the opacity factor to multiply the notification's colour by, {@code 0..1}
     * @param text    the text to draw, possibly with {@code dots} appended
     * @param offsetX GUI pixels to shift the text by, non-zero only during a {@code slide} entrance
     */
    public record Frame(double alpha, String text, int offsetX) {

        /** A frame that draws the text exactly as configured. */
        public static final Frame STATIC = new Frame(1.0, "", 0);
    }

    /**
     * @param animation the notification's animation, may be {@code null}
     * @param text      the notification's text
     * @param seconds   seconds since the notification became visible
     * @return the frame to draw, never {@code null}
     */
    public static Frame frame(Animation animation, String text, double seconds) {
        String base = text == null ? "" : text;
        if (animation == null || animation.isStatic()) {
            return new Frame(1.0, base, 0);
        }
        double elapsed = Double.isFinite(seconds) ? Math.max(0.0, seconds) : 0.0;
        double speed = animation.speed();
        double minimum = animation.minimumAlpha();
        double maximum = animation.maximumAlpha();
        return switch (animation.type()) {
            case NONE -> new Frame(1.0, base, 0);
            case BLINKING -> new Frame(blinking(elapsed, speed, minimum, maximum), base, 0);
            case DOTS -> new Frame(maximum, dots(base, elapsed, speed), 0);
            case PULSE -> new Frame(pulse(elapsed, speed, minimum, maximum), base, 0);
            case SLIDE -> slide(base, elapsed, speed, minimum, maximum);
        };
    }

    /** A square wave: {@code maximum_alpha} for the first half of the cycle, {@code minimum_alpha} for the second. */
    private static double blinking(double seconds, double speed, double minimum, double maximum) {
        double phase = seconds * speed % BLINK_PERIOD / BLINK_PERIOD;
        return phase < 0.5 ? maximum : minimum;
    }

    /**
     * A cosine wave between the two alphas: it starts at the maximum, so the notification is fully visible the moment it
     * appears, and is smooth on both ends, so it reads as a breath rather than a flicker.
     */
    private static double pulse(double seconds, double speed, double minimum, double maximum) {
        double phase = seconds * speed % BLINK_PERIOD / BLINK_PERIOD;
        double wave = 0.5 + 0.5 * Math.cos(phase * 2.0 * Math.PI);
        return minimum + (maximum - minimum) * wave;
    }

    /** Appends zero to {@code DOTS_COUNT} dots, cycling, so the text grows and shrinks in place. */
    private static String dots(String text, double seconds, double speed) {
        int count = (int) (seconds * speed / DOTS_STEP) % (DOTS_COUNT + 1);
        StringBuilder builder = new StringBuilder(text.length() + DOTS_COUNT);
        builder.append(text);
        for (int dot = 0; dot < count; dot++) {
            builder.append('.');
        }
        return builder.toString();
    }

    /** One entrance: the text arrives from {@link #SLIDE_DISTANCE} pixels to the right while fading in. */
    private static Frame slide(String text, double seconds, double speed, double minimum, double maximum) {
        double duration = SLIDE_DURATION / speed;
        double progress = duration <= 0.0 ? 1.0 : Math.min(1.0, seconds / duration);
        double alpha = minimum + (maximum - minimum) * progress;
        int offset = (int) Math.round((1.0 - progress) * SLIDE_DISTANCE);
        return new Frame(alpha, text, offset);
    }
}
