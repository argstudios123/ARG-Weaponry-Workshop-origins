package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.persistence.AttachmentState;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * The stored attachment state: the schema guard, the slot-path form, and the round trip through a tree.
 */
class AttachmentStateTest {

    @Test
    void aTreeRoundTripsThroughTheStoredState() {
        AttachmentTree tree = AttachmentTree.EMPTY
                .with(AttachmentInstall.of(id("dmr_scope"), "scope"))
                .with(AttachmentInstall.of(id("red_dot"), "scope/red_dot"));

        AttachmentState state = AttachmentState.of(tree);
        assertEquals(AttachmentState.CURRENT_SCHEMA, state.schema());
        assertEquals(2, state.size());
        assertEquals(tree, state.tree());
        assertFalse(state.isEmpty());
    }

    @Test
    void theStoredFormIsTheSlotPathAndTheAttachmentId() {
        AttachmentState state = AttachmentState.of(AttachmentTree.EMPTY
                .with(AttachmentInstall.of(id("red_dot"), "scope/red_dot")));

        AttachmentInstall install = state.installs().get(0);
        assertEquals("scope/red_dot", install.path());
        assertEquals("scope", install.parentPath());
        assertEquals("red_dot", install.slot());
        assertEquals(2, install.depth());
        assertEquals(id("red_dot"), install.attachmentId());
    }

    @Test
    void duplicateSlotPathsAreCollapsedKeepingTheFirst() {
        AttachmentState state = new AttachmentState(AttachmentState.CURRENT_SCHEMA, List.of(
                AttachmentInstall.of(id("dmr_scope"), "scope"),
                AttachmentInstall.of(id("reflex_sight"), "scope")));

        assertEquals(1, state.size());
        assertEquals(id("dmr_scope"), state.installs().get(0).attachmentId());
    }

    @Test
    void anEmptyStateCarriesNoInstallations() {
        AttachmentState state = AttachmentState.empty();
        assertTrue(state.isEmpty());
        assertTrue(state.tree().isEmpty());
        assertEquals(0, state.size());
    }

    @Test
    void aSchemaThisBuildDoesNotKnowIsRefused() {
        assertThrows(IllegalArgumentException.class,
                () -> new AttachmentState(AttachmentState.CURRENT_SCHEMA + 1, List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new AttachmentState(0, List.of()));
    }

    @Test
    void anInvalidSlotPathIsRefusedAtConstruction() {
        assertThrows(IllegalArgumentException.class, () -> AttachmentInstall.of(id("dmr_scope"), ""));
        assertThrows(IllegalArgumentException.class, () -> AttachmentInstall.of(id("dmr_scope"), "Scope Scope"));
        assertThrows(IllegalArgumentException.class, () -> AttachmentInstall.of(id("dmr_scope"), "scope//red_dot"));
    }

    @Test
    void aWrittenPathIsNormalisedAndItsPrefixesAreRecognised() {
        assertEquals(List.of("scope"), AttachmentInstall.parsePath("/scope/"));
        assertEquals(List.of("scope", "red_dot"), AttachmentInstall.parsePath("scope/red_dot"));
        assertTrue(AttachmentInstall.parsePath(null).isEmpty());

        AttachmentInstall nested = AttachmentInstall.of(id("red_dot"), "scope/red_dot");
        assertTrue(nested.isWithin("scope"));
        assertTrue(nested.isBelow("scope"));
        assertTrue(nested.isWithin("scope/red_dot"), "a host is within itself");
        assertFalse(nested.isWithin("muzzle"));
    }

    @Test
    void theTreeReportsTheChainOfAncestorsOfAHost() {
        AttachmentTree tree = AttachmentTree.EMPTY
                .with(AttachmentInstall.of(id("dmr_scope"), "scope"))
                .with(AttachmentInstall.of(id("red_dot"), "scope/red_dot"));

        assertEquals(List.of(id("dmr_scope"), id("red_dot")), tree.ancestorIds("scope/red_dot"));
        assertEquals(List.of(id("dmr_scope")), tree.ancestorIds("scope"));
        assertTrue(tree.ancestorIds("").isEmpty());
        assertTrue(tree.contains(id("red_dot")));
    }

    private static ResourceId id(String path) {
        return new ResourceId("arg_pack", path);
    }
}
