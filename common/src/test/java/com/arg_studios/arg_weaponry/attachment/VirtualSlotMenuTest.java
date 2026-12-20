package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentScreenModel;
import com.arg_studios.arg_weaponry.attachment.client.gui.component.AttachmentSlotEntry;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentCompatibilityPolicy;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentHost;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentLimits;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * The virtual slot as the attachment menu shows it.
 *
 * <p>The slot list is what the screen draws and what the server validates against, so these assertions are about the
 * properties that make the mount usable: it appears once for a host that offers it, it appears in the same list and style
 * as the connectors, and the only attachment it offers is a connector-less one of its own category.</p>
 */
class VirtualSlotMenuTest {

    private static final AttachmentRegistry REGISTRY = AttachmentRegistryTest.registry(
            AttachmentRegistryTest.definition("extended_mag_1", "magazines", List.of("rifle_mags"), false),
            AttachmentRegistryTest.definition("dmr_scope", "scope", List.of("arg_scope_group")),
            AttachmentRegistryTest.definition("red_dot", "scope", List.of("arg_scope_group")));

    /** The gun supports both groups and has a scope connector, so neither list is filtered by the policy. */
    private static final AttachmentCompatibilityPolicy POLICY =
            AttachmentCompatibilityPolicy.of(List.of(), List.of("arg_scope_group", "rifle_mags"));

    /**
     * Only the scope has geometry. The magazine declares {@code needs_connectors: false}, so it has no connector and must
     * still be offered in the magazine mount while staying out of every connector slot.
     */
    private static final AttachmentScreenModel.AttachmentSlotLookup ATTACHMENT_SLOTS =
            (registry, definition) -> definition != null && definition.idString().equals("arg_pack:dmr_scope")
                    ? List.of("scope") : List.of();

    @Test
    void theVirtualSlotIsListedAfterTheConnectorSlots() {
        AttachmentScreenModel model = AttachmentScreenModel.build(REGISTRY, AttachmentTree.EMPTY,
                hosts(List.of("magazines")), ATTACHMENT_SLOTS, AttachmentLimits.defaults());

        assertEquals(List.of("scope", "magazines"),
                model.slots().stream().map(AttachmentSlotEntry::path).toList(),
                "the mount is one more row in the same list, after the connectors");
        AttachmentSlotEntry magazine = model.slot("magazines").orElseThrow();
        assertEquals("Magazines", magazine.label(), "the row is labelled from the slot name like every other row");
        assertEquals(0, magazine.depth());
        assertFalse(magazine.isOccupied());
        assertFalse(model.isEmpty());
    }

    @Test
    void aHostWithoutVirtualSlotsGetsNoMagazineMount() {
        AttachmentScreenModel model = AttachmentScreenModel.build(REGISTRY, AttachmentTree.EMPTY, hosts(List.of()),
                ATTACHMENT_SLOTS, AttachmentLimits.defaults());

        assertEquals(List.of("scope"), model.slots().stream().map(AttachmentSlotEntry::path).toList(),
                "a host that offers no virtual slot keeps exactly the connectors its model declares");
    }

    @Test
    void aRealConnectorOfTheSameNameIsNotListedTwice() {
        // The host decides: a real 'magazines' connector means no virtual copy is added. allSlots() keeps that promise
        // even for a host carrying both, which is the invariant the screen iterates.
        assertEquals(List.of("scope", "magazines"),
                new AttachmentHost(POLICY, List.of("scope", "magazines"), List.of("magazines")).allSlots());

        AttachmentHost real = new AttachmentHost(POLICY, List.of("scope", "magazines"));
        AttachmentScreenModel model = AttachmentScreenModel.build(REGISTRY, AttachmentTree.EMPTY,
                path -> path.isEmpty() ? real : AttachmentHost.none(), ATTACHMENT_SLOTS, AttachmentLimits.defaults());

        assertEquals(List.of("scope", "magazines"), model.slots().stream().map(AttachmentSlotEntry::path).toList(),
                "one row per slot name, never two");
    }

    @Test
    void onlyConnectorlessMagazinesAreOfferedInTheVirtualSlot() {
        AttachmentScreenModel model = AttachmentScreenModel.build(REGISTRY, AttachmentTree.EMPTY,
                hosts(List.of("magazines")), ATTACHMENT_SLOTS, AttachmentLimits.defaults());

        assertEquals(List.of("extended_mag_1"),
                model.candidatesFor("magazines").stream().map(entry -> entry.definition().name()).toList(),
                "the mount offers the connector-less magazine the gun supports, and nothing else");
        assertEquals(List.of("dmr_scope"),
                model.candidatesFor("scope").stream().map(entry -> entry.definition().name()).toList(),
                "the scope connector is unchanged: the connector-less magazine is not offered there");
    }

    @Test
    void aHostWithNoConnectorBoneButAVirtualSlotStillListsIt() {
        AttachmentScreenModel model = AttachmentScreenModel.build(REGISTRY, AttachmentTree.EMPTY,
                path -> path.isEmpty() ? new AttachmentHost(POLICY, List.of(), List.of("magazines"))
                        : AttachmentHost.none(),
                ATTACHMENT_SLOTS, AttachmentLimits.defaults());

        assertFalse(model.isEmpty(), "the mount needs no connector bone, so the panel is not empty");
        assertEquals(List.of("magazines"), model.slots().stream().map(AttachmentSlotEntry::path).toList());
    }

    /** @return a weapon host with one scope connector plus the virtual slots the content adds */
    private static Function<String, AttachmentHost> hosts(List<String> virtualSlots) {
        Map<String, AttachmentHost> hosts = Map.of("", new AttachmentHost(POLICY, List.of("scope"), virtualSlots));
        return path -> hosts.getOrDefault(path, AttachmentHost.none());
    }
}
