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
import com.arg_studios.arg_weaponry.weapon.animation.MovementLayer;
import com.arg_studios.arg_weaponry.weapon.animation.MovementState;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponAnimationCache;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;

/**
 * Locomotion as the renderer sees it: the permitted action/category combinations compose the movement overlay into the
 * action's pose, movement resumes afterwards, it is never counted twice, it survives a weapon switch, and the composed pose
 * stays continuous at several partial ticks per tick.
 *
 * <p>Driven through a real (temporary) content pack, so what is asserted is the pose a caller renders, not a flag.</p>
 */
class WeaponViewControllerLocomotionTest {

    private static final String NAMESPACE = "testpack";
    private static final ResourceId DISPLAY = new ResourceId(NAMESPACE, "test/weapon");
    private static final WeaponViewController.Owner OWNER = new WeaponViewController.Owner(3, "testpack:test_weapon");
    private static final double TICK = 0.05;

    /** The highest root offset any clip in the test pack produces, so a doubled overlay would be visible immediately. */
    private static final double MAX_CLIP_OFFSET = 1.0;

    /** Frames sampled inside one tick, i.e. an 80 fps client. */
    private static final int FRAMES_PER_TICK = 4;

    @TempDir
    Path root;

    private ContentPack pack;
    private WeaponDefinition definition;

    @BeforeEach
    void setUp() throws Exception {
        WeaponDisplayCache.instance().clear();
        WeaponAnimationCache.instance().clear();
        write("assets/" + NAMESPACE + "/display/test/weapon.json", """
                {
                  "animations": "testpack:test/anim",
                  "model": "testpack:test/model",
                  "texture": "testpack:test/texture"
                }
                """);
        write("assets/" + NAMESPACE + "/animations/test/anim.animation.json", """
                {
                  "format_version": "1.8.0",
                  "animations": {
                    "anim.test.idle": {
                      "loop": true,
                      "animation_length": 2.0,
                      "bones": { "base": { "position": [0, 0, 0] } }
                    },
                    "anim.test.reload": {
                      "animation_length": 1.0,
                      "bones": { "base": { "position": [0, 0, 0] } }
                    },
                    "anim.model.walk_forward": {
                      "loop": true,
                      "animation_length": 0.8,
                      "bones": { "base": { "position": {
                        "0.0": [0, 0, 0],
                        "0.4": [0, 1, 0],
                        "0.8": [0, 0, 0]
                      } } }
                    },
                    "anim.model.run_start": {
                      "animation_length": 0.3333,
                      "bones": { "base": { "position": [0, 0.5, 0] } }
                    },
                    "anim.model.run": {
                      "loop": true,
                      "animation_length": 0.62,
                      "bones": { "base": { "position": {
                        "0.0": [0, 0.5, 0],
                        "0.31": [0, 1, 0],
                        "0.62": [0, 0.5, 0]
                      } } }
                    },
                    "anim.model.run_end": {
                      "animation_length": 0.42,
                      "bones": { "base": { "position": {
                        "0.0": [0, 0.5, 0],
                        "0.42": [0, 0, 0]
                      } } }
                    }
                  }
                }
                """);
        pack = new ContentPack(NAMESPACE, ContentPackSource.BUNDLED,
                new PackMetadata(null, null, null, NAMESPACE, null, null), root, List.of(NAMESPACE));
        definition = definition();
    }

