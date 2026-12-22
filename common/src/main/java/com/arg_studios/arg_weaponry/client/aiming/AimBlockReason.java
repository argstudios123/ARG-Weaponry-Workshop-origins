package com.arg_studios.arg_weaponry.client.aiming;


public enum AimBlockReason {

    /** Aiming is allowed; no reason to report. */
    NONE,

    /** Nothing is held in the main hand, or the held item is not a weapon. */
    NO_WEAPON,

    /** The weapon's {@code aiming.enabled} is {@code false} or its {@code aiming} block is missing. */
    DISABLED,

    /**
     * The weapon has no {@code aiming_view} bone and no installed attachment supplies a {@code scope_view} bone, so
     * there is no authored sight alignment to use.
     */
    NO_AIMING_BONE,

    /** The weapon's model, display or texture could not be resolved. */
    NO_MODEL,

    /** {@code aiming.no_aiming_on_inspect} is in force and an inspection is running. */
    INSPECTING,

    /** {@code aiming.no_aiming_on_reload} is in force and a reload is running. */
    RELOADING,

    /** The player is not alive. */
    NOT_ALIVE,

    /**
     * The Attachments screen is the current screen.
     *
     * <p>That screen owns the held weapon while it is open - its authored clips replace the gameplay pose and its
     * interface covers the weapon - so the aim transition must neither start nor continue for as long as it is the
     * current screen. The refusal is reported before {@link #NO_INPUT_FOCUS} so the reason names the screen that
     * caused it, and it clears the aim intent (see {@link #clearsAimIntent()}), so a latched toggle cannot survive
     * the screen and aiming resumes only through a fresh request once the screen is gone.</p>
     */
    ATTACHMENT_SCREEN,

    /** The game is not in a state where world input is read (a screen is open, the mouse is not grabbed). */
    NO_INPUT_FOCUS,

    /** The weapon is currently being drawn or holstered, so no aim transition may start or continue. */
    EQUIPPING;

    /** @return {@code true} when this reason prevents aiming. */
    public boolean blocks() {
        return this != NONE;
    }


    public boolean clearsAimIntent() {
        return switch (this) {
            // An inspection cancels the aim intent instead of suspending it, so a latched toggle cannot survive it.
            // The Attachments screen does the same: aim must be left cleanly when it opens and must not come back on
            // its own when it closes.
            case NO_WEAPON, DISABLED, NO_AIMING_BONE, NO_MODEL, NOT_ALIVE, NO_INPUT_FOCUS, INSPECTING,
                 ATTACHMENT_SCREEN -> true;
            case NONE, RELOADING, EQUIPPING -> false;
        };
    }
}
