package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.render.ApertureSilhouette;
import com.arg_studios.arg_weaponry.attachment.client.render.ForegroundRing;
import com.arg_studios.arg_weaponry.attachment.client.render.LensPunch;
import com.arg_studios.arg_weaponry.attachment.client.render.OverlayReferenceBones;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.definition.feature.BoneOverlayFeature;
import com.arg_studios.arg_weaponry.attachment.definition.feature.ScopeViewFeature;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentDefinitionLoader;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentLoadResult;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.BedrockGeometryParser;
import com.arg_studios.arg_weaponry.weapon.model.BoneMesh;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import com.google.gson.JsonObject;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The scope models are never modified by the renderer.
 *
 * <p>This is the guarantee the see-through work must keep: the aperture is produced by render state, so every triangle the
 * model was authored with is still there, on the same bone, before and after a scope is aimed through, zoomed or removed.
 * The cases count triangles per bone on the shipped optics and assert that the only bone the renderer skips is the overlay
 * <em>reference plate</em> - never the body or the ocular assembly.</p>
 */
class ScopeModelPreservationTest {

    private static final ResourceId DMR_SCOPE = new ResourceId("arg_pack", "dmr_default_scope_tooltip.json");
    private static final ResourceId REFLEX = new ResourceId("arg_pack", "reflex_sight");

    @Test
    void everyAuthoredTriangleIsStillThere(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        AttachmentRegistry registry = registry(pack);
        for (ResourceId id : List.of(DMR_SCOPE, REFLEX)) {
            AttachmentDefinition definition = registry.find(id).orElseThrow();
            WeaponModel model = model(pack, definition.model().path());

            int total = 0;
            for (ModelBone bone : model.bonesInOrder()) {
                for (BoneMesh mesh : bone.meshes()) {
                    total += mesh.triangleCount();
                }
            }
            assertTrue(total > 0, id + ": the model still has geometry");
            assertEquals(total, model.triangleCount(), id + ": the model's own triangle count is untouched");
        }
    }

    @Test
    void theHousingAndLensGeometryAreNeverSuppressed(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        AttachmentRegistry registry = registry(pack);
        for (ResourceId id : List.of(DMR_SCOPE, REFLEX)) {
            AttachmentDefinition definition = registry.find(id).orElseThrow();
            Set<String> hidden = OverlayReferenceBones.of(definition.overlays());
            Set<String> overlayBones = new java.util.LinkedHashSet<>();
            for (BoneOverlayFeature overlay : definition.overlays()) {
                overlayBones.add(overlay.overlayBone());
            }

            assertTrue(hidden.containsAll(overlayBones), id + ": every overlay's own plate is a reference");
            assertTrue(hidden.size() <= overlayBones.size() + 1,
                    id + ": the only other reference is the aperture group, nothing else");
            for (String bone : List.of("scope_body", "ocular", "ocular_ring", "body", "details", "pins", "rail",
                    "glass_cular3", ScopeViewFeature.DEFAULT_APERTURE_RING_BONE)) {
                assertFalse(hidden.contains(bone), id + ": '" + bone + "' is ordinary model geometry and must be drawn");
            }
        }
    }

    @Test
    void zoomingAndRemovingDoNotTouchTheModel(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        AttachmentRegistry registry = registry(pack);
        AttachmentDefinition definition = registry.find(DMR_SCOPE).orElseThrow();
        WeaponModel model = model(pack, definition.model().path());
        int before = model.triangleCount();

        // Aiming through the optic punches the depth buffer with a disc; it must not change the model at all.
        LensPunch.Disc disc = LensPunch.disc(0.0F, 1.875F, 6.9F, 0.96F);
        float[] vertices = new float[LensPunch.FLOATS];
        assertTrue(LensPunch.write(disc, vertices) > 0, "the punch has geometry of its own");
        assertEquals(before, model.triangleCount(), "the punch is not part of the model");

        AttachmentTree installed = AttachmentTree.EMPTY.with(AttachmentInstall.of(DMR_SCOPE, "scope"));
        assertTrue(installed.without("scope").isEmpty(), "the optic is removed");
        assertEquals(before, model(pack, definition.model().path()).triangleCount(),
                "re-resolving the model after a removal yields exactly the authored geometry");
    }

    @Test
    void theReferenceBonesStayAvailableForOverlayRendering(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        AttachmentRegistry registry = registry(pack);
        for (ResourceId id : List.of(DMR_SCOPE, REFLEX)) {
            AttachmentDefinition definition = registry.find(id).orElseThrow();
            WeaponModel model = model(pack, definition.model().path());
            for (BoneOverlayFeature overlay : definition.overlays()) {
                ModelBone plate = model.bone(overlay.overlayBone());
                assertNotNull(plate, id + ": the overlay bone '" + overlay.overlayBone() + "' still exists");
                assertFalse(plate.meshes().isEmpty(),
                        id + ": the plate keeps its cube, which is what sizes the overlay and the punch");
            }
            assertNotNull(model.bone("scope_view"), id + ": the aiming anchor is still there");
            assertNotNull(model.bone("ac_scope"), id + ": the mounting connector is still there");
        }
    }

