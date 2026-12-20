package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentCompatibilityPolicy;
import com.arg_studios.arg_weaponry.attachment.compatibility.VirtualSlots;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * How a host decides its virtual slots: one per category that owns a connector-less attachment the host accepts.
 *
 * <p>The decision is content-driven on purpose. Nothing here knows about a gun id or about the {@code magazine_override}
 * feature: a pack that drops {@code needs_connectors} on an attachment gets a slot for its category, a pack that does not
 * gets nothing, and a model that already declares a real connector of that name keeps it unchanged.</p>
 */
class VirtualSlotResolutionTest {

    /** A gun that names the rifle magazine, grip and scope groups, the way the DMR does. */
    private static final AttachmentCompatibilityPolicy RIFLE_AND_SCOPES = AttachmentCompatibilityPolicy.of(List.of(),
            List.of("rifle_mags", "arg_scope_group", "arg_grips_default"));

    private static final List<String> CONNECTOR_SLOTS = List.of("scope", "muzzle", "grip");

    @Test
    void aConnectorlessAttachmentGivesItsCategoryASlot() {
        AttachmentRegistry registry = registry(magazine(false));

        assertEquals(List.of("magazines"), VirtualSlots.forHost(registry, RIFLE_AND_SCOPES, CONNECTOR_SLOTS),
                "the mount is added next to the connectors, never instead of them");
    }

    @Test
    void anAttachmentThatNeedsConnectorsGivesNoSlot() {
        AttachmentRegistry registry = registry(magazine(true));

        assertTrue(VirtualSlots.forHost(registry, RIFLE_AND_SCOPES, CONNECTOR_SLOTS).isEmpty(),
                "the gun's own magazine_override feature is never consulted: only the attachment's flag adds a slot");
    }

    @Test
    void aGunThatDoesNotSupportTheAttachmentGetsNoSlot() {
        AttachmentCompatibilityPolicy scopesOnly =
                AttachmentCompatibilityPolicy.of(List.of(), List.of("arg_scope_group"));
        AttachmentRegistry registry = registry(magazine(false));

        assertTrue(VirtualSlots.forHost(registry, scopesOnly, CONNECTOR_SLOTS).isEmpty(),
                "support comes from the gun's groups and ids, exactly as it does for a connector slot");
    }

    @Test
    void oneSlotPerCategoryHoweverManyConnectorlessAttachmentsItHas() {
        AttachmentRegistry registry = registry(magazine(false), drumMagazine(false), grip(false));

        assertEquals(List.of("magazines", "grips"), VirtualSlots.forHost(registry, RIFLE_AND_SCOPES, CONNECTOR_SLOTS),
                "two magazines still need one mount, and a second category gets its own");
    }

    @Test
    void aRealConnectorOfTheSameNameIsNotDuplicated() {
        AttachmentRegistry registry = registry(magazine(false));

        assertTrue(VirtualSlots.forHost(registry, RIFLE_AND_SCOPES, List.of("scope", "magazines")).isEmpty(),
                "the real connector keeps its stricter rule, and the menu must not show the slot twice");
        assertTrue(VirtualSlots.forHost(registry, RIFLE_AND_SCOPES, List.of("MAGAZINES")).isEmpty(),
                "slot names are compared case-insensitively, like every other slot name");
    }

    @Test
    void aGunThatNamesTheAttachmentByIdGetsTheSlot() {
        AttachmentCompatibilityPolicy namesTheMagazine =
                AttachmentCompatibilityPolicy.of(List.of("arg_pack:extended_mag_1"), List.of());

        assertEquals(List.of("magazines"),
                VirtualSlots.forHost(registry(magazine(false)), namesTheMagazine, CONNECTOR_SLOTS));
    }

    @Test
    void aGunThatNamesNoPolicyGainsNoSlot() {
        // A weapon with no supported_attachments and no supported_attachment_tag_groups accepts everything in the
        // authority's eyes; it must still not grow a slot, because it never declared one (SPAS-12 and AK-74M keep the
        // menus they had).
        assertTrue(VirtualSlots.forHost(registry(magazine(false), grip(false)),
                AttachmentCompatibilityPolicy.permissive(), CONNECTOR_SLOTS).isEmpty());
    }

    @Test
    void noConnectorlessAttachmentMeansNoVirtualSlotAtAll() {
        AttachmentRegistry registry = registry(scope(true), grip(true));

        assertTrue(VirtualSlots.forHost(registry, RIFLE_AND_SCOPES, CONNECTOR_SLOTS).isEmpty(),
                "supporting a group is not enough: one of its attachments has to drop the flag");
        assertTrue(VirtualSlots.forHost(null, RIFLE_AND_SCOPES, CONNECTOR_SLOTS).isEmpty(), "no registry, no slots");
    }

    @Test
    void offersMatchesTheSlotNameCaseInsensitively() {
        assertTrue(VirtualSlots.offers(List.of("magazines"), "magazines"));
        assertTrue(VirtualSlots.offers(List.of("magazines"), " Magazines "));
        assertFalse(VirtualSlots.offers(List.of("magazines"), "scope"));
        assertFalse(VirtualSlots.offers(List.of(), "magazines"));
        assertFalse(VirtualSlots.offers(null, "magazines"));
        assertFalse(VirtualSlots.offers(List.of("magazines"), null));
    }

    /**
     * @param needsConnectors whether the definition keeps needing a connector
     * @return the shipped extended magazine, with that flag
     */
    private static AttachmentDefinition magazine(boolean needsConnectors) {
        return AttachmentRegistryTest.definition("extended_mag_1", "magazines", List.of("rifle_mags"), needsConnectors);
    }

    private static AttachmentDefinition drumMagazine(boolean needsConnectors) {
        return AttachmentRegistryTest.definition("drum_mag", "magazines", List.of("rifle_mags"), needsConnectors);
    }

    private static AttachmentDefinition grip(boolean needsConnectors) {
        return AttachmentRegistryTest.definition("skeleton_grip", "grips", List.of("arg_grips_default"),
                needsConnectors);
    }

    private static AttachmentDefinition scope(boolean needsConnectors) {
        return AttachmentRegistryTest.definition("dmr_scope", "scope", List.of("arg_scope_group"), needsConnectors);
    }

    /**
     * @param definitions the definitions of the pack
     * @return the registry built from them
     */
    private static AttachmentRegistry registry(AttachmentDefinition... definitions) {
        return AttachmentRegistryTest.registry(definitions);
    }
}
