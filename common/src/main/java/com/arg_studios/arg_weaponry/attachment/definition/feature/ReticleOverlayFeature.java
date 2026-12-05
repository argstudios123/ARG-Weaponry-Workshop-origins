package com.arg_studios.arg_weaponry.attachment.definition.feature;

import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsonValues;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Set;

/**
 * The {@code reticle} feature: a texture drawn on any bone of the model that declares it.
 *
 * <p>Authored exactly as a creator writes it:</p>
 * <pre>
 * {
 *   "feature_type": "reticle",
 *   "reticle_overlay": "textures/gui/reticle_overlay.png",
 *   "overlay_bone": "reticle",
 *   "glow": true,
 *   "reticle_visibility": "aiming_only"
 * }
 * </pre>
 *
 * <p>The bone is a <strong>positioning reference</strong>, not a mandate to draw the bone's cube: the renderer takes the
 * bone's current transform and draws the configured texture there, so a creator can move or animate the reference and the
 * overlay follows. The bone name is free-form - {@code reticle}, {@code dot}, {@code lens_glow} are all equally valid -
 * because nothing in this class or in the renderer knows what a reticle is.</p>
 *
 * <h2>Why a separate type from {@code scope_view}</h2>
 * <p>The two features describe the same primitive but are authored independently: {@code scope_view} is the historical
 * spelling shipped with the DMR scope (it also enabled parallax at draw time), while {@code reticle} is the general
 * creator-facing overlay. Both implement {@link BoneOverlayFeature}, so the rendering path is one implementation. A
 * definition may declare either or both.</p>
 *
 * <h2>Texture spelling</h2>
 * <p>The texture is stored <strong>as written</strong>: a bare path ({@code textures/gui/overlay.png}, resolved inside the
 * attachment's own namespace) or a full identifier ({@code arg_pack:textures/gui/overlay.png}). Resolution belongs to the
 * client, which knows the pack; keeping the raw string here is what lets the definition be parsed and validated
 * headlessly.</p>
 *
 * <h2>Glow</h2>
 * <p>"glow": true asks for an <strong>illuminated</strong> reticle - the red dot of a reflex sight, the lit crosshair of a
 * red dot - rather than artwork shaded like the metal around it. Only the flag is data: how the quad is drawn belongs to the
 * client, which renders it emissive and full-bright, in front of the reference plate and after the rest of the optic. The key
 * is optional, so every definition written before it existed behaves exactly as before.</p>
 *
 * <h2>When it is drawn</h2>
 * <p>{@code reticle_visibility} says whether the quad belongs to the <em>sight picture</em> or to the optic's appearance.
 * The default, {@link ReticleVisibility#AIMING_ONLY}, draws it only while the player is aiming down the sight and scales its
 * alpha by the eased aim progress, so the dot fades in and out with the ADS animation instead of popping. {@code "always"}
 * keeps the pre-existing behaviour - full strength at the hip, in third person and in every static draw. The key is
 * optional; an unusable value warns once and falls back to the default.</p>
 *
 * @param overlayTexture the configured texture, as written
 * @param overlayBone    the bone the overlay follows; {@value #DEFAULT_BONE} when the definition names none
 * @param parallax       whether parallax was requested
 * @param overlaySize    the quad's edge length in model units, or {@code 0} when the bone's geometry decides it
 * @param glow           whether the quad is drawn as an illuminated element; {@code false}, shaded, when absent
 * @param visibility     when the quad is drawn; {@link ReticleVisibility#DEFAULT} when the definition names none
 * @param source         the authored object
 */
