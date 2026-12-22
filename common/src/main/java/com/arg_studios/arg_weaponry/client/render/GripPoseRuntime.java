package com.arg_studios.arg_weaponry.client.render;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.attachment.connector.AttachmentConnector;
import com.arg_studios.arg_weaponry.attachment.connector.ConnectorCatalog;
import com.arg_studios.arg_weaponry.attachment.connector.ConnectorResolver;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.persistence.AttachmentStorage;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRepository;
import com.arg_studios.arg_weaponry.client.display.WeaponDisplay;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.arg_studios.arg_weaponry.weapon.animation.AnimationSampler;
import com.arg_studios.arg_weaponry.weapon.animation.BedrockAnimation;
import com.arg_studios.arg_weaponry.weapon.animation.BoneInfluence;
import com.arg_studios.arg_weaponry.weapon.animation.SampledBone;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponAnimationCache;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import com.arg_studios.arg_weaponry.weapon.grip.ArmPoseComposition;
import com.arg_studios.arg_weaponry.weapon.grip.GripPoseBlend;
import com.arg_studios.arg_weaponry.weapon.grip.GripPoseGeometry;
import com.arg_studios.arg_weaponry.weapon.grip.GripPoseOverrides;
import com.arg_studios.arg_weaponry.weapon.grip.GripPosePlan;
import com.arg_studios.arg_weaponry.weapon.model.BoneMesh;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.ModelBoneNames;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import net.minecraft.world.item.ItemStack;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Holds the dynamic grip base pose of one held weapon and composes every authored arm animation on top of it.
 *
 * <h2>The permanent base pose</h2>
 * <p>The installed attachment's {@code hand_grip} locator is not a fallback the hand returns to after an animation: it is the
 * reference the whole first-person arm system operates on. Every frame this class:</p>
 * <ol>
 *     <li>resolves the attachment locator and solves the support arm's <strong>base pose</strong> - the rigid placement whose
 *     palm lands on the locator, oriented by the locator;</li>
 *     <li>samples the weapon's own {@code grip_pose_overrides} clip, when one is selected for the installed attachment group,
 *     and folds it into that base as one more additive offset;</li>
 *     <li>hands the base, the authored pose, the rest pose and the per-channel additive influence to
 *     {@link ArmPoseComposition}, which returns {@code base + authored offset} for the rendered arms and leaves every other
 *     bone untouched.</li>
 * </ol>
 *
 * <h2>Why this fixes the hand "returning to an unrelated pose"</h2>
 * <p>The previous implementation overlaid the grip on the authored pose with a weight that the authored clips pushed to zero
 * while they owned a channel. A reload therefore replaced the grip entirely and the hand followed the clip's absolute authored
 * arm pose; when the clip released the channel the grip faded back in, so the hand visibly moved between two unrelated absolute
 * poses. Here the grip is the base and the clip is a delta relative to the weapon's rest pose, so the only pose that can ever be
 * drawn is "the grip plus the authored movement" - at the start, through the middle and at the end of a clip.</p>
 *
 * <h2>Blending</h2>
 * <p>Two ramps exist, and neither of them can change the grip:</p>
 * <ul>
 *     <li>the <strong>base ramp</strong> fades the whole composed pose in when a grip is installed and out when it is removed,
 *     using the attachment feature's own {@code blend_in}/{@code blend_out};</li>
 *     <li>the <strong>override ramp</strong> fades the weapon's override offset in and out with the override entry's own
 *     {@code blend_in}/{@code blend_out}. When it reaches zero, the hand is on the bare locator again.</li>
 * </ul>
 * <p>Neither ramp is wanted while the Attachments screen owns the held weapon's pose (the screen is open, or its closing
 * clip and hand-off are still playing): the caller passes {@code gripAllowed = false}, both ramps fade to zero and the
 * support arm is drawn at its ordinary authored pose. When the screen hands the pose back the same ramps blend the grip in
 * again, so there is no separate suppression state that could stick after an item switch or leaving first person.</p>
 * <p>The authored animation needs no extra ramp here: {@link BoneInfluence} already reports a smooth, per-channel influence
 * that reaches exactly zero outside every authored track, so the composed offset returns exactly to zero - and the hand exactly
 * to the base - wherever a clip stops moving the arm.</p>
 */
