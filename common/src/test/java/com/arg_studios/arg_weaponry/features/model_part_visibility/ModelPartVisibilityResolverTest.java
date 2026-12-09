package com.arg_studios.arg_weaponry.features.model_part_visibility;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.features.model_part_visibility.ModelPartVisibilityFeature.ModelPartRule;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The compiled rule set: which bone is drawn, in which state, and what an unusable rule does.
 *
 * <p>The rules are compiled against a real model hierarchy - {@code body → reticle → reticle_glass} plus siblings - so the
 * descendant closure, the two render states and the last-rule-wins ordering are all exercised on data shaped like an
 * optic. Nothing here needs a game: the resolver only compares names.</p>
 */
class ModelPartVisibilityResolverTest {

    private static final String OVERLAY = "scope_overlay";
    private static final String RETICLE = "reticle";
    private static final String GLASS = "reticle_glass";
    private static final String BODY = "body";
    private static final String APERTURE = "scope_aperture";
    private static final String RING = "scope_aperture_ring";
    private static final String ATTACHED = ModelPartRule.IS_ATTACHED_TO_THE_WEAPON;

    @BeforeEach
    void clearCache() {
        ModelPartVisibilityResolver.invalidate();
    }

    @Test
    void aStandaloneRuleHidesTheBoneOnlyOffTheWeapon() {
        ModelPartVisibilityResolver resolver = compile(rule(OVERLAY, false, Map.of(ATTACHED, false)));

        assertFalse(resolver.isBoneVisible(OVERLAY, RenderState.STANDALONE),
                "as a standalone item the plate is not drawn");
        assertTrue(resolver.isBoneVisible(OVERLAY, RenderState.ON_WEAPON),
                "on the gun the same bone keeps its normal visibility, so scope_view still works");
        assertTrue(resolver.isBoneVisible(BODY, RenderState.STANDALONE));
        assertTrue(resolver.isBoneVisible(BODY, RenderState.ON_WEAPON));
    }

    @Test
    void aRuleWithNoConditionHidesInBothStates() {
        ModelPartVisibilityResolver resolver = compile(rule(RETICLE, false, Map.of()));

        assertFalse(resolver.isBoneVisible(RETICLE, RenderState.STANDALONE));
        assertFalse(resolver.isBoneVisible(RETICLE, RenderState.ON_WEAPON));
    }

    @Test
    void everyDescendantOfAHiddenBoneIsHidden() {
        ModelPartVisibilityResolver resolver = compile(rule(RETICLE, false, Map.of(ATTACHED, false)));

        assertFalse(resolver.isBoneVisible(RETICLE, RenderState.STANDALONE), "the named bone itself");
        assertFalse(resolver.isBoneVisible(GLASS, RenderState.STANDALONE),
                "a child of a hidden bone is hidden with it, cubes and all");
        assertTrue(resolver.isBoneVisible(GLASS, RenderState.ON_WEAPON),
                "and it comes back with its parent on the weapon");
    }

    @Test
    void theLastMatchingRuleWins() {
        ModelPartVisibilityResolver resolver = compile(
                rule(OVERLAY, false, Map.of(ATTACHED, false)),
                rule(OVERLAY, true, Map.of(ATTACHED, false)));

        assertTrue(resolver.isBoneVisible(OVERLAY, RenderState.STANDALONE),
                "the creator's last word for that bone is 'visible'");
    }

    @Test
    void aVisibleRuleNeverUnhidesAParent() {
        ModelPartVisibilityResolver resolver = compile(
                rule(RETICLE, false, Map.of()),
                rule(GLASS, true, Map.of()));

        assertFalse(resolver.isBoneVisible(RETICLE, RenderState.STANDALONE));
        assertFalse(resolver.isBoneVisible(GLASS, RenderState.STANDALONE),
                "hiding a bone hides its children, whatever a child rule says");
    }

    @Test
    void anUnknownPartIsSkippedWithoutFailingAnything() {
        Set<String> unknown = new LinkedHashSet<>();
        ModelPartVisibilityResolver resolver = ModelPartVisibilityResolver.compile(feature(
                rule("no_such_bone", false, Map.of()),
                rule(OVERLAY, false, Map.of(ATTACHED, false))), model(), unknown::add);

        assertEquals(Set.of("no_such_bone"), unknown, "the unknown name is reported once, not per frame");
        assertFalse(resolver.isBoneVisible(OVERLAY, RenderState.STANDALONE), "the usable rule still applies");
        assertTrue(resolver.isBoneVisible(BODY, RenderState.STANDALONE));
    }

    @Test
    void everyConditionOfARuleMustHold() {
        // The parser refuses unknown condition keys, so this can only be built in code; the resolver must still refuse to
        // hide anything when a condition cannot be evaluated rather than guessing.
        ModelPartRule twoConditions = new ModelPartRule(OVERLAY, false,
                Map.of(ATTACHED, false, "is_holstered", true));
        ModelPartVisibilityResolver resolver = compile(twoConditions);

        assertTrue(resolver.isBoneVisible(OVERLAY, RenderState.STANDALONE));
        assertTrue(resolver.isBoneVisible(OVERLAY, RenderState.ON_WEAPON));
    }

    @Test
    void anItemWithoutTheFeatureKeepsEveryBone() {
        ModelPartVisibilityResolver resolver = ModelPartVisibilityResolver.compile(null, model(), null);

        assertTrue(resolver.isEmpty());
        for (String bone : List.of(BODY, OVERLAY, RETICLE, GLASS)) {
            assertTrue(resolver.isBoneVisible(bone, RenderState.STANDALONE), bone);
            assertTrue(resolver.isBoneVisible(bone, RenderState.ON_WEAPON), bone);
        }
        assertTrue(ModelPartVisibilityResolver.none().isEmpty(), "and the shared empty resolver agrees");
        assertSame(ModelPartVisibilityResolver.none(),
                ModelPartVisibilityResolver.of("arg_pack:none", model(), () -> null),
                "a definition without the feature resolves to the shared empty resolver");
    }

