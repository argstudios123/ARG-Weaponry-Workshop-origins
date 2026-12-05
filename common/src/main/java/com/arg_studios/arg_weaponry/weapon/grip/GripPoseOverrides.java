package com.arg_studios.arg_weaponry.weapon.grip;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.attachment.group.AttachmentGroups;
import com.arg_studios.arg_weaponry.json.JsonValues;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The weapon's optional top-level {@code grip_pose_overrides}: handcrafted support-hand poses per grip group.
 *
 * <pre>
 * "grip_pose_overrides": [
 *   { "attachment_tag_groups": ["arg_grip_default"], "animation": "anim.model.grip_special",
 *     "blend_in": 0.2, "blend_out": 0.2 }
 * ]
 * </pre>
 *
 * <p>{@code attachment_tag_groups} is matched against the groups of the attachments <strong>actually installed</strong> on
 * the weapon, never against the weapon's {@code supported_attachment_tag_groups}: an override must not fire because the
 * weapon could mount a grip one day.</p>
 *
 * <p>Parsed on demand from the retained document, like the attachment compatibility properties next door, so the weapon
 * record and its convenience constructors stay untouched. The clip itself is resolved by the existing animation cache.</p>
 */
public final class GripPoseOverrides {

    /** The weapon property this class reads. */
    public static final String PROPERTY = "grip_pose_overrides";

    /** The documented blend duration when an entry names none. */
    public static final double DEFAULT_BLEND = 0.2D;

    /** The longest accepted blend duration. */
    public static final double MAX_BLEND = 2.0D;

    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    private final List<Override> overrides;

    private GripPoseOverrides(List<Override> overrides) {
        this.overrides = List.copyOf(overrides);
    }

    /** @return the configuration of a weapon that declares none. */
    public static GripPoseOverrides none() {
        return new GripPoseOverrides(List.of());
    }

    /**
     * @param definition the weapon definition, may be {@code null}
     * @return the overrides it declares, never {@code null}
     */
    public static GripPoseOverrides of(WeaponDefinition definition) {
        if (definition == null || definition.source() == null) {
            return none();
        }
        JsonElement element = definition.source().get(PROPERTY);
        if (element == null || element.isJsonNull()) {
            return none();
        }
        if (!element.isJsonArray()) {
            report(definition, "not-an-array", "The '" + PROPERTY + "' of weapon '" + definition.name()
                    + "' must be an array; it is ignored");
            return none();
        }
        List<Override> overrides = new ArrayList<>(2);
        for (JsonElement entry : element.getAsJsonArray()) {
            Override parsed = parse(definition, entry);
            if (parsed != null) {
                overrides.add(parsed);
            }
        }
        return overrides.isEmpty() ? none() : new GripPoseOverrides(overrides);
    }

    /** @return the declared overrides, in declaration order. */
    public List<Override> overrides() {
        return overrides;
    }

    /** @return whether the weapon declares no override at all. */
    public boolean isEmpty() {
        return overrides.isEmpty();
    }

    /**
     * @param installedGroups the groups of the attachments installed on the weapon, may be {@code null}
     * @return the first entry whose groups intersect them, or {@code null} when none matches
     */
    public Override match(Set<String> installedGroups) {
        for (Override override : overrides) {
            if (override.matches(installedGroups)) {
                return override;
            }
        }
        return null;
    }

    /** Forgets the reported problems; called on a resource reload. */
    public static void invalidate() {
        REPORTED.clear();
    }

    /**
     * One override entry.
     *
     * @param groups          the attachment groups one of which must be installed, empty for "always"
     * @param animation       the clip name inside the weapon's own animation resource
     * @param blendInSeconds  how long the pose takes to blend in
     * @param blendOutSeconds how long it takes to blend out
     */
    public record Override(List<String> groups, String animation, double blendInSeconds, double blendOutSeconds) {

        public Override {
            groups = groups == null ? List.of() : List.copyOf(groups);
            if (animation == null || animation.isBlank()) {
                throw new IllegalArgumentException("A grip pose override needs an animation name");
            }
        }

        /**
         * @param installedGroups the groups of the installed attachments, may be {@code null}
         * @return whether this entry applies to that configuration
         */
        public boolean matches(Set<String> installedGroups) {
            return groups.isEmpty() || AttachmentGroups.intersects(groups, installedGroups);
        }
    }

    private static Override parse(WeaponDefinition definition, JsonElement entry) {
        if (!entry.isJsonObject()) {
            report(definition, "entry", "An entry of '" + PROPERTY + "' of weapon '" + definition.name()
                    + "' is not an object and is ignored");
            return null;
        }
        JsonObject object = entry.getAsJsonObject();
        JsonElement animation = object.get("animation");
        if (!JsonValues.isString(animation) || animation.getAsString().isBlank()) {
            report(definition, "animation", "An entry of '" + PROPERTY + "' of weapon '" + definition.name()
                    + "' names no 'animation' and is ignored");
            return null;
        }
        return new Override(groups(object), animation.getAsString().trim(),
                blend(object, "blend_in", definition), blend(object, "blend_out", definition));
    }

    private static List<String> groups(JsonObject object) {
        JsonElement element = object.get("attachment_tag_groups");
        Set<String> groups = new LinkedHashSet<>();
        if (element != null && element.isJsonArray()) {
            for (JsonElement group : element.getAsJsonArray()) {
                if (JsonValues.isString(group)) {
                    String parsed = AttachmentGroups.tryParse(group.getAsString());
                    if (parsed != null) {
                        groups.add(parsed);
                    }
                }
            }
        } else if (JsonValues.isString(element)) {
            String parsed = AttachmentGroups.tryParse(element.getAsString());
            if (parsed != null) {
                groups.add(parsed);
            }
        }
        return List.copyOf(groups);
    }

    private static double blend(JsonObject object, String property, WeaponDefinition definition) {
        JsonElement element = object.get(property);
        if (element == null) {
            return DEFAULT_BLEND;
        }
        Double value = JsonValues.asDouble(element);
        if (value == null || !Double.isFinite(value) || value < 0.0 || value > MAX_BLEND) {
            report(definition, property, "The '" + property + "' of a grip pose override of weapon '"
                    + definition.name() + "' must be between 0 and " + MAX_BLEND + " seconds; the default is used");
            return DEFAULT_BLEND;
        }
        return value;
    }

    private static void report(WeaponDefinition definition, String key, String message) {
        String identity = (definition.authoritativeId() != null ? definition.authoritativeId()
                : definition.fileIdentity()).asString().toLowerCase(Locale.ROOT) + "#grip#" + key;
        if (REPORTED.add(identity)) {
            Constants.LOG.warn("[ARG] {}", message);
        }
    }
}
