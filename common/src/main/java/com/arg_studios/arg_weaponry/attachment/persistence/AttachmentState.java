package com.arg_studios.arg_weaponry.attachment.persistence;

import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The persistent attachment state of one weapon stack.
 *
 * <p>Identical in shape to {@code WeaponState}: an immutable record with a schema integer, stored in a data component so
 * vanilla's item serialization and inventory synchronization carry it, and no client-exclusive state anywhere.</p>
 *
 * <h2>Why the list of installs instead of a nested object</h2>
 * <p>The tree is already flat - every installation is identified by its slot path - so the stored form is exactly that
 * list. A nested JSON tree would have to be re-validated on read and could not express the same attachment appearing
 * twice in different branches; a path list can, and rebuilding the {@link AttachmentTree} from it is a map insert per
 * entry.</p>
 *
 * <h2>Schema</h2>
 * <p>The persistent codec writes {@code schema} as an optional field defaulting to the <em>oldest</em> schema this build
 * reads, exactly like {@code WeaponState}: a map codec omits a value equal to its default, so state written today
 * carries no schema field and a later build can bump the current version without reinterpreting today's data.</p>
 *
 * @param schema   the schema version this state was written with
 * @param installs the installations, one per slot path
 */
public record AttachmentState(int schema, List<AttachmentInstall> installs) {

    /** The schema version written by this build. */
    public static final int CURRENT_SCHEMA = 1;

    /** The oldest schema version this build can read. */
    public static final int MINIMUM_SCHEMA = 1;

    /** The number of characters a written slot path may use. */
    public static final int MAX_PATH_LENGTH = 512;

    /** The number of characters a written attachment id may use. */
    public static final int MAX_ID_LENGTH = 255;

    public AttachmentState {
        if (schema < MINIMUM_SCHEMA || schema > CURRENT_SCHEMA) {
            throw new IllegalArgumentException("Unsupported attachment state schema " + schema + "; this build reads "
                    + MINIMUM_SCHEMA + " to " + CURRENT_SCHEMA);
        }
        installs = normalize(installs);
    }

    /** @return the state of a weapon with nothing installed. */
    public static AttachmentState empty() {
        return new AttachmentState(CURRENT_SCHEMA, List.of());
    }

    /**
     * @param tree a tree
     * @return the state that stores it
     */
    public static AttachmentState of(AttachmentTree tree) {
        AttachmentTree effective = tree == null ? AttachmentTree.EMPTY : tree;
        return new AttachmentState(CURRENT_SCHEMA, effective.installs());
    }

    /**
     * @param installs the installations, possibly declaring the same slot twice
     * @return the installations with the first claim of each slot path kept and the order preserved
     */
    private static List<AttachmentInstall> normalize(List<AttachmentInstall> installs) {
        if (installs == null || installs.isEmpty()) {
            return List.of();
        }
        Map<String, AttachmentInstall> byPath = new LinkedHashMap<>();
        for (AttachmentInstall install : installs) {
            if (install != null) {
                byPath.putIfAbsent(install.path(), install);
            }
        }
        return List.copyOf(new ArrayList<>(byPath.values()));
    }

    /** @return the tree this state describes. */
    public AttachmentTree tree() {
        return AttachmentTree.of(installs);
    }

    /**
     * @param tree a tree
     * @return this state's schema with that tree's installations
     */
    public AttachmentState withTree(AttachmentTree tree) {
        return new AttachmentState(schema, tree == null ? List.of() : tree.installs());
    }

    /** @return whether nothing is installed. */
    public boolean isEmpty() {
        return installs.isEmpty();
    }

    /** @return how many attachments are installed. */
    public int size() {
        return installs.size();
    }
}
