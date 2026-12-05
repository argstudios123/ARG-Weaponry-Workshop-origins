package com.arg_studios.arg_weaponry.weapon.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.ModelBoneNames;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;

/**
 * Movement blended with a weapon action: the raw additive composition and its invariants.
 *
 * <h2>The contract</h2>
 * <p>A weapon action (a shot, a reload, an inspection, a draw, a holster) owns its bones: the magazine, the bolt, the hands,
 * the camera and the root motion that is the action itself. The movement layer owns the gait, which is root motion only. The
 * low-level {@link WeaponPoseLayers#composeActionMovement} can add the movement's root delta to the action's root without
 * replacing it. The controller's priority policy, however, uses this composition only for firing and action-return tails;
 * reload, inspection and draw/holster suppress locomotion entirely (see {@link AnimationActionPriority}). These tests pin
 * the arithmetic so a future caller cannot accidentally overwrite the action while composing it.</p>
 * <ul>
 *   <li>jumping + firing keeps the airborne pose under the recoil;</li>
 *   <li>walking + jumping + firing keeps all three: the walk carried into the airborne pose, that pose, and the recoil;</li>
 *   <li>a return tail may add the gait to the fading action without replacing the action's root.</li>
 * </ul>
 * <p>The clips here are synthetic so the arithmetic is unambiguous: every walk clip animates the root by a constant
 * {@code +-0.2}, and each action authors a distinctive root and its own bones.</p>
 */
class MovementLayerActionBlendTest {

    private static final double TICK = 0.05;

    /** The walk clip's root offset, {@code +-0.2} per direction, so a doubled overlay is immediately visible. */
    private static final float WALK = 0.2F;

    @Test
    void theGaitContributesToEveryWeaponActionWithoutReplacingIt() {
        MovementLayer layer = walkingLayer();
        feedWalking(layer, 1.0, 0.0, 16);
        WeaponPose walk = layer.pose(0.0);
        assertNotNull(walk, "the walk pose exists");
        float walkY = walk.bone("base").position().y();

        for (WeaponPose action : List.of(reloadPose(), inspectPose(), drawPose(), holsterPose())) {
            WeaponPose composed = WeaponPoseLayers.composeActionMovement(action, walk, action, false, 1.0F);
            Vec3 root = composed.bone("base").position();
            assertEquals(action.bone("base").position().y() + walkY, root.y(), 0.001F,
                    "the action's authored root motion is kept and the gait is added (" + composed.animationName() + ")");
            // The action's own bones are untouched: the movement layer cannot reach them.
            assertSame(action.bone("magazine"), composed.bone("magazine"),
                    "the action keeps the bones it animates (" + composed.animationName() + ")");
            assertEquals(action.bone("base").rotation().x(), composed.bone("base").rotation().x(), 0.001F,
                    "and the action's own root rotation is preserved, not replaced");
        }
    }

    @Test
    void aReducedWeightScalesOnlyTheMovementContribution() {
        MovementLayer layer = walkingLayer();
        feedWalking(layer, 1.0, 0.0, 16);
        WeaponPose walk = layer.pose(0.0);
        float walkY = walk.bone("base").position().y();
        WeaponPose reload = reloadPose();

        WeaponPose half = WeaponPoseLayers.composeActionMovement(reload, walk, reload, false, 0.5F);
        assertEquals(reload.bone("base").position().y() + walkY * 0.5F, half.bone("base").position().y(), 0.001F,
                "the weight scales the movement contribution alone");
        WeaponPose none = WeaponPoseLayers.composeActionMovement(reload, walk, reload, false, 0.0F);
        assertEquals(reload.bone("base").position().y(), none.bone("base").position().y(), 1.0E-6,
                "a zero weight leaves the action exactly as authored");
    }