    @Test
    void theReloadComposesTheWalkItIsPlayedOver() {
        WeaponViewController controller = activated();
        MovementState walking = new MovementState(1.0, 0.0, false);
        for (int tick = 0; tick < 20; tick++) {
            controller.tick(pack, definition, 10, TICK, walking);
        }
        double walkingPose = rootY(controller, 0.0F);
        assertTrue(walkingPose > 0.2, "the walk overlay owns the root while the player walks (" + walkingPose + ")");

        assertTrue(controller.playReload(pack, definition, "anim.test.reload", 1.0));
        // Ten ticks: twice the fade length, so the overlay is fully settled and is unambiguous.
        List<Double> frames = record(controller, 10, walking);

        // RELOADING_WITH_WALKING is enabled: the walk clip keeps driving the root under the reload's own pose.
        List<Double> settled = frames.subList(frames.size() / 2, frames.size());
        assertTrue(peak(settled) > 0.2,
                "the permitted gait is composed under the reload; settled peak was " + peak(settled));

        // No cut: the hand-off from the visible walk pose still uses the normal cross-fade.
        double largestStep = 0.0;
        for (int index = 1; index < frames.size(); index++) {
            largestStep = Math.max(largestStep, Math.abs(frames.get(index) - frames.get(index - 1)));
        }
        assertTrue(largestStep < 0.25,
                "the hand-off keeps blending instead of being cut; largest step was " + largestStep);

        // The reload is server-authoritative and holds its last frame, so it must still own the pose long after its clip's
        // length: composing the gait must not shorten, restart or end the action.
        for (int tick = 0; tick < 12; tick++) {
            controller.tick(pack, definition, 10, TICK, walking);
        }
        assertTrue(controller.isReloadPlaying(),
                "the action keeps its own window; the gait cannot end it");

        controller.finishReload(pack, definition);
        for (int tick = 0; tick < 6; tick++) {
            controller.tick(pack, definition, 10, TICK, walking);
        }
        assertTrue(rootY(controller, 0.0F) > 0.0,
                "and the movement continues afterwards instead of being forgotten");
    }

    @Test
    void theGaitIsComposedThroughInspectionAndDraw() {
        MovementState walking = new MovementState(1.0, 0.0, false);

        WeaponViewController inspecting = activated();
        for (int tick = 0; tick < 20; tick++) {
            inspecting.tick(pack, definition, 10, TICK, walking);
        }
        assertTrue(inspecting.playInspect(pack, definition, "anim.test.reload", 1.0));
        List<Double> inspectionFrames = record(inspecting, 10, walking);
        assertTrue(inspecting.isInspectPlaying(), "the inspection keeps its own window");
        List<Double> settledInspection = inspectionFrames.subList(inspectionFrames.size() / 2, inspectionFrames.size());
        assertTrue(peak(settledInspection) > 0.2,
                "INSPECT_WITH_WALKING composes the gait underneath the inspection (" + settledInspection + ")");
        inspecting.finishInspect(pack, definition);
        for (int tick = 0; tick < 6; tick++) {
            inspecting.tick(pack, definition, 10, TICK, walking);
        }
        assertTrue(rootY(inspecting, 0.0F) > 0.0, "movement continues after the inspection");

        WeaponViewController drawing = activated();
        for (int tick = 0; tick < 20; tick++) {
            drawing.tick(pack, definition, 10, TICK, walking);
        }
        assertTrue(drawing.playEquip(pack, definition, "anim.test.reload", 1.0));
        List<Double> drawFrames = record(drawing, 10, walking);
        assertTrue(drawing.isEquipPlaying(), "the draw keeps its own window");
        List<Double> settledDraw = drawFrames.subList(drawFrames.size() / 2, drawFrames.size());
        assertTrue(peak(settledDraw) > 0.2,
                "DRAW_WITH_WALKING composes the gait underneath the draw (" + settledDraw + ")");
        drawing.finishEquip(pack, definition);
        for (int tick = 0; tick < 6; tick++) {
            drawing.tick(pack, definition, 10, TICK, walking);
        }
        assertTrue(rootY(drawing, 0.0F) > 0.0, "movement continues after the draw");
    }

    @Test
    void anActionDoesNotResetTheWalkCycleItPlaysOver() {
        WeaponViewController controller = activated();
        MovementState walking = new MovementState(1.0, 0.0, false);
        for (int tick = 0; tick < 8; tick++) {
            controller.tick(pack, definition, 10, TICK, walking);
        }
        double cycleBefore = controller.locomotionTimeline().walkPhase();
        assertTrue(controller.playReload(pack, definition, "anim.test.reload", 1.0));
        for (int tick = 0; tick < 4; tick++) {
            controller.tick(pack, definition, 10, TICK, walking);
        }
        double cycleDuring = controller.locomotionTimeline().walkPhase();
        assertTrue(cycleDuring > cycleBefore,
                "the walk cycle keeps advancing under an action instead of restarting (" + cycleBefore + " -> "
                        + cycleDuring + ")");
    }

