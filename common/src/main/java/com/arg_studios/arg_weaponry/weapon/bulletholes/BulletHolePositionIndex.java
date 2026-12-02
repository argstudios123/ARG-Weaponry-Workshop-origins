package com.arg_studios.arg_weaponry.weapon.bulletholes;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * An exact-position index over decal-like values.
 *
 * <p>Keys are packed block positions ({@code BlockPos.asLong()}), so a removal for one block can only touch decals added
 * under that exact key. Two decals on the same block share one bucket and are removed together; a decal on a neighbouring
 * block has a different key and is untouched.</p>
 *
 * <p>The class is plain Java so the invalidation semantics are covered by headless tests.</p>
 *
 * @param <T> the value type
 */
public final class BulletHolePositionIndex<T> {

    private final Map<Long, LinkedHashSet<T>> byPosition = new HashMap<>();

    /**
     * Adds one value under its position key.
     *
     * @param positionKey the packed position
     * @param value       the value
     */
    public void add(long positionKey, T value) {
        if (value == null) {
            return;
        }
        byPosition.computeIfAbsent(positionKey, ignored -> new LinkedHashSet<>()).add(value);
    }

    /**
     * Removes one value from one position bucket.
     *
     * @param positionKey the packed position
     * @param value       the value
     */
    public void remove(long positionKey, T value) {
        LinkedHashSet<T> bucket = byPosition.get(positionKey);
        if (bucket == null) {
            return;
        }
        bucket.remove(value);
        if (bucket.isEmpty()) {
            byPosition.remove(positionKey);
        }
    }

    /**
     * Removes every value in one position bucket that matches the predicate.
     *
     * @param positionKey the packed position
     * @param invalid     the predicate selecting values to remove
     * @return the removed values, in insertion order
     */
    public List<T> removeIf(long positionKey, Predicate<T> invalid) {
        LinkedHashSet<T> bucket = byPosition.get(positionKey);
        if (bucket == null || bucket.isEmpty() || invalid == null) {
            return List.of();
        }
        List<T> removed = new ArrayList<>();
        var iterator = bucket.iterator();
        while (iterator.hasNext()) {
            T value = iterator.next();
            if (invalid.test(value)) {
                iterator.remove();
                removed.add(value);
            }
        }
        if (bucket.isEmpty()) {
            byPosition.remove(positionKey);
        }
        return removed;
    }

    /**
     * @param positionKey the packed position
     * @return a snapshot of the bucket, in insertion order
     */
    public List<T> valuesAt(long positionKey) {
        LinkedHashSet<T> bucket = byPosition.get(positionKey);
        return bucket == null || bucket.isEmpty() ? List.of()
                : Collections.unmodifiableList(new ArrayList<>(bucket));
    }

    /** @return whether no value is indexed at all. */
    public boolean isEmpty() {
        return byPosition.isEmpty();
    }

    /** @return the number of indexed position buckets, for diagnostics and tests. */
    public int positionCount() {
        return byPosition.size();
    }

    /** Drops every value. */
    public void clear() {
        byPosition.clear();
    }
}