public final class GripPoseRuntime {

    private final GripPoseBlend baseBlend = new GripPoseBlend();
    private final GripPoseBlend overrideBlend = new GripPoseBlend();

    /** The last resolved base, kept so a grip that is being removed can fade instead of snapping. */
    private WeaponPose cachedBase;
    private WeaponPose cachedOverride;

    private double baseBlendIn = GripPoseOverrides.DEFAULT_BLEND;
    private double baseBlendOut = GripPoseOverrides.DEFAULT_BLEND;
    private double overrideBlendIn = GripPoseOverrides.DEFAULT_BLEND;
    private double overrideBlendOut = GripPoseOverrides.DEFAULT_BLEND;

    /** The last state reported, so a diagnostic line is printed on a change instead of every frame. */
    private String lastReport = "";

    /** @return the current base weight of this weapon, for diagnostics. */
    public float weight() {
        return baseBlend.weight();
    }

    /** @return the current additive override weight of this weapon, for diagnostics. */
    public float overrideWeight() {
        return overrideBlend.weight();
    }

    /** Forgets the ramps and the cached poses; called when the weapon changes or the world unloads. */
    public void reset() {
        baseBlend.reset();
        overrideBlend.reset();
        cachedBase = null;
        cachedOverride = null;
        lastReport = "";
    }

    /**
     * Applies the dynamic grip base and the additive authored animation of one weapon.
     *
     * @param pose           the pose the animation system produced, may be {@code null}
     * @param stack          the stack being drawn, may be {@code null}
     * @param pack           the content pack that owns the weapon
     * @param definition     the weapon definition
     * @param reference      the weapon's rest pose (the authored idle arm channels), may be {@code null}
     * @param influence      how much of every arm channel the visible clips move this frame, may be {@code null}
     * @param elapsedSeconds the time since the previous frame, in seconds
     * @param gripAllowed    whether the grip pose may be applied this frame: {@code false} while the Attachments screen
     *                       owns the held weapon's pose (open, or playing its closing hand-off), so the support arm keeps
     *                       its ordinary authored pose instead of attaching to the grip
     * @return the pose to draw
     */
    public WeaponPose apply(WeaponPose pose, ItemStack stack, ContentPack pack, WeaponDefinition definition,
                            WeaponPose reference, BoneInfluence influence, double elapsedSeconds,
                            boolean gripAllowed) {
        if (stack == null || definition == null || pack == null) {
            reset();
            return pose;
        }
        WeaponModel model = model(pack, definition);
        if (model == null) {
            reset();
            return pose;
        }
        AttachmentRegistry registry = AttachmentRepository.registry();
        AttachmentTree tree = AttachmentStorage.tree(stack);

        GripPosePlan attachmentPlan = GripPosePlan.resolveAttachments(tree, registry);
        GripPosePlan overridePlan = GripPosePlan.resolveOverride(tree, registry, definition);

        // Both plans are resolved independently: the locator is always the base, and the override is only an additive
        // refinement of it. Selecting the override must never switch the locator off, which is exactly what the old
        // either/or plan did.
        // While the Attachments screen owns the weapon's pose neither plan is wanted: the blend ramps below fade the grip
        // out (the cached base is kept for that fade) and the arm is drawn at its authored pose; once the screen hands the
        // pose back the same ramps blend the locator in again, with no separate state that could get stuck.
        WeaponPose base = gripAllowed && attachmentPlan.isIk()
                ? basePose(pose, reference, pack, definition, tree, registry, attachmentPlan, model)
                : null;
        WeaponPose override = gripAllowed && overridePlan.isOverride()
                ? overridePose(pose, pack, definition, overridePlan)
                : null;

        boolean baseWanted = base != null;
        boolean overrideWanted = override != null;
        if (baseWanted) {
            baseBlendIn = attachmentPlan.blendInSeconds();
            baseBlendOut = attachmentPlan.blendOutSeconds();
            cachedBase = base;
        }
        if (overrideWanted) {
            overrideBlendIn = overridePlan.blendInSeconds();
            overrideBlendOut = overridePlan.blendOutSeconds();
            cachedOverride = override;
        }
        float baseWeight = baseBlend.advance(elapsedSeconds, baseWanted, baseBlendIn, baseBlendOut);
        float overrideWeight = overrideBlend.advance(elapsedSeconds, overrideWanted, overrideBlendIn, overrideBlendOut);

        if (!baseWanted && baseWeight <= 0.0F) {
            cachedBase = null;
        }
        if (!overrideWanted && overrideWeight <= 0.0F) {
            cachedOverride = null;
        }
        WeaponPose drawnBase = base != null ? base : cachedBase;
        WeaponPose drawnOverride = override != null ? override : cachedOverride;
        if (drawnBase == null && drawnOverride == null && baseWeight <= 0.0F && overrideWeight <= 0.0F) {
            return pose;
        }

        WeaponPose composed = ArmPoseComposition.compose(model, pose, reference, drawnBase, drawnOverride,
                influence, overrideWeight, baseWeight);
        report("plan=" + attachmentPlan.kind() + (overridePlan.isOverride() ? "+OVERRIDE:" + overridePlan.animation() : "")
                + (gripAllowed ? "" : " (Attachments screen owns the pose)")
                + " base=" + formatWeight(baseWeight) + " override=" + formatWeight(overrideWeight)
                + " arm=" + supportArmBone(model), false);
        return composed;
    }

