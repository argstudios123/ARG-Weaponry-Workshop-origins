package com.arg_studios.arg_weaponry.weapon.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;

/**
 * Firing while walking: the directional gait must stay, and the firing recoil must be added to it.
 *
 * <h2>The composition</h2>
 * <p>The firing clip is the base pose, so its {@code main} recoil is already there. The walking layer animates {@code main}
 * only; {@link WeaponPoseLayers#additively} adds that walk channel to the firing clip instead of replacing it. The firing
 * clip's {@code bolt2}, hands, {@code camera} and {@code ads_offset} are not touched by the walking layer, so they keep
 * their authored motion. The tests use a firing main of {@code y=2.4 / z=-4.46} and a walking main of {@code +-0.2}, so the
 * sum and the preserved channels are both unambiguous.</p>
 *
 * <p>The reference pose matters on the first shot and on a re-fire: the base is a cross-fade from idle or from the previous
 * firing pose. The first shot adds the walk to the raw firing clip (the idle's main is not re-added); a re-fire adds it to
 * the base transition (the old recoil fades into the new one instead of snapping to zero).</p>
 */
class MovementLayerFiringBlendTest {

    private static final double TICK = 0.05;
    private static final float FIRE_Y = 2.4F;
    private static final float FIRE_Z = -4.46F;

    @Test
    void theWalkingGaitIsPreservedForEveryDirectionWhileFiring() {
        MovementLayer layer = walkingLayer();
        WeaponPose fire = firePose(FIRE_Y);

        assertMain(layer, fire, 1.0, 0.0, "forward", 0.0F, 0.2F);
        assertMain(layer, fire, -1.0, 0.0, "backward", 0.0F, -0.2F);
        assertMain(layer, fire, 0.0, -1.0, "left", -0.2F, 0.0F);
        assertMain(layer, fire, 0.0, 1.0, "right", 0.2F, 0.0F);
    }

    @Test
    void diagonalWalkingKeepsBothDirectionalComponentsWhileFiring() {
        MovementLayer layer = walkingLayer();
        feed(layer, 1.0, 1.0, 24);
        WeaponPose walk = layer.pose(0.0);
        Vec3 walkMain = walk.bone("base").position();
        assertTrue(walkMain.x() > 0.02F, "the right component of a diagonal walk survives");
        assertTrue(walkMain.y() > 0.02F, "the forward component of a diagonal walk survives");

        WeaponPose combined = WeaponPoseLayers.composeWalkingFire(firePose(FIRE_Y), walk, firePose(FIRE_Y), false, 1.0F);
        Vec3 main = combined.bone("base").position();
        assertEquals(FIRE_Y + walkMain.y(), main.y(), 0.001F);
        assertEquals(walkMain.x(), main.x(), 0.001F);
        assertEquals(FIRE_Z, combined.bone("base").rotation().z(), 0.001F);
    }

    @Test
    void changingDirectionWhileFiringBlendsInsteadOfStepping() {
        MovementLayer layer = walkingLayer();
        feed(layer, 1.0, 0.0, 16);
        WeaponPose before = layer.pose(0.0);

        // A right input on top of the forward stride: the movement layer's direction weights are smoothed, so the
        // composed main must move through the blend instead of jumping from forward to right.
        double previousX = before.bone("base").position().x();
        double previousY = before.bone("base").position().y();
        WeaponPose initial = WeaponPoseLayers.composeWalkingFire(firePose(FIRE_Y), before, firePose(FIRE_Y), false, 1.0F);
        double maxStep = 0.0;
        double lastX = initial.bone("base").position().x();
        double lastY = initial.bone("base").position().y();
        for (int tick = 0; tick < 16; tick++) {
            layer.update(new MovementState(1.0, 1.0, false), TICK, true, false, true);
            WeaponPose combined = WeaponPoseLayers.composeWalkingFire(firePose(FIRE_Y), layer.pose(0.0),
                    firePose(FIRE_Y), false, 1.0F);
            Vec3 main = combined.bone("base").position();
            maxStep = Math.max(maxStep, Math.hypot(main.x() - lastX, main.y() - lastY));
            lastX = main.x();
            lastY = main.y();
        }
        assertTrue(lastX > previousX, "the right component grows through the direction change");
        assertTrue(maxStep < 0.12, "the fused gait changes continuously, not in one tick; max step " + maxStep);
    }

