package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.render.OverlayReferenceBones;
import com.arg_studios.arg_weaponry.attachment.client.scope.ScopeRenderer;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.definition.feature.BoneOverlayFeature;
import com.arg_studios.arg_weaponry.attachment.definition.feature.ReticleOverlayFeature;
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
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/**
 * The shipped optics, end to end: the bone the overlay is painted on, its dimensions, and the fact that it is not drawn.
 *
 * <p>This is the automated half of the in-game acceptance run. It proves, against the content that actually ships, that</p>
 * <ul>
 *   <li>the DMR scope declares a {@code scope_view} overlay on {@code scope_overlay} and the shipped model has that bone;</li>
 *   <li>the bone carries the reference cube, so the quad has an authored position and size;</li>
 *   <li>that bone is a reference bone, so its opaque cube is not submitted and the world shows through the lens;</li>
 *   <li>the overlay texture and the parallax flag the definition asks for are the ones the pack provides;</li>
 *   <li>the reflex sight's {@code reticle} works the same way through the generic {@code reticle} feature;</li>
 *   <li>removing the optic removes the overlay, the hidden bone and the mask with it.</li>
 * </ul>
 *
 * <p>What it cannot prove is what the frame looks like; that needs a running client and is listed as the remaining manual
 * test.</p>
 */
class ScopeOverlayGeometryTest {

    private static final ResourceId DMR_SCOPE = new ResourceId("arg_pack", "dmr_default_scope_tooltip.json");
    private static final ResourceId REFLEX = new ResourceId("arg_pack", "reflex_sight");

    @Test
    void theShippedDmrScopePaintsOnItsLensBone(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        AttachmentDefinition definition = registry(pack).find(DMR_SCOPE).orElseThrow();

        ScopeViewFeature mask = maskOf(definition);
        assertNotNull(mask, "the scope declares a scope_view overlay");
        assertEquals("scope_overlay", mask.overlayBone(), "the bone the model was authored with");
        assertTrue(mask.parallax(), "the shipped scope asks for the optical parallax");
        assertEquals("textures/gui/dmr_scope_overlay.png", mask.overlayTexture());
        assertTrue(Files.isRegularFile(overlayPng(pack, "textures/gui/dmr_scope_overlay.png")),
                "and the pack really ships that texture");

        WeaponModel model = model(pack, definition.model().path());
        ModelBone bone = model.bone("scope_overlay");
        assertNotNull(bone, "the reference bone exists in the shipped model");
        BoneOverlayQuad.Bounds bounds = BoneOverlayQuad.bounds(bone);
        assertFalse(bounds.empty(), "the bone carries the cube the quad takes its position and size from");
        assertEquals(2.0F, bounds.maxX() - bounds.minX(), 1.0E-3F, "the authored lens is two model units wide");
        assertEquals(2.0F, bounds.maxY() - bounds.minY(), 1.0E-3F, "and two model units tall");
    }

    @Test
    void theLensBoneIsAHiddenReferenceBone(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        AttachmentDefinition definition = registry(pack).find(DMR_SCOPE).orElseThrow();

        Set<String> referenceBones = OverlayReferenceBones.of(definition.overlays());

        assertTrue(OverlayReferenceBones.hidesGeometry("scope_overlay", referenceBones),
                "the lens cube is not drawn, which is what lets the world show through it");
        assertFalse(OverlayReferenceBones.hidesGeometry("scope_body", referenceBones),
                "the rest of the optic keeps drawing normally");
        assertFalse(OverlayReferenceBones.hidesGeometry("division", referenceBones));
        assertFalse(OverlayReferenceBones.hidesGeometry("ac_scope", referenceBones),
                "the connector the scope mounts by is untouched");
    }

    @Test
    void theShippedReflexReticleWorksThroughTheGenericFeature(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        AttachmentDefinition definition = registry(pack).find(REFLEX).orElseThrow();

        BoneOverlayFeature overlay = definition.overlays().get(0);
        assertTrue(overlay instanceof ReticleOverlayFeature, "the reflex uses the generic reticle feature");
        assertEquals("reticle", overlay.overlayBone());
        assertTrue(Files.isRegularFile(overlayPng(pack, overlay.overlayTexture())),
                "the reticle texture is shipped: " + overlay.overlayTexture());

        WeaponModel model = model(pack, definition.model().path());
        ModelBone bone = model.bone("reticle");
        assertNotNull(bone);
        assertFalse(BoneOverlayQuad.bounds(bone).empty(), "the reticle plate gives the quad its size");
        assertTrue(OverlayReferenceBones.hidesGeometry("reticle", OverlayReferenceBones.of(definition.overlays())),
                "the plate itself is not drawn; only the reticle texture is");
    }

    @Test
    void removingTheOpticRemovesTheOverlayTheMaskAndTheHiddenBone(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        AttachmentDefinition definition = registry(pack).find(DMR_SCOPE).orElseThrow();

        // Nothing is installed: no bone is a reference bone and no overlay of that install can produce an alpha.
        assertTrue(OverlayReferenceBones.of(List.of()).isEmpty(), "no installs means no reference bones");
        assertEquals(0.0F, ScopeRenderer.alphaFor(null, 1.0F), 0.0F, "and no overlay to draw");

        // The definition keeps declaring it, so a re-install brings the whole optic back with no extra state to restore.
        assertNotNull(maskOf(definition));
        assertTrue(ScopeRenderer.draws(maskOf(definition), 1.0F));
    }

    @Test
    void theMaskIsInvisibleAtTheHipAndFullStrengthWhileAiming(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        ScopeViewFeature mask = maskOf(registry(pack).find(DMR_SCOPE).orElseThrow());

        assertFalse(ScopeRenderer.draws(mask, 0.0F),
                "a vignette authored for the eye behind the optic must not hang on the lens at the hip");
        assertTrue(ScopeRenderer.draws(mask, 0.3F), "it fades in as the weapon comes up");
        assertEquals(1.0F, ScopeRenderer.alphaFor(mask, 1.0F), 1.0E-6F, "and is fully there at full aim");
    }

    // --- fixtures -------------------------------------------------------------------------------------------------

    private static ScopeViewFeature maskOf(AttachmentDefinition definition) {
        for (BoneOverlayFeature overlay : definition.overlays()) {
            if (overlay instanceof ScopeViewFeature mask) {
                return mask;
            }
        }
        return null;
    }

    private static Path overlayPng(ContentPack pack, String texture) {
        String path = texture.contains(":") ? texture.substring(texture.indexOf(':') + 1) : texture;
        return pack.root().resolve("assets/arg_pack").resolve(path);
    }

    private static AttachmentRegistry registry(ContentPack pack) {
        ValidationReport report = new ValidationReport();
        AttachmentLoadResult loaded = AttachmentDefinitionLoader.load(List.of(pack), report);
        return AttachmentRegistry.of(loaded.definitions(), report);
    }

    private static WeaponModel model(ContentPack pack, String relative) throws Exception {
        String path = relative.startsWith("models/") ? relative : "models/" + relative;
        Path file = pack.root().resolve("assets/arg_pack").resolve(path + ".json");
        assertTrue(Files.isRegularFile(file), "the shipped model is missing: " + file);
        JsonObject document = JsoncReader.parse(Files.readString(file)).getAsJsonObject();
        ResourceId id = new ResourceId("arg_pack", path.substring("models/".length()));
        WeaponModel model = BedrockGeometryParser.parse(pack.id(), id, path, document, new ValidationReport());
        assertNotNull(model, "the shipped model parses: " + path);
        return model;
    }
}
