package com.arg_studios.arg_weaponry.weapon.dynamiccrosshair;


public final class DynamicCrosshairDefaults {

    public static final boolean ENABLED = true;
    public static final String CROSSHAIR_TYPE = "dynamic";
    public static final String DYNAMIC_TEXTURE = "arg_weaponry:textures/gui/crosshairs/dynamic_crosshair.png";
    public static final String STATIC_TEXTURE = "arg_weaponry:textures/gui/crosshairs/static_crosshair.png";
    public static final float STATIC_SIZE = 2.0F;
    public static final float BASE_PIXELS = 8.0F;
    public static final float DYNAMIC_SIZE = 2.0F;

    // ---------------------------------------------------------------- dynamic geometry, in GUI pixels

    public static final float ARM_LENGTH = 6.0F;

    /** The thickness of one crosshair arm, in GUI pixels. */
    public static final float ARM_THICKNESS = 2.0F;

    /** The size of the fixed centre dot, in GUI pixels. */
    public static final float CENTRE_DOT_SIZE = 2.0F;

    /** The distance between the centre dot and an arm at rest, in GUI pixels. */
    public static final float IDLE_GAP = 3.0F;

    // ---------------------------------------------------------------- animated expansion, in GUI pixels

    public static final double DEFAULT_EXPANSION = Double.NaN;
    public static final float MOVEMENT_EXPANSION = 4.0F;
    public static final float SPRINT_EXPANSION = 3.0F;
    public static final float AIRBORNE_EXPANSION = 3.0F;
    public static final float FIRING_IMPULSE = 4.0F;
    public static final float MAX_FIRING_EXPANSION = 6.0F;

    // ---------------------------------------------------------------- inertia
    public static final float DYNAMIC_INERTIA = 2.0F;
    public static final float STATIC_INERTIA = 0.0F;
    public static final double NEUTRAL_INERTIA = 2.0D;
    public static final double INERTIA_RESPONSE_STEP = 0.25D;

    // ---------------------------------------------------------------- static image drift, in GUI pixels

    public static final float STATIC_DRIFT_PIXELS = 2.0F;

    /** The response time of the static image's drift towards its target offset, in seconds; inertia scales it. */
    public static final double STATIC_DRIFT_RESPONSE = 0.18D;

    // ---------------------------------------------------------------- camera-relative inertia
    public static final float CAMERA_INERTIA = 0.0F;
    public static final float CAMERA_INERTIA_DISPLACEMENT = 3.0F;

    /**
     * The camera turn rate that reaches the full displacement of the level, in degrees per second.
     *
     * <p>Slower turns displace proportionally less, so a careful adjustment of the aim barely moves the crosshair while a fast
     * flick uses the whole allowance. The rate is derived from the frame's own rotation over its own time, which is what makes
     * the effect independent of the frame rate; the clamp on top of it keeps a teleport or a stalled frame from spiking.</p>
     */
    public static final double CAMERA_INERTIA_REFERENCE_RATE = 600.0D;

    /** The response time of the displacement following a new camera rate, in seconds. */
    public static final double CAMERA_INERTIA_ATTACK = 0.05D;

    /** The response time of the displacement returning to the centre once the camera stops, in seconds; softer than the attack. */
    public static final double CAMERA_INERTIA_RELEASE = 0.16D;

    /**
     * The largest single-frame camera rotation that still counts as turning, in degrees.
     *
     * <p>Anything larger is a discontinuity - a teleport, a respawn, a dimension change or the first frame after a world load -
     * not a turn. Such a frame is treated as no rotation at all, so the crosshair eases back instead of being thrown across the
     * screen.</p>
     */
    public static final double CAMERA_INERTIA_MAX_FRAME_ROTATION = 45.0D;

    // ---------------------------------------------------------------- smoothing, in seconds

    /**
     * The response speed of an <em>expanding</em> crosshair.
     *
     * <p>Deliberately short: opening must feel immediate, so the arms follow a new movement state within a couple of frames.
     * </p>
     */
    public static final double EXPANSION_RESPONSE = 0.08D;

    /**
     * The response speed of a <em>contracting</em> crosshair.
     *
     * <p>Deliberately longer than {@link #EXPANSION_RESPONSE}: closing is a settle, not a snap, so the arms drift back to the
     * idle gap softly instead of flicking in the instant the player stops.</p>
     */
    public static final double RECOVERY_RESPONSE = 0.24D;

    /** The response speed of a firing impulse rising towards its peak; short, so the kick still reads as a kick. */
    public static final double FIRING_ATTACK_RESPONSE = 0.02D;

    /** The response speed of the firing impulse fading away; longer, so a burst and its tail blend into one motion. */
    public static final double FIRING_RECOVERY_RESPONSE = 0.26D;

    /** The longest frame the animation integrates at once, in seconds; a stall never jumps the crosshair. */
    public static final double MAX_FRAME_SECONDS = 0.25D;

    // ---------------------------------------------------------------- movement references

    /**
     * The horizontal speed of a walking player, in blocks per tick.
     *
     * <p>Movement expansion is measured against this: walking opens the arms to {@link #MOVEMENT_EXPANSION}, sprinting
     * beyond it, and slower movement opens them proportionally less, so crouch-walking barely moves them.</p>
     */
    public static final double WALK_SPEED = 0.2158D;

    /** The fastest movement that still expands the arms, as a multiple of {@link #WALK_SPEED}. */
    public static final double MAX_SPEED_FACTOR = 1.6D;

    /** The horizontal speed above which sprinting counts, in blocks per tick. */
    public static final double SPRINT_SPEED_THRESHOLD = 0.06D;

    // ---------------------------------------------------------------- weapon spread scale

    /**
     * The weapon spread that maps to a scale of {@code 1.0}, in the units of the weapon's own {@code accuracy} block.
     *
     * <p>The authored {@code accuracy.walking} value is the framework's existing spread data, so the crosshair uses it
     * instead of inventing a second notion of accuracy: a weapon authored as more accurate opens its arms less, a looser one
     * more.</p>
     */
    public static final double SPREAD_REFERENCE = 0.7D;

    /** The smallest and largest scale the authored spread may produce. */
    public static final double MIN_SPREAD_SCALE = 0.5D;
    public static final double MAX_SPREAD_SCALE = 2.0D;

    private DynamicCrosshairDefaults() {
    }
}
