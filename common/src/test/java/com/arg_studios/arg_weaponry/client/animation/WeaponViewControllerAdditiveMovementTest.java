package com.arg_studios.arg_weaponry.client.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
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
import com.arg_studios.arg_weaponry.weapon.animation.LocomotionIntent;
import com.arg_studios.arg_weaponry.weapon.animation.AnimationBlendSettings;
import com.arg_studios.arg_weaponry.weapon.animation.MovementLayer;
import com.arg_studios.arg_weaponry.weapon.animation.MovementState;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponAnimationCache;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPoseBlend;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;

/**
 * Additive movement: the gait is a delta added on top of the base (idle) instead of replacing it, so idle sway survives
 * under walking/sprinting/airborne and movement coexists with weapon actions.
 *
 * <p>Every locomotion clip here is a <em>constant</em> absolute offset from the identity frame (like the shipped data): the
 * idle base is {@code (0,0,0)}, walk is {@code pos(0,5,0) rot(0,10,0)}, run is {@code pos(10,-2,0) rot(0,-40,0)}, the jump
 * loop is {@code pos(0,8,0) rot(0,0,20)}, and flying ({@code off_ground}) is the identity {@code (0,0,0)}. The idle clip
 * sways its root over a two-second cycle. So a plain idle run is the reference, and the composed pose must be that idle
 * reference PLUS the movement offset (position component-wise, rotation composed as a relative quaternion) - not the
 * movement clip alone.</p>
 */
class WeaponViewControllerAdditiveMovementTest {

    private static final String NAMESPACE = "testpack";
    private static final ResourceId DISPLAY = new ResourceId(NAMESPACE, "test/weapon");
    private static final WeaponViewController.Owner OWNER = new WeaponViewController.Owner(3, "testpack:test_weapon");
    private static final double TICK = 0.05;
    private static final double POS_EPSILON = 1.0E-2;
    private static final double DEG_EPSILON = 0.5;

    @TempDir
    Path root;

    private ContentPack pack;
    private WeaponDefinition definition;

    @BeforeEach
    void setUp() throws Exception {
        WeaponDisplayCache.instance().clear();
        WeaponAnimationCache.instance().clear();
        write("assets/" + NAMESPACE + "/display/test/weapon.json", """
                { "animations": "testpack:test/anim", "model": "testpack:test/model", "texture": "testpack:test/texture" }
                """);
        write("assets/" + NAMESPACE + "/animations/test/anim.animation.json", animations());
        pack = new ContentPack(NAMESPACE, ContentPackSource.BUNDLED,
                new PackMetadata(null, null, null, NAMESPACE, null, null), root, List.of(NAMESPACE));
        definition = definition();
    }

    @Test
    void movementIsAddedOnTopOfIdleNotReplacingIt() {
        // walk forward
        assertAdditive(move(12, MovementState.of(1.0, 0.0, false, false)), idleBasePose(12),
                new Vec3(0, 5, 0), new Vec3(0, 10, 0), "walk forward");
        // strafe right and left use the directional clips
        assertAdditive(move(12, MovementState.of(0.0, 1.0, false, false)), idleBasePose(12),
                new Vec3(3, 5, 0), new Vec3(0, 0, -10), "strafe right");
        assertAdditive(move(12, MovementState.of(0.0, -1.0, false, false)), idleBasePose(12),
                new Vec3(-3, 5, 0), new Vec3(0, 0, 10), "strafe left");
        // sprint -> run_start, then the run loop. The sprint pose is the run loop mixed with the directional walk
        // (WALKING_WITH_SPRINTING), so its offset is that weighted mix and not the run clip alone.
        assertAdditive(move(30, MovementState.of(1.0, 0.0, true, false)), idleBasePose(30),
                sprintMix(new Vec3(10, -2, 0), new Vec3(0, 5, 0)),
                sprintMix(new Vec3(0, -40, 0), new Vec3(0, 10, 0)), "sprint");
    }

