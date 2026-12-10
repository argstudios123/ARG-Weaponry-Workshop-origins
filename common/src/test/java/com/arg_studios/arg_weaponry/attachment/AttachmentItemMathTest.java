package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentVerdict;
import com.arg_studios.arg_weaponry.attachment.inventory.AttachmentItemMath;
import com.arg_studios.arg_weaponry.attachment.inventory.AttachmentItemMath.Decision;
import com.arg_studios.arg_weaponry.attachment.inventory.AttachmentItemMath.Kind;
import com.arg_studios.arg_weaponry.attachment.inventory.AttachmentItemMath.PlaceResult;
import com.arg_studios.arg_weaponry.attachment.inventory.AttachmentItemMath.Token;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Server-side install/remove/swap item arithmetic: consume one, return the occupant, drop when the bag is full, and
 * never mutate a refused request.
 */
class AttachmentItemMathTest {

    private static final String SUPPRESSOR = "arg_pack:arg_suppressor";
    private static final String SCOPE = "arg_pack:dmr_default_scope_tooltip.json";
    private static final String REFLEX = "arg_pack:reflex_sight";

    @Test
    void installingConsumesOneAndStoresIt() {
        Decision decision = AttachmentItemMath.install(AttachmentVerdict.ACCEPTED, SUPPRESSOR, "nbt:quiet",
                "", List.of(), 2);

        assertTrue(decision.accepted());
        assertEquals(Kind.INSTALL, decision.kind());
        assertEquals(new Token(SUPPRESSOR, "nbt:quiet"), decision.consumed());
        assertTrue(decision.returned().isEmpty());

        Map<String, Integer> owned = Map.of(SUPPRESSOR, 2);
        PlaceResult after = AttachmentItemMath.apply(owned, decision, 10);
        assertEquals(1, after.owned().get(SUPPRESSOR));
        assertEquals(0, after.dropped());
    }

    @Test
    void installingWithoutTheItemIsRefusedAndChangesNothing() {
        Map<String, Integer> owned = Map.of(SCOPE, 1);
        Decision decision = AttachmentItemMath.install(AttachmentVerdict.ACCEPTED, SUPPRESSOR, "",
                "", List.of(), AttachmentItemMath.countOf(owned, SUPPRESSOR));

        assertEquals(AttachmentVerdict.NOT_IN_INVENTORY, decision.verdict());
        assertEquals(Kind.NONE, decision.kind());
        assertFalse(decision.consumes());
        PlaceResult after = AttachmentItemMath.apply(owned, decision, 10);
        assertEquals(owned, after.owned());
    }

    @Test
    void creativeAndSurvivalBothRefuseAnInstallWithNothingOwned() {
        Decision decision = AttachmentItemMath.install(AttachmentVerdict.ACCEPTED, SUPPRESSOR, "",
                "", List.of(), 0);

        assertEquals(AttachmentVerdict.NOT_IN_INVENTORY, decision.verdict());
        assertFalse(decision.consumes());
        PlaceResult after = AttachmentItemMath.apply(Map.of(), decision, 10);
        assertTrue(after.owned().isEmpty());
    }

    @Test
    void anUnsupportedInstallIsRefusedBeforeInventoryIsTouched() {
        Decision decision = AttachmentItemMath.install(AttachmentVerdict.HOST_POLICY_REJECTED, SUPPRESSOR, "",
                "", List.of(), 4);

        assertEquals(AttachmentVerdict.HOST_POLICY_REJECTED, decision.verdict());
        assertFalse(decision.consumes());
        assertTrue(decision.returned().isEmpty());
    }

    @Test
    void removingReturnsTheStoredItem() {
        Token stored = new Token(SUPPRESSOR, "nbt:quiet");
        Decision decision = AttachmentItemMath.remove(true, List.of(stored), SUPPRESSOR);

        assertTrue(decision.accepted());
        assertEquals(Kind.REMOVE, decision.kind());
        assertNull(decision.consumed());
        assertEquals(List.of(stored), decision.returned());
        assertEquals("nbt:quiet", decision.returned().get(0).data(), "item data survives the round trip");
    }

