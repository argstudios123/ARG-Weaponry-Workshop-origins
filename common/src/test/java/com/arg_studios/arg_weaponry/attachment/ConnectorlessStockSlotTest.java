package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.arg_studios.arg_weaponry.attachment.authority.AttachmentAuthority;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentCompatibilityPolicy;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentVerdict;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentLimits;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * One stock slot, two kinds of stock: a connector-less stock ({@code needs_connectors: false}, no geometry, like
 * {@code no_stock}) and a stock that mounts on the weapon's own {@code am_stocks} bone (like {@code light_stock}).
 *
 * <p>A gun whose model carries a real {@code stocks} connector must be able to take either: the connector-less waiver is
 * the same for a real connector named after the attachment's category as it is for a virtual slot. The waiver stays as
 * narrow as it was - only the attachment's own category, and only for an attachment that declared it needs no
 * connector - and the gun's policy still decides.</p>
 */
class ConnectorlessStockSlotTest {

    private static final AttachmentLimits LIMITS = AttachmentLimits.defaults();
    private static final AttachmentCompatibilityPolicy POLICY =
            AttachmentCompatibilityPolicy.of(List.of(), List.of("arg_stocks_default"));

    /** The akr74ru's own connectors: the gun exposes a real {@code am_stocks} bone. */
    private static final List<String> HOST_SLOTS = List.of("scope", "grip", "muzzle", "stocks");

    /** No virtual slots: the gun's model already carries the real {@code stocks} connector. */
    private static final List<String> NO_VIRTUAL_SLOTS = List.of();

    private static final AttachmentDefinition NO_STOCK = noStock();
    private static final AttachmentDefinition LIGHT_STOCK = lightStock();

    @Test
    void aConnectorlessStockIsAcceptedOnTheGunsRealStockConnector() {
        assertEquals(AttachmentVerdict.ACCEPTED, AttachmentAuthority.check(AttachmentTree.EMPTY, NO_STOCK, POLICY,
                HOST_SLOTS, List.of(), "stocks", LIMITS, NO_VIRTUAL_SLOTS),
                "the stock needs no connector of its own, so the gun's own stock bone is not required for it");
    }

    @Test
    void theRealStockConnectorStillTakesTheStockThatMountsOnIt() {
        assertEquals(AttachmentVerdict.ACCEPTED, AttachmentAuthority.check(AttachmentTree.EMPTY, LIGHT_STOCK, POLICY,
                HOST_SLOTS, List.of("stocks"), "stocks", LIMITS, NO_VIRTUAL_SLOTS));
    }

    @Test
    void theTwoStocksAreAlternativesInTheOneSlot() {
        AttachmentTree withLight = AttachmentTree.EMPTY.with(AttachmentInstall.of(LIGHT_STOCK.id(), "stocks"));
        assertEquals(AttachmentVerdict.SLOT_OCCUPIED, AttachmentAuthority.check(withLight, NO_STOCK, POLICY,
                HOST_SLOTS, List.of(), "stocks", LIMITS, NO_VIRTUAL_SLOTS),
                "picking no stock replaces the fitted stock");
        assertEquals(AttachmentVerdict.ACCEPTED, AttachmentAuthority.installReplacing(withLight, NO_STOCK, POLICY,
                HOST_SLOTS, List.of(), "stocks", LIMITS, NO_VIRTUAL_SLOTS).verdict());

        AttachmentTree withNoStock = AttachmentTree.EMPTY.with(AttachmentInstall.of(NO_STOCK.id(), "stocks"));
        assertEquals(AttachmentVerdict.SLOT_OCCUPIED, AttachmentAuthority.check(withNoStock, LIGHT_STOCK, POLICY,
                HOST_SLOTS, List.of("stocks"), "stocks", LIMITS, NO_VIRTUAL_SLOTS),
                "and fitting a stock again replaces the no-stock choice");
    }

    @Test
    void aConnectorlessAttachmentOfAnotherCategoryIsStillRefusedThere() {
        AttachmentDefinition magazine = AttachmentRegistryTest.definition("extended_mag_1", "magazines",
                List.of("arg_rifle_mags"), false);

        assertEquals(AttachmentVerdict.ATTACHMENT_CONNECTOR_MISSING, AttachmentAuthority.check(AttachmentTree.EMPTY,
                magazine, POLICY, HOST_SLOTS, List.of(), "stocks", LIMITS, NO_VIRTUAL_SLOTS),
                "the waiver is the attachment's own category, not 'any connector-less attachment anywhere'");
    }

    @Test
    void anAttachmentThatNeedsAConnectorIsStillRefusedInAVirtualStockSlot() {
        assertEquals(AttachmentVerdict.ATTACHMENT_CONNECTOR_MISSING, AttachmentAuthority.check(AttachmentTree.EMPTY,
                LIGHT_STOCK, POLICY, List.of("scope", "stocks"), List.of("stocks"), "stocks", LIMITS, List.of("stocks")),
                "a virtual slot keeps refusing a stock that needs a connector bone to align onto");
    }

    @Test
    void aScopeStillCannotUseTheStockSlot() {
        AttachmentDefinition scope = AttachmentRegistryTest.definition("dmr_scope", "scope",
                List.of("arg_stocks_default"), true);

        assertEquals(AttachmentVerdict.ATTACHMENT_CONNECTOR_MISSING, AttachmentAuthority.check(AttachmentTree.EMPTY,
                scope, AttachmentCompatibilityPolicy.permissive(), HOST_SLOTS, List.of("scope"), "stocks", LIMITS,
                NO_VIRTUAL_SLOTS));
    }

    @Test
    void theGunsPolicyStillDecides() {
        AttachmentCompatibilityPolicy otherGroup =
                AttachmentCompatibilityPolicy.of(List.of(), List.of("arg_sights_default"));

        assertEquals(AttachmentVerdict.HOST_POLICY_REJECTED, AttachmentAuthority.check(AttachmentTree.EMPTY,
                NO_STOCK, otherGroup, HOST_SLOTS, List.of(), "stocks", LIMITS, NO_VIRTUAL_SLOTS),
                "the connector-less waiver does not widen the gun's compatibility policy");
    }

    private static AttachmentDefinition noStock() {
        return AttachmentRegistryTest.definition("no_stock", "stocks", List.of("arg_stocks_default"), false);
    }

    private static AttachmentDefinition lightStock() {
        return AttachmentRegistryTest.definition("light_stock", "stocks", List.of("arg_stocks_default"), true);
    }
}
