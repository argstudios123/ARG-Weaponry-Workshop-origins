package com.arg_studios.arg_weaponry.client.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.arg_studios.arg_weaponry.client.render.WeaponDisplayCache;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.pack.ContentPackSource;
import com.arg_studios.arg_weaponry.pack.PackMetadata;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.arg_studios.arg_weaponry.weapon.WeaponType;
import com.arg_studios.arg_weaponry.weapon.animation.AnimationBlendSettings;
import com.arg_studios.arg_weaponry.weapon.animation.LocomotionIntent;
import com.arg_studios.arg_weaponry.weapon.animation.LocomotionState;
import com.arg_studios.arg_weaponry.weapon.animation.MovementLayer;
import com.arg_studios.arg_weaponry.weapon.animation.MovementState;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponAnimationCache;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;

/**
 * The {@link AnimationBlendSettings} switches, measured on the composed pose a renderer would draw - frame by frame, so a
 * forbidden contribution cannot hide in an entry cross-fade, a suppression cross-fade or a stale transition weight.
 *
 * <h2>Why every frame</h2>
 * <p>Every clip names itself through one root {@code y}, so "which animation is on screen" is a number:
 * idle {@code 0}, reload {@code 1}, {@code run_start} {@code 2}, run {@code 3}, inspect {@code 4}, walk {@code 5},
 * {@code run_end} {@code 6}, {@code off_ground} {@code 7}, {@code off_ground_sprinting} {@code 8}, draw {@code 9},
 * {@code land} {@code 11}, fire {@code 12}. A contribution that must not appear is therefore a value that must never be
 * sampled - not merely a value that is small once the action has settled. A cross-fade <em>from</em> a forbidden pose is a
 * contribution too: the setting is read as "that animation is not part of this action", not as "that animation is removed
 * after a while".
 */
class WeaponViewControllerBlendSettingsIsolationTest {

    private static final String NS = "testpack";
    private static final WeaponViewController.Owner OWNER = new WeaponViewController.Owner(3, "testpack:test_weapon");
    private static final double TICK = 0.05;

    /** Frames sampled per client tick; a contribution of one frame is caught as well as one of ten. */
    private static final int FRAMES = 5;

    private static final float IDLE = 0.0F;
    private static final float RELOAD = 1.0F;
    private static final float RUN_START = 2.0F;
    private static final float RUN = 3.0F;
    private static final float INSPECT = 4.0F;
    private static final float WALK = 5.0F;

    /** The sprint pose: the run loop mixed with the directional walk, because WALKING_WITH_SPRINTING contributes it. */
    private static final float SPRINT = AnimationBlendSettings.WALKING_WITH_SPRINTING
            ? RUN + (WALK - RUN) * (float) MovementLayer.RUN_STATE_WALK_SHARE : RUN;
    private static final float RUN_END = 6.0F;
    private static final float OFF_GROUND = 7.0F;
    private static final float OFF_GROUND_SPRINTING = 8.0F;
    private static final float DRAW = 9.0F;
    private static final float LAND = 11.0F;
    private static final float FIRE = 12.0F;

    @TempDir
    Path root;

    private ContentPack pack;
    private WeaponDefinition definition;

    @BeforeEach
    void setUp() throws Exception {
        WeaponDisplayCache.instance().clear();
        WeaponAnimationCache.instance().clear();
        write("assets/" + NS + "/display/test/weapon.json", """
                { "animations": "testpack:test/anim", "model": "testpack:test/model", "texture": "testpack:test/texture" }
                """);
        write("assets/" + NS + "/animations/test/anim.animation.json", animations());
        pack = new ContentPack(NS, ContentPackSource.BUNDLED,
                new PackMetadata(null, null, null, NS, null, null), root, List.of(NS));
        definition = definition();
    }