    @Test
    void removingAnEmptySlotChangesNothing() {
        Decision decision = AttachmentItemMath.remove(false, List.of(), "");
        assertEquals(AttachmentVerdict.NOT_INSTALLED, decision.verdict());
        assertEquals(Kind.NONE, decision.kind());
    }

    @Test
    void removingWithoutAStoredItemDoesNotInventOne() {
        Decision decision = AttachmentItemMath.remove(true, List.of(), SCOPE);
        assertTrue(decision.accepted());
        assertTrue(decision.returned().isEmpty());
    }

    @Test
    void nestedRemovalReturnsEveryStoredItem() {
        List<Token> subtree = List.of(new Token(SCOPE, "a"), new Token(REFLEX, "b"));
        Decision decision = AttachmentItemMath.remove(true, subtree, SCOPE);
        assertEquals(subtree, decision.returned());
    }

    @Test
    void swappingConsumesTheNewItemAndReturnsTheOldSubtree() {
        Token old = new Token(SCOPE, "marksman");
        Decision decision = AttachmentItemMath.install(AttachmentVerdict.ACCEPTED, REFLEX, "reflex-data",
                SCOPE, List.of(old), 1);

        assertEquals(Kind.SWAP, decision.kind());
        assertEquals(new Token(REFLEX, "reflex-data"), decision.consumed());
        assertEquals(List.of(old), decision.returned());

        Map<String, Integer> owned = new LinkedHashMap<>();
        owned.put(REFLEX, 1);
        PlaceResult after = AttachmentItemMath.apply(owned, decision, 10);
        assertFalse(after.owned().containsKey(REFLEX), "the new item left the bag");
        assertEquals(1, after.owned().get(SCOPE), "the old item came back");
        assertEquals(0, after.dropped());
    }

    @Test
    void swappingWithoutTheNewItemIsRefused() {
        Decision decision = AttachmentItemMath.install(AttachmentVerdict.ACCEPTED, REFLEX, "",
                SCOPE, List.of(Token.of(SCOPE)), 0);
        assertEquals(AttachmentVerdict.NOT_IN_INVENTORY, decision.verdict());
        assertFalse(decision.consumes());
        assertTrue(decision.returned().isEmpty());
    }

    @Test
    void installingTheSameAttachmentAgainIsANoOp() {
        Decision decision = AttachmentItemMath.install(AttachmentVerdict.ACCEPTED, SCOPE, "x",
                SCOPE, List.of(new Token(SCOPE, "x")), 3);
        assertEquals(Kind.NONE, decision.kind());
        assertFalse(decision.consumes());
        Map<String, Integer> owned = Map.of(SCOPE, 3);
        assertEquals(owned, AttachmentItemMath.apply(owned, decision, 10).owned());
    }

    @Test
    void aFullInventoryDropsReturnedItemsAtThePlayersFeet() {
        Token old = Token.of(SCOPE);
        Decision decision = AttachmentItemMath.install(AttachmentVerdict.ACCEPTED, REFLEX, "",
                SCOPE, List.of(old), 1);
        PlaceResult after = AttachmentItemMath.apply(Map.of(REFLEX, 1), decision, 0);
        assertEquals(1, after.dropped());
        assertFalse(after.owned().containsKey(REFLEX));
        assertFalse(after.owned().containsKey(SCOPE));
    }

    @Test
    void spamClickingASecondInstallAfterTheFirstConsumedTheLastCopyIsRefused() {
        Map<String, Integer> owned = Map.of(SUPPRESSOR, 1);
        Decision first = AttachmentItemMath.install(AttachmentVerdict.ACCEPTED, SUPPRESSOR, "",
                "", List.of(), 1);
        PlaceResult afterFirst = AttachmentItemMath.apply(owned, first, 10);
        Decision second = AttachmentItemMath.install(AttachmentVerdict.ACCEPTED, SUPPRESSOR, "",
                "", List.of(), AttachmentItemMath.countOf(afterFirst.owned(), SUPPRESSOR));
        assertEquals(AttachmentVerdict.NOT_IN_INVENTORY, second.verdict());
        assertEquals(afterFirst.owned(), AttachmentItemMath.apply(afterFirst.owned(), second, 10).owned());
    }

