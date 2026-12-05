package com.arg_studios.arg_weaponry.attachment.connector;

import com.arg_studios.arg_weaponry.weapon.ResourceId;

import java.util.List;

/**
 * The outcome of resolving one host's connector slots from its model.
 *
 * <h2>Why a status, and not just a list</h2>
 * <p>"The host offers no connector" and "the model could not be read" are different failures with completely different
 * remedies, and an empty list cannot tell them apart. The attachment screen used to receive the empty list and show
 * "No connectors" for all of them, which is exactly the situation in which a stale or partially installed content pack
 * hides behind a silent UI. Every step therefore reports what it found:</p>
 *
 * <ul>
 *   <li>{@link Status#RESOLVED} - the model was parsed and it does expose at least one connector;</li>
 *   <li>{@link Status#DISPLAY_UNAVAILABLE} - the definition's display document is missing or unusable, so no model can be
 *   named at all;</li>
 *   <li>{@link Status#MODEL_UNAVAILABLE} - the display names a model, but the geometry file is missing or cannot be
 *   parsed;</li>
 *   <li>{@link Status#NO_CONNECTORS} - the model loaded and contains no bone named {@code ac_<slot>} or
 *   {@code am_<slot>}. This is the one case in which the content, not the code, is the thing to look at: the model in the
 *   <em>loaded</em> pack may not be the model that was just authored.</li>
 * </ul>
 *
 * @param slots     the connector slot names, in hierarchy order; empty unless {@link #isResolved()} is true
 * @param model     the geometry resource that was resolved, or {@code null} when no model was named
 * @param boneCount how many bones the parsed model has; {@code 0} when it could not be parsed
 * @param status    what happened
 */
public record HostModelResolution(List<String> slots, ResourceId model, int boneCount, Status status) {

    /** The steps a host resolution can end in. */
    public enum Status {

        /** The model was parsed and exposes at least one connector. */
        RESOLVED,

        /** The weapon definition's display document is missing or unusable. */
        DISPLAY_UNAVAILABLE,

        /** The display names a geometry resource that is missing or unparsable. */
        MODEL_UNAVAILABLE,

        /** The geometry loaded, but no bone is named like a connector. */
        NO_CONNECTORS
    }

    public HostModelResolution {
        slots = List.copyOf(slots);
    }

    /** @return a resolution that found the given slots on the given model. */
    public static HostModelResolution resolved(List<String> slots, ResourceId model, int boneCount) {
        return new HostModelResolution(slots, model, boneCount,
                slots.isEmpty() ? Status.NO_CONNECTORS : Status.RESOLVED);
    }

    /**
     * @param model the model that could not be read, may be {@code null}
     * @return a resolution of a host whose model is missing or unparsable
     */
    public static HostModelResolution modelUnavailable(ResourceId model) {
        return new HostModelResolution(List.of(), model, 0, Status.MODEL_UNAVAILABLE);
    }

    /** @return a resolution of a host whose display document could not be read. */
    public static HostModelResolution displayUnavailable() {
        return new HostModelResolution(List.of(), null, 0, Status.DISPLAY_UNAVAILABLE);
    }

    /** @return whether the host exposed at least one connector. */
    public boolean isResolved() {
        return status == Status.RESOLVED;
    }

    /**
     * A human readable explanation for a resolution that found no slot.
     *
     * @param hostName the host, for example {@code arg_pack:m100_dmr}
     * @return the explanation, or an empty string when the host resolved
     */
    public String describeFailure(String hostName) {
        return switch (status) {
            case RESOLVED -> "";
            case DISPLAY_UNAVAILABLE -> "The weapon '" + hostName + "' declares no usable display configuration, so it"
                    + " names no model and therefore no attachment connector";
            case MODEL_UNAVAILABLE -> "The model '" + model + "' of the weapon '" + hostName + "' is missing or cannot"
                    + " be parsed, so its attachment connectors cannot be read";
            case NO_CONNECTORS -> "The model '" + model + "' of '" + hostName + "' has " + boneCount
                    + " bone(s) but none is named 'ac_<slot>' or 'am_<slot>', so the weapon offers no attachment"
                    + " connector. If the model was just authored, check that the running client loaded the edited"
                    + " content: a content pack folder that was modified locally is preserved instead of being updated";
        };
    }
}
