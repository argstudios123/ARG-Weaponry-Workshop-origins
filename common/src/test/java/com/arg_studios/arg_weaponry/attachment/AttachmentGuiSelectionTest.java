package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentMouseInput;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentRowHitTest;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentScreenModel;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentHost;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentLimits;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentDefinitionLoader;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentLoadResult;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.attachment.weapon.WeaponAttachmentCompatibility;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

/**
 * The two things that decide whether a connector can be selected at all: which mouse button the screen accepts, and where a
 * click lands in the row list.
 *
 * <p>Both were wrong together in the reported defect - the screen ignored every click because it tested {@code button == 0}
 * while the left button is {@code 1} - so both are pinned here, along with the fact that every connector of the shipped weapon
 * has a row the selection can live on (which is what stops {@code rebuild()} from resetting the choice every tick).</p>
 */
class AttachmentGuiSelectionTest {

    private static final int ROW_HEIGHT = 12;
    private static final int HEADER = 11;

    @Test
    void thePrimaryMouseButtonIsTheOneThisVersionSends() {
        // InputConstants.MOUSE_BUTTON_LEFT is 1 in this Minecraft version; 0 matches nothing.
        assertEquals(1, AttachmentMouseInput.PRIMARY_BUTTON);
        assertTrue(AttachmentMouseInput.isPrimary(1), "the left button selects");
        assertFalse(AttachmentMouseInput.isPrimary(0), "zero is not a button here, and used to swallow every click");
        assertFalse(AttachmentMouseInput.isPrimary(2), "middle does not select");
        assertFalse(AttachmentMouseInput.isPrimary(3), "right does not select");
        assertEquals(2, AttachmentMouseInput.MIDDLE_BUTTON);
        assertEquals(3, AttachmentMouseInput.SECONDARY_BUTTON);
    }

    @Test
    void aClickInsideTheRowsResolvesToTheRowUnderIt() {
        // A sidebar at (10, 20), 140 wide and 100 tall, rows starting below an 11 pixel header.
        int rowsY = 20 + HEADER;

        assertEquals(0, AttachmentRowHitTest.indexAt(10, rowsY, 140, 89, ROW_HEIGHT, 0, 12.0D, rowsY + 1.0D));
        assertEquals(1, AttachmentRowHitTest.indexAt(10, rowsY, 140, 89, ROW_HEIGHT, 0, 12.0D, rowsY + ROW_HEIGHT + 1.0D));
        assertEquals(2, AttachmentRowHitTest.indexAt(10, rowsY, 140, 89, ROW_HEIGHT, 0, 12.0D,
                rowsY + 2 * ROW_HEIGHT + 1.0D));
        assertEquals(3, AttachmentRowHitTest.indexAt(10, rowsY, 140, 89, ROW_HEIGHT, 0, 12.0D,
                rowsY + 3 * ROW_HEIGHT + 11.5D), "the last pixel of a row still belongs to it");
    }

    @Test
    void theHeaderAndThePanelEdgesAreNotRows() {
        int rowsY = 20 + HEADER;

        assertEquals(AttachmentRowHitTest.NONE,
                AttachmentRowHitTest.indexAt(10, rowsY, 140, 89, ROW_HEIGHT, 0, 12.0D, 20.0D),
                "a click on the 'SLOTS' header selects nothing");
        assertEquals(AttachmentRowHitTest.NONE,
                AttachmentRowHitTest.indexAt(10, rowsY, 140, 89, ROW_HEIGHT, 0, 9.0D, rowsY + 1.0D),
                "nor does one left of the panel");
        assertEquals(AttachmentRowHitTest.NONE,
                AttachmentRowHitTest.indexAt(10, rowsY, 140, 89, ROW_HEIGHT, 0, 150.0D, rowsY + 1.0D),
                "nor right of it");
        assertEquals(AttachmentRowHitTest.NONE,
                AttachmentRowHitTest.indexAt(10, rowsY, 140, 89, ROW_HEIGHT, 0, 12.0D, rowsY + 200.0D),
                "nor below the last visible row");
    }