    @Test
    void aWeaponSwitchContinuesTheWalkInsteadOfRestartingIt() {
        WeaponViewController outgoing = activated();
        MovementState walking = new MovementState(1.0, 0.0, false);
        for (int tick = 0; tick < 20; tick++) {
            outgoing.tick(pack, definition, 10, TICK, walking);
        }

        // A switch builds a new controller, exactly like VisualWeapon does.
        MovementLayer.Timeline outgoingLocomotion = outgoing.locomotionTimeline();
        WeaponViewController incoming = activated();
        // Snapshot first, then carry: this is the order VisualWeapons.adopt uses, because disposing the outgoing weapon resets
        // its layer.
        incoming.carryLocomotionFrom(outgoingLocomotion);

        outgoing.tick(pack, definition, 10, TICK, walking);
        incoming.tick(pack, definition, 10, TICK, walking);

        double continued = rootY(incoming, 0.0F);
        assertEquals(rootY(outgoing, 0.0F), continued, 1.0E-6,
                "the incoming weapon continues the same walk phase at the same overlay weight");
        assertTrue(continued > 0.2, "the walk was not faded out and restarted (" + continued + ")");
        assertTrue(continued <= MAX_CLIP_OFFSET + 1.0E-6,
                "and it is applied once, not twice (" + continued + " > " + MAX_CLIP_OFFSET + ")");
    }

    @Test
    void aTimelineTakenBeforeTheDisposeSurvivesTheReset() {
        MovementState walking = new MovementState(1.0, 0.0, false);
        WeaponViewController outgoing = activated();
        WeaponViewController reference = activated();
        for (int tick = 0; tick < 20; tick++) {
            outgoing.tick(pack, definition, 10, TICK, walking);
            reference.tick(pack, definition, 10, TICK, walking);
        }

        // Exactly what VisualWeapons.adopt does: take the timeline, then dispose (which resets the layer).
        MovementLayer.Timeline snapshot = outgoing.locomotionTimeline();
        outgoing.reset();

        WeaponViewController incoming = activated();
        incoming.carryLocomotionFrom(snapshot);
        incoming.tick(pack, definition, 10, TICK, walking);
        reference.tick(pack, definition, 10, TICK, walking);

        assertEquals(rootY(reference, 0.0F), rootY(incoming, 0.0F), 1.0E-9,
                "the snapshot is a value, so the outgoing weapon's reset cannot empty it before it is adopted");
    }

