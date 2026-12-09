package com.arg_studios.arg_weaponry.features.model_part_visibility;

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
        if (tree == null || tree.isEmpty()) {
            return RenderState.onGun(Set.of(), Set.of(), ammoCount);
        }
        Set<String> ids = new LinkedHashSet<>();
        for (AttachmentInstall install : tree.installs()) {
            ids.add(install.attachmentId().asString());
        }
        Set<String> groups = MuzzleProfiles.groupsOf(tree, AttachmentRepository.registry());
        return RenderState.onGun(ids, groups, ammoCount);
    }

    /**
     * @return the state of an attachment drawn on its own: nothing is fitted to it, and it has no ammunition count, so a
     *         rule that asks about {@code ammoCount} is skipped
     */
    public static RenderState standaloneItem() {
        return RenderState.STANDALONE;
    }
}
