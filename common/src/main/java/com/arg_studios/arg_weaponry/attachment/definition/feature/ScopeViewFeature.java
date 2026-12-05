package com.arg_studios.arg_weaponry.attachment.definition.feature;

import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsonValues;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Set;

/**
 * The {@code scope_view} feature: which texture is shown inside an optical attachment, and on which bone.
 *
 * <p>Authored exactly as the shipped scope writes it:</p>
 * <pre>
 * {
 *   "feature_type": "scope_view",
 *   "scope_overlay_texture": "textures/gui/dmr_scope_overlay.png",
 *   "overlay_bone": "scope_overlay",
 *   "parallax": true,
 *   "foreground_ring": true
 * }
 * </pre>
 *
 * <p>The texture is stored <strong>as written</strong>: a creator may use a bare path
 * ({@code textures/gui/overlay.png}, resolved inside the attachment's own namespace) or a full identifier
 * ({@code arg_pack:textures/gui/overlay.png}). Resolution belongs to the client, which knows the pack; keeping the raw
 * string here is what lets the definition be parsed and validated headlessly.</p>
 *
 * <h2>{@code parallax}</h2>
 * <p>It is parsed here and interpreted by {@code OverlaySpaces} at draw time, and for a {@code scope_view} the answer is
 * always the same: <strong>no</strong>. The mask, the vignette and the artwork are painted on the optic, so they stay attached
 * to it however the camera moves - which is what stops an installed scope's picture from sliding over its own lens. The key is
 * still accepted (and still stored) so definitions written before that rule keep loading; the drifting-reticle effect it used
 * to provide now belongs to a {@code reticle} overlay, where {@code parallax} displaces that quad and only that quad, clamped
 * to the lens and faded with the aim.</p>
 *
 * @param overlayTexture  the configured artwork, as written; blank when the optic has none
 * @param overlayBone     the plate the artwork follows; {@value #DEFAULT_BONE} when the definition names none
 * @param apertureBone    the group whose geometry is the optical opening; {@value #DEFAULT_APERTURE_BONE} by default
 * @param apertureRingBone the group that is the visible border around the opening; {@value #DEFAULT_APERTURE_RING_BONE}
 * @param parallax        whether parallax was requested, which no longer moves the mask
 * @param overlaySize     the quad's edge length in model units, or {@code 0} when the geometry decides it
 * @param foregroundRing  whether the authored {@code scope_aperture_ring} is lifted above the optical contents while
 *                        aiming; {@code true} unless a definition turns it off
 * @param source          the authored object
 */
