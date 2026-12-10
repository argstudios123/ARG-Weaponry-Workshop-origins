package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.aiming.AttachmentAimZoom;
import com.arg_studios.arg_weaponry.attachment.client.aiming.ScopeZoomStore;
import com.arg_studios.arg_weaponry.attachment.definition.feature.AimingFeature;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentDefinitionLoader;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentLoadResult;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.aiming.AimZoom;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

/**
 * The bridge between the selected level and the existing aiming zoom.
 *
 * <p>It runs over the mod's own content pack, so the levels under test are the ones a player really gets from
 * {@code dmr_scope} - {@code [1, 4, 8]} - and not a fixture that could drift away from the shipped JSON.</p>
 */
class AttachmentZoomCyclingTest {

    @Test
    void theShippedScopeOffersItsConfiguredLevelsInOrder(@TempDir Path root) throws Exception {
        AttachmentRegistry registry = registry(ShippedPackFixture.copyInto(root));
        AimingFeature feature = AttachmentAimZoom.aimingFor(scopeTree(), registry);

        assertNotNull(feature, "the shipped dmr_scope declares an Aiming feature");
        assertEquals(List.of(1.0D, 4.0D, 8.0D), feature.zoomingLevels(), "the shipped zooming_levels");
        assertEquals(3, feature.levelCount());
        assertTrue(feature.hasMultipleLevels());
    }

    @Test
    void eachLevelIsAppliedExactlyOnce(@TempDir Path root) throws Exception {
        AttachmentRegistry registry = registry(ShippedPackFixture.copyInto(root));
        AttachmentTree tree = scopeTree();

        assertEquals(1.0D, AttachmentAimZoom.zoomFor(tree, registry, 0), 1.0E-9D, "1x by default");
        assertEquals(4.0D, AttachmentAimZoom.zoomFor(tree, registry, 1), 1.0E-9D);
        assertEquals(8.0D, AttachmentAimZoom.zoomFor(tree, registry, 2), 1.0E-9D);

        // No double magnification: the factor handed to the aiming system is the configured one, so the field of view is
        // converted from it exactly once by AimZoom.fovMultiplier.
        assertEquals(AimZoom.fovMultiplier(8.0D), AimZoom.fovMultiplier(AttachmentAimZoom.zoomFor(tree, registry, 2)),
                1.0E-9D);
    }

    @Test
    void theDefaultLevelIsTheFirstOneAndTheSingleArgumentAccessorAgrees(@TempDir Path root) throws Exception {
        AttachmentRegistry registry = registry(ShippedPackFixture.copyInto(root));
        AttachmentTree tree = scopeTree();

        assertEquals(AttachmentAimZoom.zoomFor(tree, registry, 0), AttachmentAimZoom.zoomFor(tree, registry),
                "the single argument accessor is the first level");
        assertEquals(1.0D, AttachmentAimZoom.zoomFor(tree, registry), 1.0E-9D);
    }

    @Test
    void anIndexBeyondTheOpticFallsBackToTheDefaultInsteadOfAnUndefinedLevel(@TempDir Path root) throws Exception {
        AttachmentRegistry registry = registry(ShippedPackFixture.copyInto(root));
        AttachmentTree tree = scopeTree();

        assertEquals(1.0D, AttachmentAimZoom.zoomFor(tree, registry, 99), 1.0E-9D,
                "AimingFeature#zoomAt answers the first level for anything out of range");
        assertEquals(1.0D, AttachmentAimZoom.zoomFor(tree, registry, -3), 1.0E-9D);
    }

    @Test
    void aWeaponWithNoOpticKeepsItsOwnAimingUntouched(@TempDir Path root) throws Exception {
        AttachmentRegistry registry = registry(ShippedPackFixture.copyInto(root));

        assertNull(AttachmentAimZoom.aimingFor(AttachmentTree.EMPTY, registry), "nothing installed, nothing to resolve");
        assertEquals(0.0D, AttachmentAimZoom.zoomFor(AttachmentTree.EMPTY, registry, 2), 1.0E-9D,
                "0 tells the aiming system to keep the weapon's own aiming_zoom");
        assertEquals(0, AttachmentAimZoom.levelCount(AttachmentTree.EMPTY, registry));
        assertEquals(0.0D, AttachmentAimZoom.zoomFor(null, registry, 0), 1.0E-9D);
        assertEquals(0.0D, AttachmentAimZoom.zoomFor(scopeTree(), null, 0), 1.0E-9D, "no content, no override");
    }

    @Test
    void anInstalledAttachmentWithoutAnAimingFeatureIsIgnored(@TempDir Path root) throws Exception {
        AttachmentRegistry registry = registry(ShippedPackFixture.copyInto(root));
        // A purely cosmetic part on the DMR's rail: it must not be mistaken for the optic.
        AttachmentTree tree = AttachmentTree.EMPTY.with(
                AttachmentInstall.of(new ResourceId("arg_pack", "dummy_rail"), "scope"));

        assertNull(AttachmentAimZoom.aimingFor(tree, registry));
        assertEquals(0.0D, AttachmentAimZoom.zoomFor(tree, registry, 1), 1.0E-9D);
    }

    @Test
    void aWeakerOpticClampsTheSelectionBeforeItReachesTheAim(@TempDir Path root) throws Exception {
        AttachmentRegistry registry = registry(ShippedPackFixture.copyInto(root));
        AimingFeature feature = AttachmentAimZoom.aimingFor(scopeTree(), registry);
        ScopeZoomStore store = new ScopeZoomStore();
        ScopeZoomStore.StackKey key = new ScopeZoomStore.StackKey(0, "arg_weaponry:m100_dmr");
        assertNotNull(feature);

        // The player cycles to the strongest level of the three-level optic.
        store.cycle(key, feature.levelCount());
        store.cycle(key, feature.levelCount());
        assertEquals(8.0D, feature.zoomAt(store.index(key, feature.levelCount())), 1.0E-9D);

        // The optic is replaced by one offering only two levels: the clamped index can never ask for 8x.
        int clamped = store.index(key, 2);
        assertEquals(1, clamped);
        assertFalse(feature.zoomAt(clamped) > 4.0D, "the 8x level is unreachable once the optic lost it");
    }

    /**
     * @param pack the shipped pack
     * @return the registry built from it
     */
    private static AttachmentRegistry registry(ContentPack pack) {
        ValidationReport report = new ValidationReport();
        AttachmentLoadResult loaded = AttachmentDefinitionLoader.load(List.of(pack), report);
        return AttachmentRegistry.of(loaded.definitions(), report);
    }

    /**
     * @return the DMR with the shipped scope fitted on its scope connector
     */
    private static AttachmentTree scopeTree() {
        return AttachmentTree.EMPTY.with(AttachmentInstall.of(new ResourceId("arg_pack", "dmr_default_scope_tooltip.json"), "scope"));
    }
}
