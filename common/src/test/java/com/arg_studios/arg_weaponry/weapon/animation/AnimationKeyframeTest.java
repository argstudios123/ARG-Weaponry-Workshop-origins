package com.arg_studios.arg_weaponry.weapon.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.audio.AnimationSoundRelay;
import com.arg_studios.arg_weaponry.weapon.ResourceId;

/**
 * The Blockbench effect keyframes: {@code sound_effects}, {@code particle_effects} and {@code timeline}.
 *
 * <p>Everything here is pure - a JSON document, an animation controller and a recording listener - so the rules are
 * verified without a game: parsing with and without the optional fields, the moment a cue fires, loops, a keyframe on
 * the last frame, a clip that is stopped or faded out, and an animation whose name appears nowhere in the code.</p>
 */
class AnimationKeyframeTest {

    private static final double TICK = 0.05;

    /** A name no code in the mod knows: the keyframes must work in it exactly like in any other animation. */
    private static final String UNKNOWN_NAME = "anim.model.clip_invented_for_this_test";

    private Recording lastListener;

    @AfterEach
    void cleanUp() {
        AnimationKeyframes.listen(null);
        AnimationSoundRelay.resetBudgets();
    }

    // --- parsing ---

    @Test
    void parserReadsSoundParticleAndInstructionKeyframes() throws Exception {
        BedrockAnimation animation = parse("""
                {
                  "format_version": "1.8.0",
                  "animations": {
                    "%s": {
                      "animation_length": 1.0,
                      "loop": true,
                      "bones": { "base": { "rotation": [0, 0, 0] } },
                      "sound_effects": {
                        "0.5": { "effect": "arg_pack:item.weapon.test_click", "volume": 0.8, "pitch": 1.2 },
                        "0.0": { "effect": "arg_pack:item.weapon.test_start" }
                      },
                      "particle_effects": {
                        "0.25": { "effect": "arg_pack:test_smoke", "locator": "muzzle",
                                  "pre_effect_script": "variable.x = 1;", "bind_to_actor": true }
                      },
                      "timeline": {
                        "0.75": "sound arg_pack:item.weapon.test_timeline",
                        "0.9": { "script": "noop" }
                      }
                    }
                  }
                }
                """.formatted(UNKNOWN_NAME)).animation(UNKNOWN_NAME);

        assertNotNull(animation);
        assertEquals(2, animation.soundCues().size());
        assertEquals(0.0, animation.soundCues().get(0).timeSeconds());
        assertEquals("arg_pack:item.weapon.test_start", animation.soundCues().get(0).effect().asString());
        assertEquals(1.0F, animation.soundCues().get(0).volume());
        assertEquals(1.0F, animation.soundCues().get(0).pitch());
        assertEquals(0.5, animation.soundCues().get(1).timeSeconds());
        assertEquals(0.8F, animation.soundCues().get(1).volume());
        assertEquals(1.2F, animation.soundCues().get(1).pitch());

        assertEquals(1, animation.particleCues().size());
        AnimationKeyframe.Particle particle = animation.particleCues().get(0);
        assertEquals(0.25, particle.timeSeconds());
        assertEquals("arg_pack:test_smoke", particle.effect().asString());
        assertEquals("muzzle", particle.locator());
        assertEquals("variable.x = 1;", particle.script());

        assertEquals(2, animation.instructionCues().size());
        assertEquals(0.75, animation.instructionCues().get(0).timeSeconds());
        assertEquals("sound arg_pack:item.weapon.test_timeline", animation.instructionCues().get(0).text());
        assertEquals("noop", animation.instructionCues().get(1).text());
        assertTrue(animation.hasKeyframes());
    }

    @Test
    void anAnimationWithoutKeyframesCarriesNoneAndIsUnchanged() throws Exception {
        BedrockAnimation animation = parse("""
                {
                  "format_version": "1.8.0",
                  "animations": {
                    "%s": { "animation_length": 0.5, "loop": false, "bones": {} }
                  }
                }
                """.formatted(UNKNOWN_NAME)).animation(UNKNOWN_NAME);

        assertNotNull(animation);
        assertTrue(animation.soundCues().isEmpty());
        assertTrue(animation.particleCues().isEmpty());
        assertTrue(animation.instructionCues().isEmpty());
        assertFalse(animation.hasKeyframes());

        // The four-argument form the engine and the existing tests use means "no keyframes".
        BedrockAnimation plain = new BedrockAnimation("anim.model.plain", 0.25, LoopMode.ONCE, Map.of());
        assertFalse(plain.hasKeyframes());
    }

