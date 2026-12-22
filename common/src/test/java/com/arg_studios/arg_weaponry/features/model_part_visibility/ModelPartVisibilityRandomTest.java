package com.arg_studios.arg_weaponry.features.model_part_visibility;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.definition.feature.FeatureContext;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The {@code random} keyword in a {@code model_part_visibility} condition.
 *
 * <p>Every spelling the condition language offers is read: the string {@code "random"}, an item of a {@code when} or
 * {@code all}/{@code any} array, the boolean key {@code {"random": true}} and {@code not}. A random rule only applies
 * while its other conditions hold, a rule without the keyword keeps its priority, and the roll is held across frames
 * for one state and made again only when that state - the fitted attachments or the live values the rules read -
 * changes, so the visibility never flickers.</p>
 */
class ModelPartVisibilityRandomTest {

    private static final String SIGHT = "sight";
    private static final FeatureContext CONTEXT = new FeatureContext("arg_pack", "weapons_test.json", "$");
    private static final int ROLLS = 200;

    @BeforeEach
    void clearCache() {
        ModelPartVisibilityResolver.invalidate();
    }

    // ---------------------------------------------------------------- parsing

    @Test
    void everySpellingOfRandomIsAcceptedAndMarksTheRule() throws Exception {
        ValidationReport report = new ValidationReport();
        ModelPartVisibilityFeature feature = ModelPartVisibilityParser.parse(JsoncReader.parse("""
                {
                  "feature_type": "model_part_visibility",
                  "model_parts": [
                    { "part_name": "sight", "visible": false, "when": "random" },
                    { "part_name": "sight", "visible": false, "when": ["ammo_count > 0", "random"] },
                    { "part_name": "sight", "visible": false, "when": { "random": true } },
                    { "part_name": "sight", "visible": false,
                      "when": { "all": [{ "random": true }, { "ammo_count": 0 }] } },
                    { "part_name": "sight", "visible": false,
                      "when": { "any": [{ "random": true }, { "ammo_count": 0 }] } },
                    { "part_name": "sight", "visible": false, "when": { "not": { "random": true } } },
                    { "part_name": "sight", "visible": false,
                      "when": { "random": true, "ammo_count": 0 } },
                    { "part_name": "sight", "visible": false, "when": "ammo_count > 0 && random" },
                    { "part_name": "sight", "visible": false, "when": { "random": false } }
                  ]
                }
                """).getAsJsonObject(), CONTEXT, report);

        assertNotNull(feature);
        assertTrue(report.diagnostics().isEmpty(), "every spelling must read silently: " + report.diagnostics());
        assertEquals(9, feature.rules().size());
        for (int index = 0; index < 8; index++) {
            assertTrue(feature.rules().get(index).usesRandom(), "rule " + index + " declares the random keyword");
        }
        assertFalse(feature.rules().get(8).usesRandom(), "'random': false is not a random candidate");
        assertTrue(feature.rules().get(8).isUnconditional(), "'random': false leaves an ordinary unconditional rule");

        // 'random' inside an array next to an ammo comparison still gates on that comparison.
        PartCondition gated = feature.rules().get(1).when();
        assertEquals(PartCondition.Truth.TRUE, gated.evaluate(RenderState.standalone(3)));
        assertEquals(PartCondition.Truth.FALSE, gated.evaluate(RenderState.standalone(0)));

        // The keyword is a marker, not a comparison: 'not' of it keeps the marker.
        assertTrue(PartConditions.isRandomMarker(PartConditions.not(PartConditions.random())));
        assertEquals(PartCondition.Truth.TRUE, feature.rules().get(5).when().evaluate(RenderState.ON_WEAPON));
    }

    // ---------------------------------------------------------------- selection

    @Test
    void theRandomVisibilityIsStableAcrossFramesAndRerollsWhenTheStateChanges() {
        ModelPartVisibilityResolver resolver = resolver("""
                [
                  { "part_name": "sight", "visible": false, "when": { "random": true, "ammo_count": "ammo_count > 0" } },
                  { "part_name": "sight", "visible": true, "when": { "random": true, "ammo_count": "ammo_count > 0" } }
                ]
                """);
        RenderState state = RenderState.onGun(Set.of(), Set.of(), 7);

        boolean first = resolver.isBoneVisible(SIGHT, state);
        for (int frame = 0; frame < ROLLS; frame++) {
            assertEquals(first, resolver.isBoneVisible(SIGHT, state),
                    "the same state must answer the same on every frame, or the visibility would flicker");
        }

        Set<Boolean> seen = new HashSet<>();
        for (int ammo = 1; ammo <= ROLLS; ammo++) {
            seen.add(resolver.isBoneVisible(SIGHT, RenderState.onGun(Set.of(), Set.of(), ammo)));
        }
        assertEquals(Set.of(true, false), seen,
                "a changed ammunition count - which the rule reads - is a new state and rolls again");
    }

    @Test
    void aRuleWithoutRandomKeepsItsPriorityOverTheRandomOnes() {
        ModelPartVisibilityResolver resolver = resolver("""
                [
                  { "part_name": "sight", "visible": true, "when": "random" },
                  { "part_name": "sight", "visible": true, "when": "random" },
                  { "part_name": "sight", "visible": false, "when": { "ammo_count": "ammo_count > 0" } }
                ]
                """);

        for (int ammo = 1; ammo <= ROLLS; ammo++) {
            assertFalse(resolver.isBoneVisible(SIGHT, RenderState.onGun(Set.of(), Set.of(), ammo)),
                    "the matching rule without 'random' always wins, whatever the roll would have been");
        }
    }

