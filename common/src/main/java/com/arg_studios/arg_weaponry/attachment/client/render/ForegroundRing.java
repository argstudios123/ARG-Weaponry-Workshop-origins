package com.arg_studios.arg_weaponry.attachment.client.render;

import com.arg_studios.arg_weaponry.attachment.client.scope.ScopeRenderer;
import com.arg_studios.arg_weaponry.attachment.definition.feature.ScopeViewFeature;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;

import java.util.ArrayList;
import java.util.List;

/**
 * Which bones of an optic are its aperture ring, and whether that ring is lifted into the foreground this frame.
 *
 * <h2>The ring is the creator's geometry, not a generated shape</h2>
 * <p>{@code scope_aperture_ring} (or whatever {@code aperture_ring_bone} names) is an ordinary authored group: cubes, meshes,
 * both, nested children, rotations, translations and scales. Nothing here rebuilds it, hulls it, replaces it with a quad or
 * substitutes {@code scope_aperture} for it - the foreground pass submits <em>those</em> meshes, with their own positions,
 * normals, UVs and texture, through their own bone chain. This class only answers two questions about it: does the group
 * exist, and should it be drawn above the optical contents right now.</p>
 *
 * <h2>Optic space, once, and then the same pose chain</h2>
 * <p>The ring's transform is never captured or replayed. The renderer walks the attachment's bones and, for a bone inside the
 * ring group, submits that bone's own meshes with the foreground type and the foreground order instead of the body type and the
 * default order. The pose stack is therefore identical to the ordinary pass - same mount, same parent chain, same authored
 * rotation - which is what keeps the ring glued to the optic while the weapon moves.</p>
 *
 * <p>Pure: no Minecraft type, no render state. Every rule below is asserted headlessly.</p>
 */
public final class ForegroundRing {

    private ForegroundRing() {
    }

    /**
     * One attachment's ring decision for one frame.
     *
     * @param boneName   the ring group's bone, or blank when there is no foreground ring
     * @param foreground whether the ring is drawn in the foreground this frame
     */
    public record Plan(String boneName, boolean foreground) {

        /** No foreground ring: the optic draws its geometry exactly as it always has. */
        public static final Plan NONE = new Plan("", false);

        public Plan {
            boneName = boneName == null ? "" : boneName;
        }

        /** @return whether this plan lifts the ring into the foreground. */
        public boolean isForeground() {
            return foreground && !boneName.isBlank();
        }

        /** @return whether the given bone is the ring group itself; the walk carries the flag down from there. */
        public boolean startsAt(String bone) {
            return isForeground() && boneName.equals(bone);
        }
    }

    /**
     * Decides what this attachment does with its ring while it is being drawn.
     *
     * @param feature     the attachment's {@code scope_view}, may be {@code null}
     * @param model       its model, may be {@code null}
     * @param aimProgress the eased aim progress, {@code 0} at hip fire and {@code 1} at full aim
     * @return the plan; {@link Plan#NONE} when the optic has no ring, turned the foreground layer off, or is not being aimed
     *         through yet
     */
    public static Plan plan(ScopeViewFeature feature, WeaponModel model, float aimProgress) {
        if (feature == null || model == null || !feature.foregroundRing()) {
            return Plan.NONE;
        }
        ModelBone ring = root(model, feature);
        if (ring == null) {
            // The optic simply has no authored border: nothing to lift, and nothing is reported - the ring is optional.
            return Plan.NONE;
        }
        // The same rule that fades the lens mask in: the ring is part of the optic's optical presentation, so it switches with
        // the rest of it rather than introducing a second, unrelated threshold.
        if (!ScopeRenderer.draws(feature, aimProgress)) {
            return Plan.NONE;
        }
        return new Plan(ring.name(), true);
    }

    /**
     * @param model   the model
     * @param feature the optic's {@code scope_view}, may be {@code null}
     * @return the ring group's bone, or {@code null} when the model has none
     */
    public static ModelBone root(WeaponModel model, ScopeViewFeature feature) {
        if (model == null || feature == null) {
            return null;
        }
        return model.bone(feature.apertureRingBone());
    }

    /**
     * @param insideRing whether the walk is already inside the ring group
     * @param boneName   the bone the walk stands on
     * @param plan       this frame's plan
     * @return whether the walk is inside the ring group at this bone, i.e. whether its meshes belong to the ring
     */
    public static boolean staysInside(boolean insideRing, String boneName, Plan plan) {
        if (insideRing) {
            return true;
        }
        return plan != null && plan.startsAt(boneName);
    }

    /**
     * @param insideRing    whether the walk is already inside the ring group
     * @param boneName      the bone the walk stands on
     * @param plan          this frame's plan
     * @param passAvailable whether a foreground pass is collecting this frame
     * @return whether the walk is inside the ring group at this bone <em>and</em> something can draw it above the optical
     *         contents; when no pass is collecting, every bone keeps drawing with the optic
     */
    public static boolean lifts(boolean insideRing, String boneName, Plan plan, boolean passAvailable) {
        return passAvailable && staysInside(insideRing, boneName, plan);
    }

    /**
     * The ring group and every bone below it, in walk order.
     *
     * @param model    the model
     * @param ringBone the ring group's name
     * @return the bones; empty when the group does not exist
     */
    public static List<ModelBone> subtree(WeaponModel model, String ringBone) {
        if (model == null || ringBone == null || ringBone.isBlank()) {
            return List.of();
        }
        ModelBone root = model.bone(ringBone);
        if (root == null) {
            return List.of();
        }
        List<ModelBone> bones = new ArrayList<>();
        collect(root, bones);
        return List.copyOf(bones);
    }

    /**
     * @param model    the model
     * @param ringBone the ring group's name
     * @return how many triangles the ring group carries, its children included
     */
    public static int triangles(WeaponModel model, String ringBone) {
        int total = 0;
        for (ModelBone bone : subtree(model, ringBone)) {
            for (var mesh : bone.meshes()) {
                total += mesh.triangleCount();
            }
        }
        return total;
    }

    /** @return every cube of the ring group, children included, for a diagnostic or a test. */
    public static int cubes(WeaponModel model, String ringBone) {
        int total = 0;
        for (ModelBone bone : subtree(model, ringBone)) {
            for (var mesh : bone.meshes()) {
                if (mesh.source() == com.arg_studios.arg_weaponry.weapon.model.BoneMesh.Source.CUBE) {
                    total++;
                }
            }
        }
        return total;
    }

    /** @return every custom mesh of the ring group, children included, for a diagnostic or a test. */
    public static int meshes(WeaponModel model, String ringBone) {
        int total = 0;
        for (ModelBone bone : subtree(model, ringBone)) {
            for (var mesh : bone.meshes()) {
                if (mesh.source() == com.arg_studios.arg_weaponry.weapon.model.BoneMesh.Source.POLY_MESH) {
                    total++;
                }
            }
        }
        return total;
    }

    private static void collect(ModelBone bone, List<ModelBone> out) {
        out.add(bone);
        for (ModelBone child : bone.children()) {
            collect(child, out);
        }
    }
}