    @Test
    void jumpingKeepsTheAirbornePoseUnderAShot() {
        MovementLayer layer = walkingLayer();
        feedWalking(layer, 1.0, 0.0, 16);
        breatheAirborne(layer, 12);
        WeaponPose airborne = layer.pose(0.0);
        assertNotNull(airborne, "the airborne pose exists");
        assertEquals(LocomotionState.OFF_GROUND, layer.state(), "the layer is airborne");

        WeaponPose fire = firePose();
        WeaponPose composed = WeaponPoseLayers.composeActionMovement(fire, airborne, fire, false, 1.0F);
        assertEquals(fire.bone("base").position().y() + airborne.bone("base").position().y(),
                composed.bone("base").position().y(), 0.001F,
                "the recoil and the airborne pose are both in the composed root");
        assertSame(fire.bone("camera"), composed.bone("camera"), "the firing camera is the firing clip's");
        assertSame(fire.bone("right_hand"), composed.bone("right_hand"), "and so are the firing hands");
    }

    @Test
    void walkingJumpingAndFiringKeepAllThreeContributions() {
        MovementLayer walkingJump = walkingLayer();
        feedWalking(walkingJump, 1.0, 0.0, 16);
        breatheAirborne(walkingJump, 12);
        WeaponPose fromWalk = walkingJump.pose(0.0);

        MovementLayer standingJump = walkingLayer();
        standStill(standingJump, 6);
        breatheAirborne(standingJump, 12);
        WeaponPose fromIdle = standingJump.pose(0.0);

        assertTrue(Math.abs(fromWalk.bone("base").position().y() - fromIdle.bone("base").position().y()) > 0.01F,
                "a jump out of a walk carries the gait into the airborne pose, a jump from idle carries the idle");

        WeaponPose fire = firePose();
        WeaponPose composed = WeaponPoseLayers.composeActionMovement(fire, fromWalk, fire, false, 1.0F);
        assertEquals(fire.bone("base").position().y() + fromWalk.bone("base").position().y(),
                composed.bone("base").position().y(), 0.001F,
                "the shot is composed on top of the walking airborne pose");
        assertSame(fire.bone("bolt2"), composed.bone("bolt2"), "the bolt stays the firing clip's");
    }

    @Test
    void onlyTheBaseBoneCarriesRootMotion() {
        MovementLayer layer = walkingLayer();
        feedWalking(layer, 1.0, 0.0, 16);
        WeaponPose walk = layer.pose(0.0);
        assertEquals(ModelBoneNames.BASE, WeaponPoseLayers.rootBoneName(walk),
                "the only supported master bone is 'base'");

        WeaponPose action = reloadPose();
        WeaponPose composed = WeaponPoseLayers.composeActionMovement(action, walk, action, false, 1.0F);
        assertEquals(action.bone("base").position().y() + walk.bone("base").position().y(),
                composed.bone("base").position().y(), 0.001F,
                "the gait is added to the action's own base bone");
        assertNull(composed.bone("main"), "the composition never invents the old master name");
        assertNull(composed.bone("root"), "the composition never invents the old root name");

        WeaponPose legacy = new WeaponPose("anim.model.legacy", 0.0,
                Map.of("main", new SampledBone("main", Vec3.ZERO, new Vec3(0.0F, 1.0F, 0.0F), null),
                        "root", new SampledBone("root", Vec3.ZERO, new Vec3(0.0F, 2.0F, 0.0F), null)),
                List.of());
        assertEquals(ModelBoneNames.BASE, WeaponPoseLayers.rootBoneName(legacy),
                "a legacy clip still resolves to 'base', because that is the only master bone");
        WeaponPose untouched = WeaponPoseLayers.composeActionMovement(legacy, legacy, legacy, false, 1.0F);
        assertNull(untouched.bone("base"), "and no base bone is invented for a legacy-only pose");
        assertEquals(1.0F, untouched.bone("main").position().y(), 1.0E-6,
                "the legacy bones stay exactly as authored");
    }

    @Test
    void aStationaryPlayerContributesNothingToAnAction() {
        MovementLayer layer = walkingLayer();
        for (int tick = 0; tick < 6; tick++) {
            layer.update(MovementState.STILL, TICK, true, 1.0, false, false, basePose());
        }
        assertEquals(0.0F, layer.weight(), 1.0E-6, "STANDING asks for no movement weight");
        assertNull(layer.pose(0.0), "and produces no pose, so an action owns the whole weapon");

        WeaponPose reload = reloadPose();
        WeaponPose composed = WeaponPoseLayers.composeActionMovement(reload, layer.pose(0.0), reload, false, 1.0F);
        assertEquals(reload.bone("base").position().y(), composed.bone("base").position().y(), 1.0E-6,
                "so a reload while standing is exactly as authored");
    }

