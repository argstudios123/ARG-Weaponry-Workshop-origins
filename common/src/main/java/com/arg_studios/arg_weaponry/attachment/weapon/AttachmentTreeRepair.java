package com.arg_studios.arg_weaponry.attachment.weapon;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.persistence.AttachmentState;
import com.arg_studios.arg_weaponry.attachment.persistence.AttachmentStorage;
import net.minecraft.world.item.ItemStack;

/**
 * Drops installations a weapon tree can never legally hold, once, when the server sees them.
 *
 * <p>The slot rule - a host's own mating connector cannot carry another attachment - is enforced for every new
 * installation by {@code AttachmentAuthority}. A tree written <em>before</em> that rule existed can still contain the
 * duplicate it allowed (a second optic nested in the first optic's mount), and no code path would ever remove it: the
 * install resolves, so it renders, and the player would keep seeing two scopes stacked on one rail.</p>
 *
 * <p>This class is the migration for those trees. It runs on the server from the weapon's inventory tick, only looks at
 * multi-entry trees, and removes nothing but structurally impossible paths:</p>
 * <ul>
 *   <li>a nested install whose host is not in the tree (an orphan), and</li>
 *   <li>a nested install that targets the very connector its host is mounted with.</li>
 * </ul>
 * <p>It deliberately does <strong>not</strong> drop an install whose definition no longer loads: that install is kept so a
 * re-added pack restores it, which is the documented behaviour of every other read path.</p>
 */
public final class AttachmentTreeRepair {

    /**
     * One installation the repair removed.
     *
     * @param install the installation that was dropped
     * @param reason  why it can never be valid
     */
    public record Removed(AttachmentInstall install, String reason) {
    }

    /**
     * The outcome of a repair.
     *
     * @param tree    the tree after the repair; the input tree when nothing changed
     * @param removed what was dropped, in path order
     */
    public record Repair(AttachmentTree tree, java.util.List<Removed> removed) {

        /** @return whether anything was dropped. */
        public boolean changed() {
            return !removed.isEmpty();
        }
    }

    private AttachmentTreeRepair() {
    }

    /**
     * Repairs one stack's tree if it contains a structurally impossible installation.
     *
     * @param stack the weapon stack, may be {@code null}
     * @return whether the tree was rewritten
     */
    public static boolean repairStack(ItemStack stack) {
        AttachmentState state = AttachmentStorage.state(stack);
        if (state.isEmpty()) {
            return false;
        }
        if (state.size() == 1 && state.installs().get(0).depth() <= 1) {
            // A single, weapon-level installation is always structurally valid; the common case never builds a tree.
            return false;
        }
        Repair repair = repair(state.tree());
        if (!repair.changed()) {
            return false;
        }
        AttachmentStorage.setTree(stack, repair.tree());
        for (Removed removed : repair.removed()) {
            Constants.LOG.info("[ARG] Removed the attachment '{}' at '{}' from a weapon because {}; the slot is free"
                            + " again", removed.install().attachmentId(), removed.install().path(), removed.reason());
        }
        return true;
    }

    /**
     * The pure form of the repair, so the rule can be asserted without a game.
     *
     * @param tree the tree to check, may be {@code null}
     * @return the repaired tree and what was dropped; the input tree when nothing changed
     */
    public static Repair repair(AttachmentTree tree) {
        AttachmentTree effective = tree == null ? AttachmentTree.EMPTY : tree;
        AttachmentTree repaired = effective;
        java.util.List<Removed> removed = new java.util.ArrayList<>();
        // Installs are ordered by depth, so a host is always visited before anything nested in it.
        for (AttachmentInstall install : effective.installs()) {
            if (repaired.installAt(install.path()) == null) {
                // Already dropped with its host.
                continue;
            }
            if (install.depth() <= 1) {
                continue;
            }
            AttachmentInstall host = repaired.installAt(install.parentPath());
            if (host == null) {
                removed.add(new Removed(install, "its host is not installed"));
                repaired = repaired.without(install.path());
                continue;
            }
            if (host.slot().equals(install.slot())) {
                removed.add(new Removed(install,
                        "it is mounted on the connector its host is mounted with"));
                repaired = repaired.without(install.path());
            }
        }
        return new Repair(repaired, java.util.List.copyOf(removed));
    }
}
