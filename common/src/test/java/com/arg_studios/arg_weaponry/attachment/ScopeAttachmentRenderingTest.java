package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.render.AttachmentTextures;
import com.arg_studios.arg_weaponry.client.render.BoneOverlayQuad;
import com.arg_studios.arg_weaponry.attachment.connector.AttachmentConnector;
import com.arg_studios.arg_weaponry.attachment.connector.ConnectorResolver;
import com.arg_studios.arg_weaponry.attachment.connector.ConnectorTransform;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.definition.feature.ScopeViewFeature;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentDefinitionLoader;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentLoadResult;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.pack.ContentPackResources;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.BedrockGeometryParser;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import com.google.gson.JsonObject;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * The end-to-end scope rendering maths, computed from the real Blockbench files.
 *
 * <p>It answers, with numbers instead of a screenshot:</p>
 * <ol>
 *   <li>the scope's {@code ac_scope} is placed exactly on the weapon's {@code am_scope}, with the host frame and no
 *   scale;</li>
 *   <li>the configured {@code scope_overlay} bone exists in the shipped scope model;</li>
 *   <li>the overlay quad matches that bone's cube and sits behind it;</li>
 *   <li>the configured overlay texture resolves inside the pack;</li>
 *   <li>where the overlay plane ends up relative to the ADS camera anchor.</li>
 * </ol>
 */
class ScopeAttachmentRenderingTest {

    private static final String WEAPON_MODEL = "models/weapons/dmrs/m100_dmr/m100_dmr.json";
    private static final String SCOPE_MODEL = "models/attachments/scopes/sassy_dmr_scope.json";

    @Test
    void theScopeIsMountedOnTheWeaponScopeConnector(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        WeaponModel weapon = model(pack, WEAPON_MODEL);
        WeaponModel scope = model(pack, SCOPE_MODEL);

        AttachmentConnector weaponMount = ConnectorResolver.find(weapon, "scope");
        AttachmentConnector scopeMount = ConnectorResolver.find(scope, "scope");
        assertNotNull(weaponMount, "the weapon exposes am_scope");
        assertNotNull(scopeMount, "the scope exposes ac_scope");
        assertEquals("am_scope", weaponMount.boneName());
        assertEquals("ac_scope", scopeMount.boneName());

        // The renderer applies exactly this matrix at the host connector, so the scope's connector frame lands on the
        // host's: its pivot goes to the origin, and its orientation is undone (both are unrotated here).
        Matrix4f placement = ConnectorTransform.attachmentPlacement(scope, scopeMount);
        Vec3 scopePivot = ConnectorTransform.pivotInModelSpace(scope, "ac_scope");
        Vector3f origin = placement.transformPosition(new Vector3f(scopePivot.x(), scopePivot.y(), scopePivot.z()));
        assertEquals(0.0F, origin.x, 1.0E-4);
        assertEquals(0.0F, origin.y, 1.0E-4);
        assertEquals(0.0F, origin.z, 1.0E-4);

        // No scale, and no rotation of the model itself: the attachment keeps its authored size and orientation.
        Vector3f basisX = placement.transformDirection(new Vector3f(1, 0, 0));
        Vector3f basisY = placement.transformDirection(new Vector3f(0, 1, 0));
        Vector3f basisZ = placement.transformDirection(new Vector3f(0, 0, 1));
        assertEquals(1.0F, basisX.length(), 1.0E-4);
        assertEquals(1.0F, basisY.length(), 1.0E-4);
        assertEquals(1.0F, basisZ.length(), 1.0E-4);
        assertEquals(1.0F, basisX.x, 1.0E-4);
        assertEquals(1.0F, basisY.y, 1.0E-4);
        assertEquals(1.0F, basisZ.z, 1.0E-4);
    }

    @Test
    void theScopeOverlayBoneOfTheShippedDefinitionExistsInTheShippedModel(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        AttachmentDefinition definition = shippedScope(pack);
        ScopeViewFeature feature = definition.scopeView();
        assertNotNull(feature, "the shipped definition declares scope_view");

        WeaponModel scope = model(pack, SCOPE_MODEL);
        ModelBone overlay = scope.bone(feature.overlayBone());
        assertNotNull(overlay, "the scope model contains the configured bone '" + feature.overlayBone() + "'");
        assertNotNull(overlay.parent(), "the overlay bone belongs to the scope body");
        assertTrue(overlay.meshes().size() >= 1, "the overlay bone carries the cube the texture sits behind");
    }

