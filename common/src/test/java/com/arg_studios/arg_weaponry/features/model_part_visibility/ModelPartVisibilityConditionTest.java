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

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The unified snake_case {@code model_part_visibility} schema: {@code part_name} + {@code visible} + {@code when}.
 *
 * <p>Every document is read through {@link JsoncReader}, the same JSONC reader the content pipeline uses. The tests
 * cover the shipped pack patterns, every combinator, every attachment and live-state key, wildcards, UNKNOWN preview
 * safety, failure diagnostics and the removal of the old camelCase keys.</p>
 */
class ModelPartVisibilityConditionTest {

    private static final FeatureContext CONTEXT =
            new FeatureContext("arg_pack", "weapons_registry/weapons/test.json", "$.advanced_features[0]");
    private static final String SIGHTS = "sights";
    private static final String BODY = "body";
    private static final String FRONT = "frontsight";
    private static final String SCOPE_ID = "arg_pack:scope";
    private static final String SCOPE_GROUP = "arg_scope_default";

    @BeforeEach
    void clearCache() {
        ModelPartVisibilityResolver.invalidate();
    }

    private static ModelPartVisibilityResolver resolver(String json) {
        ValidationReport report = new ValidationReport();
        ModelPartVisibilityFeature feature = parse(json, report);
        assertNotNull(feature, () -> "the feature must parse: " + report.diagnostics());
        assertEquals(0, report.count(Severity.ERROR), () -> report.diagnostics().toString());
        return ModelPartVisibilityResolver.compile(feature, model(), name -> {
        });
    }

    private static ModelPartVisibilityFeature parse(String json, ValidationReport report) {
        return ModelPartVisibilityParser.parse(object(json), CONTEXT, report);
    }

    private static JsonObject object(String json) {
        try {
            return JsoncReader.parse(json).getAsJsonObject();
        } catch (JsoncReader.JsoncException e) {
            throw new AssertionError("the test document is not valid JSONC: " + e.describe(), e);
        }
    }

    private static RenderState gun(Set<String> ids, Set<String> groups, int ammo) {
        return RenderState.onGun(ids, groups, ammo);
    }

    private static RenderState gun(Set<String> ids, Set<String> groups, Set<String> categories,
                                   Set<String> slots, Set<String> paths, int ammo) {
        return RenderState.onGun(ids, groups, categories, slots, paths, ammo);
    }

    private static RenderState liveGun(String fireMode, Boolean inHands, Boolean reloading,
                                       Boolean emptyReload, Boolean aiming, int ammo) {
        return RenderState.onGun(Set.of(), Set.of(), ammo)
                .withLive(new GunLiveState(fireMode, inHands, reloading, emptyReload, aiming));
    }

    private static WeaponModel model() {
        ModelBone glass = new ModelBone("reticle_glass", "reticle", Vec3.ZERO, Vec3.ZERO, List.of(), List.of());
        ModelBone reticle = new ModelBone("reticle", BODY, Vec3.ZERO, Vec3.ZERO, List.of(), List.of(glass));
        ModelBone overlay = new ModelBone("scope_overlay", BODY, Vec3.ZERO, Vec3.ZERO, List.of(), List.of());
        ModelBone frontSight = new ModelBone(FRONT, SIGHTS, Vec3.ZERO, Vec3.ZERO, List.of(), List.of());
        ModelBone rearSight = new ModelBone("rearsight", SIGHTS, Vec3.ZERO, Vec3.ZERO, List.of(), List.of());
        ModelBone sights = new ModelBone(SIGHTS, BODY, Vec3.ZERO, Vec3.ZERO, List.of(),
                List.of(frontSight, rearSight));
        ModelBone sightFront = new ModelBone("sight_front", BODY, Vec3.ZERO, Vec3.ZERO, List.of(), List.of());
        ModelBone sightRear = new ModelBone("sight_rear", BODY, Vec3.ZERO, Vec3.ZERO, List.of(), List.of());
        ModelBone body = new ModelBone(BODY, null, Vec3.ZERO, Vec3.ZERO, List.of(),
                List.of(reticle, overlay, sights, sightFront, sightRear));
        return new WeaponModel(new ResourceId("arg_pack", "models/test_condition"), "geometry.test_condition",
                "1.12.0", 64, 64,
                List.of(body, reticle, glass, overlay, sights, frontSight, rearSight, sightFront, sightRear),
                List.of(body), 0, 0);
    }

    // --- shipped pack patterns and unified polarity ------------------------------------------------