    @Test
    void anInspectionWhileSprintingShowsOnlyTheInspectPoseAndTheDirectionalWalk() {
        assertFalse(AnimationBlendSettings.INSPECT_WITH_SPRINTING, "the switch this test is about");
        WeaponViewController controller = activated();
        runToRunning(controller);
        assertTrue(controller.playInspect(pack, definition, "anim.test.inspect", 4.0));

        // The intentional movement contribution: INSPECT_WITH_SPRINTING = false forbids the run under the inspection, and the
        // grounded inspection renders the directional walk in its place, so the composed root is the inspect pose plus that
        // walk - and nothing else. The entry starts on the pose that is on screen (the sprint, which already carries the
        // walk) and travels up to walk + inspect: the run is never *composed* underneath, so the settled pose is exact and
        // the value never leaves the span between the two.
        List<Double> samples = sample(controller, sprinting(false), 20);
        assertWithin(samples, SPRINT, INSPECT + WALK,
                "the sprint inspection's entry stays between the pose on screen and walk + inspect");
        assertNonDecreasing(samples, "the entry rises monotonically into the inspection pose");
        assertSettlesOn(samples, INSPECT + WALK, "and it settles on the inspect pose plus the licensed walk");
        // The sampled frame is the first frame *after* a tick, so it has already started to rise; what identifies the fade
        // source is that it is still on the sprint side of the halfway point rather than near the settled pose.
        assertTrue(samples.get(0) < (SPRINT + INSPECT + WALK) / 2.0,
                "the hand-off starts on the pose that was on screen instead of jumping to the clip (" + samples.get(0) + ")");
        assertOnly(samples.subList(samples.size() - 4, samples.size()), INSPECT + WALK,
                "and once the entry is over the run contributes nothing at all");
    }

    @Test
    void anInspectionWhileSprintJumpingShowsOnlyTheInspectPose() {
        assertFalse(AnimationBlendSettings.INSPECT_WITH_JUMPING, "the switch this test is about");
        WeaponViewController controller = activated();
        runToRunning(controller);
        jump(controller, sprinting(true), 6);
        assertTrue(controller.playInspect(pack, definition, "anim.test.inspect", 4.0));

        // INSPECT_WITH_JUMPING = false: the airborne pose is never *composed* under the inspection. It is the pose the entry
        // starts from - the weapon travels out of it into the clip instead of snapping onto it - so the first frames descend
        // from the sprint-jump pose (8) to the inspect pose (4) and every frame after the entry is the clip alone.
        List<Double> samples = sample(controller, sprinting(true), 20);
        assertWithin(samples, INSPECT, OFF_GROUND_SPRINTING,
                "the entry may only travel between the airborne pose and the inspect pose");
        assertNonIncreasing(samples, "the entry descends monotonically into the clip");
        assertOnly(samples.subList(samples.size() - 8, samples.size()), INSPECT,
                "and once the entry is over no airborne contribution is left");

        // Through the landing, still inspecting: the only movement an inspection may compose is the directional walk (5), and
        // a sprinting player's grounded inspection renders it - so the composed root may rise to 4 + 5 = 9 as that walk fades
        // in, and never above it. An airborne (8) or landing (11) contribution would take the same frames to 12 or 15, so the
        // upper bound is what proves they are absent.
        samples = sample(controller, sprinting(false), 20);
        assertWithin(samples, INSPECT, INSPECT + WALK,
                "neither the airborne pose nor the landing reaction may join the inspection");
        assertSettlesOn(samples, INSPECT + WALK, "the licensed walk is what the inspection settles on");
    }

    @Test
    void aReloadStartedWhileAirborneShowsOnlyTheReloadPose() {
        assertFalse(AnimationBlendSettings.RELOADING_WITH_JUMPING, "the switch this test is about");
        WeaponViewController controller = activated();
        walk(controller);
        jump(controller, walking(true), 6);
        assertTrue(controller.playReload(pack, definition, "anim.test.reload", 2.0, 0.15));

        // RELOADING_WITH_JUMPING = false: the airborne pose is never *composed* under the reload. It is the pose the entry
        // starts from, so the first frames travel out of it down to the reload pose (1), and every frame after the entry is
        // the clip alone.
        List<Double> samples = sample(controller, walking(true), 20);
        assertWithin(samples, RELOAD, OFF_GROUND, "the entry may only travel between the airborne pose and the reload pose");
        assertNonIncreasing(samples, "the entry descends monotonically into the clip");
        assertOnly(samples.subList(samples.size() - 8, samples.size()), RELOAD,
                "and once the entry is over no airborne contribution is left");

        // After the landing the walk is live again and RELOADING_WITH_WALKING = true composes it, so the composed root may
        // rise to 1 + 5 = 6 - and never above it. An airborne (7), sprinting (8) or landing (11) contribution would reach 8,
        // 9 or 12 on the same frames, which is what the upper bound rules out.
        samples = sample(controller, walking(false), 20);
        assertWithin(samples, RELOAD, RELOAD + WALK, "no airborne or landing pose may join the reload");
        assertSettlesOn(samples, RELOAD + WALK, "the licensed walk is what the reload settles on");
    }