    @Test
    void malformedKeyframeEntriesAreReportedAndSkippedWhileTheAnimationStaysUsable() throws Exception {
        ValidationReport report = new ValidationReport();
        AnimationFile file = BedrockAnimationParser.parse("arg_default_pack",
                new ResourceId("arg_pack", "keyframes"), "keyframes.animation.json", JsoncReader.parse("""
                        {
                          "format_version": "1.8.0",
                          "animations": {
                            "anim.model.broken": {
                              "animation_length": 1.0,
                              "bones": {},
                              "sound_effects": {
                                "-1.0": { "effect": "arg_pack:negative" },
                                "0.5": { "effect": "not a valid id" },
                                "0.75": "plain string"
                              },
                              "particle_effects": { "0.5": { "locator": "muzzle" } },
                              "timeline": { "0.5": 42 }
                            }
                          }
                        }
                        """).getAsJsonObject(), report);

        BedrockAnimation animation = file.animation("anim.model.broken");
        assertNotNull(animation, "the animation itself must stay usable");
        assertTrue(animation.soundCues().isEmpty());
        assertTrue(animation.particleCues().isEmpty());
        assertTrue(animation.instructionCues().isEmpty());
        assertTrue(report.diagnostics().size() > 0, "the malformed keyframes must be reported");
    }

    // --- playback: the moment a cue fires ---

    @Test
    void everyKindOfKeyframeFiresWhenItsAnimationReachesIt() {
        BedrockAnimation clip = clipWithKeyframes(LoopMode.ONCE, 1.0);
        WeaponAnimationController controller = new WeaponAnimationController();
        assertTrue(controller.play(clip));

        tickThrough(controller, 1.0);

        assertEquals(List.of("sound@0.0", "particle@0.0", "instruction@0.0", "sound@0.5", "particle@0.5",
                "instruction@0.5", "sound@1.0", "particle@1.0", "instruction@1.0"), lastListener.events);
    }

    @Test
    void aLoopingAnimationFiresEachKeyframeOncePerLoop() {
        BedrockAnimation clip = clipWithKeyframes(LoopMode.LOOP, 0.4);
        WeaponAnimationController controller = new WeaponAnimationController();
        assertTrue(controller.play(clip));

        tickThrough(controller, 1.1);

        long soundsAtHalf = lastListener.events.stream().filter(event -> event.equals("sound@0.2")).count();
        assertEquals(3, soundsAtHalf, "a 1.1 s playback of a 0.4 s loop reaches 0.2 s three times");
        long soundsAtZero = lastListener.events.stream().filter(event -> event.equals("sound@0.0")).count();
        assertEquals(3, soundsAtZero, "the keyframe at 0.0 fires at the start and on each of the two wraps");
    }

    @Test
    void aKeyframeOnTheLastFrameOfAOneShotFiresOnceAndNeverAgain() {
        BedrockAnimation clip = clipWithKeyframes(LoopMode.ONCE, 0.2);
        WeaponAnimationController controller = new WeaponAnimationController();
        assertTrue(controller.play(clip));

        tickThrough(controller, 1.0);

        assertEquals(1, lastListener.events.stream().filter(event -> event.equals("sound@0.2")).count());
        assertEquals(1, lastListener.events.stream().filter(event -> event.equals("particle@0.2")).count());
        assertEquals(1, lastListener.events.stream().filter(event -> event.equals("instruction@0.2")).count());
        assertTrue(controller.isFinished());
    }

    @Test
    void aStoppedAnimationFiresNothingMore() {
        BedrockAnimation clip = clipWithKeyframes(LoopMode.ONCE, 1.0);
        WeaponAnimationController controller = new WeaponAnimationController();
        assertTrue(controller.play(clip));

        tickThrough(controller, 0.1);
        controller.stop();
        tickThrough(controller, 1.0);

        assertEquals(List.of("sound@0.0", "particle@0.0", "instruction@0.0"), lastListener.events);
    }