    /**
     * Prints the grip state once per change, so an in-game session shows exactly what the runtime decided.
     *
     * @param message the state
     * @param warning whether the state is a failure worth a warning
     */
    private void report(String message, boolean warning) {
        if (message.equals(lastReport)) {
            return;
        }
        lastReport = message;
        if (warning) {
            Constants.LOG.warn("[ARG] grip pose: {}", message);
        } else {
            Constants.LOG.info("[ARG] grip pose: {}", message);
        }
    }

    private static String formatWeight(float weight) {
        return String.format(java.util.Locale.ROOT, "%.3f", weight);
    }

    /** @return the weapon's parsed model, or {@code null} when its display or geometry cannot be resolved */
    private static WeaponModel model(ContentPack pack, WeaponDefinition definition) {
        WeaponDisplay display = WeaponDisplayCache.instance().get(pack, definition).orElse(null);
        return display == null ? null : WeaponModelCache.instance().get(pack, display.model());
    }

    /**
     * Solves the dynamic grip base of the support arm: the arm bone channels that put its visible palm on the installed
     * attachment's locator, oriented by the locator or by the arm's rest orientation when the locator is unrotated.
     *
     * @return the base channels of the support arm, or {@code null} when an input cannot be resolved
     */
    private WeaponPose basePose(WeaponPose visible, WeaponPose reference, ContentPack pack, WeaponDefinition definition,
                                AttachmentTree tree, AttachmentRegistry registry, GripPosePlan plan,
                                WeaponModel weapon) {
        String armName = supportArmBone(weapon);
        ModelBone armBone = armName == null ? null : weapon.bone(armName);
        AttachmentInstall install = tree.installAt(plan.path());
        AttachmentDefinition attachment = install == null ? null : registry.find(install.attachmentId()).orElse(null);
        if (armBone == null || attachment == null) {
            return null;
        }
        ContentPack attachmentPack = registry.packOf(attachment.id());
        WeaponModel attachmentModel = attachmentPack == null ? null
                : ConnectorCatalog.instance().model(attachmentPack, attachment.model());
        ModelBone locator = attachmentModel == null ? null : attachmentModel.bone(plan.locatorBone());
        AttachmentConnector own = attachmentModel == null ? null
                : ConnectorResolver.find(attachmentModel, slotOf(plan.path()));
        // The host half is the WEAPON's connector for that slot, looked up by slot name and then used by BONE name: the
        // mount placement takes a bone name, and passing the slot name here produced an identity mount, which put the
        // locator in the attachment's own model space - the hand landed beside the weapon instead of on the grip.
        AttachmentConnector host = own == null ? null : ConnectorResolver.find(weapon, own.slotName());
        if (locator == null || own == null || host == null) {
            return null;
        }
        SampledBone referenceArm = reference == null ? null : reference.bone(armBone.name());
        Vec3 referenceRotation = referenceArm == null ? null : referenceArm.rotation();
        // The base grip does not author a scale of its own, so the base scale is the arm's rest scale. It is part of the base
        // pose: the composition multiplies the authored scale offset onto it, and the palm solve needs it so a stretched arm
        // still lands its hand on the locator.
        Vec3 referenceScale = referenceArm == null ? null : referenceArm.scale();
        GripPoseGeometry.Placement placement = GripPoseGeometry.place(weapon, visible, reference, armBone, attachmentModel,
                host, own, locator, referenceRotation, referenceScale);
        if (placement == null) {
            return null;
        }
        SampledBone bone = new SampledBone(placement.armBone(), placement.rotation(), placement.offset(), referenceScale);
        return new WeaponPose("grip_base", visible == null ? 0.0 : visible.timeSeconds(),
                Map.of(placement.armBone(), bone), List.of());
    }

