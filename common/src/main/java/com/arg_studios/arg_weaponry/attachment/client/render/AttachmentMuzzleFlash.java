package com.arg_studios.arg_weaponry.attachment.client.render;

import com.arg_studios.arg_weaponry.attachment.connector.ConnectorCatalog;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.definition.feature.MuzzleFeature;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.persistence.AttachmentStorage;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRepository;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import com.arg_studios.arg_weaponry.weapon.muzzle.MuzzleFlashAttachment;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Random;
import java.util.function.Function;

/**
 * Which bone carries the muzzle flash of one shot, when an installed muzzle device claims one.
 *
 * <h2>Override, not duplication</h2>
 * <p>A device that declares {@code use_muzzle_flash_bone} (or {@code bones}) says that this weapon's flash belongs on
 * <em>its</em> muzzle. The names are resolved against that attachment's own model, and the winner is reported with the slot
 * path it was installed at, so the attachment walk can draw the quad in the bone's fully transformed frame - the mount, the
 * connector alignment and every authored transform above the bone included - and the weapon walk draws nothing.</p>
 *
 * <p>Every path that does not produce an attachment bone is a fallback to the weapon: no device installed, no device claiming
 * a bone, a claimed bone the attachment's model does not contain, or an install whose definition no longer resolves. The
 * weapon's own {@code muzzle_flash} configuration is never modified, so removing the device restores it on the next shot.</p>
 *
 * <p>The filtering and the random choice are {@link MuzzleFlashAttachment}'s, the same rules the weapon's own multi-bone
 * configuration uses: unusable names are dropped, one survivor is always chosen, several are chosen at random.</p>
 */
public final class AttachmentMuzzleFlash {

    private AttachmentMuzzleFlash() {
    }

    /**
     * The bone that carries one shot's flash.
     *
     * @param path the slot path of the attachment that owns the bone, or the empty string when the weapon owns it
     * @param bone the bone name, or the empty string when nothing was resolved
     */
    public record Plan(String path, String bone) {

        /** No attachment override: the weapon's own configuration applies. */
        public static final Plan NONE = new Plan("", "");

        public Plan {
            path = path == null ? "" : path;
            bone = bone == null ? "" : bone;
        }

        /** @return whether an installed attachment carries this shot's flash. */
        public boolean isAttachment() {
            return !path.isEmpty() && !bone.isEmpty();
        }
    }

    /**
     * Resolves the override of a stack that is being drawn on the client.
     *
     * @param stack  the weapon stack, may be {@code null}
     * @param random the per-shot randomness, advanced only when several bones are usable
     * @return the plan; {@link Plan#NONE} when the weapon's own configuration applies
     */
    public static Plan resolve(ItemStack stack, Random random) {
        AttachmentRegistry registry = AttachmentRepository.registry();
        return resolve(AttachmentStorage.tree(stack), registry, definition -> {
            ContentPack pack = registry.packOf(definition.id());
            return pack == null ? null : ConnectorCatalog.instance().model(pack, definition.model());
        }, random);
    }

    /**
     * Resolves the override without touching the game: the model of each candidate definition is supplied by the caller, so
     * the rule can be exercised headlessly.
     *
     * @param tree     the installed tree, may be {@code null}
     * @param registry the attachment registry, may be {@code null}
     * @param models   resolves an attachment definition to its parsed model, may return {@code null}
     * @param random   the per-shot randomness, advanced only when several bones are usable
     * @return the plan; {@link Plan#NONE} when no installed device claims a bone its model contains
     */
    public static Plan resolve(AttachmentTree tree, AttachmentRegistry registry,
                               Function<AttachmentDefinition, WeaponModel> models, Random random) {
        if (tree == null || tree.isEmpty() || registry == null || models == null) {
            return Plan.NONE;
        }
        for (AttachmentInstall install : tree.installs()) {
            AttachmentDefinition definition = registry.find(install.attachmentId()).orElse(null);
            if (definition == null) {
                // An id from a pack that is no longer installed: it claims nothing, exactly as it renders nothing.
                continue;
            }
            MuzzleFeature feature = definition.feature(MuzzleFeature.class);
            if (feature == null || feature.muzzleFlashBones().isEmpty()) {
                continue;
            }
            List<String> usable =
                    MuzzleFlashAttachment.present(feature.muzzleFlashBones(), models.apply(definition));
            if (usable.isEmpty()) {
                // The device asked for a bone its own model does not have: fall back to the weapon's configuration.
                continue;
            }
            String bone = MuzzleFlashAttachment.select(usable, random);
            if (bone != null) {
                return new Plan(install.path(), bone);
            }
        }
        return Plan.NONE;
    }
}