    @Test
    void idleSwayIsPresentUnderTheGait() {
        // The residual (composed - movement) must equal the idle reference: that is idle sway surviving under the gait.
        WeaponPose idle = idleBasePose(12);
        WeaponPose walking = move(12, MovementState.of(1.0, 0.0, false, false));
        Vec3 residual = sub(basePos(walking), new Vec3(0, 5, 0));
        assertEquals(basePos(idle).x(), residual.x(), POS_EPSILON, "idle sway x survives under walking");
        assertEquals(basePos(idle).y(), residual.y(), POS_EPSILON, "idle sway y survives under walking");
        assertTrue(Math.abs(basePos(idle).y()) > 0.1, "the idle clip really sways at this phase");
    }

    @Test
    void airborneJumpKeepsIdleSwayUnderTheAirbornePose() {
        WeaponViewController controller = activated();
        for (int tick = 0; tick < 10; tick++) {
            controller.tick(pack, definition, 10, TICK);
        }
        MovementState jump = MovementState.of(0.0, 0.0, false, true, LocomotionIntent.NONE, 0.42);
        for (int tick = 0; tick < 12; tick++) {
            controller.tick(pack, definition, 10, TICK, jump);
        }
        WeaponPose composed = controller.poseFor(pack, definition, 10, 0.0F);
        assertAdditive(composed, idleBasePose(22), new Vec3(0, 8, 0), new Vec3(0, 0, 20), "airborne jump");
    }

    @Test
    void flyingDoesNotIntroduceGroundedMovement() {
        WeaponViewController controller = activated();
        for (int tick = 0; tick < 10; tick++) {
            controller.tick(pack, definition, 10, TICK);
        }
        MovementState fly = MovementState.of(0.0, 0.0, false, true).withFlying(true);
        for (int tick = 0; tick < 12; tick++) {
            controller.tick(pack, definition, 10, TICK, fly);
        }
        WeaponPose composed = controller.poseFor(pack, definition, 10, 0.0F);
        WeaponPose idle = idleBasePose(22);
        assertEquals(basePos(idle).x(), basePos(composed).x(), POS_EPSILON, "flying adds no lateral (grounded) movement");
        assertEquals(basePos(idle).y(), basePos(composed).y(), POS_EPSILON, "flying adds no grounded vertical movement");
        assertEquals(0.0, WeaponPoseBlend.angleDegrees(baseRot(idle), baseRot(composed)), DEG_EPSILON,
                "and no grounded rotation");
    }

    @Test
    void missingMovementChannelsKeepTheBase() {
        WeaponPose walking = move(12, MovementState.of(1.0, 0.0, false, false));
        assertNotNull(walking.bone("left_hand"), "the idle-owned hand survives the walk");
        assertEquals(-2.0, walking.bone("left_hand").position().y(), POS_EPSILON,
                "a channel the movement does not animate keeps the base's value");
    }

    @Test
    void relativeRotationComposesRatherThanSubtractingEulers() {
        WeaponPose idle = idleBasePose(10);
        WeaponPose walking = move(10, MovementState.of(1.0, 0.0, false, false));
        Vec3 expected = WeaponPoseBlend.compose(baseRot(idle), new Vec3(0, 10, 0));
        assertEquals(0.0, WeaponPoseBlend.angleDegrees(baseRot(walking), expected), DEG_EPSILON,
                "the composed rotation is base * walk (a relative quaternion), not an Euler sum");
    }

