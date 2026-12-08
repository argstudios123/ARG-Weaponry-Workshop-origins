package com.arg_studios.arg_weaponry.weapon.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;

/**
 * Issue 4: whether a jump may compose under a reload is the settings' answer, and the layer must honour the weight it is given.
 *
 * <h2>What these pin</h2>
 * <p>{@link AnimationActionPriority#movementWeight} answers {@code 0} while {@code RELOADING_WITH_JUMPING} is off and
 * {@code 1} while it is on; the controller passes that answer to
 * {@link MovementLayer#update(MovementState, double, boolean, double, boolean, boolean, WeaponPose, boolean, boolean)} as
 * {@code weightTarget}. The layer must therefore (a) contribute nothing at all in the air when the category is forbidden - no
 * jump offset, no landing reaction on the touchdown that follows - and (b) still blend the airborne pose when it is permitted,
 * without the reload's own root being applied twice.</p>
 *
 * <p>The clips hold distinct constant roots, so the composed value identifies the pose: the walking clip is {@code 5}, the
 * take-off and the airborne loop are {@code 2}, and the landing clip opens at {@code 2} and dips to {@code -1}.</p>
 */
class MovementLayerReloadJumpOverlayTest {

    private static final double TICK = 0.05;

    @Test
    void aForbiddenJumpOverlayContributesNothingAtAll() {
        MovementLayer layer = layer();
        feed(layer, walking(), 12);
        assertEquals(5.0, rootY(layer), 1.0E-6, "the walk owns the pose before the jump");

        // RELOADING_WITH_JUMPING = false: the controller asks for a zero weight for the whole airborne period while the
        // reload owns the pose.
        for (int tick = 0; tick < 10; tick++) {
            layer.update(airborne(false, 0.42), TICK, true, 0.0, false, false, null, false, true);
            assertTrue(layer.state().isOffGround(), "the state machine still reports the jump (tick " + tick + ")");
        }
        // The zero weight is the fade the controller reads. Once it has run, the layer contributes nothing at all - no jump
        // pose, no held gait - so nothing can be composed over the reload.
        assertEquals(0.0F, layer.weight(), 1.0E-6, "the forbidden overlay's weight is zero");
        assertNull(layer.pose(0.0), "and the layer contributes no pose for the forbidden category");

        // Touch down while the reload still owns the pose. There was no airborne pose on screen, so no landing reaction may
        // be invented either - the reload pose simply stays.
        for (int tick = 0; tick < 6; tick++) {
            layer.update(walking(), TICK, true, 0.0, false, false, null, false, true);
            assertNull(layer.activeLandingClip(),
                    "a suppressed airborne period cannot start a landing reaction (tick " + tick + ")");
            assertNull(layer.pose(0.0), "and the pose stays with the reload (tick " + tick + ")");
            assertFalse(layer.state().isOffGround(), "the player is back on the ground (tick " + tick + ")");
        }

        // The reload ends: the gait resumes from the state the machine is in, without a stale airborne pose.
        for (int tick = 0; tick < 8; tick++) {
            layer.update(walking(), TICK);
        }
        assertEquals(5.0, rootY(layer), 1.0E-6, "the walk resumes once the reload released the pose");
    }

    @Test
    void aPermittedJumpOverlayComposesTheAirbornePose() {
        MovementLayer layer = layer();
        feed(layer, walking(), 12);

        // RELOADING_WITH_JUMPING = true: the controller keeps the normal weight, so the airborne pose composes under the
        // action. Rising keeps the authored take-off displacement applied in full.
        for (int tick = 0; tick < 8; tick++) {
            layer.update(airborne(false, 0.42), TICK, true, 1.0, false, false, null, false, true);
        }
        assertNotNull(layer.pose(0.0), "the airborne pose composes when the setting permits it");
        assertEquals(2.0, rootY(layer), 0.05, "and it is the authored take-off, not the walk and not its sum");
        assertTrue(layer.state().isOffGround());
    }

    // ---------------------------------------------------------------- helpers

    private static void feed(MovementLayer layer, MovementState state, int ticks) {
        for (int tick = 0; tick < ticks; tick++) {
            layer.update(state, TICK);
        }
    }

    private static double rootY(MovementLayer layer) {
        WeaponPose pose = layer.pose(0.0);
        assertNotNull(pose, "the layer must contribute a pose");
        assertNotNull(pose.bone("base"), "and own the root");
        return pose.bone("base").position().y();
    }

    private static MovementState walking() {
        return MovementState.of(1.0, 0.0, false, false,
                new LocomotionIntent(true, false, true, false, false, false, false, true, 1.0), 0.0);
    }

    private static MovementState airborne(boolean sprint, double verticalVelocity) {
        return MovementState.of(1.0, 0.0, sprint, true,
                new LocomotionIntent(true, sprint, true, false, false, false, false, true, 1.5), verticalVelocity);
    }

    private static MovementLayer layer() {
        Map<String, BedrockAnimation> clips = new LinkedHashMap<>();
        clips.put(MovementLayer.WALK_FORWARD, clip(MovementLayer.WALK_FORWARD, 0.8, 5.0F));
        clips.put(MovementLayer.JUMP_START, clip(MovementLayer.JUMP_START, 0.4, 2.0F));
        clips.put(MovementLayer.JUMP_LOOP, clip(MovementLayer.JUMP_LOOP, 0.4, 2.0F));
        clips.put(MovementLayer.SPRINT_JUMP_START, clip(MovementLayer.SPRINT_JUMP_START, 0.4, 2.0F));
        clips.put(MovementLayer.SPRINT_JUMP_LOOP, clip(MovementLayer.SPRINT_JUMP_LOOP, 0.4, 2.0F));
        clips.put(MovementLayer.LAND, dip());
        MovementLayer layer = new MovementLayer();
        layer.bind(new AnimationFile(new ResourceId("arg_pack", "reload_jump"), "", clips));
        return layer;
    }

    private static BedrockAnimation clip(String suffix, double length, float y) {
        return new BedrockAnimation("anim.model." + suffix, length, LoopMode.LOOP, Map.of("base",
                new BoneAnimation("base", null, AnimationChannel.Constant.ofVector(new Vec3(0.0F, y, 0.0F)), null)));
    }

    private static BedrockAnimation dip() {
        return new BedrockAnimation("anim.model.land", 0.6, LoopMode.ONCE, Map.of("base",
                new BoneAnimation("base", null, new AnimationChannel.Keyframed(java.util.List.of(
                        Keyframe.plain(0.0, new Vec3(0.0F, 2.0F, 0.0F)),
                        Keyframe.plain(0.2, new Vec3(0.0F, -1.0F, 0.0F)),
                        Keyframe.plain(0.6, new Vec3(0.0F, 0.0F, 0.0F)))), null)));
    }
}
