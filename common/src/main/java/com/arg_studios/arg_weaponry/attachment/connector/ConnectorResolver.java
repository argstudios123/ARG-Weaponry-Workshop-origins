package com.arg_studios.arg_weaponry.attachment.connector;

import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;

import java.util.ArrayList;
import java.util.List;

/**
 * Finds the connectors of a parsed model.
 *
 * <p>Resolution is a plain walk of the authored hierarchy, so it is deterministic and cheap - and it is done once per
 * model, not per frame (the caller caches it, see {@code AttachmentRenderer}). Nothing here guesses a connector: a bone
 * that is not named {@code ac_<slot>} or {@code am_<slot>} is ignored.</p>
 *
 * <h2>Hosts and attachments</h2>
 * <p>A <em>host</em> is anything that carries other attachments: the weapon model, or an attachment's own model. Both
 * prefixes are accepted on a host. An <em>attachment</em> connector is the {@code ac_} one, because that is what an
 * attachment exposes to its host; a model may of course expose both (a scope with {@code ac_scope} to mount itself and
 * {@code ac_scope_accessory} to host a red dot).</p>
 */
public final class ConnectorResolver {

    private ConnectorResolver() {
    }

    /**
     * @param model a parsed model, may be {@code null}
     * @return every connector of the model, in hierarchy order, without duplicates
     */
    public static List<AttachmentConnector> connectors(WeaponModel model) {
        if (model == null) {
            return List.of();
        }
        List<AttachmentConnector> connectors = new ArrayList<>();
        for (ModelBone bone : model.bonesInOrder()) {
            AttachmentConnector connector = AttachmentConnector.parse(bone.name());
            if (connector != null) {
                connectors.add(connector);
            }
        }
        return List.copyOf(connectors);
    }

    /**
     * @param model a parsed model that hosts attachments
     * @return every connector a nested attachment can be installed on, in hierarchy order
     */
    public static List<AttachmentConnector> hostConnectors(WeaponModel model) {
        return connectors(model);
    }

    /**
     * @param model a parsed attachment model
     * @return the {@code ac_} connectors the model exposes to its host, in hierarchy order
     */
    public static List<AttachmentConnector> attachmentConnectors(WeaponModel model) {
        List<AttachmentConnector> exposed = new ArrayList<>();
        for (AttachmentConnector connector : connectors(model)) {
            if (connector.isOfficialPrefix()) {
                exposed.add(connector);
            }
        }
        return List.copyOf(exposed);
    }

    /**
     * Finds the connector a slot name refers to.
     *
     * <p>An official {@code ac_} prefix wins over a legacy {@code am_} one, so a model that declares both for the same
     * slot is mounted at the official connector and the legacy bone stays available for anything else.</p>
     *
     * @param model    the model, may be {@code null}
     * @param slotName the slot name, matched case-insensitively
     * @return the connector, or {@code null} when the model has no such slot
     */
    public static AttachmentConnector find(WeaponModel model, String slotName) {
        if (slotName == null || slotName.isBlank()) {
            return null;
        }
        String wanted = slotName.trim().toLowerCase(java.util.Locale.ROOT);
        AttachmentConnector legacy = null;
        for (AttachmentConnector connector : connectors(model)) {
            if (!connector.slotName().equals(wanted)) {
                continue;
            }
            if (connector.isOfficialPrefix()) {
                return connector;
            }
            if (legacy == null) {
                legacy = connector;
            }
        }
        return legacy;
    }

    /**
     * @param model the model, may be {@code null}
     * @return the slot names the model offers, in hierarchy order, without duplicates
     */
    public static List<String> slotNames(WeaponModel model) {
        List<String> slots = new ArrayList<>();
        for (AttachmentConnector connector : connectors(model)) {
            if (!slots.contains(connector.slotName())) {
                slots.add(connector.slotName());
            }
        }
        return List.copyOf(slots);
    }
}