    @Test
    void akrStyleVisibleTrueRuleSpeaksOnlyWhileTheSightGroupIsFitted() {
        ModelPartVisibilityResolver resolver = resolver("""
                {"model_parts": [
                  {"part_name": "sights", "visible": true,
                   "when": {"supports_attachment_tag_groups": ["arg_sights_default"]}}
                ]}
                """);

        assertTrue(resolver.isBoneVisible(SIGHTS,
                        gun(Set.of("arg_pack:reflex_sight"), Set.of("arg_sights_default"), 30)),
                "with a sight attachment fitted the rule holds and the bone is shown");
        assertTrue(resolver.isBoneVisible(SIGHTS, gun(Set.of(), Set.of(), 30)),
                "without a sight the condition is false, so the rule is silent and the bone keeps its ordinary"
                        + " (visible) state - a false condition never flips or hides geometry");

        ModelPartVisibilityResolver hiding = resolver("""
                {"model_parts": [
                  {"part_name": "sights", "visible": false,
                   "when": {"supports_attachment_tag_groups": ["arg_sights_default"]}}
                ]}
                """);
        assertFalse(hiding.isBoneVisible(SIGHTS,
                        gun(Set.of("arg_pack:reflex_sight"), Set.of("arg_sights_default"), 30)),
                "the same condition with visible:false hides the bone while it holds");
        assertTrue(hiding.isBoneVisible(SIGHTS, gun(Set.of(), Set.of(), 30)),
                "and leaves the bone alone once the condition no longer holds");
    }

    @Test
    void akrStyleVisibleFalseRuleHidesTheDefaultSightOnlyWhileTheSightGroupIsFitted() {
        ModelPartVisibilityResolver resolver = resolver("""
                {"model_parts": [
                  {"part_name": "sights", "visible": false,
                   "when": {"supports_attachment_tag_groups": ["arg_sights_default"]}}
                ]}
                """);

        assertFalse(resolver.isBoneVisible(SIGHTS,
                        gun(Set.of("arg_pack:reflex_sight"), Set.of("arg_sights_default"), 30)),
                "the fitted sight hides the default sight");
        assertTrue(resolver.isBoneVisible(SIGHTS, gun(Set.of(), Set.of(), 30)),
                "with no sight fitted the default sight is shown again");
    }

    @Test
    void dmrStyleGroupArrayHidesTheIronSightsForEitherOptic() {
        ModelPartVisibilityResolver resolver = resolver("""
                {"model_parts": [
                  {"part_name": "sights", "visible": false,
                   "when": {"supports_attachment_tag_groups": ["arg_scope_default", "arg_sights_default"]}}
                ]}
                """);

        assertFalse(resolver.isBoneVisible(SIGHTS, gun(Set.of(SCOPE_ID), Set.of(SCOPE_GROUP), 30)));
        assertFalse(resolver.isBoneVisible(SIGHTS,
                gun(Set.of("arg_pack:reflex_sight"), Set.of("arg_sights_default"), 30)));
        assertFalse(resolver.isBoneVisible(FRONT, gun(Set.of(SCOPE_ID), Set.of(SCOPE_GROUP), 30)),
                "the whole sights subtree goes with the hidden bone");
        assertTrue(resolver.isBoneVisible(SIGHTS, gun(Set.of(), Set.of(), 30)));
        assertTrue(resolver.isBoneVisible(SIGHTS, gun(Set.of("arg_pack:arg_suppressor"),
                Set.of("arg_muzzle_default"), 30)));
    }

    @Test
    void scopeStyleAttachedConditionStillSeparatesStandaloneAndOnWeapon() {
        ModelPartVisibilityResolver hidden = resolver("""
                {"model_parts": [
                  {"part_name": "sights", "visible": false,
                   "when": {"is_attached_to_the_weapon": false}}
                ]}
                """);
        ModelPartVisibilityResolver shown = resolver("""
                {"model_parts": [
                  {"part_name": "sights", "visible": true,
                   "when": {"is_attached_to_the_weapon": false}}
                ]}
                """);

        assertFalse(hidden.isBoneVisible(SIGHTS, RenderState.STANDALONE));
        assertTrue(hidden.isBoneVisible(SIGHTS, RenderState.ON_WEAPON),
                "on the weapon the condition is false, so the visible:false rule is silent");
        assertTrue(shown.isBoneVisible(SIGHTS, RenderState.STANDALONE),
                "as a standalone item the visible:true rule holds and shows the bone");
        assertTrue(shown.isBoneVisible(SIGHTS, RenderState.ON_WEAPON),
                "on the weapon the condition is false, so the visible:true rule is silent and the bone keeps its"
                        + " ordinary visibility");

        ModelPartVisibilityResolver onWeaponOnly = resolver("""
                {"model_parts": [
                  {"part_name": "sights", "visible": false,
                   "when": {"is_attached_to_the_weapon": true}}
                ]}
                """);
        assertTrue(onWeaponOnly.isBoneVisible(SIGHTS, RenderState.STANDALONE));
        assertFalse(onWeaponOnly.isBoneVisible(SIGHTS, RenderState.ON_WEAPON),
                "the mirrored condition hides the bone only while it is mounted on a gun");
    }

    @Test
    void visibleDefaultsToTrueAndNoWhenAlwaysApplies() {
        ModelPartVisibilityResolver hidden = resolver("""
                {"model_parts": [{"part_name": "sights", "visible": false}]}
                """);
        ModelPartVisibilityResolver shown = resolver("""
                {"model_parts": [{"part_name": "sights"}]}
                """);

        assertFalse(hidden.isBoneVisible(SIGHTS, RenderState.STANDALONE));
        assertFalse(hidden.isBoneVisible(SIGHTS, RenderState.ON_WEAPON));
        assertTrue(shown.isBoneVisible(SIGHTS, RenderState.STANDALONE));
        assertTrue(shown.isBoneVisible(SIGHTS, RenderState.ON_WEAPON));

        ModelPartVisibilityResolver withEmptyWhen = resolver("""
                {"model_parts": [{"part_name": "sights", "visible": false, "when": {}}]}
                """);
        assertFalse(withEmptyWhen.isBoneVisible(SIGHTS, RenderState.STANDALONE),
                "an empty when object restricts nothing");
    }