    @Test
    void repeatedSamplingDoesNotAccumulate() {
        WeaponViewController controller = activated();
        for (int tick = 0; tick < 10; tick++) {
            controller.tick(pack, definition, 10, TICK);
        }
        MovementState jump = MovementState.of(0.0, 0.0, false, true, LocomotionIntent.NONE, 0.42);
        for (int tick = 0; tick < 12; tick++) {
            controller.tick(pack, definition, 10, TICK, jump);
        }
        double first = basePos(controller.poseFor(pack, definition, 10, 0.0F)).y();
        for (int sample = 0; sample < 20; sample++) {
            assertEquals(first, basePos(controller.poseFor(pack, definition, 10, 0.0F)).y(), 1.0E-6,
                    "sampling the same tick many times returns the same pose: no delta accumulates");
        }
        for (int tick = 0; tick < 10; tick++) {
            controller.tick(pack, definition, 10, TICK, jump);
        }
        double later = basePos(controller.poseFor(pack, definition, 10, 0.0F)).y();
        assertTrue(later >= 7.0 && later <= 9.5, "the composed root stays bounded by idle + jump (" + later + ")");
    }

    @Test
    void walkingAndJumpingStayContinuous() {
        WeaponViewController controller = activated();
        for (int tick = 0; tick < 8; tick++) {
            controller.tick(pack, definition, 10, TICK, MovementState.of(1.0, 0.0, false, false));
        }
        double previous = basePos(controller.poseFor(pack, definition, 10, 0.0F)).y();
        double maxStep = 0.0;
        MovementState jump = MovementState.of(0.0, 0.0, false, true, LocomotionIntent.NONE, 0.42);
        for (int tick = 0; tick < 14; tick++) {
            controller.tick(pack, definition, 10, TICK, jump);
            double y = basePos(controller.poseFor(pack, definition, 10, 0.0F)).y();
            assertTrue(Double.isFinite(y), "every frame composes a finite pose");
            maxStep = Math.max(maxStep, Math.abs(y - previous));
            previous = y;
        }
        assertTrue(maxStep < 2.0, "walking -> jumping is a bounded, continuous change, not a snap (max step " + maxStep + ")");
    }

    @Test
    void duringAnActionTheActionOwnsItsChannel() {
        WeaponViewController controller = activated();
        for (int tick = 0; tick < 10; tick++) {
            controller.tick(pack, definition, 10, TICK);
        }
        assertTrue(controller.playReload(pack, definition, "anim.test.reload", 4.0));
        for (int tick = 0; tick < 8; tick++) {
            controller.tick(pack, definition, 10, TICK, MovementState.of(1.0, 0.0, false, false));
        }
        WeaponPose pose = controller.poseFor(pack, definition, 10, 0.0F);
        assertEquals(-9.0, pose.bone("left_hand").position().y(), POS_EPSILON,
                "a reload that animates left_hand owns it, even while moving");
    }

    // ---------------------------------------------------------------- helpers

    private void assertAdditive(WeaponPose composed, WeaponPose idle, Vec3 movePos, Vec3 moveRot, String label) {
        Vec3 expectedPos = add(basePos(idle), movePos);
        Vec3 expectedRot = WeaponPoseBlend.compose(baseRot(idle), moveRot);
        assertEquals(expectedPos.x(), basePos(composed).x(), POS_EPSILON, label + ": additive position x");
        assertEquals(expectedPos.y(), basePos(composed).y(), POS_EPSILON, label + ": additive position y");
        assertEquals(expectedPos.z(), basePos(composed).z(), POS_EPSILON, label + ": additive position z");
        assertEquals(0.0, WeaponPoseBlend.angleDegrees(baseRot(composed), expectedRot), DEG_EPSILON,
                label + ": additive rotation is base * movement (relative quaternion)");
    }

    private WeaponPose move(int ticks, MovementState state) {
        WeaponViewController controller = activated();
        for (int tick = 0; tick < ticks; tick++) {
            controller.tick(pack, definition, 10, TICK, state);
        }
        return controller.poseFor(pack, definition, 10, 0.0F);
    }

    private WeaponPose idleBasePose(int ticks) {
        WeaponViewController controller = activated();
        for (int tick = 0; tick < ticks; tick++) {
            controller.tick(pack, definition, 10, TICK);
        }
        return controller.poseFor(pack, definition, 10, 0.0F);
    }

