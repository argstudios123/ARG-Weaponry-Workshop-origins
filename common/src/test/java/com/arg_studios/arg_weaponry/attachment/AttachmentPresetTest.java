package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentCompatibilityPolicy;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentVerdict;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentLimits;
import com.arg_studios.arg_weaponry.attachment.preset.AttachmentPreset;
import com.arg_studios.arg_weaponry.attachment.preset.AttachmentPresetValidator;
import com.arg_studios.arg_weaponry.attachment.preset.AttachmentPresets;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentDefinitionLoader;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentLoadResult;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * The preset model and the all-or-nothing replay that applies it.
 *
 * <p>The replay runs against the mod's own pack, so a preset is judged by exactly the authority the screen and the server
 * use - not by a stand-in rule set.</p>
 */
class AttachmentPresetTest {

    private static final List<String> WEAPON_SLOTS = List.of("stock", "scope", "accessory", "muzzle");

    @Test
    void namesAreTrimmedClippedAndRejectedWhenUnusable() {
        assertEquals("CQB", AttachmentPreset.normaliseName("  CQB  "));
        assertEquals("", AttachmentPreset.normaliseName(null));
        assertFalse(AttachmentPreset.isUsableName("   "));
        assertFalse(AttachmentPreset.isUsableName(null));
        assertTrue(AttachmentPreset.isUsableName("Long range"));

        String longName = "x".repeat(AttachmentPreset.MAX_NAME_LENGTH + 20);
        assertEquals(AttachmentPreset.MAX_NAME_LENGTH, AttachmentPreset.normaliseName(longName).length(),
                "a name is clipped to the documented length");
        assertEquals("a b", AttachmentPreset.normaliseName("a\tb"), "control characters become spaces");
    }

    @Test
    void installationsAreOrderedParentsFirst() {
        List<AttachmentInstall> unordered = List.of(
                AttachmentInstall.of(new ResourceId("arg_pack", "nested"), "scope/accessory"),
                AttachmentInstall.of(new ResourceId("arg_pack", "parent"), "scope"));

        List<AttachmentInstall> ordered = AttachmentPreset.order(unordered);

        assertEquals("scope", ordered.get(0).path(), "the host is restored before what hangs on it");
        assertEquals("scope/accessory", ordered.get(1).path());
        assertTrue(AttachmentPreset.order(null).isEmpty());
    }

    @Test
    void aCollectionKeepsNamesUniqueAndKeepsItsLimit() {
        AttachmentPresets presets = AttachmentPresets.EMPTY;
        assertTrue(presets.isEmpty());
        assertTrue(presets.hasRoom());

        presets = presets.with(new AttachmentPreset("CQB", List.of()));
        presets = presets.with(new AttachmentPreset("cqb", List.of()));
        assertEquals(1, presets.size(), "names are unique case-insensitively");
        assertEquals("cqb", presets.find("CQB").name(), "the newer spelling replaces the older one");

        for (int index = 0; index < AttachmentPresets.MAX_PRESETS + 3; index++) {
            presets = presets.with(new AttachmentPreset("P" + index, List.of()));
        }
        assertEquals(AttachmentPresets.MAX_PRESETS, presets.size(), "the collection stops at its documented limit");
        assertFalse(presets.hasRoom());
        AttachmentPresets smaller = presets.without("P0");
        assertEquals(AttachmentPresets.MAX_PRESETS - 1, smaller.size());
        assertSame(smaller, smaller.without("nothing-like-this"), "removing an unknown name changes nothing");
    }

    @Test
    void theMatchingPresetIsTheOneThatRestoresTheCurrentConfiguration() {
        List<AttachmentInstall> installs = List.of(AttachmentInstall.of(new ResourceId("arg_pack", "dmr_default_scope_tooltip.json"), "scope"));
        AttachmentPresets presets = AttachmentPresets.EMPTY
                .with(new AttachmentPreset("CQB", List.of()))
                .with(new AttachmentPreset("Long", installs));

        assertNotNull(presets.matching(installs));
        assertEquals("Long", presets.matching(installs).name());
        assertEquals("CQB", presets.matching(List.of()).name(), "an empty configuration matches the empty preset");
        assertEquals(List.of("CQB", "Long"), presets.names());
    }

