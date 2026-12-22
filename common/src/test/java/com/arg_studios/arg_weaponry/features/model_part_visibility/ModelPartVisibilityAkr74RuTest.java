package com.arg_studios.arg_weaponry.features.model_part_visibility;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.definition.feature.FeatureContext;
import com.arg_studios.arg_weaponry.core.PackDiagnostic.Severity;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The shipped {@code akr74ru} rule block exactly as written in the pack, and the six shipped attachment-key spellings.
 *
 * <p>The rules are copied verbatim from {@code akr74ru.json} so the test fails if the feature ever stops reading one of
 * them as authored: the keys are {@code supports_attachment_tag_groups} and
 * {@code does_not_supports_attachment_tag_groups}, both with an array value. A second test reads the real packed
 * document through the same reader the content pipeline uses, so a change to the pack file is covered too.</p>
 *
 * <p>A rule speaks only while its {@code when} condition holds; when the condition is false the rule stays silent and
 * the bone keeps its ordinary visibility. The computed visibility of every bone is asserted for the configurations the
 * gun is drawn in: nothing fitted, then a sight, a suppressor, a stock and a grip.</p>
 */
class ModelPartVisibilityAkr74RuTest {

    private static final FeatureContext CONTEXT = new FeatureContext("arg_default_pack",
            "weapons_registry/weapons/assault_rifles/akr74ru.json", "$.advanced_features[1]");

    private static final String PACK_DIRECTORY = "assets/arg_weaponry/weapon_packs/arg_default_pack";
    private static final String WEAPON_DOCUMENT =
            "assets/arg_pack/weapons_registry/weapons/assault_rifles/akr74ru.json";

    private static final String SIGHTS = "sights";
    private static final String IRON_SIGHTS = "iron_sights";
    private static final String DEFAULT_MUZZLE = "default_muzzle";
    private static final String DEFAULT_STOCK = "default_stock";
    private static final String AR_STOCK_ADAPTER = "ar_stock_adapter";
    private static final String DEFAULT_HAND_GUARD = "default_hand_guard";
    private static final String TACTICAL_HAND_GUARD = "tactical_hand_guard";

    private static final String SIGHT_GROUP = "arg_sights_default";
    private static final String SUPPRESSOR_GROUP = "arg_suppressors_default";
    private static final String STOCK_GROUP = "arg_stocks_default";
    private static final String GRIP_GROUP = "arg_grips_default";

    /** The seven rules of {@code akr74ru.json}, exactly as the pack declares them. */
    private static final String AKR74RU_MODEL_PARTS = """
            {"model_parts": [
              {"part_name": "sights", "visible": true,
               "when": {"supports_attachment_tag_groups": ["arg_sights_default"]}},
              {"part_name": "iron_sights", "visible": false,
               "when": {"does_not_supports_attachment_tag_groups": ["arg_sights_default"]}},
              {"part_name": "default_muzzle", "visible": false,
               "when": {"supports_attachment_tag_groups": ["arg_suppressors_default"]}},
              {"part_name": "default_stock", "visible": false,
               "when": {"supports_attachment_tag_groups": ["arg_stocks_default"]}},
              {"part_name": "ar_stock_adapter", "visible": true,
               "when": {"supports_attachment_tag_groups": ["arg_stocks_default"]}},
              {"part_name": "default_hand_guard", "visible": false,
               "when": {"does_not_supports_attachment_tag_groups": ["arg_grips_default"]}},
              {"part_name": "tactical_hand_guard", "visible": true,
               "when": {"supports_attachment_tag_groups": ["arg_grips_default"]}}
            ]}
            """;

    private static final List<String> BONES = List.of(SIGHTS, IRON_SIGHTS, DEFAULT_MUZZLE, DEFAULT_STOCK,
            AR_STOCK_ADAPTER, DEFAULT_HAND_GUARD, TACTICAL_HAND_GUARD);

    @BeforeEach
    void clearCache() {
        ModelPartVisibilityResolver.invalidate();
    }

