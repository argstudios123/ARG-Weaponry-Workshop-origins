package com.arg_studios.arg_weaponry.weapon.effects;

/**
 * The coarse material family a hit block belongs to.
 *
 * <p>The category is only ever used to select a configured effect; it never decides whether a particle is spawned.
 * Classification is deliberately independent from spawning (see
 * {@link com.arg_studios.arg_weaponry.weapon.effects.SurfaceClassification}), so a change to the classification rules
 * can never alter collision or damage behaviour.</p>
 *
 * <p>The set is closed on purpose: the schema declares {@code stone}, {@code wood}, {@code metal} and {@code glass}
 * surface overrides, and {@link #DEFAULT} means "no material family matched". A creator cannot invent a new category
 * through JSON, because that would make the same document behave differently depending on which generator produced it.</p>
 */
public enum SurfaceCategory {

    /** No material family matched; only the default effect applies. */
    DEFAULT("default"),

    /** A stone-like block (vanilla {@code SoundType.STONE} and everything that reuses its break sound). */
    STONE("stone"),

    /** A wooden block (vanilla {@code SoundType.WOOD} and everything that reuses its break sound). */
    WOOD("wood"),

    /** A metallic block (vanilla {@code SoundType.METAL} and everything that reuses its break sound). */
    METAL("metal"),

    /** A glass-like block (vanilla {@code SoundType.GLASS} and everything that reuses its break sound). */
    GLASS("glass");

    private final String jsonName;

    SurfaceCategory(String jsonName) {
        this.jsonName = jsonName;
    }

    /** @return the key this category uses in {@code surface_overrides}. */
    public String jsonName() {
        return jsonName;
    }

    /**
     * Resolves a configured key.
     *
     * @param key the key as written in JSON
     * @return the matching category, or {@code null} when the key is not one of the four material families
     */
    public static SurfaceCategory fromJson(String key) {
        if (key == null) {
            return null;
        }
        for (SurfaceCategory category : values()) {
            if (category != DEFAULT && category.jsonName.equals(key)) {
                return category;
            }
        }
        return null;
    }
}
