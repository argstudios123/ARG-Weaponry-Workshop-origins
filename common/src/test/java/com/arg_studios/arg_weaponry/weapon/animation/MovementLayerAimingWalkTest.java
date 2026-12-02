package com.arg_studios.arg_weaponry.weapon.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;

/**
 * ADS-aware walking: the dedicated {@code walk_aiming} clip is the movement pose while ADS, and it composes with the
 * existing firing additive blend.
 *
 * <p>The shipped weapon definitions have their optional {@code aim_in}/{@code aim_out} clips commented out, so stationary
 * ADS is the {@code aiming_view} placement and the idle base pose. The movement layer must still use {@code walk_aiming}
 * exactly when the player is moving while aiming, keep its phase across normal-walk transitions, and hand its {@code main}
 * channel to the firing additive composition. These tests pin those behaviours without inventing a second aim system.</p>
 */
class MovementLayerAimingWalkTest {

    private static final double TICK = 0.05;
    private static final float FIRE_Y = 2.4F;

    @Test
    void standingStillWhileAimingLeavesTheMovementLayerEmpty() {
        MovementLayer layer = aimingLayer();
        feed(layer, MovementState.STILL, true, false, 8);

        assertEquals(LocomotionState.STANDING, layer.state());
        assertNull(layer.pose(0.0),
                "stationary ADS is the idle base plus the aiming_view placement; no walk clip may contribute");
    }

    @Test
    void movingWhileAimingUsesOnlyTheDedicatedAimWalk() {
        MovementLayer layer = aimingLayer();
        feed(layer, walking(1.0, 0.0), true, false, 16);

        assertEquals(LocomotionState.WALKING_AIMING, layer.state());
        WeaponPose pose = layer.pose(0.0);
        assertNotNull(pose);
        assertEquals("anim.model.walk_aiming", pose.animationName(),
                "the dedicated aim walk wins over the directional walk clips while ADS");
        double phase = layer.walkPhase();
        feed(layer, walking(1.0, 0.0), true, false, 6);
        assertTrue(layer.walkPhase() > phase, "the dedicated aim walk keeps advancing");
    }

    @Test
    void togglingAimWhileMovingKeepsTheSharedWalkPhase() {
        MovementLayer layer = aimingLayer();
        feed(layer, walking(1.0, 0.0), true, false, 12);
        double aimPhase = layer.walkPhase();
        assertEquals(LocomotionState.WALKING_AIMING, layer.state());

        feed(layer, walking(1.0, 0.0), false, false, 12);
        assertEquals(LocomotionState.WALKING, layer.state());
        assertEquals("anim.model.walk_forward", layer.pose(0.0).animationName());
        assertTrue(layer.walkPhase() > aimPhase, "leaving ADS must not restart the walk cycle");

        double normalPhase = layer.walkPhase();
        feed(layer, walking(1.0, 0.0), true, false, 12);
        assertEquals(LocomotionState.WALKING_AIMING, layer.state());
        assertEquals("anim.model.walk_aiming", layer.pose(0.0).animationName());
        assertTrue(layer.walkPhase() > normalPhase, "entering ADS must not restart the walk cycle");
    }

    @Test
    void directionChangesWhileAimingStayOnTheAimWalkClip() {
        MovementLayer layer = aimingLayer();
        feed(layer, walking(1.0, 0.0), true, false, 12);
        assertEquals(LocomotionState.WALKING_AIMING, layer.state());
        double phase = layer.walkPhase();

        // The dedicated aim walk is one authored clip; a direction change must not flip to the directional walk or
        // restart it. The pose keeps the same clip and the phase keeps moving.
        feed(layer, walking(0.0, 1.0), true, false, 12);
        assertEquals(LocomotionState.WALKING_AIMING, layer.state());
        WeaponPose pose = layer.pose(0.0);
        assertNotNull(pose);
        assertEquals("anim.model.walk_aiming", pose.animationName());
        assertTrue(layer.walkPhase() > phase, "the aim walk continues through the direction change");
    }

    @Test
    void walkingAimingFiringKeepsTheAimWalkAndTheFiringRecoil() {
        MovementLayer layer = aimingLayer();
        feed(layer, walking(1.0, 0.0), true, true, 12);
        assertEquals(LocomotionState.WALKING_AIMING, layer.state());
        WeaponPose walk = layer.pose(0.0);
        assertNotNull(walk);
        assertEquals("anim.model.walk_aiming", walk.animationName());

        WeaponPose fire = firePose();
        WeaponPose combined = WeaponPoseLayers.composeWalkingFire(fire, walk, fire, true, 1.0F);
        Vec3 main = combined.bone("base").position();
        assertEquals(FIRE_Y + walk.bone("base").position().y(), main.y(), 0.001F,
                "the aim walk and the firing recoil are both present on main");
        assertEquals(walk.bone("ads_offset").position(), combined.bone("ads_offset").position(),
                "the aiming walk's ads_offset (ADS camera retention) is preserved over the firing default");
        assertEquals(fire.bone("bolt2").position(), combined.bone("bolt2").position(),
                "the firing bolt is preserved");
        assertEquals(fire.bone("right_hand").position(), combined.bone("right_hand").position(),
                "the firing hand is preserved");
    }