    @Test
    void theAkr74RuRulesAsWrittenParseWithoutAnyFinding() {
        ValidationReport report = new ValidationReport();
        ModelPartVisibilityFeature feature = ModelPartVisibilityParser.parse(object(AKR74RU_MODEL_PARTS), CONTEXT,
                report);

        assertNotNull(feature);
        assertEquals(7, feature.rules().size(), "every authored rule is read");
        assertEquals(0, report.count(Severity.WARNING), report.diagnostics().toString());
        assertEquals(0, report.count(Severity.ERROR));
        assertEquals(Set.of(SIGHT_GROUP), feature.rules().get(0).when().supportedGroups());
        assertEquals(Set.of(SIGHT_GROUP), feature.rules().get(1).when().supportedGroups(),
                "the does_not_supports spelling declares the same group as its positive counterpart");
        assertEquals(Set.of(GRIP_GROUP), feature.rules().get(5).when().supportedGroups());
    }

    @Test
    void theComputedVisibilityOfEveryAkr74RuBoneFollowsTheRulesAsWritten() {
        ModelPartVisibilityResolver resolver = compile();

        HiddenBones none = resolver.resolve(RenderState.onGun(Set.of(), Set.of(), 30));
        assertEquals(Set.of(IRON_SIGHTS, DEFAULT_HAND_GUARD), none.bones(),
                "with nothing fitted only the two 'does_not_supports' rules hold; the visible:true rules stay silent");
        assertVisible(none, SIGHTS);
        assertVisible(none, DEFAULT_MUZZLE);
        assertVisible(none, DEFAULT_STOCK);
        assertVisible(none, AR_STOCK_ADAPTER);
        assertVisible(none, TACTICAL_HAND_GUARD);

        HiddenBones withSight = resolver.resolve(RenderState.onGun(Set.of("arg_pack:reflex_sight"),
                Set.of(SIGHT_GROUP), 30));
        assertFalse(withSight.contains(IRON_SIGHTS),
                "a fitted sight declares the group, so does_not_supports is false and the rule stays silent: the bone"
                        + " keeps its ordinary (visible) state");
        assertEquals(Set.of(DEFAULT_HAND_GUARD), withSight.bones(),
                "the sight group silences the iron_sights rule and changes nothing else on the gun");
        assertVisible(withSight, SIGHTS);
        assertVisible(withSight, DEFAULT_MUZZLE);
        assertVisible(withSight, DEFAULT_STOCK);
        assertVisible(withSight, AR_STOCK_ADAPTER);
        assertVisible(withSight, TACTICAL_HAND_GUARD);

        HiddenBones withSuppressor = resolver.resolve(RenderState.onGun(Set.of("arg_pack:arg_suppressor"),
                Set.of(SUPPRESSOR_GROUP), 30));
        assertTrue(withSuppressor.contains(DEFAULT_MUZZLE),
                "a fitted suppressor hides the default muzzle while its condition holds");
        assertVisible(withSuppressor, SIGHTS);
        assertVisible(withSuppressor, DEFAULT_STOCK);
        assertVisible(withSuppressor, AR_STOCK_ADAPTER);

        HiddenBones withStock = resolver.resolve(RenderState.onGun(Set.of("arg_pack:light_stock"),
                Set.of(STOCK_GROUP), 30));
        assertTrue(withStock.contains(DEFAULT_STOCK), "a fitted stock hides the default stock");
        assertVisible(withStock, AR_STOCK_ADAPTER);
        assertVisible(withStock, DEFAULT_MUZZLE);

        HiddenBones withGrip = resolver.resolve(RenderState.onGun(Set.of("arg_pack:skeleton_grip"),
                Set.of(GRIP_GROUP), 30));
        assertFalse(withGrip.contains(DEFAULT_HAND_GUARD),
                "the grip group makes does_not_supports false, so the default hand guard's rule is silent and the bone"
                        + " keeps its ordinary (visible) state");
        assertVisible(withGrip, TACTICAL_HAND_GUARD);
        assertVisible(withGrip, SIGHTS);
    }

    @Test
    void theShippedAkr74RuDocumentIsAcceptedAsWritten() throws Exception {
        ValidationReport report = new ValidationReport();
        ModelPartVisibilityFeature feature = ModelPartVisibilityParser.gunFromDocument(
                document(packRoot().resolve(WEAPON_DOCUMENT)), "arg_default_pack", "akr74ru.json", report);

        assertNotNull(feature, "the shipped weapon declares 'model_part_visibility'");
        assertEquals(7, feature.rules().size());
        assertEquals(0, report.count(Severity.WARNING), () -> "the shipped rules must be usable as written: "
                + report.diagnostics());
        assertEquals(0, report.count(Severity.ERROR));

        Set<String> unknownParts = new LinkedHashSet<>();
        ModelPartVisibilityResolver resolver = ModelPartVisibilityResolver.compile(feature, akr74RuModel(),
                unknownParts::add);
        assertTrue(unknownParts.isEmpty(), () -> "every rule names a real bone of the gun: " + unknownParts);

        HiddenBones none = resolver.resolve(RenderState.onGun(Set.of(), Set.of(), 30));
        assertEquals(Set.of(IRON_SIGHTS, DEFAULT_HAND_GUARD), none.bones());
    }