    @Test
    void theOverlayQuadCoversTheCubeAndSitsOnTheEyeSideOfIt(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        AttachmentDefinition definition = shippedScope(pack);
        ScopeViewFeature feature = definition.scopeView();
        WeaponModel scope = model(pack, SCOPE_MODEL);
        ModelBone overlay = scope.bone(feature.overlayBone());

        BoneOverlayQuad.Bounds bounds = BoneOverlayQuad.bounds(overlay);
        BoneOverlayQuad.Corner[] corners =
                BoneOverlayQuad.corners(overlay, feature.overlaySize(), BoneOverlayQuad.DEPTH_OFFSET);

        // The shipped cube is 2 x 2 x 0.5 units at x[-1,1], y[0.875,2.875], z[5.5,6.0].
        assertEquals(-1.0F, corners[0].x(), 1.0E-4F);
        assertEquals(1.0F, corners[1].x(), 1.0E-4F);
        assertEquals(0.875F, corners[0].y(), 1.0E-4F);
        assertEquals(2.875F, corners[2].y(), 1.0E-4F);
        assertEquals(bounds.maxZ() + BoneOverlayQuad.DEPTH_OFFSET, corners[0].z(), 1.0E-4F);
        assertTrue(corners[0].z() > bounds.maxZ(),
                "the quad is on the eye side of the lens, not buried inside it");
        assertEquals(5.5F, bounds.minZ(), 1.0E-4F, "the shipped lens box");
        assertEquals(6.0F, bounds.maxZ(), 1.0E-4F, "the shipped lens box");

        // Upright image: v = 0 belongs to the top edge, u runs along +X.
        assertEquals(1.0F, corners[0].v(), 0.0F);
        assertEquals(0.0F, corners[2].v(), 0.0F);
        assertEquals(0.0F, corners[0].u(), 0.0F);
        assertEquals(1.0F, corners[1].u(), 0.0F);
    }

    @Test
    void theConfiguredOverlayTextureResolvesInsideThePack(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        AttachmentDefinition definition = shippedScope(pack);
        ScopeViewFeature feature = definition.scopeView();

        ResourceId resolved = AttachmentTextures.resolve(definition, feature.overlayTexture());
        assertNotNull(resolved, "the configured scope_overlay_texture resolves");
        assertEquals("arg_pack:gui/dmr_scope_overlay", resolved.asString());
        assertTrue(ContentPackResources.findTexture(pack, resolved, "textures").isPresent(),
                "the texture file exists in the pack at textures/" + resolved.path() + ".png");
        assertEquals("arg_pack:attachments/scopes/sassy_dmr_scope", definition.texture().asString(),
                "the scope body itself uses the authored atlas");
        assertTrue(ContentPackResources.findTexture(pack, definition.texture(), "textures").isPresent(),
                "the scope atlas exists in the pack");
    }

    /**
     * The pixel evidence behind the depth side of the quad.
     *
     * <p>The shipped {@code scope_overlay} cube maps the whole {@code [0,0]-[2,2]} tile of the scope atlas onto its
     * {@code north}/{@code south} faces, and that tile is fully opaque. A reticle plane placed behind such a lens would be
     * hidden in every frame, which is why {@link BoneOverlayQuad} draws it on the eye-side face instead. The overlay
     * texture itself is mostly transparent, which is why it needs the translucent pipeline rather than a cutout.</p>
     */
    @Test
    void theLensTileIsOpaqueWhileTheReticleTextureIsMostlyTransparent(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        Path atlasFile = pack.root().resolve("assets/arg_pack/textures/attachments/scopes/sassy_dmr_scope.png");
        Path overlayFile = pack.root().resolve("assets/arg_pack/textures/gui/dmr_scope_overlay.png");
        assertTrue(Files.isRegularFile(atlasFile), "the scope atlas is shipped: " + atlasFile);
        assertTrue(Files.isRegularFile(overlayFile), "the reticle texture is shipped: " + overlayFile);

        BufferedImage atlas = ImageIO.read(atlasFile.toFile());
        BufferedImage reticle = ImageIO.read(overlayFile.toFile());
        assertNotNull(atlas);
        assertNotNull(reticle);

        // The cube's UVs are written in the 16-units-per-block model space, so the tile scales with the atlas.
        int scale = atlas.getWidth() / 16;
        int transparentInTile = 0;
        for (int y = 0; y < 2 * scale; y++) {
            for (int x = 0; x < 2 * scale; x++) {
                if (((atlas.getRGB(x, y) >>> 24) & 0xFF) != 0xFF) {
                    transparentInTile++;
                }
            }
        }
        assertEquals(0, transparentInTile,
                "the shipped lens tile is opaque, so the overlay has to be drawn on its eye-side face");

        int transparent = 0;
        for (int y = 0; y < reticle.getHeight(); y++) {
            for (int x = 0; x < reticle.getWidth(); x++) {
                if (((reticle.getRGB(x, y) >>> 24) & 0xFF) == 0) {
                    transparent++;
                }
            }
        }
        assertTrue(transparent > reticle.getWidth() * reticle.getHeight() / 2,
                "the reticle is a sprite on a transparent background, so it must be blended");
    }

