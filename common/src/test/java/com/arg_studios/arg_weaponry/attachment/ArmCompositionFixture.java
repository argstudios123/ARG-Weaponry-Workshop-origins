package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.connector.AttachmentConnector;
import com.arg_studios.arg_weaponry.attachment.connector.ConnectorCatalog;
import com.arg_studios.arg_weaponry.attachment.connector.ConnectorResolver;
import com.arg_studios.arg_weaponry.attachment.connector.ConnectorTransform;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentDefinitionLoader;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentLoadResult;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.client.render.WeaponModelCache;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.animation.AnimationFile;
import com.arg_studios.arg_weaponry.weapon.animation.AnimationSampler;
import com.arg_studios.arg_weaponry.weapon.animation.BedrockAnimation;
import com.arg_studios.arg_weaponry.weapon.animation.BedrockAnimationParser;
import com.arg_studios.arg_weaponry.weapon.animation.BoneInfluence;
import com.arg_studios.arg_weaponry.weapon.animation.SampledBone;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import com.arg_studios.arg_weaponry.weapon.grip.ArmPoseComposition;
import com.arg_studios.arg_weaponry.weapon.grip.GripPoseGeometry;
import com.arg_studios.arg_weaponry.weapon.model.BoneTransformPolicy;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.RotationConvention;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import com.google.gson.JsonObject;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * The shipped M100 DMR, its shipped skeleton grip and its shipped animation file, wired the way the renderer wires them.
 *
 * <p>Every regression test in this package builds the pipeline from this fixture, so the assertions run against the real
 * content: the real locator, the real connector chain, the real keyframes. Only the client-only pieces (the {@code ItemStack}
 * that carries the installed attachments and the {@code PoseStack}) are replaced; the transform arithmetic is the production
 * arithmetic.</p>
 */
final class ArmCompositionFixture {

    static final String WEAPON = "weapons/dmrs/m100_dmr/m100_dmr";
    static final String GRIP = "arg_pack:skeleton_grip";
    static final String LEFT = "left_hand";
    static final String RIGHT = "right_hand";
    static final String ROOT = "base";

    final ContentPack pack;
    final WeaponModel weapon;
    final WeaponModel grip;
    final AttachmentConnector host;
    final AttachmentConnector own;
    final ModelBone locator;
    final AnimationFile animations;

    ArmCompositionFixture(Path root) throws Exception {
        pack = ShippedPackFixture.copyInto(root);
        weapon = WeaponModelCache.instance().get(pack, new ResourceId("arg_pack", WEAPON));
        AttachmentRegistry registry = registry(pack);
        grip = ConnectorCatalog.instance().model(pack, registry.find(GRIP).orElseThrow().model());
        own = ConnectorResolver.find(grip, "grip");
        host = ConnectorResolver.find(weapon, "grip");
        locator = grip.bone("hand_grip");
        animations = animations(pack);
        assertNotNull(weapon, "the shipped M100 model parses");
        assertNotNull(grip, "the shipped skeleton grip model parses");
        assertNotNull(own, "the skeleton grip declares its connector");
        assertNotNull(host, "the M100 declares the grip mount");
        assertNotNull(locator, "the skeleton grip declares hand_grip");
        assertNotNull(animations, "the shipped animation file parses");
    }

    /** @return the pose the shipped idle clip holds, which is the rest pose every clip is authored against */
    WeaponPose reference() {
        return sample("anim.model.idle", 0.0);
    }

    /** @return the sampled pose of a clip from the shipped animation file */
    WeaponPose sample(String clip, double seconds) {
        BedrockAnimation animation = animations.animations().get(clip);
        assertNotNull(animation, clip + " is a shipped clip");
        return WeaponPose.fromSampledAnimation(AnimationSampler.sample(animation, seconds));
    }

    /** @return the additive influence of one shipped clip at one time, as the animator reports it */
    BoneInfluence influence(String clip, double seconds) {
        BedrockAnimation animation = animations.animations().get(clip);
        assertNotNull(animation, clip + " is a shipped clip");
        return BoneInfluence.of(List.of(new BoneInfluence.Track(animation, seconds, 1.0F))).armsOnly();
    }

