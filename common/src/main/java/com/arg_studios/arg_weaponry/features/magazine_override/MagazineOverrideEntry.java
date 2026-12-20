package com.arg_studios.arg_weaponry.features.magazine_override;

import com.arg_studios.arg_weaponry.attachment.group.AttachmentGroups;
import com.arg_studios.arg_weaponry.weapon.AmmoCapacity;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;

import java.util.List;
import java.util.Set;

/**
 * One entry of a {@code magazine_override} feature's {@code magazine_overrides} array.
 *
 * <p>An entry is matched by the attachment id it names, by any of the tag groups it names, or by both; see
 * {@link #matches(Set, Set)}. Once matched, it replaces the gun's ammunition capacity, the visible magazine bone, its
 * reload sequence and any animation list it declares.</p>
 *
 * <h2>"Not declared" is not "declared empty"</h2>
 * <p>Every list component is nullable on purpose. {@code null} means the property is absent, so the gun's own list is
 * used; an <em>empty</em> list means the property is present with no entry, so the override really does replace the
 * default with nothing (a gun that declares {@code "draw_anims": []} simply has no draw clip while that magazine is
 * fitted). Both cases are stored exactly as authored.</p>
 *
 * @param attachmentId         the canonical attachment id this entry matches (JSON key {@code attachment_id}); the
 *                             deprecated {@code attachment} spelling is still accepted, or {@code null} when the entry
 *                             matches by group only
 * @param attachmentTagGroups  the tag groups this entry matches, empty when it matches by id only
 * @param ammoCapacity         the replacement magazine size, or {@code null} when the gun's own capacity is kept
 * @param showBone             the magazine bone this entry shows, or {@code null} when the default bone is kept
 * @param reloadSequences      the replacement {@code reload_sequences}, or {@code null} when the gun's own are kept
 * @param drawAnimations       the replacement {@code draw_anims}, or {@code null} when the gun's own are kept
 * @param inspectAnimations    the replacement {@code inspect_anims}, or {@code null} when the gun's own are kept
 * @param holsterAnimations    the replacement {@code holster_anims}, or {@code null} when the gun's own are kept
 * @param idleAnimations       the replacement {@code idle_anims}, or {@code null} when the gun's own are kept
 * @param fireAnimations       the replacement {@code fire_anims}, or {@code null} when the gun's own are kept
 */
