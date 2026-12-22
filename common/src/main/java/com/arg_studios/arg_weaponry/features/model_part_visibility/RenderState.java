package com.arg_studios.arg_weaponry.features.model_part_visibility;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * The render context one item is about to be drawn in.
 *
 * <p>A {@code model_part_visibility} rule is a condition on the context, and the context is what the renderer knows: it
 * knows whether it is walking an item on its own or the attachment stack of a gun, which attachments are fitted to that
 * gun, which tag groups they declare, and how much ammunition the stack holds. Keeping that knowledge in one small value
 * means the rules never inspect a renderer, a stack or a player - they only compare a declared value with a state value,
 * which is why the whole decision can be asserted headlessly.</p>
 *
 * <h2>Built once per draw, not per bone</h2>
 * <p>The renderers build one instance while they resolve the draw's materials and hand the same instance to every bone of
 * the walk. Reading the stack's attachment tree and its ammunition count are therefore paid once, and the bone loop only
 * answers set lookups and integer comparisons.</p>
 *
 * <h2>What "no attachments" and "no ammunition" mean</h2>
 * <p>A standalone item - an attachment lying on the ground, an ammunition item in an inventory - carries an empty set of
 * attachments, so every attachment condition reads "nothing is fitted". Its ammunition count is
 * {@link #UNKNOWN_AMMO_COUNT} when nobody supplied one: a rule that asks about {@code ammoCount} is then skipped instead
 * of being guessed, because a value the renderer does not have must never hide geometry.</p>
 *
 * @param isAttachedToWeapon {@code true} when the item is drawn as part of a gun's attachment stack, {@code false} when
 *                           it is drawn on its own or when the item <em>is</em> the gun
 * @param attachmentIds      the canonical {@code namespace:path} ids of the attachments fitted to the gun being drawn, if
 *                           this draw is of a gun or of something fitted to a gun
 * @param attachmentGroups   the {@code attachment_tag_groups} every fitted attachment declares, if any
 * @param ammoCount          the ammunition count the draw sees, or {@link #UNKNOWN_AMMO_COUNT} when none is known
 */
public record RenderState(boolean isAttachedToWeapon, Set<String> attachmentIds, Set<String> attachmentGroups,
                          int ammoCount, Set<String> attachmentCategories, Set<String> attachmentSlots,
                          Set<String> attachmentPaths, String fireMode, Boolean inHands, Boolean reloading,
                          Boolean emptyReload, Boolean aiming) {

    /** The ammunition count of a draw nobody supplied a value for: a {@code ammoCount} rule is skipped. */
    public static final int UNKNOWN_AMMO_COUNT = Integer.MIN_VALUE;

    public RenderState {
        attachmentIds = immutable(attachmentIds);
        attachmentGroups = immutable(attachmentGroups);
        attachmentCategories = immutable(attachmentCategories);
        attachmentSlots = immutable(attachmentSlots);
        attachmentPaths = immutable(attachmentPaths);
        fireMode = fireMode == null || fireMode.isBlank() ? null : fireMode.trim();
    }

    /**
     * Backwards-compatible construction: no categories, slots, paths and no live gun state.
     */
    public RenderState(boolean isAttachedToWeapon, Set<String> attachmentIds, Set<String> attachmentGroups,
                       int ammoCount) {
        this(isAttachedToWeapon, attachmentIds, attachmentGroups, ammoCount, Set.of(), Set.of(), Set.of(),
                null, null, null, null, null);
    }

    /**
     * The item is drawn on its own: any display context of the item itself - first and third person hand, GUI/inventory,
     * ground, item frame/fixed, shelf, head - the display editor's standalone preview, and a gun's own model. No
     * attachment is fitted and no ammunition count was supplied, so {@code ammoCount} rules are skipped.
     */
    public static final RenderState STANDALONE = new RenderState(false, Set.of(), Set.of(), UNKNOWN_AMMO_COUNT,
            Set.of(), Set.of(), Set.of(), null, null, null, null, null);

    /**
     * The item is drawn as part of a gun's attachment stack whose fitted attachments and ammunition are not known. A
     * state that carries them is built with {@link #onGun(Set, Set, int)} and
     * {@link #asAttachedToWeapon(RenderState)}.
     */
    public static final RenderState ON_WEAPON = new RenderState(true, Set.of(), Set.of(), UNKNOWN_AMMO_COUNT,
            Set.of(), Set.of(), Set.of(), null, null, null, null, null);

    /**
     * @param isAttachedToWeapon whether the item is drawn as part of a gun's attachment stack
     * @return the shared instance of that state, with nothing fitted and no ammunition count
     */
    public static RenderState of(boolean isAttachedToWeapon) {
        return isAttachedToWeapon ? ON_WEAPON : STANDALONE;
    }

    /**
     * @return the state of a standalone item: nothing fitted, no ammunition count supplied, so {@code ammoCount} rules
     *         are skipped
     */
    public static RenderState standalone() {
        return STANDALONE;
    }

    /**
     * @param ammoCount the item's own ammunition count
     * @return the state of a standalone item that does know its ammunition count
     */
    public static RenderState standalone(int ammoCount) {
        return new RenderState(false, Set.of(), Set.of(), ammoCount, Set.of(), Set.of(), Set.of(),
                null, null, null, null, null);
    }

    /**
     * The state of a gun's own model.
     *
     * <p>A gun is never drawn as part of another gun's attachment stack, so {@code isAttachedToWeapon} is {@code false};
     * the fitted attachments and the ammunition count travel with it, which is what lets a gun's own rules ask what is on
     * it and how full it is. An attachment drawn from that stack passes the same sets through
     * {@link #asAttachedToWeapon(RenderState)}, so both read one configuration.</p>
     *
     * @param attachmentIds    the canonical ids of the fitted attachments, may be {@code null}
     * @param attachmentGroups the tag groups the fitted attachments declare, may be {@code null}
     * @param ammoCount        the gun's ammunition count, or {@link #UNKNOWN_AMMO_COUNT}
     * @return the state of the gun's own model
     */
    public static RenderState onGun(Set<String> attachmentIds, Set<String> attachmentGroups, int ammoCount) {
        return onGun(attachmentIds, attachmentGroups, Set.of(), Set.of(), Set.of(), ammoCount);
    }

    /**
     * The full state of a gun's own model, including the categories, slots and slot paths of its fitted attachments.
     *
     * @param attachmentIds        the canonical ids of the fitted attachments, may be {@code null}
     * @param attachmentGroups     the tag groups the fitted attachments declare, may be {@code null}
     * @param attachmentCategories the {@code attachment_category} of each fitted attachment, may be {@code null}
     * @param attachmentSlots      every slot name in the fitted attachments' slot paths, may be {@code null}
     * @param attachmentPaths      the slot paths of the fitted attachments, may be {@code null}
     * @param ammoCount            the gun's ammunition count, or {@link #UNKNOWN_AMMO_COUNT}
     * @return the state of the gun's own model
     */
    public static RenderState onGun(Set<String> attachmentIds, Set<String> attachmentGroups,
                                    Set<String> attachmentCategories, Set<String> attachmentSlots,
                                    Set<String> attachmentPaths, int ammoCount) {
        return new RenderState(false, attachmentIds, attachmentGroups, ammoCount, attachmentCategories,
                attachmentSlots, attachmentPaths, null, null, null, null, null);
    }

    /**
     * Returns a copy of this state with the live gun state of one draw attached.
     *
     * <p>The fitted configuration - ids, groups, categories, slots, paths and the ammunition count - is kept; only the
     * per-frame fields change. A {@code null} or {@link GunLiveState#UNKNOWN} live state returns this state unchanged,
     * so the ordinary render paths that know no live value allocate nothing.</p>
     *
     * @param live the live gun state, may be {@code null}
     * @return this state with those live values
     */
    public RenderState withLive(GunLiveState live) {
        if (live == null || live.isEmpty()) {
            return this;
        }
        return new RenderState(isAttachedToWeapon, attachmentIds, attachmentGroups, ammoCount, attachmentCategories,
                attachmentSlots, attachmentPaths, live.fireMode(), live.inHands(), live.reloading(),
                live.emptyReload(), live.aiming());
    }

    /**
     * @param fireMode      the selected fire mode, or {@code null}
     * @param inHands       whether the gun is held in a hand, or {@code null}
     * @param reloading     whether a reload is in flight, or {@code null}
     * @param emptyReload whether that reload started on an empty magazine, or {@code null}
     * @param aiming        whether the gun is aiming, or {@code null}
     * @return this state with those live values
     */
    public RenderState withLive(String fireMode, Boolean inHands, Boolean reloading, Boolean emptyReload,
                                Boolean aiming) {
        return new RenderState(isAttachedToWeapon, attachmentIds, attachmentGroups, ammoCount, attachmentCategories,
                attachmentSlots, attachmentPaths, fireMode, inHands, reloading, emptyReload, aiming);
    }

    /**
     * @param state a state of the gun being drawn, may be {@code null} (then {@link #ON_WEAPON})
     * @return the state of an attachment drawn from that gun's stack: the same fitted attachments and ammunition, with
     *         {@code isAttachedToWeapon} set
     */
    public static RenderState asAttachedToWeapon(RenderState state) {
        if (state == null) {
            return ON_WEAPON;
        }
        if (state.isAttachedToWeapon()) {
            return state;
        }
        return new RenderState(true, state.attachmentIds(), state.attachmentGroups(), state.ammoCount(),
                state.attachmentCategories(), state.attachmentSlots(), state.attachmentPaths(), state.fireMode(),
                state.inHands(), state.reloading(), state.emptyReload(), state.aiming());
    }

    /**
     * @param state a state, may be {@code null}
     * @return whether that state means "part of a gun's attachment stack"; a missing state is read as standalone
     */
    public static boolean attached(RenderState state) {
        return state != null && state.isAttachedToWeapon();
    }

    /** @return whether this draw knows an ammunition count, i.e. whether an {@code ammoCount} rule can be evaluated. */
    public boolean hasAmmoCount() {
        return ammoCount != UNKNOWN_AMMO_COUNT;
    }

    /**
     * @param attachmentId a canonical {@code namespace:path} id, may be {@code null}
     * @return whether that attachment is fitted to the gun this draw belongs to
     */
    public boolean hasAttachment(String attachmentId) {
        return attachmentId != null && attachmentIds.contains(attachmentId);
    }

    /**
     * @param slot a connector slot name, may be {@code null}
     * @return whether any fitted attachment occupies that slot on its slot path
     */
    public boolean hasAttachmentInSlot(String slot) {
        return slot != null && attachmentSlots.contains(slot);
    }

    /**
     * @param category an {@code attachment_category} id, may be {@code null}
     * @return whether any fitted attachment declares that category
     */
    public boolean hasAttachmentInCategory(String category) {
        return category != null && attachmentCategories.contains(category);
    }

    /**
     * @param prefix a slot-path prefix such as {@code scope} or {@code scope/accessory}, may be {@code null}
     * @return whether any fitted attachment is installed at that path or anywhere below it
     */
    public boolean hasAttachmentAtPathPrefix(String prefix) {
        if (prefix == null || prefix.isBlank()) {
            return false;
        }
        for (String path : attachmentPaths) {
            if (path.equals(prefix) || path.startsWith(prefix + "/")) {
                return true;
            }
        }
        return false;
    }

    /** @return the live fire mode, or {@code null} when this draw does not know it */
    public String fireModeOrNull() {
        return fireMode;
    }

    private static Set<String> immutable(Set<String> values) {
        if (values == null || values.isEmpty()) {
            return Set.of();
        }
        return Collections.unmodifiableSet(new LinkedHashSet<>(values));
    }
}
