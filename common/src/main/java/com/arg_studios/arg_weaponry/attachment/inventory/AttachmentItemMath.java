package com.arg_studios.arg_weaponry.attachment.inventory;

import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentVerdict;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The inventory arithmetic of installing, removing and swapping attachments.
 *
 * <p>Pure on purpose: the server adapter turns real {@code ItemStack}s into {@link Token}s, this class decides what is
 * consumed and what is returned, and the tests pin the item math without a game. A token's {@link Token#data()} is the
 * opaque component payload of one item, so an enchanted (or otherwise component-bearing) attachment comes back as the
 * same item that went onto the weapon.</p>
 */
public final class AttachmentItemMath {

    private AttachmentItemMath() {
    }

    /**
     * One attachment item: its definition id and the opaque data that must survive a round trip through the weapon.
     *
     * @param attachmentId the definition id, {@code namespace:path}
     * @param data         opaque item data (components); empty when the item carries none
     */
    public record Token(String attachmentId, String data) {

        public Token {
            attachmentId = attachmentId == null ? "" : attachmentId;
            data = data == null ? "" : data;
        }

        /** @return a token with no extra data */
        public static Token of(String attachmentId) {
            return new Token(attachmentId, "");
        }
    }

    /** What kind of mutation a decision describes. */
    public enum Kind {

        /** Nothing changes: a refusal, or installing an attachment that is already there. */
        NONE,

        /** The slot was empty; one item is consumed and stored. */
        INSTALL,

        /** The slot is cleared; every stored item in the subtree is returned. */
        REMOVE,

        /** A different attachment replaces the occupant; the new item is consumed and the old subtree is returned. */
        SWAP
    }

    /**
     * The planned inventory mutation for one request.
     *
     * @param verdict  whether the change is allowed
     * @param kind     what kind of change it is
     * @param consumed the item taken from the inventory, or {@code null} when nothing is taken
     * @param returned the items given back (the occupant and anything nested on it)
     */
    public record Decision(AttachmentVerdict verdict, Kind kind, Token consumed, List<Token> returned) {

        public Decision {
            if (verdict == null || kind == null) {
                throw new IllegalArgumentException("A mutation decision needs a verdict and a kind");
            }
            returned = returned == null ? List.of() : List.copyOf(returned);
        }

        /** @return whether the change is allowed. */
        public boolean accepted() {
            return verdict.isAccepted();
        }

        /** @return whether an inventory item is consumed. */
        public boolean consumes() {
            return consumed != null;
        }
    }

    /**
     * Decides an install or a swap.
     *
     * @param authorityVerdict the tree/compatibility verdict, already evaluated as a replace (so
     *                         {@code SLOT_OCCUPIED} never arrives here)
     * @param candidateId      the attachment the player asked to install
     * @param candidateData    the opaque data of the item that would be consumed
     * @param existingId       the occupant of the slot, or empty when the slot is free
     * @param existingSubtree  the stored tokens of the occupant and everything nested on it, in any order
     * @param owned            how many of {@code candidateId} the player is carrying
     * @return the decision; inventory and tree are unchanged when it is refused
     */
    public static Decision install(AttachmentVerdict authorityVerdict, String candidateId, String candidateData,
                                   String existingId, List<Token> existingSubtree, int owned) {
        if (authorityVerdict == null || !authorityVerdict.isAccepted()) {
            return refused(authorityVerdict == null ? AttachmentVerdict.UNKNOWN_ATTACHMENT : authorityVerdict);
        }
        String id = candidateId == null ? "" : candidateId;
        if (id.isBlank()) {
            return refused(AttachmentVerdict.UNKNOWN_ATTACHMENT);
        }
        String occupant = existingId == null ? "" : existingId;
        if (occupant.equals(id)) {
            return new Decision(AttachmentVerdict.ACCEPTED, Kind.NONE, null, List.of());
        }
        if (owned < 1) {
            return refused(AttachmentVerdict.NOT_IN_INVENTORY);
        }
        Token consumed = new Token(id, candidateData);
        List<Token> returned = storedOnly(existingSubtree);
        Kind kind = occupant.isEmpty() ? Kind.INSTALL : Kind.SWAP;
        return new Decision(AttachmentVerdict.ACCEPTED, kind, consumed, returned);
    }

    /**
     * Decides a removal.
     *
     * @param occupied        whether anything is installed at the slot
     * @param existingSubtree the stored tokens of the occupant and everything nested on it
     * @param existingId      the occupant id, used when the subtree has no stored token for it
     * @return the decision
     */
    public static Decision remove(boolean occupied, List<Token> existingSubtree, String existingId) {
        if (!occupied) {
            return refused(AttachmentVerdict.NOT_INSTALLED);
        }
        return new Decision(AttachmentVerdict.ACCEPTED, Kind.REMOVE, null, storedOnly(existingSubtree));
    }

