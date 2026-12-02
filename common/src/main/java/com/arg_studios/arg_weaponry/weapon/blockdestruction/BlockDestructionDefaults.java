package com.arg_studios.arg_weaponry.weapon.blockdestruction;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Java-side defaults of the Block Destruction feature.
 *
 * <p>These are the values a weapon receives when it has no {@code block_destruction} entry, and the values every
 * omitted property inherits when an entry is partial. Explicitly supplied JSON arrays replace the corresponding default
 * array completely; they are never merged element by element.</p>
 *
 * <p>There is deliberately <strong>no default global threshold</strong>. The defaults use the three explicit block rules
 * below, not a global fallback.</p>
 */
public final class BlockDestructionDefaults {

    /** Whether the feature is active when a {@code block_destruction} entry omits {@code enabled}. */
    public static final boolean ENABLED = true;

    /** Global {@code destroy_after_shots} default; absent by design. */
    public static final Integer GLOBAL_SHOTS = null;

    /** Default individual block rules. */
    public static final Map<String, Integer> SINGLE_BLOCKS = Map.of("minecraft:glass", 5);

    /** Default ordered tag rules. */
    public static final List<BlockDestructionConfig.TagRule> TAG_BLOCKS = List.of(
            new BlockDestructionConfig.TagRule("minecraft:planks", 30),
            new BlockDestructionConfig.TagRule("minecraft:logs", 60));

    /** Default individual exclusions. */
    public static final Set<String> EXCLUDED_BLOCKS = Set.of(
            "minecraft:bedrock", "minecraft:barrier", "minecraft:command_block");

    /** Default tag exclusions. */
    public static final List<String> EXCLUDED_TAGS = List.of("minecraft:unbreakable");

    /** The smallest accepted {@code destroy_after_shots}; zero/negative would destroy on a non-impact. */
    public static final int MIN_SHOTS = 1;

    /** Maximum number of distinct block positions whose counters are retained. */
    public static final int MAX_TRACKED_POSITIONS = 4096;

    /** A counter untouched for this many game ticks is discarded. */
    public static final long COUNTER_TTL_TICKS = 6_000L;

    /** How often the server tick sweeps stale counters. */
    public static final long CLEANUP_INTERVAL_TICKS = 200L;

    private BlockDestructionDefaults() {
    }

    /**
     * @return a fresh, immutable default configuration; never {@code null}
     */
    public static BlockDestructionConfig defaults() {
        return new BlockDestructionConfig(ENABLED, GLOBAL_SHOTS, SINGLE_BLOCKS, TAG_BLOCKS, EXCLUDED_BLOCKS,
                EXCLUDED_TAGS);
    }
}
