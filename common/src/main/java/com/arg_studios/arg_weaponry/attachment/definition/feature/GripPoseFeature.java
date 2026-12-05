package com.arg_studios.arg_weaponry.attachment.definition.feature;

import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsonValues;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Locale;
import java.util.Set;

/**
 * The {@code grip_pose} feature: where a grip attachment wants the player's support hand.
 *
 * <pre>
 * {
 *   "feature_type": "grip_pose",
 *   "mode": "ik",
 *   "hand_target_bone": "hand_grip",
 *   "blend_in": 0.2,
 *   "blend_out": 0.2
 * }
 * </pre>
 *
 * <p>The locator is a bone of the <strong>attachment's own model</strong>, resolved through the connector mount and the
 * whole attachment hierarchy, so two grips can place the hand differently without a line of code. Its pivot is where the
 * support hand goes and its authored rotation tilts the hand.</p>
 *
 * <p>Nothing here knows the category {@code grips}: an attachment takes part because it declares this feature, whatever
 * its {@code attachment_category} is.</p>
 *
 * @param mode            the placement mode; only {@value #MODE_IK} is implemented by this build
 * @param handTargetBone  the locator bone of the attachment model; {@value #DEFAULT_BONE} when none is named
 * @param blendInSeconds  how long the pose takes to blend in, in seconds
 * @param blendOutSeconds how long the pose takes to blend out, in seconds
 * @param source          the authored object
 */
public record GripPoseFeature(String mode, String handTargetBone, double blendInSeconds, double blendOutSeconds,
                              JsonObject source) implements AttachmentFeature {

    /** The documented {@code feature_type} value. */
    public static final String TYPE = "grip_pose";

    /** The only mode this build implements: a rigid placement of the support arm onto the locator. */
    public static final String MODE_IK = "ik";

    /** The locator name used when a definition names none. */
    public static final String DEFAULT_BONE = "hand_grip";

    /** The documented blend duration when a definition names none. */
    public static final double DEFAULT_BLEND = 0.2D;

    /** The longest accepted blend duration, so a typo cannot make the hand crawl for a minute. */
    public static final double MAX_BLEND = 2.0D;

    /** Every property this feature accepts. */
    public static final Set<String> KEYS =
            Set.of("feature_type", "mode", "hand_target_bone", "blend_in", "blend_out");

    public GripPoseFeature {
        mode = mode == null || mode.isBlank() ? MODE_IK : mode.trim().toLowerCase(Locale.ROOT);
        handTargetBone = handTargetBone == null || handTargetBone.isBlank() ? DEFAULT_BONE : handTargetBone.trim();
        blendInSeconds = blend(blendInSeconds);
        blendOutSeconds = blend(blendOutSeconds);
        if (source == null) {
            throw new IllegalArgumentException("A grip_pose feature must keep its authored object");
        }
    }

    @Override
    public String type() {
        return TYPE;
    }

    /**
     * Parses one {@code grip_pose} object.
     *
     * @param json    the authored object
     * @param context where it came from
     * @param report  the report to collect findings in
     * @return the feature, or {@code null} when the declared mode is not implemented
     */
    public static GripPoseFeature parse(JsonObject json, FeatureContext context, ValidationReport report) {
        for (String key : json.keySet()) {
            if (!KEYS.contains(key)) {
                context.warn(report, key, "The '" + TYPE + "' feature does not know the property '" + key
                        + "' and ignores it");
            }
        }

        String mode = MODE_IK;
        JsonElement modeElement = json.get("mode");
        if (modeElement != null) {
            if (JsonValues.isString(modeElement) && !modeElement.getAsString().isBlank()) {
                mode = modeElement.getAsString().trim();
            } else {
                context.warn(report, "mode", "The grip pose mode must be a non-empty string; '" + MODE_IK
                        + "' is used instead");
            }
        }
        if (!MODE_IK.equalsIgnoreCase(mode)) {
            // A pack written for a newer build: report it and place no hand rather than guess what it means.
            context.warn(report, "mode", "The grip pose mode '" + mode + "' is not known to this build; the feature is"
                    + " ignored and the weapon's own animations place the support hand");
            return null;
        }

        String bone = DEFAULT_BONE;
        JsonElement boneElement = json.get("hand_target_bone");
        if (boneElement != null) {
            if (JsonValues.isString(boneElement) && !boneElement.getAsString().isBlank()) {
                bone = boneElement.getAsString().trim();
            } else {
                context.warn(report, "hand_target_bone", "The hand target bone must be a non-empty bone name; '"
                        + DEFAULT_BONE + "' is used instead");
            }
        }

        double blendIn = readBlend(json, "blend_in", context, report);
        double blendOut = readBlend(json, "blend_out", context, report);
        return new GripPoseFeature(mode, bone, blendIn, blendOut, json.deepCopy());
    }

    private static double readBlend(JsonObject json, String property, FeatureContext context, ValidationReport report) {
        JsonElement element = json.get(property);
        if (element == null) {
            return DEFAULT_BLEND;
        }
        Double value = JsonValues.asDouble(element);
        if (value == null || !Double.isFinite(value) || value < 0.0 || value > MAX_BLEND) {
            context.warn(report, property, "The '" + property + "' duration must be a number of seconds between 0 and "
                    + MAX_BLEND + "; " + DEFAULT_BLEND + " is used instead");
            return DEFAULT_BLEND;
        }
        return value;
    }

    private static double blend(double value) {
        return !Double.isFinite(value) || value < 0.0 ? DEFAULT_BLEND : Math.min(value, MAX_BLEND);
    }
}