    @Test
    void aReloadWhileSprintJumpingShowsOnlyTheReloadPose() {
        assertFalse(AnimationBlendSettings.RELOADING_WITH_SPRINTING, "the switch this test is about");
        WeaponViewController controller = activated();
        runToRunning(controller);
        jump(controller, sprinting(true), 6);
        assertTrue(controller.playReload(pack, definition, "anim.test.reload", 2.0, 0.15));

        // The sprint-jump pose is the entry's starting snapshot, never a contribution under the clip.
        List<Double> samples = sample(controller, sprinting(true), 16);
        assertWithin(samples, RELOAD, OFF_GROUND_SPRINTING,
                "RELOADING_WITH_SPRINTING = false: the entry may only travel between the sprint-jump pose and the reload");
        assertNonIncreasing(samples, "the entry descends monotonically into the clip");
        assertOnly(samples.subList(samples.size() - 6, samples.size()), RELOAD,
                "and once the entry is over no sprint-jump contribution is left");

        samples = sample(controller, sprinting(false), 20);
        assertOnly(samples, RELOAD,
                "and neither the airborne pose, the running start nor the run loop may follow the landing");
    }

    @Test
    void aDrawStartedWhileAirborneShowsOnlyTheDrawPose() {
        assertFalse(AnimationBlendSettings.DRAW_WITH_JUMPING, "the switch this test is about");
        WeaponViewController controller = activated();
        runToRunning(controller);
        jump(controller, sprinting(true), 6);
        assertTrue(controller.playEquip(pack, definition, "anim.test.draw", 0.5));

        List<Double> samples = sample(controller, sprinting(true), 16);
        assertOnly(samples, DRAW, "DRAW_WITH_JUMPING = false: no airborne pose under the draw");
    }

    @Test
    void aDrawWhileSprintingOnTheGroundShowsOnlyTheDrawPose() {
        assertFalse(AnimationBlendSettings.DRAW_WITH_RUNNING, "the switch this test is about");
        WeaponViewController controller = activated();
        runToRunning(controller);
        assertTrue(controller.playEquip(pack, definition, "anim.test.draw", 0.5));

        List<Double> samples = sample(controller, sprinting(false), 16);
        assertOnly(samples, DRAW, "DRAW_WITH_RUNNING = false: no running pose under the draw");
    }

    @Test
    void aReloadWhileSprintingOnTheGroundShowsOnlyTheReloadPose() {
        assertFalse(AnimationBlendSettings.RELOADING_WITH_SPRINTING, "the switch this test is about");
        WeaponViewController controller = activated();
        runToRunning(controller);
        assertTrue(controller.playReload(pack, definition, "anim.test.reload", 2.0, 0.15));

        // RELOADING_WITH_SPRINTING = false: no running pose is composed under the reload. The entry starts on the pose that is
        // on screen - the sprint, so the weapon moves instead of jumping - and eases down onto the reload pose; the run's
        // share of that first frame falls to zero within the authored transition.
        List<Double> samples = sample(controller, sprinting(false), 16);
        assertWithin(samples, RELOAD, SPRINT, "the reload's entry spans the pose on screen and the reload pose, nothing else");
        assertNonIncreasing(samples, "the entry eases monotonically down onto the reload pose");
        assertSettlesOn(samples, RELOAD, "and it settles on the reload pose");
        // The sampled frame is the first frame *after* a tick, so it has already travelled a little; what identifies the fade
        // source is that it sits on the sprint side of the halfway point, not on the reload side.
        assertTrue(samples.get(0) > (RELOAD + SPRINT) / 2.0,
                "the entry starts from the pose that was on screen, not from the reload side (" + samples.get(0) + ")");
        assertOnly(samples.subList(samples.size() - 4, samples.size()), RELOAD,
                "and once the entry is over the run contributes nothing at all");
    }