    /**
     * Samples the weapon's own {@code grip_pose_overrides} clip into a pose of its arm channels.
     *
     * <p>The sample time is the visible pose's time, exactly as the previous implementation did: the shipped override clips
     * are constant or hold their last frame, so their authored pose does not depend on the time, and reusing the weapon clock
     * keeps a looping override in phase with the weapon it belongs to.</p>
     *
     * @return the override pose, or {@code null} when the clip is not in the weapon's animation file
     */
    private static WeaponPose overridePose(WeaponPose visible, ContentPack pack, WeaponDefinition definition,
                                           GripPosePlan plan) {
        WeaponDisplay display = WeaponDisplayCache.instance().get(pack, definition).orElse(null);
        if (display == null || display.animations() == null) {
            return null;
        }
        BedrockAnimation animation = WeaponAnimationCache.instance()
                .animation(pack, display.animations(), plan.animation()).orElse(null);
        if (animation == null) {
            return null;
        }
        WeaponPose sampled = WeaponPose.fromSampledAnimation(
                AnimationSampler.sample(animation, visible == null ? 0.0 : visible.timeSeconds()));
        Map<String, SampledBone> arms = new LinkedHashMap<>();
        for (Map.Entry<String, SampledBone> entry : sampled.bones().entrySet()) {
            if (ModelBoneNames.isArmBone(entry.getKey())) {
                arms.put(entry.getKey(), entry.getValue());
            }
        }
        return arms.isEmpty() ? null : new WeaponPose(sampled.animationName(), sampled.timeSeconds(), arms, List.of());
    }

    /** @return the model's support arm rig bone, or {@code null} when the model has none */
    private static String supportArmBone(WeaponModel model) {
        // The bone a placement must move is the bone the renderer draws the player's arm at, and that is decided by two
        // conditions together (WeaponRenderer#submitBone): the name resolves to the LEFT arm AND the bone carries cube
        // geometry. A left-named bone without cubes - a locator, an IK target, an empty parent - is never drawn, so
        // writing the support hand onto it moves nothing at all, which is exactly the silent failure this guards against.
        String firstLeft = null;
        for (ModelBone bone : model.bonesInOrder()) {
            if (ModelBoneNames.armSideOf(bone.name()) != ModelBoneNames.ArmSide.LEFT) {
                continue;
            }
            if (firstLeft == null) {
                firstLeft = bone.name();
            }
            if (carriesCubeGeometry(bone)) {
                return bone.name();
            }
        }
        return firstLeft;
    }

    /** @return whether a bone owns cube geometry, the mirror of the renderer's own arm criterion */
    private static boolean carriesCubeGeometry(ModelBone bone) {
        for (BoneMesh mesh : bone.meshes()) {
            if (mesh.source() == BoneMesh.Source.CUBE) {
                return true;
            }
        }
        return false;
    }

    private static String slotOf(String path) {
        int separator = path.lastIndexOf(AttachmentInstall.SEPARATOR);
        return separator < 0 ? path : path.substring(separator + 1);
    }
}