    /** @return the dynamic grip base of the support arm, solved against the shipped locator and the static weapon chain */
    WeaponPose base() {
        return base((WeaponPose) null, locator);
    }

    /**
     * @param visible the pose the weapon is drawn with, or {@code null} for the static chain
     * @return the base solved under that pose, so the palm follows the animated weapon the hand is attached to
     */
    WeaponPose base(WeaponPose visible) {
        return base(visible, locator);
    }

    /** @return the dynamic grip base of the support arm, solved against a specific locator bone */
    WeaponPose base(ModelBone locatorBone) {
        return base(null, locatorBone);
    }

    WeaponPose base(WeaponPose visible, ModelBone locatorBone) {
        return basePose(placement(visible, locatorBone), referenceScale());
    }

    /** @return the rest-pose scale channel of the support arm, which is the base grip's scale */
    Vec3 referenceScale() {
        SampledBone referenceArm = reference().bone(LEFT);
        return referenceArm == null ? null : referenceArm.scale();
    }

    /**
     * @param shift how far to move the shipped locator's pivot
     * @return a locator bone identical to the shipped one but translated, standing in for a different attachment
     */
    ModelBone shiftedLocator(Vec3 shift) {
        return new ModelBone(locator.name(), locator.parent(),
                new Vec3(locator.pivot().x() + shift.x(), locator.pivot().y() + shift.y(),
                        locator.pivot().z() + shift.z()),
                locator.rotation(), locator.meshes(), locator.children());
    }

    /** @return the base pose channels of a solved placement, carrying the scale the base applies */
    static WeaponPose basePose(GripPoseGeometry.Placement placement, Vec3 scale) {
        SampledBone bone = new SampledBone(placement.armBone(), placement.rotation(), placement.offset(), scale);
        return new WeaponPose("grip_base", 0.0, Map.of(placement.armBone(), bone), List.of());
    }

    /** @return the placement of the shipped locator, for assertions about the locator point itself */
    GripPoseGeometry.Placement placement() {
        return placement(null, locator);
    }

    GripPoseGeometry.Placement placement(WeaponPose visible) {
        return placement(visible, locator);
    }

    GripPoseGeometry.Placement placement(ModelBone locatorBone) {
        return placement(null, locatorBone);
    }

    GripPoseGeometry.Placement placement(WeaponPose visible, ModelBone locatorBone) {
        SampledBone referenceArm = reference().bone(LEFT);
        GripPoseGeometry.Placement placement = GripPoseGeometry.place(weapon, visible, reference(), weapon.bone(LEFT),
                grip, host, own, locatorBone, referenceArm == null ? null : referenceArm.rotation(), referenceScale());
        assertNotNull(placement, "the locator resolves");
        return placement;
    }

    /** Composes one shipped clip at one time against the dynamic grip base solved under that same pose. */
    WeaponPose compose(String clip, double seconds) {
        WeaponPose authored = sample(clip, seconds);
        return compose(authored, influence(clip, seconds), base(authored), null, 0.0F, 1.0F);
    }

    /** Composes one shipped clip at one time against a specific base and override. */
    WeaponPose compose(String clip, double seconds, WeaponPose base, WeaponPose override, float overrideWeight) {
        WeaponPose authored = sample(clip, seconds);
        return compose(authored, influence(clip, seconds), base, override, overrideWeight, 1.0F);
    }

    /**
     * Composes a clip the way a controller that owns its own playback draws it, with an explicit effective loop mode.
     *
     * <p>This is the attachment screen's path: start/end are played once (a track that stops keying before the clip ends
     * holds its last pose), while the loop clip is played as a loop (a gesture ending mid-loop is released before the wrap).</p>
     */
    WeaponPose composeScreen(String clip, double seconds, boolean holdsToClipEnd) {
        WeaponPose authored = sample(clip, seconds);
        return compose(authored, screenInfluence(clip, seconds, holdsToClipEnd), base(authored), null, 0.0F, 1.0F);
    }

    /** @return the additive influence a controller that owns the clip reports for it at one time */
    BoneInfluence screenInfluence(String clip, double seconds, boolean holdsToClipEnd) {
        BedrockAnimation animation = animations.animations().get(clip);
        return BoneInfluence.of(List.of(new BoneInfluence.Track(animation, seconds, 1.0F, holdsToClipEnd)))
                .armsOnly();
    }

