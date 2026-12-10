package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.render.ForegroundRing;
import com.arg_studios.arg_weaponry.attachment.client.render.ForegroundRingState;
import com.arg_studios.arg_weaponry.attachment.client.render.LensPunch;
import com.arg_studios.arg_weaponry.attachment.definition.feature.ScopeViewFeature;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.BoneMesh;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import com.google.gson.JsonObject;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * The foreground aperture ring: which bones it is, when it is lifted, and that it is still the creator's geometry.
 *
 * <p>Everything here is headless. It cannot show the pixel result - whether the ring really paints over the optical contents -
 * so it pins the two halves that can be pinned: the ring's meshes are the authored ones and are submitted exactly once, and the
 * plan that decides where they go follows the aim state, the JSON flag and the presence of the group.</p>
 */
class ForegroundRingTest {

    private static final String RING = "scope_aperture_ring";
    private static final String APERTURE = "scope_aperture";

    @AfterEach
    void clearLedger() {
        ForegroundRingState.clear();
    }

    @Test
    void theDefaultGroupIsFoundAndACustomNameIsHonoured() {
        WeaponModel model = model(ring(RING, List.of(mesh(6)), List.of()));

        ModelBone found = ForegroundRing.root(model, feature(RING));
        assertNotNull(found, "the documented group name is the default");
        assertEquals(RING, found.name());

        WeaponModel custom = model(ring("my_bezel", List.of(mesh(6)), List.of()));
        assertNotNull(ForegroundRing.root(custom, feature("my_bezel")), "a configured name replaces the default");
        assertNull(ForegroundRing.root(custom, feature(RING)), "and the default name is not invented afterwards");
    }

    @Test
    void anOpticWithoutARingStillWorksAndIsNeverLifted() {
        WeaponModel plain = model(new ModelBone("sassy_scope", null, Vec3.ZERO, Vec3.ZERO, List.of(), List.of()));

        assertNull(ForegroundRing.root(plain, feature(RING)));
        assertFalse(ForegroundRing.plan(feature(RING), plain, 1.0F).isForeground(),
                "no ring group means no foreground layer, and nothing is reported");
        assertTrue(ForegroundRing.subtree(plain, RING).isEmpty());
    }

    @Test
    void theSubtreeIsTheGroupAndItsChildrenInWalkOrderAndNothingElse() {
        ModelBone deeper = new ModelBone("bezel_screw", "bezel_inner", Vec3.ZERO, Vec3.ZERO, List.of(mesh(6)),
                List.of());
        ModelBone inner = new ModelBone("bezel_inner", RING, Vec3.ZERO, Vec3.ZERO, List.of(mesh(6)),
                List.of(deeper));
        ModelBone ring = ring(RING, List.of(mesh(6)), List.of(inner));
        ModelBone sibling = new ModelBone("ocular", "sassy_scope", Vec3.ZERO, Vec3.ZERO, List.of(mesh(6)), List.of());
        WeaponModel model = model(ring, inner, deeper, sibling);

        List<String> names = new ArrayList<>();
        for (ModelBone bone : ForegroundRing.subtree(model, RING)) {
            names.add(bone.name());
        }

        assertEquals(List.of(RING, "bezel_inner", "bezel_screw"), names,
                "the group and everything below it, root first - and no sibling");
    }

    @Test
    void everyRingBoneIsLiftedAndEveryOtherBoneIsNot() {
        ModelBone inner = new ModelBone("bezel_inner", RING, Vec3.ZERO, Vec3.ZERO, List.of(mesh(6)), List.of());
        ModelBone ring = ring(RING, List.of(mesh(6)), List.of(inner));
        ModelBone body = new ModelBone("scope_body", "sassy_scope", Vec3.ZERO, Vec3.ZERO, List.of(mesh(6)),
                List.of());
        WeaponModel model = model(ring, inner, body);

        ForegroundRing.Plan plan = ForegroundRing.plan(feature(RING), model, 1.0F);
        assertTrue(plan.isForeground());

        // The walk carries the flag down from the group, so every bone is submitted once - foreground inside the ring and
        // ordinary geometry everywhere else. That is what rules a duplicate ring out structurally.
        boolean atRing = ForegroundRing.staysInside(false, RING, plan);
        boolean atInner = ForegroundRing.staysInside(atRing, "bezel_inner", plan);
        boolean atBody = ForegroundRing.staysInside(false, "scope_body", plan);
        boolean atRoot = ForegroundRing.staysInside(false, "sassy_scope", plan);

        assertTrue(atRing, "the group itself is foreground");
        assertTrue(atInner, "and so is its child");
        assertFalse(atBody, "the housing is ordinary geometry");
        assertFalse(atRoot, "and so is the root");
    }

