package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.weapon.AttachmentTreeRepair;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * The migration for trees written before the connector rule existed.
 *
 * <p>A save can still contain the duplicate the old resolver allowed - a second optic nested in the first optic's mount.
 * The server drops exactly that (and an orphaned nested install), and nothing else: a dedicated accessory connector and
 * every weapon-level installation survive untouched.</p>
 */
class AttachmentTreeRepairTest {

    @Test
    void theDuplicateWrittenByTheOldRuleIsDropped() {
        AttachmentTree tree = AttachmentTree.EMPTY
                .with(AttachmentInstall.of(id("dmr_scope"), "scope"))
                .with(AttachmentInstall.of(id("reflex_sight"), "scope/scope"));

        AttachmentTreeRepair.Repair repair = AttachmentTreeRepair.repair(tree);

        assertTrue(repair.changed());
        assertEquals(List.of("scope"), repair.tree().installs().stream().map(AttachmentInstall::path).toList(),
                "the optic nested in the first optic's own mount is gone");
        assertEquals(1, repair.removed().size());
        assertEquals("reflex_sight", repair.removed().get(0).install().attachmentId().path());
        assertTrue(repair.removed().get(0).reason().contains("mounted"),
                "the log names the reason: " + repair.removed().get(0).reason());
    }

    @Test
    void aDedicatedAccessoryConnectorIsKept() {
        AttachmentTree tree = AttachmentTree.EMPTY
                .with(AttachmentInstall.of(id("dmr_scope"), "scope"))
                .with(AttachmentInstall.of(id("red_dot"), "scope/accessory"))
                .with(AttachmentInstall.of(id("suppressor"), "muzzle"));

        AttachmentTreeRepair.Repair repair = AttachmentTreeRepair.repair(tree);

        assertFalse(repair.changed(), "a legitimate nested attachment is not a duplicate");
        assertSame(tree, repair.tree());
    }

    @Test
    void anOrphanedNestedInstallationIsDropped() {
        AttachmentTree tree = AttachmentTree.EMPTY
                .with(AttachmentInstall.of(id("red_dot"), "scope/accessory"));

        AttachmentTreeRepair.Repair repair = AttachmentTreeRepair.repair(tree);

        assertTrue(repair.changed());
        assertTrue(repair.tree().isEmpty());
        assertTrue(repair.removed().get(0).reason().contains("host"));
    }

    @Test
    void anOrdinaryConfigurationIsUntouched() {
        AttachmentTree tree = AttachmentTree.EMPTY
                .with(AttachmentInstall.of(id("reflex_sight"), "scope"))
                .with(AttachmentInstall.of(id("suppressor"), "muzzle"))
                .with(AttachmentInstall.of(id("heavy_stock"), "stock"));

        AttachmentTreeRepair.Repair repair = AttachmentTreeRepair.repair(tree);

        assertFalse(repair.changed());
        assertEquals(3, repair.tree().size());
        assertFalse(AttachmentTreeRepair.repair(AttachmentTree.EMPTY).changed());
        assertFalse(AttachmentTreeRepair.repair(null).changed(), "a missing tree is not an error");
    }

    private static ResourceId id(String path) {
        return new ResourceId("arg_pack", path);
    }
}
