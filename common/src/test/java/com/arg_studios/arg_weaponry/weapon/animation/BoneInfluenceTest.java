package com.arg_studios.arg_weaponry.weapon.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.weapon.model.ModelBoneNames;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

/**
 * The ownership matrix and the per-bone ramp that makes procedural layers yield.
 *
 * <p>Every case is the pure pipeline: clips in, ownership out; ownership plus a layer in, per-channel weights out; weights
 * plus a base pose in, the drawn pose out. No client type is involved.</p>
 */
class BoneInfluenceTest {

    private static final Vec3 ZERO = new Vec3(0.0F, 0.0F, 0.0F);

    @Test
    void noTrackMeansTheProceduralLayerKeepsControl() {
        BoneInfluence influence = BoneInfluence.of(List.of());
        assertTrue(influence.isEmpty());
        assertEquals(0.0F, influence.weight("left_hand"));

        ProceduralBlendBank bank = new ProceduralBlendBank();
        ProceduralBlendBank.Weights weights = bank.advance(layer(), influence, 1.0F, 0.0, 0.0, 0.0);
        assertEquals(1.0F, weights.weight("left_hand", ChannelKind.POSITION));
    }

    @Test
    void anAnimatedBoneYieldsWhileItsKeyframesRun() {
        BoneInfluence influence = influence(0.5, clip("a", trackSpan("left_hand", 0.0, 1.0)));
        assertEquals(1.0F, influence.weight("left_hand", ChannelKind.ROTATION));
        assertEquals(0.0F, influence.weight("right_hand"));

        ProceduralBlendBank.Weights weights = new ProceduralBlendBank().advance(layer(), influence, 1.0F, 0.0, 0.0, 0.0);
        assertEquals(0.0F, weights.weight("left_hand", ChannelKind.ROTATION));
    }

    @Test
    void bonesTheAnimationDoesNotKeyAreUnaffected() {
        BoneInfluence influence = influence(0.5, clip("a", trackSpan("bolt", 0.0, 1.0)));
        ProceduralBlendBank.Weights weights = new ProceduralBlendBank().advance(layer(), influence, 1.0F, 0.0, 0.0, 0.0);
        assertEquals(1.0F, weights.weight("left_hand", ChannelKind.POSITION));
        assertEquals(1.0F, weights.weight("left_hand", ChannelKind.ROTATION));
        assertEquals(0.0F, influence.weight("left_hand"));
    }

    @Test
    void controlReturnsAfterTheLastKeyframe() {
        BedrockAnimation clip = clip("a", trackSpan("left_hand", 0.2, 0.6));
        double edge = BoneInfluence.EDGE_SECONDS;
        assertEquals(0.0F, influence(0.2 - edge - 0.01, clip).weight("left_hand"), "before the approach window");
        assertEquals(1.0F, influence(0.4, clip).weight("left_hand"), "inside the span");
        assertEquals(0.0F, influence(0.6 + edge + 0.01, clip).weight("left_hand"), "after the release window");
    }

    @Test
    void channelsAreEvaluatedIndependently() {
        BedrockAnimation clip = clip("a", new BoneAnimation("left_hand", null,
                keyframed(0.0, 1.0), null));
        BoneInfluence influence = influence(0.5, clip);
        assertEquals(1.0F, influence.weight("left_hand", ChannelKind.POSITION));
        assertEquals(0.0F, influence.weight("left_hand", ChannelKind.ROTATION));
    }

    @Test
    void twoAnimationsOwnDifferentBonesIndependently() {
        BoneInfluence influence = BoneInfluence.of(List.of(
                new BoneInfluence.Track(clip("a", trackSpan("left_hand", 0.0, 1.0)), 0.5, 1.0F),
                new BoneInfluence.Track(clip("b", trackSpan("right_hand", 0.0, 1.0)), 0.5, 1.0F)));
        assertEquals(1.0F, influence.weight("left_hand"));
        assertEquals(1.0F, influence.weight("right_hand"));
        assertEquals(0.0F, influence.weight("magazine"));
    }