    @Test
    void withoutAForegroundPassEveryRingBoneStaysInsideTheOptic() {
        ModelBone inner = new ModelBone("bezel_inner", RING, Vec3.ZERO, Vec3.ZERO, List.of(mesh(6)), List.of());
        ModelBone ring = ring(RING, List.of(mesh(6)), List.of(inner));
        WeaponModel model = model(ring, inner);

        ForegroundRing.Plan plan = ForegroundRing.plan(feature(RING), model, 1.0F);
        assertTrue(plan.isForeground());

        // Every path that has no foreground pass - the display editor, the attachment screen's preview, the recoil preview,
        // any world-space draw - must submit the ring with the optic. A ring sent to a pass that does not run would simply
        // vanish from those views.
        assertFalse(ForegroundRing.lifts(false, RING, plan, false), "no pass means no lift, even for the ring group");
        assertFalse(ForegroundRing.lifts(true, "bezel_inner", plan, false), "and not for its children either");
        // With a pass collecting, the partition is the one staysInside defines: the group and its subtree, nothing else.
        assertTrue(ForegroundRing.lifts(false, RING, plan, true), "the group leaves the optic");
        assertTrue(ForegroundRing.lifts(true, "bezel_inner", plan, true), "and so does its subtree");
        assertFalse(ForegroundRing.lifts(false, "scope_body", plan, true), "the housing never leaves the optic");
        // A plan that lifts nothing is never lifted, whether or not a pass is collecting.
        assertFalse(ForegroundRing.lifts(false, RING, ForegroundRing.Plan.NONE, true));
        assertFalse(ForegroundRing.lifts(false, RING, ForegroundRing.Plan.NONE, false));
    }

    @Test
    void withTheFlagOffNothingIsLiftedAndEverythingIsOrdinaryGeometry() {
        WeaponModel model = model(ring(RING, List.of(mesh(6)), List.of()));
        ScopeViewFeature off = new ScopeViewFeature("textures/gui/mask.png", "scope_overlay", APERTURE, RING, false, 0.0,
                false, new JsonObject());

        ForegroundRing.Plan plan = ForegroundRing.plan(off, model, 1.0F);

        assertFalse(plan.isForeground(), "the creator turned the foreground layer off");
        assertFalse(ForegroundRing.staysInside(false, RING, plan), "so the ring draws with the attachment");
    }

    @Test
    void theLayerFollowsTheAimStateInBothDirections() {
        WeaponModel model = model(ring(RING, List.of(mesh(6)), List.of()));
        ScopeViewFeature scopeView = feature(RING);

        assertFalse(ForegroundRing.plan(scopeView, model, 0.0F).isForeground(),
                "at hip fire the ring is ordinary geometry");
        assertFalse(ForegroundRing.plan(scopeView, model, 0.01F).isForeground(),
                "below the mask threshold nothing is lifted");
        assertTrue(ForegroundRing.plan(scopeView, model, 0.5F).isForeground(),
                "during the transition it is already foreground");
        assertTrue(ForegroundRing.plan(scopeView, model, 1.0F).isForeground(), "and at full aim");
        assertFalse(ForegroundRing.plan(scopeView, model, 0.0F).isForeground(),
                "releasing the aim restores the ordinary pass");
        assertFalse(ForegroundRing.plan(null, model, 1.0F).isForeground(),
                "an attachment with no scope_view never lifts a ring");
        assertFalse(ForegroundRing.plan(scopeView, null, 1.0F).isForeground(), "and neither does a missing model");
    }

