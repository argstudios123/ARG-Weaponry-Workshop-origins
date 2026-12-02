package com.arg_studios.arg_weaponry.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.joml.Vector3fc;
import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.BedrockGeometryParser;
import com.arg_studios.arg_weaponry.weapon.model.BoneMesh;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.ModelBoneNames;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;

/**
 * The extents a static weapon reports to vanilla, checked against the geometry that is really drawn.
 *
 * <h2>Why this is a display-context concern</h2>
 * <p>Vanilla does not place a dropped item or a shelved item with the display transform alone: {@code ItemEntityRenderer}
 * lifts it by {@code -boundingBox.minY} and {@code ShelfRenderer} aligns it by the same box. The reported extents are therefore
 * part of what the {@code ground} and {@code on_shelf} contexts look like in game. The old implementation built the box from
 * bone pivots plus a two unit margin, which for the M100 DMR reported a bottom more than twelve model units below the lowest
 * vertex - the gun floated above the ground and off its shelf.</p>
 *
 * <h2>What the expected side is</h2>
 * <p>The expected box is computed independently in Blockbench space: a Bedrock file is displayed with its pivot X and its
 * rotation X and Y negated, bones compose {@code T(pivot) * Rz * Ry * Rx * T(-pivot)}, the Display-mode model group sits at
 * {@code (0, -8, 0)} and the result is divided by 16. Nothing here reuses {@link WeaponStaticBounds} or
 * {@code BoneTransformPolicy}.</p>
 */
class WeaponStaticExtentsTest {

    private static final String MODEL = "assets/arg_weaponry/weapon_packs/arg_default_pack/assets/"
            + "arg_pack/models/weapons/dmrs/m100_dmr/m100_dmr.json";

    @Test
    void theShippedWeaponExtentsMatchItsRealGeometry() {
        WeaponModel model = shippedModel();
        double[] expected = blockbenchBounds(model);
        double[] actual = boundsOf(WeaponStaticBounds.of(model));

        assertEquals(expected[0], actual[0], 1.0E-4F, "minX matches the drawn vertices");
        assertEquals(expected[1], actual[1], 1.0E-4F, "minY matches the drawn vertices");
        assertEquals(expected[2], actual[2], 1.0E-4F, "minZ matches the drawn vertices");
        assertEquals(expected[3], actual[3], 1.0E-4F, "maxX matches the drawn vertices");
        assertEquals(expected[4], actual[4], 1.0E-4F, "maxY matches the drawn vertices");
        assertEquals(expected[5], actual[5], 1.0E-4F, "maxZ matches the drawn vertices");
    }

    @Test
    void theExtentsAreNotTheBonePivotBox() {
        WeaponModel model = shippedModel();
        double[] actual = boundsOf(WeaponStaticBounds.of(model));

        double pivotMinY = Double.MAX_VALUE;
        double pivotMaxY = -Double.MAX_VALUE;
        for (ModelBone bone : model.bonesInOrder()) {
            pivotMinY = Math.min(pivotMinY, bone.pivot().y() - 2.0);
            pivotMaxY = Math.max(pivotMaxY, bone.pivot().y() + 2.0);
        }

        // The old pivot box was 26.8 model units tall in Y before the 1/16 conversion; the real geometry is about 0.72 block.
        assertTrue(actual[4] - actual[1] < (pivotMaxY - pivotMinY) / 16.0,
                "the reported extents must be tighter than the pivot box");
        assertTrue(actual[1] > -0.7F && actual[1] < -0.5F,
                "the lowest vertex is the stock at about -0.58 block, not a pivot two units below it: " + actual[1]);
        assertTrue(actual[4] > 0.0F && actual[4] < 0.2F,
                "the highest vertex is the sight at about 0.13 block: " + actual[4]);
    }

    @Test
    void theExtentsAreInItemSpaceSoTheOriginAlignmentIsIncluded() {
        WeaponModel model = shippedModel();
        double[] actual = boundsOf(WeaponStaticBounds.of(model));

        // staticItemPlacement maps the block centre (0, 8, 0) to the item origin, so a model that sits mostly above the block
        // centre must still report a box around the origin, not one half a block higher.
        assertTrue(actual[1] < 0.0F, "the box extends below the item origin");
        assertTrue(actual[4] > 0.0F, "and above it");
    }

    @Test
    void aModelWithoutGeometryReportsNoExtents() {
        assertEquals(0, WeaponStaticBounds.of(null).length);
    }

    // ---------------------------------------------------------------- helpers

