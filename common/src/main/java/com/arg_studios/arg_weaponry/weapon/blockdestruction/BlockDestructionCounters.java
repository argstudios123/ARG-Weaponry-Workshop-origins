package com.arg_studios.arg_weaponry.weapon.blockdestruction;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Server thread counters of successful block impacts.
 *
 * <p>Counters are keyed by dimension, exact packed block position and weapon item id, so different positions, dimensions
 * and weapons never share a count. A counter also remembers the block id it started on: if the block is replaced without
 * the block update hook having run yet, the next hit starts at one again. Positions are bounded and the least recently used
 * position is evicted once the cap is exceeded.</p>
 *
 * <p>Pure Java so counter isolation and cleanup are covered by headless tests.</p>
 */
public final class BlockDestructionCounters {

    private final int maxPositions;
    private final LinkedHashMap<PositionKey, Map<String, Counter>> byPosition =
            new LinkedHashMap<>(64, 0.75F, true);

    /**
     * @param maxPositions maximum distinct block positions retained across all dimensions
     */
    public BlockDestructionCounters(int maxPositions) {
        this.maxPositions = Math.max(1, maxPositions);
    }

    /** One dimension plus one packed block position. */
    public record PositionKey(String dimension, long position) {
    }

    /** One weapon's count on one block position. */
    public record Counter(String blockId, int hits, long lastHitGameTime) {
    }

    /**
     * Records one successful hit.
     *
     * @param dimension     the dimension id, for example {@code minecraft:overworld}
     * @param position      packed {@code BlockPos.asLong()}
     * @param weaponId      the weapon item id
     * @param blockId       the hit block registry id
     * @param gameTime      current game time
     * @return the new accumulated hit count for this position and weapon
     */
    public int increment(String dimension, long position, String weaponId, String blockId, long gameTime) {
        if (dimension == null || weaponId == null || blockId == null) {
            return 0;
        }
        PositionKey key = new PositionKey(dimension, position);
        Map<String, Counter> bucket = byPosition.computeIfAbsent(key, ignored -> new LinkedHashMap<>());
        Counter previous = bucket.get(weaponId);
        int hits = previous != null && blockId.equals(previous.blockId()) ? previous.hits() + 1 : 1;
        bucket.put(weaponId, new Counter(blockId, hits, gameTime));
        trimToMaximum();
        return hits;
    }

    /**
     * Removes every weapon counter at one block position.
     *
     * @param dimension the dimension id
     * @param position  packed {@code BlockPos.asLong()}
     * @return whether anything was removed
     */
    public boolean clearPosition(String dimension, long position) {
        return dimension != null && byPosition.remove(new PositionKey(dimension, position)) != null;
    }

    /** Drops every counter; used on server stop and for diagnostics. */
    public void clearAll() {
        byPosition.clear();
    }

    /**
     * @param dimension the dimension id
     * @param position  packed position
     * @param weaponId  weapon item id
     * @return the current count, or {@code 0}
     */
    public int hits(String dimension, long position, String weaponId) {
        Map<String, Counter> bucket = byPosition.get(new PositionKey(dimension, position));
        Counter counter = bucket == null ? null : bucket.get(weaponId);
        return counter == null ? 0 : counter.hits();
    }

    /** @return the number of distinct positions currently tracked. */
    public int positionCount() {
        return byPosition.size();
    }

    /**
     * Removes counters that have not been hit for the configured lifetime.
     *
     * @param gameTime current game time
     * @param ttlTicks maximum untouched age
     */
    public void cleanup(long gameTime, long ttlTicks) {
        if (ttlTicks <= 0L || byPosition.isEmpty()) {
            return;
        }
        Iterator<Map.Entry<PositionKey, Map<String, Counter>>> positions = byPosition.entrySet().iterator();
        while (positions.hasNext()) {
            Map<String, Counter> bucket = positions.next().getValue();
            bucket.values().removeIf(counter -> gameTime - counter.lastHitGameTime() >= ttlTicks);
            if (bucket.isEmpty()) {
                positions.remove();
            }
        }
    }

    private void trimToMaximum() {
        while (byPosition.size() > maxPositions) {
            Iterator<PositionKey> iterator = byPosition.keySet().iterator();
            if (!iterator.hasNext()) {
                return;
            }
            iterator.next();
            iterator.remove();
        }
    }
}