public record ReticleOverlayFeature(String overlayTexture, String overlayBone, boolean parallax, double overlaySize,
                                    boolean glow, ReticleVisibility visibility, JsonObject source)
        implements BoneOverlayFeature {

    /** The documented {@code feature_type} value. */
    public static final String TYPE = "reticle";

    /** The bone name used when a definition names none; any other bone name works just as well. */
    public static final String DEFAULT_BONE = "reticle";

    /** Every property this feature accepts. */
    public static final Set<String> KEYS = Set.of("feature_type", "reticle_overlay", "overlay_bone", "parallax",
            "overlay_size", "glow", "reticle_visibility");

    /** The largest accepted quad edge, in model units (one block is 16 units). */
    public static final double MAX_OVERLAY_SIZE = 64.0;

    public ReticleOverlayFeature {
        overlayBone = overlayBone == null || overlayBone.isBlank() ? DEFAULT_BONE : overlayBone.trim();
        if (overlayTexture == null || overlayTexture.isBlank()) {
            throw new IllegalArgumentException("A reticle feature needs a texture");
        }
        overlayTexture = overlayTexture.trim();
        if (!Double.isFinite(overlaySize) || overlaySize < 0.0) {
            overlaySize = 0.0;
        }
        if (visibility == null) {
            visibility = ReticleVisibility.DEFAULT;
        }
        if (source == null) {
            throw new IllegalArgumentException("A reticle feature must keep its authored object");
        }
    }

    @Override
    public String type() {
        return TYPE;
    }

    /**
     * {@inheritDoc}
     *
     * <p>A reticle is drawn only while aiming unless its definition asks for {@link ReticleVisibility#ALWAYS}.</p>
     */
    @Override
    public boolean aimingOnly() {
        return visibility.dependsOnAiming();
    }

    /**
     * The pre-{@code glow} shape, for callers that have no opinion about illumination.
     *
     * @param overlayTexture the configured texture, as written
     * @param overlayBone    the bone the overlay follows
     * @param parallax       whether parallax was requested
     * @param overlaySize    the quad's edge length in model units, or {@code 0} for the bone's geometry
     * @param source         the authored object
     */
    public ReticleOverlayFeature(String overlayTexture, String overlayBone, boolean parallax, double overlaySize,
                                 JsonObject source) {
        this(overlayTexture, overlayBone, parallax, overlaySize, false, ReticleVisibility.DEFAULT, source);
    }

    /**
     * The shape used by callers that know about {@code glow} but not about {@code reticle_visibility}.
     *
     * @param overlayTexture the configured texture, as written
     * @param overlayBone    the bone the overlay follows
     * @param parallax       whether parallax was requested
     * @param overlaySize    the quad's edge length in model units, or {@code 0} for the bone's geometry
     * @param glow           whether the quad is drawn as an illuminated element
     * @param source         the authored object
     */
    public ReticleOverlayFeature(String overlayTexture, String overlayBone, boolean parallax, double overlaySize,
                                 boolean glow, JsonObject source) {
        this(overlayTexture, overlayBone, parallax, overlaySize, glow, ReticleVisibility.DEFAULT, source);
    }

    /** @return whether the quad takes its size from the overlay bone's own geometry. */
    public boolean sizesFromGeometry() {
        return overlaySize <= 0.0;
    }

    /**
     * Parses one {@code reticle} object.
     *
     * @param json    the authored object
     * @param context where it came from
     * @param report  the report to collect findings in
     * @return the feature, or {@code null} when it declares no usable texture
     */
    public static ReticleOverlayFeature parse(JsonObject json, FeatureContext context, ValidationReport report) {
        for (String key : json.keySet()) {
            if (!KEYS.contains(key)) {
                context.warn(report, key, "The '" + TYPE + "' feature does not know the property '" + key
                        + "' and ignores it");
            }
        }

        JsonElement texture = json.get("reticle_overlay");
        if (!JsonValues.isString(texture) || texture.getAsString().isBlank()) {
            context.error(report, "reticle_overlay", "The '" + TYPE + "' feature requires a 'reticle_overlay' string"
                    + " (for example \"textures/gui/reticle_overlay.png\"); the feature is ignored");
            return null;
        }

        String bone = DEFAULT_BONE;
        JsonElement boneElement = json.get("overlay_bone");
        if (boneElement != null) {
            if (JsonValues.isString(boneElement) && !boneElement.getAsString().isBlank()) {
                bone = boneElement.getAsString().trim();
            } else {
                context.warn(report, "overlay_bone", "The overlay bone must be a non-empty string; '"
                        + DEFAULT_BONE + "' is used instead");
            }
        }

        boolean parallax = false;
        JsonElement parallaxElement = json.get("parallax");
        if (parallaxElement != null) {
            if (JsonValues.isBoolean(parallaxElement)) {
                parallax = parallaxElement.getAsBoolean();
            } else {
                context.warn(report, "parallax", "The parallax flag must be true or false; it is treated as false");
            }
        }

        double size = 0.0;
        JsonElement sizeElement = json.get("overlay_size");
        if (sizeElement != null) {
            Double declared = JsonValues.asDouble(sizeElement);
            if (declared == null || !Double.isFinite(declared) || declared <= 0.0) {
                context.warn(report, "overlay_size", "The overlay size must be a positive number of model units;"
                        + " the geometry of the overlay bone decides it instead");
            } else if (declared > MAX_OVERLAY_SIZE) {
                context.warn(report, "overlay_size", "The overlay size " + declared + " is larger than "
                        + MAX_OVERLAY_SIZE + " model units and is clamped");
                size = MAX_OVERLAY_SIZE;
            } else {
                size = declared;
            }
        }

        boolean glow = false;
        JsonElement glowElement = json.get("glow");
        if (glowElement != null) {
            if (JsonValues.isBoolean(glowElement)) {
                glow = glowElement.getAsBoolean();
            } else {
                context.warn(report, "glow", "The glow flag must be true or false; it is treated as false");
            }
        }

        ReticleVisibility visibility = ReticleVisibility.DEFAULT;
        JsonElement visibilityElement = json.get("reticle_visibility");
        if (visibilityElement != null) {
            ReticleVisibility declared = JsonValues.isString(visibilityElement)
                    ? ReticleVisibility.lookup(visibilityElement.getAsString()) : null;
            if (declared == null) {
                context.warn(report, "reticle_visibility", "The reticle visibility must be 'aiming_only' or 'always'; '"
                        + ReticleVisibility.DEFAULT.jsonName() + "' is used instead");
            } else {
                visibility = declared;
            }
        }

        return new ReticleOverlayFeature(texture.getAsString(), bone, parallax, size, glow, visibility,
                json.deepCopy());
    }
}
