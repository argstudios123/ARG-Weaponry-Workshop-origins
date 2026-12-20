package com.arg_studios.arg_weaponry.attachment.weapon;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.attachment.authority.AttachmentAuthority;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentHost;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentVerdict;
import com.arg_studios.arg_weaponry.attachment.compatibility.VirtualSlots;
import com.arg_studios.arg_weaponry.attachment.connector.AttachmentConnectors;
import com.arg_studios.arg_weaponry.attachment.networking.AttachmentHosts;
import com.arg_studios.arg_weaponry.attachment.connector.HostModelResolution;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentLimits;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.persistence.AttachmentStorage;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRepository;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;


public final class AttachmentDefaults {

    /** Diagnostics already reported, so a broken default cannot flood the log every tick. */
    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    private AttachmentDefaults() {
    }

    /**
     * Seeds one stack if the weapon declares defaults and the stack has never been seeded.
     *
     * @param stack      the weapon stack, may be {@code null}
     * @param pack       the pack the weapon came from, may be {@code null}
     * @param definition the weapon definition, may be {@code null}
     * @return the number of attachments that were installed
     */
    public static int seed(ItemStack stack, ContentPack pack, WeaponDefinition definition) {
        if (stack == null || stack.isEmpty() || definition == null || pack == null) {
            return 0;
        }
        WeaponAttachmentCompatibility configuration = WeaponAttachmentCompatibility.of(definition);
        if (configuration.defaultAttachments().isEmpty() && configuration.defaultGroups().isEmpty()) {
            return 0;
        }
        if (AttachmentStorage.isSeeded(stack)) {
            return 0;
        }
        // Marked before anything else: the marker means "the server has decided this stack's starting configuration", so a
        // pack that declares defaults it cannot resolve cannot retry on every tick.
        AttachmentStorage.markSeeded(stack);
        if (!AttachmentStorage.tree(stack).isEmpty()) {
            // The player (or a preset) already configured this stack: keep it.
            return 0;
        }

        AttachmentRegistry registry = AttachmentRepository.registry();
        List<String> ids = expand(configuration, registry);
        if (ids.isEmpty()) {
            reportOnce("empty|" + definition.authoritativeId(), "The weapon '" + definition.name() + "' declares default"
                    + " attachments but none of them resolve to a loaded definition");
            return 0;
        }
        AttachmentHosts.clear();
        HostModelResolution resolution = AttachmentHosts.status(pack, definition);
        // [needs_connectors] The host, not the raw model resolution: a weapon that offers a virtual slot can carry a
        // connector-less default even though no bone hosts it, and a weapon with none keeps the old behaviour.
        AttachmentHost host = AttachmentHosts.weapon(pack, definition);
        if (!host.hasSlots()) {
            reportOnce("host|" + definition.authoritativeId(), "The default attachments of '" + definition.name()
                    + "' were not applied: " + resolution.describeFailure(definition.name()));
            return 0;
        }

        AttachmentTree tree = AttachmentTree.EMPTY;
        int installed = 0;
        for (String id : ids) {
            AttachmentDefinition attachment = registry.find(id).orElse(null);
            if (attachment == null) {
                reportOnce("missing|" + definition.authoritativeId() + "|" + id, "The default attachment '" + id + "' of '"
                        + definition.name() + "' is not provided by any content pack and is skipped");
                continue;
            }
            String slot = slotFor(registry, attachment, host.virtualSlots());
            if (slot == null) {
                reportOnce("noconnector|" + id, "The default attachment '" + id + "' of '" + definition.name()
                        + "' is skipped: it " + (attachment.needsConnectors()
                        ? "exposes no attachment connector"
                        : "needs no connector and this weapon offers no virtual '"
                        + (attachment.category() == null ? "?" : attachment.category().id()) + "' slot"));
                continue;
            }
            AttachmentAuthority.Result result = AttachmentAuthority.install(tree, attachment,
                    configuration.policy(), host.allSlots(), AttachmentConnectors.slots(registry, attachment), slot,
                    AttachmentLimits.current(), host.virtualSlots());
            if (!result.accepted()) {
                reportOnce("refused|" + definition.authoritativeId() + "|" + id + "|" + slot, "The default attachment '" + id
                        + "' of '" + definition.name() + "' was refused at '" + slot + "': "
                        + verdictDescription(result.verdict()));
                continue;
            }
            tree = result.tree();
            ItemStack stored = com.arg_studios.arg_weaponry.attachment.inventory.AttachmentItemTransfer
                    .createDefault(attachment);
            if (!stored.isEmpty()) {
                com.arg_studios.arg_weaponry.attachment.inventory.AttachmentItemTransfer.store(stack, slot, stored);
            }
            installed++;
        }
        if (installed > 0) {
            AttachmentStorage.setTree(stack, tree);
            Constants.LOG.info("[ARG] Applied {} default attachment(s) to '{}'", installed, definition.name());
        }
        return installed;
    }

    /**
     * @param configuration a weapon's attachment configuration
     * @param registry the live registry, used to expand the declared groups
     * @return the explicit ids followed by every member of the declared groups, without duplicates
     */
    public static List<String> expand(WeaponAttachmentCompatibility configuration, AttachmentRegistry registry) {
        Set<String> ids = new LinkedHashSet<>(configuration.defaultAttachments());
        if (!configuration.defaultGroups().isEmpty()) {
            for (AttachmentDefinition definition : registry.all()) {
                for (String group : definition.groups()) {
                    if (configuration.defaultGroups().contains(group)) {
                        ids.add(definition.idString());
                        break;
                    }
                }
            }
        }
        return new ArrayList<>(ids);
    }

    /**
     * @param registry   the registry
     * @param attachment an attachment definition
     * @return the slot name of its first connector, or {@code null} when it exposes none
     */
    public static String firstConnectorSlot(AttachmentRegistry registry, AttachmentDefinition attachment) {
        List<String> slots = AttachmentConnectors.slots(registry, attachment);
        return slots.isEmpty() ? null : slots.get(0);
    }

    /**
     * The slot a default attachment belongs on.
     *
     * <p>An attachment that needs no connector is never mounted, so it has no connector of its own to name a slot with: it
     * belongs in the virtual slot its category owns - and only when this weapon really offers that slot, which the host
     * decides from the content and never assumes here.</p>
     *
     * @param registry     the live registry
     * @param attachment   the default attachment, may be {@code null}
     * @param virtualSlots the virtual slots the weapon host offers, may be {@code null}
     * @return the slot name, or {@code null} when this weapon cannot carry that attachment
     */
    public static String slotFor(AttachmentRegistry registry, AttachmentDefinition attachment,
                                 List<String> virtualSlots) {
        if (attachment == null) {
            return null;
        }
        if (attachment.needsConnectors()) {
            return firstConnectorSlot(registry, attachment);
        }
        String category = attachment.category() == null ? null : attachment.category().id();
        if (category == null || category.isBlank()) {
            return null;
        }
        return VirtualSlots.offers(virtualSlots, category) ? category.trim() : null;
    }

    private static String verdictDescription(AttachmentVerdict verdict) {
        return verdict == null ? "refused" : verdict.description();
    }

    private static void reportOnce(String key, String message) {
        if (REPORTED.add(key)) {
            Constants.LOG.warn("[ARG] {}", message);
        }
    }

    /** Forgets the reported defaults; called on a content reload. */
    public static void invalidate() {
        REPORTED.clear();
    }
}
