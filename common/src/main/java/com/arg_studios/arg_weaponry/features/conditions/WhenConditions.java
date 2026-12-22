package com.arg_studios.arg_weaponry.features.conditions;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The {@code random} keyword and the {@code &&} conjunction of a {@code when} condition, read in one place.
 *
 * <p>Every feature that reads a {@code when} condition - the animation and reload lists, the {@code sound} feature, the
 * {@code model_part_visibility} feature and the HUD low-ammunition notification - marks a random candidate the same
 * way: with the word {@code random}. It may be written as the whole condition ({@code "when": "random"}), as one item
 * of an array ({@code "when": ["ammoCount > 0", "random"]}), as the key of a condition object
 * ({@code "when": { "random": true }}) or inside an {@code all}/{@code any}/{@code not} combinator; the feature's own
 * reader turns each spelling into this keyword. The keyword is a <em>marker</em>, not a comparison: it never rejects an
 * entry. The other parts of the condition decide whether the entry is eligible at all, and every selector then applies
 * the priority rule all of them share:</p>
 * <ul>
 *     <li>an entry that does <em>not</em> declare {@code random} keeps its existing priority - the first (or, for a
 *     staged reload, the last) matching entry wins exactly as it always did, so a {@code "when": "ammoCount == 0"}
 *     last-round clip can never be replaced by a random entry;</li>
 *     <li>only when no such entry matches is one of the eligible {@code random} entries picked, uniformly at random.</li>
 * </ul>
 *
 * <p>This class is pure: it holds no Minecraft type, no registry and no I/O, so every feature - client, server, render
 * or content read - can share it.</p>
 */
public final class WhenConditions {

    /** The keyword that puts an entry into the random pool of its list. */
    public static final String RANDOM = "random";

    /** The conjunction the parser joins an array {@code when} with, and the comparison grammars read. */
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
     * A fair coin flip, for a condition that has no list of alternatives to choose between.
     *
     * @return {@code true} or {@code false} with equal probability
     */
    public static boolean nextBoolean() {
        return RANDOM_SOURCE.nextBoolean();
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
     * The one priority rule every list shares.
     *
     * @param deterministic the first matching entry that does not declare {@code random}, or {@code null}
     * @param randomPool    the eligible entries that declare {@code random}, in declaration order
     * @return the deterministic match when there is one, otherwise a random pick from the pool, or {@code null}
     */
    public static <T> T choose(T deterministic, List<T> randomPool) {
        return deterministic != null ? deterministic : pick(randomPool);
    }
}