    @Test
    void aPausedAnimationFiresNothingMoreUntilItResumes() {
        BedrockAnimation clip = clipWithKeyframes(LoopMode.ONCE, 1.0);
        WeaponAnimationController controller = new WeaponAnimationController();
        assertTrue(controller.play(clip));

        tickThrough(controller, 0.1);
        controller.pause();
        tickThrough(controller, 0.6);
        assertEquals(List.of("sound@0.0", "particle@0.0", "instruction@0.0"), lastListener.events);

        controller.resume();
        tickThrough(controller, 0.5);
        assertEquals(6, lastListener.events.size(), "the keyframe at 0.5 s fires once playback continues");
    }

    @Test
    void anAnimationThatIsNeverPlayedFiresNothing() {
        clipWithKeyframes(LoopMode.LOOP, 1.0);
        assertTrue(lastListener.events.isEmpty(), "building a clip is not playing it");
    }

    @Test
    void anAdvanceCoveringAWholeLoopFiresEveryKeyframeExactlyOnce() {
        BedrockAnimation clip = clipWithKeyframes(LoopMode.LOOP, 0.4);
        WeaponAnimationController controller = new WeaponAnimationController();
        assertTrue(controller.play(clip));

        controller.tick(3.0);

        // One tick covers three loops: every cue is reached once, in time order within each kind.
        assertEquals(9, lastListener.events.size());
        assertEquals(List.of("sound@0.0", "sound@0.2", "sound@0.4", "particle@0.0", "particle@0.2", "particle@0.4",
                "instruction@0.0", "instruction@0.2", "instruction@0.4"), lastListener.events);
    }

    @Test
    void keyframesWorkInAnAnimationWhoseNameNothingInTheCodeKnows() {
        BedrockAnimation clip = clipWithKeyframes(LoopMode.ONCE, 0.2, UNKNOWN_NAME);
        WeaponAnimationController controller = new WeaponAnimationController();
        assertTrue(controller.play(clip));

        tickThrough(controller, 0.3);

        assertEquals(UNKNOWN_NAME, clip.name());
        assertTrue(lastListener.events.contains("sound@0.2"));
        assertTrue(lastListener.events.contains("particle@0.2"));
        assertTrue(lastListener.events.contains("instruction@0.2"));
    }

    // --- instruction keyframes: what is supported, and what is only reported ---

    @Test
    void onlyTheDocumentedInstructionsAreSupported() {
        assertEquals(List.of("noop", "sound", "particle"), AnimationInstructions.supported());

        assertTrue(AnimationInstructions.isSupported(AnimationInstructions.parse("noop")));
        assertTrue(AnimationInstructions.isSupported(AnimationInstructions.parse("sound arg_pack:test 1 1")));
        assertTrue(AnimationInstructions.isSupported(AnimationInstructions.parse("PARTICLE arg_pack:smoke muzzle")));

        // Anything else - a Molang expression, a Bedrock command, a shell-looking line - is data, never code.
        assertFalse(AnimationInstructions.isSupported(AnimationInstructions.parse("variable.x = 1;")));
        assertFalse(AnimationInstructions.isSupported(AnimationInstructions.parse("/kill @e")));
        assertFalse(AnimationInstructions.isSupported(AnimationInstructions.parse("summon minecraft:tnt ~ ~ ~")));
        assertTrue(AnimationInstructions.parse("").isEmpty());
    }

    @Test
    void anInstructionKeyframeIsParsedIntoAnActionAndItsArguments() {
        AnimationInstructions.Instruction sound = AnimationInstructions.parse("sound arg_pack:test 0.5 1.4 # a note");
        assertEquals("sound", sound.name());
        assertEquals(List.of("arg_pack:test", "0.5", "1.4"), sound.arguments());
        assertEquals("arg_pack:test", sound.argument(0));
        assertEquals("1.4", sound.argument(2));
        assertEquals(null, sound.argument(3));

        AnimationInstructions.Instruction particle = AnimationInstructions.parse("particle arg_pack:smoke muzzle");
        assertEquals("particle", particle.name());
        assertEquals("muzzle", particle.argument(1));
    }