    @Test
    void anOverlappingAnimationNeverRestoresTooEarly() {
        BoneInfluence influence = BoneInfluence.of(List.of(
                new BoneInfluence.Track(clip("short", trackSpan("left_hand", 0.0, 0.5)), 0.75, 1.0F),
                new BoneInfluence.Track(clip("long", trackSpan("left_hand", 0.0, 2.0)), 0.75, 1.0F)));
        assertEquals(1.0F, influence.weight("left_hand"),
                "the longer track still owns the bone after the shorter one ended");
    }

    @Test
    void anInterruptedAnimationFadesInsteadOfSnapping() {
        ProceduralBlendBank bank = new ProceduralBlendBank();
        BoneInfluence owned = influence(0.5, clip("a", trackSpan("left_hand", 0.0, 1.0)));
        ProceduralBlendBank.Weights first = bank.advance(layer(), owned, 1.0F, 0.1, 0.2, 0.2);
        assertEquals(0.0F, first.weight("left_hand", ChannelKind.POSITION), "an owned channel gives way at once");
        ProceduralBlendBank.Weights half = bank.advance(layer(), BoneInfluence.NONE, 1.0F, 0.1, 0.2, 0.2);
        assertEquals(0.5F, half.weight("left_hand", ChannelKind.POSITION), 1.0E-4F,
                "a frame half as long as the blend restores half the channel, not all of it");
        ProceduralBlendBank.Weights done = bank.advance(layer(), BoneInfluence.NONE, 1.0F, 0.1, 0.2, 0.2);
        assertEquals(1.0F, done.weight("left_hand", ChannelKind.POSITION), 1.0E-4F);
    }

    @Test
    void theLayerStillMovesTheBoneWhenItOwnsIt() {
        WeaponPose base = new WeaponPose("idle", 0.0, Map.of(), List.of());
        WeaponPose layer = new WeaponPose("grip", 0.0, Map.of("left_hand",
                new SampledBone("left_hand", null, new Vec3(0.0F, -2.0F, 0.0F), null)), List.of());
        ProceduralBlendBank.Weights weights = new ProceduralBlendBank()
                .advance(layer, BoneInfluence.NONE, 1.0F, 0.0, 0.0, 0.0);
        WeaponPose composed = WeaponPoseLayers.overlay(base, layer, weights);
        assertEquals(-2.0F, composed.bone("left_hand").position().y());
        assertFalse(composed.isEmpty());
    }

    @Test
    void aBoneOwnedByAnAnimationKeepsTheAnimatedValue() {
        WeaponPose base = new WeaponPose("reload", 0.0, Map.of("left_hand",
                new SampledBone("left_hand", new Vec3(10.0F, 0.0F, 0.0F), ZERO, null)), List.of());
        WeaponPose layer = new WeaponPose("grip", 0.0, Map.of("left_hand",
                new SampledBone("left_hand", new Vec3(90.0F, 0.0F, 0.0F), new Vec3(0.0F, -2.0F, 0.0F), null)),
                List.of());
        BoneInfluence influence = influence(0.5, clip("reload",
                new BoneAnimation("left_hand", keyframed(0.0, 1.0), keyframed(0.0, 1.0), null)));
        ProceduralBlendBank.Weights weights = new ProceduralBlendBank()
                .advance(layer, influence, 1.0F, 0.0, 0.0, 0.0);
        WeaponPose composed = WeaponPoseLayers.overlay(base, layer, weights);
        assertEquals(10.0F, composed.bone("left_hand").rotation().x(), "the animation keeps its rotation");
        assertEquals(0.0F, composed.bone("left_hand").position().y(), "and its position");
    }

    @Test
    void bothArmsYieldWhenTheirOwnBonesAreAnimated() {
        String leftArm = armBone(ModelBoneNames.ArmSide.LEFT);
        String rightArm = armBone(ModelBoneNames.ArmSide.RIGHT);
        BoneInfluence influence = BoneInfluence.of(List.of(
                new BoneInfluence.Track(clip("a", trackSpan(leftArm, 0.0, 1.0)), 0.5, 1.0F),
                new BoneInfluence.Track(clip("b", trackSpan(rightArm, 0.0, 1.0)), 0.5, 1.0F))).armsOnly();
        assertEquals(1.0F, influence.weight(leftArm));
        assertEquals(1.0F, influence.weight(rightArm));

        ProceduralBlendBank.Weights weights = new ProceduralBlendBank()
                .advance(armLayer(leftArm, rightArm), influence, 1.0F, 0.0, 0.0, 0.0, ModelBoneNames::isArmBone);
        assertEquals(0.0F, weights.weight(leftArm, ChannelKind.ROTATION));
        assertEquals(0.0F, weights.weight(rightArm, ChannelKind.ROTATION));
    }