    @Test
    void walkingWithoutAimingKeepsTheFiringAdsOffset() {
        MovementLayer layer = aimingLayer();
        feed(layer, walking(1.0, 0.0), false, true, 12);
        assertEquals(LocomotionState.WALKING, layer.state());
        WeaponPose walk = layer.pose(0.0);
        assertNotNull(walk);
        assertEquals("anim.model.walk_forward", walk.animationName());

        WeaponPose fire = firePose();
        WeaponPose combined = WeaponPoseLayers.composeWalkingFire(fire, walk, fire, false, 1.0F);
        assertEquals(fire.bone("ads_offset").position(), combined.bone("ads_offset").position(),
                "hip-fire keeps the firing clip's ads_offset; only the aiming walk owns the ADS retention");
    }

    @Test
    void firstShotAndReFireFollowTheExistingFiringRulesWhileAiming() {
        MovementLayer layer = aimingLayer();
        feed(layer, walking(1.0, 0.0), true, true, 12);
        WeaponPose walk = layer.pose(0.0);

        // First shot: add the aim walk to the raw firing clip so the idle/ADS main is not re-added.
        WeaponPose idle = idlePose();
        WeaponPose raw = firePose(0.0F);
        WeaponPose first = WeaponPoseLayers.additively(idle, walk, raw, "base", 1.0F);
        assertEquals(walk.bone("base").position().y(), first.bone("base").position().y(), 0.001F);

        // Re-fire: add the aim walk to the base transition so the previous recoil cannot snap to zero.
        WeaponPose previous = firePose();
        WeaponPose reFire = WeaponPoseLayers.additively(previous, walk, previous, "base", 1.0F);
        assertEquals(FIRE_Y + walk.bone("base").position().y(),
                reFire.bone("base").position().y(), 0.001F);
    }

    @Test
    void continuousAutomaticFireWhileWalkingAndAimingKeepsTheAimWalkPhase() {
        MovementLayer layer = aimingLayer();
        feed(layer, walking(1.0, 0.0), true, true, 6);
        WeaponPose firstWalk = layer.pose(0.0);
        feed(layer, walking(1.0, 0.0), true, true, 6);
        WeaponPose secondWalk = layer.pose(0.0);
        assertEquals("anim.model.walk_aiming", secondWalk.animationName());
        assertTrue(Math.abs(secondWalk.bone("base").position().y() - firstWalk.bone("base").position().y()) > 0.01F,
                "the aim walk phase advances between shots");

        WeaponPose firstShot = WeaponPoseLayers.additively(firePose(2.4F), firstWalk, firePose(2.4F), "base", 1.0F);
        WeaponPose secondShot = WeaponPoseLayers.additively(firePose(0.0F), secondWalk, firePose(0.0F), "base", 1.0F);
        assertEquals(2.4F + firstWalk.bone("base").position().y(),
                firstShot.bone("base").position().y(), 0.001F);
        assertEquals(secondWalk.bone("base").position().y(),
                secondShot.bone("base").position().y(), 0.001F);
        assertTrue(firstShot.bone("base").position().y() != secondShot.bone("base").position().y(),
                "the aim walk is not frozen by the second shot");
    }

    @Test
    void stoppingMovementWhileAimingReleasesTheAimWalkOverlay() {
        MovementLayer layer = aimingLayer();
        feed(layer, walking(1.0, 0.0), true, false, 12);
        assertEquals(LocomotionState.WALKING_AIMING, layer.state());

        feed(layer, MovementState.STILL, true, false, 10);
        assertEquals(LocomotionState.STANDING, layer.state());
        assertNull(layer.pose(0.0),
                "after the fade the stationary ADS pose is the idle base plus the aiming_view placement only");
    }

