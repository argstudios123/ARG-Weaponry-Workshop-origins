package com.arg_studios.arg_weaponry.features.model_part_visibility;

import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRepository;

import java.util.LinkedHashSet;
import java.util.Set;


public final class RenderStates {

    private RenderStates() {
    }

    /**
     * @param tree      the attachments fitted to the gun being drawn, may be {@code null}
     * @param ammoCount the gun's ammunition count, or {@link RenderState#UNKNOWN_AMMO_COUNT}
     * @return the state of the gun's own model: nothing attached to another gun, but the gun's own configuration
     */
    public static RenderState ofGun(AttachmentTree tree, int ammoCount) {
        return ofGun(tree, null, ammoCount);
    }

    /**
     * The state of a gun's own model, including an attachment that is drawn but is not in the stack.
     *
     * <p>The attachment renderer draws the previewed installation of the customization screen (the ghost) exactly like a
     * fitted one, so the gun's visibility must be resolved for the configuration that is on screen: without the ghost, a
     * previewed optic would be drawn while the iron sights it replaces stayed visible. A ghost whose slot already holds
     * something is a replacement, so its id simply joins the fitted set and its tag groups count as fitted too.</p>
     *
     * @param tree      the attachments fitted to the gun being drawn, may be {@code null}
     * @param previewed the installation being previewed for this weapon, or {@code null}
     * @param ammoCount the gun's ammunition count, or {@link RenderState#UNKNOWN_AMMO_COUNT}
     * @return the state of the gun's own model, never {@code null}
     */
    public static RenderState ofGun(AttachmentTree tree, AttachmentInstall previewed, int ammoCount) {
        Set<String> ids = new LinkedHashSet<>();
        Set<String> groups = new LinkedHashSet<>();
        Set<String> categories = new LinkedHashSet<>();
        Set<String> slots = new LinkedHashSet<>();
        Set<String> paths = new LinkedHashSet<>();
        if (tree != null && !tree.isEmpty()) {
            for (AttachmentInstall install : tree.installs()) {
                collect(install, ids, groups, categories, slots, paths);
            }
        }
        if (previewed != null) {
            collect(previewed, ids, groups, categories, slots, paths);
        }
        return RenderState.onGun(ids, groups, categories, slots, paths, ammoCount);
    }

    /**
     * Adds everything one installation contributes to the condition context.
     *
     * @param install    the installation
     * @param ids        receives the attachment id
     * @param groups     receives the tag groups its definition declares
     * @param categories receives the category its definition declares
     * @param slots      receives every slot segment of its slot path
     * @param paths      receives its full slot path
     */
    private static void collect(AttachmentInstall install, Set<String> ids, Set<String> groups,
                                Set<String> categories, Set<String> slots, Set<String> paths) {
        ids.add(install.attachmentId().asString());
        slots.addAll(install.slotPath());
        paths.add(install.path());
        AttachmentDefinition definition = AttachmentRepository.registry().find(install.attachmentId())
                .orElse(null);
        if (definition == null) {
            return;
        }
        if (!definition.groups().isEmpty()) {
            groups.addAll(definition.groups());
        }
        categories.add(definition.category().id());
    }

    /**
     * @return the state of an attachment drawn on its own: nothing is fitted to it, and it has no ammunition count, so a
     *         rule that asks about {@code ammoCount} is skipped
     */
    public static RenderState standaloneItem() {
        return RenderState.STANDALONE;
    }
}
