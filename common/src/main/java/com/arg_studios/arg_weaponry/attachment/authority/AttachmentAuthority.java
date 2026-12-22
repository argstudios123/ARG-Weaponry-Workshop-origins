package com.arg_studios.arg_weaponry.attachment.authority;

import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentCompatibility;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentCompatibilityPolicy;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentVerdict;
import com.arg_studios.arg_weaponry.attachment.compatibility.VirtualSlots;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentLimits;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;

import java.util.List;

/**
 * The authoritative install/remove rules.
 *
 * <p>Every rule that decides whether an attachment may be installed lives here, in one pure class, so the server and the
 * client cannot disagree: the server uses it to decide, the screen uses the very same call to grey out entries it knows
 * would be refused, and a test can assert the whole matrix without a game. The screen is therefore never the authority -
 * a malicious client cannot install something the server would reject, because the server re-evaluates this class
 * against its own copy of the definition and its own tree.</p>
 *
 * <p>Check order matters for the diagnostics a player sees: the cheapest and most specific refusal wins, and the two
 * limits are reported by their own verdicts so "the weapon is full" and "that would nest too deeply" can never be
 * confused.</p>
 */
public final class AttachmentAuthority {

    private AttachmentAuthority() {
    }

    /**
     * The outcome of one operation.
     *
     * @param verdict what the authority decided
     * @param tree    the resulting tree; the input tree when the change was refused
     */
    public record Result(AttachmentVerdict verdict, AttachmentTree tree) {

        public Result {
            if (verdict == null || tree == null) {
                throw new IllegalArgumentException("An attachment operation result needs a verdict and a tree");
            }
        }

        /** @return whether the change was applied. */
        public boolean accepted() {
            return verdict.isAccepted();
        }
    }

    /**
     * Evaluates one installation without applying it.
     *
     * @param tree             the current tree
     * @param candidate        the attachment to install
     * @param hostPolicy       the policy of the host (the weapon, or the attachment the slot belongs to)
     * @param hostSlots        the slot names the host model actually offers
     * @param attachmentSlots  the slot names the attachment's own model exposes
     * @param slotPath         the slot path to install on
     * @param limits           the limits to enforce
     * @return the verdict only
     */
    public static AttachmentVerdict check(AttachmentTree tree, AttachmentDefinition candidate,
                                          AttachmentCompatibilityPolicy hostPolicy, List<String> hostSlots,
                                          List<String> attachmentSlots, String slotPath, AttachmentLimits limits) {
        return check(tree, candidate, hostPolicy, hostSlots, attachmentSlots, slotPath, limits, List.of());
    }