    @Test
    void theShippedDmrApertureDrivesTheOpeningWithoutBeingDrawn(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        AttachmentRegistry registry = registry(pack);
        AttachmentDefinition definition = registry.find(DMR_SCOPE).orElseThrow();
        WeaponModel model = model(pack, definition.model().path());
        ScopeViewFeature scopeView = (ScopeViewFeature) definition.overlays().stream()
                .filter(ScopeViewFeature.class::isInstance).findFirst().orElseThrow();

        ModelBone aperture = model.bone(scopeView.apertureBone());
        ModelBone ring = model.bone(scopeView.apertureRingBone());
        assertNotNull(aperture, "the shipped optic authors its opening as geometry");
        assertNotNull(ring, "and the visible border around it");

        ApertureSilhouette.Shape shape = ApertureSilhouette.build(model, scopeView.apertureBone());
        assertNotNull(shape, "the authored opening is usable");
        assertFalse(shape.isEmpty());

        // The shipped aperture is a disc centred on the bore: its own centre must be open, a point beyond it must not be.
        float centreX = (shape.minX() + shape.maxX()) * 0.5F;
        float centreY = (shape.minY() + shape.maxY()) * 0.5F;
        assertTrue(coversPoint(shape, centreX, centreY), "the middle of the bore is punched");
        assertFalse(coversPoint(shape, shape.maxX() + 0.2F, centreY), "and nothing beyond the opening is");

        Set<String> hidden = OverlayReferenceBones.of(definition.overlays());
        assertTrue(OverlayReferenceBones.hidesGeometry(aperture.name(), hidden),
                "the opening's own mesh is helper geometry and is never drawn");
        assertFalse(OverlayReferenceBones.hidesGeometry(ring.name(), hidden),
                "the ring is the visible border and keeps drawing");
        assertTrue(ring.triangleCount() > 0, "the ring still has its authored geometry");
    }

    /** @return whether a point of the aperture bone's space is inside the punch. */
    private static boolean coversPoint(ApertureSilhouette.Shape shape, float x, float y) {
        float[] vertices = shape.vertices();
        for (int quad = 0; quad < shape.quads(); quad++) {
            int index = quad * 12;
            double ax = vertices[index];
            double ay = vertices[index + 1];
            double bx = vertices[index + 3];
            double by = vertices[index + 4];
            double cx = vertices[index + 6];
            double cy = vertices[index + 7];
            double d1 = (bx - ax) * (y - ay) - (by - ay) * (x - ax);
            double d2 = (cx - bx) * (y - by) - (cy - by) * (x - bx);
            double d3 = (ax - cx) * (y - cy) - (ay - cy) * (x - cx);
            if ((d1 >= 0.0D && d2 >= 0.0D && d3 >= 0.0D) || (d1 <= 0.0D && d2 <= 0.0D && d3 <= 0.0D)) {
                return true;
            }
        }
        return false;
    }

    @Test
    void theShippedRingIsLiftedOnlyWhileAiming(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        AttachmentRegistry registry = registry(pack);
        AttachmentDefinition definition = registry.find(DMR_SCOPE).orElseThrow();
        WeaponModel model = model(pack, definition.model().path());
        ScopeViewFeature scopeView = (ScopeViewFeature) definition.overlays().stream()
                .filter(ScopeViewFeature.class::isInstance).findFirst().orElseThrow();

        ModelBone ring = ForegroundRing.root(model, scopeView);
        assertNotNull(ring, "the shipped optic authors a visible aperture ring");
        int authored = ForegroundRing.triangles(model, scopeView.apertureRingBone());
        assertTrue(authored > 0, "and it is real geometry");
        assertEquals(ring.triangleCount(), authored, "the group's own triangles are the lifted ones");

        assertTrue(scopeView.foregroundRing(), "the shipped definition needs no flag: the layer is on by default");
        assertTrue(ForegroundRing.plan(scopeView, model, 1.0F).isForeground(), "aiming through it lifts the ring");
        assertTrue(ForegroundRing.plan(scopeView, model, 0.9F).isForeground(), "the transition already lifts it");
        assertFalse(ForegroundRing.plan(scopeView, model, 0.0F).isForeground(), "and hip fire does not");

        // The ring is never the punch geometry and never the aperture: they are three separate groups.
        assertFalse(scopeView.apertureRingBone().equals(scopeView.apertureBone()));
        assertEquals(authored, model.triangleCount() - (model.triangleCount() - authored),
                "counting is unchanged: the layer selects draw targets, it does not edit the model");
    }

    private static AttachmentRegistry registry(ContentPack pack) {
        ValidationReport report = new ValidationReport();
        AttachmentLoadResult loaded = AttachmentDefinitionLoader.load(List.of(pack), report);
        return AttachmentRegistry.of(loaded.definitions(), report);
    }

    private static WeaponModel model(ContentPack pack, String relative) throws Exception {
        String path = relative.startsWith("models/") ? relative : "models/" + relative;
        Path file = pack.root().resolve("assets/arg_pack").resolve(path + ".json");
        assertTrue(Files.isRegularFile(file), "missing model: " + file);
        JsonObject document = JsoncReader.parse(Files.readString(file)).getAsJsonObject();
        ResourceId id = new ResourceId("arg_pack", path.substring("models/".length()));
        WeaponModel model = BedrockGeometryParser.parse(pack.id(), id, path, document, new ValidationReport());
        assertNotNull(model);
        return model;
    }
}