    @Test
    void aStoredPresetIsReplayedThroughTheAuthorityAllOrNothing(@TempDir Path root) throws Exception {
        AttachmentRegistry registry = registry(ShippedPackFixture.copyInto(root));
        // The shipped DMR has an am_scope connector and the shipped scope exposes ac_scope.
        AttachmentPreset preset = new AttachmentPreset("Long range",
                List.of(AttachmentInstall.of(new ResourceId("arg_pack", "dmr_default_scope_tooltip.json"), "scope")));

        AttachmentPresetValidator.Application application = AttachmentPresetValidator.apply(registry, preset,
                AttachmentCompatibilityPolicy.permissive(), WEAPON_SLOTS, AttachmentLimits.defaults());

        assertTrue(application.accepted(), "a preset that still fits the content is applied");
        assertEquals(1, application.tree().size());
        assertEquals("scope", application.tree().installs().get(0).path());
        assertNull(application.failedAt());
    }

    @Test
    void aPresetThatNamesAnAttachmentThePackNoLongerHasIsRefusedWhole(@TempDir Path root) throws Exception {
        AttachmentRegistry registry = registry(ShippedPackFixture.copyInto(root));
        AttachmentPreset stale = new AttachmentPreset("Old pack", List.of(
                AttachmentInstall.of(new ResourceId("arg_pack", "dmr_default_scope_tooltip.json"), "scope"),
                AttachmentInstall.of(new ResourceId("arg_pack", "removed_attachment"), "muzzle")));

        AttachmentPresetValidator.Application application = AttachmentPresetValidator.apply(registry, stale,
                AttachmentCompatibilityPolicy.permissive(), WEAPON_SLOTS, AttachmentLimits.defaults());

        assertFalse(application.accepted(), "one missing entry refuses the whole preset");
        assertEquals(AttachmentVerdict.UNKNOWN_ATTACHMENT, application.verdict());
        assertEquals("muzzle", application.failedAt(), "the refusal names the entry that broke it");
        assertEquals("arg_pack:removed_attachment", application.failedAttachment());
        assertTrue(application.tree().isEmpty(), "nothing is half-applied");
    }

    @Test
    void aPresetThatMountsAnAttachmentOnACrossedConnectorIsRefused(@TempDir Path root) throws Exception {
        AttachmentRegistry registry = registry(ShippedPackFixture.copyInto(root));
        // The scope model exposes ac_scope only, so the stock connector cannot take it.
        AttachmentPreset wrongSlot = new AttachmentPreset("Wrong", List.of(
                AttachmentInstall.of(new ResourceId("arg_pack", "dmr_default_scope_tooltip.json"), "stock")));

        AttachmentPresetValidator.Application application = AttachmentPresetValidator.apply(registry, wrongSlot,
                AttachmentCompatibilityPolicy.permissive(), WEAPON_SLOTS, AttachmentLimits.defaults());

        assertFalse(application.accepted());
        assertEquals(AttachmentVerdict.ATTACHMENT_CONNECTOR_MISSING, application.verdict());
        assertEquals("stock", application.failedAt());
    }

    @Test
    void anEmptyPresetIsAppliedAsAnEmptyConfiguration(@TempDir Path root) throws Exception {
        AttachmentRegistry registry = registry(ShippedPackFixture.copyInto(root));

        AttachmentPresetValidator.Application application = AttachmentPresetValidator.apply(registry,
                new AttachmentPreset("Bare", List.of()), AttachmentCompatibilityPolicy.permissive(), WEAPON_SLOTS,
                AttachmentLimits.defaults());

        assertTrue(application.accepted());
        assertTrue(application.tree().isEmpty());
    }

    @Test
    void aNullPresetOrRegistryIsRefusedInsteadOfThrowing(@TempDir Path root) throws Exception {
        AttachmentRegistry registry = registry(ShippedPackFixture.copyInto(root));

        assertEquals(AttachmentVerdict.PRESET_UNKNOWN, AttachmentPresetValidator.apply(registry, null,
                AttachmentCompatibilityPolicy.permissive(), WEAPON_SLOTS, AttachmentLimits.defaults()).verdict());
        assertEquals(AttachmentVerdict.UNKNOWN_ATTACHMENT, AttachmentPresetValidator.apply(null,
                        new AttachmentPreset("x", List.of()), AttachmentCompatibilityPolicy.permissive(), WEAPON_SLOTS,
                        AttachmentLimits.defaults()).verdict());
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
}
