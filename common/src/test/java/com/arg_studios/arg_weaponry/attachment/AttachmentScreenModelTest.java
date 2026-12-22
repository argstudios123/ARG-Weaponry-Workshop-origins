package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentScreenModel;
import com.arg_studios.arg_weaponry.attachment.client.gui.component.AttachmentListEntry;
import com.arg_studios.arg_weaponry.attachment.client.gui.component.AttachmentSlotEntry;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentCompatibilityPolicy;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentHost;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentLimits;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * The customization interface's model: the slot list (including nested hosts) and the filtered candidate list.
 */
class AttachmentScreenModelTest {

    private static final AttachmentRegistry REGISTRY = AttachmentRegistryTest.registry(
            AttachmentRegistryTest.definition("dmr_scope", "scope", List.of("arg_scope_default")),
            AttachmentRegistryTest.definition("reflex_sight", "scope", List.of()),
            AttachmentRegistryTest.definition("suppressor", "muzzle", List.of()),
            AttachmentRegistryTest.definition("red_dot", "red_dot", List.of()),
            AttachmentRegistryTest.definition("thermal_camera", "thermal", List.of()));

    @Test
    void theSlotsComeFromTheHostAndNestedHostsAreListedUnderTheirParent() {
        AttachmentTree tree = AttachmentTree.EMPTY.with(AttachmentInstall.of(id("dmr_scope"), "scope"))
                .with(AttachmentInstall.of(id("red_dot"), "scope/red_dot"));

        AttachmentScreenModel model = AttachmentScreenModel.build(REGISTRY, tree, hosts(), UNKNOWN_ATTACHMENT_SLOTS, limits());

        assertEquals(List.of("scope", "scope/red_dot", "muzzle", "underbarrel"),
                model.slots().stream().map(AttachmentSlotEntry::path).toList());
        assertEquals(1, model.slot("scope/red_dot").orElseThrow().depth());
        assertTrue(model.slot("scope").orElseThrow().isOccupied());
        assertFalse(model.slot("muzzle").orElseThrow().isOccupied());
        assertEquals("Scope", model.slot("scope").orElseThrow().label());
    }

    @Test
    void onlyCompatibleAttachmentsAreOffered() {
        AttachmentScreenModel model = AttachmentScreenModel.build(REGISTRY, AttachmentTree.EMPTY, hosts(), UNKNOWN_ATTACHMENT_SLOTS, limits());

        assertEquals(List.of("dmr_scope", "reflex_sight"),
                model.candidatesFor("scope").stream().map(entry -> entry.definition().name()).toList());
        assertEquals(List.of("suppressor"),
                model.candidatesFor("muzzle").stream().map(entry -> entry.definition().name()).toList());
        assertTrue(model.candidatesFor("underbarrel").isEmpty(), "nothing in the registry is an underbarrel");
        assertTrue(model.candidatesFor("thermal").isEmpty(), "a slot the host does not offer offers nothing");
    }

    @Test
    void theInstalledAttachmentIsMarked() {
        AttachmentTree tree = AttachmentTree.EMPTY.with(AttachmentInstall.of(id("dmr_scope"), "scope"));

        AttachmentScreenModel model = AttachmentScreenModel.build(REGISTRY, tree, hosts(), UNKNOWN_ATTACHMENT_SLOTS, limits());
        AttachmentListEntry installed = model.candidatesFor("scope").stream()
                .filter(AttachmentListEntry::installed).findFirst().orElseThrow();

        assertEquals("dmr_scope", installed.name());
        assertEquals("scope", installed.category());
        assertEquals("", installed.zoomLabel(), "this registry entry declares no Aiming feature");
    }

    @Test
    void aHostWithoutConnectorsProducesAnEmptyModel() {
        AttachmentScreenModel model = AttachmentScreenModel.build(REGISTRY, AttachmentTree.EMPTY,
                hostPath -> new AttachmentHost(AttachmentCompatibilityPolicy.permissive(), List.of()),
                UNKNOWN_ATTACHMENT_SLOTS, limits());

        assertTrue(model.isEmpty());
        assertTrue(model.slots().isEmpty());
    }

