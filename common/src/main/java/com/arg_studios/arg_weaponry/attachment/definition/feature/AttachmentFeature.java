package com.arg_studios.arg_weaponry.attachment.definition.feature;

import com.google.gson.JsonObject;

/**
 * One entry of a definition's {@code advanced_features} array.
 *
 * <p>A feature is data plus behaviour owned by its own type. Each implementation validates its own object and produces
 * a typed, immutable value; nothing else in the subsystem inspects the raw JSON, and no consumer switches over a
 * {@code feature_type} string. That is what keeps a new feature from becoming another branch of one enormous
 * conditional.</p>
 *
 * <p>{@link #source()} returns the authored object so a future serializer can round-trip it unchanged, exactly like
 * {@code WeaponDefinition.source()}.</p>
 */
public interface AttachmentFeature {

    /** @return the {@code feature_type} this instance was parsed from, as documented (for example {@code Aiming}). */
    String type();

    /** @return the authored JSON object, never {@code null}. */
    JsonObject source();
}