    @Test
    void stoppingFiringWhileWalkingAndAimingKeepsTheAimWalk() {
        MovementLayer layer = aimingLayer();
        feed(layer, walking(1.0, 0.0), true, true, 10);
        assertEquals(LocomotionState.WALKING_AIMING, layer.state());
        double phase = layer.walkPhase();
        assertEquals("anim.model.walk_aiming", layer.pose(0.0).animationName());

        feed(layer, walking(1.0, 0.0), true, false, 10);
        assertEquals(LocomotionState.WALKING_AIMING, layer.state(),
                "ending a shot does not interrupt the aimed gait");
        WeaponPose pose = layer.pose(0.0);
        assertNotNull(pose);
        assertEquals("anim.model.walk_aiming", pose.animationName());
        assertTrue(layer.walkPhase() > phase, "the aim walk keeps its phase after the shot ends");
    }

    @Test
    void stoppingAimingWhileWalkingAndFiringReturnsToNormalWalking() {
        MovementLayer layer = aimingLayer();
        feed(layer, walking(1.0, 0.0), true, true, 10);
        assertEquals(LocomotionState.WALKING_AIMING, layer.state());
        double phase = layer.walkPhase();

        feed(layer, walking(1.0, 0.0), false, true, 10);
        assertEquals(LocomotionState.WALKING, layer.state(),
                "leaving ADS while firing returns the locomotion state to normal walking");
        WeaponPose pose = layer.pose(0.0);
        assertNotNull(pose);
        assertEquals("anim.model.walk_forward", pose.animationName());
        assertTrue(layer.walkPhase() > phase, "the walk cycle continues across the ADS exit");
    }

    private static MovementLayer aimingLayer() {
        Map<String, BedrockAnimation> clips = new LinkedHashMap<>();
        clips.put(MovementLayer.WALK_FORWARD, constantClip("walk_forward", 0.2F));
        clips.put(MovementLayer.WALK_BACKWARD, constantClip("walk_backward", -0.2F));
        clips.put(MovementLayer.WALK_LEFT, constantClip("walk_left", -0.2F));
        clips.put(MovementLayer.WALK_RIGHT, constantClip("walk_right", 0.2F));
        clips.put(MovementLayer.WALK_AIMING, new BedrockAnimation("anim.model.walk_aiming", 1.0, LoopMode.LOOP,
                Map.of("base", new BoneAnimation("base", null, new AnimationChannel.Keyframed(List.of(
                                Keyframe.plain(0.0, new Vec3(0.0F, 0.0F, 0.0F)),
                                Keyframe.plain(1.0, new Vec3(0.0F, 0.4F, 0.0F)))), null),
                        "ads_offset", new BoneAnimation("ads_offset", null,
                                AnimationChannel.Constant.ofVector(new Vec3(0.0F, 0.1F, 0.0F)), null))));
        MovementLayer layer = new MovementLayer();
        layer.bind(new AnimationFile(new ResourceId("arg_pack", "aiming_walk"), "", clips));
        return layer;
    }

    private static BedrockAnimation constantClip(String suffix, float y) {
        return new BedrockAnimation("anim.model." + suffix, 1.0, LoopMode.LOOP,
                Map.of("base", new BoneAnimation("base", null, new AnimationChannel.Keyframed(List.of(
                        Keyframe.plain(0.0, new Vec3(0.0F, y, 0.0F)),
                        Keyframe.plain(1.0, new Vec3(0.0F, y, 0.0F)))), null)));
    }

    private static void feed(MovementLayer layer, MovementState state, boolean aiming, boolean firing, int ticks) {
        for (int tick = 0; tick < ticks; tick++) {
            layer.update(state, TICK, true, aiming, firing);
        }
    }

    private static MovementState walking(double forward, double right) {
        return new MovementState(forward, right, false);
    }

    private static WeaponPose firePose() {
        return firePose(FIRE_Y);
    }

    private static WeaponPose firePose(float mainY) {
        return new WeaponPose("anim.model.fire", 0.05,
                Map.of("base", new SampledBone("base", new Vec3(0.0F, -0.34F, -4.46F),
                                new Vec3(0.0F, mainY, 0.0F), null),
                        "bolt2", new SampledBone("bolt2", null, new Vec3(0.0F, 0.0F, 4.41F), null),
                        "right_hand", new SampledBone("right_hand", Vec3.ZERO,
                                new Vec3(0.4F, -1.0F, 0.7F), new Vec3(1.0F, 1.5F, 1.0F)),
                        "ads_offset", new SampledBone("ads_offset", new Vec3(0.2F, 0.1F, 0.3F),
                                new Vec3(0.2F, 0.1F, 0.2F), null)),
                List.of());
    }

    private static WeaponPose idlePose() {
        return new WeaponPose("anim.model.idle", 0.0,
                Map.of("base", new SampledBone("base", Vec3.ZERO,
                                new Vec3(0.0625F, -0.1875F, 0.0F), null),
                        "ads_offset", new SampledBone("ads_offset", Vec3.ZERO, Vec3.ZERO, null)),
                List.of());
    }
}