    @Test
    void aRandomRuleAppliesOnlyWhileItsOtherConditionsHold() {
        ModelPartVisibilityResolver resolver = resolver("""
                [
                  { "part_name": "sight", "visible": false, "when": { "random": true, "ammo_count": 0 } },
                  { "part_name": "sight", "visible": true, "when": { "random": true, "ammo_count": 0 } }
                ]
                """);

        assertTrue(resolver.isBoneVisible(SIGHT, RenderState.onGun(Set.of(), Set.of(), 5)),
                "with rounds in the magazine neither random rule is eligible and the bone keeps its ordinary visibility");

        Set<Boolean> seen = new HashSet<>();
        for (int roll = 0; roll < ROLLS; roll++) {
            RenderState empty = RenderState.onGun(Set.of(), Set.of(), 0);
            boolean hidden = !resolver.isBoneVisible(SIGHT, empty);
            assertEquals(hidden, !resolver.isBoneVisible(SIGHT, empty),
                    "one magazine state keeps its roll across frames");
            seen.add(hidden);
            // An unrelated state forces the next magazine state to roll again.
            resolver.isBoneVisible(SIGHT, RenderState.onGun(Set.of(), Set.of(), 3));
        }
        assertEquals(Set.of(true, false), seen, "both random rules are picked over many magazine states");
    }

    @Test
    void aLiveValueTheConditionDoesNotReadDoesNotReroll() {
        ModelPartVisibilityResolver resolver = resolver("""
                [
                  { "part_name": "sight", "visible": false,
                    "when": { "random": true, "supports_attachment_tag_groups": "arg_sights_default" } },
                  { "part_name": "sight", "visible": true,
                    "when": { "random": true, "supports_attachment_tag_groups": "arg_sights_default" } }
                ]
                """);
        Set<String> groups = Set.of("arg_sights_default");

        boolean first = resolver.isBoneVisible(SIGHT, RenderState.onGun(Set.of(), groups, 5));
        for (int ammo = 0; ammo < ROLLS; ammo++) {
            assertEquals(first, resolver.isBoneVisible(SIGHT, RenderState.onGun(Set.of(), groups, ammo)),
                    "ammunition is not part of any condition here, so it must not re-roll the visibility");
        }

        Set<Boolean> seen = new HashSet<>();
        for (int roll = 0; roll < ROLLS; roll++) {
            seen.add(resolver.isBoneVisible(SIGHT, RenderState.onGun(Set.of(), groups, 5)));
            // A different fitted attachment configuration is a new state and rolls again.
            resolver.isBoneVisible(SIGHT, RenderState.onGun(Set.of("arg_pack:dmr_default_scope"), groups, 5));
        }
        assertEquals(Set.of(true, false), seen, "a changed attachment set rolls the pool again");
    }

    @Test
    void aRandomRuleWhoseGroupIsNotFittedNeverApplies() {
        ModelPartVisibilityResolver resolver = resolver("""
                [
                  { "part_name": "sight", "visible": false, "when": { "supports_attachment_tag_groups": "arg_stocks_default" } },
                  { "part_name": "sight", "visible": false, "when": { "random": true, "supports_attachment_tag_groups": "arg_suppressors_default" } }
                ]
                """);

        for (int roll = 0; roll < 20; roll++) {
            assertTrue(resolver.isBoneVisible(SIGHT, RenderState.onGun(Set.of(), Set.of("arg_sights_default"), 5)),
                    "the random rule's group is not fitted, so it is never eligible");
            resolver.isBoneVisible(SIGHT, RenderState.onGun(Set.of("arg_pack:dmr_default_scope"),
                    Set.of("arg_sights_default"), 5));
        }
    }

    // ---------------------------------------------------------------- helpers

    private static ModelPartVisibilityResolver resolver(String rules) {
        ValidationReport report = new ValidationReport();
        ModelPartVisibilityFeature feature;
        try {
            feature = ModelPartVisibilityParser.parse(JsoncReader.parse("""
                    { "feature_type": "model_part_visibility", "model_parts": %s }
                    """.formatted(rules)).getAsJsonObject(), CONTEXT, report);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        assertNotNull(feature);
        assertTrue(report.diagnostics().isEmpty(), report.diagnostics().toString());
        List<String> unknown = new ArrayList<>();
        ModelPartVisibilityResolver resolver = ModelPartVisibilityResolver.compile(feature, model(), unknown::add);
        assertTrue(unknown.isEmpty(), "every rule names a bone of the test model: " + unknown);
        return resolver;
    }

    private static WeaponModel model() {
        ModelBone sight = new ModelBone(SIGHT, "body", Vec3.ZERO, Vec3.ZERO, List.of(), List.of());
        ModelBone body = new ModelBone("body", null, Vec3.ZERO, Vec3.ZERO, List.of(), List.of(sight));
        return new WeaponModel(new ResourceId("arg_pack", "models/random_test_gun"), "geometry.random_test_gun",
                "1.12.0", 64, 64, List.of(body, sight), List.of(body), 0, 0);
    }
}
