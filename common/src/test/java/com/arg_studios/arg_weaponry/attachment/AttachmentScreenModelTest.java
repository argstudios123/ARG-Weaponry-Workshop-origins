package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentScreenModel;
import com.arg_studios.arg_weaponry.attachment.client.gui.component.AttachmentListEntry;
import com.arg_studios.arg_weaponry.attachment.client.gui.component.AttachmentSlotEntry;
import com.arg_studios.arg_weaponry.attachment.client.gui.layout.AttachmentPanelLayout;
import com.arg_studios.arg_weaponry.attachment.client.gui.layout.Rect;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentCompatibilityPolicy;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentHost;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentLimits;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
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
