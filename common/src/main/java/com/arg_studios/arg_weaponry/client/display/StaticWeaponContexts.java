package com.arg_studios.arg_weaponry.client.display;

import java.util.Set;

/**
 * Which display contexts draw the weapon as a <em>static model</em> instead of the flat slot icon.
 *
 * <h2>The split</h2>
 * <p>ARG renders a held weapon itself in first person: the Bedrock model, the animated pose, the arms and the view anchor. The
 * world contexts - another player's hand, the ground, a worn head slot, an item frame, a shelf, a container - must show the
 * authored 3D model and <strong>nothing else</strong>: no first-person arms, no locomotion or action layers, no sway, no camera
 * transform.</p>
 *
 * <p>The inventory and the hotbar are <strong>not</strong> part of that list. They keep the weapon's configured {@code slot}
 * texture, drawn by the flat {@code minecraft:item/generated} icon model the content-pack bridge synthesises from the display
 * document. The 3D model is never used as the inventory icon.</p>
 *
 * <h2>Stored configuration versus runtime behaviour</h2>
 * <p>{@code display_views.gui} is still read, preserved and exported by the display loader - it belongs to the pack's authored
 * document - but it is deliberately never applied to a weapon model: the GUI never goes through this static path, so its
 * authored rotation, translation and scale cannot change the icon or the HUD slot texture. That is a runtime decision, not an
 * edit of the JSON.</p>
 *
 * <h2>Why the names and not the enum</h2>
 * <p>The decision is kept as a string test so it can be verified without a client, exactly like the display loader keeps its
 * context keys as strings. {@code ItemDisplayContext.getSerializedName()} is the only thing the caller has to supply.</p>
 */
public final class StaticWeaponContexts {

    /** The contexts rendered from the weapon's own geometry as a plain item model. */
    private static final Set<String> STATIC = Set.of(
            "thirdperson_righthand",
            "thirdperson_lefthand",
            "ground",
            "head",
            "fixed",
            "on_shelf",
            "none");

    /** The two contexts the animated first-person renderer owns. */
    private static final Set<String> FIRST_PERSON = Set.of("firstperson_righthand", "firstperson_lefthand");

    /**
     * Contexts whose authored transform is stored in the document but never applied to a weapon model.
     *
     * <p>{@code gui} is the only one: the inventory and the hotbar draw the {@code slot} icon, so a
     * {@code display_views.gui} entry has no runtime effect whatsoever.</p>
     */
    private static final Set<String> IGNORED_TRANSFORMS = Set.of("gui");

    private StaticWeaponContexts() {
    }

    /**
     * @param contextName a serialized display-context name, may be {@code null}
     * @return whether that context draws the weapon as a static model
     */
    public static boolean rendersStatically(String contextName) {
        return contextName != null && STATIC.contains(contextName);
    }

    /**
     * @param contextName a serialized display-context name, may be {@code null}
     * @return whether the context draws the configured slot icon instead of the 3D model
     */
    public static boolean usesSlotIcon(String contextName) {
        return "gui".equals(contextName);
    }

    /**
     * @param contextName a serialized display-context name, may be {@code null}
     * @return whether an authored transform for that context must be ignored at runtime
     */
    public static boolean ignoresAuthoredTransform(String contextName) {
        return contextName != null && IGNORED_TRANSFORMS.contains(contextName);
    }

    /**
     * @param contextName a serialized display-context name, may be {@code null}
     * @return whether that context belongs to the animated first-person renderer
     */
    public static boolean isFirstPerson(String contextName) {
        return contextName != null && FIRST_PERSON.contains(contextName);
    }

    /**
     * @return the contexts this policy renders statically, for diagnostics and tests
     */
    public static Set<String> staticContexts() {
        return STATIC;
    }
}