    @Test
    void oneArmYieldsWithoutTakingTheOtherWithIt() {
        String leftArm = armBone(ModelBoneNames.ArmSide.LEFT);
        String rightArm = armBone(ModelBoneNames.ArmSide.RIGHT);
        BoneInfluence influence = influence(0.5, clip("a", trackSpan(leftArm, 0.0, 1.0))).armsOnly();
        ProceduralBlendBank.Weights weights = new ProceduralBlendBank()
                .advance(armLayer(leftArm, rightArm), influence, 1.0F, 0.0, 0.0, 0.0, ModelBoneNames::isArmBone);
        assertEquals(0.0F, weights.weight(leftArm, ChannelKind.ROTATION));
        assertEquals(1.0F, weights.weight(rightArm, ChannelKind.ROTATION), "the other arm keeps full control");
    }

    @Test
    void ordinaryWeaponBonesAreNeverOwned() {
        for (String bone : List.of("magazine", "bolt", "trigger", "sights", "base", "gunbody")) {
            BoneInfluence influence = influence(0.5, clip("a", trackSpan(bone, 0.0, 1.0))).armsOnly();
            assertTrue(influence.isEmpty(), "'" + bone + "' is not an arm, so it owns nothing");
            assertEquals(0.0F, influence.weight(bone));
        }
    }

    @Test
    void aProcedureOnAnOrdinaryBoneKeepsFullControlWhileAnArmYields() {
        String leftArm = armBone(ModelBoneNames.ArmSide.LEFT);
        WeaponPose layer = new WeaponPose("procedural", 0.0, Map.of(
                leftArm, new SampledBone(leftArm, new Vec3(90.0F, 0.0F, 0.0F), ZERO, null),
                "bolt", new SampledBone("bolt", null, new Vec3(0.0F, -1.0F, 0.0F), null)), List.of());
        BoneInfluence influence = influence(0.5, clip("reload", new BoneAnimation(leftArm,
                keyframed(0.0, 1.0), keyframed(0.0, 1.0), null))).armsOnly();
        ProceduralBlendBank.Weights weights = new ProceduralBlendBank()
                .advance(layer, influence, 1.0F, 0.0, 0.0, 0.0, ModelBoneNames::isArmBone);
        assertEquals(0.0F, weights.weight(leftArm, ChannelKind.ROTATION));
        assertEquals(1.0F, weights.weight("bolt", ChannelKind.POSITION),
                "a non-arm bone is not managed by this system and keeps its procedural value");
    }

    @Test
    void theArmRuleIsTheRenderersOwn() {
        assertEquals(ModelBoneNames.ArmSide.LEFT, ModelBoneNames.armSideOf(armBone(ModelBoneNames.ArmSide.LEFT)));
        assertEquals(ModelBoneNames.ArmSide.RIGHT, ModelBoneNames.armSideOf(armBone(ModelBoneNames.ArmSide.RIGHT)));
        assertFalse(ModelBoneNames.isArmBone("bolt"));
        assertFalse(ModelBoneNames.isArmBone("magazine"));
    }

    private static String armBone(ModelBoneNames.ArmSide side) {
        return side == ModelBoneNames.ArmSide.LEFT ? "left_hand" : "right_hand";
    }

    private static WeaponPose armLayer(String leftArm, String rightArm) {
        return new WeaponPose("procedural", 0.0, Map.of(
                leftArm, new SampledBone(leftArm, new Vec3(90.0F, 0.0F, 0.0F), new Vec3(0.0F, -1.0F, 0.0F), null),
                rightArm, new SampledBone(rightArm, new Vec3(45.0F, 0.0F, 0.0F), new Vec3(0.0F, -1.0F, 0.0F), null)),
                List.of());
    }

    private static WeaponPose layer() {
        return new WeaponPose("grip", 0.0, Map.of("left_hand",
                new SampledBone("left_hand", new Vec3(90.0F, 0.0F, 0.0F), new Vec3(0.0F, -1.0F, 0.0F), null)),
                List.of());
    }

