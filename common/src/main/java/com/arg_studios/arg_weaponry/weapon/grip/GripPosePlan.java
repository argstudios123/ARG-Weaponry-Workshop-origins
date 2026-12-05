package com.arg_studios.arg_weaponry.weapon.grip;

import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.definition.feature.GripPoseFeature;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Which support-hand pose one weapon uses, and why.
 *
 * <h2>Priority</h2>
 * <ol>
 *   <li>a weapon {@code grip_pose_overrides} entry whose groups match what is <em>installed</em>;</li>
 *   <li>otherwise an installed attachment that declares a valid {@code grip_pose} locator;</li>
 *   <li>otherwise nothing, and the weapon's own animation is untouched.</li>
 * </ol>
 *
 * <p>That priority decides <em>which clip is selected</em>. It never decides whether the locator is used: the runtime resolves
 * the attachment locator and the override entry independently (see
 * {@link #resolveAttachments(AttachmentTree, AttachmentRegistry)} and
 * {@link #resolveOverride(AttachmentTree, AttachmentRegistry, WeaponDefinition)}), because the locator is always the dynamic
 * base pose and the override clip is an additive refinement of it. {@link #resolve(AttachmentTree, AttachmentRegistry,
 * WeaponDefinition)} remains the single-answer form for callers that need one plan.</p>
 *
 * <h2>Deterministic selection</h2>
 * <p>Candidates are visited in {@link AttachmentTree#installs()} order - shallowest first, then by slot path - and the first
 * usable one wins, so two grips can never fight over the support hand. A locator whose model lacks the bone is rejected when
 * the pose is applied and falls back to the weapon's own animation.</p>
 *
 * <p>Pure: no Minecraft type, so the whole matrix is asserted headlessly.</p>
 *
 * @param kind            what kind of placing this is
 * @param path            the slot path of the attachment that owns the locator, empty when unused
 * @param locatorBone     the locator bone inside that attachment's model, empty when unused
 * @param animation       the override clip name, empty when unused
 * @param blendInSeconds  how long the pose takes to blend in
 * @param blendOutSeconds how long it takes to blend out
 */
public record GripPosePlan(Kind kind, String path, String locatorBone, String animation, double blendInSeconds,
                           double blendOutSeconds) {

    /** What places the support hand. */
    public enum Kind {
        /** Nothing does: the weapon's own animation keeps the hand where it authored it. */
        NONE,
        /** An installed attachment's locator does. */
        IK,
        /** The weapon's own handcrafted clip does. */
        OVERRIDE
    }

    /** The plan of a weapon whose support hand is not managed by this system. */
    public static final GripPosePlan NONE = new GripPosePlan(Kind.NONE, "", "", "", GripPoseFeature.DEFAULT_BLEND,
            GripPoseFeature.DEFAULT_BLEND);

    public GripPosePlan {
        if (kind == null) {
            throw new IllegalArgumentException("A grip pose plan needs a kind");
        }
        path = path == null ? "" : path;
        locatorBone = locatorBone == null ? "" : locatorBone;
        animation = animation == null ? "" : animation;
        blendInSeconds = clamp(blendInSeconds);
        blendOutSeconds = clamp(blendOutSeconds);
    }

    /** @return whether an attachment locator places the hand. */
    public boolean isIk() {
        return kind == Kind.IK && !path.isEmpty() && !locatorBone.isEmpty();
    }

    /** @return whether the weapon's own clip places the hand. */
    public boolean isOverride() {
        return kind == Kind.OVERRIDE && !animation.isEmpty();
    }

    /** @return whether this plan manages the support hand at all. */
    public boolean isActive() {
        return isIk() || isOverride();
    }

    private static double clamp(double seconds) {
        return !Double.isFinite(seconds) ? GripPoseFeature.DEFAULT_BLEND
                : Math.max(0.0, Math.min(GripPoseFeature.MAX_BLEND, seconds));
    }

    /**
     * Resolves the plan of one weapon.
     *
     * @param tree       the installed attachments, may be {@code null}
     * @param registry   the attachment registry, may be {@code null}
     * @param definition the weapon definition, may be {@code null}
     * @return the plan, never {@code null}
     */
    public static GripPosePlan resolve(AttachmentTree tree, AttachmentRegistry registry, WeaponDefinition definition) {
        GripPosePlan override = resolveOverride(tree, registry, definition);
        return override.isOverride() ? override : resolveAttachments(tree, registry);
    }

    /**
     * Resolves the weapon's own {@code grip_pose_overrides} entry, ignoring the attachment locator.
     *
     * <p>The override is not a replacement for the locator: the locator always establishes the dynamic base pose and the
     * override clip is an additive refinement of it. The two are therefore resolved independently, and this method exists so
     * the runtime can ask "which override clip applies?" without losing the attachment path the way
     * {@link #resolve(AttachmentTree, AttachmentRegistry, WeaponDefinition)} does.</p>
     *
     * @param tree       the installed attachments, may be {@code null}
     * @param registry   the attachment registry, may be {@code null}
     * @param definition the weapon definition, may be {@code null}
     * @return the override plan, or {@link #NONE} when no declared entry matches what is installed
     */
    public static GripPosePlan resolveOverride(AttachmentTree tree, AttachmentRegistry registry,
                                               WeaponDefinition definition) {
        GripPoseOverrides.Override override = GripPoseOverrides.of(definition).match(installedGroups(tree, registry));
        if (override == null) {
            return NONE;
        }
        return new GripPosePlan(Kind.OVERRIDE, "", "", override.animation(), override.blendInSeconds(),
                override.blendOutSeconds());
    }

    /**
     * Resolves the attachment locator plan, ignoring the weapon's own overrides.
     *
     * <p>This is the fallback of a weapon whose {@code grip_pose_overrides} entry names a clip that is not in its animation
     * file: the override is a preference, not a licence to place no hand at all, so an unusable one must hand the support
     * hand back to the installed attachment instead of disabling the feature.</p>
     *
     * @param tree     the installed attachments, may be {@code null}
     * @param registry the attachment registry, may be {@code null}
     * @return the attachment plan, or {@link #NONE}
     */
    public static GripPosePlan resolveAttachments(AttachmentTree tree, AttachmentRegistry registry) {
        if (tree == null || tree.isEmpty() || registry == null) {
            return NONE;
        }
        for (AttachmentInstall install : tree.installs()) {
            AttachmentDefinition attachment = registry.find(install.attachmentId()).orElse(null);
            if (attachment == null) {
                continue;
            }
            GripPoseFeature feature = attachment.feature(GripPoseFeature.class);
            if (feature == null) {
                continue;
            }
            return new GripPosePlan(Kind.IK, install.path(), feature.handTargetBone(), "",
                    feature.blendInSeconds(), feature.blendOutSeconds());
        }
        return NONE;
    }

    /**
     * @param tree     the installed attachments, may be {@code null}
     * @param registry the attachment registry, may be {@code null}
     * @return every {@code attachment_tag_groups} entry of every installed attachment
     */
    public static Set<String> installedGroups(AttachmentTree tree, AttachmentRegistry registry) {
        if (tree == null || tree.isEmpty() || registry == null) {
            return Set.of();
        }
        Set<String> groups = new LinkedHashSet<>();
        for (AttachmentInstall install : tree.installs()) {
            AttachmentDefinition definition = registry.find(install.attachmentId()).orElse(null);
            if (definition != null) {
                groups.addAll(definition.groups());
            }
        }
        return groups.isEmpty() ? Set.of() : Set.copyOf(groups);
    }
}
