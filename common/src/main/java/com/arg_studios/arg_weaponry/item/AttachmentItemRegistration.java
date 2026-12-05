package com.arg_studios.arg_weaponry.item;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.item.AttachmentItemIds;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRepository;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Registers one Minecraft item per loaded attachment definition.
 *
 * <p>Identical in shape to {@code AmmunitionRegistration}, and called from the same registry pass: by then
 * {@code ArgWeaponry.init()} has already parsed the attachment definitions out of the content packs, so the item registry is
 * still writable and the ids are known. Nothing is registered later, so no frozen-registry violation is possible.</p>
 *
 * <h2>Why content-pack parsing and item registration are two passes</h2>
 * <p>Attachment definitions are JSON discovered at runtime, but a Minecraft item is a registry entry whose id set is fixed
 * before the registries freeze. Those two facts are reconciled here rather than by registering items lazily: content is
 * discovered during initialisation (Fabric's {@code onInitialize}, NeoForge's mod constructor), and the item pass runs at
 * each loader's documented registration point afterwards against that already-complete list. That is why a content pack
 * can add an attachment without touching code, and why nothing attempts a registry write after the item registry closes.
 * A definition loaded later - a resource reload - keeps its existing item; the schema has no per-item data that could
 * change.</p>
 *
 * <p>Every refusal names its reason: a definition with no usable id, an id in a namespace its pack does not provide, and an
 * id another item already owns are reported and skipped, and the existing item is never overwritten.</p>
 */
public final class AttachmentItemRegistration {

    private static final List<RegisteredAttachment> REGISTERED = new ArrayList<>();

    private static boolean itemsRegistered;

    private AttachmentItemRegistration() {
    }

    /**
     * @param pack       the owning content pack
     * @param definition the parsed definition
     * @param itemId     the Minecraft item id, the definition's own id
     * @param item       the registered item
     */
    public record RegisteredAttachment(ContentPack pack, AttachmentDefinition definition, Identifier itemId, Item item) {
    }

    /**
     * Registers one item per loaded attachment definition. Safe to call more than once; only the first call registers.
     *
     * @param report the report to collect diagnostics in
     */
    public static void registerItems(ValidationReport report) {
        if (itemsRegistered) {
            return;
        }
        itemsRegistered = true;
        AttachmentRegistryFacade facade = new AttachmentRegistryFacade();

        for (AttachmentDefinition definition : facade.definitions()) {
            ContentPack pack = facade.packOf(definition);
            String source = definition.fileIdentity() == null ? "attachment" : definition.fileIdentity().toString();
            if (pack == null) {
                report.error("attachment", source, "The attachment '" + definition.idString() + "' has no owning content"
                        + " pack, so no item was registered for it");
                continue;
            }
            ResourceId id = AttachmentItemIds.itemIdFor(definition);
            Identifier itemId = id == null ? null : Identifier.fromNamespaceAndPath(id.namespace(), id.path());
            boolean namespaceProvided = itemId != null && pack.providesNamespace(itemId.getNamespace());
            boolean alreadyRegistered = itemId != null && BuiltInRegistries.ITEM.containsKey(itemId);
            switch (AttachmentItemIds.decide(definition, namespaceProvided, alreadyRegistered)) {
                case INVALID -> {
                    report.error(pack.id(), source, "The attachment definition has no usable id, so no item was"
                            + " registered for it");
                    continue;
                }
                case WRONG_NAMESPACE -> {
                    report.error(pack.id(), source, "The attachment id '" + definition.idString() + "' uses namespace"
                            + " '" + itemId.getNamespace() + "', which this content pack does not provide; no item was"
                            + " registered for it");
                    continue;
                }
                case DUPLICATE -> {
                    report.error(pack.id(), source, "The Minecraft item id '" + itemId + "' is already registered; this"
                            + " attachment was skipped and nothing was overwritten");
                    continue;
                }
                case REGISTER -> register(pack, definition, itemId, source, report);
            }
        }

        Constants.LOG.info("[ARG] Registered {} attachment item(s) for {} definition(s)", REGISTERED.size(),
                facade.definitions().size());
    }

    private static void register(ContentPack pack, AttachmentDefinition definition, Identifier itemId, String source,
                                 ValidationReport report) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, itemId);
        Item item;
        try {
            item = new AttachmentItem(pack, definition,
                    new Item.Properties().setId(key).stacksTo(AttachmentItem.DEFAULT_STACK_SIZE));
            Registry.register(BuiltInRegistries.ITEM, key, item);
        } catch (RuntimeException e) {
            report.error(pack.id(), source, "Failed to register the attachment item '" + itemId + "': " + e.getMessage());
            return;
        }
        REGISTERED.add(new RegisteredAttachment(pack, definition, itemId, item));
        // One line per item, so "is the Reflex Sight a real item?" is answered by the log instead of by guesswork.
        Constants.LOG.info("[ARG] Registered attachment item '{}' for the definition '{}' of pack '{}'", itemId,
                definition.idString(), pack.id());
    }

    /** @return the registered attachment items, in registration order. */
    public static List<RegisteredAttachment> registeredAttachments() {
        return List.copyOf(REGISTERED);
    }

    /**
     * @param itemId an item id, may be {@code null}
     * @return the registered attachment for that item, or {@code null}
     */
    public static RegisteredAttachment byItemId(Identifier itemId) {
        if (itemId == null) {
            return null;
        }
        for (RegisteredAttachment registered : REGISTERED) {
            if (registered.itemId().equals(itemId)) {
                return registered;
            }
        }
        return null;
    }

    /**
     * @param attachmentId an attachment id, may be {@code null}
     * @return the item registered for that attachment, or {@code null} when none is
     */
    public static Item itemFor(ResourceId attachmentId) {
        if (attachmentId == null) {
            return null;
        }
        for (RegisteredAttachment registered : REGISTERED) {
            ResourceId id = registered.definition().id();
            if (id != null && id.equals(attachmentId)) {
                return registered.item();
            }
        }
        return null;
    }

    /**
     * @param packId a content pack id
     * @return the registered attachment items of that pack, sorted by item id for a deterministic tab order
     */
    public static List<Item> itemsOf(String packId) {
        return REGISTERED.stream()
                .filter(registered -> registered.pack().id().equals(packId))
                .sorted(Comparator.comparing(registered -> registered.itemId().toString()))
                .map(RegisteredAttachment::item)
                .toList();
    }

    /** {@link AttachmentRepository} access kept in one place, so the registration reads one snapshot. */
    private record AttachmentRegistryFacade(List<AttachmentDefinition> definitions) {

        private AttachmentRegistryFacade() {
            this(List.copyOf(AttachmentRepository.registry().all()));
        }

        private ContentPack packOf(AttachmentDefinition definition) {
            return definition == null ? null : AttachmentRepository.registry().packOf(definition.id());
        }
    }
}