    @Test
    void theResolverIsCompiledOncePerItemAndModel() {
        AtomicInteger reads = new AtomicInteger();
        String key = "arg_pack:dmr_default_scope";
        ModelPartVisibilityFeature feature = feature(rule(OVERLAY, false, Map.of(ATTACHED, false)));

        ModelPartVisibilityResolver first = ModelPartVisibilityResolver.of(key, model(), () -> {
            reads.incrementAndGet();
            return feature;
        });
        ModelPartVisibilityResolver second = ModelPartVisibilityResolver.of(key, model(), () -> {
            reads.incrementAndGet();
            return feature;
        });

        assertSame(first, second, "the same item and model reuse the compiled rules");
        assertEquals(1, reads.get(), "the definition is read once, not once per frame");
        assertEquals(1, ModelPartVisibilityResolver.cachedCount());

        ModelPartVisibilityResolver.invalidate();
        assertEquals(0, ModelPartVisibilityResolver.cachedCount(), "a reload forgets everything");
    }

    @Test
    void aBrokenDefinitionIsIgnoredInsteadOfThrowing() {
        ModelPartVisibilityResolver resolver = ModelPartVisibilityResolver.of("arg_pack:broken", model(), () -> {
            throw new IllegalStateException("the document cannot be read");
        });

        assertTrue(resolver.isEmpty(), "the item renders exactly as it did before the feature existed");
        assertTrue(resolver.isBoneVisible(OVERLAY, RenderState.STANDALONE));
    }

    @Test
    void theReferencePlatesOfAnOverlayAreHiddenStandaloneEvenWithNoFeature() {
        // This is the ground-item bug: the aperture group and the overlay plate exist only to position a quad and to
        // describe the bore the depth punch opens. Standalone nothing paints a quad and nothing punches a bore, so
        // drawing them put a black disc across a scope lying on the ground.
        ModelPartVisibilityResolver resolver = ModelPartVisibilityResolver.compile(null, model(),
                Set.of(OVERLAY, APERTURE), name -> {
                });

        assertFalse(resolver.isBoneVisible(APERTURE, RenderState.STANDALONE),
                "the bore's own disc is not drawn on a standalone optic");
        assertFalse(resolver.isBoneVisible(OVERLAY, RenderState.STANDALONE),
                "and neither is the plate an overlay positions its quad from");
        assertTrue(resolver.isBoneVisible(RING, RenderState.STANDALONE),
                "the visible aperture ring is ordinary geometry and stays");
        assertTrue(resolver.isBoneVisible(BODY, RenderState.STANDALONE));

        assertTrue(resolver.isBoneVisible(APERTURE, RenderState.ON_WEAPON),
                "on the gun the aperture group is still the geometry the punch reads");
        assertTrue(resolver.isBoneVisible(OVERLAY, RenderState.ON_WEAPON));
        assertTrue(resolver.isBoneVisible(RING, RenderState.ON_WEAPON));
    }

    @Test
    void anExplicitRuleStillHasTheLastWordOverAReferencePlate() {
        ModelPartVisibilityResolver resolver = ModelPartVisibilityResolver.compile(
                feature(rule(OVERLAY, true, Map.of(ATTACHED, false))), model(), Set.of(OVERLAY, APERTURE),
                name -> {
                });

        assertTrue(resolver.isBoneVisible(OVERLAY, RenderState.STANDALONE),
                "a creator who asks for the plate in the standalone state gets it");
        assertFalse(resolver.isBoneVisible(APERTURE, RenderState.STANDALONE),
                "the plate with no rule stays hidden");
    }

    private static ModelPartVisibilityResolver compile(ModelPartRule... rules) {
        return ModelPartVisibilityResolver.compile(feature(rules), model(), name -> {
        });
    }

    private static ModelPartVisibilityFeature feature(ModelPartRule... rules) {
        return new ModelPartVisibilityFeature(List.of(rules), new JsonObject());
    }

    private static ModelPartRule rule(String part, boolean visible, Map<String, Boolean> when) {
        return new ModelPartRule(part, visible, when);
    }

    /**
     * @return a model shaped like an optic: a body with an overlay plate, a reticle and a child of that reticle
     */
    private static WeaponModel model() {
        ModelBone glass = new ModelBone(GLASS, RETICLE, Vec3.ZERO, Vec3.ZERO, List.of(), List.of());
        ModelBone reticle = new ModelBone(RETICLE, BODY, Vec3.ZERO, Vec3.ZERO, List.of(), List.of(glass));
        ModelBone overlay = new ModelBone(OVERLAY, BODY, Vec3.ZERO, Vec3.ZERO, List.of(), List.of());
        ModelBone aperture = new ModelBone(APERTURE, BODY, Vec3.ZERO, Vec3.ZERO, List.of(), List.of());
        ModelBone ring = new ModelBone(RING, BODY, Vec3.ZERO, Vec3.ZERO, List.of(), List.of());
        ModelBone body = new ModelBone(BODY, null, Vec3.ZERO, Vec3.ZERO, List.of(),
                List.of(reticle, overlay, aperture, ring));
        return new WeaponModel(new ResourceId("arg_pack", "models/test_scope"), "geometry.test_scope", "1.12.0",
                64, 64, List.of(body, reticle, glass, overlay, aperture, ring), List.of(body), 0, 0);
    }
}