    @Test
    void aOneShotTrackHoldsItsLastPoseUntilTheClipEnds() {
        BedrockAnimation clip = clip("a", trackSpan("left_hand", 0.2, 0.6));
        double edge = BoneInfluence.EDGE_SECONDS;
        assertEquals(1.0F, influenceHolding(0.9, clip).weight("left_hand"), 1.0E-4F,
                "the authored hold keeps full influence after the last keyframe");
        assertEquals(1.0F, influenceHolding(2.0, clip).weight("left_hand"), 1.0E-4F,
                "and through the clip's own end");
        assertEquals(0.0F, influenceHolding(2.0 + edge + 0.01, clip).weight("left_hand"), 1.0E-4F,
                "the clip releases the arm once it is over");
        assertEquals(1.0F, influenceHolding(0.2, clip).weight("left_hand"), 1.0E-4F,
                "the first keyframe is still approached exactly like before");
    }

    @Test
    void aLoopingTrackStillReleasesAtItsLastKeyframe() {
        BedrockAnimation clip = clip("a", trackSpan("left_hand", 0.2, 0.6));
        double edge = BoneInfluence.EDGE_SECONDS;
        // The three-argument form is the looping/legacy release rule; the shipped looping clips rely on it so the wrap is
        // continuous when a gesture ends mid-loop.
        assertEquals(0.0F, influence(0.6 + edge + 0.01, clip).weight("left_hand"), 1.0E-4F,
                "a looping track releases before the wrap");
    }

    @Test
    void theEffectiveLoopModeDecidesTheReleaseNotTheDeclaration() {
        // The attachment screen's start/end clips declare "loop": true but are played once. The caller owns the effective
        // mode, so the same clip holds when it is played once and releases when it is looped.
        BedrockAnimation declaredLoop = new BedrockAnimation("a", 2.0, LoopMode.LOOP,
                Map.of("left_hand", trackSpan("left_hand", 0.2, 0.6)));
        double edge = BoneInfluence.EDGE_SECONDS;
        assertEquals(1.0F, influenceHolding(0.9, declaredLoop).weight("left_hand"), 1.0E-4F,
                "played once, the declared-loop clip holds its authored pose");
        assertEquals(0.0F, influence(0.6 + edge + 0.01, declaredLoop).weight("left_hand"), 1.0E-4F,
                "played as a loop, it releases before the wrap");
    }

    private static BoneInfluence influence(double time, BedrockAnimation clip) {
        return BoneInfluence.of(List.of(new BoneInfluence.Track(clip, time, 1.0F)));
    }

    private static BoneInfluence influenceHolding(double time, BedrockAnimation clip) {
        return BoneInfluence.of(List.of(new BoneInfluence.Track(clip, time, 1.0F, true)));
    }

    private static BedrockAnimation clip(String name, BoneAnimation bone) {
        return new BedrockAnimation(name, 2.0, null, Map.of(bone.boneName(), bone));
    }

    private static BoneAnimation trackSpan(String bone, double first, double last) {
        // A bone that moves is keyed on both channels, which is what makes a positional layout yield as well.
        return new BoneAnimation(bone, keyframed(first, last), keyframed(first, last), null);
    }

    private static AnimationChannel keyframed(double first, double last) {
        return new AnimationChannel.Keyframed(List.of(Keyframe.plain(first, ZERO), Keyframe.plain(last, ZERO)));
    }

    // --- keyframe boundaries -----------------------------------------------------------------------------------

    @Test
    void theFirstKeyframeIsApproachedOverTheEdgeWindow() {
        BedrockAnimation clip = clip("a", trackSpan("left_hand", 0.4, 1.0));
        double edge = Math.min(BoneInfluence.EDGE_SECONDS, 0.3);
        assertEquals(0.0F, influence(0.4 - edge - 0.01, clip).weight("left_hand"), 1.0E-4F);
        assertEquals(0.5F, influence(0.4 - edge / 2.0, clip).weight("left_hand"), 1.0E-3F,
                "half way through the approach the animation owns half the channel");
        assertEquals(1.0F, influence(0.4, clip).weight("left_hand"), 1.0E-4F, "the first keyframe owns fully");
    }

