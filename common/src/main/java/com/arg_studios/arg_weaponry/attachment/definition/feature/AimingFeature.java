package com.arg_studios.arg_weaponry.attachment.definition.feature;

import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsonValues;
import com.arg_studios.arg_weaponry.weapon.aiming.AimZoom;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The {@code Aiming} feature: the magnification levels an optical attachment offers.
 *
 * <p>Authored exactly as the shipped scope writes it:</p>
 * <pre>
 * { "feature_type": "Aiming", "zooming_levels": [1, 4, 8] }
 * </pre>
 *
 * <p>The list is ordered and every entry is a magnification factor in the same convention as
 * {@code aiming.aiming_zoom} ({@code 1} = no zoom, {@code 4} = four times). Values are validated with
 * {@link AimZoom}, so the same limits apply everywhere and no second zoom convention exists. An entry that is not a
 * usable factor is dropped and reported; a feature with no usable entry is rejected, because a zoom feature that
 * cannot zoom is a configuration error rather than a silent no-op.</p>
 *
 * <p>This record is pure data: it does not read the player, the camera or the weapon. {@code AttachmentAimZoom} (client)
 * is what turns it into the factor the existing aiming system applies.</p>
 *
 * @param zoomingLevels the validated magnification factors, in authored order, never empty
 * @param source        the authored object
 */
public record AimingFeature(List<Double> zoomingLevels, JsonObject source) implements AttachmentFeature {

    /** The documented {@code feature_type} value. */
    public static final String TYPE = "Aiming";

    /** Every property this feature accepts. */
    public static final Set<String> KEYS = Set.of("feature_type", "zooming_levels");

    public AimingFeature {
        zoomingLevels = List.copyOf(zoomingLevels);
        if (zoomingLevels.isEmpty()) {
            throw new IllegalArgumentException("An Aiming feature needs at least one zoom level");
        }
        if (source == null) {
            throw new IllegalArgumentException("An Aiming feature must keep its authored object");
        }
    }

    @Override
    public String type() {
        return TYPE;
    }

    /**
     * @return the factor used while aiming: the first authored level. A creator lists the closest magnification
     *         first, and the remaining levels are the optional stronger ones a later input can cycle through.
     */
    public double baseZoom() {
        return zoomingLevels.get(0);
    }

    /**
     * @param index a zero-based level index
     * @return the factor of that level, clamped into the list; {@link #baseZoom()} when the index is out of range
     */
    public double zoomAt(int index) {
        if (index < 0 || index >= zoomingLevels.size()) {
            return baseZoom();
        }
        return zoomingLevels.get(index);
    }

    /** @return how many magnification levels the attachment offers. */
    public int levelCount() {
        return zoomingLevels.size();
    }

    /** @return {@code true} when the attachment offers more than one magnification. */
    public boolean hasMultipleLevels() {
        return zoomingLevels.size() > 1;
    }

    /**
     * Parses one {@code Aiming} object.
     *
     * @param json    the authored object
     * @param context where it came from
     * @param report  the report to collect findings in
     * @return the feature, or {@code null} when it declares no usable level
     */
    public static AimingFeature parse(JsonObject json, FeatureContext context, ValidationReport report) {
        for (String key : json.keySet()) {
            if (!KEYS.contains(key)) {
                context.warn(report, key, "The '" + TYPE + "' feature does not know the property '" + key
                        + "' and ignores it");
            }
        }

        JsonElement levels = json.get("zooming_levels");
        if (levels == null || !levels.isJsonArray()) {
            context.error(report, "zooming_levels", "The '" + TYPE + "' feature requires a 'zooming_levels' array of"
                    + " magnification factors (for example [1, 4, 8]); the feature is ignored");
            return null;
        }

        JsonArray array = levels.getAsJsonArray();
        List<Double> accepted = new ArrayList<>(array.size());
        for (int index = 0; index < array.size(); index++) {
            JsonElement element = array.get(index);
            Double value = JsonValues.asDouble(element);
            String pointer = "zooming_levels[" + index + "]";
            if (value == null) {
                context.warn(report, pointer, "The zoom level " + JsonValues.describeType(element)
                        + " is not a number and is ignored");
                continue;
            }
            String problem = AimZoom.describeProblem(value);
            if (problem != null) {
                context.warn(report, pointer, problem + "; the level is ignored");
                continue;
            }
            double zoom = AimZoom.sanitise(value);
            if (accepted.contains(zoom)) {
                context.warn(report, pointer, "The zoom level " + zoom + " is declared twice and is only used once");
                continue;
            }
            accepted.add(zoom);
        }

        if (accepted.isEmpty()) {
            context.error(report, "zooming_levels", "The '" + TYPE + "' feature declares no usable magnification"
                    + " factor; the feature is ignored");
            return null;
        }
        return new AimingFeature(accepted, json.deepCopy());
    }
}
