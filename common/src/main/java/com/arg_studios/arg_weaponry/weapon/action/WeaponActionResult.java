package com.arg_studios.arg_weaponry.weapon.action;


public enum WeaponActionResult {


    OK,
    INVALID_CONTEXT,
    NOT_A_WEAPON,
    INVALID_WEAPON_STATE,
    MAGAZINE_EMPTY,
    MAGAZINE_FULL,
    INSPECT_IN_PROGRESS,
    INSPECTION_UNAVAILABLE,

    UNSUPPORTED,
    PREREQUISITE_UNAVAILABLE,

    /**
     * The stored fire mode cannot be executed by this build.
     *
     * <p>Only {@code FireMode.SINGLE} is implemented. A stored {@code BURST} or {@code AUTO} is reported as
     * this value rather than being silently downgraded to a single shot, so choosing an unimplemented mode can
     * never produce a shot with the wrong cadence.</p>
     */
    FIRE_MODE_UNSUPPORTED,

    /**
     * The weapon's own rate limit rejected the request: either the configured cadence has not elapsed yet, or
     * the request repeated a sequence number that was already handled.
     *
     * <p>This is a normal, expected answer for a player who clicks faster than the weapon can fire. Nothing
     * was consumed and nothing was damaged.</p>
     */
    CADENCE_BLOCKED,

    /**
     * The connection's content-pack compatibility was never verified or was blocked, so no weapon may act on
     * it.
     *
     * <p>See {@code WeaponCompatibility}: a client that never answered the manifest handshake, or answered
     * with a different set of weapon identifiers, must not be able to fire through this system.</p>
     */
    CONTENT_MISMATCH,

    /**
     * A reloading request was made while the magazine has room but no compatible reserve ammunition is
     * carried.
     *
     * <p>Distinct from {@link #PREREQUISITE_UNAVAILABLE}: the ammunition system exists and was consulted, and
     * its answer was "nothing to load".</p>
     */
    NO_RESERVE_AMMUNITION,

    /**
     * A reload is already running for this weapon, so a firing or reloading request cannot be accepted.
     *
     * <p>Firing reports it as well: while a reload owns the weapon neither the magazine nor the reserve may
     * change, and a shot would do both.</p>
     */
    RELOAD_IN_PROGRESS,

    /**
     * The server accepted a reloading request and started a session.
     *
     * <p>This is an <em>outcome</em> rather than a validation verdict: nothing has been transferred yet and the
     * magazine is unchanged until the session completes.</p>
     */
    RELOAD_STARTED,

    /** A reload session finished and its transfer was committed. */
    RELOAD_COMPLETED,

    /**
     * A reload session ended without transferring anything: the request was superseded, the weapon or the
     * inventory changed, the player became ineligible, or the server stopped the session.
     */
    RELOAD_CANCELLED,

    /**
     * The request's sequence number does not increase for that hand, so it is a replay or a duplicate.
     *
     * <p>Reported for reloading requests; nothing is started and no state is touched.</p>
     */
    STALE_REQUEST,

    /**
     * A reloading request against a weapon whose ammunition is unlimited.
     *
     * <p>Added by Milestone 10P. Such a weapon never consumes ammunition, so there is nothing to reload: no session is
     * started, no animation or sound is played, no reserve ammunition is counted or consumed and the magazine state is
     * not touched. It is distinct from {@link #MAGAZINE_FULL} (a finite magazine that happens to be full) and from
     * {@link #UNSUPPORTED} (a weapon type that has no magazine at all), because the cause and the remedy differ: this
     * weapon is configured to need no reload at all.</p>
     */
    RELOAD_NOT_APPLICABLE,

    /**
     * The request arrived while the player's weapon is being drawn or holstered, so no action may start.
     *
     * <p>Added by the draw/holster milestone. It is the server-side answer to every action that
     * {@code DrawHolsterManager.isEquipBusy(player)} refuses: firing, reloading, inspecting and switching the firing mode.
     * Nothing is consumed and nothing is scheduled; the action may be requested again once the equip window has
     * finished.</p>
     */
    EQUIPPING,

    /**
     * The weapon forbids firing while the player is sprinting.
     *
     * <p>Produced only when the pack explicitly wrote {@code "allow_firing_when_sprinting": false} and the
     * authoritative player is sprinting. Nothing is consumed, no sound, recoil or animation is triggered, and no
     * accepted-shot result is sent. The same result stops a running automatic or burst session as soon as the player
     * starts sprinting.</p>
     */
    SPRINTING;

    /**
     * @return {@code true} only for {@link #OK}, i.e. when the validated request may be executed
     */
    public boolean isAllowed() {
        return this == OK;
    }

    /**
     * The stable wire value of this result.
     *
     * <p>Declared explicitly, never derived from {@link #ordinal()}, exactly like {@code FireMode}: a result
     * that travels between a client and a server must keep its meaning when a constant is added later. Ids are
     * never renumbered or reused.</p>
     *
     * @return the wire id, unique and stable
     */
    public int networkId() {
        return switch (this) {
            case OK -> 1;
            case INVALID_CONTEXT -> 2;
            case NOT_A_WEAPON -> 3;
            case INVALID_WEAPON_STATE -> 4;
            case MAGAZINE_EMPTY -> 5;
            case MAGAZINE_FULL -> 6;
            case UNSUPPORTED -> 7;
            case PREREQUISITE_UNAVAILABLE -> 8;
            case FIRE_MODE_UNSUPPORTED -> 9;
            case CADENCE_BLOCKED -> 10;
            case CONTENT_MISMATCH -> 11;
            case NO_RESERVE_AMMUNITION -> 12;
            case RELOAD_IN_PROGRESS -> 13;
            case RELOAD_STARTED -> 14;
            case RELOAD_COMPLETED -> 15;
            case RELOAD_CANCELLED -> 16;
            case STALE_REQUEST -> 17;
            case RELOAD_NOT_APPLICABLE -> 18;
            case INSPECT_IN_PROGRESS -> 19;
            case INSPECTION_UNAVAILABLE -> 20;
            case EQUIPPING -> 21;
            case SPRINTING -> 22;
        };
    }


    public static WeaponActionResult byNetworkId(int id) {
        for (WeaponActionResult result : values()) {
            if (result.networkId() == id) {
                return result;
            }
        }
        throw new IllegalArgumentException("Unknown weapon action result id " + id
                + "; the stream is corrupt or was written by an incompatible version");
    }
}
