package com.arg_studios.arg_weaponry.weapon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.core.PackDiagnostic.Severity;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.features.model_part_visibility.HiddenBones;
import com.arg_studios.arg_weaponry.features.model_part_visibility.ModelPartVisibilityFeature;
import com.arg_studios.arg_weaponry.features.model_part_visibility.ModelPartVisibilityParser;
import com.arg_studios.arg_weaponry.features.model_part_visibility.ModelPartVisibilityResolver;
import com.arg_studios.arg_weaponry.features.model_part_visibility.RenderState;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.model.BedrockGeometryParser;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * The shipped DMR's iron sights, end to end: the real weapon document, the real geometry and the real resolver.
 *
 * <p>The shipped content declares one rule - {@code sights} is hidden while an attachment that declares
 * {@code arg_scope_default} is fitted - and this is the automated half of the in-game acceptance run for it: with the
 * shipped optic on the gun the iron sights are skipped (they would clip through it), and with nothing fitted they are
 * drawn again. The same test proves that the whole subtree goes with the bone and that nothing else about the gun
 * changes.</p>
 *
 * <p>Both documents are read through {@link JsoncReader}, the reader the content pipeline uses, so the comments the
 * shipped files carry are part of what is being parsed.</p>
 */
class ShippedDmrSightsVisibilityTest {

    private static final String PACK_DIRECTORY = "assets/arg_weaponry/weapon_packs/arg_default_pack";
    private static final String PACK_NAMESPACE = "arg_pack";
    private static final String WEAPON_DOCUMENT =
            "assets/arg_pack/weapons_registry/weapons/dmrs/m100_dmr.json";
    private static final String MODEL_DOCUMENT =
            "assets/arg_pack/models/weapons/dmrs/m100_dmr/m100_dmr.json";

    /** The group the shipped optic declares, and the one the shipped rule asks about. */
    private static final String SCOPE_GROUP = "arg_scope_default";

    /** The id the shipped optic is registered under. */
    private static final String SCOPE_ID = "arg_pack:dmr_default_scope";

    @Test
    void theSightsAreHiddenOnlyWhileAnAttachmentDeclaringTheScopeGroupIsFitted() throws Exception {
        ValidationReport report = new ValidationReport();
        ModelPartVisibilityFeature feature = ModelPartVisibilityParser.gunFromDocument(
                document(packRoot().resolve(WEAPON_DOCUMENT)), "arg_default_pack", "m100_dmr.json", report);

        assertNotNull(feature, "the shipped DMR declares 'model_part_visibility'");
        assertFalse(feature.isEmpty());
        assertEquals(1, feature.rules().size(), "one rule: the iron sights");
        assertEquals("sights", feature.rules().get(0).partName());
        assertFalse(feature.rules().get(0).visible());
        assertEquals(Set.of(SCOPE_GROUP), feature.rules().get(0).when().supportedGroups(),
                "the rule asks about the group the shipped optic declares");
        assertEquals(0, report.count(Severity.WARNING), () -> report.diagnostics().toString());

        WeaponModel model = model();
        assertNotNull(model.bone("sights"), "the shipped model really carries the bone the rule names");
        assertNotNull(model.bone("frontsight"), "and the front sight is one of its children");

        Set<String> unknownParts = new LinkedHashSet<>();
        ModelPartVisibilityResolver resolver = ModelPartVisibilityResolver.compile(feature, model, unknownParts::add);
        assertTrue(unknownParts.isEmpty(), () -> "the shipped rule names a real bone: " + unknownParts);

        HiddenBones fitted = resolver.resolve(RenderState.onGun(Set.of(SCOPE_ID), Set.of(SCOPE_GROUP), 30));
        assertTrue(fitted.contains("sights"), "with the optic on, the iron sights are not drawn");
        assertTrue(fitted.contains("frontsight"), "a hidden bone takes its whole subtree with it");
        assertFalse(fitted.contains("mybeuatiful_m100_sassy"), "nothing else of the gun changes");

        HiddenBones nothingFitted = resolver.resolve(RenderState.onGun(Set.of(), Set.of(), 30));
        assertTrue(nothingFitted.isEmpty(), "with nothing fitted the gun is drawn exactly as it always was");

        // Fitting another optic that does not declare the group is not enough: the condition is about the group, not
        // about the slot being occupied.
        HiddenBones otherOptic = resolver.resolve(RenderState.onGun(Set.of("arg_pack:reflex_sight"),
                Set.of("arg_sights_default"), 30));
        assertTrue(otherOptic.isEmpty(), "an optic of another group leaves the iron sights drawn");
    }

    @Test
    void theShippedDocumentParsesWithoutAnyFinding() throws Exception {
        // A guard on the content itself: if a future edit turns the rule into something the parser refuses, this fails
        // here instead of in game with an unexplained missing sight.
        ValidationReport report = new ValidationReport();
        ModelPartVisibilityFeature feature = ModelPartVisibilityParser.gunFromDocument(
                document(packRoot().resolve(WEAPON_DOCUMENT)), "arg_default_pack", "m100_dmr.json", report);

        assertNotNull(feature);
        assertTrue(report.diagnostics().isEmpty(),
                () -> "the shipped rule must be usable as written: " + report.diagnostics());
    }

    private static WeaponModel model() throws Exception {
        Path file = packRoot().resolve(MODEL_DOCUMENT);
        ValidationReport report = new ValidationReport();
        WeaponModel model = BedrockGeometryParser.parse("arg_default_pack",
                new ResourceId(PACK_NAMESPACE, "models/weapons/dmrs/m100_dmr/m100_dmr"), "m100_dmr.json",
                document(file), report);
        assertNotNull(model, () -> "the shipped geometry must parse: " + report.diagnostics());
        return model;
    }

    private static JsonObject document(Path file) throws Exception {
        JsonElement root = JsoncReader.parse(Files.readString(file, StandardCharsets.UTF_8));
        assertTrue(root.isJsonObject(), file + " must contain a JSON object");
        return root.getAsJsonObject();
    }

    private static Path packRoot() throws Exception {
        URL url = ShippedDmrSightsVisibilityTest.class.getClassLoader().getResource(PACK_DIRECTORY);
        if (url != null && "file".equals(url.getProtocol())) {
            return Path.of(url.toURI());
        }
        // Fallback for a test runner whose working directory is the module directory.
        Path fallback = Path.of("src/main/resources").resolve(PACK_DIRECTORY);
        assertTrue(Files.isDirectory(fallback), "the bundled content pack must be reachable from the test");
        return fallback;
    }
}