    @Test
    void everyShippedAttachmentKeySpellingReactsToTheInstalledAttachment() {
        // supports_attachment: a bare string and an array of ids, read from what is installed on the gun.
        ModelPartVisibilityResolver supportsIdString = resolver("""
                {"model_parts": [{"part_name": "default_muzzle", "visible": false,
                  "when": {"supports_attachment": "arg_pack:arg_suppressor"}}]}
                """);
        assertFalse(supportsIdString.isBoneVisible(DEFAULT_MUZZLE,
                        gun(Set.of("arg_pack:arg_suppressor"), Set.of())),
                "the named attachment is installed, so the condition holds");
        assertTrue(supportsIdString.isBoneVisible(DEFAULT_MUZZLE, gun(Set.of(), Set.of())),
                "with nothing installed the condition is false and the rule stays silent");

        ModelPartVisibilityResolver supportsIdArray = resolver("""
                {"model_parts": [{"part_name": "default_muzzle", "visible": false,
                  "when": {"supports_attachment": ["arg_pack:arg_suppressor", "arg_pack:muzzle_brake"]}}]}
                """);
        assertFalse(supportsIdArray.isBoneVisible(DEFAULT_MUZZLE,
                gun(Set.of("arg_pack:muzzle_brake"), Set.of())), "any entry of the array is enough");

        // does_not_support_attachment and does_not_supports_attachment: the inverse of the installed id check.
        ModelPartVisibilityResolver missingId = resolver("""
                {"model_parts": [{"part_name": "default_muzzle", "visible": false,
                  "when": {"does_not_support_attachment": "arg_pack:arg_suppressor"}}]}
                """);
        assertFalse(missingId.isBoneVisible(DEFAULT_MUZZLE, gun(Set.of(), Set.of())),
                "nothing installed, so 'does not support' holds");
        assertTrue(missingId.isBoneVisible(DEFAULT_MUZZLE,
                        gun(Set.of("arg_pack:arg_suppressor"), Set.of())),
                "the excluded id is installed, so the condition is false and the rule stays silent");

        ModelPartVisibilityResolver missingIdAlt = resolver("""
                {"model_parts": [{"part_name": "default_muzzle", "visible": false,
                  "when": {"does_not_supports_attachment": ["arg_pack:arg_suppressor", "arg_pack:muzzle_brake"]}}]}
                """);
        assertFalse(missingIdAlt.isBoneVisible(DEFAULT_MUZZLE, gun(Set.of(), Set.of())));
        assertTrue(missingIdAlt.isBoneVisible(DEFAULT_MUZZLE,
                gun(Set.of("arg_pack:muzzle_brake"), Set.of())), "any excluded id installed silences the rule");

        // supports_attachment_tag_groups: string and array, checked against the groups the installed attachments declare.
        ModelPartVisibilityResolver supportsGroupString = resolver("""
                {"model_parts": [{"part_name": "default_stock", "visible": false,
                  "when": {"supports_attachment_tag_groups": "arg_stocks_default"}}]}
                """);
        assertFalse(supportsGroupString.isBoneVisible(DEFAULT_STOCK, gun(Set.of(), Set.of(STOCK_GROUP))));
        assertTrue(supportsGroupString.isBoneVisible(DEFAULT_STOCK, gun(Set.of(), Set.of())));

        ModelPartVisibilityResolver supportsGroupArray = resolver("""
                {"model_parts": [{"part_name": "default_stock", "visible": false,
                  "when": {"supports_attachment_tag_groups": ["arg_stocks_default", "arg_sights_default"]}}]}
                """);
        assertFalse(supportsGroupArray.isBoneVisible(DEFAULT_STOCK, gun(Set.of(), Set.of(SIGHT_GROUP))),
                "any entry of the group array is enough");
        assertTrue(supportsGroupArray.isBoneVisible(DEFAULT_STOCK, gun(Set.of(), Set.of(GRIP_GROUP))));

        // does_not_support_attachment_tag_groups and does_not_supports_attachment_tag_groups: the inverse.
        ModelPartVisibilityResolver missingGroup = resolver("""
                {"model_parts": [{"part_name": "tactical_hand_guard", "visible": false,
                  "when": {"does_not_support_attachment_tag_groups": ["arg_grips_default", "arg_stocks_default"]}}]}
                """);
        assertFalse(missingGroup.isBoneVisible(TACTICAL_HAND_GUARD, gun(Set.of(), Set.of())),
                "none of the listed groups is installed, so the condition holds");
        assertTrue(missingGroup.isBoneVisible(TACTICAL_HAND_GUARD, gun(Set.of(), Set.of(STOCK_GROUP))),
                "one listed group is installed, so the rule stays silent");

        ModelPartVisibilityResolver missingGroupAlt = resolver("""
                {"model_parts": [{"part_name": "tactical_hand_guard", "visible": false,
                  "when": {"does_not_supports_attachment_tag_groups": "arg_grips_default"}}]}
                """);
        assertFalse(missingGroupAlt.isBoneVisible(TACTICAL_HAND_GUARD, gun(Set.of(), Set.of())));
        assertTrue(missingGroupAlt.isBoneVisible(TACTICAL_HAND_GUARD, gun(Set.of(), Set.of(GRIP_GROUP))));
    }

