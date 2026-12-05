package com.arg_studios.arg_weaponry.attachment.hierarchy;

import com.arg_studios.arg_weaponry.weapon.ResourceId;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The immutable attachment tree of one weapon.
 *
 * <p>A tree is nothing but a set of {@link AttachmentInstall}s keyed by slot path. It answers the questions the rest of
 * the subsystem asks - what is on this connector, what is below this host, which ids are already in this chain - without
 * ever mutating itself, so it can be stored in a data component, sent to a client, compared and tested.</p>
 *
 * <p>{@link #with(AttachmentInstall)} and {@link #without(String)} return new trees. {@code without} removes the whole
 * subtree below the given path, which is what "remove an attachment and its dependent nested attachments" means.</p>
 */
public final class AttachmentTree {

    /** The tree of a weapon with nothing installed. */
    public static final AttachmentTree EMPTY = new AttachmentTree(Map.of());

    private final Map<String, AttachmentInstall> byPath;

    private AttachmentTree(Map<String, AttachmentInstall> byPath) {
        this.byPath = Map.copyOf(byPath);
    }

    /**
     * Builds a tree, resolving duplicate slot paths by keeping the first installation of each path.
     *
     * <p>Duplicates can only come from stored data that was edited by hand or written by a future build; the authority
     * never produces them. Keeping the first is deterministic and never invents an attachment.</p>
     *
     * @param installs the installations
     * @return the tree, never {@code null}
     */
    public static AttachmentTree of(Collection<AttachmentInstall> installs) {
        if (installs == null || installs.isEmpty()) {
            return EMPTY;
        }
        Map<String, AttachmentInstall> byPath = new LinkedHashMap<>();
        for (AttachmentInstall install : installs) {
            if (install != null) {
                byPath.putIfAbsent(install.path(), install);
            }
        }
        return new AttachmentTree(byPath);
    }

    /** @return every installation, ordered by depth and then by path. */
    public List<AttachmentInstall> installs() {
        List<AttachmentInstall> sorted = new ArrayList<>(byPath.values());
        sorted.sort(null);
        return List.copyOf(sorted);
    }

    /**
     * @param path a slot path
     * @return the installation at that path, or empty
     */
    public Optional<AttachmentInstall> at(String path) {
        return path == null ? Optional.empty() : Optional.ofNullable(byPath.get(path));
    }

    /**
     * @param path a slot path
     * @return the installation at that path, or {@code null}
     */
    public AttachmentInstall installAt(String path) {
        return path == null ? null : byPath.get(path);
    }

    /**
     * @param hostPath a host path; the empty string means "on the weapon"
     * @return the attachments installed directly on that host, ordered by path
     */
    public List<AttachmentInstall> childrenOf(String hostPath) {
        String host = hostPath == null ? "" : hostPath;
        List<AttachmentInstall> children = new ArrayList<>();
        for (AttachmentInstall install : byPath.values()) {
            if (install.parentPath().equals(host)) {
                children.add(install);
            }
        }
        children.sort(null);
        return List.copyOf(children);
    }

    /**
     * @param hostPath a host path
     * @return that host and everything below it, ordered by depth and path
     */
    public List<AttachmentInstall> subtree(String hostPath) {
        String host = hostPath == null ? "" : hostPath;
        List<AttachmentInstall> members = new ArrayList<>();
        for (AttachmentInstall install : byPath.values()) {
            if (install.isWithin(host)) {
                members.add(install);
            }
        }
        members.sort(null);
        return List.copyOf(members);
    }

    /**
     * @param attachmentId an attachment id
     * @return whether any installation in the tree uses that definition
     */
    public boolean contains(ResourceId attachmentId) {
        if (attachmentId == null) {
            return false;
        }
        for (AttachmentInstall install : byPath.values()) {
            if (install.attachmentId().equals(attachmentId)) {
                return true;
            }
        }
        return false;
    }

    /**
     * @param hostPath a host path
     * @return the attachment ids installed on that host or on any ancestor of it, outermost first; this is the chain a
     *         cycle check has to look at
     */
    public List<ResourceId> ancestorIds(String hostPath) {
        List<ResourceId> ids = new ArrayList<>();
        String path = hostPath == null ? "" : hostPath;
        while (!path.isEmpty()) {
            AttachmentInstall install = byPath.get(path);
            if (install != null) {
                ids.add(0, install.attachmentId());
            }
            int separator = path.lastIndexOf(AttachmentInstall.SEPARATOR);
            path = separator < 0 ? "" : path.substring(0, separator);
        }
        return List.copyOf(ids);
    }

    /**
     * @param install an installation
     * @return a tree with that installation added (or replaced, when the same slot already holds something)
     */
    public AttachmentTree with(AttachmentInstall install) {
        if (install == null) {
            return this;
        }
        Map<String, AttachmentInstall> copy = new LinkedHashMap<>(byPath);
        copy.put(install.path(), install);
        return new AttachmentTree(copy);
    }

    /**
     * Removes one installation and everything installed on it.
     *
     * @param path a slot path
     * @return the tree without that subtree; the same tree when nothing was installed there
     */
    public AttachmentTree without(String path) {
        if (path == null || !byPath.containsKey(path)) {
            return this;
        }
        Map<String, AttachmentInstall> copy = new LinkedHashMap<>(byPath);
        for (AttachmentInstall install : byPath.values()) {
            if (install.isWithin(path)) {
                copy.remove(install.path());
            }
        }
        return new AttachmentTree(copy);
    }

    /** @return how many attachments are installed, at every nesting level. */
    public int size() {
        return byPath.size();
    }

    /** @return whether nothing is installed. */
    public boolean isEmpty() {
        return byPath.isEmpty();
    }

    /** @return the deepest nesting level in use; {@code 0} when nothing is installed. */
    public int depth() {
        int deepest = 0;
        for (AttachmentInstall install : byPath.values()) {
            deepest = Math.max(deepest, install.depth());
        }
        return deepest;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof AttachmentTree tree && tree.byPath.equals(byPath);
    }

    @Override
    public int hashCode() {
        return byPath.hashCode();
    }

    @Override
    public String toString() {
        return "AttachmentTree" + installs();
    }
}