    /**
     * The virtual-slot-aware form of {@link #check(AttachmentTree, AttachmentDefinition,
     * AttachmentCompatibilityPolicy, List, List, String, AttachmentLimits)}.
     *
     * <p>A <strong>virtual slot</strong> is a mount a host offers without a connector bone. It comes from the content: a
     * category that has at least one attachment declaring {@code needs_connectors: false} gets one ({@code magazines}
     * today), because such an attachment has no geometry and can therefore never expose a connector of its own. Two
     * conditions replace the connector requirement there - the attachment must <em>belong</em> to the slot's category (its
     * {@code attachment_category} must equal the slot name) and it must declare that it needs no connector - which is what
     * keeps every other attachment, and every attachment that does need a connector, out of it. All remaining rules - the
     * host offering the slot, the depth and total limits, the group/id compatibility policy, one attachment per slot and
     * the cycle rule - run exactly as they do for a connector slot.</p>
     *
     * @param tree            the current tree
     * @param candidate       the attachment to install
     * @param hostPolicy      the policy of the host
     * @param hostSlots       every slot the host offers, connector slots and virtual ones
     * @param attachmentSlots the slot names the attachment's own model exposes, {@code null} when unknown
     * @param slotPath        the slot path to install on
     * @param limits          the limits to enforce
     * @param virtualSlots    the slots of {@code hostSlots} that are virtual, may be {@code null}
     * @return the verdict only
     */
    public static AttachmentVerdict check(AttachmentTree tree, AttachmentDefinition candidate,
                                          AttachmentCompatibilityPolicy hostPolicy, List<String> hostSlots,
                                          List<String> attachmentSlots, String slotPath, AttachmentLimits limits,
                                          List<String> virtualSlots) {
        AttachmentTree effectiveTree = tree == null ? AttachmentTree.EMPTY : tree;
        AttachmentLimits effectiveLimits = limits == null ? AttachmentLimits.current() : limits;
        if (candidate == null) {
            return AttachmentVerdict.UNKNOWN_ATTACHMENT;
        }

        List<String> path;
        try {
            path = AttachmentInstall.parsePath(slotPath);
        } catch (IllegalArgumentException e) {
            return AttachmentVerdict.CONNECTOR_NOT_FOUND;
        }
        if (path.isEmpty()) {
            return AttachmentVerdict.CONNECTOR_NOT_FOUND;
        }
        AttachmentInstall install = new AttachmentInstall(candidate.id(), path);

        if (!effectiveLimits.permitsDepth(install.depth())) {
            return AttachmentVerdict.DEPTH_LIMIT_REACHED;
        }
        if (install.depth() > 1 && effectiveTree.installAt(install.parentPath()) == null) {
            return AttachmentVerdict.UNKNOWN_HOST;
        }
        // Structural rules that depend only on the tree and the path: they run before the connector lists so that the
        // most specific reason wins. Installing an attachment inside itself stays the most specific of all.
        if (effectiveTree.ancestorIds(install.parentPath()).contains(candidate.id())) {
            return AttachmentVerdict.CYCLE_REJECTED;
        }
        // A host's own mating connector is occupied by the host itself: it is the connector that puts this attachment on
        // its parent. Installing another attachment there would stack it on the host's mount instead of on one of the
        // host's own connectors, which is how two same-category attachments could end up on one weapon (an optic nested
        // in another optic's mount). A host that is meant to carry a nested attachment exposes a different connector for
        // it, and that connector is unaffected. Slot names - never categories - decide, so custom categories need no
        // code.
        if (install.depth() > 1) {
            AttachmentInstall host = effectiveTree.installAt(install.parentPath());
            if (host != null && host.slot().equals(install.slot())) {
                return AttachmentVerdict.MOUNT_CONNECTOR_OCCUPIED;
            }
        }
        if (hostSlots == null || !hostSlots.contains(install.slot())) {
            return AttachmentVerdict.CONNECTOR_NOT_FOUND;
        }
        // The attachment side of the same rule: on a connector slot the attachment needs a connector of its own to be
        // aligned onto the host's. Checked before the content rules so that "this attachment has no mount for that slot"
        // is the answer a creator sees, rather than a vague mismatch further down. A {@code null} list means the caller
        // has no model information and the check is skipped - the production callers always pass a real list, and an
        // empty one means "no connector".
        //
        // A connector-less attachment is the one exception, and it is not a hole in the rule: nothing is mounted
        // geometrically for it, so it has no connector to align. Two conditions replace the connector requirement - the
        // attachment must belong to the slot's category, and it must declare that it needs no connector - so an optic
        // can never take the magazine mount just because the gun supports its group, and an attachment that does need a
        // connector cannot be aligned onto a mount with no bone. The waiver is the same whether the slot is a virtual
        // one or a real connector bone named after the category: a gun that carries a stock connector ('am_stocks') can
        // still take a stock with no geometry of its own ('needs_connectors: false'), while its connector-needing stock
        // mounts on that bone exactly as it always did - the two are alternatives in the one slot, never two entries.
        boolean virtualSlot = VirtualSlots.offers(virtualSlots, install.slot());
        boolean connectorlessInItsCategory = !candidate.needsConnectors() && candidate.category() != null
                && install.slot().equalsIgnoreCase(candidate.category().id());
        if (virtualSlot || connectorlessInItsCategory) {
            if (candidate.category() == null || !install.slot().equalsIgnoreCase(candidate.category().id())) {
                return AttachmentVerdict.SLOT_MISMATCH;
            }
            if (candidate.needsConnectors()) {
                return AttachmentVerdict.ATTACHMENT_CONNECTOR_MISSING;
            }
        } else if (attachmentSlots != null && !attachmentSlots.contains(install.slot())) {
            return AttachmentVerdict.ATTACHMENT_CONNECTOR_MISSING;
        }

        AttachmentVerdict compatibility = AttachmentCompatibility.evaluate(candidate, install.slot(), hostPolicy);
        if (!compatibility.isAccepted()) {
            return compatibility;
        }

        AttachmentInstall existing = effectiveTree.installAt(install.path());
        if (existing != null && !existing.attachmentId().equals(candidate.id())) {
            return AttachmentVerdict.SLOT_OCCUPIED;
        }
        if (existing == null && !effectiveLimits.permitsTotal(effectiveTree.size() + 1)) {
            return AttachmentVerdict.TOTAL_LIMIT_REACHED;
        }
        return AttachmentVerdict.ACCEPTED;
    }