    private WeaponViewController activated() {
        WeaponViewController controller = new WeaponViewController();
        controller.activate(OWNER, pack, definition, 10);
        return controller;
    }

    private static Vec3 basePos(WeaponPose pose) {
        assertNotNull(pose);
        assertNotNull(pose.bone("base"));
        Vec3 p = pose.bone("base").position();
        return p == null ? Vec3.ZERO : p;
    }

    private static Vec3 baseRot(WeaponPose pose) {
        assertNotNull(pose);
        assertNotNull(pose.bone("base"));
        Vec3 r = pose.bone("base").rotation();
        return r == null ? Vec3.ZERO : r;
    }

    private static Vec3 add(Vec3 a, Vec3 b) {
        return new Vec3(a.x() + b.x(), a.y() + b.y(), a.z() + b.z());
    }

    /**
     * The sprint pose's offset for a run vector and the directional walk vector it is mixed with - the run alone when
     * {@code WALKING_WITH_SPRINTING} is off.
     */
    private static Vec3 sprintMix(Vec3 run, Vec3 walk) {
        double share = AnimationBlendSettings.WALKING_WITH_SPRINTING ? MovementLayer.RUN_STATE_WALK_SHARE : 0.0;
        return new Vec3((float) (run.x() + (walk.x() - run.x()) * share),
                (float) (run.y() + (walk.y() - run.y()) * share),
                (float) (run.z() + (walk.z() - run.z()) * share));
    }

    private static Vec3 sub(Vec3 a, Vec3 b) {
        return new Vec3(a.x() - b.x(), a.y() - b.y(), a.z() - b.z());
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
                      "bones": {
                        "base": { "position": { "0.0": [0, 0, 0], "1.0": [0, 0.5, 0], "2.0": [0, 0, 0] },
                                  "rotation": { "0.0": [0, 0, 0], "1.0": [0, 0, 3], "2.0": [0, 0, 0] } },
                        "left_hand": { "position": [1, -2, 0] } } },
                    "anim.model.walk_forward": { "loop": true, "animation_length": 1.0,
                      "bones": { "base": { "position": [0, 5, 0], "rotation": [0, 10, 0] } } },
                    "anim.model.walk_backward": { "loop": true, "animation_length": 1.0,
                      "bones": { "base": { "position": [0, 6, 0], "rotation": [0, -10, 0] } } },
                    "anim.model.walk_left": { "loop": true, "animation_length": 1.0,
                      "bones": { "base": { "position": [-3, 5, 0], "rotation": [0, 0, 10] } } },
                    "anim.model.walk_right": { "loop": true, "animation_length": 1.0,
                      "bones": { "base": { "position": [3, 5, 0], "rotation": [0, 0, -10] } } },
                    "anim.model.run_start": { "animation_length": 0.2,
                      "bones": { "base": { "position": [0, 5, 0], "rotation": [0, 0, 0] } } },
                    "anim.model.run": { "loop": true, "animation_length": 1.0,
                      "bones": { "base": { "position": [10, -2, 0], "rotation": [0, -40, 0] } } },
                    "anim.model.run_end": { "animation_length": 0.2,
                      "bones": { "base": { "position": [0, 5, 0], "rotation": [0, 0, 0] } } },
                    "anim.model.jump_loop": { "loop": true, "animation_length": 1.0,
                      "bones": { "base": { "position": [0, 8, 0], "rotation": [0, 0, 20] } } },
                    "anim.model.off_ground": { "loop": true, "animation_length": 1.0,
                      "bones": { "base": { "position": [0, 0, 0], "rotation": [0, 0, 0] } } },
                    "anim.test.reload": { "animation_length": 4.0,
                      "bones": { "base": { "position": [0, 3, 0] }, "left_hand": { "position": [9, -9, 0] } } }
                  }
                }
                """;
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
                new WeaponDefinition.Aiming(true, false, false, 1.5, "linear", "smooth", 1.0, 1.0, null, null),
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