    // --- the relay: what the server accepts ---

    @Test
    void theRelayClampsWhatItAcceptsAndBudgetsEachSender() {
        assertEquals(2.0F, AnimationSoundRelay.volume(9.0F));
        assertEquals(0.0F, AnimationSoundRelay.volume(-1.0F));
        assertEquals(1.0F, AnimationSoundRelay.volume(Float.NaN));
        assertEquals(2.0F, AnimationSoundRelay.pitch(9.0F));
        assertEquals(0.5F, AnimationSoundRelay.pitch(0.01F));
        assertEquals(1.0F, AnimationSoundRelay.pitch(Float.NaN));

        UUID sender = UUID.randomUUID();
        for (int index = 0; index < AnimationSoundRelay.MAX_PER_SECOND; index++) {
            assertTrue(AnimationSoundRelay.takeBudget(sender, +index));
        }
        assertFalse(AnimationSoundRelay.takeBudget(sender, 500L), "the budget is spent for this second");
        assertTrue(AnimationSoundRelay.takeBudget(sender, 1_500L), "a new second refills it");
        assertTrue(AnimationSoundRelay.takeBudget(UUID.randomUUID(), 500L),
                "another sender has its own budget");
    }

    // --- helpers ---

    /** Parses one document with the real parser, exactly as a content pack is parsed. */
    private static AnimationFile parse(String document) throws Exception {
        return BedrockAnimationParser.parse("arg_default_pack", new ResourceId("arg_pack", "keyframes"),
                "keyframes.animation.json", JsoncReader.parse(document).getAsJsonObject(), new ValidationReport());
    }

    /**
     * Builds an animation with one keyframe of every kind at 0.0, at half its length and at its length, and installs a
     * recording listener.
     */
    private BedrockAnimation clipWithKeyframes(LoopMode loopMode, double length) {
        return clipWithKeyframes(loopMode, length, UNKNOWN_NAME);
    }

    private BedrockAnimation clipWithKeyframes(LoopMode loopMode, double length, String name) {
        lastListener = new Recording();
        AnimationKeyframes.listen(lastListener);
        ResourceId sound = ResourceId.tryParse("arg_pack:item.weapon.test_keyframe").id();
        ResourceId particle = ResourceId.tryParse("arg_pack:test_keyframe").id();
        List<AnimationKeyframe.Sound> sounds = new ArrayList<>();
        List<AnimationKeyframe.Particle> particles = new ArrayList<>();
        List<AnimationKeyframe.Instruction> instructions = new ArrayList<>();
        for (double time : new double[] {0.0, length / 2.0, length}) {
            sounds.add(new AnimationKeyframe.Sound(time, sound, 1.0F, 1.0F));
            particles.add(new AnimationKeyframe.Particle(time, particle, "muzzle", ""));
            instructions.add(new AnimationKeyframe.Instruction(time, "noop"));
        }
        return new BedrockAnimation(name, length, loopMode, Map.of(), sounds, particles, instructions);
    }

    private static void tickThrough(WeaponAnimationController controller, double seconds) {
        int ticks = (int) Math.round(seconds / TICK);
        for (int index = 0; index < ticks; index++) {
            controller.tick(TICK);
        }
    }

    /** Records what the keyframe sink reports, as {@code kind@time}. */
    private static final class Recording implements AnimationKeyframes.Listener {

        private final List<String> events = new ArrayList<>();

        @Override
        public void onSound(BedrockAnimation animation, AnimationKeyframe.Sound cue) {
            events.add("sound@" + cue.timeSeconds());
        }

        @Override
        public void onParticle(BedrockAnimation animation, AnimationKeyframe.Particle cue) {
            events.add("particle@" + cue.timeSeconds());
        }

        @Override
        public void onInstruction(BedrockAnimation animation, AnimationKeyframe.Instruction cue) {
            events.add("instruction@" + cue.timeSeconds());
        }
    }
}