    @Test
    void aReloadInTheAirStaysOnTheReloadPoseThroughADirectionChange() {
        WeaponViewController controller = activated();
        walk(controller);
        jump(controller, walking(true), 6);
        assertTrue(controller.playReload(pack, definition, "anim.test.reload", 2.0, 0.15));

        // A strafe, then a reversal, then a diagonal: the direction weights ramp the whole time, which is exactly when a
        // stale walk/airborne weight would become visible again.
        List<Double> samples = new ArrayList<>();
        samples.addAll(sample(controller, strafe(true), 6));
        samples.addAll(sample(controller, strafeBack(true), 6));
        samples.addAll(sample(controller, diagonal(true), 6));
        // The first frames are the entry's hand-over; what must hold afterwards - through every direction change - is that
        // the reload pose is the only thing composed.
        assertOnly(samples.subList(20, samples.size()), RELOAD,
                "a direction change in the air must not reintroduce the airborne pose");
    }

    @Test
    void anInspectionInterruptedWhileAirborneStaysOnTheInspectPoseUntilItEnds() {
        WeaponViewController controller = activated();
        runToRunning(controller);
        jump(controller, sprinting(true), 6);
        assertTrue(controller.playInspect(pack, definition, "anim.test.inspect", 4.0));
        // The entry hands over from the airborne pose, so it is measured after the authored cross-fade rather than on it.
        assertOnly(sample(controller, sprinting(true), 6).subList(16, 24), INSPECT,
                "the inspection owns the pose in the air once its entry has finished");

        // The server cancels the inspection while the player is still airborne: the cancellation is a release, so the pose
        // must leave the inspect clip - and the airborne pose is allowed again only once no action owns the pose.
        assertTrue(controller.isInspectPlaying());
        controller.finishInspect(pack, definition);
        // The cancellation is an ordinary hold edge while the player is still sprinting through the air, so the release goes
        // through the authored run_end recovery first and the sprint-jump pose resumes afterwards (see
        // WeaponViewControllerAirborneActionExitTest for that hand-over itself). What this test bounds is the *isolation*: no
        // third animation may join the two, and a landing reaction (11) would leave this window immediately.
        List<Double> samples = sample(controller, sprinting(true), 30);
        assertWithin(samples, INSPECT, INSPECT + OFF_GROUND_SPRINTING,
                "the cancelled inspection releases into the airborne sprint, and nothing else with it");
        assertSettlesOn(samples, OFF_GROUND_SPRINTING, "and the airborne sprint pose is what is left");
    }

    @Test
    void aReloadInterruptedWhileAirborneStaysOnTheReloadPoseUntilItEnds() {
        WeaponViewController controller = activated();
        walk(controller);
        jump(controller, walking(true), 6);
        assertTrue(controller.playReload(pack, definition, "anim.test.reload", 2.0, 0.15));
        assertOnly(sample(controller, walking(true), 6).subList(16, 24), RELOAD,
                "the reload owns the pose in the air once its entry has finished");

        assertTrue(controller.cancelAction(pack, definition), "the reload is cancelled");
        List<Double> samples = sample(controller, walking(true), 12);
        assertWithin(samples, RELOAD, RELOAD + OFF_GROUND,
                "the cancelled reload releases into the airborne pose, and nothing else with it");
        assertSettlesOn(samples, OFF_GROUND, "and the airborne pose is what is left");
    }

    @Test
    void anInspectionNeverPicksUpTheRunningEndRecovery() {
        WeaponViewController controller = activated();
        runToRunning(controller);
        assertTrue(controller.playInspect(pack, definition, "anim.test.inspect", 4.0));
        sample(controller, sprinting(false), 6);

        // The player stops: the movement layer's state leaves the run for its run_end recovery. INSPECT_WITH_SPRINTING =
        // false forbids every clip of that sequence under an inspection, and run_end is one of them. A stopped player
        // composes no walk either, so the inspection is the whole pose: 4 here, and 4 + 6 = 10 if run_end leaked.
        List<Double> samples = sample(controller, still(), 20);
        assertOnly(samples, INSPECT, "the run-end recovery is a sprint clip: it must not join the inspection");
    }

    @Test
    void anInspectionNeverPicksUpTheRunningEndRecoveryWhileWalking() {
        WeaponViewController controller = activated();
        runToRunning(controller);
        assertTrue(controller.playInspect(pack, definition, "anim.test.inspect", 4.0));
        sample(controller, sprinting(false), 6);

        // Sprint released but still moving: the same recovery, now with the walk as the live input.
        List<Double> samples = sample(controller, walkingOnly(), 16);
        assertTrue(samples.stream().noneMatch(value -> Math.abs(value - (INSPECT + RUN_END)) < 1.0E-3),
                "run_end must never be composed under the inspection (" + samples + ")");
    }

