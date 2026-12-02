package com.arg_studios.arg_weaponry.weapon.bulletholes;

/**
 * Pure lifetime and capacity arithmetic for the client-side decal store.
 *
 * <p>Keeping it separate from the renderer means the documented limits - expiry, fade-out and the per-chunk cap - are
 * headless-testable and used by exactly one implementation.</p>
 */
public final class BulletHoleBudget {

    private BulletHoleBudget() {
    }

    /**
     * @param gameTime  the current game time
     * @param expiresAt the tick at which the decal expires
     * @return whether the decal has reached its lifetime
     */
    public static boolean isExpired(long gameTime, long expiresAt) {
        return gameTime >= expiresAt;
    }

    /**
     * @param lifetime the configured lifetime in ticks
     * @return how long the decal fades out at the end of its life
     */
    public static int fadeTicks(int lifetime) {
        return Math.max(20, lifetime / 5);
    }

    /**
     * @param gameTime  the current game time
     * @param expiresAt the tick at which the decal expires
     * @param fadeTicks the fade-out duration
     * @return the alpha value in {@code 0..255}
     */
    public static int alpha(long gameTime, long expiresAt, int fadeTicks) {
        long remaining = expiresAt - gameTime;
        if (remaining <= 0L) {
            return 0;
        }
        if (fadeTicks <= 0 || remaining >= fadeTicks) {
            return 255;
        }
        return (int) (255L * remaining / fadeTicks);
    }

    /**
     * @param currentSize the number of decals already stored in the chunk
     * @param maxPerChunk the configured cap
     * @return how many of the oldest decals must be evicted before one can be added
     */
    public static int evictionsNeeded(int currentSize, int maxPerChunk) {
        if (maxPerChunk < BulletHoleDefaults.MIN_MAX_PER_CHUNK) {
            return Math.max(0, currentSize);
        }
        return Math.max(0, currentSize - maxPerChunk + 1);
    }

    /**
     * @param deltaX      camera-to-decal x distance
     * @param deltaY      camera-to-decal y distance
     * @param deltaZ      camera-to-decal z distance
     * @param maxDistance the configured render distance
     * @return whether the decal is within the configured distance
     */
    public static boolean isWithinDistance(double deltaX, double deltaY, double deltaZ, double maxDistance) {
        if (!Double.isFinite(maxDistance) || maxDistance <= 0.0) {
            return false;
        }
        return deltaX * deltaX + deltaY * deltaY + deltaZ * deltaZ <= maxDistance * maxDistance;
    }
}
