package com.arg_studios.arg_weaponry.features.sounds;

import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.persistence.AttachmentStorage;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRepository;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * The one Minecraft-facing read of the {@code sound} feature: which rules the stack in hand contributes right now.
 *
 * <p>The precedence itself lives in the pure {@link SoundOverrides}; this class only turns a stack's installed tree into
 * the attachment definitions that feed it, exactly like {@code MuzzleProfiles} does for the muzzle profile and the
 * equipped groups. Keeping the {@code ItemStack} out of {@link SoundOverrides} is what lets the whole precedence matrix
 * be asserted headlessly.</p>
 *
 * <p>Nothing is cached: an installation or a removal is a component write, so the next sound already sees the new
 * configuration.</p>
 */
public final class EquippedSoundRules {

    private EquippedSoundRules() {
    }

    /**
     * @param stack      the weapon stack whose installed tree is read, may be {@code null} or empty
     * @param definition the weapon being played, may be {@code null}
     * @return the sound rules of the weapon and its fitted attachments, never {@code null}
     */
    public static SoundOverrides of(ItemStack stack, WeaponDefinition definition) {
        return SoundOverrides.of(definition, installed(AttachmentStorage.tree(stack)));
    }

    /**
     * @param tree the installed tree, may be {@code null}
     * @return the definitions of the installed attachments, in installation order
     */
    private static List<AttachmentDefinition> installed(AttachmentTree tree) {
        if (tree == null || tree.isEmpty()) {
            return List.of();
        }
        AttachmentRegistry registry = AttachmentRepository.registry();
        if (registry == null) {
            return List.of();
        }
        List<AttachmentDefinition> definitions = new ArrayList<>();
        for (AttachmentInstall install : tree.installs()) {
            registry.find(install.attachmentId()).ifPresent(definitions::add);
        }
        return definitions;
    }
}