    /**
     * Composes a cross-fade between two clips exactly as the animator presents it: the blended visible pose and the union of
     * both clips' additive influence, over the base solved under that blended pose.
     */
    WeaponPose composeCrossFade(WeaponPose fromAuthored, BoneInfluence fromInfluence, WeaponPose toAuthored,
                                BoneInfluence toInfluence, float weight) {
        WeaponPose visible = blend(fromAuthored, toAuthored, weight);
        return compose(visible, fromInfluence.union(toInfluence), base(visible), null, 0.0F, 1.0F);
    }

    WeaponPose compose(WeaponPose authored, BoneInfluence influence, WeaponPose base, WeaponPose override,
                       float overrideWeight, float gripWeight) {
        return ArmPoseComposition.compose(weapon, authored, reference(), base, override, influence, overrideWeight,
                gripWeight);
    }

    /** @return the sampled pose of any animation, shipped or synthetic */
    static WeaponPose sample(BedrockAnimation clip, double seconds) {
        return WeaponPose.fromSampledAnimation(AnimationSampler.sample(clip, seconds));
    }

    /** @return the additive influence of any animation, shipped or synthetic */
    static BoneInfluence influence(BedrockAnimation clip, double seconds) {
        return BoneInfluence.of(List.of(new BoneInfluence.Track(clip, seconds, 1.0F))).armsOnly();
    }

    /**
     * Parses one synthetic clip from the same Bedrock shape the shipped file uses.
     *
     * <p>Used only where the shipped content has no equivalent - an arm track that keys one side and not the other, a
     * constant non-rest pose, or a channel that is deliberately absent.</p>
     */
    static BedrockAnimation syntheticClip(String name, String json) throws Exception {
        JsonObject root = JsoncReader.parse("{\"animations\": {\"" + name + "\": " + json + "}}").getAsJsonObject();
        AnimationFile file = BedrockAnimationParser.parse("test", new ResourceId("arg_pack", "synthetic/test"),
                "synthetic", root, new ValidationReport());
        BedrockAnimation clip = file.animations().get(name);
        assertNotNull(clip, "the synthetic clip parses: " + name);
        return clip;
    }

    /**
     * @return the 4x4 transform the renderer builds for a bone from the evaluated channels, including the authored scale
     */
    static Matrix4f boneMatrix(ModelBone bone, SampledBone sampled) {
        Vec3 position = sampled == null ? null : sampled.position();
        Vec3 rotation = sampled == null ? null : sampled.rotation();
        Vec3 scale = sampled == null ? null : sampled.scale();
        Matrix4f matrix = new Matrix4f();
        for (BoneTransformPolicy.Step step : BoneTransformPolicy.steps(bone, position, rotation, scale)) {
            Vec3 value = step.value();
            switch (step.kind()) {
                case TRANSLATE -> matrix.translate(value.x(), value.y(), value.z());
                case ROTATE_Z -> matrix.rotateZ((float) Math.toRadians(value.z()));
                case ROTATE_Y -> matrix.rotateY((float) Math.toRadians(value.y()));
                case ROTATE_X -> matrix.rotateX((float) Math.toRadians(value.x()));
                case SCALE -> matrix.scale(value.x(), value.y(), value.z());
            }
        }
        return matrix;
    }

    /**
     * @return where the visible palm of the support arm ends up in weapon model space, under the pose that will be drawn
     */
    Vector3f palm(WeaponPose pose) {
        Matrix4f matrix = new Matrix4f();
        for (ModelBone bone : ConnectorTransform.chain(weapon, LEFT)) {
            if (bone.name().equals(LEFT)) {
                break;
            }
            matrix.mul(boneMatrix(bone, pose == null ? null : pose.bone(bone.name())));
        }
        SampledBone arm = pose == null ? null : pose.bone(LEFT);
        matrix.mul(boneMatrix(weapon.bone(LEFT), arm));
        Vector3f palmLocal = GripPoseGeometry.palmPoint(weapon.bone(LEFT));
        assertNotNull(palmLocal, "the shipped left arm carries cube geometry");
        return matrix.transformPosition(new Vector3f(palmLocal));
    }