    /**
     * Applies one installation.
     *
     * @param tree            the current tree
     * @param candidate       the attachment to install
     * @param hostPolicy      the policy of the host
     * @param hostSlots       the slot names the host offers
     * @param attachmentSlots the slot names the attachment's own model exposes
     * @param slotPath        the slot path to install on
     * @param limits          the limits to enforce
     * @return the verdict and the resulting tree
     */
    public static Result install(AttachmentTree tree, AttachmentDefinition candidate,
                                 AttachmentCompatibilityPolicy hostPolicy, List<String> hostSlots,
                                 List<String> attachmentSlots, String slotPath, AttachmentLimits limits) {
        return install(tree, candidate, hostPolicy, hostSlots, attachmentSlots, slotPath, limits, List.of());
    }

    /**
     * The virtual-slot-aware form of {@link #install(AttachmentTree, AttachmentDefinition,
     * AttachmentCompatibilityPolicy, List, List, String, AttachmentLimits)}.
     *
     * <p>See {@link #check(AttachmentTree, AttachmentDefinition, AttachmentCompatibilityPolicy, List, List, String,
     * AttachmentLimits, List)} for what a virtual slot changes - the attachment needs no connector of its own, but must
     * declare the slot's category - and what it does not.</p>
     *
     * @param tree            the current tree
     * @param candidate       the attachment to install
     * @param hostPolicy      the policy of the host
     * @param hostSlots       every slot the host offers, connector slots and virtual ones
     * @param attachmentSlots the slot names the attachment's own model exposes, {@code null} when unknown
     * @param slotPath        the slot path to install on
     * @param limits          the limits to enforce
     * @param virtualSlots    the slots of {@code hostSlots} that are virtual, may be {@code null}
     * @return the verdict and the resulting tree
     */
    public static Result install(AttachmentTree tree, AttachmentDefinition candidate,
                                 AttachmentCompatibilityPolicy hostPolicy, List<String> hostSlots,
                                 List<String> attachmentSlots, String slotPath, AttachmentLimits limits,
                                 List<String> virtualSlots) {
        AttachmentTree effectiveTree = tree == null ? AttachmentTree.EMPTY : tree;
        AttachmentVerdict verdict =
                check(effectiveTree, candidate, hostPolicy, hostSlots, attachmentSlots, slotPath, limits, virtualSlots);
        if (!verdict.isAccepted()) {
            return new Result(verdict, effectiveTree);
        }
        return new Result(verdict, effectiveTree.with(AttachmentInstall.of(candidate.id(), slotPath)));
    }