    @Test
    void theLastKeyframeIsLeftOverTheEdgeWindow() {
        BedrockAnimation clip = clip("a", trackSpan("left_hand", 0.4, 1.0));
        double edge = Math.min(BoneInfluence.EDGE_SECONDS, 0.3);
        assertEquals(1.0F, influence(1.0, clip).weight("left_hand"), 1.0E-4F, "the last keyframe owns fully");
        assertEquals(0.5F, influence(1.0 + edge / 2.0, clip).weight("left_hand"), 1.0E-3F,
                "half way through the release the animation owns half the channel");
        assertEquals(0.0F, influence(1.0 + edge + 0.01, clip).weight("left_hand"), 1.0E-4F);
    }

    @Test
    void theProceduralWeightFadesOutBeforeTheFirstKeyframeAndBackInAfterTheLast() {
        ProceduralBlendBank bank = new ProceduralBlendBank();
        double edge = Math.min(BoneInfluence.EDGE_SECONDS, 0.3);
        BedrockAnimation clip = clip("a", trackSpan("left_hand", 0.4, 1.0));
        String arm = "left_hand";
        ProceduralBlendBank.Weights full = bank.advance(layer(), BoneInfluence.NONE, 1.0F, 1.0, 0.2, 0.2);
        assertEquals(1.0F, full.weight(arm, ChannelKind.ROTATION), 1.0E-4F);
        ProceduralBlendBank.Weights approaching = bank.advance(layer(), influence(0.4 - edge / 2.0, clip), 1.0F, 0.1,
                0.2, 0.2);
        float midway = approaching.weight(arm, ChannelKind.ROTATION);
        assertTrue(midway > 0.0F && midway < 1.0F, "the layer is part way out, not snapped: " + midway);
        ProceduralBlendBank.Weights owned = bank.advance(layer(), influence(0.7, clip), 1.0F, 0.1, 0.2, 0.2);
        assertEquals(0.0F, owned.weight(arm, ChannelKind.ROTATION), 1.0E-4F, "at full ownership the layer is out");
        ProceduralBlendBank.Weights released = bank.advance(layer(), influence(1.0 + edge + 0.01, clip), 1.0F, 0.1, 0.2,
                0.2);
        assertTrue(released.weight(arm, ChannelKind.ROTATION) > 0.0F, "and it comes back once the track is over");
    }

    @Test
    void theScaleChannelYieldsIndependently() {
        BedrockAnimation clip = clip("a", new BoneAnimation("left_hand", null, null, keyframed(0.0, 1.0)));
        BoneInfluence influence = influence(0.5, clip);
        assertEquals(1.0F, influence.weight("left_hand", ChannelKind.SCALE));
        assertEquals(0.0F, influence.weight("left_hand", ChannelKind.ROTATION));
        assertEquals(0.0F, influence.weight("left_hand", ChannelKind.POSITION));
    }

    @Test
    void theTwoArmsUseTheirOwnRanges() {
        String left = armBone(ModelBoneNames.ArmSide.LEFT);
        String right = armBone(ModelBoneNames.ArmSide.RIGHT);
        BedrockAnimation clip = clip("a", trackSpan(left, 0.0, 0.5));
        BedrockAnimation other = clip("b", trackSpan(right, 1.0, 1.5));
        BoneInfluence early = BoneInfluence.of(List.of(new BoneInfluence.Track(clip, 0.25, 1.0F),
                new BoneInfluence.Track(other, 0.25, 1.0F))).armsOnly();
        assertEquals(1.0F, early.weight(left));
        assertEquals(0.0F, early.weight(right));
        BoneInfluence late = BoneInfluence.of(List.of(new BoneInfluence.Track(clip, 1.25, 1.0F),
                new BoneInfluence.Track(other, 1.25, 1.0F))).armsOnly();
        assertEquals(0.0F, late.weight(left));
        assertEquals(1.0F, late.weight(right));
    }

    @Test
    void aWeaponOnlyAnimationLeavesBothArmsToTheProceduralLayer() {
        BoneInfluence influence = influence(0.5, clip("a", trackSpan("bolt", 0.0, 1.0))).armsOnly();
        assertTrue(influence.isEmpty());
        ProceduralBlendBank.Weights weights = new ProceduralBlendBank().advance(armLayer("left_hand", "right_hand"),
                influence, 1.0F, 1.0, 0.2, 0.2, ModelBoneNames::isArmBone);
        assertEquals(1.0F, weights.weight("left_hand", ChannelKind.ROTATION));
        assertEquals(1.0F, weights.weight("right_hand", ChannelKind.ROTATION));
    }

