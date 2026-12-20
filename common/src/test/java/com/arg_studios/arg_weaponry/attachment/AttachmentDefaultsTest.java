package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentLimits;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentDefinitionLoader;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentLoadResult;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.attachment.weapon.AttachmentDefaults;
import com.arg_studios.arg_weaponry.attachment.weapon.WeaponAttachmentCompatibility;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

/**
 * The parts of {@code default_attachments} that can be decided without an {@code ItemStack}: which ids a weapon's document
 * expands to, and which connector each default belongs on.
 *
 * <p>The stack-level half - the once-only marker and the "keep what the player already has" rule - needs a live item, so it
 * is covered by construction and code review rather than here; the report says so instead of pretending otherwise.</p>
 */
class AttachmentDefaultsTest {

    @Test
    void explicitIdsAndGroupsExpandWithoutDuplicates(@TempDir Path root) throws Exception {
        AttachmentRegistry registry = registry(ShippedPackFixture.copyInto(root));
        JsonObject document = JsoncReader.parse("""
                { "default_attachments": [ "arg_pack:dmr_default_scope_tooltip.json" ],
                  "default_attachment_tag_groups": [ "arg_scope_default" ] }
                """).getAsJsonObject();

        List<String> ids = AttachmentDefaults.expand(WeaponAttachmentCompatibility.of(document), registry);

        assertEquals(List.of("arg_pack:dmr_default_scope_tooltip.json"), ids,
                "the scope is named explicitly and is also the only member of its group, so it appears once");
    }

    @Test
    void anEmptyDocumentExpandsToNothing(@TempDir Path root) throws Exception {
        AttachmentRegistry registry = registry(ShippedPackFixture.copyInto(root));

        assertTrue(AttachmentDefaults.expand(WeaponAttachmentCompatibility.of(new JsonObject()), registry).isEmpty());
        assertTrue(AttachmentDefaults.expand(WeaponAttachmentCompatibility.permissive(), registry).isEmpty());
    }

    @Test
    void aDefaultLandsOnTheConnectorItsModelExposes(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        AttachmentRegistry registry = registry(pack);

        var scope = registry.find("arg_pack:dmr_default_scope_tooltip.json").orElseThrow();
        assertEquals("scope", AttachmentDefaults.firstConnectorSlot(registry, scope),
                "ac_scope means the default belongs on the weapon's scope connector");
    }

    @Test
    void anAttachmentWithoutConnectorsHasNoDefaultSlot(@TempDir Path root) throws Exception {
        AttachmentRegistry registry = registry(ShippedPackFixture.copyInto(root));

        assertNull(AttachmentDefaults.firstConnectorSlot(registry, AttachmentRegistryTest.definition("bare", "misc",
                List.of())), "a part with no ac_ model cannot be seeded anywhere");
        assertFalse(AttachmentLimits.defaults().maxTotal() <= 0, "the limits the seeding respects are configured");
    }

    @Test
    void aConnectorlessDefaultBelongsToItsCategoryVirtualSlot() {
        assertEquals("magazines", AttachmentDefaults.slotFor(AttachmentRegistryTest.registry(),
                        AttachmentRegistryTest.definition("extended_mag_1", "magazines", List.of("rifle_mags"), false),
                        List.of("magazines")),
                "a connector-less default has no connector to name a slot with: its category's mount is its place");
    }

    @Test
    void aConnectorlessDefaultIsSkippedWhenTheWeaponOffersNoSuchSlot() {
        assertNull(AttachmentDefaults.slotFor(AttachmentRegistryTest.registry(),
                        AttachmentRegistryTest.definition("extended_mag_1", "magazines", List.of("rifle_mags"), false),
                        List.of()),
                "a weapon without that mount cannot carry it, and must not place it anywhere else");
        assertNull(AttachmentDefaults.slotFor(AttachmentRegistryTest.registry(),
                        AttachmentRegistryTest.definition("extended_mag_1", "magazines", List.of("rifle_mags"), false),
                        List.of("scope")),
                "a real connector of another category is never chosen for it");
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