    @Test
    void anInspectionStartedWhileStandingAfterASprintDoesNotFadeFromTheRun() {
        WeaponViewController controller = activated();
        runToRunning(controller);
        // Stop: the movement layer winds the sprint down and then keeps the run's last pose while standing, so the gait can
        // fade out instead of being cut. INSPECT_WITH_SPRINTING = false must keep even that carry out of the inspection.
        for (int tick = 0; tick < 30 && controller.locomotionTimeline().state() != LocomotionState.STANDING; tick++) {
            sample(controller, still(), 1);
        }
        assertEquals(LocomotionState.STANDING, controller.locomotionTimeline().state(), "the player is standing");

        assertTrue(controller.playInspect(pack, definition, "anim.test.inspect", 4.0));
        List<Double> samples = sample(controller, still(), 8);
        // The entry is a cross-fade from the weapon's own base pose into the inspect pose; what must never appear is the
        // sprint pose the standing layer still carries, which would put the frames at the run's offset instead.
        assertWithin(samples, IDLE, INSPECT, "the inspection never fades in from the sprint pose the layer still carries");
        assertNonDecreasing(samples, "the entry rises monotonically into the inspection pose");
        assertSettlesOn(samples, INSPECT, "and it settles on the inspection pose");
        assertNoneBut(samples, "no sprint clip of any kind may be composed under the inspection",
                INSPECT + RUN_END, INSPECT + RUN, INSPECT + RUN_START);
    }

    @Test
    void aDrawStartedWhileStandingAfterASprintDoesNotFadeFromTheRun() {
        assertFalse(AnimationBlendSettings.DRAW_WITH_RUNNING, "the switch this test is about");
        WeaponViewController controller = activated();
        runToRunning(controller);
        for (int tick = 0; tick < 30 && controller.locomotionTimeline().state() != LocomotionState.STANDING; tick++) {
            sample(controller, still(), 1);
        }
        assertEquals(LocomotionState.STANDING, controller.locomotionTimeline().state(), "the player is standing");

        assertTrue(controller.playEquip(pack, definition, "anim.test.draw", 2.0));
        List<Double> samples = sample(controller, still(), 8);
        assertOnly(samples, DRAW, "the draw does not fade in from the sprint pose the standing layer still carries");
    }

    @Test
    void aSprintToInspectionEntryIsACrossFadeAndNotASnap() {
        assertFalse(AnimationBlendSettings.INSPECT_WITH_SPRINTING, "the switch this test is about");
        WeaponViewController controller = activated();
        runToRunning(controller);
        assertEquals(SPRINT, y(controller), 1.0E-4, "the sprint owns the pose before the inspection");

        assertTrue(controller.playInspect(pack, definition, "anim.test.inspect", 4.0));
        List<Double> samples = sample(controller, sprinting(false), 20);

        // A cross-fade spends several frames between the start and the settled pose; a snap would not.
        long intermediate = samples.stream()
                .filter(value -> value > SPRINT + 0.25 && value < INSPECT + WALK - 0.25)
                .count();
        assertTrue(intermediate >= 3,
                "the entry is a transition, not a snap: expected several intermediate frames (" + intermediate + " in "
                        + samples + ")");
        assertWithin(samples, SPRINT, INSPECT + WALK, "and it stays inside the permitted envelope");
        assertNonDecreasing(samples, "the entry rises monotonically");
        assertSettlesOn(samples, INSPECT + WALK, "and it settles on the inspect pose plus the walk");
    }

    @Test
    void aSprintToReloadEntryIsACrossFadeAndNotASnap() {
        assertFalse(AnimationBlendSettings.RELOADING_WITH_SPRINTING, "the switch this test is about");
        WeaponViewController controller = activated();
        runToRunning(controller);
        assertEquals(SPRINT, y(controller), 1.0E-4, "the sprint owns the pose before the reload");

        assertTrue(controller.playReload(pack, definition, "anim.test.reload", 2.0, 0.15));
        List<Double> samples = sample(controller, sprinting(false), 20);

        long intermediate = samples.stream().filter(value -> value > RELOAD + 0.1 && value < SPRINT - 0.1).count();
        assertTrue(intermediate >= 3,
                "the entry is a transition, not a snap: expected several intermediate frames (" + intermediate + " in "
                        + samples + ")");
        assertWithin(samples, RELOAD, SPRINT, "and it never leaves the span between the pose on screen and the reload pose");
        assertNonIncreasing(samples, "the entry eases monotonically down onto the reload pose");
        assertSettlesOn(samples, RELOAD, "and it settles on the reload pose");
    }