    @Test
    void theRingIsTheAuthoredGeometryNotARebuiltShape() {
        BoneMesh cube = cube();
        BoneMesh poly = mesh(4);
        ModelBone inner = new ModelBone("bezel_inner", RING, Vec3.ZERO, Vec3.ZERO, List.of(poly), List.of());
        ModelBone ring = ring(RING, List.of(cube, poly), List.of(inner));
        WeaponModel model = model(ring, inner);

        // Mixed geometry is counted as authored, and the arrays are the same data: nothing is copied, retriangulated or
        // replaced by a quad.
        assertEquals(1, ForegroundRing.cubes(model, RING), "one cube on the group");
        assertEquals(2, ForegroundRing.meshes(model, RING), "one custom mesh on the group and one on the child");
        assertEquals(cube.triangleCount() + 2 * poly.triangleCount(), ForegroundRing.triangles(model, RING));

        BoneMesh authored = model.bone(RING).meshes().get(0);
        assertArrayEquals(cube.positionsUnsafe(), authored.positionsUnsafe(), "the ring's positions are the creator's own");
        assertArrayEquals(cube.uvsUnsafe(), authored.uvsUnsafe(), "and its UVs");
        assertArrayEquals(cube.normalsUnsafe(), authored.normalsUnsafe(), "and its normals");
    }

    @Test
    void theRingInheritsItsParentsAuthoredRotation() {
        // A rotated parent must reach the ring's children exactly as it reaches the rest of the optic: the foreground pass
        // reuses the walk's pose stack, so the transform is composed once in the model and never rebuilt for the ring.
        ModelBone inner = new ModelBone("bezel_inner", RING, Vec3.ZERO, Vec3.ZERO, List.of(mesh(6)), List.of());
        ModelBone ring = new ModelBone(RING, "rotated_parent", Vec3.ZERO, Vec3.ZERO, List.of(mesh(6)), List.of(inner));
        ModelBone parent = new ModelBone("rotated_parent", "sassy_scope", Vec3.ZERO, new Vec3(0.0F, 0.0F, 90.0F),
                List.of(), List.of(ring));
        WeaponModel model = model(parent, ring, inner);

        Matrix4f parentSpace = LensPunch.boneToModel(model, "rotated_parent");
        Matrix4f childSpace = LensPunch.boneToModel(model, "bezel_inner");
        Vector3f fromParent = parentSpace.transformPosition(new Vector3f(1.0F, 0.0F, 0.0F), new Vector3f());
        Vector3f fromChild = childSpace.transformPosition(new Vector3f(1.0F, 0.0F, 0.0F), new Vector3f());

        assertEquals(0.0F, fromParent.x, 1.0E-4F, "the parent's 90 degree rotation turns +X onto the Y axis");
        assertEquals(1.0F, Math.abs(fromParent.y), 1.0E-4F);
        assertEquals(fromParent.x, fromChild.x, 1.0E-5F, "and the ring's child sees the same rotation");
        assertEquals(fromParent.y, fromChild.y, 1.0E-5F);
        assertEquals(fromParent.z, fromChild.z, 1.0E-5F);
    }

    @Test
    void theLedgerFollowsTheFrameAndIsClearedByAReload() {
        long now = 1_000_000_000L;
        ForegroundRingState.record("arg_pack:dmr_default_scope_tooltip.json@scope", 96, now);

        assertTrue(ForegroundRingState.isLifted("arg_pack:dmr_default_scope_tooltip.json@scope"));
        assertEquals(1, ForegroundRingState.lifted());
        assertEquals(96, ForegroundRingState.lastFrameTriangles());
        assertEquals(List.of("arg_pack:dmr_default_scope_tooltip.json@scope"), ForegroundRingState.keys());

        // A second optic in the same frame is a second entry; the same optic twice is still one.
        ForegroundRingState.record("arg_pack:reflex_sight@scope", 24, now + 1_000L);
        ForegroundRingState.record("arg_pack:dmr_default_scope_tooltip.json@scope", 96, now + 2_000L);
        assertEquals(2, ForegroundRingState.lifted());

        // A later frame starts a new ledger, so nothing can be reported as lifted when it is not.
        ForegroundRingState.record("arg_pack:reflex_sight@scope", 24, now + ForegroundRingState.FRAME_WINDOW_NANOS + 1L);
        assertEquals(1, ForegroundRingState.lifted());
        assertFalse(ForegroundRingState.isLifted("arg_pack:dmr_default_scope_tooltip.json@scope"),
                "the optic that is no longer aimed through is gone from the ledger");

        ForegroundRingState.clear();
        assertEquals(0, ForegroundRingState.lifted(), "a resource reload or a world change leaves nothing behind");
        assertFalse(ForegroundRingState.isLifted("arg_pack:reflex_sight@scope"));
    }