    /**
     * Installs an attachment, replacing whatever already occupies the slot (and everything nested on it).
     *
     * <p>{@link #install} refuses a different occupant with {@link AttachmentVerdict#SLOT_OCCUPIED}. The customization
     * screen treats that as a swap: one request returns the old subtree and consumes the new item. Replacing is still
     * the same authority - the occupant is cleared first, then {@link #install} runs on the resulting tree - so a swap
     * cannot smuggle in an attachment the empty slot would have refused.</p>
     *
     * @param tree            the current tree
     * @param candidate       the attachment to install
     * @param hostPolicy      the policy of the host
     * @param hostSlots       the slot names the host offers
     * @param attachmentSlots the slot names the attachment's own model exposes
     * @param slotPath        the slot path to install on
     * @param limits          the limits to enforce
     * @return the verdict and the resulting tree
     */
    public static Result installReplacing(AttachmentTree tree, AttachmentDefinition candidate,
                                          AttachmentCompatibilityPolicy hostPolicy, List<String> hostSlots,
                                          List<String> attachmentSlots, String slotPath, AttachmentLimits limits) {
        return installReplacing(tree, candidate, hostPolicy, hostSlots, attachmentSlots, slotPath, limits, List.of());
    }

    /**
     * The virtual-slot-aware form of {@link #installReplacing(AttachmentTree, AttachmentDefinition,
     * AttachmentCompatibilityPolicy, List, List, String, AttachmentLimits)}.
     *
     * @param tree            the current tree
     * @param candidate       the attachment to install
     * @param hostPolicy      the policy of the host
     * @param hostSlots       every slot the host offers, connector slots and virtual ones
     * @param attachmentSlots the slot names the attachment's own model exposes, {@code null} when unknown
     * @param slotPath        the slot path to install on
     * @param limits          the limits to enforce
     * @param virtualSlots    the slots of {@code hostSlots} that are virtual, may be {@code null}
     * @return the verdict and the resulting tree
     */
    public static Result installReplacing(AttachmentTree tree, AttachmentDefinition candidate,
                                          AttachmentCompatibilityPolicy hostPolicy, List<String> hostSlots,
                                          List<String> attachmentSlots, String slotPath, AttachmentLimits limits,
                                          List<String> virtualSlots) {
        AttachmentTree effectiveTree = tree == null ? AttachmentTree.EMPTY : tree;
        if (candidate == null) {
            return new Result(AttachmentVerdict.UNKNOWN_ATTACHMENT, effectiveTree);
        }
        String path;
        try {
            path = String.join(AttachmentInstall.SEPARATOR, AttachmentInstall.parsePath(slotPath));
        } catch (IllegalArgumentException e) {
            return new Result(AttachmentVerdict.CONNECTOR_NOT_FOUND, effectiveTree);
        }
        if (path.isEmpty()) {
            return new Result(AttachmentVerdict.CONNECTOR_NOT_FOUND, effectiveTree);
        }
        AttachmentInstall existing = effectiveTree.installAt(path);
        if (existing != null && existing.attachmentId().equals(candidate.id())) {
            return new Result(AttachmentVerdict.ACCEPTED, effectiveTree);
        }
        AttachmentTree working = existing == null ? effectiveTree : effectiveTree.without(path);
        return install(working, candidate, hostPolicy, hostSlots, attachmentSlots, slotPath, limits, virtualSlots);
    }

    /**
     * Removes one attachment and everything installed on it.
     *
     * @param tree     the current tree
     * @param slotPath the slot path to clear
     * @return the verdict and the resulting tree
     */
    public static Result remove(AttachmentTree tree, String slotPath) {
        AttachmentTree effectiveTree = tree == null ? AttachmentTree.EMPTY : tree;
        String path = slotPath == null ? "" : slotPath.trim();
        if (path.isEmpty() || effectiveTree.installAt(path) == null) {
            return new Result(AttachmentVerdict.NOT_INSTALLED, effectiveTree);
        }
        return new Result(AttachmentVerdict.ACCEPTED, effectiveTree.without(path));
    }
}
