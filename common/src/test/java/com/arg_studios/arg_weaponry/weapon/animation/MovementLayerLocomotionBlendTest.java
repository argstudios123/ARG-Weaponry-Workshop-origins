package com.arg_studios.arg_weaponry.weapon.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import com.google.gson.JsonElement;

/**
 * The default-locomotion blend settings: idle with walking, idle with jumping, walking with jumping.
 *
 * <p>The settings default to {@code true}, so the shipped behaviour must keep cross-fading; the tests therefore pin the
 * <em>default</em> path on the composed pose as well as the pure decision with each flag disabled. Running is deliberately
 * outside the matrix: the sprint sequence and the sprint-jump hand-over must never be gated by these settings.</p>
 */
class MovementLayerLocomotionBlendTest {

    private static final double TICK = 0.05;

    @Test
    void everyLocomotionPairIsBlendableByDefault() {
        assertTrue(MovementLayer.allowsLocomotionBlend(LocomotionState.STANDING, LocomotionState.WALKING,
                true, true, true), "idle -> walking");
        assertTrue(MovementLayer.allowsLocomotionBlend(LocomotionState.WALKING, LocomotionState.STANDING,
                true, true, true), "walking -> idle");
        assertTrue(MovementLayer.allowsLocomotionBlend(LocomotionState.STANDING, LocomotionState.OFF_GROUND,
                true, true, true), "idle -> jumping");
        assertTrue(MovementLayer.allowsLocomotionBlend(LocomotionState.OFF_GROUND, LocomotionState.STANDING,
                true, true, true), "jumping -> idle");
        assertTrue(MovementLayer.allowsLocomotionBlend(LocomotionState.WALKING, LocomotionState.OFF_GROUND,
                true, true, true), "walking -> jumping");
        assertTrue(MovementLayer.allowsLocomotionBlend(LocomotionState.OFF_GROUND, LocomotionState.WALKING,
                true, true, true), "jumping -> walking");
    }

    @Test
    void eachSettingVetoesOnlyItsOwnPair() {
        // Idle with walking off: the walk blend is refused both ways, the jump pairs are untouched.
        assertFalse(MovementLayer.allowsLocomotionBlend(LocomotionState.STANDING, LocomotionState.WALKING,
                false, true, true));
        assertFalse(MovementLayer.allowsLocomotionBlend(LocomotionState.WALKING, LocomotionState.STANDING,
                false, true, true));
        assertTrue(MovementLayer.allowsLocomotionBlend(LocomotionState.STANDING, LocomotionState.OFF_GROUND,
                false, true, true));
        assertTrue(MovementLayer.allowsLocomotionBlend(LocomotionState.WALKING, LocomotionState.OFF_GROUND,
                false, true, true));

        // Idle with jumping off.
        assertFalse(MovementLayer.allowsLocomotionBlend(LocomotionState.STANDING, LocomotionState.OFF_GROUND,
                true, false, true));
        assertFalse(MovementLayer.allowsLocomotionBlend(LocomotionState.OFF_GROUND, LocomotionState.STANDING,
                true, false, true));
        assertTrue(MovementLayer.allowsLocomotionBlend(LocomotionState.WALKING, LocomotionState.OFF_GROUND,
                true, false, true));

        // Walking with jumping off.
        assertFalse(MovementLayer.allowsLocomotionBlend(LocomotionState.WALKING, LocomotionState.OFF_GROUND,
                true, true, false));
        assertFalse(MovementLayer.allowsLocomotionBlend(LocomotionState.OFF_GROUND, LocomotionState.WALKING,
                true, true, false));
        assertTrue(MovementLayer.allowsLocomotionBlend(LocomotionState.STANDING, LocomotionState.WALKING,
                true, true, false));
    }

    @Test
    void runningAndUnrelatedChangesAreNeverGated() {
        for (LocomotionState running : new LocomotionState[]{LocomotionState.PREPARE_RUNNING,
                LocomotionState.RUNNING, LocomotionState.COMPLETE_RUNNING}) {
            for (LocomotionState other : LocomotionState.values()) {
                assertTrue(MovementLayer.allowsLocomotionBlend(running, other, false, false, false),
                        running + " -> " + other + " is not one of the ground pairs");
                assertTrue(MovementLayer.allowsLocomotionBlend(other, running, false, false, false),
                        other + " -> " + running + " is not one of the ground pairs");
            }
        }
        // A change inside one category, and the layer's first activation, are never gated.
        assertTrue(MovementLayer.allowsLocomotionBlend(LocomotionState.WALKING, LocomotionState.WALKING_LEFT,
                false, false, false));
        assertTrue(MovementLayer.allowsLocomotionBlend(LocomotionState.NONE, LocomotionState.STANDING,
                false, false, false));
    }

