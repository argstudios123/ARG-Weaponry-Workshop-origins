package com.arg_studios.arg_weaponry.attachment.definition;

import com.arg_studios.arg_weaponry.attachment.AttachmentType;
import com.arg_studios.arg_weaponry.attachment.category.AttachmentCategory;
import com.arg_studios.arg_weaponry.attachment.definition.feature.AimingFeature;
import com.arg_studios.arg_weaponry.attachment.definition.feature.AttachmentFeature;
import com.arg_studios.arg_weaponry.attachment.definition.feature.BoneOverlayFeature;
import com.arg_studios.arg_weaponry.attachment.definition.feature.ScopeViewFeature;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.google.gson.JsonObject;

import java.util.List;
import java.util.Set;

/**
 * One parsed attachment definition.
 *
 * <p>This is the whole content contract of an attachment: its identity, its logical category and groups, its optional
 * model and texture, its nested-host policy and its {@code advanced_features}. It holds no runtime state and never
 * touches a player, a stack, a renderer or a registry, so it can be parsed, compared and tested without a game.</p>
 *
 * <h2>Two identities</h2>
 * <ul>
 *   <li>{@link #fileIdentity()} is derived from the file the definition was read from
 *   ({@code <namespace>:attachments/<folder>/<file>}). It is always present, so a definition whose own id is missing or
 *   unreadable still has an unambiguous identity in diagnostics.</li>
 *   <li>{@link #id()} is the authoritative {@code attachment_id}. Installed attachments are stored by this id, so it is
 *   what nesting, compatibility and persistence compare.</li>
 * </ul>
 *
 * @param fileIdentity            the identity derived from the definition file
 * @param id                      the authoritative attachment id
 * @param name                    the {@code attachment_name}
 * @param type                    the declared type
 * @param category                the logical category
 * @param groups                  the attachment groups, without duplicates
 * @param needsConnectors         the {@code needs_connectors} flag: {@code true} (the default) means the attachment is
 *                                mounted on a connector bone and therefore has to expose one of its own; {@code false}
 *                                means it has no geometry at all - it is never mounted and lives only as a tree entry that
 *                                other features react to, which is what gives a host a virtual slot for its category
 * @param features                the parsed {@code advanced_features}, in declaration order
 * @param model                   the geometry resource, never {@code null} (defaulted from the file identity)
 * @param texture                 the texture resource, never {@code null} (defaulted from the file identity)
 * @param description             the optional {@code attachment_description}, or {@code null}
 * @param icon                    the optional {@code attachment_icon}, or {@code null}
 * @param categoryNameKey         the optional {@code attachment_category_name} language key, or {@code null}
 * @param categoryIcon            the optional {@code attachment_category_icon} texture id, or {@code null}
 * @param supportedAttachments    ids this attachment explicitly accepts as nested attachments
 * @param supportedGroups         groups this attachment explicitly accepts as nested attachments
 * @param source                  the authored document
 */
public record AttachmentDefinition(ResourceId fileIdentity, ResourceId id, String name, AttachmentType type,
                                   AttachmentCategory category, List<String> groups, boolean needsConnectors,
                                   List<AttachmentFeature> features,
                                   ResourceId model, ResourceId texture, String description, ResourceId icon,
                                   String categoryNameKey, ResourceId categoryIcon, Set<String> supportedAttachments,
                                   List<String> supportedGroups, JsonObject source) {

    public AttachmentDefinition {
        groups = List.copyOf(groups);
        features = List.copyOf(features);
        categoryNameKey = categoryNameKey == null || categoryNameKey.isBlank() ? null : categoryNameKey.trim();
        supportedAttachments = Set.copyOf(supportedAttachments);
        supportedGroups = List.copyOf(supportedGroups);
    }

    /**
     * @param model   the resolved model id
     * @param texture the resolved texture id
     * @return a copy of this definition with those resources
     */
    public AttachmentDefinition withResources(ResourceId model, ResourceId texture) {
        return withResources(model, texture, icon);
    }

    /**
     * @param model   the resolved model id
     * @param texture the resolved texture id
     * @param icon    the resolved icon id, or {@code null}
     * @return a copy of this definition with those resources
     */
    public AttachmentDefinition withResources(ResourceId model, ResourceId texture, ResourceId icon) {
        return new AttachmentDefinition(fileIdentity, id, name, type, category, groups, needsConnectors, features, model,
                texture, description, icon, categoryNameKey, categoryIcon, supportedAttachments, supportedGroups, source);
    }

    /**
     * @return whether the definition names its resources through the weapon-style {@code display} document
     */
    public boolean usesDisplayDocument() {
        if (source == null) {
            return false;
        }
        return source.has("display") || source.has("attachment_display");
    }

    /**
     * @return the {@code display} document id, or {@code null} when the definition names its resources directly
     */
    public ResourceId displayDocument() {
        if (source == null) {
            return null;
        }
        var element = source.has("display") ? source.get("display") : source.get("attachment_display");
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            return null;
        }
        ResourceId.Result parsed = ResourceId.tryParse(element.getAsString());
        return parsed.isValid() ? parsed.id() : null;
    }

    /**
     * @param featureType an {@link AttachmentFeature#type()} value
     * @return the feature of that type, or {@code null} when the definition declares none
     */
    public AttachmentFeature feature(String featureType) {
        if (featureType == null) {
            return null;
        }
        for (AttachmentFeature feature : features) {
            if (feature.type().equalsIgnoreCase(featureType)) {
                return feature;
            }
        }
        return null;
    }

    /**
     * @param <T>   the feature implementation
     * @param clazz the feature class
     * @return the feature of that class, or {@code null} when the definition declares none
     */
    public <T extends AttachmentFeature> T feature(Class<T> clazz) {
        for (AttachmentFeature feature : features) {
            if (clazz.isInstance(feature)) {
                return clazz.cast(feature);
            }
        }
        return null;
    }

    /** @return the {@code Aiming} feature, or {@code null}. */
    public AimingFeature aiming() {
        return feature(AimingFeature.class);
    }

    /** @return the {@code scope_view} feature, or {@code null}. */
    public ScopeViewFeature scopeView() {
        return feature(ScopeViewFeature.class);
    }

    /**
     * Every bone overlay this definition declares, in declaration order.
     *
     * <p>{@code scope_view} and {@code reticle} are the two types this build parses, and both are overlays. Returning
     * them through one list is what keeps the renderer free of any knowledge of which type produced an overlay, and it is
     * why a definition may paint more than one bone (or the same bone with two features).</p>
     *
     * @return the overlays, never {@code null}, possibly empty
     */
    public List<BoneOverlayFeature> overlays() {
        List<BoneOverlayFeature> overlays = new java.util.ArrayList<>();
        for (AttachmentFeature feature : features) {
            if (feature instanceof BoneOverlayFeature overlay) {
                overlays.add(overlay);
            }
        }
        return List.copyOf(overlays);
    }

    /** @return {@code true} when the definition declares the given group. */
    public boolean hasGroup(String group) {
        return group != null && groups.contains(group);
    }

    /** @return the canonical {@code namespace:path} form of {@link #id()}, for diagnostics and logging. */
    public String idString() {
        return id.asString();
    }
}
