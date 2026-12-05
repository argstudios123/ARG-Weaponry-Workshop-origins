package com.arg_studios.arg_weaponry.attachment.hierarchy;

/**
 * The limits one weapon's attachment tree must respect.
 *
 * <h2>What the "20" means</h2>
 * <p>The design discussion proposed a default limit of twenty attachments. There is no attachment limit anywhere else in
 * this project, so the semantics are defined here, once, and must not be reinterpreted later:</p>
 * <ul>
 *   <li>{@link #maxTotal()} is the <strong>total number of installed attachments in one weapon tree</strong>, counting
 *   every nesting level. Installing a scope on the weapon and a red dot on that scope uses two of the twenty.</li>
 *   <li>It is <strong>not</strong> a nesting-depth limit and <strong>not</strong> a per-host limit. Those are different
 *   quantities and are enforced by different values.</li>
 *   <li>{@link #maxDepth()} is a separate safety bound on how many connectors deep an installation may be
 *   ({@code scope} = 1, {@code scope/accessory} = 2, …). It exists so a tree cannot grow into a pathological chain, and
 *   it is reported with its own rejection reason so the two limits can never be confused in a diagnostic.</li>
 * </ul>
 *
 * <h2>Where it is configured</h2>
 * <p>{@link #current()} is the single value every caller reads; {@link #configure(int, int)} replaces it and
 * {@link #reset()} restores the documented defaults. That keeps the limit central (one object, one place to change it)
 * instead of scattering a constant through the authority, the screen and the networking layer.</p>
 *
 * @param maxTotal the maximum number of installed attachments in one tree; at least {@code 1}
 * @param maxDepth the maximum nesting level; at least {@code 1}
 */
public record AttachmentLimits(int maxTotal, int maxDepth) {

    /** The documented default for {@link #maxTotal()}: the total installed count, at every level. */
    public static final int DEFAULT_MAX_TOTAL = 20;

    /** The documented default for {@link #maxDepth()}: a separate nesting guard, not the "20". */
    public static final int DEFAULT_MAX_DEPTH = 4;

    private static volatile AttachmentLimits current = new AttachmentLimits(DEFAULT_MAX_TOTAL, DEFAULT_MAX_DEPTH);

    public AttachmentLimits {
        if (maxTotal < 1) {
            throw new IllegalArgumentException("An attachment limit must allow at least one attachment but is "
                    + maxTotal);
        }
        if (maxDepth < 1) {
            throw new IllegalArgumentException("An attachment depth limit must allow at least one level but is "
                    + maxDepth);
        }
    }

    /** @return the documented defaults. */
    public static AttachmentLimits defaults() {
        return new AttachmentLimits(DEFAULT_MAX_TOTAL, DEFAULT_MAX_DEPTH);
    }

    /** @return the limits every caller currently has to respect. */
    public static AttachmentLimits current() {
        return current;
    }

    /**
     * Replaces the limits every caller reads.
     *
     * @param maxTotal the new total limit
     * @param maxDepth the new depth limit
     * @return the installed limits
     */
    public static AttachmentLimits configure(int maxTotal, int maxDepth) {
        current = new AttachmentLimits(maxTotal, maxDepth);
        return current;
    }

    /** Restores {@link #defaults()}. */
    public static void reset() {
        current = defaults();
    }

    /**
     * @param total the number of installed attachments after the change
     * @return whether that count is within the limit
     */
    public boolean permitsTotal(int total) {
        return total <= maxTotal;
    }

    /**
     * @param depth the nesting level of the installation
     * @return whether that level is within the guard
     */
    public boolean permitsDepth(int depth) {
        return depth <= maxDepth;
    }

    /** @return a human readable description of the two limits, for diagnostics. */
    public String describe() {
        return maxTotal + " installed attachment(s) in total, at most " + maxDepth + " level(s) deep";
    }
}
