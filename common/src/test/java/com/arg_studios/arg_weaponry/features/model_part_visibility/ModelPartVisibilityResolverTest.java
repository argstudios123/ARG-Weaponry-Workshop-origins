package com.arg_studios.arg_weaponry.features.model_part_visibility;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.client.animation.IdleAnimationSelector;
import com.arg_studios.arg_weaponry.features.model_part_visibility.ModelPartVisibilityFeature.ModelPartRule;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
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
    private static final String SIGHTS = "sights";
    private static final String FRONT_SIGHT = "frontsight";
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
        // Two real conditions that cannot both hold: the item is drawn on a gun, but no optic is fitted.
        ModelPartRule both = new ModelPartRule(OVERLAY, false, conditions(false, Set.of("arg_scope_default"),
                Set.of(), Set.of(), Set.of(), null));
        ModelPartVisibilityResolver resolver = compile(both);

        assertTrue(resolver.isBoneVisible(OVERLAY, RenderState.ON_WEAPON),
                "the group is not fitted, so the rule does not apply even though the state matches");
        assertFalse(resolver.isBoneVisible(OVERLAY, RenderState.onGun(Set.of("arg_pack:dmr_default_scope_tooltip.json"),
                Set.of("arg_scope_default"), 0)), "with both conditions true the bone is hidden");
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
        String key = "arg_pack:dmr_default_scope_tooltip.json";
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

    @Test
    void aTagGroupPresentHidesTheSightsAndRemovingItShowsThemAgain() {
        ModelPartVisibilityResolver resolver = compile(rule(SIGHTS, false,
                conditions(null, Set.of("arg_scope_default"), Set.of(), Set.of(), Set.of(), null)));
        RenderState withOptic = RenderState.onGun(Set.of("arg_pack:dmr_default_scope_tooltip.json"),
                Set.of("arg_scope_default"), 30);
        RenderState withoutOptic = RenderState.onGun(Set.of(), Set.of(), 30);

        assertFalse(resolver.isBoneVisible(SIGHTS, withOptic), "the optic declares the group, so the sights go");
        assertFalse(resolver.isBoneVisible(FRONT_SIGHT, withOptic), "and the whole subtree goes with them");
        assertTrue(resolver.isBoneVisible(SIGHTS, withoutOptic), "taking the optic off shows them again");
        assertTrue(resolver.isBoneVisible(FRONT_SIGHT, withoutOptic));
    }

    @Test
    void doesNotSupportTagGroupsIsTheInverse() {
        ModelPartVisibilityResolver resolver = compile(rule(SIGHTS, false,
                conditions(null, Set.of(), Set.of("arg_scope_default"), Set.of(), Set.of(), null)));

        assertFalse(resolver.isBoneVisible(SIGHTS, RenderState.onGun(Set.of(), Set.of(), 30)),
                "nothing declares the forbidden group, so the rule applies");
        assertTrue(resolver.isBoneVisible(SIGHTS, RenderState.onGun(Set.of("arg_pack:dmr_default_scope_tooltip.json"),
                Set.of("arg_scope_default"), 30)), "the forbidden group is fitted, so the rule does not apply");
    }

    @Test
    void supportsAttachmentMatchesByIdWithASingleIdOrAList() {
        ModelPartVisibilityResolver single = compile(rule(SIGHTS, false, conditions(null, Set.of(),
                Set.of(), Set.of("arg_pack:dmr_default_scope_tooltip.json"), Set.of(), null)));
        ModelPartVisibilityResolver list = compile(rule(SIGHTS, false, conditions(null, Set.of(),
                Set.of(), Set.of("arg_pack:dmr_default_scope_tooltip.json", "arg_pack:reflex_sight"), Set.of(), null)));

        RenderState withScope = RenderState.onGun(Set.of("arg_pack:dmr_default_scope_tooltip.json"), Set.of(), 30);
        RenderState withSight = RenderState.onGun(Set.of("arg_pack:reflex_sight"), Set.of(), 30);
        RenderState empty = RenderState.onGun(Set.of(), Set.of(), 30);

        assertFalse(single.isBoneVisible(SIGHTS, withScope), "the named id is fitted");
        assertTrue(single.isBoneVisible(SIGHTS, withSight), "a different id is not");
        assertFalse(list.isBoneVisible(SIGHTS, withScope), "any id of the list is enough");
        assertFalse(list.isBoneVisible(SIGHTS, withSight), "and so is the other one");
        assertTrue(list.isBoneVisible(SIGHTS, empty));
    }

    @Test
    void doesNotSupportAttachmentIsTheInverseOfSupportsAttachment() {
        ModelPartVisibilityResolver resolver = compile(rule(SIGHTS, false, conditions(null, Set.of(),
                Set.of(), Set.of(), Set.of("arg_pack:dmr_default_scope_tooltip.json"), null)));

        assertTrue(resolver.isBoneVisible(SIGHTS, RenderState.onGun(Set.of("arg_pack:dmr_default_scope_tooltip.json"),
                Set.of(), 30)), "the excluded id is fitted, so the rule does not apply");
        assertFalse(resolver.isBoneVisible(SIGHTS, RenderState.onGun(Set.of("arg_pack:reflex_sight"),
                Set.of(), 30)), "another id leaves the rule applying");
        assertFalse(resolver.isBoneVisible(SIGHTS, RenderState.onGun(Set.of(), Set.of(), 30)));
    }

    @Test
    void ammoCountZeroHidesTheBoneAndFiveShowsItAgain() {
        ModelPartVisibilityResolver resolver = compile(rule(SIGHTS, false, conditions(null, Set.of(),
                Set.of(), Set.of(), Set.of(), IdleAnimationSelector.compile("ammoCount == 0"))));

        assertFalse(resolver.isBoneVisible(SIGHTS, RenderState.onGun(Set.of(), Set.of(), 0)),
                "an empty magazine hides the sights");
        assertTrue(resolver.isBoneVisible(SIGHTS, RenderState.onGun(Set.of(), Set.of(), 5)),
                "five rounds show them again");
        assertFalse(resolver.isBoneVisible(SIGHTS, RenderState.onGun(Set.of(), Set.of(), 0)),
                "the same resolver answers again after the count changed: nothing is cached per count");
    }

    @Test
    void aRuleThatAsksForAmmunitionIsSkippedWhenNobodySuppliedACount() {
        ModelPartVisibilityResolver resolver = compile(rule(SIGHTS, false, conditions(null, Set.of(),
                Set.of(), Set.of(), Set.of(), IdleAnimationSelector.compile("ammoCount == 0"))));

        assertTrue(resolver.isBoneVisible(SIGHTS, RenderState.STANDALONE),
                "a draw that does not know the count must not hide anything for it");
        assertFalse(resolver.isBoneVisible(SIGHTS, RenderState.standalone(0)),
                "a standalone item that does know its count is evaluated normally");
    }

    @Test
    void severalKeysMustAllMatch() {
        ModelPartVisibilityResolver resolver = compile(rule(SIGHTS, false, conditions(null,
                Set.of("arg_scope_default"), Set.of("arg_suppressors_default"), Set.of(), Set.of(),
                IdleAnimationSelector.compile("ammoCount > 0"))));

        assertFalse(resolver.isBoneVisible(SIGHTS, RenderState.onGun(Set.of("arg_pack:dmr_default_scope_tooltip.json"),
                Set.of("arg_scope_default"), 5)), "required group, absent suppressor and ammunition all hold");
        assertTrue(resolver.isBoneVisible(SIGHTS, RenderState.onGun(Set.of("arg_pack:dmr_default_scope_tooltip.json"),
                Set.of("arg_scope_default", "arg_suppressors_default"), 5)), "the forbidden group is fitted");
        assertTrue(resolver.isBoneVisible(SIGHTS, RenderState.onGun(Set.of("arg_pack:dmr_default_scope_tooltip.json"),
                Set.of("arg_scope_default"), 0)), "the magazine is empty");
        assertTrue(resolver.isBoneVisible(SIGHTS, RenderState.onGun(Set.of(), Set.of(), 5)),
                "the required group is missing");
    }

    @Test
    void aStandaloneItemReadsAsNoAttachments() {
        ModelPartVisibilityResolver resolver = compile(rule(SIGHTS, false, conditions(null, Set.of(),
                Set.of(), Set.of("arg_pack:dmr_default_scope_tooltip.json"), Set.of(), null)));

        assertTrue(resolver.isBoneVisible(SIGHTS, RenderState.standalone()),
                "nothing is fitted to a standalone item, so 'supports_attachment' cannot hold");
    }

    @Test
    void theAttachmentAnswerIsCachedPerAttachmentSetAndChangesWithIt() {
        ModelPartVisibilityResolver resolver = compile(rule(SIGHTS, false, conditions(null,
                Set.of("arg_scope_default"), Set.of(), Set.of(), Set.of(), null)));
        RenderState withOptic = RenderState.onGun(Set.of("arg_pack:dmr_default_scope_tooltip.json"),
                Set.of("arg_scope_default"), 30);
        RenderState withoutOptic = RenderState.onGun(Set.of(), Set.of(), 30);

        assertFalse(resolver.isBoneVisible(SIGHTS, withOptic));
        assertTrue(resolver.isBoneVisible(SIGHTS, withoutOptic));
        assertFalse(resolver.isBoneVisible(SIGHTS, withOptic));
        assertEquals(2, resolver.cachedAttachmentSetCount(),
                "one layer per fitted configuration, not one per call");

        // Fitting or removing an attachment is a different set, so the very next draw sees it.
        RenderState otherOptic = RenderState.onGun(Set.of("arg_pack:reflex_sight"), Set.of("arg_sights_default"), 30);
        assertTrue(resolver.isBoneVisible(SIGHTS, otherOptic),
                "a different sight that does not declare the group shows the iron sights");
        assertEquals(3, resolver.cachedAttachmentSetCount());
    }

    @Test
    void anAttachmentDrawnOnTheGunSeesTheGunsConfiguration() {
        ModelPartVisibilityResolver resolver = compile(rule(SIGHTS, false, conditions(null,
                Set.of("arg_scope_default"), Set.of(), Set.of(), Set.of(), null)));
        RenderState gun = RenderState.onGun(Set.of("arg_pack:dmr_default_scope_tooltip.json"),
                Set.of("arg_scope_default"), 30);
        RenderState fitted = RenderState.asAttachedToWeapon(gun);

        assertTrue(fitted.isAttachedToWeapon());
        assertFalse(resolver.isBoneVisible(SIGHTS, fitted),
                "an attachment reads the parent gun's fitted attachments, not its own");
    }

    @Test
    void aReferenceNoLoadedAttachmentDeclaresSimplyNeverMatches() {
        // The parser accepts any id and any group: a pack may name something another pack provides. Such a condition is
        // allowed and must never match rather than throw or match everything.
        ModelPartVisibilityResolver resolver = compile(
                rule(SIGHTS, false, conditions(null, Set.of("no_such_group"), Set.of(),
                        Set.of("arg_pack:no_such_attachment"), Set.of(), null)));

        assertTrue(resolver.isBoneVisible(SIGHTS, RenderState.onGun(Set.of("arg_pack:dmr_default_scope_tooltip.json"),
                Set.of("arg_scope_default"), 30)), "an unknown group is not fitted, so the rule does not apply");
        assertTrue(resolver.isBoneVisible(SIGHTS, RenderState.STANDALONE));
    }

    private static ModelPartVisibilityResolver compile(ModelPartRule... rules) {
        return ModelPartVisibilityResolver.compile(feature(rules), model(), name -> {
        });
    }

    private static ModelPartVisibilityFeature feature(ModelPartRule... rules) {
        return new ModelPartVisibilityFeature(List.of(rules), new JsonObject());
    }

    private static ModelPartRule rule(String part, boolean visible, PartCondition when) {
        return new ModelPartRule(part, visible, when);
    }

    private static ModelPartRule rule(String part, boolean visible, Map<String, Boolean> when) {
        Boolean attached = when.containsKey(ATTACHED) ? when.get(ATTACHED) : null;
        return new ModelPartRule(part, visible, conditions(attached, Set.of(), Set.of(), Set.of(), Set.of(), null));
    }

    /**
     * Builds one compiled condition from the same ingredients the unified JSON schema uses: the attached-to-weapon
     * flag, positive and negative attachment/group sets and an optional ammunition comparison.
     */
    private static PartCondition conditions(Boolean attachedToWeapon, Set<String> supportedGroups,
                                            Set<String> unsupportedGroups, Set<String> supportedAttachments,
                                            Set<String> unsupportedAttachments,
                                            IdleAnimationSelector.AmmoCondition ammoCount) {
        List<PartCondition> children = new ArrayList<>();
        if (attachedToWeapon != null) {
            children.add(PartConditions.attachedToWeapon(attachedToWeapon));
        }
        if (supportedGroups != null && !supportedGroups.isEmpty()) {
            children.add(PartConditions.attachment(PartConditions.AttachmentTarget.GROUP, supportedGroups, false));
        }
        if (unsupportedGroups != null && !unsupportedGroups.isEmpty()) {
            children.add(PartConditions.attachment(PartConditions.AttachmentTarget.GROUP, unsupportedGroups, true));
        }
        if (supportedAttachments != null && !supportedAttachments.isEmpty()) {
            children.add(PartConditions.attachment(PartConditions.AttachmentTarget.ID, supportedAttachments, false));
        }
        if (unsupportedAttachments != null && !unsupportedAttachments.isEmpty()) {
            children.add(PartConditions.attachment(PartConditions.AttachmentTarget.ID, unsupportedAttachments, true));
        }
        if (ammoCount != null) {
            children.add(PartConditions.ammoCount(ammoCount));
        }
        return PartConditions.allOf(children);
    }

    /**
     * @return a model shaped like an optic plus a gun's iron sights: a body with an overlay plate, a reticle with a
     *         child, and a {@code sights} group whose child is a front sight
     */
    private static WeaponModel model() {
        ModelBone glass = new ModelBone(GLASS, RETICLE, Vec3.ZERO, Vec3.ZERO, List.of(), List.of());
        ModelBone reticle = new ModelBone(RETICLE, BODY, Vec3.ZERO, Vec3.ZERO, List.of(), List.of(glass));
        ModelBone overlay = new ModelBone(OVERLAY, BODY, Vec3.ZERO, Vec3.ZERO, List.of(), List.of());
        ModelBone aperture = new ModelBone(APERTURE, BODY, Vec3.ZERO, Vec3.ZERO, List.of(), List.of());
        ModelBone ring = new ModelBone(RING, BODY, Vec3.ZERO, Vec3.ZERO, List.of(), List.of());
        ModelBone frontSight = new ModelBone(FRONT_SIGHT, SIGHTS, Vec3.ZERO, Vec3.ZERO, List.of(), List.of());
        ModelBone sights = new ModelBone(SIGHTS, BODY, Vec3.ZERO, Vec3.ZERO, List.of(), List.of(frontSight));
        ModelBone body = new ModelBone(BODY, null, Vec3.ZERO, Vec3.ZERO, List.of(),
                List.of(reticle, overlay, aperture, ring, sights));
        return new WeaponModel(new ResourceId("arg_pack", "models/test_scope"), "geometry.test_scope", "1.12.0",
                64, 64, List.of(body, reticle, glass, overlay, aperture, ring, sights, frontSight), List.of(body),
                0, 0);
    }
}