    @Test
    void noRuleForABoneLeavesItVisible() {
        ModelPartVisibilityResolver resolver = resolver("""
                {"model_parts": [{"part_name": "reticle", "visible": false}]}
                """);

        assertTrue(resolver.isBoneVisible(SIGHTS, RenderState.STANDALONE));
        assertTrue(resolver.isBoneVisible(BODY, RenderState.ON_WEAPON));
    }

    // --- combinators and shorthand strings -----------------------------------------------------------

    @Test
    void thePluralAttachmentIdSpellingsAreAcceptedToo() {
        // The same key the sound feature uses for "any of these attachments": one list, several ids, one rule.
        ModelPartVisibilityResolver positive = resolver("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"supports_attachments": ["arg_pack:scope", "arg_pack:drum_mag"]}}]}
                """);
        assertFalse(positive.isBoneVisible(SIGHTS, gun(Set.of("arg_pack:scope"), Set.of(), 5)),
                "the returned scope is one of the listed attachments");
        assertFalse(positive.isBoneVisible(SIGHTS, gun(Set.of("arg_pack:drum_mag"), Set.of(), 5)),
                "so is the drum magazine");
        assertTrue(positive.isBoneVisible(SIGHTS, gun(Set.of("arg_pack:other"), Set.of(), 5)),
                "an attachment that is not on the list does not hide the bone");
        assertTrue(positive.isBoneVisible(SIGHTS, gun(Set.of(), Set.of(), 5)));

        ModelPartVisibilityResolver negative = resolver("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"does_not_supports_attachments": ["arg_pack:scope", "arg_pack:drum_mag"]}}]}
                """);
        assertFalse(negative.isBoneVisible(SIGHTS, gun(Set.of("arg_pack:other"), Set.of(), 5)),
                "none of the excluded ids is fitted, so the rule holds");
        assertTrue(negative.isBoneVisible(SIGHTS, gun(Set.of("arg_pack:drum_mag"), Set.of(), 5)),
                "a fitted excluded id makes the rule false");

        ValidationReport report = new ValidationReport();
        parse("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"has_attachments": "arg_pack:scope",
                                           "missing_attachments": "arg_pack:drum_mag",
                                           "supports_attachments": "arg_pack:scope"}}]}
                """, report);
        assertEquals(0, report.diagnostics().size(),
                () -> "every plural spelling must read silently: " + report.diagnostics());
    }

    @Test
    void allRequiresEveryChildToHoldAndMultipleKeysAreAnImplicitAnd() {
        ModelPartVisibilityResolver explicit = resolver("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"all": [
                                    "ammo_count > 0",
                                    {"has_attachment": "arg_pack:scope"}
                                  ]}}]}
                """);
        ModelPartVisibilityResolver implicit = resolver("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"ammo_count": "ammo_count > 0",
                                           "has_attachment": "arg_pack:scope"}}]}
                """);

        for (ModelPartVisibilityResolver resolver : List.of(explicit, implicit)) {
            assertFalse(resolver.isBoneVisible(SIGHTS, gun(Set.of(SCOPE_ID), Set.of(), 5)));
            assertTrue(resolver.isBoneVisible(SIGHTS, gun(Set.of(SCOPE_ID), Set.of(), 0)),
                    "one child fails, so visible:false shows the bone");
            assertTrue(resolver.isBoneVisible(SIGHTS, gun(Set.of(), Set.of(), 5)));
        }
    }

    @Test
    void anyNeedsOneChildAndAcceptsStringAndObjectChildren() {
        ModelPartVisibilityResolver resolver = resolver("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"any": [
                                    "ammo_count == 0",
                                    {"has_attachment": "arg_pack:scope"}
                                  ]}}]}
                """);

        assertFalse(resolver.isBoneVisible(SIGHTS, gun(Set.of(), Set.of(), 0)), "the string child holds");
        assertFalse(resolver.isBoneVisible(SIGHTS, gun(Set.of(SCOPE_ID), Set.of(), 5)), "the object child holds");
        assertTrue(resolver.isBoneVisible(SIGHTS, gun(Set.of(), Set.of(), 5)), "no child holds");
    }

    @Test
    void notNegatesNestedCombinatorsAndStringChildren() {
        ModelPartVisibilityResolver resolver = resolver("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"not": {"all": [
                                    {"has_attachment_group": "arg_scope_default"},
                                    "ammo_count == 0"
                                  ]}}}]}
                """);

        assertTrue(resolver.isBoneVisible(SIGHTS, gun(Set.of(SCOPE_ID), Set.of(SCOPE_GROUP), 0)),
                "both children hold, so not(...) is false and visible:false shows the bone");
        assertFalse(resolver.isBoneVisible(SIGHTS, gun(Set.of(SCOPE_ID), Set.of(SCOPE_GROUP), 5)),
                "not(...) is true here, so visible:false hides the bone");
        assertFalse(resolver.isBoneVisible(SIGHTS, gun(Set.of(), Set.of(), 0)));

        ModelPartVisibilityResolver negatedString = resolver("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"not": "ammo_count == 0"}}]}
                """);
        assertTrue(negatedString.isBoneVisible(SIGHTS, gun(Set.of(), Set.of(), 0)));
        assertFalse(negatedString.isBoneVisible(SIGHTS, gun(Set.of(), Set.of(), 1)));
    }

    @Test
    void topLevelWhenShorthandStringIsAnAmmoCountExpression() {
        ModelPartVisibilityResolver snake = resolver("""
                {"model_parts": [{"part_name": "sights", "visible": false, "when": "ammo_count == 0"}]}
                """);
        ModelPartVisibilityResolver shippedSpelling = resolver("""
                {"model_parts": [{"part_name": "sights", "visible": false, "when": "ammoCount == 0"}]}
                """);

        for (ModelPartVisibilityResolver resolver : List.of(snake, shippedSpelling)) {
            assertFalse(resolver.isBoneVisible(SIGHTS, gun(Set.of(), Set.of(), 0)),
                    "the shorthand string holds while the magazine is empty, so visible:false hides the bone");
            assertTrue(resolver.isBoneVisible(SIGHTS, gun(Set.of(), Set.of(), 1)),
                    "with ammunition left the shorthand no longer holds and the rule stays silent");
        }
    }

    // --- attachment conditions -----------------------------------------------------------------------

    @Test
    void hasAttachmentAndMissingAttachmentMatchById() {
        ModelPartVisibilityResolver single = resolver("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"has_attachment": "arg_pack:scope"}}]}
                """);
        ModelPartVisibilityResolver list = resolver("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"has_attachment": ["arg_pack:scope", "arg_pack:sight"]}}]}
                """);
        ModelPartVisibilityResolver missing = resolver("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"missing_attachment": "arg_pack:scope"}}]}
                """);

        assertFalse(single.isBoneVisible(SIGHTS, gun(Set.of(SCOPE_ID), Set.of(), 30)));
        assertTrue(single.isBoneVisible(SIGHTS, gun(Set.of("arg_pack:other"), Set.of(), 30)));
        assertFalse(list.isBoneVisible(SIGHTS, gun(Set.of("arg_pack:sight"), Set.of(), 30)));
        assertTrue(list.isBoneVisible(SIGHTS, gun(Set.of(), Set.of(), 30)));
        assertFalse(missing.isBoneVisible(SIGHTS, gun(Set.of(), Set.of(), 30)));
        assertTrue(missing.isBoneVisible(SIGHTS, gun(Set.of(SCOPE_ID), Set.of(), 30)));
    }

    @Test
    void shippedAttachmentAliasesStillWorkInsideWhen() {
        ModelPartVisibilityResolver supports = resolver("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"supports_attachment": "arg_pack:scope"}}]}
                """);
        ModelPartVisibilityResolver forbids = resolver("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"does_not_support_attachment":
                                           ["arg_pack:scope", "arg_pack:sight"]}}]}
                """);
        ModelPartVisibilityResolver forbidsAlt = resolver("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"does_not_supports_attachment": "arg_pack:scope"}}]}
                """);

        assertFalse(supports.isBoneVisible(SIGHTS, gun(Set.of(SCOPE_ID), Set.of(), 30)));
        assertTrue(supports.isBoneVisible(SIGHTS, gun(Set.of(), Set.of(), 30)));
        assertFalse(forbids.isBoneVisible(SIGHTS, gun(Set.of(), Set.of(), 30)));
        assertTrue(forbids.isBoneVisible(SIGHTS, gun(Set.of("arg_pack:sight"), Set.of(), 30)));
        assertFalse(forbidsAlt.isBoneVisible(SIGHTS, gun(Set.of(), Set.of(), 30)));
        assertTrue(forbidsAlt.isBoneVisible(SIGHTS, gun(Set.of(SCOPE_ID), Set.of(), 30)));
    }

    @Test
    void hasAttachmentInSlotAndMissingAttachmentInSlotReadSlotPaths() {
        RenderState withScope = gun(Set.of(SCOPE_ID), Set.of(SCOPE_GROUP), Set.of("scope"),
                Set.of("scope", "accessory"), Set.of("scope", "scope/accessory"), 30);
        RenderState empty = gun(Set.of(), Set.of(), Set.of(), Set.of(), Set.of(), 30);

        ModelPartVisibilityResolver slot = resolver("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"has_attachment_in_slot": "accessory"}}]}
                """);
        ModelPartVisibilityResolver missing = resolver("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"missing_attachment_in_slot": "muzzle"}}]}
                """);

        assertFalse(slot.isBoneVisible(SIGHTS, withScope));
        assertTrue(slot.isBoneVisible(SIGHTS, empty));
        assertFalse(missing.isBoneVisible(SIGHTS, withScope));
        assertTrue(missing.isBoneVisible(SIGHTS, gun(Set.of("arg_pack:muzzle_device"), Set.of(),
                Set.of("muzzle"), Set.of("muzzle"), Set.of("muzzle"), 30)),
                "the muzzle slot is occupied, so missing_attachment_in_slot is false and visible:false shows the bone");
    }

    @Test
    void hasAttachmentInCategoryAndMissingAttachmentInCategoryReadCategories() {
        RenderState withScope = gun(Set.of(SCOPE_ID), Set.of(SCOPE_GROUP), Set.of("scope"),
                Set.of("scope"), Set.of("scope"), 30);
        RenderState empty = gun(Set.of(), Set.of(), Set.of(), Set.of(), Set.of(), 30);

        ModelPartVisibilityResolver category = resolver("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"has_attachment_in_category": "scope"}}]}
                """);
        ModelPartVisibilityResolver missing = resolver("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"missing_attachment_in_category": "muzzle"}}]}
                """);

        assertFalse(category.isBoneVisible(SIGHTS, withScope));
        assertTrue(category.isBoneVisible(SIGHTS, empty));
        assertFalse(missing.isBoneVisible(SIGHTS, withScope));
        assertTrue(missing.isBoneVisible(SIGHTS, gun(Set.of("arg_pack:muzzle_device"), Set.of(),
                Set.of("muzzle"), Set.of("muzzle"), Set.of("muzzle"), 30)),
                "the muzzle category is present, so missing_attachment_in_category is false");
    }

    @Test
    void attachmentGroupConditionsAndTheirShippedAliasesReadGroups() {
        ModelPartVisibilityResolver group = resolver("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"has_attachment_group": "arg_scope_default"}}]}
                """);
        ModelPartVisibilityResolver missing = resolver("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"missing_attachment_group": "arg_scope_default"}}]}
                """);
        ModelPartVisibilityResolver shipped = resolver("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"supports_attachment_tag_groups": "arg_scope_default"}}]}
                """);
        ModelPartVisibilityResolver shippedMissing = resolver("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"does_not_supports_attachment_tag_groups": "arg_scope_default"}}]}
                """);

        assertFalse(group.isBoneVisible(SIGHTS, gun(Set.of(SCOPE_ID), Set.of(SCOPE_GROUP), 30)));
        assertTrue(group.isBoneVisible(SIGHTS, gun(Set.of(), Set.of(), 30)));
        assertFalse(missing.isBoneVisible(SIGHTS, gun(Set.of(), Set.of(), 30)));
        assertTrue(missing.isBoneVisible(SIGHTS, gun(Set.of(SCOPE_ID), Set.of(SCOPE_GROUP), 30)));
        assertFalse(shipped.isBoneVisible(SIGHTS, gun(Set.of(SCOPE_ID), Set.of(SCOPE_GROUP), 30)));
        assertFalse(shippedMissing.isBoneVisible(SIGHTS, gun(Set.of(), Set.of(), 30)));
        assertTrue(shippedMissing.isBoneVisible(SIGHTS, gun(Set.of(SCOPE_ID), Set.of(SCOPE_GROUP), 30)));
    }

    @Test
    void hasAttachmentAtPathAndMissingAttachmentAtPathMatchNestedSlotPaths() {
        RenderState nested = gun(Set.of(SCOPE_ID), Set.of(), Set.of("scope"), Set.of("scope", "accessory"),
                Set.of("scope", "scope/accessory"), 30);
        RenderState direct = gun(Set.of(SCOPE_ID), Set.of(), Set.of("scope"), Set.of("scope"),
                Set.of("scope"), 30);

        ModelPartVisibilityResolver prefix = resolver("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"has_attachment_at_path": "scope/accessory"}}]}
                """);
        ModelPartVisibilityResolver rootPrefix = resolver("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"has_attachment_at_path": "scope"}}]}
                """);
        ModelPartVisibilityResolver missing = resolver("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"missing_attachment_at_path": "scope/muzzle"}}]}
                """);

        assertFalse(prefix.isBoneVisible(SIGHTS, nested));
        assertTrue(prefix.isBoneVisible(SIGHTS, direct));
        assertFalse(rootPrefix.isBoneVisible(SIGHTS, nested));
        assertFalse(rootPrefix.isBoneVisible(SIGHTS, direct), "a prefix matches the path itself and below it");
        assertFalse(missing.isBoneVisible(SIGHTS, nested));
        assertTrue(missing.isBoneVisible(SIGHTS, gun(Set.of("arg_pack:muzzle_device"), Set.of(),
                Set.of("muzzle"), Set.of("scope", "muzzle"), Set.of("scope", "scope/muzzle"), 30)),
                "the path prefix is present, so missing_attachment_at_path is false");
    }

    // --- live weapon state conditions ----------------------------------------------------------------

    @Test
    void inHandsReadsTheDisplayContextAndSkipsWhenUnknown() {
        ModelPartVisibilityResolver held = resolver("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"in_hands": true}}]}
                """);
        ModelPartVisibilityResolver grounded = resolver("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"in_hands": false}}]}
                """);

        assertFalse(held.isBoneVisible(SIGHTS, liveGun(null, true, null, null, null, 30)));
        assertTrue(held.isBoneVisible(SIGHTS, liveGun(null, false, null, null, null, 30)));
        assertTrue(held.isBoneVisible(SIGHTS, liveGun(null, null, null, null, null, 30)),
                "an unknown held context skips the rule instead of hiding geometry");
        assertFalse(grounded.isBoneVisible(SIGHTS, liveGun(null, false, null, null, null, 30)));
        assertTrue(grounded.isBoneVisible(SIGHTS, liveGun(null, true, null, null, null, 30)));
    }

    @Test
    void fireModeAndNotFireModeMatchCaseInsensitivelyAndSkipWhenUnknown() {
        ModelPartVisibilityResolver selected = resolver("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"fire_mode": "AUTO"}}]}
                """);
        ModelPartVisibilityResolver unselected = resolver("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"not_fire_mode": ["single", "burst"]}}]}
                """);

        assertFalse(selected.isBoneVisible(SIGHTS, liveGun("auto", null, null, null, null, 30)));
        assertTrue(selected.isBoneVisible(SIGHTS, liveGun("single", null, null, null, null, 30)));
        assertTrue(selected.isBoneVisible(SIGHTS, liveGun(null, null, null, null, null, 30)),
                "an unknown fire mode skips the rule");
        assertTrue(unselected.isBoneVisible(SIGHTS, liveGun("burst", null, null, null, null, 30)),
                "burst is excluded, so not_fire_mode is false and visible:false shows the bone");
        assertFalse(unselected.isBoneVisible(SIGHTS, liveGun("auto", null, null, null, null, 30)),
                "auto is not excluded, so not_fire_mode is true and visible:false hides the bone");
    }

    @Test
    void ammoCountAcceptsAnExactIntegerAndBothExpressionSpellings() {
        ModelPartVisibilityResolver exact = resolver("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"ammo_count": 0}}]}
                """);
        assertFalse(exact.isBoneVisible(SIGHTS, gun(Set.of(), Set.of(), 0)));
        assertTrue(exact.isBoneVisible(SIGHTS, gun(Set.of(), Set.of(), 1)));
        assertTrue(exact.isBoneVisible(SIGHTS, RenderState.STANDALONE),
                "an unknown ammunition count skips the rule");

        ModelPartVisibilityResolver lessThan = resolver("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"ammo_count": "ammo_count < 5"}}]}
                """);
        assertFalse(lessThan.isBoneVisible(SIGHTS, gun(Set.of(), Set.of(), 4)));
        assertTrue(lessThan.isBoneVisible(SIGHTS, gun(Set.of(), Set.of(), 5)));

        ModelPartVisibilityResolver notZero = resolver("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"ammo_count": "ammo_count != 0"}}]}
                """);
        assertTrue(notZero.isBoneVisible(SIGHTS, gun(Set.of(), Set.of(), 0)));
        assertFalse(notZero.isBoneVisible(SIGHTS, gun(Set.of(), Set.of(), 1)));

        ModelPartVisibilityResolver shippedSpelling = resolver("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"ammo_count": "ammoCount == 0"}}]}
                """);
        assertFalse(shippedSpelling.isBoneVisible(SIGHTS, gun(Set.of(), Set.of(), 0)),
                "the shipped ammoCount expression spelling keeps working");
        assertTrue(shippedSpelling.isBoneVisible(SIGHTS, gun(Set.of(), Set.of(), 1)));
    }

    @Test
    void reloadEmptyReloadAndAimingReadTheLiveGunState() {
        ModelPartVisibilityResolver reloading = resolver("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"is_reloading": true}}]}
                """);
        ModelPartVisibilityResolver emptyReload = resolver("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"is_empty_reload": true}}]}
                """);
        ModelPartVisibilityResolver aiming = resolver("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"is_aiming": true}}]}
                """);

        assertFalse(reloading.isBoneVisible(SIGHTS, liveGun(null, true, true, false, false, 30)));
        assertTrue(reloading.isBoneVisible(SIGHTS, liveGun(null, true, false, false, false, 30)));
        assertTrue(reloading.isBoneVisible(SIGHTS, liveGun(null, true, null, null, null, 30)));
        assertFalse(emptyReload.isBoneVisible(SIGHTS, liveGun(null, true, true, true, false, 0)));
        assertTrue(emptyReload.isBoneVisible(SIGHTS, liveGun(null, true, true, false, false, 30)));
        assertFalse(aiming.isBoneVisible(SIGHTS, liveGun(null, true, false, false, true, 30)));
        assertTrue(aiming.isBoneVisible(SIGHTS, liveGun(null, true, false, false, false, 30)));
    }

    @Test
    void unknownContextsFollowThreeValuedLogic() {
        ModelPartVisibilityResolver anyOf = resolver("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"any": ["ammo_count == 0", {"in_hands": true}]}}]}
                """);
        assertFalse(anyOf.isBoneVisible(SIGHTS, RenderState.onGun(Set.of(), Set.of(),
                        RenderState.UNKNOWN_AMMO_COUNT)
                        .withLive(new GunLiveState(null, true, null, null, null))),
                "one child is TRUE, so any is TRUE even though the other is unknown");
        assertTrue(anyOf.isBoneVisible(SIGHTS, RenderState.STANDALONE),
                "both children are unknown, so any is unknown and the rule does not speak");
        assertTrue(anyOf.isBoneVisible(SIGHTS, gun(Set.of(), Set.of(), 5)),
                "ammo is known non-zero and the held context is unknown - still unknown, so no hiding");

        ModelPartVisibilityResolver allOf = resolver("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"all": ["ammo_count == 0", {"in_hands": true}]}}]}
                """);
        assertTrue(allOf.isBoneVisible(SIGHTS, RenderState.STANDALONE),
                "all of two unknown children is unknown, so the rule does not speak");
        assertTrue(allOf.isBoneVisible(SIGHTS, RenderState.onGun(Set.of(), Set.of(), 5)
                        .withLive(new GunLiveState(null, true, null, null, null))),
                "one FALSE child makes all FALSE regardless of the unknown child");
    }

    // --- wildcards, precedence, shipping parity and diagnostics ---------------------------------------

    @Test
    void wildcardPartNameHidesEveryMatchingBone() {
        ModelPartVisibilityResolver resolver = resolver("""
                {"model_parts": [{"part_name": "sight_*", "visible": false}]}
                """);

        assertFalse(resolver.isBoneVisible("sight_front", RenderState.STANDALONE));
        assertFalse(resolver.isBoneVisible("sight_rear", RenderState.STANDALONE));
        assertTrue(resolver.isBoneVisible(SIGHTS, RenderState.STANDALONE),
                "a bone that does not match the wildcard is untouched");
        assertTrue(resolver.isBoneVisible(BODY, RenderState.STANDALONE));

        Set<String> unknown = new LinkedHashSet<>();
        ModelPartVisibilityResolver none = ModelPartVisibilityResolver.compile(parse("""
                {"model_parts": [{"part_name": "ghost_*", "visible": false}]}
                """, new ValidationReport()), model(), unknown::add);
        assertTrue(none.isEmpty());
        assertEquals(Set.of("ghost_*"), unknown,
                "a wildcard that matches no bone is reported like an unknown name");
    }

    @Test
    void theLastRuleThatSpeaksForABoneWins() {
        ModelPartVisibilityResolver resolver = resolver("""
                {"model_parts": [
                  {"part_name": "sights", "visible": false,
                   "when": {"has_attachment_group": "arg_scope_default"}},
                  {"part_name": "sights", "visible": true,
                   "when": {"has_attachment_group": "arg_scope_default"}}
                ]}
                """);

        assertTrue(resolver.isBoneVisible(SIGHTS, gun(Set.of(SCOPE_ID), Set.of(SCOPE_GROUP), 30)),
                "both rules speak; the later visible:true rule replaces the earlier one");
        assertTrue(resolver.isBoneVisible(SIGHTS, gun(Set.of(), Set.of(), 30)),
                "without the group neither rule speaks, so the bone keeps its ordinary (visible) state");

        ModelPartVisibilityResolver reversed = resolver("""
                {"model_parts": [
                  {"part_name": "sights", "visible": true,
                   "when": {"has_attachment_group": "arg_scope_default"}},
                  {"part_name": "sights", "visible": false,
                   "when": {"has_attachment_group": "arg_scope_default"}}
                ]}
                """);
        assertFalse(reversed.isBoneVisible(SIGHTS, gun(Set.of(SCOPE_ID), Set.of(SCOPE_GROUP), 30)),
                "the last rule that speaks is the hiding one, so the bone is hidden");
    }

    @Test
    void liveConditionsAreEvaluatedPerDrawWithoutCachingTheLiveValue() {
        ModelPartVisibilityResolver resolver = resolver("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"ammo_count": "ammo_count == 0"}}]}
                """);

        assertFalse(resolver.isBoneVisible(SIGHTS, gun(Set.of(), Set.of(), 0)));
        assertTrue(resolver.isBoneVisible(SIGHTS, gun(Set.of(), Set.of(), 5)));
        assertFalse(resolver.isBoneVisible(SIGHTS, gun(Set.of(), Set.of(), 0)),
                "the same configuration answers differently when only the live count changed");
    }

    @Test
    void shippedPackRuleShapesParseWithoutAnyFinding() {
        ValidationReport report = new ValidationReport();
        ModelPartVisibilityFeature feature = parse("""
                {"model_parts": [
                  {"part_name": "sights", "visible": true,
                   "when": {"supports_attachment_tag_groups": ["arg_sights_default"]}},
                  {"part_name": "iron_sights", "visible": false,
                   "when": {"supports_attachment_tag_groups": ["arg_sights_default"]}},
                  {"part_name": "sights", "visible": false,
                   "when": {"supports_attachment_tag_groups": ["arg_scope_default", "arg_sights_default"]}},
                  {"part_name": "reticle", "visible": false,
                   "when": {"is_attached_to_the_weapon": false}},
                  {"part_name": "sights", "visible": false,
                   "when": {"supports_attachment_tag_groups": "arg_scope_default",
                            "does_not_support_attachment": "arg_pack:dmr_default_scope_tooltip.json",
                            "ammo_count": "ammoCount > 0"}}
                ]}
                """, report);

        assertNotNull(feature);
        assertEquals(5, feature.rules().size());
        assertEquals(0, report.count(Severity.WARNING), report.diagnostics().toString());
        assertEquals(0, report.count(Severity.ERROR));
    }

    @Test
    void unknownConditionKeyIsReportedAndOnlyThatRuleIsSkipped() {
        ValidationReport report = new ValidationReport();
        ModelPartVisibilityFeature feature = parse("""
                {"model_parts": [
                  {"part_name": "reticle", "visible": false},
                  {"part_name": "sights", "visible": false, "when": {"is_holstered": true}}
                ]}
                """, report);

        assertNotNull(feature);
        assertEquals(1, feature.rules().size(), "the usable rule survives");
        assertEquals("reticle", feature.rules().get(0).partName());
        assertEquals(1, report.count(Severity.WARNING), report.diagnostics().toString());
        assertTrue(report.diagnostics().get(0).location().endsWith("when.is_holstered"),
                () -> "the warning points at the bad key: " + report.diagnostics().get(0).location());
        assertEquals(0, report.count(Severity.ERROR));
    }

    @Test
    void malformedConditionsAreReportedAndNeverThrow() {
        ValidationReport report = new ValidationReport();
        ModelPartVisibilityFeature feature = parse("""
                {"model_parts": [
                  {"part_name": "sights", "visible": false, "when": "ammo_count is empty"},
                  {"part_name": "sights", "visible": false, "when": {"has_attachment": 7}},
                  {"part_name": "sights", "visible": false, "when": {"has_attachment_in_category": "Not A Category!"}},
                  {"part_name": "sights", "visible": false,
                   "when": {"all": [{"has_attachment": "arg_pack:scope"}, {"bogus": true}]}},
                  {"part_name": "sights", "visible": false, "when": {"any": "not an array"}},
                  {"part_name": "sights", "visible": false, "when": {"in_hands": "sometimes"}},
                  {"part_name": "sights", "visible": false, "when": {"not": ["ammo_count == 0"]}},
                  {"part_name": "sights", "visible": false, "when": {"ammo_count": 1.5}}
                ]}
                """, report);

        assertNotNull(feature);
        assertTrue(feature.isEmpty(), "every malformed rule is skipped");
        assertEquals(8, report.count(Severity.WARNING), report.diagnostics().toString());
        assertEquals(0, report.count(Severity.ERROR), "no malformed condition ever rejects the item");
        assertTrue(report.diagnostics().stream()
                        .anyMatch(diagnostic -> diagnostic.location().endsWith("when.all[1].bogus")),
                () -> "a nested failure points at the nested key: " + report.diagnostics());
    }

    @Test
    void anUnknownRulePropertyIsReportedAndTheRuleIsIgnored() {
        ValidationReport report = new ValidationReport();
        ModelPartVisibilityFeature feature = parse("""
                {"model_parts": [{"part_name": "sights", "visible": false, "foo": 1}]}
                """, report);

        assertNotNull(feature);
        assertTrue(feature.isEmpty());
        assertEquals(1, report.count(Severity.WARNING));
        assertTrue(report.diagnostics().get(0).location().endsWith("model_parts[0].foo"));
    }

    @Test
    void removedPointBlankCamelCaseKeysAreRejected() {
        ValidationReport report = new ValidationReport();
        ModelPartVisibilityFeature feature = parse("""
                {"model_parts": [
                  {"name": "sights", "visible": false},
                  {"part_name": "sights", "visible": false, "condition": {"hasAttachment": "arg_pack:scope"}},
                  {"part_name": "sights", "visible": false, "when": {"allOf": [{"hasAttachment": "arg_pack:scope"}]}},
                  {"part_name": "sights", "visible": false, "when": {"anyOf": [{"hasAttachment": "arg_pack:scope"}]}},
                  {"part_name": "sights", "visible": false, "when": {"hasAttachment": "arg_pack:scope"}},
                  {"part_name": "sights", "visible": false, "when": {"doesNotHaveAttachment": "arg_pack:scope"}},
                  {"part_name": "sights", "visible": false, "when": {"isGunInHands": true}},
                  {"part_name": "sights", "visible": false, "when": {"selectedFireMode": "auto"}},
                  {"part_name": "sights", "visible": false, "when": {"unselectedFireMode": "auto"}},
                  {"part_name": "sights", "visible": false, "when": {"ammoCount": 0}},
                  {"part_name": "sights", "visible": false, "when": {"isReloading": true}},
                  {"part_name": "sights", "visible": false, "when": {"onEmptyReload": true}},
                  {"part_name": "sights", "visible": false, "when": {"isAiming": true}}
                ]}
                """, report);

        assertNotNull(feature);
        assertTrue(feature.isEmpty(), "no removed camelCase key is accepted");
        assertEquals(13, report.count(Severity.WARNING), report.diagnostics().toString());
        assertEquals(0, report.count(Severity.ERROR));
    }

    @Test
    void aGunDropsTheAttachedFlagRuleButKeepsLiveConditions() {
        ValidationReport report = new ValidationReport();
        ModelPartVisibilityFeature feature = ModelPartVisibilityParser.parseForGun(object("""
                {"model_parts": [
                  {"part_name": "sights", "visible": false, "when": {"in_hands": true}},
                  {"part_name": "reticle", "visible": false,
                   "when": {"is_attached_to_the_weapon": true}}
                ]}
                """), CONTEXT, report);

        assertNotNull(feature);
        assertEquals(1, feature.rules().size(), "the live rule is meaningful on a gun and is kept");
        assertEquals("sights", feature.rules().get(0).partName());
        assertEquals(1, report.count(Severity.WARNING), "one warning for the dropped attached-flag rule");
    }
}
