package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.render.LensPunch;
import com.arg_studios.arg_weaponry.attachment.client.render.ScopeLensState;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.definition.feature.BoneOverlayFeature;
import com.arg_studios.arg_weaponry.attachment.definition.feature.ScopeViewFeature;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentDefinitionLoader;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentLoadResult;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.client.render.BoneOverlayQuad;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.BedrockGeometryParser;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import com.google.gson.JsonObject;
import com.arg_studios.arg_weaponry.attachment.client.render.OverlayReferenceBones;
import com.arg_studios.arg_weaponry.weapon.model.BoneMesh;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * The scope lens: its render-state contract and its aperture geometry.
 *
 * <p>The first version of this pass was wrong in a way a projection test could not see: it built its quad in camera space and
 * submitted it through a fresh pose stack, while the first-person pass renders through {@code viewRotationMatrix} and
 * compensates it on its own stack, so the quad landed somewhere else and the lens stayed opaque. Nothing in a maths test could
 * catch that, so the decisions that matter - the submission order, whether colour or depth is written, which way depth
 * compares - are published as values in {@link ScopeLensState}, the pipelines are built from them, and they are asserted
 * here.</p>
 *
 * <p>Minecraft is deliberately absent from this project's test classpath, so a {@code RenderPipeline} cannot be held in a
 * test. That is the one limitation of this suite: the GPU state is verified by construction (one source of truth, consumed by
 * both the pipeline builder and these cases) rather than by inspecting a compiled pipeline object.</p>
 */
class ScopeLensTest {

    private static final ResourceId DMR_SCOPE = new ResourceId("arg_pack", "dmr_default_scope_tooltip.json");
    private static final ResourceId REFLEX = new ResourceId("arg_pack", "reflex_sight");

    @Test
    void thePunchIsDrainedBeforeTheItemGeometry() {
        assertTrue(ScopeLensState.punchPrecedesItem(),
                "vanilla drains the submit orders ascending, so the punch must be at a lower order than the item");
        assertEquals(-1, ScopeLensState.PUNCH_ORDER, "a single well-known order, not a bucket");
        assertEquals(0, ScopeLensState.ITEM_ORDER, "the item geometry uses the collector's default order");
    }

    @Test
    void thePunchLeavesTheWorldColourAloneAndCarriesDepth() {
        assertFalse(ScopeLensState.PUNCH_WRITES_COLOUR,
                "a punch that wrote colour would paint over the world it exists to reveal");
        assertTrue(ScopeLensState.PUNCH_WRITES_DEPTH, "without a depth write nothing is rejected");
        assertFalse(ScopeLensState.PUNCH_CULLS, "a disc must not vanish to back-face culling");
    }

    @Test
    void theDepthComparisonFollowsThisVersionsReversedDepth() {
        assertTrue(ScopeLensState.REVERSED_DEPTH,
                "the hand pass clears its depth texture to 0.0 and compares GREATER_THAN_OR_EQUAL, so 0.0 is far");

        float punchDepth = 0.9995F;
        float lensDepth = 0.9930F;
        assertTrue(punchDepth > lensDepth, "nearer means greater here");
        assertTrue(ScopeLensState.rejects(punchDepth, lensDepth),
                "the optic's lens fragments are behind the punch and must be rejected");
        assertFalse(ScopeLensState.rejects(punchDepth, 1.0F), "anything nearer than the punch is kept");
        assertFalse(ScopeLensState.rejects(punchDepth, punchDepth * 1.001F),
                "and so is anything in front of it, which keeps geometry outside the aperture intact");
    }

    @Test
    void theLensArtworkIsNotDepthTested() {
        assertFalse(ScopeLensState.OVERLAY_TESTS_DEPTH,
                "the mask and reticle sit behind the punch plane, so a depth test would reject them");
    }

    @Test
    void everyFragmentInsideTheBoreIsBehindThePunchPlane(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        AttachmentDefinition definition = registry(pack).find(DMR_SCOPE).orElseThrow();
        WeaponModel model = model(pack, definition.model().path());

        ScopeViewFeature scopeView = (ScopeViewFeature) definition.overlays().get(0);
        ModelBone plate = model.bone(scopeView.overlayBone());
        assertNotNull(plate, "the aperture plate exists");

        float[] rect = new float[BoneOverlayQuad.RECT_FLOATS];
        BoneOverlayQuad.rectInto(plate, scopeView.overlaySize(), BoneOverlayQuad.DEPTH_OFFSET, rect);
        float centreX = (rect[0] + rect[1]) * 0.5F;
        float centreY = (rect[2] + rect[3]) * 0.5F;
        float radius = Math.min(rect[1] - rect[0], rect[3] - rect[2]) * 0.5F;
        float eyeMost = LensPunch.eyeMostZ(model, plate.name());
        LensPunch.Disc disc = LensPunch.disc(centreX, centreY, eyeMost, radius);
        assertNotNull(disc, "the shipped optic has a usable bore");
        assertTrue(disc.z() > eyeMost, "the punch plane sits in front of the bore's eye-side extreme");

        // The rejection rule, checked against the authored geometry: every vertex that lies inside the bore's disc must be
        // behind the punch plane, so the depth test rejects exactly it and nothing else.
        Matrix4f modelToPlate = LensPunch.modelToBone(model, plate.name());
        int inside = 0;
        int outside = 0;
        float deepestInside = Float.NEGATIVE_INFINITY;
        for (ModelBone bone : model.bonesInOrder()) {
            if (OverlayReferenceBones.hidesGeometry(bone.name(), OverlayReferenceBones.of(definition.overlays()))) {
                continue;
            }
            Matrix4f toPlate = new Matrix4f(modelToPlate).mul(LensPunch.boneToModel(model, bone.name()));
            for (BoneMesh mesh : bone.meshes()) {
                float[] positions = mesh.positionsUnsafe();
                for (int index = 0; index + 2 < positions.length; index += 3) {
                    Vector3f point = toPlate.transformPosition(new Vector3f(positions[index], positions[index + 1],
                            positions[index + 2]));
                    double distance = Math.hypot(point.x - centreX, point.y - centreY);
                    if (distance <= radius) {
                        inside++;
                        deepestInside = Math.max(deepestInside, point.z);
                    } else {
                        outside++;
                    }
                }
            }
        }

        assertTrue(inside > 0, "the bore really does contain geometry: " + inside + " vertices");
        assertTrue(outside > inside, "and the housing around it is the larger part: " + outside + " vs " + inside);
        assertTrue(deepestInside < disc.z(),
                "the eye-most bore vertex (" + deepestInside + ") must be behind the punch plane (" + disc.z() + ")");
    }

    @Test
    void anOpticWithoutAScopeViewPlateNeverPunches(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        AttachmentRegistry registry = registry(pack);

        AttachmentDefinition reflex = registry.find(REFLEX).orElseThrow();
        boolean declaresAperture = false;
        for (BoneOverlayFeature overlay : reflex.overlays()) {
            declaresAperture |= overlay instanceof ScopeViewFeature;
        }
        assertFalse(declaresAperture, "a reticle-only optic declares no aperture, so nothing can be punched");
        assertNull(LensPunch.disc(0.0F, 0.0F, 1.0F, 0.0F), "and a bore with no radius has no disc");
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