    @Test
    void walkingFadesInFromIdleWithTheShippedSettings() {
        MovementLayer layer = layer();
        for (int tick = 0; tick < 6; tick++) {
            layer.update(MovementState.STILL, TICK, true, 1.0, false, false, basePose());
        }
        assertEquals(LocomotionState.STANDING, layer.state());
        assertEquals(0.0, layer.weightAt(0.0), 1.0E-6, "idle contributes no overlay");

        layer.update(walking(), TICK, true, 1.0, false, false, basePose());
        assertEquals(LocomotionState.WALKING, layer.state());
        // The raw weight, not weightAt(): a walk is also faded by the direction weights, so weightAt() cannot tell a fade
        // from a cut on the first tick.
        float first = layer.weight();
        assertTrue(first > 0.0F && first < 0.95F,
                "IDLE_WITH_WALKING keeps the walk fading in instead of snapping (weight " + first + ")");

        for (int tick = 0; tick < 10; tick++) {
            layer.update(walking(), TICK, true, 1.0, false, false, basePose());
        }
        assertEquals(1.0F, layer.weightAt(TICK), 0.02F, "and the fade completes");
    }

    @Test
    void aJumpFadesInFromIdleWithTheShippedSettings() {
        MovementLayer layer = layer();
        for (int tick = 0; tick < 6; tick++) {
            layer.update(MovementState.STILL, TICK, true, 1.0, false, false, basePose());
        }
        layer.update(airborne(0.42), TICK, true, 1.0, false, false, basePose());
        assertEquals(LocomotionState.OFF_GROUND, layer.state());
        float first = layer.weightAt(TICK);
        assertTrue(first > 0.0F && first < 0.95F,
                "IDLE_WITH_JUMPING keeps the jump fading in instead of snapping (weight " + first + ")");

        for (int tick = 0; tick < 10; tick++) {
            layer.update(airborne(0.42), TICK, true, 1.0, false, false, basePose());
        }
        assertEquals(1.0F, layer.weightAt(TICK), 0.02F, "and the fade completes");
    }

    // The walking-to-jumping pair is already covered on the composed pose by
    // MovementLayerJumpTest#theTakeOffClipPlaysOnceAndThenHandsOverToTheLoop, which asserts that the first rendered frame
    // of a take-off is still the outgoing walk pose (the cross-fade) and that the take-off clip takes over afterwards.

    @Test
    void theIdleWalkingSettingCutsThePoseWhenDisabled() {
        MovementLayer layer = layer();
        for (int tick = 0; tick < 6; tick++) {
            tick(layer, MovementState.STILL, false, false, false);
        }
        tick(layer, walking(), false, true, true);
        assertEquals(LocomotionState.WALKING, layer.state());
        // Both ramps are cut: the overlay weight (here) and the direction weights (weightAt keeps the sqrt(forward^2+right^2)
        // attenuation, which is why the raw weight alone is not enough to describe what the renderer draws).
        assertEquals(1.0F, layer.weight(), 1.0E-6, "the walk overlay weight snaps in");
        assertEquals(1.0F, layer.weightAt(0.0), 1.0E-6,
                "IDLE_WITH_WALKING = false: the walk pose is fully on from the first rendered frame");
        assertEquals(1.0F, layer.weightAt(TICK), 1.0E-6, "the direction attenuation snaps with it");

        // The enabled path is the control: the same tick is only part way in.
        MovementLayer blended = layer();
        for (int tick = 0; tick < 6; tick++) {
            tick(blended, MovementState.STILL, true, true, true);
        }
        tick(blended, walking(), true, true, true);
        assertTrue(blended.weightAt(0.0) < 0.1F, "IDLE_WITH_WALKING = true keeps the first rendered frame on the idle pose");
        assertTrue(blended.weightAt(TICK) < 0.95F, "and eases the walk in");
    }