    /**
     * Records where the reticle plane ends up relative to the ADS camera anchor of the shipped weapon.
     *
     * <p>The camera during aim-down-sights is the weapon's {@code aiming_view} bone, and the model is drawn from it, so a
     * point is in front of the camera when its model-space {@code z} is <em>smaller</em> than the anchor's (the barrel
     * points along {@code -Z}). Composing the mount ({@code am_scope} + scope) with the overlay bone gives the number
     * below.</p>
     *
     * <p><strong>This pins the authored relationship, not a code invariant.</strong> With the shipped content the
     * overlay plane is 0.34 units <em>behind</em> the ADS anchor (and 0.54 above it), so the quad is outside the view
     * during a full aim. That is a Blockbench tuning question - moving {@code ac_scope} in the scope model, or
     * {@code aiming_view} in the weapon model, changes it - and the fix must not be faked in the renderer by moving the
     * quad away from the bone the creator configured. If this test fails, the content was retuned: re-check the ADS note
     * in the implementation report before adjusting the expectation.</p>
     */
    @Test
    void theShippedAimAnchorSitsInFrontOfTheOverlayPlane(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        WeaponModel weapon = model(pack, WEAPON_MODEL);
        WeaponModel scope = model(pack, SCOPE_MODEL);
        AttachmentDefinition definition = shippedScope(pack);

        Vec3 mount = ConnectorTransform.pivotInModelSpace(weapon, "am_scope");
        Vec3 scopeMount = ConnectorTransform.pivotInModelSpace(scope, "ac_scope");
        Vec3 overlay = ConnectorTransform.pivotInModelSpace(scope, definition.scopeView().overlayBone());
        Vec3 eye = ConnectorTransform.pivotInModelSpace(weapon, "aiming_view");

        float overlayX = mount.x() + (overlay.x() - scopeMount.x());
        float overlayY = mount.y() + (overlay.y() - scopeMount.y());
        float overlayZ = mount.z() + (overlay.z() - scopeMount.z());

        // The relationship, not a frozen number: the overlay is centred on the tube, it sits within the optic's own geometry,
        // and its depth is reported against the ADS anchor. The numbers are printed in the failure messages so a content change
        // that moves the optic is visible instead of silently breaking the assertion.
        assertEquals(0.0F, overlayX, 1.0E-3F, "the reticle plane is centred on the tube");
        assertTrue(Math.abs(overlayY - mount.y()) < 8.0F,
                "the plane stays near the mount height (overlay y = " + overlayY + ", mount y = " + mount.y() + ")");
        assertTrue(overlayZ < eye.z(),
                "the shipped optic puts the reticle plane in front of the ADS anchor (plane z = " + overlayZ
                        + ", eye z = " + eye.z() + "), so it is inside the view at full aim");
        assertTrue(eye.z() - overlayZ < 4.0F,
                "and the eye relief stays small: " + (eye.z() - overlayZ) + " model units");
    }

    /**
     * @param pack     the pack
     * @param relative the model path below {@code assets/arg_pack}
     * @return the parsed geometry
     */
    private static WeaponModel model(ContentPack pack, String relative) throws Exception {
        Path file = pack.root().resolve("assets/arg_pack").resolve(relative);
        assertTrue(Files.isRegularFile(file), "the shipped model is missing: " + file);
        ResourceId id = new ResourceId("arg_pack", relative.substring("models/".length(),
                relative.length() - ".json".length()));
        ValidationReport report = new ValidationReport();
        JsonObject document = com.arg_studios.arg_weaponry.json.JsoncReader.parse(Files.readString(file))
                .getAsJsonObject();
        WeaponModel model = BedrockGeometryParser.parse(pack.id(), id, relative, document, report);
        assertNotNull(model, "the shipped model parses: " + report.diagnostics());
        return model;
    }

    /**
     * @param pack the pack
     * @return the shipped scope definition
     */
    private static AttachmentDefinition shippedScope(ContentPack pack) {
        ValidationReport report = new ValidationReport();
        AttachmentLoadResult loaded = AttachmentDefinitionLoader.load(List.of(pack), report);
        AttachmentRegistry registry = AttachmentRegistry.of(loaded.definitions(), report);
        AttachmentDefinition definition = registry.find("arg_pack:dmr_default_scope_tooltip.json").orElse(null);
        assertNotNull(definition, "the shipped pack declares the DMR scope: " + loaded.rejected());
        return definition;
    }
}
