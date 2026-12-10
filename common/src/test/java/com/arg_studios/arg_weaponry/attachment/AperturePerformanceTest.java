package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.render.ApertureSilhouette;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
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
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * What the exact aperture costs, measured rather than asserted by hand.
 *
 * <p>The aperture is built once per attachment and replayed from a cached vertex array every frame, so the numbers that matter
 * are the one-off cost and the emitted vertex count. Both are printed for the record - the shipped optic plus synthetic worst
 * cases - and bounded here, so a future change cannot quietly make them expensive.</p>
 */
class AperturePerformanceTest {

    private static final String APERTURE = "scope_aperture";
    private static final ResourceId DMR_SCOPE = new ResourceId("arg_pack", "dmr_default_scope_tooltip.json");

    @Test
    void theShippedOpticAndSyntheticWorstCasesStayCheap(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        AttachmentRegistry registry = registry(pack);
        AttachmentDefinition definition = registry.find(DMR_SCOPE).orElseThrow();
        WeaponModel shipped = model(pack, definition.model().path());

        System.out.println("aperture cost (one build, then cached):");
        measure("shipped DMR aperture", shipped, 400);
        measure("64-segment circle", fan(64, 1.0F), 200);
        measure("256-segment circle", fan(256, 1.0F), 800);
        measure("four overlapping cubes", overlappingCubes(), 100);
        measure("hollow square tube", tube(), 100);

        long started = System.nanoTime();
        ApertureSilhouette.Shape worst = ApertureSilhouette.build(fan(512, 1.0F), APERTURE);
        long elapsed = System.nanoTime() - started;
        assertNotNull(worst);
        System.out.println("  512-segment circle   triangles=" + worst.triangles() + " floats="
                + worst.vertices().length + " build=" + (elapsed / 1_000L) + " us");
        assertTrue(worst.triangles() <= 512, "a fan cannot need more triangles than it has segments");
        assertTrue(elapsed < 2_000_000_000L, "one build of the worst case stays well under two seconds");
    }

    private static void measure(String label, WeaponModel model, int triangleBudget) {
        // One warm-up build, then a timed one, so class loading is not reported as the algorithm's cost.
        ApertureSilhouette.build(model, APERTURE);
        long started = System.nanoTime();
        ApertureSilhouette.Shape shape = ApertureSilhouette.build(model, APERTURE);
        long elapsed = System.nanoTime() - started;
        assertNotNull(shape, label + " builds");
        System.out.println("  " + pad(label) + " triangles=" + pad(String.valueOf(shape.triangles()))
                + " quads=" + pad(String.valueOf(shape.quads()))
                + " floats=" + pad(String.valueOf(shape.vertices().length))
                + " build=" + (elapsed / 1_000L) + " us" + (shape.fallback() ? "  [fallback]" : ""));
        assertTrue(shape.triangles() <= triangleBudget,
                label + " stays within " + triangleBudget + " triangles, got " + shape.triangles());
        assertTrue(shape.vertices().length == shape.triangles() * 12, label + " emits four corners per triangle");
    }

    private static String pad(String value) {
        StringBuilder out = new StringBuilder(value);
        while (out.length() < 10) {
            out.append(' ');
        }
        return out.toString();
    }

    /** @return a flat regular polygon as a triangle fan, the shape a creator's mesh usually is. */
    private static WeaponModel fan(int sides, float radius) {
        float[] positions = new float[(sides + 1) * 3];
        positions[2] = 4.0F;
        for (int side = 0; side < sides; side++) {
            double angle = Math.PI * 2.0D * side / sides + Math.PI / 2.0D;
            positions[(side + 1) * 3] = (float) Math.cos(angle) * radius;
            positions[(side + 1) * 3 + 1] = (float) Math.sin(angle) * radius;
            positions[(side + 1) * 3 + 2] = 4.0F;
        }
        int[] indices = new int[sides * 3];
        for (int side = 0; side < sides; side++) {
            indices[side * 3] = 0;
            indices[side * 3 + 1] = side + 1;
            indices[side * 3 + 2] = (side + 1) % sides + 1;
        }
        BoneMesh mesh = new BoneMesh(positions, new float[positions.length], new float[positions.length / 3 * 2],
                indices, sides, BoneMesh.Source.POLY_MESH);
        return model(new ModelBone(APERTURE, "root", Vec3.ZERO, Vec3.ZERO, List.of(mesh), List.of()));
    }

    /** @return four cubes, each overlapping the next: the worst case for the arrangement's splitting. */
    private static WeaponModel overlappingCubes() {
        return model(new ModelBone(APERTURE, "root", Vec3.ZERO, Vec3.ZERO, List.of(
                box(-1.5F, -1.0F, 0.5F, 1.0F),
                box(-0.5F, -1.0F, 1.5F, 1.0F),
                box(-1.0F, -0.5F, 1.0F, 1.5F),
                box(-1.0F, -1.5F, 1.0F, 0.5F)), List.of()));
    }

    /** @return a square tube: four walls and nothing in the middle. */
    private static WeaponModel tube() {
        return model(new ModelBone(APERTURE, "root", Vec3.ZERO, Vec3.ZERO, List.of(
                box(-1.0F, 0.85F, 1.0F, 1.0F),
                box(-1.0F, -1.0F, 1.0F, -0.85F),
                box(-1.0F, -0.85F, -0.85F, 0.85F),
                box(0.85F, -0.85F, 1.0F, 0.85F)), List.of()));
    }

    private static BoneMesh box(float minX, float minY, float maxX, float maxY) {
        float[] positions = new float[] {
                minX, minY, 4.0F, maxX, minY, 4.0F, maxX, maxY, 4.0F, minX, maxY, 4.0F,
                minX, minY, 4.2F, maxX, minY, 4.2F, maxX, maxY, 4.2F, minX, maxY, 4.2F};
        int[] indices = new int[] {
                0, 1, 2, 0, 2, 3, 4, 5, 6, 4, 6, 7, 0, 1, 5, 0, 5, 4,
                3, 2, 6, 3, 6, 7, 1, 2, 6, 1, 6, 5, 0, 3, 7, 0, 7, 4};
        return new BoneMesh(positions, new float[positions.length], new float[positions.length / 3 * 2], indices,
                6, BoneMesh.Source.CUBE);
    }

    private static WeaponModel model(ModelBone bone) {
        return new WeaponModel(new ResourceId("arg_pack", "aperture_perf"), "geometry.aperture_perf", "1.16.0",
                64, 64, List.of(bone), List.of(bone), 0, 0);
    }

    private static AttachmentRegistry registry(ContentPack pack) {
        ValidationReport report = new ValidationReport();
        AttachmentLoadResult loaded = AttachmentDefinitionLoader.load(List.of(pack), report);
        return AttachmentRegistry.of(loaded.definitions(), report);
    }

    private static WeaponModel model(ContentPack pack, String relative) throws Exception {
        String path = relative.startsWith("models/") ? relative : "models/" + relative;
        Path file = pack.root().resolve("assets/arg_pack").resolve(path + ".json");
        JsonObject document = JsoncReader.parse(Files.readString(file)).getAsJsonObject();
        ResourceId id = new ResourceId("arg_pack", path.substring("models/".length()));
        return BedrockGeometryParser.parse(pack.id(), id, path, document, new ValidationReport());
    }
}
