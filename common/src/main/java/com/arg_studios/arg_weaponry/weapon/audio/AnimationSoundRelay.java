package com.arg_studios.arg_weaponry.weapon.audio;

import com.arg_studios.arg_weaponry.weapon.ResourceId;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The rules a relayed sound keyframe is held to, kept free of the game so they can be tested without one.
 *
 * <p>The relay exists because a sound keyframe is reached by a client-side animation clock: the client that heard the
 * keyframe tells the server, and the server broadcasts it to everyone else. The server therefore has to decide, on its
 * own, what it is willing to pass on: a well-formed identifier, a volume and a pitch inside the range a sound may play
 * at, and no more than {@value #MAX_PER_SECOND} relays per second per sender.</p>
 */
public final class AnimationSoundRelay {

    /** The most keyframe sounds one player may relay in one second. */
    public static final int MAX_PER_SECOND = 40;

    /** The window the budget is counted over, in milliseconds. */
    public static final long BUDGET_WINDOW_MILLIS = 1_000L;

    /** The loudest a relayed keyframe may play, the same bound the sound feature allows. */
    public static final float MAX_VOLUME = 2.0F;

    /** The lowest pitch a relayed keyframe may play. */
    public static final float MIN_PITCH = 0.5F;

    /** The highest pitch a relayed keyframe may play. */
    public static final float MAX_PITCH = 2.0F;

    private static final Map<UUID, Budget> BUDGETS = new ConcurrentHashMap<>();

    private AnimationSoundRelay() {
    }

    /**
     * @param effect a reported identifier
     * @return the canonical {@code namespace:path}, or {@code null} when it is not a usable identifier
     */
    public static String identifier(String effect) {
        ResourceId.Result parsed = ResourceId.tryParse(effect);
        return parsed.isValid() ? parsed.id().asString() : null;
    }

    /**
     * @param volume a reported volume
     * @return the volume clamped into {@code [0, }{@value #MAX_VOLUME}{@code ]}, 1.0 for a non-finite value
     */
    public static float volume(float volume) {
        return Float.isFinite(volume) ? Math.max(0.0F, Math.min(MAX_VOLUME, volume)) : 1.0F;
    }

    /**
     * @param pitch a reported pitch
     * @return the pitch clamped into {@code [}{@value #MIN_PITCH}{@code , }{@value #MAX_PITCH}{@code ]}, 1.0 for a
     *         non-finite value
     */
    public static float pitch(float pitch) {
        return Float.isFinite(pitch) ? Math.max(MIN_PITCH, Math.min(MAX_PITCH, pitch)) : 1.0F;
    }

    /**
     * Takes one unit of a sender's budget for the current window.
     *
     * @param sender    the sending player
     * @param nowMillis the current time in milliseconds
     * @return {@code true} when the sender may relay one more keyframe
     */
    public static boolean takeBudget(UUID sender, long nowMillis) {
        if (sender == null) {
            return false;
        }
        Budget budget = BUDGETS.computeIfAbsent(sender, key -> new Budget());
        synchronized (budget) {
            if (budget.count == 0 || nowMillis - budget.windowStart >= BUDGET_WINDOW_MILLIS) {
                budget.windowStart = nowMillis;
                budget.count = 0;
            }
            if (budget.count >= MAX_PER_SECOND) {
                return false;
            }
            budget.count++;
            return true;
        }
    }

    /** Forgets every sender's budget, e.g. when the server stops or between tests. */
    public static void resetBudgets() {
        BUDGETS.clear();
    }

    /** One sender's window counter. */
    private static final class Budget {

        private long windowStart;
        private int count;
    }
}