    /**
     * The rotation the renderer builds from one channel, computed with plain trigonometry.
     *
     * <p>Deliberately independent of {@link com.arg_studios.arg_weaponry.weapon.animation.WeaponPoseBlend}: the assertion
     * this feeds compares two matrices, not two uses of the same quaternion helper.</p>
     *
     * @return {@code Rz(z) * Ry(y) * Rx(x)} in the renderer's mirrored space
     */
    static Matrix3f rotationMatrix(ModelBone bone, Vec3 channel) {
        Vec3 effective = RotationConvention.toRenderSpace(
                add(bone.rotation(), channel == null ? Vec3.ZERO : channel));
        double x = Math.toRadians(effective.x());
        double y = Math.toRadians(effective.y());
        double z = Math.toRadians(effective.z());
        Matrix3f rz = new Matrix3f().rotationZ((float) z);
        Matrix3f ry = new Matrix3f().rotationY((float) y);
        Matrix3f rx = new Matrix3f().rotationX((float) x);
        return rz.mul(ry).mul(rx);
    }

    static Vec3 add(Vec3 a, Vec3 b) {
        return new Vec3(a.x() + b.x(), a.y() + b.y(), a.z() + b.z());
    }

    static Vec3 subtract(Vec3 a, Vec3 b) {
        return new Vec3(a.x() - b.x(), a.y() - b.y(), a.z() - b.z());
    }