public record MagazineOverrideEntry(
        String attachmentId,
        Set<String> attachmentTagGroups,
        Integer ammoCapacity,
        String showBone,
        List<WeaponDefinition.ReloadStep> reloadSequences,
        List<WeaponDefinition.DrawSelection> drawAnimations,
        List<WeaponDefinition.AnimationSelection> inspectAnimations,
        List<WeaponDefinition.AnimationSelection> holsterAnimations,
        List<WeaponDefinition.AnimationSelection> idleAnimations,
        List<WeaponDefinition.AnimationSelection> fireAnimations) {

    /** The selector naming one attachment id. */
    public static final String ATTACHMENT_ID = "attachment_id";

    /**
     * The deprecated spelling of {@link #ATTACHMENT_ID}, still accepted.
     *
     * <p>An entry that declares both uses {@code attachment_id}, and the parser reports the old key once per file.</p>
     */
    public static final String DEPRECATED_ATTACHMENT = "attachment";

    /** The selector naming one or more attachment tag groups. */
    public static final String ATTACHMENT_TAG_GROUPS = "attachment_tag_groups";

    /** The replacement magazine size. */
    public static final String AMMO_CAPACITY = "ammo_capacity";

    /** The magazine bone this entry shows. */
    public static final String SHOW_BONE = "show_bone";

    /** The replacement reload sequence. */
    public static final String RELOAD_SEQUENCES = "reload_sequences";

    /** The replacement draw clips. */
    public static final String DRAW_ANIMS = "draw_anims";

    /** The replacement inspection clips. */
    public static final String INSPECT_ANIMS = "inspect_anims";

    /** The replacement holster clips. */
    public static final String HOLSTER_ANIMS = "holster_anims";

    /** The replacement idle clips. */
    public static final String IDLE_ANIMS = "idle_anims";

    /** The replacement firing clips. */
    public static final String FIRE_ANIMS = "fire_anims";

    /** Every property one override entry accepts, including the deprecated {@code attachment} alias. */
    public static final Set<String> KEYS = Set.of(ATTACHMENT_ID, DEPRECATED_ATTACHMENT, ATTACHMENT_TAG_GROUPS,
            AMMO_CAPACITY, SHOW_BONE, RELOAD_SEQUENCES, DRAW_ANIMS, INSPECT_ANIMS, HOLSTER_ANIMS, IDLE_ANIMS, FIRE_ANIMS);

    public MagazineOverrideEntry {
        attachmentId = blankToNull(attachmentId);
        attachmentTagGroups = attachmentTagGroups == null || attachmentTagGroups.isEmpty()
                ? Set.of() : Set.copyOf(attachmentTagGroups);
        // A non-positive capacity is not a magazine. The parser reports it and passes null; this guard keeps a
        // programmatic entry from producing an unusable capacity that would make the gun unfireable.
        ammoCapacity = ammoCapacity == null || ammoCapacity <= 0 ? null : ammoCapacity;
        showBone = blankToNull(showBone);
        reloadSequences = copy(reloadSequences);
        drawAnimations = copy(drawAnimations);
        inspectAnimations = copy(inspectAnimations);
        holsterAnimations = copy(holsterAnimations);
        idleAnimations = copy(idleAnimations);
        fireAnimations = copy(fireAnimations);
    }

    /**
     * @param attachmentIds    the canonical ids of the fitted attachments, may be {@code null}
     * @param attachmentGroups the tag groups those attachments declare, may be {@code null}
     * @return whether this entry selects that fitted magazine: the named id is fitted, or one of the named groups is
     *         declared by a fitted attachment
     */
    public boolean matches(Set<String> attachmentIds, Set<String> attachmentGroups) {
        if (attachmentId != null && attachmentIds != null && attachmentIds.contains(attachmentId)) {
            return true;
        }
        return AttachmentGroups.intersects(attachmentTagGroups, attachmentGroups);
    }

    /**
     * @return whether this entry can match anything at all; an entry with neither selector is dropped by the parser
     */
    public boolean selectsAnything() {
        return attachmentId != null || !attachmentTagGroups.isEmpty();
    }

    /**
     * @param fallback the gun's own capacity
     * @return this entry's replacement capacity when it declares one, otherwise {@code fallback}
     */
    public AmmoCapacity capacity(AmmoCapacity fallback) {
        return ammoCapacity == null ? fallback : AmmoCapacity.of(ammoCapacity);
    }

    /**
     * @param fallback the gun's own reload sequence
     * @return the replacement sequence when it is declared, otherwise {@code fallback}
     */
    public List<WeaponDefinition.ReloadStep> reloadSequences(List<WeaponDefinition.ReloadStep> fallback) {
        return reloadSequences == null ? fallback : reloadSequences;
    }

    /**
     * @param fallback the gun's own draw clips
     * @return the replacement list when it is declared, otherwise {@code fallback}
     */
    public List<WeaponDefinition.DrawSelection> drawAnimations(List<WeaponDefinition.DrawSelection> fallback) {
        return drawAnimations == null ? fallback : drawAnimations;
    }

    /**
     * @param fallback the gun's own inspection clips
     * @return the replacement list when it is declared, otherwise {@code fallback}
     */
    public List<WeaponDefinition.AnimationSelection> inspectAnimations(
            List<WeaponDefinition.AnimationSelection> fallback) {
        return inspectAnimations == null ? fallback : inspectAnimations;
    }

    /**
     * @param fallback the gun's own holster clips
     * @return the replacement list when it is declared, otherwise {@code fallback}
     */
    public List<WeaponDefinition.AnimationSelection> holsterAnimations(
            List<WeaponDefinition.AnimationSelection> fallback) {
        return holsterAnimations == null ? fallback : holsterAnimations;
    }

    /**
     * @param fallback the gun's own idle clips
     * @return the replacement list when it is declared, otherwise {@code fallback}
     */
    public List<WeaponDefinition.AnimationSelection> idleAnimations(
            List<WeaponDefinition.AnimationSelection> fallback) {
        return idleAnimations == null ? fallback : idleAnimations;
    }

    /**
     * @param fallback the gun's own firing clips
     * @return the replacement list when it is declared, otherwise {@code fallback}
     */
    public List<WeaponDefinition.AnimationSelection> fireAnimations(
            List<WeaponDefinition.AnimationSelection> fallback) {
        return fireAnimations == null ? fallback : fireAnimations;
    }

    /** @return a readable description of the selector, for diagnostics. */
    public String describeSelector() {
        if (attachmentId != null && attachmentTagGroups.isEmpty()) {
            return "'" + attachmentId + "'";
        }
        if (attachmentId == null) {
            return "tag group(s) " + attachmentTagGroups;
        }
        return "'" + attachmentId + "' or tag group(s) " + attachmentTagGroups;
    }

    private static String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static <T> List<T> copy(List<T> values) {
        return values == null ? null : List.copyOf(values);
    }
}
