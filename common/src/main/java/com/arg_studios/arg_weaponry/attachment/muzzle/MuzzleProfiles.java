package com.arg_studios.arg_weaponry.attachment.muzzle;

import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.definition.feature.AttachmentFeature;
import com.arg_studios.arg_weaponry.attachment.definition.feature.MuzzleFeature;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.persistence.AttachmentStorage;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRepository;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Resolves what the attachments on one weapon actually do to it.
 *
 * <h2>One question, two answers</h2>
 * <p>The gameplay needs two things from the installed tree: the effective {@link MuzzleProfile} (the {@code muzzles} features
 * folded together) and the <em>equipped groups</em> - every {@code attachment_tag_groups} entry of every installed
 * attachment, at every nesting depth. The second is what the weapon's conditional {@code sound} feature asks about: a
 * condition that names {@code arg_muzzle_default} is about what is <strong>fitted</strong>, not about what the weapon would
 * accept, which is why the weapon's own {@code supported_attachment_tag_groups} is never used here.</p>
 *
 * <h2>Data in, data out</h2>
 * <p>Everything is read from the stack's own component and the content registry, and nothing is cached: an installation or
 * a removal is a component write, so the very next shot already sees the new configuration. That is what makes a removed
 * suppressor stop affecting the weapon immediately, with no invalidation to forget.</p>
 *
 * <p>{@link #of(AttachmentTree, AttachmentRegistry)} and {@link #groupsOf(AttachmentTree, AttachmentRegistry)} hold no
 * Minecraft type, so both are exercised headlessly; the {@link ItemStack} overloads only read the component.</p>
 */
public final class MuzzleProfiles {

    private MuzzleProfiles() {
    }

    /**
     * @param tree     the installed tree, may be {@code null}
     * @param registry the attachment registry, may be {@code null}
     * @return the effective muzzle profile of that configuration; {@link MuzzleProfile#NONE} when nothing contributes
     */
    public static MuzzleProfile of(AttachmentTree tree, AttachmentRegistry registry) {
        List<MuzzleFeature> features = features(tree, registry);
        return features.isEmpty() ? MuzzleProfile.NONE : MuzzleProfile.of(features);
    }

    /**
     * @param stack the weapon stack, may be {@code null}
     * @return the effective muzzle profile of the attachments stored on that stack
     */
    public static MuzzleProfile of(ItemStack stack) {
        return of(AttachmentStorage.tree(stack), AttachmentRepository.registry());
    }

    /**
     * Every {@code attachment_tag_groups} entry of every installed attachment, at every depth.
     *
     * @param tree     the installed tree, may be {@code null}
     * @param registry the attachment registry, may be {@code null}
     * @return the equipped groups, in installation order; empty when nothing is installed or nothing resolves
     */
    public static Set<String> groupsOf(AttachmentTree tree, AttachmentRegistry registry) {
        if (tree == null || tree.isEmpty() || registry == null) {
            return Set.of();
        }
        Set<String> groups = new LinkedHashSet<>();
        for (AttachmentInstall install : tree.installs()) {
            AttachmentDefinition definition = registry.find(install.attachmentId()).orElse(null);
            if (definition != null) {
                groups.addAll(definition.groups());
            }
        }
        return groups.isEmpty() ? Set.of() : Set.copyOf(groups);
    }

    /**
     * @param stack the weapon stack, may be {@code null}
     * @return the groups of the attachments stored on that stack
     */
    public static Set<String> groupsOf(ItemStack stack) {
        return groupsOf(AttachmentStorage.tree(stack), AttachmentRepository.registry());
    }

    /**
     * The ids of the installed attachments, as canonical {@code namespace:path} strings.
     *
     * <p>This is what a {@code sound} feature rule written with {@code when.supports_attachments} (or
     * {@code has_attachment}, {@code does_not_supports_attachments}, ...) is compared against: the exact attachments
     * fitted to the weapon, at every nesting depth, so a pack can say "this reload sound is for the extended magazine
     * <em>or</em> the drum magazine" by naming their ids.</p>
     *
     * @param tree the installed tree, may be {@code null}
     * @return the ids of the installed attachments, in installation order; empty when nothing is installed
     */
    public static Set<String> attachmentIdsOf(AttachmentTree tree) {
        return com.arg_studios.arg_weaponry.features.conditions.AttachmentIdCondition.idsOf(tree);
    }

    /**
     * @param stack the weapon stack, may be {@code null}
     * @return the ids of the attachments stored on that stack
     */
    public static Set<String> attachmentIdsOf(ItemStack stack) {
        return attachmentIdsOf(AttachmentStorage.tree(stack));
    }

    /**
     * The fitted attachments as a condition context: their ids and their tag groups together, which is what every
     * {@code when} condition that reads attachments needs.
     *
     * @param stack the weapon stack, may be {@code null}
     * @return the context; {@code FittedAttachments.EMPTY} when nothing is fitted
     */
    public static com.arg_studios.arg_weaponry.features.conditions.FittedAttachments fittedOf(ItemStack stack) {
        return com.arg_studios.arg_weaponry.features.conditions.FittedAttachments.of(attachmentIdsOf(stack), groupsOf(stack));
    }

    /**
     * @param tree     the installed tree, may be {@code null}
     * @param registry the attachment registry, may be {@code null}
     * @return the fitted attachments as a condition context
     */
    public static com.arg_studios.arg_weaponry.features.conditions.FittedAttachments fittedOf(AttachmentTree tree, AttachmentRegistry registry) {
        return com.arg_studios.arg_weaponry.features.conditions.FittedAttachments.of(attachmentIdsOf(tree), groupsOf(tree, registry));
    }

    /**
     * @param tree     the installed tree, may be {@code null}
     * @param registry the attachment registry, may be {@code null}
     * @return the {@code muzzles} features of the installed attachments, in installation order
     */
    private static List<MuzzleFeature> features(AttachmentTree tree, AttachmentRegistry registry) {
        if (tree == null || tree.isEmpty() || registry == null) {
            return List.of();
        }
        List<MuzzleFeature> features = new ArrayList<>(2);
        for (AttachmentInstall install : tree.installs()) {
            AttachmentDefinition definition = registry.find(install.attachmentId()).orElse(null);
            if (definition == null) {
                // An id from a pack that is no longer installed: it contributes nothing, exactly as it renders nothing.
                continue;
            }
            for (AttachmentFeature feature : definition.features()) {
                if (feature instanceof MuzzleFeature muzzle && !features.contains(muzzle)) {
                    features.add(muzzle);
                }
            }
        }
        return features.isEmpty() ? List.of() : List.copyOf(features);
    }
}
