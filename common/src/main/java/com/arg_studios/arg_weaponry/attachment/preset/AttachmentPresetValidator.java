package com.arg_studios.arg_weaponry.attachment.preset;

import com.arg_studios.arg_weaponry.attachment.authority.AttachmentAuthority;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentCompatibilityPolicy;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentVerdict;
import com.arg_studios.arg_weaponry.attachment.connector.AttachmentConnectors;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentLimits;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;

import java.util.List;

/**
 * Turns a stored preset back into a tree, or refuses it - never halfway.
 *
 * <h2>Why a replay instead of trusting the stored tree</h2>
 * <p>A preset is a snapshot of a configuration that may be months old. Between the save and the load a pack can remove an
 * attachment, a weapon can lose a connector, a compatibility policy can change and a hierarchy limit can shrink. The only
 * trustworthy way to decide whether the preset still applies is to run every entry back through the same
 * {@link AttachmentAuthority} the screen and the server use, on the same live registry, and stop at the first refusal.
 * Nothing is written unless every entry is accepted, so a load can never leave a weapon half-configured.</p>
 *
 * <p>Pure apart from the registry lookups it is handed, so a headless test can drive it with the shipped pack.</p>
 */
public final class AttachmentPresetValidator {

    private AttachmentPresetValidator() {
    }

    /**
     * A preset that has been checked against the current content.
     *
     * @param verdict the decision
     * @param tree    the tree the preset restores when accepted, otherwise {@link AttachmentTree#EMPTY}
     * @param failedAt the slot path that was refused, or {@code null}
     * @param failedAttachment the attachment id that was refused, or {@code null}
     */
    public record Application(AttachmentVerdict verdict, AttachmentTree tree, String failedAt, String failedAttachment) {

        /** @return whether the preset may be applied. */
        public boolean accepted() {
            return verdict != null && verdict.isAccepted();
        }
    }

    /**
     * Replays a preset against the current content.
     *
     * @param registry  the live registry
     * @param preset    the preset to apply
     * @param policy    the weapon's compatibility policy
     * @param hostSlots the connectors the weapon actually offers
     * @param limits    the limits in force
     * @return the decision and, when accepted, the complete tree to store
     */
    public static Application apply(AttachmentRegistry registry, AttachmentPreset preset,
                                    AttachmentCompatibilityPolicy policy, List<String> hostSlots,
                                    AttachmentLimits limits) {
        return apply(registry, preset, policy, hostSlots, List.of(), limits);
    }

    /**
     * The virtual-slot-aware form of {@link #apply(AttachmentRegistry, AttachmentPreset,
     * AttachmentCompatibilityPolicy, List, AttachmentLimits)}: a preset may name a virtual slot (the magazine mount of a
     * gun with the {@code magazine_override} feature), which needs no geometry to be validated.
     *
     * @param registry     the current registry
     * @param preset       the preset to apply
     * @param policy       the weapon's compatibility policy
     * @param hostSlots    every slot the weapon host offers, connector slots and virtual ones
     * @param virtualSlots the slots of {@code hostSlots} that are virtual
     * @param limits       the limits in force
     * @return the decision and, when accepted, the complete tree to store
     */
    public static Application apply(AttachmentRegistry registry, AttachmentPreset preset,
                                    AttachmentCompatibilityPolicy policy, List<String> hostSlots,
                                    List<String> virtualSlots, AttachmentLimits limits) {
        if (preset == null) {
            return new Application(AttachmentVerdict.PRESET_UNKNOWN, AttachmentTree.EMPTY, null, null);
        }
        if (registry == null) {
            return new Application(AttachmentVerdict.UNKNOWN_ATTACHMENT, AttachmentTree.EMPTY, null, null);
        }
        AttachmentLimits effectiveLimits = limits == null ? AttachmentLimits.current() : limits;
        AttachmentTree tree = AttachmentTree.EMPTY;
        for (AttachmentInstall install : preset.installs()) {
            AttachmentDefinition definition = registry.find(install.attachmentId()).orElse(null);
            if (definition == null) {
                // The pack no longer provides it: the whole preset is refused, named precisely so the GUI can say which
                // entry is stale instead of silently dropping it.
                return new Application(AttachmentVerdict.UNKNOWN_ATTACHMENT, AttachmentTree.EMPTY, install.path(),
                        install.attachmentId().asString());
            }
            AttachmentAuthority.Result result = AttachmentAuthority.install(tree, definition, policy, hostSlots,
                    AttachmentConnectors.slots(registry, definition), install.path(), effectiveLimits, virtualSlots);
            if (!result.accepted()) {
                return new Application(result.verdict(), AttachmentTree.EMPTY, install.path(),
                        install.attachmentId().asString());
            }
            tree = result.tree();
        }
        return new Application(AttachmentVerdict.ACCEPTED, tree, null, null);
    }
}