    static float distance(Vec3 a, Vec3 b) {
        float dx = a.x() - b.x();
        float dy = a.y() - b.y();
        float dz = a.z() - b.z();
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** Asserts that two channel values agree component by component. */
    static void assertNear(Vec3 expected, Vec3 actual, double epsilon, String message) {
        assertNotNull(actual, message + " (no value)");
        assertEquals(expected.x(), actual.x(), epsilon, message + " x");
        assertEquals(expected.y(), actual.y(), epsilon, message + " y");
        assertEquals(expected.z(), actual.z(), epsilon, message + " z");
    }

    /** Asserts that two rotations are the same rotation, element by element. */
    static void assertSameRotation(Matrix3f expected, Matrix3f actual, String message) {
        for (int column = 0; column < 3; column++) {
            for (int row = 0; row < 3; row++) {
                assertEquals(expected.get(column, row), actual.get(column, row), 1.0E-4F,
                        message + " [" + row + "," + column + "]");
            }
        }
    }

    /** @return the largest absolute element difference between two rotation matrices */
    static float maxDifference(Matrix3f first, Matrix3f second) {
        float max = 0.0F;
        for (int column = 0; column < 3; column++) {
            for (int row = 0; row < 3; row++) {
                max = Math.max(max, Math.abs(first.get(column, row) - second.get(column, row)));
            }
        }
        return max;
    }

    /** @return the angle between two rotation matrices, in degrees */
    static double angleDegrees(Matrix3f first, Matrix3f second) {
        Matrix3f relative = new Matrix3f(first).transpose().mul(second);
        double trace = relative.m00() + relative.m11() + relative.m22();
        return Math.toDegrees(Math.acos(Math.max(-1.0, Math.min(1.0, (trace - 1.0) * 0.5))));
    }

    /** @return the pose cross-fade the animation controller uses between two clips */
    static WeaponPose blend(WeaponPose from, WeaponPose to, float weight) {
        return com.arg_studios.arg_weaponry.weapon.animation.WeaponPoseBlend.blend(from, to, weight);
    }

    /** Asserts that a pose puts the support palm on the locator the fixture solved. */
    void assertPalmOnLocator(WeaponPose pose, GripPoseGeometry.Placement placement, String message) {
        Vector3f palm = palm(pose);
        assertTrue(palm.distance(placement.locator()) < 1.0E-3F,
                message + ": the palm is " + palm + " but the locator is " + placement.locator());
    }

    /**
     * @return the locator as the given pose places it - the frame's own locator, which moves with the weapon's master bone -
     *         rather than the rest locator
     */
    Vector3f posedLocator(WeaponPose pose) {
        return posedLocator(pose, locator);
    }

    /** @return the locator as the given pose places it, for a locator other than the shipped one */
    Vector3f posedLocator(WeaponPose pose, ModelBone locatorBone) {
        GripPoseGeometry.Placement placement = GripPoseGeometry.place(weapon, pose, weapon.bone(LEFT), grip, host,
                own, locatorBone);
        assertNotNull(placement, "the locator resolves");
        return placement.locator();
    }

    /**
     * Asserts the arm the renderer must receive for one authored frame: the authored frame itself once the clip carries the
     * support arm away from its rest pose, and the locator base while the clip holds that rest pose.
     *
     * <p>This is the contract of the whole grip feature, so every composition test states it the same way instead of
     * re-deriving the formula.</p>
     *
     * @param authored the frame the animation system produced
     * @param composed the frame the composition returns
     * @param message  what the frame is
     */
    void assertDrawnArm(WeaponPose authored, WeaponPose composed, String message) {
        Vec3 referencePos = reference().bone(LEFT).position();
        Vec3 authoredPos = authored.bone(LEFT).position() == null ? referencePos : authored.bone(LEFT).position();
        Vec3 basePos = base(authored).bone(LEFT).position();
        Vec3 drawn = composed.bone(LEFT).position();
        double deviation = distance(authoredPos, referencePos);
        if (deviation <= 0.1) {
            assertNear(basePos, drawn, 1.0E-4, message + ": the locator base is drawn while the clip holds rest");
        } else if (deviation >= 4.0) {
            assertNear(authoredPos, drawn, 1.0E-4, message + ": the authored frame is drawn");
        } else {
            // Mid hand-over: the arm may only be one of the two poses the hand-over interpolates between, never a third one.
            assertBetween(add(basePos, subtract(authoredPos, referencePos)), authoredPos, drawn,
                    message + " position");
        }
    }

    /**
     * Asserts that a channel is on the segment between the locator base and the authored value.
     *
     * <p>The hand-over makes the drawn value a blend of exactly those two, so a frame outside them would be a third pose -
     * which is what a jump to an unrelated absolute pose looks like.</p>
     *
     * @param base     the locator base value
     * @param authored the authored value
     * @param drawn    the value the renderer receives
     * @param message  what is being compared
     */
    static void assertBetween(Vec3 base, Vec3 authored, Vec3 drawn, String message) {
        assertOnSegment(base.x(), authored.x(), drawn.x(), message + " x");
        assertOnSegment(base.y(), authored.y(), drawn.y(), message + " y");
        assertOnSegment(base.z(), authored.z(), drawn.z(), message + " z");
    }

    private static void assertOnSegment(float from, float to, float value, String message) {
        float low = Math.min(from, to) - 1.0E-3F;
        float high = Math.max(from, to) + 1.0E-3F;
        assertTrue(value >= low && value <= high,
                message + ": " + value + " is not between the locator base " + from + " and the authored " + to);
    }

    /** Asserts that a pose puts the support palm on the locator that same pose places, i.e. the hand rides the weapon. */
    void assertPalmOnPosedLocator(WeaponPose pose, String message) {
        assertPalmOnPosedLocator(pose, locator, message);
    }

    /** Asserts that a pose puts the support palm on a specific locator as that same pose places it. */
    void assertPalmOnPosedLocator(WeaponPose pose, ModelBone locatorBone, String message) {
        Vector3f palm = palm(pose);
        Vector3f expected = posedLocator(pose, locatorBone);
        assertTrue(palm.distance(expected) < 1.0E-3F,
                message + ": the palm is " + palm + " but the posed locator is " + expected);
    }

    private static AttachmentRegistry registry(ContentPack pack) {
        ValidationReport report = new ValidationReport();
        AttachmentLoadResult loaded = AttachmentDefinitionLoader.load(List.of(pack), report);
        return AttachmentRegistry.of(loaded.definitions(), report);
    }

    private static AnimationFile animations(ContentPack pack) throws Exception {
        Path file = pack.root().resolve("assets/arg_pack/animations/" + WEAPON + ".animation.json");
        return BedrockAnimationParser.parse(pack.id(), new ResourceId("arg_pack", WEAPON), file.toString(),
                JsoncReader.parse(Files.readString(file)).getAsJsonObject(), new ValidationReport());
    }
}
