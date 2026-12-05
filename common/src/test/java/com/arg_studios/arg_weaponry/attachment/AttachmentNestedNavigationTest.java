package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentScreenModel;
import com.arg_studios.arg_weaponry.attachment.client.gui.component.AttachmentSlotEntry;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentHost;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentLimits;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.networking.AttachmentHosts;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentDefinitionLoader;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentLoadResult;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

/**
 * The nested navigation the screen offers: the breadcrumb line, the parent path, and the depth-ordered slot rows of a real
 * nested configuration.
 *
 * <p>Pure screen-model behaviour, so the navigation rules are asserted without a client window.</p>
 */
class AttachmentNestedNavigationTest {

    @Test
    void theBreadcrumbNamesEachStepOfThePath() {
        assertEquals("", AttachmentSlotEntry.breadcrumbOf(null));
        assertEquals("", AttachmentSlotEntry.breadcrumbOf(""));
        assertEquals("Scope", AttachmentSlotEntry.breadcrumbOf("scope"));
        assertEquals("Scope > Accessory", AttachmentSlotEntry.breadcrumbOf("scope/accessory"));
        assertEquals("Scope > Accessory > Rail", AttachmentSlotEntry.breadcrumbOf("scope/accessory/rail"),
                "every level is shown, not just the leaf");
    }

    @Test
    void theParentOfAWeaponLevelSlotIsTheWeaponItself() {
        assertEquals("", AttachmentScreenModel.hostPathOf("scope"), "a weapon-level connector has no host path");
        assertEquals("", AttachmentScreenModel.hostPathOf(""));
        assertEquals("scope", AttachmentScreenModel.hostPathOf("scope/accessory"));
        assertEquals("scope/accessory", AttachmentScreenModel.hostPathOf("scope/accessory/rail"));
    }

    @Test
    void aNestedConfigurationListsItsRowsByDepthWithTheParentFirst(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        ValidationReport report = new ValidationReport();
        AttachmentLoadResult loaded = AttachmentDefinitionLoader.load(List.of(pack), report);
        AttachmentRegistry registry = AttachmentRegistry.of(loaded.definitions(), report);
        ResourceId scope = new ResourceId("arg_pack", "dmr_scope");
        AttachmentTree tree = AttachmentTree.EMPTY
                .with(AttachmentInstall.of(scope, "scope"))
                .with(AttachmentInstall.of(scope, "scope/scope"));

        AttachmentHosts.clear();
        AttachmentHost weaponHost = new AttachmentHost(
                com.arg_studios.arg_weaponry.attachment.weapon.WeaponAttachmentCompatibility.permissive().policy(),
                List.of("stock", "scope", "grip", "muzzle"));
        AttachmentHost nestedHost = new AttachmentHost(
                com.arg_studios.arg_weaponry.attachment.weapon.WeaponAttachmentCompatibility.permissive().policy(),
                List.of("scope"));

        AttachmentScreenModel model = AttachmentScreenModel.build(registry, tree,
                hostPath -> "scope".equals(hostPath) ? nestedHost : (hostPath.isEmpty() ? weaponHost
                        : AttachmentHost.none()),
                AttachmentLimits.defaults());

        List<String> paths = model.slots().stream().map(AttachmentSlotEntry::path).toList();
        assertTrue(paths.contains("scope"), "the weapon's own connector is listed");
        assertTrue(paths.contains("scope/scope"), "the connector of the installed scope is listed too");
        assertTrue(paths.indexOf("scope") < paths.indexOf("scope/scope"), "the host is listed before its children");

        AttachmentSlotEntry nested = model.slot("scope/scope").orElseThrow();
        assertEquals(1, nested.depth(), "the nested row knows how deep it is");
        assertEquals("Scope", nested.label(), "the leaf label is the connector name");
    }
}