    @Test
    void startingAndStoppingFiringScalesOnlyTheWalkingDelta() {
        MovementLayer layer = walkingLayer();
        feed(layer, 1.0, 0.0, 20);
        WeaponPose walk = layer.pose(0.0);
        WeaponPose fire = firePose(FIRE_Y);

        WeaponPose atStart = WeaponPoseLayers.composeWalkingFire(fire, walk, fire, false, 0.0F);
        assertEquals(FIRE_Y, atStart.bone("base").position().y(), 0.001F,
                "the firing pose is exactly the base when the movement layer has not faded in");

        WeaponPose half = WeaponPoseLayers.composeWalkingFire(fire, walk, fire, false, 0.5F);
        assertEquals(FIRE_Y + walk.bone("base").position().y() * 0.5F,
                half.bone("base").position().y(), 0.001F);

        WeaponPose full = WeaponPoseLayers.composeWalkingFire(fire, walk, fire, false, 1.0F);
        assertEquals(FIRE_Y + walk.bone("base").position().y(),
                full.bone("base").position().y(), 0.001F);
        assertEquals(fire.bone("bolt2").position(), full.bone("bolt2").position(),
                "the bolt keeps the firing clip's authored motion");
    }

    @Test
    void theFirstShotDoesNotReintroduceTheIdleMainOffset() {
        MovementLayer layer = walkingLayer();
        feed(layer, 1.0, 0.0, 20);
        WeaponPose walk = layer.pose(0.0);
        WeaponPose idle = idlePose();
        WeaponPose fire = firePose(0.0F);

        WeaponPose combined = WeaponPoseLayers.composeWalkingFire(idle, walk, fire, false, 1.0F);
        assertEquals(walk.bone("base").position().y(), combined.bone("base").position().y(), 0.001F,
                "the idle main offset is not added back on the first shot");
        assertEquals(fire.bone("base").rotation().z(), combined.bone("base").rotation().z(), 0.001F,
                "the firing rotation is kept; the walk clip contributes no rotation in this fixture");
    }

    @Test
    void aReFireKeepsThePreviousRecoilUntilTheCrossFadeTakesOver() {
        MovementLayer layer = walkingLayer();
        feed(layer, 1.0, 0.0, 20);
        WeaponPose walk = layer.pose(0.0);

        // The controller chooses the base transition as the additive reference on a re-fire. Walking through a cross-fade
        // from the old recoil to the new one must never reset the main to the raw new clip's zero.
        for (float baseY : new float[]{2.4F, 1.8F, 1.2F, 0.6F, 0.0F}) {
            WeaponPose base = firePose(baseY);
            WeaponPose combined = WeaponPoseLayers.composeWalkingFire(base, walk, base, false, 1.0F);
            assertEquals(baseY + walk.bone("base").position().y(),
                    combined.bone("base").position().y(), 0.001F,
                    "the recoil cross-fade is preserved at " + baseY);
        }
    }

    @Test
    void continuousAutomaticFireKeepsTheWalkPhaseAndTheRecoilAdditive() {
        MovementLayer layer = rampedWalkingLayer();
        feed(layer, 1.0, 0.0, 6);
        WeaponPose firstWalk = layer.pose(0.0);
        feed(layer, 1.0, 0.0, 6);
        WeaponPose secondWalk = layer.pose(0.0);
        assertTrue(Math.abs(secondWalk.bone("base").position().y() - firstWalk.bone("base").position().y()) > 0.01F,
                "the walk phase keeps advancing between shots");

        WeaponPose firstShot = WeaponPoseLayers.composeWalkingFire(firePose(2.4F), firstWalk, firePose(2.4F), false, 1.0F);
        WeaponPose secondShot = WeaponPoseLayers.composeWalkingFire(firePose(0.0F), secondWalk, firePose(0.0F), false, 1.0F);
        assertEquals(2.4F + firstWalk.bone("base").position().y(),
                firstShot.bone("base").position().y(), 0.001F);
        assertEquals(secondWalk.bone("base").position().y(),
                secondShot.bone("base").position().y(), 0.001F);
        assertTrue(firstShot.bone("base").position().y() != secondShot.bone("base").position().y(),
                "the walking phase is not frozen by the second shot");
    }

    private static void assertMain(MovementLayer layer, WeaponPose fire, double forward, double right,
                                   String label, float expectedX, float expectedY) {
        feed(layer, forward, right, 24);
        WeaponPose walk = layer.pose(0.0);
        WeaponPose combined = WeaponPoseLayers.composeWalkingFire(fire, walk, fire, false, 1.0F);
        Vec3 main = combined.bone("base").position();
        assertEquals(expectedX, main.x(), 0.02F, label + " x");
        assertEquals(FIRE_Y + expectedY, main.y(), 0.02F, label + " y");
        assertEquals(FIRE_Z, combined.bone("base").rotation().z(), 0.02F, label + " keeps the firing roll");
        assertEquals(fire.bone("bolt2").position(), combined.bone("bolt2").position(),
                label + " keeps the firing bolt");
        assertEquals(fire.bone("right_hand").position(), combined.bone("right_hand").position(),
                label + " keeps the firing hand");
    }