    private static ModelPartVisibilityResolver compile() {
        ValidationReport report = new ValidationReport();
        ModelPartVisibilityFeature feature = ModelPartVisibilityParser.parse(object(AKR74RU_MODEL_PARTS), CONTEXT,
                report);
        assertNotNull(feature, () -> "the akr74ru rules must parse: " + report.diagnostics());
        assertEquals(0, report.count(Severity.WARNING), report.diagnostics().toString());
        Set<String> unknown = new LinkedHashSet<>();
        ModelPartVisibilityResolver resolver = ModelPartVisibilityResolver.compile(feature, akr74RuModel(),
                unknown::add);
        assertTrue(unknown.isEmpty(), () -> "every akr74ru rule names a real bone: " + unknown);
        return resolver;
    }

    private static ModelPartVisibilityResolver resolver(String json) {
        ValidationReport report = new ValidationReport();
        ModelPartVisibilityFeature feature = ModelPartVisibilityParser.parse(object(json), CONTEXT, report);
        assertNotNull(feature, () -> "the rules must parse: " + report.diagnostics());
        assertEquals(0, report.count(Severity.WARNING), report.diagnostics().toString());
        return ModelPartVisibilityResolver.compile(feature, akr74RuModel(), name -> {
        });
    }

    private static RenderState gun(Set<String> ids, Set<String> groups) {
        return RenderState.onGun(ids, groups, 30);
    }

    private static void assertVisible(HiddenBones hidden, String bone) {
        assertFalse(hidden.contains(bone), () -> "the bone '" + bone + "' keeps its ordinary (visible) state");
    }

    private static JsonObject object(String json) {
        try {
            return JsoncReader.parse(json).getAsJsonObject();
        } catch (JsoncReader.JsoncException e) {
            throw new AssertionError("the test document is not valid JSONC: " + e.describe(), e);
        }
    }

    private static JsonObject document(Path file) throws Exception {
        return JsoncReader.parse(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static Path packRoot() throws Exception {
        URL url = ModelPartVisibilityAkr74RuTest.class.getClassLoader().getResource(PACK_DIRECTORY);
        if (url != null && "file".equals(url.getProtocol())) {
            return Path.of(url.toURI());
        }
        Path fallback = Path.of("src/main/resources").resolve(PACK_DIRECTORY);
        assertTrue(Files.isDirectory(fallback), "the bundled content pack must be reachable from the test");
        return fallback;
    }

    /**
     * @return a model carrying exactly the seven bones the {@code akr74ru} rules name
     */
    private static WeaponModel akr74RuModel() {
        ModelBone body = new ModelBone("body", null, Vec3.ZERO, Vec3.ZERO, List.of(), List.of());
        List<ModelBone> bones = new ArrayList<>();
        bones.add(body);
        for (String name : BONES) {
            bones.add(new ModelBone(name, "body", Vec3.ZERO, Vec3.ZERO, List.of(), List.of()));
        }
        return new WeaponModel(new ResourceId("arg_pack", "models/weapons/assault_rifles/akr74ru/akr74ru"),
                "geometry.akr74ru", "1.12.0", 1026, 1091, bones, List.of(body), 0, 0);
    }
}