    @Test
    void aSingleKeyframeTrackHoldsItsOffsetForTheWholeClip() {
        BedrockAnimation clip = clip("a", new BoneAnimation("left_hand",
                new AnimationChannel.Keyframed(List.of(Keyframe.plain(0.5, ZERO))), null, null));
        // The sampler holds a single keyframe at every time, so the additive layer holds it for the whole clip too. It is
        // still bounded by the clip: outside its length the layer releases the channel like any other track.
        assertEquals(1.0F, influence(0.0, clip).weight("left_hand"), 1.0E-4F);
        assertEquals(1.0F, influence(0.5, clip).weight("left_hand"), 1.0E-4F);
        assertEquals(1.0F, influence(2.0, clip).weight("left_hand"), 1.0E-4F);
        assertEquals(0.0F, influence(2.0 + BoneInfluence.EDGE_SECONDS + 0.01, clip).weight("left_hand"), 1.0E-4F);
    }

    @Test
    void aConstantTrackHoldsItsOffsetForTheWholeClip() {
        BedrockAnimation clip = clip("a", new BoneAnimation("left_hand",
                new AnimationChannel.Constant(ZERO, false), null, null));
        assertEquals(1.0F, influence(0.0, clip).weight("left_hand"), 1.0E-4F);
        assertEquals(1.0F, influence(1.0, clip).weight("left_hand"), 1.0E-4F);
        assertEquals(1.0F, influence(2.0, clip).weight("left_hand"), 1.0E-4F);
        assertEquals(0.0F, influence(2.0 + BoneInfluence.EDGE_SECONDS + 0.01, clip).weight("left_hand"), 1.0E-4F);
        assertEquals(0.0F, influence(1.0, clip).weight("left_hand", ChannelKind.POSITION),
                "a channel the clip does not declare is not affected by its neighbour");
    }

    @Test
    void aLoopingClipIsJudgeAtItsWrappedTime() {
        BedrockAnimation loop = new BedrockAnimation("a", 2.0, LoopMode.LOOP,
                Map.of("left_hand", trackSpan("left_hand", 0.0, 0.4)));
        double wrapped = AnimationTime.resolve(loop, 2.1);
        assertEquals(0.1, wrapped, 1.0E-6, "a looping clip wraps into its own length");
        assertEquals(1.0F, influence(wrapped, loop).weight("left_hand"));
    }

    @Test
    void aCrossFadeKeepsTheOutgoingClipOwned() {
        String left = armBone(ModelBoneNames.ArmSide.LEFT);
        BoneInfluence outgoing = influence(0.5, clip("out", trackSpan(left, 0.0, 1.0))).armsOnly();
        BoneInfluence incoming = BoneInfluence.NONE;
        assertEquals(1.0F, incoming.union(outgoing).weight(left), "a bone the fading clip keyed stays owned");
        assertTrue(BoneInfluence.NONE.union(BoneInfluence.NONE).isEmpty());
    }

    @Test
    void theRampIsNotStaleAfterTheClipEnds() {
        ProceduralBlendBank bank = new ProceduralBlendBank();
        String arm = "left_hand";
        bank.advance(layer(), influence(0.5, clip("a", trackSpan(arm, 0.0, 1.0))), 1.0F, 0.1, 0.2, 0.2);
        bank.advance(layer(), BoneInfluence.NONE, 1.0F, 0.1, 0.2, 0.2);
        ProceduralBlendBank.Weights restored = bank.advance(layer(), BoneInfluence.NONE, 1.0F, 0.1, 0.2, 0.2);
        assertEquals(1.0F, restored.weight(arm, ChannelKind.ROTATION), 1.0E-4F, "the clip ending hands the arm back");
        bank.reset();
        ProceduralBlendBank.Weights afterReset = bank.advance(layer(), BoneInfluence.NONE, 1.0F, 0.1, 0.2, 0.2);
        assertEquals(0.5F, afterReset.weight(arm, ChannelKind.ROTATION), 1.0E-4F,
                "a reset starts the ramp from scratch instead of resuming a stale weight");
    }
}
