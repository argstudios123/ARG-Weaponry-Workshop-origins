package com.arg_studios.arg_weaponry;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;


public final class Constants {

    /** The mod id. Must match {@code mod_id} in {@code gradle.properties}. */
    public static final String MOD_ID = "arg_weaponry";

    /** The human readable mod name, used for logging. */
    public static final String MOD_NAME = "ARG Weaponry Workshop Origins";

    /** Shared logger for every ARG Weaponry subsystem. */
    public static final Logger LOG = LoggerFactory.getLogger(MOD_NAME);

    private Constants() {
    }
}
