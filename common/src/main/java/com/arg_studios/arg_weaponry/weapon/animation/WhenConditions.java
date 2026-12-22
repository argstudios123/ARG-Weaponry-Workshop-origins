package com.arg_studios.arg_weaponry.weapon.animation;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The {@code random} keyword and the {@code &&} conjunction of a {@code when} expression, read in one place.
 *
 * <p>An animation or reload entry marks itself as a random candidate by writing the word {@code random} in its
 * {@code when} condition - either as the whole condition ({@code "when": "random"}) or as one item of the array form
 * ({@code "when": ["ammoCount > 0", "random"]}), which the parser joins with {@code &&}. The keyword is a
 * <em>marker</em>, not a comparison: it never rejects an entry. The other items of the condition decide whether the
 * entry is eligible at all, and the selectors then apply the priority rule every animation list shares:</p>
 * <ul>
 *     <li>an entry that does <em>not</em> declare {@code random} keeps its existing priority - the first (or, for a
 *     staged reload, the last) matching entry wins exactly as it always did, so a {@code "when": "ammoCount == 0"}
 *     last-round clip can never be replaced by a random entry;</li>
 *     <li>only when no such entry matches is one of the eligible {@code random} entries picked, uniformly at random.</li>
 * </ul>
 *
 * <p>The selectors are pure, so the pick is made by the caller that starts the action - once per shot for
 * {@code fire_anims}, once per inspection, once per reload, once per draw or holster - and never per frame. That is
 * what keeps a randomly chosen clip from flickering or restarting while it plays.</p>
 */
public final class WhenConditions {

    /** The keyword that puts an entry into the random pool of its list. */
    public static final String RANDOM = "random";

    /** The conjunction the parser joins an array {@code when} with, and the reload grammar reads. */
    public static final String CONJUNCTION = "&&";

    private static final Random RANDOM_SOURCE = new Random();

    private WhenConditions() {
    }

    /**
     * @param condition the raw {@code when} text, may be {@code null}
     * @return {@code true} for the "no restriction" spellings: absent, blank, or {@code *}
     */
    public static boolean isUnconditional(String condition) {
        if (condition == null) {
            return true;
        }
        String trimmed = condition.trim();
        return trimmed.isEmpty() || "*".equals(trimmed);
    }

    /**
     * @param condition the raw {@code when} text, may be {@code null}
     * @return the conjunction's parts, trimmed, with empty parts dropped; never {@code null}
     */
    public static List<String> parts(String condition) {
        if (condition == null) {
            return List.of();
        }
        List<String> parts = new ArrayList<>(2);
        for (String part : condition.trim().split(CONJUNCTION)) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                parts.add(trimmed);
            }
        }
        return List.copyOf(parts);
    }

    /**
     * @param part one part of a {@code when} expression
     * @return {@code true} when that part is the {@code random} keyword
     */
    public static boolean isRandomToken(String part) {
        return part != null && RANDOM.equals(part.trim());
    }

    /**
     * @param condition the raw {@code when} text, may be {@code null}
     * @return {@code true} when the expression declares the {@code random} keyword as one of its parts
     */
    public static boolean isRandom(String condition) {
        for (String part : parts(condition)) {
            if (isRandomToken(part)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Picks one index of a pool of {@code bound} entries uniformly at random.
     *
     * @param bound the pool size, at least one
     * @return an index in {@code [0, bound)}
     */
    public static int randomIndex(int bound) {
        return RANDOM_SOURCE.nextInt(Math.max(1, bound));
    }

    /**
     * @param pool the eligible random entries, may be {@code null} or empty
     * @return one of them at random, or {@code null} when the pool is empty
     */
    public static <T> T pick(List<T> pool) {
        if (pool == null || pool.isEmpty()) {
            return null;
        }
        if (pool.size() == 1) {
            return pool.get(0);
        }
        return pool.get(randomIndex(pool.size()));
    }

    /**
     * The one priority rule every animation list shares.
     *
     * @param deterministic the first matching entry that does not declare {@code random}, or {@code null}
     * @param randomPool    the eligible entries that declare {@code random}, in file order
     * @return the deterministic match when there is one, otherwise a random pick from the pool, or {@code null}
     */
    public static <T> T choose(T deterministic, List<T> randomPool) {
        return deterministic != null ? deterministic : pick(randomPool);
    }
}