    @Test
    void aRemovedOrReplacedOpticCannotLeaveARingBehind() {
        WeaponModel model = model(ring(RING, List.of(mesh(6)), List.of()));
        ForegroundRingState.record("arg_pack:dmr_default_scope_tooltip.json@scope", 96, 1_000_000_000L);

        // Removing the optic removes it from the installed tree, so the renderer never reaches this model again; and a model
        // whose ring group is gone plans nothing at all. Nothing is pending that could still be drawn.
        WeaponModel withoutRing = model(new ModelBone("sassy_scope", null, Vec3.ZERO, Vec3.ZERO, List.of(), List.of()));
        assertFalse(ForegroundRing.plan(feature(RING), withoutRing, 1.0F).isForeground());

        ForegroundRingState.clear();
        assertFalse(ForegroundRingState.isLifted("arg_pack:dmr_default_scope_tooltip.json@scope"),
                "the tree change drops the ledger entry with it");
        assertTrue(ForegroundRing.plan(feature(RING), model, 1.0F).isForeground(),
                "while a still-installed optic plans normally again on the next frame");
    }

    // --- fixtures ---------------------------------------------------------------------------------------------------

    private static ScopeViewFeature feature(String ringBone) {
        return new ScopeViewFeature("textures/gui/mask.png", "scope_overlay", APERTURE, ringBone, false, 0.0,
                new JsonObject());
    }

    /** @return an optic root with one ring group carrying the given geometry. */
    private static ModelBone ring(String name, List<BoneMesh> meshes, List<ModelBone> children) {
        return new ModelBone(name, "sassy_scope", Vec3.ZERO, Vec3.ZERO, meshes, children);
    }

    private static WeaponModel model(ModelBone... bones) {
        List<ModelBone> ordered = new ArrayList<>(List.of(bones));
        List<ModelBone> roots = new ArrayList<>();
        for (ModelBone bone : ordered) {
            if (bone.parent() == null) {
                roots.add(bone);
            }
        }
        return new WeaponModel(new ResourceId("arg_pack", "ring_test"), "geometry.ring_test", "1.16.0", 64, 64,
                ordered, roots, 0, 0);
    }

    private static BoneMesh cube() {
        float[] positions = new float[] {
                -1, -1, 4, 1, -1, 4, 1, 1, 4, -1, 1, 4,
                -1, -1, 4.2F, 1, -1, 4.2F, 1, 1, 4.2F, -1, 1, 4.2F};
        int[] indices = new int[] {
                0, 1, 2, 0, 2, 3, 4, 5, 6, 4, 6, 7, 0, 1, 5, 0, 5, 4,
                3, 2, 6, 3, 6, 7, 1, 2, 6, 1, 6, 5, 0, 3, 7, 0, 7, 4};
        return new BoneMesh(positions, new float[positions.length], new float[positions.length / 3 * 2], indices, 6,
                BoneMesh.Source.CUBE);
    }

    /** @return a small poly mesh: a triangle fan with {@code sides} corners. */
    private static BoneMesh mesh(int sides) {
        float[] positions = new float[(sides + 1) * 3];
        positions[2] = 4.1F;
        for (int side = 0; side < sides; side++) {
            double angle = Math.PI * 2.0D * side / sides;
            positions[(side + 1) * 3] = (float) Math.cos(angle);
            positions[(side + 1) * 3 + 1] = (float) Math.sin(angle);
            positions[(side + 1) * 3 + 2] = 4.1F;
        }
        int[] indices = new int[sides * 3];
        for (int side = 0; side < sides; side++) {
            indices[side * 3] = 0;
            indices[side * 3 + 1] = side + 1;
            indices[side * 3 + 2] = (side + 1) % sides + 1;
        }
        return new BoneMesh(positions, new float[positions.length], new float[positions.length / 3 * 2], indices,
                sides, BoneMesh.Source.POLY_MESH);
    }
}