    @Test
    void theOverlayKeepsItsWeightWhileAnActionOwnsThePose() {
        MovementLayer layer = walkingLayer();
        feedWalking(layer, 1.0, 0.0, 16);
        double phaseBefore = layer.walkPhase();

        // The action gate is on, which is the flag the state machine uses for its post-action grace; the weight target is the
        // full movement pose. The two are separate questions and this is the regression the split exists for.
        for (int tick = 0; tick < 6; tick++) {
            layer.update(new MovementState(1.0, 0.0, false), TICK, true, 1.0, false, true, basePose());
        }
        assertEquals(1.0F, layer.weight(), 1.0E-6F, "the gait keeps its full weight while a shot plays");
        assertNotNull(layer.pose(0.0), "so the movement still contributes a pose");
        assertTrue(layer.walkPhase() > phaseBefore, "and its cycle keeps advancing instead of restarting");
    }

    @Test
    void theLegacyOverlayFlagStillFadesTheLayerOut() {
        MovementLayer layer = walkingLayer();
        feedWalking(layer, 1.0, 0.0, 16);
        for (int tick = 0; tick < 8; tick++) {
            layer.update(new MovementState(1.0, 0.0, false), TICK, false, false, false, basePose());
        }
        assertEquals(0.0F, layer.weight(), 1.0E-6F,
                "a caller that only passes the overlay flag keeps the original fade-out behaviour");
        assertNull(layer.pose(0.0), "and the layer hands the pose back");
    }

    @Test
    void anActionDoesNotRestartTheWalkCycle() {
        MovementLayer layer = walkingLayer();
        feedWalking(layer, 1.0, 0.0, 10);
        double before = layer.walkPhase();
        for (int tick = 0; tick < 4; tick++) {
            layer.update(new MovementState(1.0, 0.0, false), TICK, true, 1.0, false, true, basePose());
        }
        double during = layer.walkPhase();
        assertTrue(during > before, "the walk phase advanced under the action (" + before + " -> " + during + ")");
        assertTrue(during < before + 4 * TICK * layer.speedScale() * MovementLayer.WALK_PLAYBACK_RATE + 1.0E-6,
                "and it advanced by at most the ticks that passed, so the cycle was not restarted");
    }

    // ---------------------------------------------------------------- clips and poses

    private static MovementLayer walkingLayer() {
        Map<String, BedrockAnimation> clips = new LinkedHashMap<>();
        clips.put(MovementLayer.WALK_FORWARD, constant("walk_forward", "base", 0.0F, WALK));
        clips.put(MovementLayer.WALK_BACKWARD, constant("walk_backward", "base", 0.0F, -WALK));
        clips.put(MovementLayer.WALK_LEFT, constant("walk_left", "base", -WALK, 0.0F));
        clips.put(MovementLayer.WALK_RIGHT, constant("walk_right", "base", WALK, 0.0F));
        jumpClips(clips, "base");
        return bind(clips, "action_blend_main");
    }

    private static void jumpClips(Map<String, BedrockAnimation> clips, String bone) {
        clips.put(MovementLayer.JUMP_START, constant("jump_start", bone, 0.0F, 0.4F));
        clips.put(MovementLayer.JUMP_LOOP, constant("jump_loop", bone, 0.0F, 0.4F));
        clips.put(MovementLayer.LAND, constant("land", bone, 0.0F, 0.0F));
    }

    private static MovementLayer bind(Map<String, BedrockAnimation> clips, String identity) {
        MovementLayer layer = new MovementLayer();
        layer.bind(new AnimationFile(new ResourceId("arg_pack", identity), "", clips));
        return layer;
    }

    /** A looping clip that holds one root offset, so every composed value is exact. */
    private static BedrockAnimation constant(String suffix, String bone, float x, float y) {
        return new BedrockAnimation("anim.model." + suffix, 1.0, LoopMode.LOOP,
                Map.of(bone, new BoneAnimation(bone, null, new AnimationChannel.Keyframed(List.of(
                        Keyframe.plain(0.0, new Vec3(x, y, 0.0F)),
                        Keyframe.plain(1.0, new Vec3(x, y, 0.0F)))), null)));
    }