public record ScopeViewFeature(String overlayTexture, String overlayBone, String apertureBone, String apertureRingBone,
                               boolean parallax, double overlaySize, boolean foregroundRing, JsonObject source)
        implements BoneOverlayFeature {

    /** The documented {@code feature_type} value. */
    public static final String TYPE = "scope_view";

    /** The bone name the shipped scope model uses; the default when a definition names none. */
    public static final String DEFAULT_BONE = "scope_overlay";

    /** The reserved bone name whose geometry defines where the world shows through. */
    public static final String DEFAULT_APERTURE_BONE = "scope_aperture";

    /** The reserved bone name of the visible border around the opening. */
    public static final String DEFAULT_APERTURE_RING_BONE = "scope_aperture_ring";

    /** Every property this feature accepts. */
    public static final Set<String> KEYS = Set.of("feature_type", "scope_overlay_texture", "overlay_bone", "parallax",
            "overlay_size", "aperture_bone", "aperture_ring_bone", "foreground_ring");

    /** The largest accepted quad edge, in model units (one block is 16 units). */
    public static final double MAX_OVERLAY_SIZE = 64.0;

    public ScopeViewFeature {
        overlayBone = overlayBone == null || overlayBone.isBlank() ? DEFAULT_BONE : overlayBone;
        overlayTexture = overlayTexture == null ? "" : overlayTexture.trim();
        apertureBone = apertureBone == null || apertureBone.isBlank() ? DEFAULT_APERTURE_BONE : apertureBone.trim();
        apertureRingBone = apertureRingBone == null || apertureRingBone.isBlank()
                ? DEFAULT_APERTURE_RING_BONE : apertureRingBone.trim();
        if (!Double.isFinite(overlaySize) || overlaySize < 0.0) {
            overlaySize = 0.0;
        }
        if (source == null) {
            throw new IllegalArgumentException("A scope_view feature must keep its authored object");
        }
    }

    /**
     * The five-property form every definition before the geometry-driven aperture writes; the aperture bones take their
     * documented defaults.
     *
     * @param overlayTexture the artwork, or blank for none
     * @param overlayBone    the plate bone
     * @param parallax       the requested parallax flag, which no longer moves the plate
     * @param overlaySize    the authored edge length, or {@code 0} to take it from the geometry
     * @param source         the authored object
     */
    /**
     * The six-property form that names the ring group; the foreground layer takes its documented default.
     *
     * @param overlayTexture   the artwork, or blank for none
     * @param overlayBone      the plate bone
     * @param apertureBone     the opening's group
     * @param apertureRingBone the visible border's group
     * @param parallax         the requested parallax flag, which no longer moves the plate
     * @param overlaySize      the authored edge length, or {@code 0} to take it from the geometry
     * @param source           the authored object
     */
    public ScopeViewFeature(String overlayTexture, String overlayBone, String apertureBone, String apertureRingBone,
                            boolean parallax, double overlaySize, JsonObject source) {
        this(overlayTexture, overlayBone, apertureBone, apertureRingBone, parallax, overlaySize, true, source);
    }

    public ScopeViewFeature(String overlayTexture, String overlayBone, boolean parallax, double overlaySize,
                            JsonObject source) {
        this(overlayTexture, overlayBone, DEFAULT_APERTURE_BONE, DEFAULT_APERTURE_RING_BONE, parallax, overlaySize, true,
                source);
    }

    /** @return whether this optic has lens artwork at all; an optic may rely on its aperture and ring alone. */
    public boolean hasOverlay() {
        return !overlayTexture.isBlank();
    }

    @Override
    public String type() {
        return TYPE;
    }

    /** @return whether the quad takes its size from the overlay bone's own geometry. */
    public boolean sizesFromGeometry() {
        return overlaySize <= 0.0;
    }

    /**
     * Parses one {@code scope_view} object.
     *
     * @param json    the authored object
     * @param context where it came from
     * @param report  the report to collect findings in
     * @return the feature, or {@code null} when it declares no usable texture
     */
    public static ScopeViewFeature parse(JsonObject json, FeatureContext context, ValidationReport report) {
        for (String key : json.keySet()) {
            if (!KEYS.contains(key)) {
                context.warn(report, key, "The '" + TYPE + "' feature does not know the property '" + key
                        + "' and ignores it");
            }
        }

        String texturePath = "";
        JsonElement texture = json.get("scope_overlay_texture");
        if (texture != null) {
            if (JsonValues.isString(texture)) {
                texturePath = texture.getAsString().trim();
            } else {
                context.warn(report, "scope_overlay_texture", "The overlay texture must be a string (for example"
                        + " \"textures/gui/my_scope.png\"); this optic has no lens artwork");
            }
        }
        if (texture == null && json.get("overlay_bone") == null) {
            context.warn(report, "scope_overlay_texture", "The '" + TYPE + "' feature names neither a"
                    + " 'scope_overlay_texture' nor an 'overlay_bone'; it draws nothing unless the model has a '"
                    + DEFAULT_APERTURE_BONE + "' group");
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

        String apertureBone = boneOrDefault(json, "aperture_bone", DEFAULT_APERTURE_BONE, context, report);
        String ringBone = boneOrDefault(json, "aperture_ring_bone", DEFAULT_APERTURE_RING_BONE, context, report);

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

        boolean foregroundRing = true;
        JsonElement foregroundElement = json.get("foreground_ring");
        if (foregroundElement != null) {
            if (JsonValues.isBoolean(foregroundElement)) {
                foregroundRing = foregroundElement.getAsBoolean();
            } else {
                context.warn(report, "foreground_ring", "The foreground ring flag must be true or false; it is treated as"
                        + " true");
            }
        }

        return new ScopeViewFeature(texturePath, bone, apertureBone, ringBone, parallax, size, foregroundRing,
                json.deepCopy());
    }

    /**
     * Reads one optional bone-name property.
     *
     * @param json    the authored object
     * @param key     the property
     * @param fallback the documented default
     * @param context where it came from
     * @param report  the report to warn in
     * @return the configured name, or the default when it is absent or malformed
     */
    private static String boneOrDefault(JsonObject json, String key, String fallback, FeatureContext context,
                                        ValidationReport report) {
        JsonElement element = json.get(key);
        if (element == null) {
            return fallback;
        }
        if (JsonValues.isString(element) && !element.getAsString().isBlank()) {
            return element.getAsString().trim();
        }
        context.warn(report, key, "The bone name must be a non-empty string; '" + fallback + "' is used instead");
        return fallback;
    }
}