    @Test
    void theIdleJumpingSettingCutsThePoseWhenDisabled() {
        MovementLayer layer = layer();
        for (int tick = 0; tick < 6; tick++) {
            tick(layer, MovementState.STILL, true, false, true);
        }
        tick(layer, airborne(0.42), true, false, true);
        assertEquals(LocomotionState.OFF_GROUND, layer.state());
        assertEquals(1.0F, layer.weightAt(0.0), 1.0E-6,
                "IDLE_WITH_JUMPING = false: the jump pose is fully on from the first rendered frame");

        MovementLayer blended = layer();
        for (int tick = 0; tick < 6; tick++) {
            tick(blended, MovementState.STILL, true, true, true);
        }
        tick(blended, airborne(0.42), true, true, true);
        assertTrue(blended.weightAt(0.0) < 0.1F, "IDLE_WITH_JUMPING = true keeps the first rendered frame on the idle pose");
    }

    @Test
    void theWalkingJumpingSettingCutsTheTakeOffWhenDisabled() {
        MovementLayer layer = layer();
        for (int tick = 0; tick < 8; tick++) {
            tick(layer, walking(), true, true, false);
        }
        assertEquals(LocomotionState.WALKING, layer.state());
        assertEquals("anim.model.walk_forward", layer.pose(0.0).animationName());

        tick(layer, airborne(0.42), true, true, false);
        assertEquals(LocomotionState.OFF_GROUND, layer.state());
        assertEquals("anim.model.jump_start", layer.pose(0.0).animationName(),
                "WALKING_WITH_JUMPING = false: the airborne pose is already on, with no walk-to-jump cross-fade");

        // The enabled path is the control: the first rendered frame is still the outgoing walk pose.
        MovementLayer blended = layer();
        for (int tick = 0; tick < 8; tick++) {
            tick(blended, walking(), true, true, true);
        }
        tick(blended, airborne(0.42), true, true, true);
        assertEquals("anim.model.walk_forward", blended.pose(0.0).animationName(),
                "WALKING_WITH_JUMPING = true keeps the cross-fade from the walk pose");
    }

    private static void tick(MovementLayer layer, MovementState state, boolean idleWithWalking,
                             boolean idleWithJumping, boolean walkingWithJumping) {
        layer.update(state, TICK, true, 1.0, false, false, basePose(),
                idleWithWalking, idleWithJumping, walkingWithJumping);
    }

    private static double rootY(MovementLayer layer) {
        WeaponPose pose = layer.pose(0.0);
        return pose == null || pose.bone("base") == null ? Double.NaN : pose.bone("base").position().y();
    }

    private static MovementState walking() {
        return MovementState.of(1.0, 0.0, false, false,
                new LocomotionIntent(true, false, true, false, false, false, false, true, 1.0), 0.0);
    }

    private static MovementState airborne(double verticalVelocity) {
        return MovementState.of(0.0, 0.0, false, true, LocomotionIntent.NONE, verticalVelocity);
    }

    private static WeaponPose basePose() {
        return new WeaponPose("anim.model.idle", 0.0,
                Map.of("base", new SampledBone("base", Vec3.ZERO, Vec3.ZERO, null)), List.of());
    }

    private static MovementLayer layer() {
        MovementLayer layer = new MovementLayer();
        try {
            layer.bind(parse());
        } catch (Exception error) {
            throw new IllegalStateException("the shipped locomotion library must be readable", error);
        }
        return layer;
    }

    private static AnimationFile parse() throws Exception {
        String resource = "assets/arg_weaponry/weapon_packs/arg_default_pack/assets/arg_pack/"
                + "default_animations/weapons/assault_rifles/rifle_default_anims.animation.json";
        InputStream stream = MovementLayerLocomotionBlendTest.class.getClassLoader().getResourceAsStream(resource);
        String text;
        if (stream != null) {
            text = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } else {
            Path path = Path.of("src/main/resources", resource);
            if (!Files.exists(path)) {
                path = Path.of("common/src/main/resources", resource);
            }
            text = Files.readString(path, StandardCharsets.UTF_8);
        }
        JsonElement root = JsoncReader.parse(text);
        return BedrockAnimationParser.parse("arg_default_pack",
                new ResourceId("arg_pack", "locomotion_blend"), resource, root.getAsJsonObject(),
                new ValidationReport());
    }
}
