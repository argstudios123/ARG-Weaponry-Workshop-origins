package com.arg_studios.arg_weaponry.attachment.compatibility;

import com.arg_studios.arg_weaponry.attachment.category.AttachmentCategory;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The slots a host offers <em>without</em> a connector bone, decided entirely by the content.
 *
 * <h2>The flag is the source of truth</h2>
 * <p>An attachment whose definition declares {@code "needs_connectors": false} has no geometry: it is never mounted, it
 * exposes no {@code ac_} bone and the host needs no {@code am_} bone for it. It exists only as a tree entry that other
 * features react to (a {@code magazine_override} reads it to swap a magazine bone, change the capacity and pick its
 * animations). Such an attachment can still be installed, so the customization screen has to offer somewhere to install it
 * - and that somewhere cannot come from the model, because no bone exists.</p>
 *
 * <p>So a host gets <strong>one virtual slot per category</strong> that has at least one connector-less attachment the host
 * <em>names</em> - through {@code supported_attachment_tag_groups} or {@code supported_attachments}. The slot is named after
 * the category - {@code magazines} today - which is what lets the screen label it and draw its icon from the pack's own
 * category declaration, and what the authority uses to keep everything else out.</p>
 *
 * <h2>Why "names", and not "would accept"</h2>
 * <p>A weapon that declares no attachment policy at all accepts everything, so "the host would accept it" would silently
 * grow a new slot on every such weapon - which is exactly what must not happen: a gun that never opted into a connector-less
 * attachment keeps the menu it had. A virtual slot is therefore always <em>declared</em> by the content, by naming the
 * attachment or one of its groups.</p>
 *
 * <h2>What this class deliberately does not do</h2>
 * <ul>
 *   <li>It never looks at a gun id, at a feature name or at who is asking: a pack that drops the flag on an attachment
 *   gets a slot for its category, and a pack that does not gets nothing.</li>
 *   <li>It never duplicates a slot the model already exposes. A model that really declares a {@code magazines} connector
 *   keeps it, with its stricter rule (the attachment must mount on it), and the menu shows the slot once.</li>
 * </ul>
 *
 * <p>Pure: a registry, a policy and the model's slot names in, a list of names out. The server and the screen both read the
 * result through {@code AttachmentHost}, so the two sides cannot disagree.</p>
 */
public final class VirtualSlots {

    private VirtualSlots() {
    }

    /**
     * @param registry   the loaded attachments, may be {@code null}
     * @param policy     the host's compatibility policy, may be {@code null} (read as permissive, which names nothing and
     *                   therefore adds no slot)
     * @param modelSlots the slot names the host's model exposes, may be {@code null}
     * @return the virtual slot names, one per category, in registry order; empty when nothing is connector-less
     */
    public static List<String> forHost(AttachmentRegistry registry, AttachmentCompatibilityPolicy policy,
                                       List<String> modelSlots) {
        if (registry == null) {
            return List.of();
        }
        AttachmentCompatibilityPolicy effective =
                policy == null ? AttachmentCompatibilityPolicy.permissive() : policy;
        Set<String> slots = new LinkedHashSet<>();
        for (AttachmentDefinition definition : registry.all()) {
            if (definition.needsConnectors()) {
                // It is mounted on a bone, so it needs a connector like every attachment always did.
                continue;
            }
            AttachmentCategory category = definition.category();
            if (category == null || category.id().isBlank()) {
                continue;
            }
            String slot = category.id().trim();
            if (containsIgnoreCase(modelSlots, slot)) {
                // The real connector keeps its own rules; a virtual copy would let an unmountable attachment in.
                continue;
            }
            // The gun has to name it (or one of its groups). A weapon with no policy names nothing, so its menu stays
            // exactly what it was - which is the guarantee that keeps every other gun untouched.
            if (!effective.allowsExplicitly(definition)) {
                continue;
            }
            slots.add(slot);
        }
        return slots.isEmpty() ? List.of() : List.copyOf(slots);
    }

    /**
     * @param virtualSlots the virtual slots of a host, may be {@code null}
     * @param slotName     a slot name, may be {@code null}
     * @return whether that slot is one of the host's virtual slots
     */
    public static boolean offers(List<String> virtualSlots, String slotName) {
        if (virtualSlots == null || virtualSlots.isEmpty() || slotName == null) {
            return false;
        }
        String trimmed = slotName.trim();
        for (String virtual : virtualSlots) {
            if (virtual != null && virtual.equalsIgnoreCase(trimmed)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsIgnoreCase(List<String> slots, String name) {
        if (slots == null || slots.isEmpty()) {
            return false;
        }
        for (String slot : slots) {
            if (slot != null && slot.equalsIgnoreCase(name)) {
                return true;
            }
        }
        return false;
    }
}
