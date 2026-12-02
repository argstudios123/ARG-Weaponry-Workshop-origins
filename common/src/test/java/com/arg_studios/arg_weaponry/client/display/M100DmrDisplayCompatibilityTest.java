package com.arg_studios.arg_weaponry.client.display;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.client.render.ViewBoneTransform;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * The shipped M100 DMR display configuration, checked context by context against Blockbench's Display preview.
 *
 * <h2>What the expected side is</h2>
 * <p>Blockbench applies a display slot as {@code T * R * S} to {@code display_base}, and for a Bedrock project the model group
 * inside it carries the position {@code (0, -8, 0)} model units, so the centre of the {@code 16} unit block is the item origin.
 * The rotation order is {@code Z, Y, X} while the ARG plugin's workspace is active. This test rebuilds that transform from
 * scratch, in model units, and compares the result with the matrix the Minecraft static path really uses:</p>
 * <pre>
 * Minecraft:  DisplayTransformMatrix.of(authored, leftHand) * ViewBoneTransform.staticItemPlacement()
 * Blockbench: T(t) * Rz * Ry * Rx * S * T(0, -8, 0), divided by 16
 * </pre>
 *
 * <p>The probe points are expressed in Bedrock geometry coordinates for Minecraft and mirrored in X for Blockbench, because that
 * is the one documented difference between the two spaces. The expected side is rebuilt from scratch with double-precision
 * matrices, so a missing origin alignment, a doubled {@code 1/16} conversion, a wrong left-hand mirror or a different rotation
 * order cannot pass. The actual side goes through {@link StaticWeaponPlacement#localTransform}, the exact method the world item
 * model and the in-game editor preview use, so no context - including the two third-person hands - can gain a hidden frame that
 * Blockbench does not apply.</p>
 *
 * <p>The real file is used on purpose: the seven contexts have different combinations of translation, rotation, scale and
 * omission, and the values are the ones the pack ships.</p>
 */
class M100DmrDisplayCompatibilityTest {

    /** The shipped M100 DMR display document, read from the test classpath exactly like the game resource pack contains it. */
    private static final String DISPLAY = "assets/arg_weaponry/weapon_packs/arg_default_pack/assets/"
            + "arg_pack/display/weapons/dmrs/m100_dmr/m100_dmr.json";

    /** The seven ARG-owned display contexts, in the contract's order. */
    private static final List<String> CONTEXTS = List.of(
            "thirdperson_righthand",
            "thirdperson_lefthand",
            "gui",
            "ground",
            "head",
            "fixed",
            "on_shelf");

    /**
     * Probe points in Bedrock geometry coordinates: the block centre (the item origin), the points one block away along each
     * axis, and an arbitrary asymmetric point. Together they separate translation, rotation, scale and the origin alignment.
     */
    private static final float[][] PROBES = {
            {0.0F, 8.0F, 0.0F},
            {16.0F, 8.0F, 0.0F},
            {0.0F, 24.0F, 0.0F},
            {0.0F, 8.0F, -16.0F},
            {3.0F, 12.0F, -7.0F},
            {-5.0F, 2.0F, 9.0F}};

    @Test
    void theSevenContextsAreTheOnesTheDocumentShips() {
        Map<String, DisplayTransform> transforms = transforms();

        assertTrue(transforms.containsKey("thirdperson_righthand"));
        assertTrue(transforms.containsKey("thirdperson_lefthand"));
        assertTrue(transforms.containsKey("ground"));
        assertTrue(transforms.containsKey("fixed"));
        assertTrue(transforms.containsKey("on_shelf"));
        assertTrue(transforms.containsKey("gui"), "the document now authors a GUI rotation; it must be stored anyway");
        assertEquals(-71.25F, transforms.get("gui").rotation().y(), 1.0E-6F, "the authored GUI rotation is preserved");
        assertTrue(StaticWeaponContexts.ignoresAuthoredTransform("gui"),
                "...but the runtime never applies it: the inventory draws the slot icon");
        assertFalse(StaticWeaponContexts.rendersStatically("gui"), "the 3D model is not an inventory icon");
        assertFalse(transforms.containsKey("head"), "the shipped DMR does not author a head transform");
    }

    @Test
    void everyStaticContextAppliesTheAuthoredDisplayTransform() {
        Map<String, DisplayTransform> transforms = transforms();
        // The GUI is deliberately not drawn from the model any more, so it is excluded here; its icon is covered by
        // ShippedSlotTextureTest, and the third-person hand placement by the parity assertions below.
        for (String context : CONTEXTS) {
            if (StaticWeaponContexts.usesSlotIcon(context)) continue;
            DisplayTransform transform = transforms.getOrDefault(context, DisplayTransform.IDENTITY);
            boolean leftHand = isLeftHand(context);
            Matrix4f minecraft = minecraftItemMatrix(transform, leftHand);

            for (float[] probe : PROBES) {
                Vector3f actual = minecraft.transformPosition(new Vector3f(probe[0], probe[1], probe[2]));
                Vector3f expected = blockbenchPreview(transform, leftHand, probe);
                assertEquals(expected.x, actual.x, 1.0E-4F, context + " X at " + describe(probe));
                assertEquals(expected.y, actual.y, 1.0E-4F, context + " Y at " + describe(probe));
                assertEquals(expected.z, actual.z, 1.0E-4F, context + " Z at " + describe(probe));
            }
        }
    }

    @Test
    void theVanillaModelCentringIsCancelledForBothHands() {
        // ItemTransform#apply always ends with translate(-0.5, -0.5, -0.5); a left-hand context negates the translation X of
        // the transform first. The installed layer transform must therefore compose to exactly the identity.
        for (boolean leftHand : new boolean[]{false, true}) {
            assertTrue(itemTransform(leftHand).equals(new Matrix4f(), 1.0E-6F),
                    (leftHand ? "left" : "right") + "-hand item transform must not move the item");
        }
        Vector3f uncancelled = new Matrix4f().translate(-0.5F, -0.5F, -0.5F).transformPosition(new Vector3f());
        assertEquals(-0.5F, uncancelled.x, 1.0E-6F, "the centring this cancels is half a block on every axis");
        assertEquals(-0.5F, uncancelled.y, 1.0E-6F);
        assertEquals(-0.5F, uncancelled.z, 1.0E-6F);
    }

    @Test
    void eachContextMovesTheItemOriginByTheAuthoredTranslationExactlyOnce() {
        Map<String, DisplayTransform> transforms = transforms();
        Vector3f bedrockBlockCentre = new Vector3f(0.0F, 8.0F, 0.0F);
        for (String context : CONTEXTS) {
            if (StaticWeaponContexts.usesSlotIcon(context)) continue;
            DisplayTransform transform = transforms.getOrDefault(context, DisplayTransform.IDENTITY);
            boolean leftHand = isLeftHand(context);
            Matrix4f minecraft = minecraftItemMatrix(transform, leftHand);

            Vector3f origin = minecraft.transformPosition(new Vector3f(bedrockBlockCentre));
            float expectedX = transform.translation().x() / DisplayTransformMatrix.UNITS_PER_BLOCK;
            assertEquals(leftHand ? -expectedX : expectedX, origin.x, 1.0E-5F,
                    context + " translation X is 1/16 block and converted once");
            assertEquals(transform.translation().y() / DisplayTransformMatrix.UNITS_PER_BLOCK, origin.y, 1.0E-5F,
                    context + " translation Y is 1/16 block and converted once");
            assertEquals(transform.translation().z() / DisplayTransformMatrix.UNITS_PER_BLOCK, origin.z, 1.0E-5F,
                    context + " translation Z is 1/16 block and converted once");
        }
    }

    @Test
    void omittedPropertiesKeepTheNeutralDefaultsAndTheDocumentIsNotRewritten() {
        Map<String, DisplayTransform> transforms = transforms();

        // ground declares a translation and a scale but no rotation; thirdperson_righthand carries the authored -88.5 degree
        // pitch that places a Bedrock weapon in the hand exactly as Blockbench shows it.
        assertEquals(0.0F, transforms.get("ground").rotation().z(), 0.0F);
        assertEquals(-88.5F, transforms.get("thirdperson_righthand").rotation().x(), 1.0E-6F);
        assertEquals(0.6F, transforms.get("thirdperson_righthand").scale().x(), 1.0E-6F);
        // fixed and on_shelf declare a rotation but no scale, so the scale stays one.
        assertEquals(1.0F, transforms.get("fixed").scale().x(), 0.0F);
        assertEquals(1.0F, transforms.get("on_shelf").scale().y(), 0.0F);
        // and the shipped numbers themselves are untouched.
        assertEquals(-4.75F, transforms.get("fixed").translation().x(), 1.0E-6F);
        assertEquals(88.5F, transforms.get("fixed").rotation().y(), 1.0E-6F);
        assertEquals(39.29F, transforms.get("on_shelf").rotation().x(), 1.0E-6F);
    }

    @Test
    void theOriginAlignmentIsPresentExactlyOnce() {
        Map<String, DisplayTransform> transforms = transforms();
        // ground has a uniform 0.6 scale and no rotation, so the 8 model units between the Bedrock pivot and the block centre
        // are worth exactly 8 * 0.6 / 16 = 0.3 block along Y and the check needs no trigonometry.
        DisplayTransform transform = transforms.get("ground");
        Matrix4f display = StaticWeaponPlacement.localTransform(transform, false);
        Matrix4f itemTransform = itemTransform(false);
        Vector3f blockCentre = new Vector3f(0.0F, 8.0F, 0.0F);

        float aligned = new Matrix4f(itemTransform).mul(new Matrix4f(display).mul(ViewBoneTransform.staticItemPlacement()))
                .transformPosition(new Vector3f(blockCentre)).y;

        float without = new Matrix4f(itemTransform).mul(new Matrix4f(display).mul(staticNormalisation(0.0F)))
                .transformPosition(new Vector3f(blockCentre)).y;
        float twice = new Matrix4f(itemTransform).mul(new Matrix4f(display).mul(staticNormalisation(-16.0F)))
                .transformPosition(new Vector3f(blockCentre)).y;

        assertEquals(0.3F, without - aligned, 1.0E-4F, "a missing origin alignment sits 0.3 block too high");
        assertEquals(0.3F, aligned - twice, 1.0E-4F, "a doubled origin alignment sits 0.3 block too low");
        assertEquals(transform.translation().y() / DisplayTransformMatrix.UNITS_PER_BLOCK, aligned, 1.0E-5F,
                "the shipped transform lands the item origin on the authored translation");
    }

    /**
     * @param extraOriginOffset an extra Y offset in model units, to build the "missing" and "doubled" comparisons
     * @return the static normalisation without the origin alignment, plus that extra offset
     */
    private static Matrix4f staticNormalisation(float extraOriginOffset) {
        return new Matrix4f()
                .scaling(1.0F / ViewBoneTransform.MODEL_UNITS_PER_BLOCK, 1.0F / ViewBoneTransform.MODEL_UNITS_PER_BLOCK,
                        1.0F / ViewBoneTransform.MODEL_UNITS_PER_BLOCK)
                .scale(-1.0F, 1.0F, 1.0F)
                .translate(0.0F, extraOriginOffset, 0.0F);
    }

    /**
     * The whole chain vanilla applies to the weapon layer: its item transform, the authored display transform and the static
     * model normalisation.
     *
     * <p>The display half is built by {@link StaticWeaponPlacement#localTransform}, the very method the world item model and
     * the in-game editor preview call, so a hidden per-context correction cannot be added back without failing these parity
     * assertions.</p>
     *
     * @param transform the authored transform
     * @param leftHand  whether the context is left-handed
     * @return the matrix that maps a Bedrock-space point to its final item-space position
     */
    private static Matrix4f minecraftItemMatrix(DisplayTransform transform, boolean leftHand) {
        return new Matrix4f(itemTransform(leftHand))
                .mul(StaticWeaponPlacement.localTransform(transform, leftHand))
                .mul(ViewBoneTransform.staticItemPlacement());
    }

    /**
     * Reproduces vanilla's {@code ItemTransform#apply} for the layer transform this mod installs (identity rotation, unit
     * scale, and the translation that cancels the model-cube centring).
     *
     * <p>Bytecode-verified against Minecraft 26.3: for a left-hand context the translation X and the rotation Y/Z are negated
     * first, and <em>both</em> branches then end with {@code translate(-0.5, -0.5, -0.5)} - the centring is not limited to the
     * {@code NO_TRANSFORM} singleton.</p>
     *
     * @param leftHand whether the context is left-handed
     * @return the layer's item-transform matrix
     */
    private static Matrix4f itemTransform(boolean leftHand) {
        Vec3 cancellation = StaticWeaponPlacement.centringCancellation(leftHand);
        float x = leftHand ? -cancellation.x() : cancellation.x();
        return new Matrix4f()
                .translate(x, cancellation.y(), cancellation.z())
                .translate(-StaticWeaponPlacement.VANILLA_CENTRING,
                        -StaticWeaponPlacement.VANILLA_CENTRING,
                        -StaticWeaponPlacement.VANILLA_CENTRING);
    }

    // ---------------------------------------------------------------- Blockbench reference

    /**
     * Applies the display transform the way Blockbench's Display mode does.
     *
     * @param transform the authored transform
     * @param leftHand  whether the native slot is a left-hand slot (Blockbench negates X, Y and Z the same way)
     * @param probe     a point in Bedrock geometry coordinates
     * @return the same point in item block space
     */
    private static Vector3f blockbenchPreview(DisplayTransform transform, boolean leftHand, float[] probe) {
        double translationX = transform.translation().x();
        double rotationY = transform.rotation().y();
        double rotationZ = transform.rotation().z();
        if (leftHand) {
            translationX = -translationX;
            rotationY = -rotationY;
            rotationZ = -rotationZ;
        }

        double[][] matrix = translation(translationX, transform.translation().y(), transform.translation().z());
        matrix = multiply(matrix, rotationZ(rotationZ));
        matrix = multiply(matrix, rotationY(rotationY));
        matrix = multiply(matrix, rotationX(transform.rotation().x()));
        matrix = multiply(matrix, scale(transform.scale().x(), transform.scale().y(), transform.scale().z()));
        // The model group inside display_base: the centre of the 16 unit block is the origin.
        matrix = multiply(matrix, translation(0.0, -8.0, 0.0));

        // Blockbench's viewport and Minecraft's item space are the same space, but the Bedrock file is mirrored in X.
        double[] included = multiply(matrix, new double[] {-probe[0], probe[1], probe[2], 1.0});
        return new Vector3f((float) (included[0] / 16.0), (float) (included[1] / 16.0), (float) (included[2] / 16.0));
    }

    private static boolean isLeftHand(String context) {
        return "thirdperson_lefthand".equals(context);
    }

    private static String describe(float[] probe) {
        return "[" + probe[0] + ", " + probe[1] + ", " + probe[2] + "]";
    }

    // ---------------------------------------------------------------- document reading

    private static Map<String, DisplayTransform> transforms() {
        JsonObject views = readDocument().getAsJsonObject("display_views");
        assertNotNull(views, "the shipped DMR declares its transforms under display_views");
        Map<String, DisplayTransform> transforms = new LinkedHashMap<>();
        for (String context : CONTEXTS) {
            JsonElement element = views.get(context);
            if (element == null || !element.isJsonObject()) {
                continue;
            }
            JsonObject entry = element.getAsJsonObject();
            // A missing field is passed as null so DisplayTransform's canonical constructor supplies its neutral default; the
            // document itself is never rewritten with materialised defaults.
            transforms.put(context, new DisplayTransform(
                    vector(entry, "translation"), vector(entry, "rotation"), vector(entry, "scale")));
        }
        return transforms;
    }

    private static JsonObject readDocument() {
        try (InputStream stream = M100DmrDisplayCompatibilityTest.class.getClassLoader().getResourceAsStream(DISPLAY)) {
            assertNotNull(stream, "the shipped display document is not on the test classpath: " + DISPLAY);
            JsonElement root = JsoncReader.parse(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
            assertTrue(root.isJsonObject(), "the display document is a JSON object");
            return root.getAsJsonObject();
        } catch (Exception exception) {
            throw new AssertionError("could not read " + DISPLAY, exception);
        }
    }

    private static Vec3 vector(JsonObject entry, String key) {
        if (!entry.has(key)) {
            return null;
        }
        JsonArray array = entry.getAsJsonArray(key);
        assertEquals(3, array.size(), key + " has three components");
        return new Vec3(array.get(0).getAsFloat(), array.get(1).getAsFloat(), array.get(2).getAsFloat());
    }

    // ---------------------------------------------------------------- double matrix helpers

    private static double[][] translation(double x, double y, double z) {
        return new double[][] {{1, 0, 0, x}, {0, 1, 0, y}, {0, 0, 1, z}, {0, 0, 0, 1}};
    }

    private static double[][] scale(double x, double y, double z) {
        return new double[][] {{x, 0, 0, 0}, {0, y, 0, 0}, {0, 0, z, 0}, {0, 0, 0, 1}};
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