    private static WeaponModel shippedModel() {
        try (InputStream stream = WeaponStaticExtentsTest.class.getClassLoader().getResourceAsStream(MODEL)) {
            assertNotNull(stream, "the shipped model is not on the test classpath: " + MODEL);
            var root = JsoncReader.parse(new String(stream.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
            WeaponModel model = BedrockGeometryParser.parse("arg_pack",
                    new ResourceId("arg_pack", "weapons/dmrs/m100_dmr/m100_dmr"), MODEL, root, new ValidationReport());
            assertNotNull(model, "the shipped model must parse");
            return model;
        } catch (Exception exception) {
            throw new AssertionError("could not read " + MODEL, exception);
        }
    }

    private static double[] boundsOf(Vector3fc[] corners) {
        assertEquals(8, corners.length, "a box is eight corners");
        double[] bounds = {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE,
                -Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        for (Vector3fc corner : corners) {
            include(bounds, corner.x(), corner.y(), corner.z());
        }
        return bounds;
    }

    // ---------------------------------------------------------------- independent Blockbench reference

    private static double[] blockbenchBounds(WeaponModel model) {
        double[] bounds = {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE,
                -Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        for (ModelBone root : model.roots()) {
            accumulate(root, identity(), bounds);
        }
        return bounds;
    }

    private static void accumulate(ModelBone bone, double[][] parent, double[] bounds) {
        double[][] matrix = multiply(parent, boneMatrix(bone));
        if (ModelBoneNames.armSideOf(bone.name()) == ModelBoneNames.ArmSide.NONE) {
            for (BoneMesh mesh : bone.meshes()) {
                float[] positions = mesh.positionsUnsafe();
                for (int index = 0; index + 2 < positions.length; index += 3) {
                    // Bedrock geometry is displayed mirrored in X in Blockbench.
                    double[] point = multiply(matrix,
                            new double[] {-positions[index], positions[index + 1], positions[index + 2], 1.0});
                    // The Display-mode model group sits at (0, -8, 0), then model units become blocks.
                    include(bounds, point[0] / 16.0, (point[1] - 8.0) / 16.0, point[2] / 16.0);
                }
            }
        }
        for (ModelBone child : bone.children()) {
            accumulate(child, matrix, bounds);
        }
    }

    /** @return {@code T(pivot) * Rz * Ry * Rx * T(-pivot)} in the space Blockbench displays the file in. */
    private static double[][] boneMatrix(ModelBone bone) {
        Vec3 pivot = displayed(bone.pivot());
        Vec3 rotation = new Vec3(-bone.rotation().x(), -bone.rotation().y(), bone.rotation().z());
        double[][] matrix = translation(pivot.x(), pivot.y(), pivot.z());
        matrix = multiply(matrix, rotationZ(rotation.z()));
        matrix = multiply(matrix, rotationY(rotation.y()));
        matrix = multiply(matrix, rotationX(rotation.x()));
        return multiply(matrix, translation(-pivot.x(), -pivot.y(), -pivot.z()));
    }

    private static Vec3 displayed(Vec3 bedrock) {
        return new Vec3(-bedrock.x(), bedrock.y(), bedrock.z());
    }

    private static void include(double[] bounds, double x, double y, double z) {
        bounds[0] = Math.min(bounds[0], x);
        bounds[1] = Math.min(bounds[1], y);
        bounds[2] = Math.min(bounds[2], z);
        bounds[3] = Math.max(bounds[3], x);
        bounds[4] = Math.max(bounds[4], y);
        bounds[5] = Math.max(bounds[5], z);
    }

    // ---------------------------------------------------------------- double matrix helpers

    private static double[][] identity() {
        return new double[][] {{1, 0, 0, 0}, {0, 1, 0, 0}, {0, 0, 1, 0}, {0, 0, 0, 1}};
    }

    private static double[][] translation(double x, double y, double z) {
        return new double[][] {{1, 0, 0, x}, {0, 1, 0, y}, {0, 0, 1, z}, {0, 0, 0, 1}};
    }

    private static double[][] rotationX(double degrees) {
        double radians = Math.toRadians(degrees);
        double cos = Math.cos(radians);
        double sin = Math.sin(radians);
        return new double[][] {{1, 0, 0, 0}, {0, cos, -sin, 0}, {0, sin, cos, 0}, {0, 0, 0, 1}};
    }

    private static double[][] rotationY(double degrees) {
        double radians = Math.toRadians(degrees);
        double cos = Math.cos(radians);
        double sin = Math.sin(radians);
        return new double[][] {{cos, 0, sin, 0}, {0, 1, 0, 0}, {-sin, 0, cos, 0}, {0, 0, 0, 1}};
    }

    private static double[][] rotationZ(double degrees) {
        double radians = Math.toRadians(degrees);
        double cos = Math.cos(radians);
        double sin = Math.sin(radians);
        return new double[][] {{cos, -sin, 0, 0}, {sin, cos, 0, 0}, {0, 0, 1, 0}, {0, 0, 0, 1}};
    }

    private static double[][] multiply(double[][] left, double[][] right) {
        double[][] result = new double[4][4];
        for (int row = 0; row < 4; row++) {
            for (int column = 0; column < 4; column++) {
                double sum = 0.0;
                for (int index = 0; index < 4; index++) {
                    sum += left[row][index] * right[index][column];
                }
                result[row][column] = sum;
            }
        }
        return result;
    }

    private static double[] multiply(double[][] matrix, double[] vector) {
        double[] result = new double[4];
        for (int row = 0; row < 4; row++) {
            double sum = 0.0;
            for (int column = 0; column < 4; column++) {
                sum += matrix[row][column] * vector[column];
            }
            result[row] = sum;
        }
        return result;
    }
}
