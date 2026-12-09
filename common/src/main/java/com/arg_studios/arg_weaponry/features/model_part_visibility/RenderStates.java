package com.arg_studios.arg_weaponry.features.model_part_visibility;

import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.muzzle.MuzzleProfiles;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRepository;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Builds the {@link RenderState} of one draw from the configuration that draw belongs to.
 *
 * <p>This is the only place that turns a fitted attachment tree into the two things a rule can ask about - the ids that
 * are fitted, the tag groups they declare - plus the ammunition count the draw sees. The renderers call it once per draw
 * and hand the result to every bone, so the stack and the definitions are read once instead of once per bone.</p>
 *
 * <h2>One source of truth for the tag groups</h2>
 * <p>The groups come from {@link MuzzleProfiles#groupsOf(AttachmentTree, com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry)},
 * which is the very method the weapon's {@code sound} feature asks for its {@code supports_attachment_tag_groups}
 * condition. A visibility rule and a firing-sound rule therefore always agree about what is fitted.</p>
 *
 * <p>The state is rebuilt on every draw from the stack's own component, so fitting or removing an optic in the
 * customization screen is visible on the next frame - there is no cache to invalidate.</p>
 */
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
        if (tree == null || tree.isEmpty()) {
            if (previewed == null) {
                return RenderState.onGun(Set.of(), Set.of(), ammoCount);
            }
            Set<String> ids = new LinkedHashSet<>();
            ids.add(previewed.attachmentId().asString());
            return RenderState.onGun(ids, groupsOf(previewed), ammoCount);
        }
        Set<String> ids = new LinkedHashSet<>();
        for (AttachmentInstall install : tree.installs()) {
            ids.add(install.attachmentId().asString());
        }
        Set<String> groups = new LinkedHashSet<>(MuzzleProfiles.groupsOf(tree, AttachmentRepository.registry()));
        if (previewed != null) {
            ids.add(previewed.attachmentId().asString());
            groups.addAll(groupsOf(previewed));
        }
        return RenderState.onGun(ids, groups, ammoCount);
    }

    /**
     * @param install an installation that is not in a tree
     * @return the tag groups its definition declares; empty when the definition does not resolve
     */
    private static Set<String> groupsOf(AttachmentInstall install) {
        AttachmentDefinition definition = AttachmentRepository.registry().find(install.attachmentId())
                .orElse(null);
        return definition == null || definition.groups().isEmpty() ? Set.of()
                : Set.copyOf(definition.groups());
    }

    /**
     * @return the state of an attachment drawn on its own: nothing is fitted to it, and it has no ammunition count, so a
     *         rule that asks about {@code ammoCount} is skipped
     */
    public static RenderState standaloneItem() {
        return RenderState.STANDALONE;
    }
}
