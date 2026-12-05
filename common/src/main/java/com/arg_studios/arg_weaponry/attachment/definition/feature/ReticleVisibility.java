package com.arg_studios.arg_weaponry.attachment.definition.feature;

/**
 * When a {@code reticle} overlay is drawn, i.e. the parsed value of the {@code "reticle_visibility"} key.
 *
 * <h2>Why "aiming only" is the default</h2>
 * <p>A reticle paints the moment the eye is behind the optic: a red dot floating on the glass while the weapon hangs at the
 * hip is not a sight picture, it is decal noise on a part the player is looking at from the side. The translucent entity
 * pipelines already take a per-vertex alpha, so "aiming only" needs no threshold and no second pipeline - the renderer simply
 * scales the quad's alpha by the eased aim progress, which is the same value that fades the {@code scope_view} mask in and
 * drives the optical parallax.</p>
 *
 * <p>{@link #ALWAYS} is the behaviour every reticle had before this key existed, and it stays available for a creator who
 * wants artwork that belongs to the optic at all times (an etched reticle, an illuminated ring).</p>
 *
 * <p>The lookup is tolerant about case and whitespace, like {@link com.arg_studios.arg_weaponry.attachment.AttachmentType},
 * but an <em>unknown</em> value is never guessed: {@link #lookup(String)} returns {@code null} so the parser can warn once and
 * fall back to {@link #DEFAULT}.</p>
 */
public enum ReticleVisibility {

    /** Drawn only while the player is aiming down the sight; the quad fades with the aim transition. */
    AIMING_ONLY("aiming_only", "on_aiming"),

    /** Drawn at full strength at all times. */
    ALWAYS("always");

    /** The visibility used when a definition names none, and the fallback for an unusable value. */
    public static final ReticleVisibility DEFAULT = AIMING_ONLY;

    private final String jsonName;
    private final String[] aliases;

    ReticleVisibility(String jsonName, String... aliases) {
        this.jsonName = jsonName;
        this.aliases = aliases;
    }

    /** @return the value as written in a definition file. */
    public String jsonName() {
        return jsonName;
    }

    /** @return whether this mode follows the aim transition, i.e. whether the quad is hidden at the hip. */
    public boolean dependsOnAiming() {
        return this == AIMING_ONLY;
    }

    /**
     * Resolves a declared visibility without throwing.
     *
     * <p>The canonical spellings are {@link #jsonName()} ({@code aiming_only}, {@code always}); {@code on_aiming} is accepted
     * as an alias for {@code aiming_only} because it is the spelling creator content already uses. Nothing else is guessed.</p>
     *
     * @param raw the value as written, may be {@code null} or blank
     * @return the matching mode, or {@code null} when the value is absent or not one this build knows
     */
    public static ReticleVisibility lookup(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        for (ReticleVisibility mode : values()) {
            if (mode.jsonName.equalsIgnoreCase(trimmed)) {
                return mode;
            }
            for (String alias : mode.aliases) {
                if (alias.equalsIgnoreCase(trimmed)) {
                    return mode;
                }
            }
        }
        return null;
    }
}