    @Test
    void theComposedPoseStaysContinuousAtFourPartialTicksPerTick() {
        WeaponViewController controller = activated();
        List<Double> frames = new ArrayList<>();

        frames.addAll(record(controller, 20, new MovementState(1.0, 0.0, false)));
        frames.addAll(record(controller, 10, new MovementState(1.0, 0.0, true)));
        frames.addAll(record(controller, 6, new MovementState(0.0, 0.0, true, true)));
        frames.addAll(record(controller, 10, new MovementState(1.0, 0.0, true)));
        frames.addAll(record(controller, 12, new MovementState(1.0, 0.0, false)));

        // The locomotion-only frames are recorded separately: they are the ones the continuity bounds are about. An action
        // started out of a forbidden pose cuts that pose on its first frame (AnimationBlendSettings: FALSE means the category
        // is not on screen at all, not even as a transition weight), so the frames around an action are checked for range only.
        List<Double> actionFrames = new ArrayList<>();
        assertTrue(controller.playReload(pack, definition, "anim.test.reload", 1.0));
        actionFrames.addAll(record(controller, 10, new MovementState(1.0, 0.0, false)));
        controller.finishReload(pack, definition);
        actionFrames.addAll(record(controller, 10, new MovementState(1.0, 0.0, false)));

        for (double value : concat(frames, actionFrames)) {
            assertTrue(Double.isFinite(value), "every frame drew a pose");
            assertTrue(Math.abs(value) <= MAX_CLIP_OFFSET + 0.05,
                    "the composed root offset stays inside the range its clips produce, so the movement overlay cannot "
                            + "have been applied twice (" + value + ")");
        }

        double largestStep = 0.0;
        double largestCurvature = 0.0;
        double lowest = Double.MAX_VALUE;
        double highest = -Double.MAX_VALUE;
        for (int index = 1; index < frames.size(); index++) {
            double step = frames.get(index) - frames.get(index - 1);
            largestStep = Math.max(largestStep, Math.abs(step));
            lowest = Math.min(lowest, frames.get(index));
            highest = Math.max(highest, frames.get(index));
            if (index > 1) {
                double previous = frames.get(index - 1) - frames.get(index - 2);
                largestCurvature = Math.max(largestCurvature, Math.abs(step - previous));
            }
        }
        double range = highest - lowest;

        // The fastest legitimate motion is one clip range covered by the shortest fade (0.10 s = 8 frames), i.e. 0.125 per
        // frame. Anything close to a whole clip range in one frame is a cut.
        assertTrue(largestStep < 0.25,
                "no frame may jump by more than a fade can carry it; largest step was " + largestStep);
        assertTrue(largestCurvature < 0.2,
                "and no frame may change speed abruptly; largest acceleration was " + largestCurvature);
        assertTrue(range > 0.2, "the scripted sequence really moved the pose, so the bounds above are meaningful (range "
                + range + ")");
    }

    // ---------------------------------------------------------------- helpers

    private static List<Double> concat(List<Double> first, List<Double> second) {
        List<Double> all = new ArrayList<>(first);
        all.addAll(second);
        return all;
    }

    /** Records one frame per {@code FRAMES_PER_TICK} of the given number of ticks. */
    private List<Double> record(WeaponViewController controller, int ticks, MovementState movement) {
        List<Double> frames = new ArrayList<>();
        for (int tick = 0; tick < ticks; tick++) {
            for (int frame = 0; frame < FRAMES_PER_TICK; frame++) {
                frames.add(rootY(controller, frame / (float) FRAMES_PER_TICK));
            }
            controller.tick(pack, definition, 10, TICK, movement);
        }
        return frames;
    }

    private double rootY(WeaponViewController controller, float partialTick) {
        WeaponPose pose = controller.poseFor(pack, definition, 10, partialTick);
        return pose == null ? Double.NaN : pose.bone("base").position().y();
    }

    /** @return the largest value in a recorded frame list. */
    private static double peak(List<Double> frames) {
        double best = Double.NEGATIVE_INFINITY;
        for (double value : frames) {
            best = Math.max(best, value);
        }
        return best;
    }

    private WeaponViewController activated() {
        WeaponViewController controller = new WeaponViewController();
        controller.activate(OWNER, pack, definition, 10);
        assertNotNull(controller.idleAnimation());
        return controller;
    }

    private void write(String path, String content) throws Exception {
        Path file = root.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
    }

    private WeaponDefinition definition() {
        return new WeaponDefinition(
                new ResourceId(NAMESPACE, "test/weapon"),
                new ResourceId(NAMESPACE, "test_weapon"),
                "testpack:test_weapon",
                "test_weapon",
                WeaponType.GUN,
                DISPLAY,
                List.of(),
                1.0,
                null,
                List.of(),
                1,
                false,
                WeaponDefinition.DEFAULT_TIME_BETWEEN_BURSTS,
                600,
                null,
                null,
                null,
                null,
                List.of(),
                List.of(),
                null,
                Map.of(),
                Map.of(),
                null,
                null,
                List.of(new WeaponDefinition.AnimationSelection("anim.test.idle", 2.0, null)),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                null,
                null,
                null);
    }
}
