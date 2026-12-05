package com.arg_studios.arg_weaponry.attachment.weapon;

import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentCompatibilityPolicy;
import com.arg_studios.arg_weaponry.attachment.group.AttachmentGroups;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

/**
 * The attachment configuration of one weapon, read from the weapon's own document.
 *
 * <h2>Why the raw document</h2>
 * <p>{@code WeaponDefinition} already keeps the authored JSON in {@link WeaponDefinition#source()}, and the four
 * attachment properties below exist in shipped content but are not typed fields. Reading them here - instead of adding
 * fields and parser branches to the weapon schema - keeps the attachment subsystem on its own side of the boundary: the
 * weapon record, its parser and its codecs are untouched, and an attachment-only change can never break a weapon
 * definition.</p>
 *
 * <h2>Properties</h2>
 * <ul>
 *   <li>{@code supported_attachments} and {@code supported_attachment_tag_groups} - the compatibility policy the
 *   authority enforces;</li>
 *   <li>{@code default_attachments} and {@code default_attachment_tag_groups} - the attachments a weapon ships with. They
 *   are applied once per stack by {@code AttachmentDefaults}, from the weapon item's own server-side tick, and never over
 *   a configuration the player already has.</li>
 * </ul>
 *
 * @param policy             the compatibility policy
 * @param defaultAttachments the attachment ids the weapon ships with, as written
 * @param defaultGroups      the attachment groups the weapon ships with, as written
 */
public record WeaponAttachmentCompatibility(AttachmentCompatibilityPolicy policy, List<String> defaultAttachments,
                                            List<String> defaultGroups) {

    /** The property naming explicitly supported attachment ids. */
    public static final String SUPPORTED_ATTACHMENTS = "supported_attachments";

    /** The property naming explicitly supported groups. */
    public static final String SUPPORTED_GROUPS = "supported_attachment_tag_groups";

    /** The property naming the attachments a weapon ships with. */
    public static final String DEFAULT_ATTACHMENTS = "default_attachments";

    /** The property naming the groups a weapon ships with. */
    public static final String DEFAULT_GROUPS = "default_attachment_tag_groups";

    public WeaponAttachmentCompatibility {
        defaultAttachments = List.copyOf(defaultAttachments);
        defaultGroups = List.copyOf(defaultGroups);
    }

    /** @return the configuration of a weapon that declares nothing, i.e. a permissive host. */
    public static WeaponAttachmentCompatibility permissive() {
        return new WeaponAttachmentCompatibility(AttachmentCompatibilityPolicy.permissive(), List.of(), List.of());
    }

    /**
     * @param definition a weapon definition, may be {@code null}
     * @return the weapon's attachment configuration; permissive when the definition or its document is missing
     */
    public static WeaponAttachmentCompatibility of(WeaponDefinition definition) {
        return definition == null ? permissive() : of(definition.source());
    }

    /**
     * @param document a weapon document, may be {@code null}
     * @return the attachment configuration described by the document
     */
    public static WeaponAttachmentCompatibility of(JsonObject document) {
        if (document == null) {
            return permissive();
        }
        List<String> supportedIds = strings(document, SUPPORTED_ATTACHMENTS);
        List<String> supportedGroups = AttachmentGroups.parseAll(strings(document, SUPPORTED_GROUPS), null);
        return new WeaponAttachmentCompatibility(
                AttachmentCompatibilityPolicy.of(supportedIds, supportedGroups),
                strings(document, DEFAULT_ATTACHMENTS),
                AttachmentGroups.parseAll(strings(document, DEFAULT_GROUPS), null));
    }

    /**
     * Reads a string array without complaining: the weapon parser owns reporting for the weapon document, and a
     * malformed array here simply yields no entries.
     *
     * @param document the weapon document
     * @param property the property name
     * @return the strings it declares, in order
     */
    private static List<String> strings(JsonObject document, String property) {
        JsonElement element = document.get(property);
        if (element == null || !element.isJsonArray()) {
            return List.of();
        }
        JsonArray array = element.getAsJsonArray();
        List<String> values = new ArrayList<>(array.size());
        for (JsonElement entry : array) {
            if (entry.isJsonPrimitive() && entry.getAsJsonPrimitive().isString()) {
                values.add(entry.getAsString().trim());
            }
        }
        return List.copyOf(values);
    }
}