    private static MovementLayer walkingLayer() {
        Map<String, BedrockAnimation> clips = new LinkedHashMap<>();
        clips.put(MovementLayer.WALK_FORWARD, clip("walk_forward", 1.0, 0.2F));
        clips.put(MovementLayer.WALK_BACKWARD, clip("walk_backward", 1.0, -0.2F));
        // The left/right clips put their value on x, the forward/backward clips on y: distinct signatures for the blend.
        clips.put(MovementLayer.WALK_LEFT, new BedrockAnimation("anim.model.walk_left", 1.0, LoopMode.LOOP,
                Map.of("base", new BoneAnimation("base", null, new AnimationChannel.Keyframed(List.of(
                        Keyframe.plain(0.0, new Vec3(-0.2F, 0.0F, 0.0F)),
                        Keyframe.plain(1.0, new Vec3(-0.2F, 0.0F, 0.0F)))), null))));
        clips.put(MovementLayer.WALK_RIGHT, new BedrockAnimation("anim.model.walk_right", 1.0, LoopMode.LOOP,
                Map.of("base", new BoneAnimation("base", null, new AnimationChannel.Keyframed(List.of(
                        Keyframe.plain(0.0, new Vec3(0.2F, 0.0F, 0.0F)),
                        Keyframe.plain(1.0, new Vec3(0.2F, 0.0F, 0.0F)))), null))));
        MovementLayer layer = new MovementLayer();
        layer.bind(new AnimationFile(new ResourceId("arg_pack", "firing_walk"), "", clips));
        return layer;
    }

    private static MovementLayer rampedWalkingLayer() {
        Map<String, BedrockAnimation> clips = new LinkedHashMap<>();
        clips.put(MovementLayer.WALK_FORWARD, new BedrockAnimation("anim.model.walk_forward", 1.0, LoopMode.LOOP,
                Map.of("base", new BoneAnimation("base", null, new AnimationChannel.Keyframed(List.of(
                        Keyframe.plain(0.0, new Vec3(0.0F, 0.0F, 0.0F)),
                        Keyframe.plain(1.0, new Vec3(0.0F, 0.4F, 0.0F)))), null))));
        clips.put(MovementLayer.WALK_BACKWARD, clip("walk_backward", 1.0, 0.0F));
        clips.put(MovementLayer.WALK_LEFT, clip("walk_left", 1.0, 0.0F));
        clips.put(MovementLayer.WALK_RIGHT, clip("walk_right", 1.0, 0.0F));
        MovementLayer layer = new MovementLayer();
        layer.bind(new AnimationFile(new ResourceId("arg_pack", "firing_walk_ramped"), "", clips));
        return layer;
    }

    private static BedrockAnimation clip(String suffix, double length, float y) {
        return new BedrockAnimation("anim.model." + suffix, length, LoopMode.LOOP,
                Map.of("base", new BoneAnimation("base", null, new AnimationChannel.Keyframed(List.of(
                        Keyframe.plain(0.0, new Vec3(0.0F, y, 0.0F)),
                        Keyframe.plain(length, new Vec3(0.0F, y, 0.0F)))), null)));
    }

    private static void feed(MovementLayer layer, double forward, double right, int ticks) {
        MovementState state = new MovementState(forward, right, false);
        for (int tick = 0; tick < ticks; tick++) {
            layer.update(state, TICK, true, false, true);
        }
    }

    private static WeaponPose firePose(float mainY) {
        return new WeaponPose("anim.model.fire", 0.05,
                Map.of("base", new SampledBone("base", new Vec3(0.0F, -0.34F, FIRE_Z),
                                new Vec3(0.0F, mainY, 0.0F), null),
                        "bolt2", new SampledBone("bolt2", null, new Vec3(0.0F, 0.0F, 4.41F), null),
                        "right_hand", new SampledBone("right_hand", Vec3.ZERO,
                                new Vec3(0.4F, -1.0F, 0.7F), new Vec3(1.0F, 1.5F, 1.0F))),
                List.of());
    }

    private static WeaponPose idlePose() {
        return new WeaponPose("anim.model.idle", 0.0,
                Map.of("base", new SampledBone("base", Vec3.ZERO,
                                new Vec3(0.0625F, -0.1875F, 0.0F), null),
                        "bolt2", new SampledBone("bolt2", null, Vec3.ZERO, null),
                        "right_hand", new SampledBone("right_hand", Vec3.ZERO, Vec3.ZERO,
                                new Vec3(1.0F, 1.5F, 1.0F))),
                List.of());
    }
}
