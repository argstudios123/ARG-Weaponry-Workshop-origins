package com.arg_studios.arg_weaponry.attachment.definition.feature;

import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsonValues;
import com.arg_studios.arg_weaponry.weapon.aiming.AimZoom;
import com.arg_studios.arg_weaponry.weapon.aiming.ScopeZoomEasing;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The {@code Aiming} feature: the magnification levels an optical attachment offers, and how the player steps
 * between them.
 *
 * <p>Authored exactly as the shipped scope writes it:</p>
 * <pre>
 * {
 *   "feature_type": "Aiming",
 *   "zooming_levels": [1, 4, 8],
 *   "aiming_sensitivity_multiplier_levels": [0.8, 0.5, 0.3],
 *   "zoom_controls": { "input_mode": "scroll" },
 *   "zoom_transition": { "duration_ms": 220, "easing_in": "cubic_in", "easing_out": "cubic_out" }
 * }
 * </pre>
 *
 * <p>The zoom list is ordered and every entry is a magnification factor in the same convention as
 * {@code aiming.aiming_zoom} ({@code 1} = no zoom, {@code 4} = four times). Values are validated with
 * {@link AimZoom}, so the same limits apply everywhere and no second zoom convention exists. An entry that is not a
 * usable factor is dropped and reported; a feature with no usable entry is rejected, because a zoom feature that
 * cannot zoom is a configuration error rather than a silent no-op.</p>
 *
 * <p>This record is pure data: it does not read the player, the camera or the weapon. {@code AttachmentAimZoom} and
 * {@code ScopeZoomTransition} (client) are what turn it into the factor and sensitivity the existing aiming system
 * applies.</p>
 *
 * @param zoomingLevels          the validated magnification factors, in authored order, never empty
 * @param sensitivityMultipliers the per-level aiming sensitivity multipliers, the same length as
 *                               {@code zoomingLevels}, never empty
 * @param inputMode              how the player steps between levels; only {@link InputMode#SCROLL} is supported
 * @param transitionDurationMs   the per-step easing duration in milliseconds, always positive
 * @param easingIn               the curve used when zooming in
 * @param easingOut              the curve used when zooming out
 * @param interpolateSensitivity whether the sensitivity follows the same eased value as the zoom transition
 * @param source                 the authored object
 */
public record AimingFeature(List<Double> zoomingLevels, List<Double> sensitivityMultipliers, InputMode inputMode,
                            int transitionDurationMs, ScopeZoomEasing easingIn, ScopeZoomEasing easingOut,
                            boolean interpolateSensitivity, JsonObject source) implements AttachmentFeature {

    /** The documented {@code feature_type} value. */
    public static final String TYPE = "Aiming";

    /** Every property this feature accepts. */
    public static final Set<String> KEYS = Set.of("feature_type", "zooming_levels",
            "aiming_sensitivity_multiplier_levels", "zoom_controls", "zoom_transition");

    /** The per-step transition duration used when the definition leaves it out or gives an unusable value. */
    public static final int DEFAULT_TRANSITION_MS = 220;

    /** The weakest accepted sensitivity multiplier. */
    public static final double MIN_SENSITIVITY_MULTIPLIER = 0.05D;

    /** The strongest accepted sensitivity multiplier. */
    public static final double MAX_SENSITIVITY_MULTIPLIER = 2.0D;

    /** The easing used for zooming in when the definition leaves it out or gives an unusable value. */
    public static final ScopeZoomEasing DEFAULT_EASING_IN = ScopeZoomEasing.CUBIC_IN;

    /** The easing used for zooming out when the definition leaves it out or gives an unusable value. */
    public static final ScopeZoomEasing DEFAULT_EASING_OUT = ScopeZoomEasing.CUBIC_OUT;

    /** How the player steps between the zoom levels. Only scroll input is supported by this build. */
    public enum InputMode {
        /** The scroll wheel steps one level per debounce window. */
        SCROLL
    }

    public AimingFeature {
        zoomingLevels = List.copyOf(zoomingLevels);
        if (zoomingLevels.isEmpty()) {
            throw new IllegalArgumentException("An Aiming feature needs at least one zoom level");
        }
        sensitivityMultipliers = normaliseMultipliers(zoomingLevels.size(), sensitivityMultipliers);
        inputMode = inputMode == null ? InputMode.SCROLL : inputMode;
        transitionDurationMs = transitionDurationMs > 0 ? transitionDurationMs : DEFAULT_TRANSITION_MS;
        easingIn = easingIn == null ? DEFAULT_EASING_IN : easingIn;
        easingOut = easingOut == null ? DEFAULT_EASING_OUT : easingOut;
        if (source == null) {
            throw new IllegalArgumentException("An Aiming feature must keep its authored object");
        }
    }

    /**
     * The two-component form every caller written before the scope-transition fields existed uses.
     *
     * @param zoomingLevels the validated magnification factors
     * @param source        the authored object
     */
    public AimingFeature(List<Double> zoomingLevels, JsonObject source) {
        this(zoomingLevels, null, null, DEFAULT_TRANSITION_MS, DEFAULT_EASING_IN, DEFAULT_EASING_OUT, true, source);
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
     * @param index a zero-based level index
     * @return the aiming sensitivity multiplier of that level, clamped into the list; {@code 1.0} when the list is empty
     */
    public double sensitivityAt(int index) {
        if (sensitivityMultipliers.isEmpty()) {
            return 1.0D;
        }
        int clamped = Math.max(0, Math.min(index, sensitivityMultipliers.size() - 1));
        return sensitivityMultipliers.get(clamped);
    }

    /** @return whether the scroll wheel steps between levels. */
    public boolean usesScrollInput() {
        return inputMode == InputMode.SCROLL;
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

        JsonArray zoomArray = levels.getAsJsonArray();
        List<Double> acceptedZooms = new ArrayList<>(zoomArray.size());
        List<Integer> acceptedSourceIndices = new ArrayList<>(zoomArray.size());
        for (int index = 0; index < zoomArray.size(); index++) {
            JsonElement element = zoomArray.get(index);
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
            if (acceptedZooms.contains(zoom)) {
                context.warn(report, pointer, "The zoom level " + zoom + " is declared twice and is only used once");
                continue;
            }
            acceptedZooms.add(zoom);
            acceptedSourceIndices.add(index);
        }

        if (acceptedZooms.isEmpty()) {
            context.error(report, "zooming_levels", "The '" + TYPE + "' feature declares no usable magnification"
                    + " factor; the feature is ignored");
            return null;
        }

        List<Double> multipliers = readSensitivityMultipliers(json, context, report, zoomArray.size(),
                acceptedSourceIndices);
        InputMode mode = readZoomControls(json, context, report);
        Transition transition = readZoomTransition(json, context, report);
        return new AimingFeature(acceptedZooms, multipliers, mode, transition.durationMs(), transition.easingIn(),
                transition.easingOut(), transition.interpolateSensitivity(), json.deepCopy());
    }
    private static final Set<String> CONTROL_KEYS = Set.of("input_mode");

    private static final Set<String> TRANSITION_KEYS = Set.of("duration_ms", "easing_in", "easing_out",
            "interpolate_sensitivity");

    /**
     * Reads the per-level sensitivity multipliers, aligning them with the accepted zoom levels.
     *
     * <p>The list is aligned by the <em>authored</em> index, so a dropped zoom level also drops its multiplier instead
     * of shifting every later level. A list shorter than {@code zooming_levels} is padded with its last value (or
     * {@code 1.0} when empty); a longer list has its surplus ignored. Both cases are reported once.</p>
     */
    private static List<Double> readSensitivityMultipliers(JsonObject json, FeatureContext context,
                                                           ValidationReport report, int zoomCount,
                                                           List<Integer> acceptedSourceIndices) {
        String property = "aiming_sensitivity_multiplier_levels";
        JsonElement element = json.get(property);
        if (element == null) {
            report.info(context.packId(), context.sourceName(), context.at(property),
                    "The '" + TYPE + "' feature declares no '" + property + "'; every zoom level uses 1.0");
            return neutralMultipliers(acceptedSourceIndices.size());
        }
        if (!element.isJsonArray()) {
            context.warn(report, property, "The '" + property + "' must be an array of numbers; every zoom level"
                    + " uses 1.0");
            return neutralMultipliers(acceptedSourceIndices.size());
        }

        JsonArray array = element.getAsJsonArray();
        List<Double> parsed = new ArrayList<>(array.size());
        for (int index = 0; index < array.size(); index++) {
            JsonElement valueElement = array.get(index);
            Double value = JsonValues.asDouble(valueElement);
            String pointer = property + "[" + index + "]";
            if (value == null || !Double.isFinite(value)) {
                context.warn(report, pointer, "The sensitivity multiplier "
                        + (value == null ? JsonValues.describeType(valueElement) : "'" + value + "'")
                        + " is not a finite number; 1.0 is used");
                parsed.add(1.0D);
                continue;
            }
            if (value < MIN_SENSITIVITY_MULTIPLIER || value > MAX_SENSITIVITY_MULTIPLIER) {
                double clamped = sanitiseMultiplier(value);
                context.warn(report, pointer, "The sensitivity multiplier '" + value + "' is outside "
                        + MIN_SENSITIVITY_MULTIPLIER + ".." + MAX_SENSITIVITY_MULTIPLIER
                        + " and is clamped to " + clamped);
                parsed.add(clamped);
            } else {
                parsed.add(value);
            }
        }

        if (parsed.size() != zoomCount) {
            context.warn(report, property, "Attachment '" + attachmentLabel(context) + "' declares " + zoomCount
                    + " zooming_levels but " + parsed.size() + " " + property
                    + "; the multiplier list is padded with its last value (or 1.0 when empty) and surplus entries"
                    + " are ignored");
        }

        List<Double> aligned = new ArrayList<>(acceptedSourceIndices.size());
        double last = parsed.isEmpty() ? 1.0D : parsed.get(parsed.size() - 1);
        for (int sourceIndex : acceptedSourceIndices) {
            double value = sourceIndex < parsed.size() ? parsed.get(sourceIndex) : last;
            aligned.add(sanitiseMultiplier(value));
        }
        return aligned;
    }

    private static List<Double> neutralMultipliers(int count) {
        List<Double> neutral = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            neutral.add(1.0D);
        }
        return List.copyOf(neutral);
    }


    private static InputMode readZoomControls(JsonObject json, FeatureContext context, ValidationReport report) {
        JsonElement element = json.get("zoom_controls");
        if (element == null) {
            return InputMode.SCROLL;
        }
        if (!element.isJsonObject()) {
            context.warn(report, "zoom_controls", "The 'zoom_controls' property must be an object such as"
                    + " {\"input_mode\": \"scroll\"}; 'scroll' is used");
            return InputMode.SCROLL;
        }
        JsonObject controls = element.getAsJsonObject();
        for (String key : controls.keySet()) {
            if (!CONTROL_KEYS.contains(key)) {
                context.warn(report, "zoom_controls." + key, "The 'zoom_controls' object does not know the property '"
                        + key + "' and ignores it");
            }
        }
        JsonElement mode = controls.get("input_mode");
        if (mode == null) {
            return InputMode.SCROLL;
        }
        if (!JsonValues.isString(mode) || mode.getAsString().isBlank()) {
            context.warn(report, "zoom_controls.input_mode", "The input mode must be a non-empty string;"
                    + " 'scroll' is used");
            return InputMode.SCROLL;
        }
        String raw = mode.getAsString().trim();
        if ("scroll".equalsIgnoreCase(raw)) {
            return InputMode.SCROLL;
        }
        context.warn(report, "zoom_controls.input_mode", "The input mode '" + raw + "' is not supported;"
                + " 'scroll' is used");
        return InputMode.SCROLL;
    }

    private static Transition readZoomTransition(JsonObject json, FeatureContext context, ValidationReport report) {
        JsonElement element = json.get("zoom_transition");
        if (element == null) {
            return Transition.DEFAULTS;
        }
        if (!element.isJsonObject()) {
            context.warn(report, "zoom_transition", "The 'zoom_transition' property must be an object; the defaults"
                    + " (220 ms, cubic_in / cubic_out, sensitivity interpolation on) are used");
            return Transition.DEFAULTS;
        }
        JsonObject transition = element.getAsJsonObject();
        for (String key : transition.keySet()) {
            if (!TRANSITION_KEYS.contains(key)) {
                context.warn(report, "zoom_transition." + key, "The 'zoom_transition' object does not know the"
                        + " property '" + key + "' and ignores it");
            }
        }

        int duration = DEFAULT_TRANSITION_MS;
        JsonElement durationElement = transition.get("duration_ms");
        if (durationElement != null) {
            Integer declared = JsonValues.asInt(durationElement);
            if (declared == null || declared <= 0) {
                context.warn(report, "zoom_transition.duration_ms", "The transition duration must be a positive whole"
                        + " number of milliseconds; " + DEFAULT_TRANSITION_MS + " is used");
            } else {
                duration = declared;
            }
        }

        ScopeZoomEasing easingIn = readEasing(transition, "easing_in", DEFAULT_EASING_IN, context, report);
        ScopeZoomEasing easingOut = readEasing(transition, "easing_out", DEFAULT_EASING_OUT, context, report);
        boolean interpolate = true;
        JsonElement interpolateElement = transition.get("interpolate_sensitivity");
        if (interpolateElement != null) {
            if (JsonValues.isBoolean(interpolateElement)) {
                interpolate = interpolateElement.getAsBoolean();
            } else {
                context.warn(report, "zoom_transition.interpolate_sensitivity", "The interpolate_sensitivity flag"
                        + " must be true or false; true is used");
            }
        }
        return new Transition(duration, easingIn, easingOut, interpolate);
    }


    private static ScopeZoomEasing readEasing(JsonObject transition, String property, ScopeZoomEasing fallback,
                                              FeatureContext context, ValidationReport report) {
        JsonElement element = transition.get(property);
        if (element == null) {
            return fallback;
        }
        if (!JsonValues.isString(element) || element.getAsString().isBlank()) {
            context.warn(report, "zoom_transition." + property, "The easing name must be a non-empty string; '"
                    + fallback.canonicalName() + "' is used");
            return fallback;
        }
        String raw = element.getAsString();
        ScopeZoomEasing easing = ScopeZoomEasing.lookup(raw);
        if (easing == null) {
            context.warn(report, "zoom_transition." + property, "Unknown easing curve '" + raw + "'; '"
                    + fallback.canonicalName() + "' is used. Known curves: "
                    + String.join(", ", ScopeZoomEasing.canonicalNames()));
            return fallback;
        }
        return easing;
    }

    private static String attachmentLabel(FeatureContext context) {
        String id = context.attachmentId();
        return id == null || id.isBlank() ? context.sourceName() : id;
    }

    private static List<Double> normaliseMultipliers(int levelCount, List<Double> declared) {
        List<Double> normalised = new ArrayList<>(levelCount);
        if (declared != null) {
            for (Double value : declared) {
                normalised.add(sanitiseMultiplier(value == null ? 1.0D : value));
            }
        }
        if (normalised.isEmpty()) {
            return neutralMultipliers(levelCount);
        }
        double last = normalised.get(normalised.size() - 1);
        while (normalised.size() < levelCount) {
            normalised.add(last);
        }
        while (normalised.size() > levelCount) {
            normalised.remove(normalised.size() - 1);
        }
        return List.copyOf(normalised);
    }

    private static double sanitiseMultiplier(double value) {
        if (!Double.isFinite(value)) {
            return 1.0D;
        }
        return Math.max(MIN_SENSITIVITY_MULTIPLIER, Math.min(MAX_SENSITIVITY_MULTIPLIER, value));
    }

    /** The parsed {@code zoom_transition} values, with the documented defaults. */
    private record Transition(int durationMs, ScopeZoomEasing easingIn, ScopeZoomEasing easingOut,
                              boolean interpolateSensitivity) {

        private static final Transition DEFAULTS =
                new Transition(DEFAULT_TRANSITION_MS, DEFAULT_EASING_IN, DEFAULT_EASING_OUT, true);
    }


}