    @Test
    void thePermittedCombinationsStillComposeTheGait() {
        // True settings keep their behaviour: a reload composes the walk, a shot composes the walk.
        assertTrue(AnimationBlendSettings.RELOADING_WITH_WALKING);
        WeaponViewController reloading = activated();
        walk(reloading);
        assertTrue(reloading.playReload(pack, definition, "anim.test.reload", 2.0, 0.15));
        sample(reloading, walking(false), 8);
        assertEquals(RELOAD + WALK, y(reloading), 1.0E-3, "RELOADING_WITH_WALKING = true composes the walk");

        assertTrue(AnimationBlendSettings.FIRING_WITH_WALKING);
        WeaponViewController firing = activated();
        walk(firing);
        assertTrue(firing.playFire(pack, definition, 10));
        sample(firing, walking(false), 4);
        assertEquals(FIRE + WALK, y(firing), 1.0E-3, "FIRING_WITH_WALKING = true composes the walk");
    }

    @Test
    void thePermittedAirborneCombinationsStillComposeTheAirbornePose() {
        // The counterpart of every FALSE case above: a TRUE airborne switch keeps composing the airborne pose under the
        // action, so the enforcement is per category and not a blanket removal.
        assertTrue(AnimationBlendSettings.FIRING_WITH_JUMPING);
        WeaponViewController firing = activated();
        runToRunning(firing);
        jump(firing, sprinting(true), 8);
        assertTrue(firing.playFire(pack, definition, 10));
        sample(firing, sprinting(true), 4);
        assertEquals(FIRE + OFF_GROUND_SPRINTING, y(firing), 1.0E-3,
                "FIRING_WITH_JUMPING = true keeps the sprint-jump pose under the shot");

        assertTrue(AnimationBlendSettings.HOLSTER_WITH_JUMPING);
        WeaponViewController holstering = activated();
        runToRunning(holstering);
        jump(holstering, sprinting(true), 8);
        assertTrue(holstering.playHolster(pack, definition, "anim.test.draw", 2.0));
        sample(holstering, sprinting(true), 4);
        assertEquals(DRAW + OFF_GROUND_SPRINTING, y(holstering), 1.0E-3,
                "HOLSTER_WITH_JUMPING = true keeps the sprint-jump pose under the holster");

        assertTrue(AnimationBlendSettings.DRAW_WITH_WALKING);
        WeaponViewController drawing = activated();
        walk(drawing);
        assertTrue(drawing.playEquip(pack, definition, "anim.test.draw", 2.0));
        sample(drawing, walking(false), 4);
        assertEquals(DRAW + WALK, y(drawing), 1.0E-3, "DRAW_WITH_WALKING = true keeps the walk under the draw");
    }

    // ---------------------------------------------------------------- helpers

    /**
     * Ticks and samples every frame of every tick, returning the composed root of each frame.
     *
     * @param controller the controller to drive
     * @param movement   the movement fed for every tick
     * @param ticks      how many client ticks to run
     * @return the composed root {@code y} of every sampled frame
     */
    private List<Double> sample(WeaponViewController controller, MovementState movement, int ticks) {
        List<Double> samples = new ArrayList<>(ticks * FRAMES);
        for (int tick = 0; tick < ticks; tick++) {
            controller.tick(pack, definition, 10, TICK, movement);
            for (int frame = 0; frame <= FRAMES; frame++) {
                samples.add(y(controller, frame == FRAMES ? 0.999F : frame / (float) FRAMES));
            }
        }
        return samples;
    }

    private static void assertOnly(List<Double> samples, double expected, String message) {
        for (double value : samples) {
            assertEquals(expected, value, 1.0E-3, message + " (sampled " + samples + ")");
        }
        assertFalse(samples.isEmpty(), "nothing was sampled");
    }

