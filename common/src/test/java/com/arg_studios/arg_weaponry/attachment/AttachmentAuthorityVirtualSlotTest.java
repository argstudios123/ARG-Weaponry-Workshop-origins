package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.authority.AttachmentAuthority;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentCompatibilityPolicy;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentVerdict;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentLimits;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * The authority's rule for a virtual slot: an attachment there needs no connector of its own - because it declares
 * {@code needs_connectors: false} - and only such an attachment, of that slot's category, may take it.
 *
 * <p>A magazine has no geometry at all, so it can never expose an {@code ac_magazines} bone; the gun has no
 * {@code am_magazines} bone either. The waiver is therefore limited twice: to the virtual slot, and to attachments that
 * asked for it. Everything else the authority enforces is untouched, which is what these tests pin down - the same
 * attachment is refused on a real connector, an optic is refused in the magazine slot, and an attachment that needs a
 * connector is refused in a virtual slot.</p>
 */
class AttachmentAuthorityVirtualSlotTest {

    private static final List<String> VIRTUAL = List.of("magazines", "grips");
    private static final List<String> HOST_SLOTS = List.of("scope", "magazines", "grips");
    private static final AttachmentLimits LIMITS = AttachmentLimits.defaults();

    @Test
    void aConnectorlessAttachmentIsAcceptedInItsCategorySlot() {
        assertEquals(AttachmentVerdict.ACCEPTED,
                AttachmentAuthority.check(AttachmentTree.EMPTY, connectorlessMagazine(), policy(), HOST_SLOTS,
                        List.of(), "magazines", LIMITS, VIRTUAL),
                "the mount swaps bones, so the attachment needs neither geometry nor a connector");
    }

    @Test
    void aConnectorlessAttachmentIsRefusedInAnotherCategorySlot() {
        assertEquals(AttachmentVerdict.SLOT_MISMATCH,
                AttachmentAuthority.check(AttachmentTree.EMPTY, connectorlessMagazine(), policy(), HOST_SLOTS,
                        List.of(), "grips", LIMITS, VIRTUAL),
                "a virtual slot stands for its category, whichever virtual slot it is");
    }

    @Test
    void aConnectorlessAttachmentIsStillRefusedOnARealConnector() {
        assertEquals(AttachmentVerdict.ATTACHMENT_CONNECTOR_MISSING,
                AttachmentAuthority.check(AttachmentTree.EMPTY, connectorlessMagazine(), policy(), HOST_SLOTS,
                        List.of(), "scope", LIMITS, VIRTUAL),
                "the waiver applies to the virtual slot only: a real mount keeps its stricter rule");
    }

    @Test
    void anAttachmentThatNeedsAConnectorIsRefusedInTheVirtualSlot() {
        assertEquals(AttachmentVerdict.ATTACHMENT_CONNECTOR_MISSING,
                AttachmentAuthority.check(AttachmentTree.EMPTY, magazineNeedingConnector(), policy(), HOST_SLOTS,
                        List.of(), "magazines", LIMITS, VIRTUAL),
                "the virtual slot waives the requirement only for an attachment that says it needs no connector");
    }

    @Test
    void anOpticCannotTakeTheMagazineSlotEvenWhenItExposesThatConnector() {
        assertEquals(AttachmentVerdict.SLOT_MISMATCH,
                AttachmentAuthority.check(AttachmentTree.EMPTY, scope(), policy(), HOST_SLOTS,
                        List.of("magazines"), "magazines", LIMITS, VIRTUAL),
                "the category rule is what keeps every other attachment out of the mount");
    }

    @Test
    void anUnflaggedAttachmentIsStillRefusedOnAConnectorSlotWithoutAMount() {
        assertEquals(AttachmentVerdict.ATTACHMENT_CONNECTOR_MISSING,
                AttachmentAuthority.check(AttachmentTree.EMPTY, scope(), policy(), HOST_SLOTS,
                        List.of(), "scope", LIMITS, VIRTUAL),
                "an attachment that never dropped the flag must still expose a connector of its own");
    }

    @Test
    void aGunWhosePolicyDoesNotSupportTheMagazineGroupStillRefusesIt() {
        AttachmentCompatibilityPolicy scopesOnly =
                AttachmentCompatibilityPolicy.of(List.of(), List.of("arg_scope_group"));

        assertEquals(AttachmentVerdict.HOST_POLICY_REJECTED,
                AttachmentAuthority.check(AttachmentTree.EMPTY, connectorlessMagazine(), scopesOnly, HOST_SLOTS,
                        List.of(), "magazines", LIMITS, VIRTUAL),
                "the virtual slot does not widen the gun's compatibility policy");
    }

    @Test
    void aHostThatDoesNotOfferTheSlotRefusesIt() {
        assertEquals(AttachmentVerdict.CONNECTOR_NOT_FOUND,
                AttachmentAuthority.check(AttachmentTree.EMPTY, connectorlessMagazine(), policy(), List.of("scope"),
                        List.of(), "magazines", LIMITS, VIRTUAL),
                "the slot has to be offered, exactly like any other");
    }

    @Test
    void theMagazineIsStoredInTheTreeLikeAnyOtherAttachment() {
        AttachmentAuthority.Result result = AttachmentAuthority.installReplacing(AttachmentTree.EMPTY,
                connectorlessMagazine(), policy(), HOST_SLOTS, List.of(), "magazines", LIMITS, VIRTUAL);

        assertTrue(result.accepted());
        assertNotNull(result.tree().installAt("magazines"), "the install is what the capacity, bone and animation "
                + "resolution read later, so it has to live in the tree");
        assertEquals("arg_pack:extended_mag_1", result.tree().installAt("magazines").attachmentId().asString());
        assertEquals(AttachmentVerdict.ACCEPTED,
                AttachmentAuthority.installReplacing(result.tree(), connectorlessMagazine(), policy(), HOST_SLOTS,
                        List.of(), "magazines", LIMITS, VIRTUAL).verdict(),
                "re-installing the same magazine is a no-op, not an occupancy conflict");
    }

    /** @return what every gun that supports the scope and rifle magazine groups would accept */
    private static AttachmentCompatibilityPolicy policy() {
        return AttachmentCompatibilityPolicy.of(List.of(), List.of("arg_scope_group", "rifle_mags"));
    }

    /** @return the shipped extended magazine: category magazines, group rifle_mags, {@code needs_connectors: false} */
    private static AttachmentDefinition connectorlessMagazine() {
        return AttachmentRegistryTest.definition("extended_mag_1", "magazines", List.of("rifle_mags"), false);
    }

    /** @return a magazine that still insists on mounting on a connector */
    private static AttachmentDefinition magazineNeedingConnector() {
        return AttachmentRegistryTest.definition("drum_mag", "magazines", List.of("rifle_mags"), true);
    }

    /** @return an optic of another category, so the category rule is the only thing that can refuse it */
    private static AttachmentDefinition scope() {
        return AttachmentRegistryTest.definition("dmr_scope", "scope", List.of("arg_scope_group"));
    }
}
