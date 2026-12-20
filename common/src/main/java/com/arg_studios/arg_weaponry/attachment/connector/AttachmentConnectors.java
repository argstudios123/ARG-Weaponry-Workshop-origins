package com.arg_studios.arg_weaponry.attachment.connector;

import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.pack.ContentPack;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The connectors an <em>attachment's own</em> model exposes, which is the other half of the connector rule.
 *
 * <p>A host offers a slot ({@code am_scope}); an attachment can only be mounted in it if its model has the matching
 * attachment connector ({@code ac_scope}). Without that check, an attachment a weapon names explicitly would be
 * installable on every connector of that weapon - and the renderer would then have to place it somewhere it has no mount
 * for.</p>
 *
 * <p>The slot list is cached per pack and model, because the screen evaluates every candidate on every tick. The cache is
 * dropped by {@link #clear()}, which the content reload calls together with the model cache.</p>
 */
public final class AttachmentConnectors {

    private static final Map<String, List<String>> SLOTS = new ConcurrentHashMap<>();

    private AttachmentConnectors() {
    }

    /**
     * @param registry   the current registry
     * @param definition an attachment definition, may be {@code null}
     * @return the slot names the attachment's model exposes; empty when it cannot be resolved
     */
    public static List<String> slots(AttachmentRegistry registry, AttachmentDefinition definition) {
        if (registry == null || definition == null) {
            return List.of();
        }
        if (!definition.needsConnectors()) {
            // [needs_connectors] The attachment is never mounted, so it has no connector to expose - and no model to read
            // one from. Answering here keeps the model cache from reporting geometry the content deliberately omits.
            return List.of();
        }
        ContentPack pack = registry.packOf(definition.id());
        if (pack == null || definition.model() == null) {
            return List.of();
        }
        String key = pack.id() + "|" + definition.model().asString();
        return SLOTS.computeIfAbsent(key,
                ignored -> ConnectorResolver.slotNames(ConnectorCatalog.instance().model(pack, definition.model())));
    }

    /**
     * @param registry   the current registry
     * @param definition an attachment definition
     * @param slotName   a connector slot name
     * @return whether the attachment's model exposes a connector for that slot
     */
    public static boolean mountsOn(AttachmentRegistry registry, AttachmentDefinition definition, String slotName) {
        return slotName != null && slots(registry, definition).contains(slotName);
    }

    /** Drops the cached slot lists; called on a content or resource reload. */
    public static void clear() {
        SLOTS.clear();
    }
}
