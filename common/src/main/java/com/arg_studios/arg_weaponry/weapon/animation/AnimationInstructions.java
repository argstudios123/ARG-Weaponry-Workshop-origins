package com.arg_studios.arg_weaponry.weapon.animation;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Reads the text of a Blockbench {@code timeline} keyframe - an "instruction keyframe" - as data, never as code.
 *
 * <h2>Supported instructions</h2>
 * <p>A timeline keyframe in a Bedrock animation may hold anything: Molang expressions, Bedrock commands, notes. This
 * engine runs none of that. It accepts three instructions, listed by {@link #supported()}, and nothing else:</p>
 * <ul>
 *     <li>{@code noop} - a pure marker: reached and logged, does nothing. Also the reading of an empty keyframe.</li>
 *     <li>{@code sound <namespace:path> [volume] [pitch]} - plays a sound, exactly like a {@code sound_effects}
 *     keyframe, with the same optional volume (default 1.0) and pitch (default 1.0).</li>
 *     <li>{@code particle <namespace:path> [locator]} - spawns a particle, exactly like a {@code particle_effects}
 *     keyframe, with an optional locator bone name.</li>
 * </ul>
 *
 * <p>Any other instruction is reported as unsupported and skipped: it is never evaluated, never passed to a command
 * dispatcher and never used to run anything from a pack file. Tokens after a {@code #} are treated as a comment.</p>
 */
public final class AnimationInstructions {

    /** The instruction that is reached and does nothing. */
    public static final String NOOP = "noop";

    /** The instruction that plays a sound: {@code sound <id> [volume] [pitch]}. */
    public static final String SOUND = "sound";

    /** The instruction that spawns a particle: {@code particle <id> [locator]}. */
    public static final String PARTICLE = "particle";

    private static final List<String> SUPPORTED = List.of(NOOP, SOUND, PARTICLE);

    private AnimationInstructions() {
    }

    /** @return the supported instruction names, lower case, in the order they are documented. */
    public static List<String> supported() {
        return SUPPORTED;
    }

    /**
     * @param instruction the parsed instruction
     * @return {@code true} when this engine can run it
     */
    public static boolean isSupported(Instruction instruction) {
        return instruction != null && SUPPORTED.contains(instruction.name());
    }

    /**
     * Parses one timeline keyframe's text.
     *
     * @param text the authored text, may be {@code null}
     * @return the parsed instruction; never {@code null}, with an empty name when the text holds no instruction
     */
    public static Instruction parse(String text) {
        if (text == null) {
            return new Instruction("", List.of());
        }
        String line = text;
        int comment = line.indexOf('#');
        if (comment >= 0) {
            line = line.substring(0, comment);
        }
        String[] tokens = line.trim().split("\\s+");
        List<String> arguments = new ArrayList<>();
        String name = "";
        for (String token : tokens) {
            if (token.isEmpty()) {
                continue;
            }
            if (name.isEmpty()) {
                name = token.toLowerCase(Locale.ROOT);
            } else {
                arguments.add(token);
            }
        }
        return new Instruction(name, List.copyOf(arguments));
    }

    /**
     * One parsed instruction keyframe.
     *
     * @param name      the instruction name in lower case, or an empty string for an empty keyframe
     * @param arguments the whitespace separated arguments as written
     */
    public record Instruction(String name, List<String> arguments) {

        public Instruction {
            name = name == null ? "" : name;
            arguments = arguments == null ? List.of() : List.copyOf(arguments);
        }

        /** @return {@code true} when the keyframe holds no instruction at all. */
        public boolean isEmpty() {
            return name.isEmpty();
        }

        /**
         * @param index the argument position
         * @return the argument, or {@code null} when the keyframe does not carry that many
         */
        public String argument(int index) {
            return index >= 0 && index < arguments.size() ? arguments.get(index) : null;
        }
    }
}