    /**
     * Asserts every sample stays inside the window the <em>permitted</em> contributions can produce.
     *
     * <p>This is how a forbidden contribution is proven absent rather than merely small: the clips are authored so that each
     * one's root is unique, so a contribution that must not appear pushes the composed value past the permitted maximum for
     * at least one frame - there is no value a forbidden pose could contribute that hides inside the window.</p>
     *
     * @param samples the sampled composed roots
     * @param min     the lowest value the permitted contributions can produce
     * @param max     the highest value the permitted contributions can produce
     * @param message the assertion message
     */
    private static void assertWithin(List<Double> samples, double min, double max, String message) {
        assertFalse(samples.isEmpty(), "nothing was sampled");
        for (double value : samples) {
            assertTrue(value >= min - 1.0E-3 && value <= max + 1.0E-3,
                    message + " - " + value + " is outside [" + min + ", " + max + "] (sampled " + samples + ")");
        }
    }

    /**
     * Asserts the pose the samples settle on.
     *
     * @param samples the sampled composed roots
     * @param expected the value the last sample must have
     * @param message the assertion message
     */
    /**
     * Asserts the samples never move backwards - the shape of a cross-fade into an action.
     *
     * @param samples the sampled composed roots
     * @param message the assertion message
     */
    private static void assertNonDecreasing(List<Double> samples, String message) {
        for (int index = 1; index < samples.size(); index++) {
            assertTrue(samples.get(index) >= samples.get(index - 1) - 1.0E-3,
                    message + " (frame " + index + " went backwards: " + samples.get(index - 1) + " -> "
                            + samples.get(index) + " in " + samples + ")");
        }
    }

    private static void assertNonIncreasing(List<Double> samples, String message) {
        for (int index = 1; index < samples.size(); index++) {
            assertTrue(samples.get(index) <= samples.get(index - 1) + 1.0E-3,
                    message + " (frame " + index + " went forwards: " + samples.get(index - 1) + " -> "
                            + samples.get(index) + " in " + samples + ")");
        }
    }

    private static void assertSettlesOn(List<Double> samples, double expected, String message) {
        assertFalse(samples.isEmpty(), "nothing was sampled");
        assertEquals(expected, samples.get(samples.size() - 1), 1.0E-3,
                message + " (sampled " + samples + ")");
    }

    /**
     * Asserts that no sample equals any of the given values - the explicit form of "this clip is not on screen".
     *
     * @param samples   the sampled composed roots
     * @param forbidden the values that must never be sampled
     * @param message   the assertion message
     */
    private static void assertNoneBut(List<Double> samples, String message, double... forbidden) {
        for (double value : samples) {
            for (double candidate : forbidden) {
                assertTrue(Math.abs(value - candidate) > 1.0E-3,
                        message + " - the forbidden value " + candidate + " was composed (" + samples + ")");
            }
        }
    }

    private double y(WeaponViewController controller) {
        return y(controller, 0.0F);
    }

    private double y(WeaponViewController controller, float partialTick) {
        WeaponPose pose = controller.poseFor(pack, definition, 10, partialTick);
        assertNotNull(pose, "the controller must compose a pose");
        assertNotNull(pose.bone("base"), "the composed pose must own the root");
        return pose.bone("base").position().y();
    }

    private WeaponViewController activated() {
        WeaponViewController controller = new WeaponViewController();
        controller.activate(OWNER, pack, definition, 10);
        return controller;
    }

    private void runToRunning(WeaponViewController controller) {
        sample(controller, sprinting(false), 40);
        assertEquals(LocomotionState.RUNNING, controller.locomotionTimeline().state(), "the player is sprinting");
    }

    private void walk(WeaponViewController controller) {
        sample(controller, walking(false), 12);
        assertEquals(LocomotionState.WALKING, controller.locomotionTimeline().state(), "the player is walking");
    }

    private void jump(WeaponViewController controller, MovementState airborne, int ticks) {
        sample(controller, airborne, ticks);
        assertTrue(controller.locomotionTimeline().state().isOffGround(), "the player is airborne");
    }

    private static MovementState sprinting(boolean airborne) {
        return MovementState.of(1.0, 0.0, true, airborne,
                new LocomotionIntent(true, true, true, false, false, false, false, true, 1.0), vertical(airborne));
    }

    private static MovementState walking(boolean airborne) {
        return MovementState.of(1.0, 0.0, false, airborne,
                new LocomotionIntent(true, false, true, false, false, false, false, true, 1.0), vertical(airborne));
    }