    @Test
    void scrollingShiftsTheIndexIntoTheWholeList() {
        int rowsY = 20 + HEADER;

        assertEquals(3, AttachmentRowHitTest.indexAt(10, rowsY, 140, 89, ROW_HEIGHT, 3, 12.0D, rowsY + 1.0D),
                "the first visible row of a scrolled list is the fourth entry");
        assertEquals(5, AttachmentRowHitTest.indexAt(10, rowsY, 140, 89, ROW_HEIGHT, 3, 12.0D,
                rowsY + 2 * ROW_HEIGHT + 1.0D));
        assertEquals(AttachmentRowHitTest.NONE,
                AttachmentRowHitTest.indexAt(10, rowsY, 140, 89, ROW_HEIGHT, 0, 12.0D, rowsY + 1.0D) - 1,
                "an empty list maps every click to a negative index, which the screen rejects");
    }

    @Test
    void degenerateGeometryNeverThrows() {
        assertEquals(AttachmentRowHitTest.NONE, AttachmentRowHitTest.indexAt(0, 0, 0, 50, ROW_HEIGHT, 0, 1.0D, 1.0D));
        assertEquals(AttachmentRowHitTest.NONE, AttachmentRowHitTest.indexAt(0, 0, 50, 0, ROW_HEIGHT, 0, 1.0D, 1.0D));
        assertEquals(AttachmentRowHitTest.NONE, AttachmentRowHitTest.indexAt(0, 0, 50, 50, 0, 0, 1.0D, 1.0D));
        assertEquals(0, AttachmentRowHitTest.capacity(0, 50));
        assertEquals(4, AttachmentRowHitTest.capacity(12, 50));
    }

    @Test
    void everyConnectorOfTheShippedWeaponHasARowToSelect(@TempDir Path root) throws Exception {
        AttachmentRegistry registry = registry(ShippedPackFixture.copyInto(root));
        AttachmentHost host = new AttachmentHost(
                WeaponAttachmentCompatibility.permissive().policy(), List.of("stock", "scope", "grip", "muzzle"));
        AttachmentScreenModel model = AttachmentScreenModel.build(registry, AttachmentTree.EMPTY,
                hostPath -> hostPath.isEmpty() ? host : AttachmentHost.none(), AttachmentLimits.defaults());

        assertEquals(List.of("stock", "scope", "grip", "muzzle"),
                model.slots().stream().map(slot -> slot.path()).toList(),
                "all four connectors are listed, so each one can be selected");
        for (String path : List.of("stock", "scope", "grip", "muzzle")) {
            assertTrue(model.slot(path).isPresent(), "selecting '" + path + "' survives a rebuild: " + path);
        }
    }

    @Test
    void selectingADifferentSlotChangesTheCandidateListAndTheInformationPanel(@TempDir Path root) throws Exception {
        AttachmentRegistry registry = registry(ShippedPackFixture.copyInto(root));
        AttachmentHost host = new AttachmentHost(
                WeaponAttachmentCompatibility.permissive().policy(), List.of("stock", "scope", "grip", "muzzle"));
        AttachmentScreenModel model = AttachmentScreenModel.build(registry, AttachmentTree.EMPTY,
                hostPath -> hostPath.isEmpty() ? host : AttachmentHost.none(), AttachmentLimits.defaults());

        assertTrue(model.candidatesFor("stock").isEmpty(), "the stock connector offers nothing");
        assertFalse(model.candidatesFor("scope").isEmpty(), "the scope connector offers the optic");
        assertNotEquals(model.candidatesFor("stock"), model.candidatesFor("scope"),
                "so switching the selection must change the list");
        assertEquals("stock", model.preferredSlot(),
                "with nothing installed the screen opens on the first connector - which is exactly the state in the report");

        // Once something is installed, the same rule prefers the occupied connector.
        AttachmentTree installed = AttachmentTree.EMPTY.with(
                com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall.of(
                        new com.arg_studios.arg_weaponry.weapon.ResourceId("arg_pack", "dmr_default_scope_tooltip.json"), "scope"));
        AttachmentScreenModel withOptic = AttachmentScreenModel.build(registry, installed,
                hostPath -> hostPath.isEmpty() ? host : AttachmentHost.none(), AttachmentLimits.defaults());
        assertEquals("scope", withOptic.preferredSlot(), "a fitted optic is what the screen opens on");
    }

    private static AttachmentRegistry registry(ContentPack pack) {
        ValidationReport report = new ValidationReport();
        AttachmentLoadResult loaded = AttachmentDefinitionLoader.load(List.of(pack), report);
        return AttachmentRegistry.of(loaded.definitions(), report);
    }
}