    private static void feedWalking(MovementLayer layer, double forward, double right, int ticks) {
        MovementState state = new MovementState(forward, right, false);
        for (int tick = 0; tick < ticks; tick++) {
            layer.update(state, TICK, true, 1.0, false, false, basePose());
        }
    }

    /** Lets the layer settle into STANDING, so a following jump carries the idle base instead of a walk. */
    private static void standStill(MovementLayer layer, int ticks) {
        for (int tick = 0; tick < ticks; tick++) {
            layer.update(MovementState.STILL, TICK, true, 1.0, false, false, basePose());
        }
    }

    /** Leaves the ground and lets the vertical response settle, so the airborne pose shows the carry it inherited. */
    private static void breatheAirborne(MovementLayer layer, int ticks) {
        for (int tick = 0; tick < 2; tick++) {
            layer.update(MovementState.of(0.0, 0.0, false, true, LocomotionIntent.NONE, 0.42), TICK, true, 1.0,
                    false, false, basePose());
        }
        for (int tick = 0; tick < ticks; tick++) {
            layer.update(MovementState.of(0.0, 0.0, false, true, LocomotionIntent.NONE, 0.0), TICK, true, 1.0,
                    false, false, basePose());
        }
    }

    private static WeaponPose basePose() {
        return new WeaponPose("anim.model.idle", 0.0,
                Map.of("base", new SampledBone("base", Vec3.ZERO, new Vec3(0.0F, -0.05F, 0.0F), null)),
                List.of());
    }


    // ---------------------------------------------------------------- the actions themselves

    private static WeaponPose reloadPose() {
        return actionPose("anim.model.reload", "base", new Vec3(0.0F, -0.5F, 0.0F), new Vec3(9.0F, 0.0F, 0.0F));
    }

    private static WeaponPose inspectPose() {
        return actionPose("anim.model.inspect", "base", new Vec3(0.1F, -0.8F, 0.2F), new Vec3(3.0F, 20.0F, 5.0F));
    }

    private static WeaponPose drawPose() {
        return actionPose("anim.model.draw", "base", new Vec3(0.0F, -2.4F, 0.0F), new Vec3(-6.0F, 0.0F, 2.0F));
    }

    private static WeaponPose holsterPose() {
        return actionPose("anim.model.holster", "base", new Vec3(0.0F, -3.1F, 0.0F), new Vec3(-8.0F, 0.0F, 3.0F));
    }

    /**
     * One action pose: the root motion it authored plus a bone only it animates, so a composition that replaced the pose
     * would lose the magazine immediately.
     */
    private static WeaponPose actionPose(String name, String rootBone, Vec3 position, Vec3 rotation) {
        Map<String, SampledBone> bones = new LinkedHashMap<>();
        bones.put(rootBone, new SampledBone(rootBone, rotation, position, null));
        bones.put("magazine", new SampledBone("magazine", new Vec3(1.0F, 2.0F, 3.0F),
                new Vec3(0.25F, -0.5F, 0.75F), null));
        return new WeaponPose(name, 0.2, bones, List.of());
    }

    /** A shot: recoil on the root plus the bones only a firing clip animates. */
    private static WeaponPose firePose() {
        Map<String, SampledBone> bones = new LinkedHashMap<>();
        bones.put("base", new SampledBone("base", new Vec3(0.0F, -0.34F, -4.46F),
                new Vec3(0.0F, 1.6F, 0.0F), null));
        bones.put("camera", new SampledBone("camera", new Vec3(-1.5F, 0.0F, 0.0F), Vec3.ZERO, null));
        bones.put("bolt2", new SampledBone("bolt2", null, new Vec3(0.0F, 0.0F, 4.41F), null));
        bones.put("right_hand", new SampledBone("right_hand", Vec3.ZERO, new Vec3(0.4F, -1.0F, 0.7F),
                new Vec3(1.0F, 1.5F, 1.0F)));
        return new WeaponPose("anim.model.fire", 0.05, bones, List.of());
    }
}