    @Test
    void theInstalledAttachmentShowsTheEquippedLabelAndItMovesWhenTheTreeChanges() {
        ResourceId scopeId = id("dmr_scope");
        AttachmentTree installed = AttachmentTree.EMPTY.with(AttachmentInstall.of(scopeId, "scope"));
        AttachmentScreenModel model = AttachmentScreenModel.build(REGISTRY, installed, hosts(),
                UNKNOWN_ATTACHMENT_SLOTS, limits());

        AttachmentListEntry equipped = model.candidatesFor("scope").stream()
                .filter(AttachmentListEntry::showsEquippedLabel).findFirst().orElseThrow();
        assertEquals("dmr_scope", equipped.name(), "the row carrying the label is the installed attachment");
        assertEquals(1, model.candidatesFor("scope").stream()
                        .filter(AttachmentListEntry::showsEquippedLabel).count(),
                "only the attachment installed in the selected slot carries the label");

        // Removing it: the screen rebuilds its model from the stack every tick, so after a remove no row is labelled.
        AttachmentScreenModel afterRemove = AttachmentScreenModel.build(REGISTRY, installed.without("scope"), hosts(),
                UNKNOWN_ATTACHMENT_SLOTS, limits());
        assertTrue(afterRemove.candidatesFor("scope").stream()
                        .noneMatch(AttachmentListEntry::showsEquippedLabel),
                "after a remove nothing is installed, so no row shows the Equipped label");

        // Applying another attachment in the slot moves the label to that one.
        AttachmentTree swapped = installed.with(AttachmentInstall.of(id("reflex_sight"), "scope"));
        AttachmentScreenModel afterApply = AttachmentScreenModel.build(REGISTRY, swapped, hosts(),
                UNKNOWN_ATTACHMENT_SLOTS, limits());
        AttachmentListEntry moved = afterApply.candidatesFor("scope").stream()
                .filter(AttachmentListEntry::showsEquippedLabel).findFirst().orElseThrow();
        assertEquals("reflex_sight", moved.name(), "the label follows the newly installed attachment");
        assertEquals(1, afterApply.candidatesFor("scope").stream()
                        .filter(AttachmentListEntry::showsEquippedLabel).count());

        // A connector-bearing attachment (a scope that has a mount bone) shows the label exactly like a connector-less
        // magazine: the label depends only on being the installed one, never on whether the model exposes connectors.
        AttachmentDefinition mounted = AttachmentRegistryTest.definition("dmr_scope", "scope",
                List.of("arg_scope_default"));
        assertTrue(mounted.needsConnectors(), "this definition is mounted on a connector bone, unlike a magazine");
        assertTrue(AttachmentListEntry.of(mounted, true).showsEquippedLabel(),
                "the installed scope shows the Equipped label just as an installed magazine does");
        assertFalse(AttachmentListEntry.of(mounted, false).showsEquippedLabel(),
                "a scope that is not installed in the slot does not show the label");
    }

    /** These fixtures ship no geometry, so the attachment-side connector check is described as unknown. */
    private static final AttachmentScreenModel.AttachmentSlotLookup UNKNOWN_ATTACHMENT_SLOTS =
            (registry, definition) -> null;

    private static AttachmentLimits limits() {
        return AttachmentLimits.defaults();
    }

    /** The weapon offers three connectors; an installed scope offers one accessory connector. */
    private static Function<String, AttachmentHost> hosts() {
        Map<String, AttachmentHost> hosts = Map.of(
                "", new AttachmentHost(AttachmentCompatibilityPolicy.permissive(),
                        List.of("scope", "muzzle", "underbarrel")),
                "scope", new AttachmentHost(AttachmentCompatibilityPolicy.permissive(), List.of("red_dot")));
        return path -> hosts.getOrDefault(path, AttachmentHost.none());
    }

    private static ResourceId id(String path) {
        return new ResourceId("arg_pack", path);
    }
}