    @Test
    void spamInstallRemoveNeverChangesTheTotalInSurvivalOrCreative() {
        assertConservedThroughSpam(false);
        assertConservedThroughSpam(true);
    }

    @Test
    void spamSwapNeverChangesTheTotalOfEitherAttachment() {
        Map<String, Integer> owned = new LinkedHashMap<>();
        owned.put(SCOPE, 1);
        owned.put(REFLEX, 1);
        Map<String, Integer> weapon = new LinkedHashMap<>();
        int scopeTotal = AttachmentItemMath.totalOf(owned, weapon, SCOPE);
        int reflexTotal = AttachmentItemMath.totalOf(owned, weapon, REFLEX);
        for (int round = 0; round < 40; round++) {
            String putting = round % 2 == 0 ? SCOPE : REFLEX;
            String occupant = weapon.containsKey(SCOPE) ? SCOPE : weapon.containsKey(REFLEX) ? REFLEX : "";
            List<Token> stored = occupant.isEmpty() ? List.of() : List.of(Token.of(occupant));
            Decision decision = AttachmentItemMath.install(AttachmentVerdict.ACCEPTED, putting, "",
                    occupant, stored, AttachmentItemMath.countOf(owned, putting));
            assertTrue(decision.accepted(), "round " + round);
            owned = new LinkedHashMap<>(AttachmentItemMath.apply(owned, decision, 10).owned());
            weapon = new LinkedHashMap<>(AttachmentItemMath.applyToWeapon(weapon, decision));
            assertEquals(scopeTotal, AttachmentItemMath.totalOf(owned, weapon, SCOPE), "scope round " + round);
            assertEquals(reflexTotal, AttachmentItemMath.totalOf(owned, weapon, REFLEX), "reflex round " + round);
        }
    }

    private static void assertConservedThroughSpam(boolean labelledCreative) {
        Map<String, Integer> owned = new LinkedHashMap<>(Map.of(SCOPE, 1));
        Map<String, Integer> weapon = new LinkedHashMap<>();
        int total = AttachmentItemMath.totalOf(owned, weapon, SCOPE);
        for (int round = 0; round < 50; round++) {
            Decision install = AttachmentItemMath.install(AttachmentVerdict.ACCEPTED, SCOPE, "",
                    weapon.containsKey(SCOPE) ? SCOPE : "",
                    weapon.containsKey(SCOPE) ? List.of(Token.of(SCOPE)) : List.of(),
                    AttachmentItemMath.countOf(owned, SCOPE));
            assertTrue(install.accepted(), labelledCreative + " install " + round);
            owned = new LinkedHashMap<>(AttachmentItemMath.apply(owned, install, 10).owned());
            weapon = new LinkedHashMap<>(AttachmentItemMath.applyToWeapon(weapon, install));
            assertEquals(total, AttachmentItemMath.totalOf(owned, weapon, SCOPE),
                    (labelledCreative ? "creative" : "survival") + " after install " + round);

            Decision remove = AttachmentItemMath.remove(weapon.containsKey(SCOPE),
                    weapon.containsKey(SCOPE) ? List.of(Token.of(SCOPE)) : List.of(), SCOPE);
            assertTrue(remove.accepted(), labelledCreative + " remove " + round);
            owned = new LinkedHashMap<>(AttachmentItemMath.apply(owned, remove, 10).owned());
            weapon = new LinkedHashMap<>(AttachmentItemMath.applyToWeapon(weapon, remove));
            assertEquals(total, AttachmentItemMath.totalOf(owned, weapon, SCOPE),
                    (labelledCreative ? "creative" : "survival") + " after remove " + round);
        }
        assertEquals(1, total);
    }
}