    /**
     * @param owned    inventory counts
     * @param onWeapon counts stored on the weapon
     * @param id       an attachment id
     * @return inventory plus on-weapon count of that id
     */
    public static int totalOf(Map<String, Integer> owned, Map<String, Integer> onWeapon, String id) {
        return countOf(owned, id) + countOf(onWeapon, id);
    }

    /**
     * @param owned a bag of owned counts keyed by attachment id
     * @param id    an attachment id
     * @return how many of that attachment the bag holds
     */
    public static int countOf(Map<String, Integer> owned, String id) {
        if (owned == null || id == null || id.isBlank()) {
            return 0;
        }
        Integer count = owned.get(id);
        return count == null ? 0 : Math.max(0, count);
    }

    /**
     * Removes one of {@code id} from the bag.
     *
     * @param owned the bag
     * @param id    the attachment id
     * @return a new bag with one fewer of that id; the input bag when none were owned
     */
    public static Map<String, Integer> consumeOne(Map<String, Integer> owned, String id) {
        int count = countOf(owned, id);
        if (count <= 0) {
            return owned == null ? Map.of() : Map.copyOf(owned);
        }
        Map<String, Integer> next = copy(owned);
        if (count == 1) {
            next.remove(id);
        } else {
            next.put(id, count - 1);
        }
        return Map.copyOf(next);
    }

    /**
     * Adds items to the bag, overflowing into a dropped count when there is no remaining space.
     *
     * @param owned           the bag
     * @param tokens          the items to place
     * @param remainingSpace  how many more items the inventory can accept
     * @return the bag after placing what fits, and how many items were dropped
     */
    public static PlaceResult place(Map<String, Integer> owned, List<Token> tokens, int remainingSpace) {
        Map<String, Integer> next = copy(owned);
        int space = Math.max(0, remainingSpace);
        int dropped = 0;
        if (tokens != null) {
            for (Token token : tokens) {
                if (token == null || token.attachmentId().isBlank()) {
                    continue;
                }
                if (space > 0) {
                    next.merge(token.attachmentId(), 1, Integer::sum);
                    space--;
                } else {
                    dropped++;
                }
            }
        }
        return new PlaceResult(Map.copyOf(next), dropped);
    }

    /**
     * Applies an accepted install/swap/remove to an owned-count bag.
     *
     * @param owned          the bag before the mutation
     * @param decision       the accepted decision
     * @param remainingSpace how many returned items fit
     * @return the bag afterwards, and how many returned items were dropped
     */
    public static PlaceResult apply(Map<String, Integer> owned, Decision decision, int remainingSpace) {
        if (decision == null || !decision.accepted()) {
            return new PlaceResult(owned == null ? Map.of() : Map.copyOf(owned), 0);
        }
        Map<String, Integer> next = copy(owned);
        if (decision.consumes()) {
            next = new LinkedHashMap<>(consumeOne(next, decision.consumed().attachmentId()));
        }
        return place(next, decision.returned(), remainingSpace);
    }

    /**
     * Moves a consumed token onto the weapon store and takes the returned tokens off it.
     *
     * @param onWeapon the per-id counts stored on the weapon
     * @param decision the accepted decision
     * @return the store afterwards
     */
    public static Map<String, Integer> applyToWeapon(Map<String, Integer> onWeapon, Decision decision) {
        Map<String, Integer> next = copy(onWeapon);
        if (decision == null || !decision.accepted()) {
            return Map.copyOf(next);
        }
        if (decision.consumes()) {
            next.merge(decision.consumed().attachmentId(), 1, Integer::sum);
        }
        if (decision.returned() != null) {
            for (Token token : decision.returned()) {
                if (token == null || token.attachmentId().isBlank()) {
                    continue;
                }
                int count = countOf(next, token.attachmentId());
                if (count <= 1) {
                    next.remove(token.attachmentId());
                } else {
                    next.put(token.attachmentId(), count - 1);
                }
            }
        }
        return Map.copyOf(next);
    }

    /**
     * The result of placing returned items into an inventory bag.
     *
     * @param owned   the bag afterwards
     * @param dropped how many items did not fit and must be dropped at the player's feet
     */
    public record PlaceResult(Map<String, Integer> owned, int dropped) {

        public PlaceResult {
            owned = owned == null ? Map.of() : Map.copyOf(owned);
            dropped = Math.max(0, dropped);
        }
    }

    private static Decision refused(AttachmentVerdict verdict) {
        return new Decision(verdict, Kind.NONE, null, List.of());
    }

    /**
     * Only items that were actually stored on the weapon are returned. A missing store entry does not invent an item.
     */
    private static List<Token> storedOnly(List<Token> stored) {
        if (stored == null || stored.isEmpty()) {
            return List.of();
        }
        List<Token> copy = new ArrayList<>(stored.size());
        for (Token token : stored) {
            if (token != null && !token.attachmentId().isBlank()) {
                copy.add(token);
            }
        }
        return copy.isEmpty() ? List.of() : List.copyOf(copy);
    }

    private static Map<String, Integer> copy(Map<String, Integer> owned) {
        return owned == null ? new LinkedHashMap<>() : new LinkedHashMap<>(owned);
    }
}
