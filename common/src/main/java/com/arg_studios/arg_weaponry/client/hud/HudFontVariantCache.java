package com.arg_studios.arg_weaponry.client.hud;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A small capacity-bounded cache for generated HD font variants.
 *
 * <p>Entries are never evicted implicitly. Minecraft's font lookup caches the last {@code GlyphSource} per {@code Font}
 * provider, so closing a variant that an existing cache still references would leave a dangling font set. Instead a full cache
 * refuses new entries and the caller falls back to the base font; {@link #clear(Releaser)} releases everything on a resource
 * reload or when the font manager closes.</p>
 *
 * @param <V> the cached value
 */
public final class HudFontVariantCache<V> {

    /** Releases one cached value when the cache is cleared. */
    @FunctionalInterface
    public interface Releaser<V> {
        void release(V value);
    }

    private final int capacity;
    private final Map<String, V> entries = new LinkedHashMap<>();

    /**
     * @param capacity the largest number of entries the cache may hold, at least one
     */
    public HudFontVariantCache(int capacity) {
        this.capacity = Math.max(1, capacity);
    }

    /** @return the capacity this cache was built with */
    public int capacity() {
        return capacity;
    }

    /** @return the cached value, or {@code null} */
    public V get(String key) {
        return key == null ? null : entries.get(key);
    }

    /** @return whether the key is cached */
    public boolean contains(String key) {
        return key != null && entries.containsKey(key);
    }

    /** @return whether one more entry can be added */
    public boolean hasRoom() {
        return entries.size() < capacity;
    }

    /** @return how many entries are cached */
    public int size() {
        return entries.size();
    }

    /**
     * Stores one entry when the key is new and the cache has room.
     *
     * @param key   the identity of the variant
     * @param value the variant
     * @return {@code true} when it was stored, {@code false} when the cache is full
     */
    public boolean put(String key, V value) {
        if (key == null || value == null) {
            return false;
        }
        if (entries.containsKey(key)) {
            entries.put(key, value);
            return true;
        }
        if (!hasRoom()) {
            return false;
        }
        entries.put(key, value);
        return true;
    }

    /**
     * Releases every entry and empties the cache.
     *
     * @param releaser receives each value exactly once, may be {@code null}
     */
    public void clear(Releaser<V> releaser) {
        if (releaser != null) {
            for (V value : entries.values()) {
                releaser.release(value);
            }
        }
        entries.clear();
    }
}