    /** Strafe right, on the ground or in the air. */
    private static MovementState strafe(boolean airborne) {
        return MovementState.of(0.0, 1.0, false, airborne,
                new LocomotionIntent(true, false, false, false, false, true, false, true, 1.0), vertical(airborne));
    }

    /** Strafe left (a reversal of {@link #strafe}), on the ground or in the air. */
    private static MovementState strafeBack(boolean airborne) {
        return MovementState.of(0.0, -1.0, false, airborne,
                new LocomotionIntent(true, false, false, false, true, false, false, true, 1.0), vertical(airborne));
    }

    /** A diagonal input, which blends two direction clips at once. */
    private static MovementState diagonal(boolean airborne) {
        return MovementState.of(1.0, 1.0, false, airborne,
                new LocomotionIntent(true, false, true, false, false, true, false, true, 1.0), vertical(airborne));
    }

    /** Forward but not sprinting, with the sprint intent gone: the live walk input after a sprint is released. */
    private static MovementState walkingOnly() {
        return walking(false);
    }

    private static MovementState still() {
        return MovementState.STILL;
    }

    private static double vertical(boolean airborne) {
        return airborne ? 0.42 : 0.0;
    }

    private void write(String path, String content) throws Exception {
        Path file = root.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
    }

    private static String animations() {
        return """
                {
                  "format_version": "1.8.0",
                  "animations": {
                    "anim.test.idle": { "loop": true, "animation_length": 2.0,
                      "bones": { "base": { "position": [0, 0, 0] } } },
                    "anim.test.inspect": { "loop": true, "animation_length": 4.0,
                      "bones": { "base": { "position": [0, 4, 0] } } },
                    "anim.test.reload": { "loop": true, "animation_length": 2.0,
                      "bones": { "base": { "position": [0, 1, 0] } } },
                    "anim.test.draw": { "loop": true, "animation_length": 2.0,
                      "bones": { "base": { "position": [0, 9, 0] } } },
                    "anim.test.fire": { "loop": true, "animation_length": 2.0,
                      "bones": { "base": { "position": [0, 12, 0] } } },
                    "anim.model.walk_forward": { "loop": true, "animation_length": 0.7917,
                      "bones": { "base": { "position": [0, 5, 0] } } },
                    "anim.model.run_start": { "loop": true, "animation_length": 0.5,
                      "bones": { "base": { "position": [0, 2, 0] } } },
                    "anim.model.run": { "loop": true, "animation_length": 0.62,
                      "bones": { "base": { "position": [0, 3, 0] } } },
                    "anim.model.run_end": { "loop": true, "animation_length": 0.56,
                      "bones": { "base": { "position": [0, 6, 0] } } },
                    "anim.model.off_ground": { "loop": true, "animation_length": 0.8,
                      "bones": { "base": { "position": [0, 7, 0] } } },
                    "anim.model.off_ground_sprinting": { "loop": true, "animation_length": 0.8,
                      "bones": { "base": { "position": [0, 8, 0] } } },
                    "anim.model.land": { "loop": true, "animation_length": 0.4,
                      "bones": { "base": { "position": [0, 11, 0] } } },
                    "anim.model.sprint_land": { "loop": true, "animation_length": 0.4,
                      "bones": { "base": { "position": [0, 11, 0] } } }
                  }
                }
                """;
    }

    private static WeaponDefinition definition() {
        return new WeaponDefinition(
                new ResourceId(NS, "test/weapon"), new ResourceId(NS, "test_weapon"), "testpack:test_weapon",
                "test_weapon", WeaponType.GUN,
                new ResourceId(NS, "test/weapon"), List.of(), 1.0, null, List.of(), 1, false,
                WeaponDefinition.DEFAULT_TIME_BETWEEN_BURSTS, 600, null, null, null, null,
                new WeaponDefinition.Aiming(true, false, false, 1.5, "linear", "smooth", 1.0, 1.0, null, null),
                List.of(), List.of(), null, Map.of(), Map.of(), null, null,
                List.of(new WeaponDefinition.AnimationSelection("anim.test.idle", 2.0, null)),
                List.of(), List.of(),
                List.of(new WeaponDefinition.AnimationSelection("anim.test.inspect", 4.0, null)),
                List.of(),
                List.of(new WeaponDefinition.AnimationSelection("anim.test.fire", 2.0, null)),
                null, null, null);
    }
}
