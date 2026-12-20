package com.arg_studios.arg_weaponry.features.magazine_override;

import com.google.gson.JsonObject;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The {@code magazine_override} feature of a gun: which bones of the gun's own model are magazines, and what each
 * magazine-defining attachment changes about the gun while it is fitted.
 *
 * <p>Authored as one entry of the weapon's {@code advanced_features} array:</p>
 * <pre>
 * {
 *   "feature_type": "magazine_override",
 *   "magazine_bones": ["default_magazine", "mag_extended_1"],
 *   "magazine_overrides": [
 *     {
 *       "attachment_id": "arg_pack:extended_mag_1",
 *       "ammo_capacity": 25,
 *       "show_bone": "mag_extended_1",
 *       "reload_sequences": [ ... ],
 *       "draw_anims": [ ... ]                      // optional, same format as the gun's top-level list
 *     }
 *   ]
 * }
 * </pre>
 *
 * <h2>What one declaration means</h2>
 * <p>{@code magazine_bones} names every magazine bone in the gun's model. Exactly one of them is visible at a time:
 * the {@code show_bone} of the matching override, or {@link #defaultBone()} when no override matches. Every other
 * declared bone is hidden by the renderer, which is what makes an extended magazine a bone swap instead of a second
 * model.</p>
 *
 * <p>Each {@code magazine_overrides} entry is matched by one attachment id ({@code attachment_id}) or by any of a set of
 * tag groups ({@code attachment_tag_groups}). <strong>Priority is declaration order</strong>: the first entry in the
 * file that matches the fitted magazine wins, whether it matched by id or by group. A pack that wants a specific
 * attachment to beat a broader group therefore has to declare the specific entry first, which is the one rule, and the
 * resolver never reorders the authored list. The deprecated {@code attachment} spelling of the id is still accepted, and
 * {@code attachment_id} wins when both are declared.</p>
 *
 * <p>This record is immutable data with no Minecraft and no render types: it is parsed once per content generation and
 * can be compared and tested without a game. Every consumer asks {@link MagazineOverrideResolver} for the effective
 * values instead of reading this record directly.</p>
 *
 * @param magazineBones every magazine bone of the model, in declaration order
 * @param overrides     the per-attachment overrides, in declaration order (first match wins)
 * @param source        the authored object
 */
public record MagazineOverrideFeature(List<String> magazineBones, List<MagazineOverrideEntry> overrides,
                                      JsonObject source) {

    /** The documented {@code feature_type} value. */
    public static final String TYPE = "magazine_override";

    /** The property listing every magazine bone of the model. */
    public static final String MAGAZINE_BONES = "magazine_bones";

    /** The property listing the per-attachment overrides. */
    public static final String MAGAZINE_OVERRIDES = "magazine_overrides";

    /**
     * The bone the gun shows when no override matches.
     *
     * <p>A bone with this exact name is the obvious default, so it is preferred over the first declared bone; a pack
     * that names it differently simply gets the first entry of {@code magazine_bones}.</p>
     */
    public static final String DEFAULT_BONE = "default_magazine";

    /** Every property this feature accepts. */
    public static final Set<String> KEYS = Set.of("feature_type", MAGAZINE_BONES, MAGAZINE_OVERRIDES);

    public MagazineOverrideFeature {
        magazineBones = magazineBones == null ? List.of() : List.copyOf(magazineBones);
        overrides = overrides == null ? List.of() : List.copyOf(overrides);
        if (source == null) {
            throw new IllegalArgumentException("A magazine_override feature must keep its authored object");
        }
    }

    /** @return whether the feature declares neither a bone nor an override, i.e. it changes nothing. */
    public boolean isEmpty() {
        return magazineBones.isEmpty() && overrides.isEmpty();
    }

    /**
     * @return the bone the gun shows when no override matches: {@link #DEFAULT_BONE} when it is declared, otherwise the
     *         first declared bone, or {@code null} when the feature names no bone at all
     */
    public String defaultBone() {
        if (magazineBones.contains(DEFAULT_BONE)) {
            return DEFAULT_BONE;
        }
        return magazineBones.isEmpty() ? null : magazineBones.get(0);
    }

    /**
     * @param boneName a bone name, may be {@code null}
     * @return whether that bone is one of the declared magazine bones
     */
    public boolean isMagazineBone(String boneName) {
        return boneName != null && magazineBones.contains(boneName);
    }

    /** @return the declared bones without duplicates, in declaration order. */
    public Set<String> declaredBones() {
        return new LinkedHashSet<>(magazineBones);
    }

    /**
     * The override that applies to one fitted magazine.
     *
     * <p>The first entry in declaration order whose selector matches wins; an entry declaring both an id and a group set
     * matches when either matches. Nothing is guessed and no entry is preferred over another: a pack that wants a
     * specific attachment to outrank a broader group declares it first.</p>
     *
     * @param attachmentIds    the canonical {@code namespace:path} ids of the fitted attachments, may be {@code null}
     * @param attachmentGroups the tag groups those attachments declare, may be {@code null}
     * @return the matching entry, or {@code null} when none matches
     */
    public MagazineOverrideEntry match(Set<String> attachmentIds, Set<String> attachmentGroups) {
        for (MagazineOverrideEntry override : overrides) {
            if (override.matches(attachmentIds, attachmentGroups)) {
                return override;
            }
        }
        return null;
    }
}
