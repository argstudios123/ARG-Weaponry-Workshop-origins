package com.arg_studios.arg_weaponry.weapon.animation;

import com.arg_studios.arg_weaponry.weapon.model.ModelBoneNames;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;

import java.util.LinkedHashMap;
import java.util.Map;

//the first person locomotion layer
public final class MovementLayer {

    /** The documented clip suffixes, in the order they are resolved. */
    public static final String WALK_FORWARD = "walk_forward";
    public static final String WALK_BACKWARD = "walk_backward";
    public static final String WALK_LEFT = "walk_left";
    public static final String WALK_RIGHT = "walk_right";

    /** A single walking clip, used when a pack does not author the four directional ones (Point Blank's {@code walking}). */
    public static final String WALKING = "walking";

    /** The aiming walk clip (Point Blank's {@code walking_aiming}). */
    public static final String WALK_AIMING = "walk_aiming";

    public static final String RUN_START = "run_start";
    public static final String RUN = "run";
    public static final String RUN_HOLD = "run_hold";
    public static final String RUN_END = "run_end";

    /** The airborne pose while not sprinting (Point Blank's {@code off_ground}). */
    public static final String OFF_GROUND = "off_ground";

    /** The airborne pose while sprinting (Point Blank's {@code off_ground_sprinting}). */
    public static final String OFF_GROUND_SPRINTING = "off_ground_sprinting";

    /**
     * The jumping one-shots and loops.
     *
     * <p>They split Point Blank's single {@code off_ground} clip into the three phases a first-person jump really has: a
     * take-off pose, an airborne loop and a landing reaction. The legacy single-clip names stay supported and take over when a
     * pack authors no jump clips, so every existing content pack keeps its exact current behaviour.</p>
     */
    public static final String JUMP_START = "jump_start";
    public static final String JUMP_LOOP = "jump_loop";
    public static final String SPRINT_JUMP_START = "sprint_jump_start";
    public static final String SPRINT_JUMP_LOOP = "sprint_jump_loop";

    /** The landing reaction, played once when the player touches down. */
    public static final String LAND = "land";
    public static final String SPRINT_LAND = "sprint_land";

    /**
     * The rate {@code run_end} plays at.
     *
     * <p>Deliberately independent of {@link #speedScale}. The frame rate is derived from the player's <em>speed</em>, and a
     * player who released sprint is decelerating, so the multiplier sits around 0.5 at exactly the moment the recovery starts:
     * inheriting it made the authored 0.42 s run-end play over roughly 0.8 s and kept the state alive for ~15 ticks instead of
     * ~9. A transition pose is a recovery, not a gait - it plays at its authored speed.</p>
     */
    public static final double RUN_END_PLAYBACK_RATE = 1.0;

    /**
     * The rate {@code run_start} plays at.
     *
     * <p>Same rule as {@link #RUN_END_PLAYBACK_RATE}: a transition is not a gait. It must be inherited from neither the
     * walk speed nor the sprint speed multiplier. Deriving it from {@link #speedScale} made the take-off clip race through
     * its length at exactly the moment the multiplier is highest - a sprint-jump while airborne, where the horizontal speed
     * (and therefore the multiplier) is at its peak. The clip finished in a fraction of its authored duration, so
     * {@code prepareFinished} flipped almost immediately and {@code OFF_GROUND_SPRINTING} took over before the take-off had
     * visibly played - "running start plays extremely quickly before off-ground sprinting". Playing it at its authored rate
     * makes the state last its real length and keeps the airborne (and grounded) hand-over at the intended timing.</p>
     */
    public static final double RUN_START_PLAYBACK_RATE = 1.0;

    /**
     * A small multiplier on the grounded walking playback rate.
     *
     * <p>The directional walking clips share one phase that advances at the player's {@linkplain #speedScale speed}; the gait
     * is what makes the bob match the footsteps, so it stays tied to the movement. But the shipped walk clips read a touch
     * slow against the actual step cadence, so the whole shared phase plays slightly faster than the raw speed would give - a
     * modest boost that keeps all four directions (and the aiming walk) on the <em>same</em> phase, so their blend and stride
     * sync are untouched; only the common rate moves. Applied to the grounded walking states only - never to the run, the
     * airborne states or a transition clip, which have their own authored rates.</p>
     */
    public static final double WALK_PLAYBACK_RATE = 1.04;

    /** The rate the jumping clips and the landing reaction play at, for the same reason as {@link #RUN_END_PLAYBACK_RATE}. */
    public static final double JUMP_PLAYBACK_RATE = 1.0;

    /**
     * How much of the directional walking blend is mixed into a sprint pose, in {@code [0, 1]}.
     *
     * <p>The sprint family is authored as three absolute poses ({@code run_start}, {@code run}, {@code run_end}) that carry
     * no directional information of their own, while the four walking clips are the only clips that know which way the
     * player is going. Mixing a share of the walking blend into a sprint pose is therefore what lets a strafing sprint lean
     * into the strafe and, more importantly, what removes the jump between two unrelated poses when the state machine
     * crosses between the walk states and the sprint states - the walk is already part of the pose it leaves and of the
     * pose it enters.</p>
     *
     * <p>{@code 0.5} keeps the sprint readable (the authored sprint pose still owns half of every channel) while the
     * direction - and the walk's own bob - is clearly visible. It is a plain constant rather than a per-weapon property on
     * purpose: the three {@code WALKING_WITH_RUN_*} switches decide <em>whether</em> the walk is mixed in, and this decides
     * <em>how much</em>, for every weapon at once.</p>
     */
    public static final double RUN_STATE_WALK_SHARE = 0.5;

    /** How long the take-off pose cross-fades into the airborne loop, when the pack authors both. */
    public static final double JUMP_HANDOVER_SECONDS = 0.08;

    /**
     * The upward velocity a vanilla jump starts with, in blocks per tick.
     *
     * <p>The airborne clips carry their own vertical offsets, but those offsets are authored for the <em>whole</em> jump:
     * the shipped {@code jump_loop}, for example, holds its root about one unit above the idle pose for as long as the
     * player is off the ground. Applying that hold for the entire airborne period is what made the weapon look as if it was
     * floating up on its own, independent of the player's real movement. This constant turns the player's actual vertical
     * velocity into a {@code 0..1} response, so the authored vertical displacement is shown while the player is really
     * rising and settles back to the gait at the apex and during the fall.</p>
     */
    public static final double JUMP_TAKEOFF_SPEED = 0.42;

    /** How fast the vertical response follows the player's real vertical velocity, in seconds for a full change. */
    public static final double VERTICAL_RESPONSE_SECONDS = 0.10;

    /**
     * How much of the directional walking/running carry is blended onto the airborne pose, at full directional input.
     *
     * <p>The shipped walking and jumping clips both animate only the root bone, so without this the airborne clip would
     * completely erase the direction the player is still travelling in: strafing left and moving forward would look
     * identical in the air. This weight blends the carry's <em>rotation</em> and <em>horizontal</em> translation into the
     * airborne root (the vertical translation and the take-off/apex/fall response are untouched), scaled by the current
     * directional magnitude so a jump from a standstill receives none of it. It only ever touches channels the carry
     * supplies, so an airborne clip that owns a channel keeps it, and a walk-only channel still comes through.</p>
     */
    public static final double AIRBORNE_DIRECTIONAL_CARRY_WEIGHT = 0.35;

    /** How long the landing reaction takes to ease in from the pose it replaces, in seconds. */
    public static final double LAND_ENTER_SECONDS = 0.08;

    /**
     * How much of the landing reaction's authored vertical arc is kept, as a fraction of the arc from the clip's own
     * first frame to its dip.
     *
     * <p>The clips are authored to continue the airborne hold: {@code land} opens at the same height as
     * {@code jump_loop}, and {@code sprint_land} opens at the same height as {@code sprint_jump_loop}. Once the airborne
     * pose is re-based onto the gait (see {@link #JUMP_TAKEOFF_SPEED}), that opening value is no longer on screen, so the
     * reaction must be re-based onto the pose it actually replaces. This fraction then controls how deep its dip is;
     * {@code 0.5} keeps the touch-down reaction clearly visible without throwing the weapon off the screen.</p>
     */
    public static final double LAND_VERTICAL_SCALE = 0.5;

    /** How much of the landing reaction's tail is spent blending back into the locomotion pose. */
    public static final double LAND_RELEASE_SECONDS = 0.12;

    /**
     * How long the player must have been airborne for a touch-down to play a landing reaction.
     *
     * <p>A step down a half block leaves the ground for a single tick and must not fire a landing: the stabiliser already
     * keeps the <em>state</em> from flickering, and this keeps the reaction from flickering with it.</p>
     */
    public static final double LANDING_MIN_AIR_SECONDS = 0.15;

    /**
     * The cross-fade of an ordinary state change, in seconds.
     *
     * <p>Two client ticks, which is the length the reference declares for every locomotion transition except the ones around
     * {@code runningend} ({@code withTransition(from, to, 2, false)}). Short on purpose: the smoothness comes from the state
     * machine not churning, not from a long blend.</p>
     */
    public static final double TRANSITION_SECONDS = 0.10;

    /** The cross-fade into and out of {@code complete_running}, three client ticks in the reference. */
    public static final double COMPLETE_TRANSITION_SECONDS = 0.15;

    /**
     * The cross-fade into and out of an airborne state, in seconds.
     *
     * <p>An airborne hand-over is not an ordinary locomotion step: the pose on both sides of it is a different <em>kind</em>
     * of pose (a gait on the ground, a take-off or an airborne hold in the air), and the two are not planted on the same
     * footstep. The reference declares exactly that difference: its walking and running states blend into their airborne
     * forms over <strong>0.6 s</strong> ({@code context:runAnimation(..., 0.6)}) while every ordinary ground change uses
     * 0.2-0.4 s - three times slower than the rest. A two-tick fade, which is what an ordinary state change uses here, is
     * short enough that the weapon reads as being <em>replaced</em> rather than carried into the jump (and back out of it),
     * which is the "the weapon snaps when I jump / land" report. Half the reference's air blend is used: twice the ground
     * transition, long enough to read as a hand-over, and still short enough to finish inside a take-off clip's own
     * hand-over window (the shipped jumping clips are 0.42 s long and start their loop blend at 0.34 s), so the authored
     * take-off is never swallowed. This duration is used only when a transition has an airborne end; ground changes keep
     * {@link #TRANSITION_SECONDS}, and the take-off, loop and landing clips themselves are untouched (so the authored
     * jump/landing timing is preserved).
     */
    public static final double AIRBORNE_TRANSITION_SECONDS = 0.20;

    /** How long a full directional weight change takes, in seconds. */
    public static final double DIRECTION_BLEND_SECONDS = 0.20;

    /** How long the overlay takes to fade in or out, in seconds. */
    public static final double FADE_SECONDS = 0.10;

    /** How long after an action released the pose a locomotion state change is still suppressed, in seconds. */
    public static final double POST_ACTION_GRACE_SECONDS = 0.09;

    /** How fast the playback-rate multiplier follows the player's speed, in seconds for a full change. */
    public static final double SPEED_SCALE_BLEND_SECONDS = 0.15;

    /** Longest delta one update may apply, so a stall cannot jump the state machine. */
    private static final double MAX_DELTA_SECONDS = 0.1;

    /** Below this a vertical velocity counts as "no sample", which is what keeps legacy callers on the authored pose. */
    private static final double VERTICAL_VELOCITY_EPSILON = 1.0E-4;

    /** Below this a smoothed direction component counts as zero, so no pose is produced from numerical noise. */
    private static final double DIRECTION_EPSILON = 1.0E-4;

    /**
     * How much weight a direction needs before the state machine follows it.
     *
     * <p>A third of a full deflection: high enough that rapidly tapped strafes do not flip the state on every tick, low
     * enough that a deliberate direction change is picked up on the tick its weight passes it. The pose does not depend on
     * this number - it is a blend of all four clips - so the only thing it controls is which state the guards run for.</p>
     */
    private static final double DOMINANT_DIRECTION = 0.35;

    /**
     * Whether every locomotion state change is written to the log.
     *
     * <p>Off by default and enabled with {@code -Darg_weaponry.debug_locomotion=true}, the same convention the reference uses
     * for its own walking debug flag ({@code pointblank.debug.walking}). It exists because a state machine this quiet is
     * otherwise impossible to verify in a running game.</p>
     */
    private static final boolean DEBUG_LOCOMOTION = Boolean.getBoolean("arg_weaponry.debug_locomotion");

    private final Map<String, BedrockAnimation> clips = new LinkedHashMap<>();

    private final LocomotionStateMachine machine = new LocomotionStateMachine();

    /** The shared walking phase, in seconds; all four walking clips are sampled with it. */
    private double walkPhase;

    private double prepareTime;
    private double runTime;
    private double completeTime;
    private double airTime;

    /**
     * The landing reaction that is playing, or {@code null} when none is.
     *
     * <p>A reaction, not a state: the state machine never sees it, so the walking/running/sprint decisions it makes during a
     * landing are exactly the ones it would make without one. It starts on the single edge from an airborne state to a ground
     * state, plays once, and blends back into whatever the machine chose.</p>
     */
    private String landClip;

    /** How long the landing reaction has been playing, in seconds of real time. */
    private double landTime;

    /**
     * The pose the landing reaction replaces, captured on the touch-down edge.
     *
     * <p>It is the pose the jump actually ended on - after the airborne vertical response, not the clip's authored hold -
     * and is the anchor the reaction's vertical translation is re-based onto.</p>
     */
    private WeaponPose landEntryPose;

    /**
     * The landing clip's own first frame, sampled once when the reaction starts.
     *
     * <p>Subtracting it from every later sample removes the "continue the airborne hold" part of the authored clip while
     * keeping its dip and its tail.</p>
     */
    private WeaponPose landAnchorPose;

    /** The smoothed longitudinal input, {@code -1} backward to {@code 1} forward. */
    private double smoothedForward;

    /** The smoothed lateral input, {@code -1} left to {@code 1} right. */
    private double smoothedRight;

    /** The layer's fade weight, {@code 0..1}, as the current tick resolved it. */
    private double weight;

    /**
     * How long the current tick's weight change takes, in seconds.
     *
     * <p>{@link #FADE_SECONDS} for an ordinary tick, {@link #AIRBORNE_TRANSITION_SECONDS} for the tick a state change has an
     * airborne end - see {@link #update} for why the hand-over gets the longer fade.</p>
     */
    private double weightFadeSeconds = FADE_SECONDS;

    /**
     * The weight the running fade started from, the weight it is heading to, and how long it has been running.
     *
     * <p>The fade is a <em>timed</em> tween evaluated from these three numbers rather than a per-tick step of the weight
     * itself. Stepping the weight once per client tick and then interpolating between the two tick values is only continuous
     * in its value: the slope jumps at every tick boundary, and because {@link AnimationBlending#smoothstep} is applied to the
     * absolute weight rather than to a progress, the steepest part of the curve lands in the middle of a tick while the two
     * neighbouring ticks are flat. On a fast hand-over - a flight starting or stopping, a jump landing - that reads as a
     * snap-and-hitch at 60 FPS even though no frame is discontinuous. Evaluating the eased curve from real time gives the
     * same shape at 20, 60 or 240 FPS, with the zero-velocity start and end the curve exists for.</p>
     */
    private double weightFadeFrom;
    private double weightFadeTo;
    private double weightFadeElapsed;
    private double weightFadeDuration = FADE_SECONDS;

    /**
     * The weight at the start of the current tick, so a frame can be drawn <em>between</em> the two.
     *
     * <p>{@link #advanceWeight} resolves the fade once per tick, and the tick boundary is not a change of slope: the four
     * values below describe the fade that was running when this tick began, and {@link #weightAt(double)} evaluates that same
     * eased curve at the frame's own time. A fade that is retargeted at the end of the tick therefore bends on the next
     * tick's first frame instead of stepping, and a fade that starts on this tick is sampled at elapsed zero on this tick's
     * frames.</p>
     */
    private double previousWeight;

    private double previousWeightFrom;
    private double previousWeightTo;
    private double previousWeightElapsed;
    private double previousWeightDuration = FADE_SECONDS;

    /** The direction weights at the start of the current tick, for the same reason as {@link #previousWeight}. */
    private double previousSmoothedForward;
    private double previousSmoothedRight;

    /**
     * How much of the authored airborne vertical motion is currently applied, in {@code [0, 1]}.
     *
     * <p>Driven by the player's real vertical velocity, not by a clock: {@code 1} while the player is rising at the speed a
     * jump starts with, and {@code 0} at the apex, during a fall and after touch-down. This is what keeps a jump from
     * translating the weapon upwards for its whole duration - see {@link #JUMP_TAKEOFF_SPEED}.</p>
     */
    private double verticalResponse;

    /** The vertical response at the start of the current tick, so a frame can interpolate it. */
    private double previousVerticalResponse;

    /**
     * Whether an airborne sample has carried a real vertical velocity since the player left the ground.
     *
     * <p>A caller that only supplies a {@link MovementState} with the legacy constructors reports {@code 0} for the vertical
     * velocity because it has no player to read it from (the animation tester, an older call path, a headless test). Such a
     * caller must keep the authored airborne pose in full - it has not asked for the new response and it cannot distinguish
     * a take-off from an apex. A real client always supplies the value, so the first non-zero sample opts the layer into the
     * response for the rest of that airborne period.</p>
     */
    private boolean airborneVelocityObserved;

    /** The length of the tick this layer last advanced by, i.e. the span a sub-tick offset is a fraction of. */
    private double tickSeconds;

    /** The smoothed playback-rate multiplier. */
    private double speedScale = 1.0;

    /**
     * The three {@code WALKING_WITH_RUN_*} switches in force.
     *
     * <p>Fields rather than direct reads so the whole locomotion tick can be driven with either side of each switch - the
     * same seam {@code IDLE_WITH_WALKING} and its siblings use - while production always starts from the shipped constants
     * in {@link AnimationBlendSettings}.</p>
     */
    private boolean walkingWithRunStart = AnimationBlendSettings.WALKING_WITH_RUN_START;
    private boolean walkingWithRunEnd = AnimationBlendSettings.WALKING_WITH_RUN_END;
    private boolean walkingWithSprinting = AnimationBlendSettings.WALKING_WITH_SPRINTING;

    /** How long ago the overlay was last gated off by an action, in seconds. */
    private double sinceActionGate = Double.MAX_VALUE;

    /** Whether the overlay was allowed on the previous tick, so the action gate runs from its falling edge. */
    private boolean lastOverlayAllowed = true;

    /**
     * How long ago a weapon <em>draw</em> last owned the pose, in seconds (the reference's {@code POST_DRAW_LOCOMOTION_GRACE_MS}
     * clock). Reset to zero on every tick a draw is active and counts up once it stops, so the post-draw grace spans the whole
     * draw plus {@link #POST_ACTION_GRACE_SECONDS} afterwards - which is what releases the run to re-prime through
     * {@code run_start} when the draw ends instead of looping unseen under the suppressed overlay. Reset by {@link #reset()};
     * not carried across a weapon switch (the new draw starts it fresh).
     */
    private double sinceDrawActive = Double.MAX_VALUE;

    /**
     * Whether a grounded inspection should render the directional <em>walk</em> in place of the running clip.
     *
     * <p>Set by the controller while an inspection owns the pose. The locomotion state stays {@code RUNNING} (so a jump
     * still goes straight to {@code OFF_GROUND_SPRINTING}, and the sprint re-primes through {@code run_start} on exit), but
     * the pose sampled for a grounded run becomes the directional walking blend, advanced on the running clock - so a
     * sprinting player inspecting shows a slightly faster walk, smoothly, instead of the suppressed run or a snap to idle.
     * Airborne states are untouched, so an inspection in the air keeps the proper {@code OFF_GROUND}/{@code
     * OFF_GROUND_SPRINTING} pose.</p>
     */
    private boolean inspectGroundedWalk;

    /**
     * The pose that was on screen when the inspection's grounded walk was <em>engaged</em>.
     *
     * <p>The engagement is a change of a running state's pose <em>source</em> (the run loop becomes the directional walk)
     * without a change of state, so the layer's state machinery does not start a cross-fade for it and the weapon would
     * swap two unrelated poses in one frame - the reported snap when an inspection starts out of a sprint. Freezing the
     * pose that was displayed and cross-fading it into the walk makes the weapon visibly move from the sprint pose into the
     * walk (and the action's own entry fade carries the clip in parallel), while the run itself never composes under the
     * inspection afterwards.</p>
     */
    private WeaponPose inspectWalkEntryPose;

    /**
     * The walk pose a grounded inspection was still rendering when its override was withdrawn.
     *
     * <p>It is the source of the release cross-fade (see {@link #setInspectGroundedWalk}): the running state re-samples
     * itself every frame, so once the override is gone the outgoing {@code RUNNING} would return the <em>run</em> clip and
     * the weapon would cut to the lowered sprint pose. The frozen walk keeps the release continuous.</p>
     *
     * <p>The release itself is the ordinary hold edge of a pose-owning action ({@code holdJustEnded}), so a sprint that is
     * still held re-primes through {@code run_start} exactly like a reload or a draw would - the walk that was on screen is
     * the fade source of that {@code run_start}, not of the run loop (rule 1c in {@link LocomotionStateMachine}).</p>
     */
    private WeaponPose inspectWalkReleasePose;

    /**
     * The locomotion state the {@link #frozenPose} was taken from, or {@code null} when it is not a locomotion pose.
     *
     * <p>{@link LocomotionState#STANDING} and {@link LocomotionState#NONE} contribute no clip of their own: they hold the pose
     * of the state the player just left, so the gait can fade out instead of being cut. That pose still <em>is</em> the
     * previous state's pose, which matters to the action-versus-locomotion permissions: a draw that forbids the run must not
     * receive the run simply because the state machine has already relabelled it "standing". This field is the provenance
     * that {@link #poseSource()} reports; it is {@code null} for a pose that came from the weapon's own base clip (a landing
     * hold, a standing jump), which is not a locomotion contribution at all.</p>
     */
    private LocomotionState frozenPoseSource;

    /**
     * The flight flag of the previous tick, so an airborne state can tell that its pose <em>source</em> changed.
     *
     * <p>{@link LocomotionState#OFF_GROUND} renders the jumping ladder while the player is jumping and the dedicated
     * {@code off_ground} clip while they are flying. Starting or stopping flight therefore swaps the clip without changing
     * the state, and because both are the same controller no cross-fade was started: the weapon switched pose in one
     * frame. See {@link #update}.</p>
     */
    private boolean previousFlying;

    /**
     * Whether a pose-owning hold action (a draw, a reload or an inspection) owned the pose on the previous tick.
     *
     * <p>Used only to detect the touch edge: {@code holdJustEnded} becomes true for the single tick such an action stops, so
     * the state machine can re-prime a suppressed sprint through {@code run_start} the moment the action ends.</p>
     */
    private boolean previousHoldsPose;

    /** True for the single tick a draw/reload/inspection stops owning the pose (the falling edge of {@link #previousHoldsPose}). */
    private boolean holdJustEnded;

    /**
     * Whether a draw released a running sequence that has not been re-primed through {@code run_start} yet.
     *
     * <p>On the ground the release is a state change (rule 1b puts the machine in {@code STANDING}), so the sprint is
     * picked up again by the ordinary ground rules. While the player is airborne that destination would be wrong - the
     * sprint-jump pose is the correct pose - so the release cannot be expressed as a state change and is remembered here
     * instead, until the touch-down applies it (rule 9b in {@link LocomotionStateMachine}). It is cleared as soon as the
     * player is back on the ground, or as soon as a run sequence is entered again, so it can never survive into a later,
     * unrelated landing.</p>
     */
    private boolean sprintReprimePending;

    /**
     * Whether the recovery ({@code run_end}) that is playing right now was started by a reload or an inspection ending in
     * mid-air, rather than by the player releasing the sprint.
     *
     * <p>That distinction matters for the <em>last</em> hundred milliseconds of the clip. An action's exit always hands the
     * pose back to the sprint-jump hold, and the recovery is authored to settle all the way down to rest - in the shipped
     * content the two poses are several units apart. Waiting for the clip to finish and only then cross-fading to the hold
     * put that whole distance into a movement <em>after</em> the recovery, which reads as the weapon repositioning itself
     * once {@code run_end} is over. While this flag is set, {@link #pose} instead blends the sprint pose into the recovery's
     * own tail, so the clip still plays to its last frame and the pose it hands over is already the sprint pose: the state
     * change then moves nothing.</p>
     *
     * <p>A released sprint keeps the plain post-clip hand-over it always had (the flag stays false there), which is the
     * gesture the reference authored {@code run_end} for.</p>
     */
    private boolean airborneActionRecovery;

    /**
     * The state an action's airborne recovery will hand the pose to, resolved from the same facts the state machine
     * decides with: the sprint-jump pose while the run is still kept, the plain airborne hold once it is not. The recovery's
     * tail is blended towards it, so the pose it ends on is exactly the pose the hand-over lands on.
     */
    private LocomotionState airborneRecoveryTailTarget = LocomotionState.OFF_GROUND_SPRINTING;



    /**
     * The state whose controller is fading out, or {@code null} when no cross-fade is running.
     *
     * <p>This is the pose <em>source</em> of the fade, not a pose: the outgoing controller is sampled again on every frame,
     * at the same render timestamp as the incoming one, so both sides of the blend keep moving. The previous implementation
     * stored one frozen {@link WeaponPose} instead, which stalled the outgoing motion for the length of the fade and then
     * made the incoming motion catch up - the "the bob hitches when the state changes" report. See {@link #pose(double)}.</p>
     */
    private LocomotionState outgoingState;
    private double transitionElapsed;
    private double transitionDuration;

    /**
     * The exact pose that was on screen when a take-off cancelled a landing reaction, used as the fade source instead of a
     * live sample of the ground controller.
     *
     * <p>A live sample would keep advancing the landing reaction while the jump fade runs, so a player who jumps on the
     * touch-down tick would see the weapon dive with the landing clip and then rise with the take-off. Freezing the pose for
     * the {@link #TRANSITION_SECONDS} fade keeps the first frame continuous and lets the take-off take over from what the
     * player actually saw.</p>
     */
    private WeaponPose transitionFrozenPose;

    /** The pose held while airborne when the pack authors no airborne clip, or {@code null}. */
    private WeaponPose frozenPose;

    /**
     * Whether the current airborne period started from a complete standstill.
     *
     * <p>A standing jump has no movement direction, so the walk carry must not be sampled at all - not even the single
     * {@code walking} clip. The idle base pose (supplied by the controller) is the correct neutral to settle onto.</p>
     */
    private boolean standingAirborne;

    /**
     * Whether the player is genuinely off the ground this tick, taken from the stabilised {@link MovementState#airborne()}
     * fact rather than inferred from the locomotion state name.
     *
     * <p>The state table has transitional states ({@code PREPARE_RUNNING}, {@code COMPLETE_RUNNING}) that are classified as
     * "ground" states for pose sampling but can be entered <em>while the player is still in the air</em> - starting or stopping
     * a sprint mid-jump. A landing reaction and its overlay must only fire on a real touch-down, so the edge below is gated by
     * this fact instead of by {@link LocomotionState#isOffGround()} alone, which would otherwise play the landing clip the
     * moment an airborne sprint starts. This is the "single-frame ground check" that must not decide a jump.</p>
     */
    private boolean playerAirborne;

    /**
     * The walking direction the player left the ground with, so a jump can give that exact movement animation back on landing.
     *
     * <p>Captured when a walking state takes off and consumed on the touch-down edge. Without it a jump that lands on a tick
     * whose analog input is momentarily below the dead zone (a step onto a block, a dropped packet) is reconstructed as the
     * idle pose and only walks again the following tick - the "forced into idle after landing" flicker. Restoring the state
     * the player <em>had</em> keeps the jump's movement animation continuous through the whole arc.</p>
     */
    private LocomotionState preAirborneWalkState;


    /**
     * The sprinting gait pose captured on the take-off edge and held for the whole airborne period.
     *
     * <p>It is a snapshot, not a clock: the run cycle is frozen in the air, but the ground {@code RUNNING} state advances the
     * same {@code runTime} clock on the touch-down tick. Re-sampling it there would move the carry by a whole run frame at the
     * exact moment the airborne pose is still being faded out, which is a visible snap on landing. Holding the take-off pose
     * makes the airborne contribution independent of what the ground clock does.</p>
     */
    private WeaponPose sprintCarryPose;

    /** The state the previous update ended in, so an entry can be detected. */
    private LocomotionState state = LocomotionState.NONE;

    /**
     * Whether the player is flying (creative flight) rather than jumping.
     *
     * <p>Both are airborne, but only a jump has a take-off and a landing, so only a jump may use the jumping ladder. A flight
     * uses the dedicated off-ground pose for the whole airtime.</p>
     */
    private boolean flying;


    /**
     * Whether this tick's state change may be blended. Set by the entry of a state change from the default-locomotion
     * settings ({@code IDLE_WITH_WALKING}, {@code IDLE_WITH_JUMPING}, {@code WALKING_WITH_JUMPING}); {@code true} on a tick
     * without a state change and for every pair the settings leave alone (running is never gated).
     */
    private boolean transitionBlendAllowed = true;

    /**
     * Resolves the locomotion clips of one animation resource.
     *
     * @param file the weapon's animation document, may be {@code null}
     * @return whether at least one locomotion clip was found
     */
    public boolean bind(AnimationFile file) {
        clips.clear();
        reset();
        if (file == null || file.animations() == null) {
            return false;
        }
        for (String suffix : new String[]{WALK_FORWARD, WALK_BACKWARD, WALK_LEFT, WALK_RIGHT, WALKING, WALK_AIMING,
                RUN_START, RUN, RUN_HOLD, RUN_END, OFF_GROUND, OFF_GROUND_SPRINTING,
                JUMP_START, JUMP_LOOP, SPRINT_JUMP_START, SPRINT_JUMP_LOOP, LAND, SPRINT_LAND}) {
            BedrockAnimation clip = find(file.animations(), suffix);
            if (clip != null) {
                clips.put(suffix, clip);
            }
        }
        return !clips.isEmpty();
    }

    /**
     * Finds one clip by its documented suffix.
     *
     * @param animations the document's clips
     * @param suffix     the suffix to look for
     * @return the clip, or {@code null} when the document declares none
     */
    private static BedrockAnimation find(Map<String, BedrockAnimation> animations, String suffix) {
        BedrockAnimation exact = animations.get(suffix);
        if (exact != null) {
            return exact;
        }
        BedrockAnimation best = null;
        String bestName = null;
        for (Map.Entry<String, BedrockAnimation> entry : animations.entrySet()) {
            String name = entry.getKey();
            if (name == null || !name.endsWith("." + suffix)) {
                continue;
            }
            if (bestName == null || name.length() < bestName.length()) {
                best = entry.getValue();
                bestName = name;
            }
        }
        return best;
    }

    /**
     * @param suffix one of the documented suffixes
     * @return whether that clip exists in the bound resource
     */
    public boolean has(String suffix) {
        return clips.containsKey(suffix);
    }

    /** @return whether no locomotion clip is bound, so the layer can never produce a pose. */
    public boolean isEmpty() {
        return clips.isEmpty();
    }

    /** Forgets every timeline and the current state, e.g. when the weapon or the animation resource changes. */
    public void reset() {
        machine.reset();
        state = LocomotionState.NONE;
        flying = false;
        walkPhase = 0.0;
        prepareTime = 0.0;
        runTime = 0.0;
        completeTime = 0.0;
        airTime = 0.0;
        smoothedForward = 0.0;
        smoothedRight = 0.0;
        weight = 0.0;
        weightFadeSeconds = FADE_SECONDS;
        speedScale = 1.0;
        sinceActionGate = Double.MAX_VALUE;
        lastOverlayAllowed = true;
        sinceDrawActive = Double.MAX_VALUE;
        previousHoldsPose = false;
        holdJustEnded = false;
        sprintReprimePending = false;
        inspectGroundedWalk = false;
        inspectWalkReleasePose = null;
        inspectWalkEntryPose = null;
        airborneActionRecovery = false;
        previousFlying = false;
        previousWeight = 0.0;
        previousWeightElapsed = 0.0;
        weightFadeFrom = 0.0;
        weightFadeTo = 0.0;
        weightFadeElapsed = 0.0;
        weightFadeDuration = FADE_SECONDS;
        previousWeightFrom = 0.0;
        previousWeightTo = 0.0;
        previousWeightDuration = FADE_SECONDS;
        previousSmoothedForward = 0.0;
        previousSmoothedRight = 0.0;
        verticalResponse = 0.0;
        previousVerticalResponse = 0.0;
        airborneVelocityObserved = false;
        tickSeconds = 0.0;
        clearTransition();
        frozenPose = null;
        frozenPoseSource = null;
        sprintCarryPose = null;
        standingAirborne = false;
        playerAirborne = false;
        preAirborneWalkState = null;
        landClip = null;
        landTime = 0.0;
        landEntryPose = null;
        landAnchorPose = null;
    }

    /**
     * A locomotion track's state at one instant, so a weapon switch can continue it instead of restarting it.
     *
     * <p>It is deliberately a value: {@code VisualWeapon} disposes the outgoing weapon's animator (which resets its layer)
     * before the incoming weapon binds its own clips, so a live reference would already be empty by the time it could be
     * used. Holding the numbers instead makes the transfer independent of both weapons' lifetimes.</p>
     *
     * <p>The transition is <strong>not</strong> part of it: a fade belongs to the weapon that started it, and carrying it
     * would mean blending a pose the incoming weapon never drew.</p>
     *
     * @param state             the state machine's state
     * @param walkPhase         the shared walking phase
     * @param prepareTime       {@code run_start}'s playback time
     * @param runTime           {@code run}'s playback time
     * @param completeTime      {@code run_end}'s playback time
     * @param airTime           the airborne clock
     * @param smoothedForward   the smoothed longitudinal direction weight
     * @param smoothedRight     the smoothed lateral direction weight
     * @param weight            the overlay's own fade weight
     * @param speedScale        the smoothed playback-rate multiplier
     * @param sinceActionGate   how long ago an action released the pose
     * @param lastOverlayAllowed whether the overlay was allowed on the last tick
     * @param frozenPose        the pose held by a state without a clip, may be {@code null}
     * @param frozenPoseSource  the locomotion state that pose was taken from, {@code null} when it is not a locomotion pose
     * @param landClip          the landing reaction clip that is playing, may be {@code null}
     * @param landTime          how long that reaction has been playing, in seconds
     */
    public record Timeline(LocomotionState state, double walkPhase, double prepareTime, double runTime,
                           double completeTime, double airTime, double smoothedForward, double smoothedRight,
                           double weight, double speedScale, double sinceActionGate, boolean lastOverlayAllowed,
                           WeaponPose frozenPose, LocomotionState frozenPoseSource, String landClip, double landTime) {
    }

    /**
     * @return this layer's timeline, so another weapon can continue it
     */
    public Timeline timeline() {
        return new Timeline(state, walkPhase, prepareTime, runTime, completeTime, airTime, smoothedForward,
                smoothedRight, weight, speedScale, sinceActionGate, lastOverlayAllowed, frozenPose, frozenPoseSource,
                landClip, landTime);
    }

    /**
     * Continues a timeline another weapon produced.
     *
     * <p>Everything that decides <em>where</em> the locomotion is - the phase, the direction weights, the playback rate and
     * the overlay weight - is adopted; no pose is composed twice and no cross-fade is carried. The clips stay this layer's
     * own, because the two weapons may author different ones; that is also why the phase is the only thing that has to be
     * shared for the switch to be invisible.</p>
     *
     * @param timeline the timeline to continue, {@code null} is ignored
     */
    public void restore(Timeline timeline) {
        if (timeline == null) {
            return;
        }
        state = timeline.state();
        machine.seed(timeline.state());
        walkPhase = timeline.walkPhase();
        prepareTime = timeline.prepareTime();
        runTime = timeline.runTime();
        completeTime = timeline.completeTime();
        airTime = timeline.airTime();
        smoothedForward = timeline.smoothedForward();
        smoothedRight = timeline.smoothedRight();
        weight = timeline.weight();
        speedScale = timeline.speedScale();
        sinceActionGate = timeline.sinceActionGate();
        lastOverlayAllowed = timeline.lastOverlayAllowed();
        frozenPose = timeline.frozenPose();
        frozenPoseSource = timeline.frozenPoseSource();
        landClip = timeline.landClip();
        landTime = timeline.landTime();
        // The first frame of the new weapon shows exactly the pose the old one ended on: nothing is interpolated across the
        // switch, and the next tick computes its own direction and fade from there.
        previousWeight = timeline.weight();
        previousSmoothedForward = timeline.smoothedForward();
        previousSmoothedRight = timeline.smoothedRight();
        // The weight fade is adopted as settled rather than replayed: the incoming weapon takes over at the weight the
        // outgoing one was showing, so a switch cannot fade the gait in from zero on top of the cross-fade.
        weightFadeFrom = timeline.weight();
        weightFadeTo = timeline.weight();
        weightFadeElapsed = 0.0;
        weightFadeDuration = FADE_SECONDS;
        previousWeightElapsed = 0.0;
        previousWeightFrom = timeline.weight();
        previousWeightTo = timeline.weight();
        previousWeightDuration = FADE_SECONDS;
        inspectWalkReleasePose = null;
        inspectWalkEntryPose = null;
        airborneActionRecovery = false;
        sprintReprimePending = false;
        tickSeconds = 0.0;
        clearTransition();
    }

    /**
     * Advances the layer by one client tick with the overlay enabled and no weapon action owning the pose.
     *
     * @param movement     the player's movement, may be {@code null}
     * @param deltaSeconds the time the tick covered
     */
    public void update(MovementState movement, double deltaSeconds) {
        update(movement, deltaSeconds, true, false, false);
    }

    /**
     * Advances the layer by one client tick.
     *
     * @param movement       the player's movement, may be {@code null}
     * @param deltaSeconds   the time the tick covered
     * @param overlayAllowed whether the overlay may contribute right now; {@code false} while a higher-priority weapon
     *                       action owns the pose. The timelines keep advancing either way, so the movement resumes where it
     *                       was instead of restarting
     */
    public void update(MovementState movement, double deltaSeconds, boolean overlayAllowed) {
        update(movement, deltaSeconds, overlayAllowed, false, false);
    }

    /**
     * Advances the layer by one client tick.
     *
     * @param movement       the player's movement, may be {@code null}
     * @param deltaSeconds   the time the tick covered
     * @param overlayAllowed whether the overlay may contribute right now
     * @param aiming         whether the weapon is aiming, which selects the aiming walk pose
     * @param firing         whether a shot clip is playing, which suppresses starting a sprint
     */
    public void update(MovementState movement, double deltaSeconds, boolean overlayAllowed, boolean aiming,
                       boolean firing) {
        update(movement, deltaSeconds, overlayAllowed, aiming, firing, null);
    }

    /**
     * Advances the layer by one client tick, with the weapon's base (pre-overlay) pose for this tick.
     *
     * <p>The base pose is what the player sees while standing: the movement layer deliberately contributes no pose in
     * {@link LocomotionState#STANDING}, so the idle clip lives in the weapon controller. A jump from a standstill has no
     * walking gait to settle the airborne vertical response onto, and the layer's own {@code frozenPose} is either null or a
     * stale walk pose from before the player stopped. Supplying the idle base pose gives the airborne pose the correct
     * neutral height to blend towards - without adding an offset to the authored animation.</p>
     *
     * @param movement       the player's movement, may be {@code null}
     * @param deltaSeconds   the time the tick covered
     * @param overlayAllowed whether the overlay may contribute right now; a caller that needs a reduced or continued
     *                       contribution while an action owns the pose uses
     *                       {@link #update(MovementState, double, boolean, double, boolean, boolean, WeaponPose)}
     * @param aiming         whether the weapon is aiming
     * @param firing         whether a shot clip is playing
     * @param basePose       the weapon's base pose for this tick before the movement overlay, may be {@code null}
     */
    public void update(MovementState movement, double deltaSeconds, boolean overlayAllowed, boolean aiming,
                       boolean firing, WeaponPose basePose) {
        update(movement, deltaSeconds, overlayAllowed, overlayAllowed ? 1.0 : 0.0, aiming, firing, basePose);
    }

    /**
     * Advances the layer by one client tick, separating <em>whether an action owns the pose</em> from <em>how much of the
     * movement pose is wanted</em>.
     *
     * Whether an action owns the pose and how much movement is wanted are two different questions. The
     * controller uses both: {@code actionOwnsPose} drives the state machine's post-action grace, while
     * {@code weightTarget} is set to {@code 0} for reload/inspection/draw so those actions never inherit
     * the gait. Firing keeps {@code weightTarget} at {@code 1}.
     * <p>{@code actionOwnsPose} is the state machine's post-action gate: it starts the {@link #POST_ACTION_GRACE_SECONDS}
     * window in which the machine refuses to <em>enter</em> a walking state, which is the reference's "do not bob before the
     * weapon is in the hands" rule. It says nothing about a player who is <em>already</em> walking: the gait timeline must keep
     * running while an action plays, so the movement can resume in phase. The pose contribution is suppressed separately by
     * {@code weightTarget} for actions that must not blend with locomotion.</p>
     *
     * <p>{@code weightTarget} is therefore the fade target of the overlay's own contribution - {@code 1} for the full
     * movement pose, {@code 0} to fade it out, or any value in between for a caller that wants the movement to contribute
     * more weakly. It is always clamped, and it can never make the layer produce a pose where its state has none: a standing
     * player still contributes nothing, so the idle clip keeps the whole pose.</p>
     *
     * @param movement       the player's movement, may be {@code null}
     * @param deltaSeconds   the time the tick covered
     * @param actionOwnsPose whether a weapon action currently owns the pose, which starts the post-action grace
     * @param weightTarget   how much of the movement pose is wanted, in {@code [0, 1]}
     * @param aiming         whether the weapon is aiming
     * @param firing         whether a shot clip is playing
     * @param basePose       the weapon's base pose for this tick before the movement overlay, may be {@code null}
     */
    public void update(MovementState movement, double deltaSeconds, boolean actionOwnsPose, double weightTarget,
                       boolean aiming, boolean firing, WeaponPose basePose) {
        update(movement, deltaSeconds, actionOwnsPose, weightTarget, aiming, firing, basePose, false);
    }

    /**
     * The same tick, distinguishing a pose-owning <em>hold</em> action (a draw, an inspection or a reload) for the hold
     * grace.
     *
     * <p>{@code holdsPose} makes the state machine hold its grace for the whole action (plus
     * {@link #POST_ACTION_GRACE_SECONDS} afterwards) and release any running sequence so it can re-prime through
     * {@code PREPARE_RUNNING} when the action ends - the reference's {@code POST_DRAW_LOCOMOTION_GRACE_MS} behaviour applied
     * to every fully-owning action. Every other caller passes {@code false}.</p>
     *
     * @param movement       the player's movement
     * @param deltaSeconds   the tick time
     * @param actionOwnsPose whether an action owns the pose
     * @param weightTarget   how much of the movement pose is wanted, in {@code [0, 1]}
     * @param aiming         whether the weapon is aiming
     * @param firing         whether a shot clip is playing
     * @param basePose       the weapon's base pose for this tick, may be {@code null}
     * @param holdsPose      whether a pose-owning hold action (draw, inspection or reload) currently owns the pose
     */
    public void update(MovementState movement, double deltaSeconds, boolean actionOwnsPose, double weightTarget,
                       boolean aiming, boolean firing, WeaponPose basePose, boolean holdsPose) {
        update(movement, deltaSeconds, actionOwnsPose, weightTarget, aiming, firing, basePose, holdsPose, holdsPose,
                AnimationBlendSettings.IDLE_WITH_WALKING,
                AnimationBlendSettings.IDLE_WITH_JUMPING,
                AnimationBlendSettings.WALKING_WITH_JUMPING);
    }

    /**
     * The same tick, distinguishing a <em>draw</em> (which releases a run so it can re-prime at once) from the broader set of
     * pose-owning <em>hold</em> actions (draw, inspection, reload) whose run stays suppressed for the whole action and only
     * re-primes ({@code run_start}) on the tick the action ends.
     *
     * @param movement       the player's movement
     * @param deltaSeconds   the tick time
     * @param actionOwnsPose whether an action owns the pose
     * @param weightTarget   how much of the movement pose is wanted, in {@code [0, 1]}
     * @param aiming         whether the weapon is aiming
     * @param firing         whether a shot clip is playing
     * @param basePose       the weapon's base pose for this tick, may be {@code null}
     * @param drawing        whether a weapon draw currently owns the pose
     * @param holdsPose      whether a pose-owning hold action (draw, inspection or reload) currently owns the pose
     */
    public void update(MovementState movement, double deltaSeconds, boolean actionOwnsPose, double weightTarget,
                       boolean aiming, boolean firing, WeaponPose basePose, boolean drawing, boolean holdsPose) {
        update(movement, deltaSeconds, actionOwnsPose, weightTarget, aiming, firing, basePose, drawing, holdsPose,
                AnimationBlendSettings.IDLE_WITH_WALKING,
                AnimationBlendSettings.IDLE_WITH_JUMPING,
                AnimationBlendSettings.WALKING_WITH_JUMPING);
    }

    /**
     * The same tick with the default-locomotion blend settings spelled out.
     *
     * <p>Package-private on purpose: the shipped values are compile-time constants, so this is the seam a test uses to drive
     * the disabled side of {@link AnimationBlendSettings#IDLE_WITH_WALKING},
     * {@link AnimationBlendSettings#IDLE_WITH_JUMPING} and {@link AnimationBlendSettings#WALKING_WITH_JUMPING} and assert the
     * pose the renderer would compose. Production code always goes through the overload above.</p>
     *
     * @param movement           the player's movement
     * @param deltaSeconds       the client tick time
     * @param actionOwnsPose     whether a weapon action currently owns the pose
     * @param weightTarget       how much of the movement pose is wanted, in {@code [0, 1]}
     * @param aiming             whether the weapon is aiming
     * @param firing             whether a shot clip is playing
     * @param basePose           the weapon's base pose for this tick, may be {@code null}
     * @param idleWithWalking    whether the idle and walking poses may blend into each other
     * @param idleWithJumping    whether the idle and airborne poses may blend into each other
     * @param walkingWithJumping whether the walking and airborne poses may blend into each other
     */
    void update(MovementState movement, double deltaSeconds, boolean actionOwnsPose, double weightTarget,
                boolean aiming, boolean firing, WeaponPose basePose, boolean idleWithWalking,
                boolean idleWithJumping, boolean walkingWithJumping) {
        update(movement, deltaSeconds, actionOwnsPose, weightTarget, aiming, firing, basePose, false, false,
                idleWithWalking, idleWithJumping, walkingWithJumping);
    }

    /** The blend-settings tick with the draw and hold flags; the body every update overload resolves to. */
    void update(MovementState movement, double deltaSeconds, boolean actionOwnsPose, double weightTarget,
                boolean aiming, boolean firing, WeaponPose basePose, boolean drawing, boolean holdsPose,
                boolean idleWithWalking, boolean idleWithJumping, boolean walkingWithJumping) {
        update(movement, deltaSeconds, actionOwnsPose, weightTarget, aiming, firing, basePose, drawing, holdsPose,
                idleWithWalking, idleWithJumping, walkingWithJumping,
                AnimationBlendSettings.WALKING_WITH_RUN_START, AnimationBlendSettings.WALKING_WITH_RUN_END,
                AnimationBlendSettings.WALKING_WITH_SPRINTING);
    }

    /**
     * The same tick with the sprint-family walk switches spelled out.
     *
     * <p>Package-private on purpose: the shipped values are compile-time constants, so this is the seam a test uses to drive
     * either side of {@link AnimationBlendSettings#WALKING_WITH_RUN_START},
     * {@link AnimationBlendSettings#WALKING_WITH_RUN_END} and {@link AnimationBlendSettings#WALKING_WITH_SPRINTING} and
     * assert the pose the renderer would compose. Production always goes through the overload above.</p>
     *
     * @param movement             the player's movement
     * @param deltaSeconds         the client tick time
     * @param actionOwnsPose       whether a weapon action currently owns the pose
     * @param weightTarget         how much of the movement pose is wanted, in {@code [0, 1]}
     * @param aiming               whether the weapon is aiming
     * @param firing               whether a shot clip is playing
     * @param basePose             the weapon's base pose for this tick, may be {@code null}
     * @param drawing              whether a draw owns the pose
     * @param holdsPose            whether a pose-owning hold action owns the pose
     * @param idleWithWalking      whether the idle and walking poses may blend into each other
     * @param idleWithJumping      whether the idle and airborne poses may blend into each other
     * @param walkingWithJumping   whether the walking and airborne poses may blend into each other
     * @param walkingWithRunStart  whether the walk may be mixed into {@code run_start}
     * @param walkingWithRunEnd    whether the walk may be mixed into {@code run_end}
     * @param walkingWithSprinting whether the walk may be mixed into the running loop
     */
    void update(MovementState movement, double deltaSeconds, boolean actionOwnsPose, double weightTarget,
                boolean aiming, boolean firing, WeaponPose basePose, boolean drawing, boolean holdsPose,
                boolean idleWithWalking, boolean idleWithJumping, boolean walkingWithJumping,
                boolean walkingWithRunStart, boolean walkingWithRunEnd, boolean walkingWithSprinting) {
        this.walkingWithRunStart = walkingWithRunStart;
        this.walkingWithRunEnd = walkingWithRunEnd;
        this.walkingWithSprinting = walkingWithSprinting;
        MovementState current = movement == null ? MovementState.STILL : movement;
        if (clips.isEmpty()) {
            return;
        }
        double delta = Double.isFinite(deltaSeconds)
                ? Math.max(0.0, Math.min(MAX_DELTA_SECONDS, deltaSeconds)) : 0.0;
        tickSeconds = delta;
        // The values at the start of this tick, so a frame can be drawn between them and the ones this tick resolves.
        previousWeight = weight;
        previousWeightFrom = weightFadeFrom;
        previousWeightTo = weightFadeTo;
        previousWeightElapsed = weightFadeElapsed;
        previousWeightDuration = weightFadeDuration;
        previousSmoothedForward = smoothedForward;
        previousSmoothedRight = smoothedRight;
        previousVerticalResponse = verticalResponse;

        // Advance fades that were already running *before* this tick's state machine runs. A fade started by this tick
        // therefore begins at elapsed 0 on the first rendered frame and takes its full duration, instead of being advanced
        // instantly by one tick and starting halfway through (the one-tick snap at every sprint-jump take-off and
        // touch-down). The same applies to the landing reaction below.
        advanceTransition(delta);
        advanceLanding(delta);

        LocomotionIntent intent = current.intent();

        // The pose that is on screen right now, captured *before* the state machine can change it, before the direction
        // weights move, and before the flight flag can swap the airborne pose source: a cross-fade has to start from what
        // the player was looking at.
        WeaponPose outgoing = pose(0.0);
        previousFlying = flying;
        // Creative flight is airborne without a jump behind it, which is the one thing the airborne pose selection needs to
        // know: a flight must never be served the take-off ladder.
        flying = current.flying();
        advanceInput(current, intent, delta, actionOwnsPose, drawing);

        // The authored airborne displacement follows the player's real upward movement, not the airborne clock. Only the
        // rising half of a jump maps to a response: at the apex, while falling and on the ground the weapon settles onto the
        // gait it left with, so no clip can lift it independently of the player. The response is smoothed so a single noisy
        // velocity sample - the touch-down tick, a ladder, water - cannot make it jump between frames.
        boolean airborne = current.airborne();
        // Remember the true airborne fact for this tick: the landing edge and the movement preservation below must read it
        // rather than the (possibly transitional) state name.
        playerAirborne = airborne;
        double verticalVelocity = current.verticalVelocity();
        if (!airborne) {
            airborneVelocityObserved = false;
        } else if (Math.abs(verticalVelocity) > VERTICAL_VELOCITY_EPSILON) {
            airborneVelocityObserved = true;
        } else if (!airborneVelocityObserved) {
            // A caller that does not report vertical velocity (the animation tester, an older call path, a headless test)
            // cannot distinguish take-off from apex, so it keeps the authored pose in full, exactly as before. A real client
            // always reports it, and the first non-zero sample opts into the response for the rest of the jump.
            verticalResponse = 1.0;
            previousVerticalResponse = 1.0;
        }
        double verticalTarget = !airborne ? 0.0
                : airborneVelocityObserved
                        ? AnimationBlending.clamp01(verticalVelocity / JUMP_TAKEOFF_SPEED)
                        : 1.0;
        verticalResponse = AnimationBlending.approach(verticalResponse, verticalTarget, delta,
                VERTICAL_RESPONSE_SECONDS);

        // [HOLD GAIT] The exact falling edge of a pose-owning hold action (draw, reload, inspection): true for the single
        // tick the action stops, so the state machine can re-prime a suppressed sprint through PREPARE_RUNNING (rule 1c).
        // A grounded inspection is *not* special-cased here: it rendered the directional walk under the clip, and the
        // release has to hand that walk back through run_start exactly like every other action does - resuming the run
        // loop directly is the unwanted walk-to-run cross-fade. The frozen walk is the fade source (see
        // #inspectWalkReleasePose), so the release leaves the pose that was on screen and enters run_start, never the idle
        // base pose and never the run loop.
        holdJustEnded = previousHoldsPose && !holdsPose;
        previousHoldsPose = holdsPose;
        // [SPRINT RE-PRIME] A draw releases the running sequence it interrupted so the sprint comes back through run_start
        // (rule 1b -> rule 9). On the ground that release is the STANDING entry itself; in the air the sprint-jump pose
        // has to stay, so the release is only remembered and applied on the touch-down (rule 9b). Cleared below as soon as
        // the player is grounded again or the run sequence has been re-entered, so it cannot leak into a later landing.
        if (drawing && (state.isRunningSequence() || state == LocomotionState.OFF_GROUND_SPRINTING)) {
            sprintReprimePending = true;
        }

        LocomotionState previous = state;
        LocomotionStateMachine.Facts facts = factsFor(current, intent, aiming, firing, holdsPose);
        LocomotionState next = machine.update(facts);
        // [Jump preservation] A genuine touch-down must give the walking animation back instead of dropping to idle just
        // because the analog input reads as zero for the landing tick. The machine reconstructs the ground state from this
        // tick's facts, so a momentary dead-zone reading (stepping onto a block, a dropped sample, a wall push) resolves to
        // STANDING even though the player was walking a tick ago - the "forced into idle after landing" flicker. Restore the
        // direction the player actually left the ground with, but only while a movement intent is still live, so stopping on
        // purpose still ends in the idle pose.
        if (!playerAirborne && previous.isOffGround() && next == LocomotionState.STANDING
                && facts.movementIntent() && preAirborneWalkState != null) {
            next = preAirborneWalkState;
        }
        // [HOLD GAIT] A reload or an inspection suppresses the run for its whole duration (the *_WITH_SPRINTING permission),
        // so the tick it ends the machine re-primes through PREPARE_RUNNING (rule 1c) instead of snapping into the run loop.
        // The edge is computed above (before the state machine reads it); a draw is handled by its own release (rule 1b) and
        // never reaches rule 1c because it has already left the running sequence for STANDING.
        // [POST_DRAW_LOCOMOTION_GRACE] The draw-specific release lives in the state machine (rule 1b) so the machine's own
        // state advances to STANDING instead of being overridden here - an override would desync the machine's internal

        // state and it would keep returning RUNNING underneath it. The holdGrace fact and the hold walking gate are fed
        // from the layer's hold clock (see advanceInput / factsFor).
        // A weight target of 0 on a tick that still describes an airborne player means the caller suppressed the overlay for
        // the airborne category (a reload or inspection whose *_WITH_JUMPING permission is off): there is then no airborne
        // pose on screen for a landing reaction to continue.
        boolean airborneOverlayVisible = weightTarget > 0.0;
        transitionBlendAllowed = next == previous
                || allowsLocomotionBlend(previous, next, idleWithWalking, idleWithJumping, walkingWithJumping);
        // [Pose-source hand-overs] Three things change the pose a state renders without changing the state itself:
        //   - an inspection's grounded walk being <em>engaged</em> (the run loop's clips are replaced by the directional
        //     walk for as long as the override is on) or withdrawn (the walk hands back to the run loop), and
        //   - the player starting or stopping flight inside an airborne state (the jumping ladder and the dedicated
        //     off-ground clip are different clips under the same state name, so no transition was started and the weapon
        //     switched pose in a single frame).
        // Both cross-fade from the pose that was on screen: the captured run or walk for the inspection override, and the
        // pose captured at the top of this tick - before the flight flag changed the pose source - for a flight toggle.
        boolean flightToggled = next.isOffGround() && flying != previousFlying;
        if (next == previous && (inspectWalkEntryPose != null || inspectWalkReleasePose != null || flightToggled)) {
            WeaponPose frozen = inspectWalkEntryPose != null ? inspectWalkEntryPose
                    : inspectWalkReleasePose != null ? inspectWalkReleasePose : outgoing;
            boolean groundHandover = inspectWalkEntryPose != null || inspectWalkReleasePose != null;
            startPoseTransition(frozen, groundHandover ? TRANSITION_SECONDS : AIRBORNE_TRANSITION_SECONDS);
            inspectWalkEntryPose = null;
            inspectWalkReleasePose = null;
        } else if (next != previous) {
            // A state change owns its own cross-fade: `enter` consumes the *release* snapshot as that fade's source, while
            // an *entry* snapshot describes a pose source the state being entered does not render.
            inspectWalkEntryPose = null;
        }
        if (!transitionBlendAllowed) {
            // A walk pose is faded in by *two* ramps: the overlay weight (handled in advanceWeight) and the direction weights
            // (which ease every direction/stride change in advanceInput). Snapping only the first left the walk easing in as
            // if nothing had been disabled - the idle/walking setting looked inert. Snap the direction weights across the
            // gated transition too, so the pair really cuts instead of easing through a ramp the setting does not name.
            smoothedForward = current.forward();
            smoothedRight = current.right();
            previousSmoothedForward = smoothedForward;
            previousSmoothedRight = smoothedRight;
        }
        if (next != previous) {
            enter(previous, next, outgoing, basePose, airborneOverlayVisible, airborne);
            if (previous == LocomotionState.COMPLETE_RUNNING && airborneActionRecovery && next.isOffGround()) {
                // [Recovery tail] The recovery's own last frames already showed the sprint pose (see
                // withAirborneRecoveryTail), so the hand-over has to start from the pose that is on screen. Re-sampling the
                // clip's final frame instead - which the clip authors at rest - would replay the whole distance as a
                // movement *after* the recovery, which is the repositioning this removes.
                startPoseTransition(outgoing, AIRBORNE_TRANSITION_SECONDS);
            }
        }
        // [Recovery tail] Remember whether this recovery belongs to an action's exit (the hold edge) or to a released
        // sprint, so {@link #pose} can hand the pose back during the clip instead of after it. The flag lives for the whole
        // clip and is dropped the moment the recovery ends.
        if (next == LocomotionState.COMPLETE_RUNNING) {
            if (next != previous) {
                airborneActionRecovery = airborne && holdJustEnded;
            }
            if (airborneActionRecovery) {
                // The sprint pose while the run is still kept (rule 1f), the plain airborne hold otherwise (rules 3 and 12).
                airborneRecoveryTailTarget = LocomotionStateMachine.shouldKeepRunning(facts) && !facts.aiming()
                        ? LocomotionState.OFF_GROUND_SPRINTING : LocomotionState.OFF_GROUND;
            }
        } else {
            airborneActionRecovery = false;
        }
        state = next;
        // The preserved direction is single-use: once the player is back on the ground it has done its job, and a fresh
        // take-off overwrites it. Clearing it here (rather than in enter) keeps enter free of ordering assumptions.
        if (!airborne) {
            preAirborneWalkState = null;
        }
        // [SPRINT RE-PRIME] The pending release has been applied by this tick's transition as soon as the player is on the
        // ground (rule 9b reads it before the state machine runs) or as soon as a run sequence owns the state again. Keeping
        // it any longer would re-prime a sprint on an unrelated later landing.
        if (!airborne || next == LocomotionState.PREPARE_RUNNING || next == LocomotionState.RUNNING) {
            sprintReprimePending = false;
        }

        advanceClocks(next, delta);
        // The overlay's own fade across an airborne hand-over uses the cross-fade's duration. It matters most for a take-off
        // from a standstill, where there is no cross-fade source at all (STANDING contributes no pose) and this fade is
        // therefore the whole take-off blend; everywhere else it keeps the fade-out of a suppressed gait in step with the
        // state change instead of cutting it in one frame.
        weightFadeSeconds = next != previous && (previous.isOffGround() || next.isOffGround())
                ? AIRBORNE_TRANSITION_SECONDS : FADE_SECONDS;
        advanceWeight(weightTarget, delta);
    }

    /**
     * Whether the locomotion layer may blend between two states, from the default-locomotion settings.
     *
     * <p>The three settings cover the ordinary ground pairs and nothing else: idle ({@code NONE}/{@code STANDING}) with
     * walking, idle with jumping, and walking with jumping. Running is deliberately absent - the sprint sequence and its
     * sprint-jump hand-over keep their existing blending - and a change inside one category is never gated.</p>
     *
     * @param from                 the state the layer is leaving, may be {@code null}
     * @param to                   the state it is entering, may be {@code null}
     * @param idleWithWalking      {@link AnimationBlendSettings#IDLE_WITH_WALKING}
     * @param idleWithJumping      {@link AnimationBlendSettings#IDLE_WITH_JUMPING}
     * @param walkingWithJumping   {@link AnimationBlendSettings#WALKING_WITH_JUMPING}
     * @return whether the change may be cross-faded
     */
    static boolean allowsLocomotionBlend(LocomotionState from, LocomotionState to, boolean idleWithWalking,
                                         boolean idleWithJumping, boolean walkingWithJumping) {
        if (from == null || to == null) {
            return true;
        }
        boolean fromIdle = idleState(from);
        boolean toIdle = idleState(to);
        boolean fromWalking = from.isWalking();
        boolean toWalking = to.isWalking();
        boolean fromAir = from.isOffGround();
        boolean toAir = to.isOffGround();
        if ((fromIdle && toWalking) || (fromWalking && toIdle)) {
            return idleWithWalking;
        }
        if ((fromIdle && toAir) || (fromAir && toIdle)) {
            return idleWithJumping;
        }
        if ((fromWalking && toAir) || (fromAir && toWalking)) {
            return walkingWithJumping;
        }
        return true;
    }

    /**
     * @param which the state to classify; {@code null} is treated as idle
     * @return whether that state is the idle category the locomotion layer contributes nothing in
     */
    private static boolean idleState(LocomotionState which) {
        return which == null || which == LocomotionState.NONE || which == LocomotionState.STANDING;
    }

    /**
     * Builds one tick of state-machine facts.
     *
     * <p>The intent is the primary source; the analog vector is used as a fallback so a caller that only has a
     * {@link MovementState} (the animation tester, an older code path) still moves the machine.</p>
     *
     * @param movement the player's movement
     * @param intent   its intent
     * @param aiming   whether the weapon aims
     * @param firing   whether a shot clip plays
     * @return the facts, never {@code null}
     */
    private LocomotionStateMachine.Facts factsFor(MovementState movement, LocomotionIntent intent, boolean aiming,
                                                  boolean firing, boolean holdsPose) {
        boolean moving = movement.moving();
        // The *direction* a locomotion state is chosen for is the smoothed dominant direction, not the raw key: the pose is a
        // weighted blend of four clips, so it only leans towards a direction once that direction's weight is real. Reading
        // the raw keys here made rapid strafing alternate WALKING_LEFT/WALKING_RIGHT every tick, starting a cross-fade per
        // tick - the state name flickered although the pose did not. The *intent* stays raw, so leaving and entering walking
        // is still immediate.
        boolean forward = smoothedForward > DOMINANT_DIRECTION;
        boolean backward = smoothedForward < -DOMINANT_DIRECTION;
        boolean left = smoothedRight < -DOMINANT_DIRECTION;
        boolean right = smoothedRight > DOMINANT_DIRECTION;
        if (!forward && !backward && !left && !right) {
            // No weight has accumulated yet (the first tick of a movement, or a legacy caller that only supplies an analog
            // vector): fall back to the requested direction so a single-tick press is not dropped.
            forward = intent.forwardKey() || movement.forward() > 0.0;
            backward = intent.backwardKey() || movement.forward() < 0.0;
            left = intent.leftKey() || movement.right() < 0.0;
            right = intent.rightKey() || movement.right() > 0.0;
        }
        // Aiming and sprinting are mutually exclusive. The player controller and the sprint mixins stop a real sprint, and
        // these two flags are the animation-side half of the same rule: a held sprint key, a stale stabiliser grace or a
        // second mod setting the entity flag cannot make any run clip start, continue or blend in while ADS is active.
        boolean sprinting = movement.sprinting() && !aiming;
        boolean sprintIntent = (intent.sprintIntent() || movement.sprinting()) && !aiming;
        // A reload or an inspection owns the pose and freezes the gait for its whole duration (RELOADING_WITH_SPRINTING = false
        // suppresses the run; the walk override renders a walk on the ground under an inspection). While it does, a running
        // player must not drop out of the run and back in as the sprint key is tapped - that made the state oscillate
        // RUNNING -> COMPLETE_RUNNING -> WALKING -> PREPARE_RUNNING and the gait flickered under the action. Latch the sprint
        // intent for the run so the machine holds RUNNING until the action ends, where rule 1c re-primes it through
        // run_start. Only a run is latched; a walk or idle is untouched, and an airborne run keeps its own rules.
        if (holdsPose && !aiming && state.isRunningSequence()) {
            sprintIntent = true;
        }
        return new LocomotionStateMachine.Facts(true,
                intent.movementIntent() || moving,
                sprintIntent,
                forward, backward, left, right,
                moving, !movement.airborne(), sprinting, intent.slow(), aiming, firing,
                intent.offGroundAllowed(),
                sinceDrawActive <= POST_ACTION_GRACE_SECONDS || sinceActionGate <= POST_ACTION_GRACE_SECONDS,
                sinceDrawActive <= POST_ACTION_GRACE_SECONDS,
                holdJustEnded,
                sprintReprimePending,
                isFinished(LocomotionState.PREPARE_RUNNING), isFinished(LocomotionState.COMPLETE_RUNNING));
    }

    /**
     * Advances the direction weights, the playback-rate multiplier and the post-action gate.
     *
     * @param movement       the player's movement
     * @param intent         its intent
     * @param delta          the clamped tick time
     * @param overlayAllowed whether the overlay may contribute right now
     * @param drawing        whether a weapon draw currently owns the pose; this drives the draw-specific locomotion grace
     */
    private void advanceInput(MovementState movement, LocomotionIntent intent, double delta,
                              boolean overlayAllowed, boolean drawing) {
        if (movement.moving()) {
            // A direction change is a weight change, never a clip change: the four clips share one phase, so a diagonal or
            // a reversal passes through intermediate poses instead of switching animations.
            smoothedForward = AnimationBlending.approach(smoothedForward, movement.forward(), delta,
                    DIRECTION_BLEND_SECONDS);
            smoothedRight = AnimationBlending.approach(smoothedRight, movement.right(), delta,
                    DIRECTION_BLEND_SECONDS);
        }
        // Not moving, but still in a walking state (pushing a wall): the last direction is held, exactly like the
        // reference holds its walking clip while the state does not change.
        speedScale = AnimationBlending.approach(speedScale, intent.speedScale(), delta, SPEED_SCALE_BLEND_SECONDS);
        // The generic action gate still starts on the falling edge of overlay ownership; it is what the historical
        // "post-action" window used. It is retained for the state machine's ordinary rules, but the draw grace below is the
        // one that spans a whole draw.
        sinceActionGate = !overlayAllowed && lastOverlayAllowed
                ? 0.0
                : Math.min(Double.MAX_VALUE, sinceActionGate + delta);
        lastOverlayAllowed = overlayAllowed;
        // [POST_DRAW_LOCOMOTION_GRACE] The draw grace is refreshed on every tick the draw owns the pose and only starts
        // counting once the draw stops, exactly like the reference's lastDrawActiveTs. That makes it span the whole draw (a
        // run cannot start unseen under it) plus POST_ACTION_GRACE_SECONDS of settle afterwards, which is what lets the
        // released run re-prime through run_start when the draw ends.
        sinceDrawActive = drawing ? 0.0 : Math.min(Double.MAX_VALUE, sinceDrawActive + delta);
    }

    /**
     * Handles the entry into a state: which clock it starts at, and how long the cross-fade is.
     *
     * <h2>Running-end carryover</h2>
     * <p>{@code run_start} and {@code run_end} are authored as mirror images of each other: the first raises the weapon from
     * rest into the running pose, the second lowers it back. When a sprint is released during the prepare phase, the
     * reference starts {@code runningend} at the <em>complement</em> of the prepare phase
     * ({@code computeRunningEndCarryoverOffsetFraction} returns {@code 1 - currentTime / length}), so the pose at the switch
     * instant is the pose the run-end passes through. Playing it from zero instead would snap the weapon back to the running
     * pose first - the "sprint abort jump" this method removes.</p>
     *
     * @param previous the state the layer was in
     * @param next     the state it entered
     * @param outgoing the pose that was on screen before this tick, may be {@code null}
     * @param basePose the weapon's base pose for this tick, used when a standing jump has no movement pose, may be
     *                 {@code null}
     * @param airborneOverlayVisible whether the airborne overlay was composed on the tick that just ended; a landing
     *                               reaction is only started when there was an airborne pose on screen to continue
     * @param airborne               whether the player is genuinely off the ground this tick, from the stabilised movement
     *                               fact; a landing reaction only fires on a real touch-down ({@code !airborne}), never when
     *                               leaving an airborne state for a transitional one (an airborne sprint start or stop)
     */
    private void enter(LocomotionState previous, LocomotionState next, WeaponPose outgoing, WeaponPose basePose,
                       boolean airborneOverlayVisible, boolean airborne) {
        // A frozen take-off source belongs to one transition only. Any new state change replaces it - except the walk an
        // inspection was still rendering when its override was withdrawn (see setInspectGroundedWalk): that snapshot is
        // exactly what the release cross-fade has to start from, and the outgoing state cannot be re-sampled for it.
        transitionFrozenPose = inspectWalkReleasePose;
        inspectWalkReleasePose = null;
        switch (next) {
            case WALKING, WALKING_AIMING, WALKING_BACKWARD, WALKING_LEFT, WALKING_RIGHT -> {
                // A new walk starts at the authored first frame; a landing resumes the frozen stride, a direction change keeps
                // the phase it already has, and leaving the running-end recovery keeps it too: the player was walking before the
                // sprint, so restarting the cycle at frame zero there would be a visible snap at the end of every sprint.
                if (!previous.isWalking() && previous != LocomotionState.OFF_GROUND
                        && previous != LocomotionState.COMPLETE_RUNNING) {
                    walkPhase = 0.0;
                }
            }
            case PREPARE_RUNNING -> prepareTime = 0.0;
            case RUNNING -> {
                if (previous != LocomotionState.OFF_GROUND_SPRINTING) {
                    // A fresh run starts at its first frame; a landing continues the cycle it left.
                    runTime = 0.0;
                }
            }
            case COMPLETE_RUNNING -> {
                if (previous == LocomotionState.PREPARE_RUNNING) {
                    double reached = AnimationBlending.clamp01(fraction(prepareTime, length(RUN_START)));
                    completeTime = (1.0 - reached) * length(RUN_END);
                } else {
                    completeTime = 0.0;
                }
            }
            case OFF_GROUND, OFF_GROUND_SPRINTING -> {
                // The airborne clock belongs to the jump, not to the state name: a jump that turns into a sprint-jump (or back)
                // keeps the phase it has instead of replaying the take-off pose. A sprint released in the air plays the
                // running-end recovery first and only then returns here (COMPLETE_RUNNING -> OFF_GROUND); that is still the
                // same airborne period, so it is treated as a continuation too - the jump loop resumes where it paused instead
                // of the take-off replaying.
                boolean airborneContinuation = previous.isOffGround()
                        || previous == LocomotionState.COMPLETE_RUNNING;
                if (!airborneContinuation) {
                    airTime = 0.0;
                    // Remember the walking direction the player left the ground with, so the touch-down can hand that exact
                    // movement animation back instead of reconstructing it from a possibly-zero landing-tick input.
                    preAirborneWalkState = previous.isWalking() ? previous : null;
                    // A jump from a complete standstill has no movement direction. The direction weights are deliberately
                    // held while a walking state pushes a wall, so without this they would still describe the walk the
                    // player stopped from and pick the walk clip as the carry instead of the idle base pose.
                    standingAirborne = previous == LocomotionState.STANDING;
                    if (standingAirborne) {
                        smoothedForward = 0.0;
                        smoothedRight = 0.0;
                        previousSmoothedForward = 0.0;
                        previousSmoothedRight = 0.0;
                    }
                    // Snapshot the sprinting gait before any clock advances. It is the pose the airborne overlay settles
                    // onto, and it must not change while the ground RUNNING clock is alive again on the landing tick.
                    sprintCarryPose = next == LocomotionState.OFF_GROUND_SPRINTING ? runningCarry() : null;
                }
                // Held only if the pack authors no airborne clip for this state, so a jump never loses the weapon pose.
                // A jump from STANDING has no movement pose of its own (the idle base owns it, and outgoing may be null or a
                // stale walk pose from before the player stopped), so the base pose is the correct carry to settle onto.
                // Only the *root* channel of the idle base pose is kept: the idle clip's hands, bolt, ads_offset and every
                // other bone belong to the base clip the movement layer rides on, and carrying them here would let this
                // layer add them a second time (the arm twitch at Jump Start). See rootOnlyPose.
                frozenPose = previous == LocomotionState.STANDING ? rootOnlyPose(basePose) : outgoing;
                // Only the pose of the state the player actually left is a locomotion contribution; the idle base pose that
                // a jump from a standstill carries is not (see frozenPoseSource).
                frozenPoseSource = previous == LocomotionState.STANDING ? null : sourceOf(previous);
                // A new jump keeps the landing reaction alive for the length of the take-off fade: the outgoing ground pose
                // must still include it (with the same re-based anchor) or the first frame of the jump would step from the
                // landing pose to the run pose. It cannot overlay the airborne pose itself - overlayLanding is gated by the
                // state that produced the pose - and the next touch-down replaces it through startLanding.
                if (landClip != null) {
                    // A jump on the touch-down tick: freeze the pose that is on screen and stop the reaction, so the fade
                    // source cannot keep diving with the landing clip while the take-off rises.
                    transitionFrozenPose = outgoing;
                    landClip = null;
                    landTime = 0.0;
                    landEntryPose = null;
                    landAnchorPose = null;
                }
            }
            case NONE, STANDING -> {
                // The idle base clip owns the pose from here, but the layer still has to fade *out* of the walk it was
                // playing: keeping the last pose as the source of that fade is what stops a walk from being cut to idle.
                // A touch-down is different: `outgoing` is the airborne pose, and keeping it here would make the landing
                // reaction's release blend back into that jump pose - the weapon would visibly replay the jump after it
                // had already landed. The idle base pose is the correct target for the landing tail, so the movement layer
                // is fully out of the way once the reaction ends. Only its root channel is kept (see rootOnlyPose), so the
                // idle's hands and other bones are never added a second time under the base clip.
                frozenPose = previous.isOffGround() ? rootOnlyPose(basePose) : outgoing;
                // A landing tail holds the weapon's own root, not a locomotion pose; anything else holds the pose of the state
                // the player just left, and that pose keeps its category (see poseSource).
                frozenPoseSource = previous.isOffGround() ? null : sourceOf(previous);
            }
        }
        if (previous.isOffGround() && !next.isOffGround() && next != LocomotionState.NONE) {
            // The single touch-down edge. `airTime` still holds the airtime that just ended, which is what decides whether
            // this was a jump or a step down a slab.
            standingAirborne = false;
            // A landing reaction is a *touch-down*: the player must be genuinely on the ground now, not merely leaving an
            // airborne state for a transitional one. Starting a sprint in the air (OFF_GROUND -> PREPARE_RUNNING) and
            // stopping one (OFF_GROUND_SPRINTING -> COMPLETE_RUNNING) both leave the airborne *states* while the feet are
            // still in the air; firing the reaction there is exactly the "Landing plays while airborne" bug. The true
            // airborne fact - not the state name - decides it, so a single-frame ground reading can never trigger a landing.
            if (airborneOverlayVisible && !airborne) {
                startLanding(previous == LocomotionState.OFF_GROUND_SPRINTING, outgoing);
            }
            // The reaction continues the airborne pose that was on screen. When the caller suppressed the overlay for the
            // whole airborne period - a reload or an inspection whose *_WITH_JUMPING permission is off - there was no
            // airborne pose to continue: the landing clip opens on the authored airborne hold, so playing it would drag the
            // jump back into the action and its release would settle onto that action pose a second time. Nothing to
            // continue, no reaction.
        }
        double duration = next == LocomotionState.COMPLETE_RUNNING || previous == LocomotionState.COMPLETE_RUNNING
                ? COMPLETE_TRANSITION_SECONDS : TRANSITION_SECONDS;
        boolean airborneEdge = previous.isOffGround() || next.isOffGround();
        if (airborneEdge) {
            // Leaving or reaching the ground is a different kind of hand-over; see AIRBORNE_TRANSITION_SECONDS.
            duration = AIRBORNE_TRANSITION_SECONDS;
        }
        startTransition(previous, next, outgoing, transitionBlendAllowed ? duration : 0.0);
        if (DEBUG_LOCOMOTION) {
            com.arg_studios.arg_weaponry.Constants.LOG.info(
                    "[ARG] Locomotion {} -> {} (walk {}s, prepare {}s, run {}s, complete {}s, speed x{})",
                    previous, next, walkPhase, prepareTime, runTime, completeTime, speedScale);
        }
    }

    /**
     * Advances the clocks the current state uses.
     *
     * <p>A clock that the current state does not use is not advanced and not reset, which is what makes the walk survive a
     * jump and the run survive a sprint-jump: the state that comes back finds its phase where it left it.</p>
     *
     * @param state the state this tick is in
     * @param delta the clamped tick time
     */
    private void advanceClocks(LocomotionState state, double delta) {
        double walkBefore = walkPhase;
        double prepareBefore = prepareTime;
        double runBefore = runTime;
        double completeBefore = completeTime;
        double airBefore = airTime;
        // Every clock advances at the rate it plays at, and the renderer scales its partial-tick offset by the same rate (see
        // pose), which is what keeps one timeline across a tick boundary for each of them.
        advanceClock(state, delta * clockRate(state));
        if (outgoingState != null && controllerOf(outgoingState) != controllerOf(state)) {
            // Controller-to-controller blending: while the fade runs, the outgoing controller keeps playing, so the pose it
            // contributes is a live sample and not a snapshot of the instant the state changed.
            advanceClock(outgoingState, delta * clockRate(outgoingState));
        }
        reportKeyframes(state, walkBefore, prepareBefore, runBefore, completeBefore, airBefore);
    }

    /**
     * Reports the effect keyframes the clips of the current state have just reached.
     *
     * <p>The same rule as everywhere else in the engine: a keyframe belongs to the clip that carries it, so
     * {@code walk_forward}'s keyframes fire while the walk that plays {@code walk_forward} is advancing, an animation
     * nobody plays fires nothing, and the clips of the state being faded <em>out</em> are not reported - an outgoing
     * clip is no longer the animation being played. A layer that contributes nothing fires nothing either.</p>
     *
     * @param state          the state this tick is in
     * @param walkBefore     the walking phase before this tick
     * @param prepareBefore  the run-start time before this tick
     * @param runBefore      the run cycle time before this tick
     * @param completeBefore the run-end time before this tick
     * @param airBefore      the airborne time before this tick
     */
    private void reportKeyframes(LocomotionState state, double walkBefore, double prepareBefore, double runBefore,
                                 double completeBefore, double airBefore) {
        switch (state) {
            case WALKING, WALKING_BACKWARD, WALKING_LEFT, WALKING_RIGHT, WALKING_AIMING -> {
                reportDirectionalKeyframes(walkBefore, walkPhase);
                if (state == LocomotionState.WALKING_AIMING) {
                    reportClipKeyframes(WALK_AIMING, walkBefore, walkPhase, isLooping(WALK_AIMING));
                }
            }
            case PREPARE_RUNNING -> reportClipKeyframes(RUN_START, prepareBefore, prepareTime, isLooping(RUN_START));
            case RUNNING -> {
                if (inspectGroundedWalk) {
                    reportDirectionalKeyframes(runBefore, walkPhase);
                } else {
                    reportClipKeyframes(RUN, runBefore, runTime, isLooping(RUN));
                }
            }
            case COMPLETE_RUNNING -> reportClipKeyframes(RUN_END, completeBefore, completeTime, isLooping(RUN_END));
            case OFF_GROUND -> reportAirborneKeyframes(airBefore, airTime, false);
            case OFF_GROUND_SPRINTING -> reportAirborneKeyframes(airBefore, airTime, true);
            case NONE, STANDING -> {
                // No locomotion clip is playing: the base clip owns the pose and reports its own keyframes.
            }
        }
    }

    /** Reports the keyframes of the walking blend: only the directional clips the player is actually moving in. */
    private void reportDirectionalKeyframes(double before, double after) {
        boolean forward = smoothedForward > DIRECTION_EPSILON;
        boolean backward = smoothedForward < -DIRECTION_EPSILON;
        boolean leftward = smoothedRight < -DIRECTION_EPSILON;
        boolean rightward = smoothedRight > DIRECTION_EPSILON;
        if (!forward && !backward && !leftward && !rightward) {
            reportClipKeyframes(WALKING, before, after, isLooping(WALKING));
            return;
        }
        if (forward) {
            reportClipKeyframes(WALK_FORWARD, before, after, isLooping(WALK_FORWARD));
        }
        if (backward) {
            reportClipKeyframes(WALK_BACKWARD, before, after, isLooping(WALK_BACKWARD));
        }
        if (leftward) {
            reportClipKeyframes(WALK_LEFT, before, after, isLooping(WALK_LEFT));
        }
        if (rightward) {
            reportClipKeyframes(WALK_RIGHT, before, after, isLooping(WALK_RIGHT));
        }
    }

    /** Reports the keyframes of the airborne ladder the state plays. */
    private void reportAirborneKeyframes(double before, double after, boolean sprinting) {
        String start = sprinting ? SPRINT_JUMP_START : JUMP_START;
        String loop = sprinting ? SPRINT_JUMP_LOOP : JUMP_LOOP;
        String legacy = sprinting ? OFF_GROUND_SPRINTING : OFF_GROUND;
        reportClipKeyframes(start, before, after, isLooping(start));
        reportClipKeyframes(loop, before, after, isLooping(loop));
        reportClipKeyframes(legacy, before, after, isLooping(legacy));
    }

    /**
     * Reports the keyframes of one clip over the span its clock covered this tick.
     *
     * @param name   the clip's name in the loaded set
     * @param from   the clock before the tick
     * @param to     the clock after the tick
     * @param looped whether the clip loops, in which case the clocks are reduced to its length so that a wrap is
     *               reported as a wrap
     */
    private void reportClipKeyframes(String name, double from, double to, boolean looped) {
        BedrockAnimation clip = clips.get(name);
        if (clip == null || !clip.hasKeyframes() || weight <= 0.0) {
            return;
        }
        double length = clip.lengthSeconds();
        if (looped && length > 0.0) {
            from = from - length * Math.floor(from / length);
            to = to - length * Math.floor(to / length);
        }
        AnimationKeyframes.advance(clip, from, to, looped);
    }

    /**
     * One sprint-family pose with the directional walking blend mixed into it.
     *
     * <p>The {@code WALKING_WITH_RUN_START} / {@code WALKING_WITH_RUN_END} / {@code WALKING_WITH_SPRINTING} switches decide,
     * per sprint clip, whether the walk may be mixed in. A {@code false} switch returns the authored sprint pose untouched
     * (zero walk contribution); a {@code true} one returns a weighted blend of the two, so the sprint leans the way the
     * player moves and the walk states it hands over to and from are the same family of poses - which is what removes the
     * jump when the state machine crosses between them.</p>
     *
     * <p>The blend is a weighted <em>mix</em>, not an addition: every locomotion clip in this framework is authored as an
     * absolute offset from the identity frame, so adding two of them would stack their offsets while mixing stays between
     * the two poses the animator authored.</p>
     *
     * @param clip       the sprint clip suffix to sample
     * @param time       that clip's time, in seconds
     * @param which      the sprint state, which selects the switch
     * @param clockOffset the frame's sub-tick offset for the walk, in seconds
     * @param forward    the frame's interpolated longitudinal direction weight
     * @param right      the frame's interpolated lateral direction weight
     * @param fallback   the pose to use when the pack authors no such sprint clip, may return {@code null}
     * @return the sprint pose, the walk-mixed sprint pose, or the walk alone when the sprint clip is missing
     */
    private WeaponPose runFamilyPose(String clip, double time, LocomotionState which, double clockOffset,
                                     double forward, double right,
                                     java.util.function.Supplier<WeaponPose> fallback) {
        WeaponPose sprint = sampleOr(clip, time, fallback);
        if (!walkBlendsIntoSprint(which)) {
            return sprint;
        }
        WeaponPose walk = walkingPose(clockOffset, forward, right);
        if (walk == null) {
            return sprint;
        }
        if (sprint == null) {
            return walk;
        }
        // Blended *from* the walk *to* the sprint, so the result keeps the sprint clip's own name and sample time: the state
        // is still "playing run_start / run / run_end", and everything that reads a pose's identity - the landing and
        // recovery timing, the post-action re-prime checks, the diagnostics a test reads - keeps seeing that clip. The bone
        // values are the same weighted mix either way round.
        return WeaponPoseBlend.blend(walk, sprint, (float) (1.0 - RUN_STATE_WALK_SHARE));
    }

    /**
     * @param which a sprint-family state
     * @return whether the directional walking blend may be mixed into that state's pose
     */
    private boolean walkBlendsIntoSprint(LocomotionState which) {
        return switch (which) {
            case PREPARE_RUNNING -> walkingWithRunStart;
            case COMPLETE_RUNNING -> walkingWithRunEnd;
            case RUNNING -> walkingWithSprinting;
            default -> false;
        };
    }

    /**
     * The rate one state's clock advances at.
     *
     * <p>A gait plays at the player's speed - a walk that speeds up and slows down with them is what makes the bob match the
     * footsteps. A <em>transition</em> does not: {@code run_end} is a recovery the player is already decelerating through, and
     * the jump and landing clips are reactions to an event, so they all play at their authored speed. Deriving their rate from
     * the movement made the sprint release feel sluggish and stretched the state's lifetime with it.</p>
     *
     * <p>{@link LocomotionState#RUNNING} is the one state whose <em>rendered pose</em> can be a different gait than its
     * name: while an inspection owns the pose it renders the directional walking blend instead of {@code run}
     * ({@link #inspectGroundedWalk}). That walk keeps its ordinary walking rate - {@link #WALK_PLAYBACK_RATE} on top of the
     * player's speed - times {@link InspectAnimationConfig#SPRINT_MOVEMENT_ANIMATION_SPEED}, so a sprinting player sees a
     * walk that matches the sprint's steps without being told they are walking. Nothing else is affected: the multiplier is
     * scoped to this override, so no other state, action or player speed changes.</p>
     *
     * @param which the state whose clock rate is asked for
     * @return the multiplier that state's clock advances at
     */
    private double clockRate(LocomotionState which) {
        if (which == LocomotionState.RUNNING && inspectGroundedWalk) {
            return speedScale * WALK_PLAYBACK_RATE * InspectAnimationConfig.sprintMovementRate();
        }
        return switch (which) {
            case COMPLETE_RUNNING -> RUN_END_PLAYBACK_RATE;
            case PREPARE_RUNNING -> RUN_START_PLAYBACK_RATE;
            case OFF_GROUND, OFF_GROUND_SPRINTING -> JUMP_PLAYBACK_RATE;
            case WALKING, WALKING_AIMING, WALKING_BACKWARD, WALKING_LEFT, WALKING_RIGHT -> speedScale * WALK_PLAYBACK_RATE;
            case NONE, STANDING, RUNNING -> speedScale;
        };
    }

    /**
     * Starts the landing reaction, if the pack authors one and this really was a jump.
     *
     * @param sprinting whether the state that just ended was the sprinting airborne one
     * @param entryPose the pose the airborne state was drawing when it ended, may be {@code null}
     */
    private void startLanding(boolean sprinting, WeaponPose entryPose) {
        landClip = null;
        landTime = 0.0;
        landEntryPose = null;
        landAnchorPose = null;
        if (airTime < LANDING_MIN_AIR_SECONDS) {
            // A step down a half block, a slab or a stair: no reaction, just the ordinary cross-fade.
            return;
        }
        String clip = sprinting && has(SPRINT_LAND) ? SPRINT_LAND : LAND;
        if (!has(clip) || !(length(clip) > 0.0)) {
            // Nothing authored: the existing behaviour is a plain cross-fade into the next locomotion state.
            return;
        }
        landClip = clip;
        landEntryPose = entryPose;
        // Sample the clip's own first frame once. Its opening height is the airborne hold it was authored to continue;
        // subtracting it lets the reaction start exactly where the jump actually ended (see overlayLanding).
        landAnchorPose = sample(clip, 0.0);
    }

    /**
     * Advances the landing reaction and ends it once its clip is over.
     *
     * @param delta the clamped tick time, in seconds of real time
     */
    private void advanceLanding(double delta) {
        if (landClip == null) {
            return;
        }
        double landBefore = landTime;
        landTime += Math.max(0.0, delta);
        // The landing reaction is a one-shot overlay: its own keyframes fire over the span it played, last frame included.
        BedrockAnimation landing = clips.get(landClip);
        if (landing != null && landing.hasKeyframes() && weight > 0.0) {
            AnimationKeyframes.advance(landing, landBefore, Math.min(landTime, length(landClip)), false);
        }
        if (landTime >= length(landClip)) {
            landClip = null;
            landTime = 0.0;
            landEntryPose = null;
            landAnchorPose = null;
        }
    }

    /**
     * Advances the clock one state uses.
     *
     * <p>A clock that is not used by that state is neither advanced nor reset, which is what makes a phase survive the
     * states that do not sample it: the walk cycle is frozen while airborne and resumes on landing, and the run cycle of a
     * sprint-jump is picked up where it was left.</p>
     *
     * @param which the state whose clock should advance
     * @param step  the tick length already multiplied by the playback rate, in seconds
     */
    private void advanceClock(LocomotionState which, double step) {
        switch (which) {
            case WALKING, WALKING_AIMING, WALKING_BACKWARD, WALKING_LEFT, WALKING_RIGHT -> walkPhase += step;
            case PREPARE_RUNNING -> prepareTime += step;
            case RUNNING -> {
                if (inspectGroundedWalk) {
                    // A grounded inspection renders the walking blend while it owns the pose, so the walk advances on the
                    // same (running) clock - it plays at the sprint speed, which is the "slightly increased" walk rate.
                    walkPhase += step;
                } else {
                    runTime += step;
                    double loop = length(RUN);
                    if (loop > 0.0 && isLooping(RUN)) {
                        // Keep the clock bounded for a looping clip; the sampler wraps as well, this only protects the
                        // double's precision in a long session.
                        runTime -= loop * Math.floor(runTime / loop);
                    }
                }
            }
            case COMPLETE_RUNNING -> completeTime += step;
            case OFF_GROUND, OFF_GROUND_SPRINTING -> airTime += step;
            case NONE, STANDING -> {
                // No clock: the idle base clip owns this pose.
            }
        }
    }

    /**
     * Starts a cross-fade between two animation controllers, if this state change is one.
     *
     * <h2>What a transition is, and what it is not</h2>
     * <p>A fade is only needed when the new state samples <em>different clips</em>. The four walking states all sample the
     * same directional blend at the same shared phase, and {@link LocomotionState#WALKING_AIMING} samples that very blend
     * when the pack authors no {@code walk_aiming} clip, so {@code WALKING -> WALKING_RIGHT} and
     * {@code WALKING -> WALKING_AIMING} are pose-identical changes. Fading between two identical samples does not smooth
     * anything: it freezes the phase for the length of the fade and then makes it catch up, which is audible in the
     * footsteps and visible in the bob. {@link #controllerOf} answers "which controller does this state sample", and only a
     * change of that answer starts a fade.</p>
     *
     * @param previous        the state the layer was in
     * @param next            the state it entered
     * @param outgoing        the pose that was on screen before this tick, used only to decide whether a fade is needed
     * @param durationSeconds the fade length
     */
    private void startTransition(LocomotionState previous, LocomotionState next, WeaponPose outgoing,
                                 double durationSeconds) {
        if (outgoing == null || outgoing.isEmpty() || !(durationSeconds > 0.0)
                || controllerOf(previous) == controllerOf(next)) {
            clearTransition();
            return;
        }
        outgoingState = previous;
        transitionElapsed = 0.0;
        transitionDuration = durationSeconds;
    }

    /**
     * Starts a cross-fade from one captured pose into the pose the current state is rendering.
     *
     * <p>Used where the pose <em>source</em> changes without a change of state: an inspection's grounded-walk override ending
     * (the walk that was on screen hands back to the run loop) and a flight starting or stopping inside
     * {@link LocomotionState#OFF_GROUND} (the jumping ladder and the dedicated off-ground clip are two different clips under
     * one state name). Both would otherwise switch in a single frame, because the transition machinery only starts a fade
     * when the <em>state</em> changes.</p>
     *
     * <p>The outgoing side is a snapshot on purpose: re-sampling the state would return the pose it falls back to now that
     * the override or the flight flag is gone, which is exactly the pose the player must not cut to. The incoming side keeps
     * being sampled live, so a running clock is not frozen.</p>
     *
     * @param frozen          the pose that was on screen, may be {@code null}
     * @param durationSeconds the cross-fade length, in seconds
     */
    private void startPoseTransition(WeaponPose frozen, double durationSeconds) {
        if (frozen == null || frozen.isEmpty() || !(durationSeconds > 0.0)
                || state == null || state == LocomotionState.NONE) {
            return;
        }
        outgoingState = state;
        transitionElapsed = 0.0;
        transitionDuration = durationSeconds;
        transitionFrozenPose = frozen;
    }

    /** Forgets the running cross-fade. */
    private void clearTransition() {
        outgoingState = null;
        transitionElapsed = 0.0;
        transitionDuration = 0.0;
        transitionFrozenPose = null;
    }

    /** Advances the running cross-fade and clears it once it finished. */
    private void advanceTransition(double delta) {
        if (outgoingState == null) {
            return;
        }
        transitionElapsed += delta;
        if (transitionDuration <= 0.0 || transitionElapsed >= transitionDuration) {
            clearTransition();
        }
    }

    /**
     * Moves the layer's own weight towards its target and clears the held airborne pose once it is not needed.
     *
     * @param overlayAllowed whether the overlay may contribute right now
     * @param delta          the clamped tick time
     */
    /**
     * Moves the layer's own weight towards the target and clears the held airborne pose once it is not needed.
     *
     * @param weightTarget how much of the movement pose is wanted right now, in {@code [0, 1]}
     * @param delta        the clamped tick time
     */
    private void advanceWeight(double weightTarget, double delta) {
        // A state that produces no pose can never be faded in, whatever the caller asks for: STANDING hands the whole pose
        // to the idle clip, and that is what keeps a stationary player's weapon still.
        double target = contributesPose() ? AnimationBlending.clamp01(weightTarget) : 0.0;
        // No forced full weight for the inspection's grounded walk: the category policy already licenses that one
        // contribution, so it asks for weight 1 by itself. Forcing it here overrode the *other* answer the same policy gives
        // - "suppress the overlay" - which is the answer in force while the player is airborne and for the first ticks after
        // a landing, when the airborne pose is still the fade source the layer is handing over from. The forced weight made
        // the walk appear at full depth the instant that hand-over ended, so an inspection that was started in mid-air and
        // finished on the ground popped its gait in instead of easing it in. Respecting the caller's target turns that pop
        // back into the normal weight fade, which is exactly the ramp the landing needs.
        if (!transitionBlendAllowed) {
            // The pair of states this tick changed between has its blend disabled, so the overlay may not fade across it:
            // the walk, jump or idle contribution appears or disappears on the transition instead of easing.
            weightFadeFrom = target;
            weightFadeTo = target;
            weightFadeElapsed = 0.0;
            weightFadeDuration = weightFadeSeconds;
            weight = target;
            previousWeight = target;
            previousWeightFrom = target;
            previousWeightTo = target;
            previousWeightElapsed = 0.0;
            previousWeightDuration = weightFadeSeconds;
            return;
        }
        if (target != weightFadeTo) {
            // A new target starts a new fade from the value the last frame ended on (`previousWeight`), so retargeting
            // mid-fade bends the curve instead of stepping it. The duration is the one resolved for the tick the fade
            // starts on and is then kept for its whole run: the airborne hand-over is 0.20 s all the way through, instead of
            // halving after the first tick the way a per-tick duration made it.
            weightFadeFrom = previousWeight;
            weightFadeTo = target;
            weightFadeElapsed = 0.0;
            weightFadeDuration = weightFadeSeconds;
            // The frames of this tick are sampled from the *tick-start* fade, so a fade that starts now has to be published
            // to it as well: otherwise this tick's frames would all show the value the pose had before the fade began and
            // the next tick would open one tick's worth of the curve further on - a 15% step in a 0.2 s hand-over.
            previousWeightFrom = weightFadeFrom;
            previousWeightTo = weightFadeTo;
            previousWeightElapsed = 0.0;
            previousWeightDuration = weightFadeDuration;
        }
        if (delta > 0.0) {
            weightFadeElapsed = Math.min(weightFadeDuration, weightFadeElapsed + delta);
        }
        weight = weightFadeAt(weightFadeElapsed);
    }

    /**
     * The running weight fade's position at a given elapsed time, interpolated linearly in real time.
     *
     * <p>Linear on purpose: the shaping is the single {@link AnimationBlending#smoothstep} the accessors apply to the
     * interpolated weight, which for the {@code 0 -> 1} and {@code 1 -> 0} fades this layer uses is the same curve as easing
     * the progress. Because the elapsed time advances continuously, that curve is one smooth function of real time - there
     * is no longer a per-tick step whose slope jumps at every tick boundary.</p>
     *
     * @param elapsedSeconds how long the fade has been running, in seconds of real time
     * @return the position at that instant, exactly {@link #weightFadeFrom} at {@code 0} and {@link #weightFadeTo} once the
     *         duration is over
     */
    private double weightFadeAt(double elapsedSeconds) {
        return fadeValue(weightFadeFrom, weightFadeTo, weightFadeDuration, elapsedSeconds);
    }

    /**
     * One fade position, interpolated linearly in real time.
     *
     * <p>A fade that is stepped once per client tick and then interpolated between its two tick values is only continuous in
     * its value: its slope jumps at every boundary, and easing the absolute weight afterwards puts the steepest part of the
     * curve wherever the tick values happen to land. Interpolating from a time base instead makes the whole fade one ramp of
     * real time, so the eased curve is the same at twenty, sixty or two hundred frames per second.</p>
     *
     * @param from            the value the fade started from
     * @param to              the value it is heading to
     * @param durationSeconds the fade's length in seconds, {@code 0} meaning "already there"
     * @param elapsedSeconds  how long into the fade this instant is
     * @return the interpolated value
     */
    private static double fadeValue(double from, double to, double durationSeconds, double elapsedSeconds) {
        if (!(durationSeconds > 0.0)) {
            return to;
        }
        return from + (to - from) * AnimationBlending.clamp01(elapsedSeconds / durationSeconds);
    }

    /**
     * @return whether the layer has anything to contribute right now: a pose from its state, or a landing reaction (which also
     *         runs while the state is {@link LocomotionState#STANDING}, where no locomotion pose exists)
     */
    private boolean contributesPose() {
        return landClip != null || (state.contributes() && currentPose(0.0) != null);
    }

    /**
     * @param state the state to test
     * @return whether the one-shot clip of that state has played out, or does not exist
     */
    private boolean isFinished(LocomotionState state) {
        return switch (state) {
            case PREPARE_RUNNING -> !has(RUN_START) || prepareTime >= length(RUN_START);
            case COMPLETE_RUNNING -> !has(RUN_END) || completeTime >= length(RUN_END);
            default -> true;
        };
    }

    /**
     * The animation controller a state samples.
     *
     * <p>Two states with the same controller id are pose-identical changes: they sample the same clips at the same phase, so
     * no cross-fade is started between them. The airborne states report the controller they fall back to, which is what makes
     * a jump a continuation (frozen phase) instead of a fade to a different pose, and a landing a continuation back.</p>
     *
     * @param which the state to classify
     * @return the controller identity of that state
     */
    private LocomotionState controllerOf(LocomotionState which) {
        return switch (which) {
            case WALKING, WALKING_BACKWARD, WALKING_LEFT, WALKING_RIGHT -> LocomotionState.WALKING;
            case WALKING_AIMING -> has(WALK_AIMING) ? LocomotionState.WALKING_AIMING : LocomotionState.WALKING;
            // An authored airborne clip - the jumping ladder or Point Blank's single off_ground pose - is its own controller,
            // so take-off and touch-down cross-fade into and out of it. Without one the walk blend is sampled at the frozen
            // phase, so a jump continues the walk controller instead of fading to a different pose.
            case OFF_GROUND -> hasAnyJumpClip() || has(OFF_GROUND) ? LocomotionState.OFF_GROUND
                    : hasAnyWalkClip() ? LocomotionState.WALKING : LocomotionState.OFF_GROUND;
            // Same rule for the sprint: the run cycle is held at the phase the player left the ground with.
            case OFF_GROUND_SPRINTING -> hasAnyJumpClip() || has(OFF_GROUND_SPRINTING)
                    ? LocomotionState.OFF_GROUND_SPRINTING
                    : has(RUN) ? LocomotionState.RUNNING : LocomotionState.OFF_GROUND_SPRINTING;
            case NONE, STANDING, PREPARE_RUNNING, RUNNING, COMPLETE_RUNNING -> which;
        };
    }

    /** @return whether the pack authors any of the jumping clips, so the airborne pose is not the held gait. */
    private boolean hasAnyJumpClip() {
        return has(JUMP_START) || has(JUMP_LOOP) || has(SPRINT_JUMP_START) || has(SPRINT_JUMP_LOOP);
    }

    /** @return whether the pack authors at least one of the walking clips. */
    private boolean hasAnyWalkClip() {
        return has(WALK_FORWARD) || has(WALK_BACKWARD) || has(WALK_LEFT) || has(WALK_RIGHT) || has(WALKING);
    }

    /**
     * Samples the layer for one frame.
     *
     * <h4>One time base</h4>
     * <p>The sub-tick offset is scaled by the rate the sampled state's clock advances at ({@link #clockRate}): a gait moves
     * through its clip at {@link #speedScale}, while the run-end recovery and the jumping clips move at their own authored
     * rate. A clip playing at 1.3x covers 1.3x the animation time per real second, so a frame 60% of the way through a tick
     * has to sample 60% of {@code 1.3} tick lengths past the tick's phase. Sampling the raw offset instead makes the pose
     * advance at one speed inside a tick and jump at every boundary by {@code tick * |rate - 1|} - a 20 Hz discontinuity
     * whose size grows with the playback rate.</p>
     *
     * <h4>Controller-to-controller blending</h4>
     * <p>When a fade is running, the outgoing state is sampled again at this same timestamp rather than reusing a stored
     * pose, and both samples are interpolated by the eased fade position. The fade's own clock is not scaled: it measures
     * real time, not animation time.</p>
     *
     * @param offsetSeconds the frame's sub-tick offset, in seconds of real time
     * @return the overlay pose, or {@code null} when the layer contributes nothing
     */
    public WeaponPose pose(double offsetSeconds) {
        if (clips.isEmpty() || (weight <= 0.0 && previousWeight <= 0.0)) {
            // Nothing to overlay, or the fade is out at both ends of this tick: the base pose is the answer either way.
            return null;
        }
        if (!contributesPose() && outgoingState == null) {
            // The state produces no pose (an idle stand with no landing reaction) and nothing is fading out: the layer must
            // contribute nothing. Without this, the fade-out of a finished landing reaction kept composing the stale frozen
            // idle root for its last few ticks - the reaction ended on a delta but the fade pushed the absolute root back on
            // top, so the weapon popped up and then dropped as the weight reached zero.
            return null;
        }
        double offset = Double.isFinite(offsetSeconds) ? offsetSeconds : 0.0;
        double fraction = tickFraction(offset);
        // Every sub-tick quantity is derived from the same clamped tick. The caller's offset is a real-time offset inside the
        // tick, but the clocks this layer advanced by were clamped to MAX_DELTA_SECONDS, so during a stall the two disagree by
        // the clamped part. Re-deriving the offset from the fraction that was already clamped keeps the landing reaction, the
        // cross-fade and the sampled clocks on one timeline, which is what makes the last frame of a tick and the first frame
        // of the next describe the same instant.
        double offsetInTick = fraction * tickSeconds;
        double forward = previousSmoothedForward + (smoothedForward - previousSmoothedForward) * fraction;
        double right = previousSmoothedRight + (smoothedRight - previousSmoothedRight) * fraction;
        double response = previousVerticalResponse + (verticalResponse - previousVerticalResponse) * fraction;
        // Each clock is sampled on its own time base: the gait at the player's speed, the run-end and the jump at their
        // authored speed. See clockRate.
        WeaponPose current = overlayLanding(poseOf(state, offsetInTick * clockRate(state), forward, right, response),
                offsetInTick, state);
        current = withAirborneRecoveryTail(current, offsetInTick, forward, right, response);
        if (outgoingState == null || transitionDuration <= 0.0) {
            return current;
        }
        WeaponPose outgoing = overlayLanding(
                poseOf(outgoingState, offsetInTick * clockRate(outgoingState), forward, right, response), offsetInTick,
                outgoingState);
        if (transitionFrozenPose != null) {
            outgoing = transitionFrozenPose;
        }
        if (outgoing == null || outgoing.isEmpty()) {
            return current;
        }
        if (current == null) {
            return outgoing;
        }
        double elapsed = Math.max(0.0, transitionElapsed + offsetInTick);
        float blend = (float) AnimationBlending.smoothstep(elapsed / transitionDuration);
        return WeaponPoseBlend.blend(outgoing, current, blend);
    }

    /**
     * Merges the landing reaction into the pose of a ground state.
     *
     * <p>The reaction is an overlay, not a state: the machine keeps deciding between standing, walking and running underneath it,
     * so an action, a direction change or a sprint during the reaction behaves exactly as it would without one. The clip plays
     * once from the touch-down frame, holds its last frame, and its tail blends back into the locomotion pose so the reaction
     * cannot end with a step. While airborne, or when the pack authors no landing clip, this is the identity.</p>
     *
     * @param current the pose the current state produced, may be {@code null}
     * @param offset  the frame's sub-tick offset, in seconds of real time
     * @param which   the state that produced {@code current}: the reaction only applies to a ground pose, and asking with the
     *                outgoing state is what lets a take-off fade keep the landing pose that was on screen
     * @return the pose with the landing reaction merged in, exactly {@code current} when there is none
     */
    private WeaponPose overlayLanding(WeaponPose current, double offset, LocomotionState which) {
        if (landClip == null || which == null || which.isOffGround() || which == LocomotionState.NONE) {
            return current;
        }
        double length = length(landClip);
        if (!(length > 0.0)) {
            return current;
        }
        double time = Math.max(0.0, landTime + offset);
        WeaponPose landing = sample(landClip, time);
        if (landing == null) {
            return current;
        }
        landing = rebaseLandingVertical(landing);
        if (current == null) {
            return landing;
        }
        double progress = Math.min(1.0, time / length);
        double releaseStart = Math.max(0.0, 1.0 - LAND_RELEASE_SECONDS / length);
        // The reaction is a *vertical* overlay, not a replacement: the directional walking pose on screen - the root's
        // rotation (forward/back) and horizontal translation (left/right) - is the player's movement and must survive the
        // landing. Only the root's vertical is taken from the landing clip (eased in from the jump's end and released back
        // onto the gait), and the clip's authored rotation is added as a delta on top of the walk's rotation, so the impact
        // pitch plays without erasing the direction. The old code returned the whole landing sample and so dropped the
        // direction for the length of the reaction - "jumping while walking does not blend with the walk".
        Map<String, SampledBone> bones = new LinkedHashMap<>(current.bones());
        // A <em>standing</em> landing has no directional pose to preserve, and the base clip already carries the idle's own
        // root (its rest height and sway). Composing the frozen idle root again on top - which is what "keep the current
        // channel" does when the current pose *is* that idle root - double-counts it, so the weapon sits too high and at
        // twice the idle rotation for the whole reaction and then snaps back when the reaction ends. For a standing landing
        // the layer therefore contributes only the reaction *delta*: the clip's vertical arc measured from the idle rest
        // (settling to zero) and the clip's rotation delta alone. A walking landing keeps the current channels, because there
        // the direction the player is still travelling in is real and must survive the reaction.
        boolean deltaOnly = which == LocomotionState.STANDING;
        for (Map.Entry<String, SampledBone> entry : landing.bones().entrySet()) {
            String name = entry.getKey();
            SampledBone landingBone = entry.getValue();
            SampledBone currentBone = current.bone(name);
            double landY = landingBone.position() == null ? Double.NaN : landingBone.position().y();
            double currentY = currentBone == null || currentBone.position() == null ? landY : currentBone.position().y();
            double y;
            double releaseEase = 0.0;
            if (Double.isNaN(landY)) {
                y = currentY;
            } else if (time < LAND_ENTER_SECONDS) {
                double entryY = landingEntryY(name, currentY);
                double ease = AnimationBlending.smoothstep(time / LAND_ENTER_SECONDS);
                y = entryY + (landY - entryY) * ease;
            } else if (progress <= releaseStart) {
                y = landY;
            } else {
                double release = Math.max(1.0E-9, 1.0 - releaseStart);
                releaseEase = AnimationBlending.smoothstep(Math.min(1.0, (progress - releaseStart) / release));
                y = landY + (currentY - landY) * releaseEase;
            }
            Vec3 rotation;
            if (deltaOnly) {
                // Only the clip's authored rotation delta, eased out on the release like the vertical, so it reaches zero by
                // the last frame and the composed rotation is exactly the gait's again when the reaction ends (no step).
                Vec3 delta = landingRotationDelta(name, landingBone.rotation());
                float keep = (float) (1.0 - releaseEase);
                rotation = delta == null ? Vec3.ZERO
                        : new Vec3(delta.x() * keep, delta.y() * keep, delta.z() * keep);
            } else if (currentBone == null || currentBone.rotation() == null) {
                rotation = landingBone.rotation();
            } else {
                // A *walking* landing keeps the walk's own rotation and adds the clip's authored rotation delta on top. That
                // delta used to be held to the last frame, so when the reaction cleared the composed rotation dropped straight
                // from walk+delta back to walk - the small final jitter between the landing and the directional walk. Easing the
                // delta out over the release, exactly like the vertical (and like the standing case above), makes the last
                // frame's composed rotation the walk's own again, so the hand-off is continuous.
                Vec3 landingDelta = landingRotationDelta(name, landingBone.rotation());
                if (landingDelta == null) {
                    rotation = currentBone.rotation();
                } else {
                    float keep = (float) (1.0 - releaseEase);
                    Vec3 eased = new Vec3(landingDelta.x() * keep, landingDelta.y() * keep, landingDelta.z() * keep);
                    rotation = WeaponPoseBlend.compose(currentBone.rotation(), eased);
                }
            }
            Vec3 position;
            if (currentBone == null) {
                position = landingBone.position() == null ? null
                        : new Vec3(landingBone.position().x(), (float) y, landingBone.position().z());
            } else if (currentBone.position() == null) {
                position = null;
            } else if (deltaOnly) {
                // Horizontal is the base's (zero delta); vertical is the offset from the idle height, so it settles to zero
                // and the composed pose returns to the gait with no step.
                position = new Vec3(0.0F, (float) (y - currentY), 0.0F);
            } else {
                position = new Vec3(currentBone.position().x(), (float) y, currentBone.position().z());
            }
            Vec3 scale = currentBone == null ? landingBone.scale() : currentBone.scale();
            bones.put(name, new SampledBone(name, rotation, position, scale));
        }
        return new WeaponPose(current.animationName(), current.timeSeconds(), bones, current.issues());
    }

    /**
     * @param name     the bone whose entry height is wanted
     * @param fallback the value to use when the entry pose does not animate that bone
     * @return the base vertical of the pose the jump ended on, so the reaction eases in from where the weapon actually was
     */
    private double landingEntryY(String name, double fallback) {
        if (landEntryPose == null) {
            return fallback;
        }
        SampledBone bone = landEntryPose.bone(name);
        return bone == null || bone.position() == null ? fallback : bone.position().y();
    }

    /**
     * @param name            the bone the landing clip animates
     * @param landingRotation the landing clip's authored rotation, may be {@code null}
     * @return the landing's rotation change relative to its own first frame, or {@code null} when it has no authored rest
     *         rotation to measure against (so the current rotation is kept unchanged)
     */
    private Vec3 landingRotationDelta(String name, Vec3 landingRotation) {
        if (landingRotation == null || landAnchorPose == null) {
            return null;
        }
        SampledBone anchor = landAnchorPose.bone(name);
        if (anchor == null || anchor.rotation() == null) {
            return null;
        }
        return WeaponPoseBlend.relative(anchor.rotation(), landingRotation);
    }

    /**
     * Re-bases the landing clip's vertical translation onto the pose the airborne state ended on.
     *
     * <p>The shipped landing clips open at the same height as the airborne loop - they were authored to continue it. The
     * airborne pose no longer ends on that height (its vertical translation follows the player's real velocity and settles
     * onto the gait), so playing the landing clip as authored would first lift the weapon back to the old hold and then drop
     * it: an up-then-down jolt on every touch-down. Subtracting the clip's own first frame and adding the entry pose's
     * height removes that opening step while preserving the authored dip; {@link #LAND_VERTICAL_SCALE} controls its depth.
     * Rotations, scale and the lateral/longitudinal translation stay exactly as authored.</p>
     *
     * @param landing the sampled landing pose
     * @return the re-based pose, or the input when there is no entry pose to anchor to
     */
    private WeaponPose rebaseLandingVertical(WeaponPose landing) {
        if (landing == null || landEntryPose == null || landAnchorPose == null) {
            return landing;
        }
        Map<String, SampledBone> bones = new LinkedHashMap<>();
        for (Map.Entry<String, SampledBone> entry : landing.bones().entrySet()) {
            SampledBone bone = entry.getValue();
            Vec3 position = bone.position();
            if (position == null) {
                bones.put(entry.getKey(), bone);
                continue;
            }
            SampledBone anchorBone = landAnchorPose.bone(entry.getKey());
            Vec3 anchor = anchorBone == null ? null : anchorBone.position();
            if (anchor == null) {
                // The clip does not animate this position; nothing to re-base.
                bones.put(entry.getKey(), bone);
                continue;
            }
            SampledBone entryBone = landEntryPose.bone(entry.getKey());
            Vec3 entryPosition = entryBone == null ? null : entryBone.position();
            // A bone the entry pose does not animate keeps the clip's authored vertical value rather than inventing a base.
            double baseY = entryPosition == null ? anchor.y() : entryPosition.y();
            Vec3 rebased = new Vec3(
                    position.x(),
                    (float) (baseY + (position.y() - anchor.y()) * LAND_VERTICAL_SCALE),
                    position.z());
            bones.put(entry.getKey(), new SampledBone(entry.getKey(), bone.rotation(), rebased, bone.scale()));
        }
        return new WeaponPose(landing.animationName(), landing.timeSeconds(), bones, landing.issues());
    }

    /**
     * The overlay weight at a sub-tick offset.
     *
     * <p>The renderer must use this rather than {@link #weight()}. The fade is resolved once per tick, and a fade that covers
     * half its range in one tick would be drawn as a step on the tick and as a constant for every frame after it - the
     * "the weapon snaps into the action" artefact, one tick long and therefore easy to mistake for a stutter. This method
     * interpolates between the weight at the start of the tick and the weight the tick resolved, so the same fade is a
     * continuous ramp across the frames and a change of target can only bend it, never step it.</p>
     *
     * @param offsetSeconds the frame's sub-tick offset, in seconds of real time
     * @return the weight this frame must apply, in {@code [0, 1]}
     */
    public float weightAt(double offsetSeconds) {
        if (!Double.isFinite(offsetSeconds)) {
            return weight();
        }
        double fraction = tickFraction(offsetSeconds);
        // The fade that was running when this tick began, evaluated at the frame's own time: the tick boundary is not a
        // change of slope, which is what made the airborne hand-overs read as a snap-and-hitch.
        double faded = fadeValue(previousWeightFrom, previousWeightTo, previousWeightDuration,
                Math.max(0.0, previousWeightElapsed + fraction * tickSeconds));
        if (state.isWalking() && !(state == LocomotionState.WALKING_AIMING && has(WALK_AIMING))) {
            double forward = previousSmoothedForward + (smoothedForward - previousSmoothedForward) * fraction;
            double right = previousSmoothedRight + (smoothedRight - previousSmoothedRight) * fraction;
            faded *= Math.min(1.0, Math.sqrt(forward * forward + right * right));
        }
        // One shaping pass, exactly as before: the interpolation above is linear in real time, so this is a smooth ease in and
        // out of the whole fade rather than a staircase of per-tick steps.
        return (float) AnimationBlending.clamp01(AnimationBlending.smoothstep(clamp01(faded)));
    }

    /**
     * @param offsetSeconds a sub-tick offset in seconds of real time
     * @return how far into the current tick that offset is, in {@code [0, 1]}
     */
    private double tickFraction(double offsetSeconds) {
        if (!(tickSeconds > 0.0) || !Double.isFinite(offsetSeconds)) {
            return 0.0;
        }
        return Math.max(0.0, Math.min(1.0, offsetSeconds / tickSeconds));
    }

    /**
     * @param value a weight
     * @return the value clamped into {@code [0, 1]}, {@code NaN} becomes {@code 0}
     */
    private static double clamp01(double value) {
        if (!Double.isFinite(value)) {
            return 0.0;
        }
        return Math.max(0.0, Math.min(1.0, value));
    }

    /**
     * @param offsetSeconds the sub-tick offset, in seconds of real time
     * @return the pose of the current state, or {@code null} when it has nothing to contribute
     */
    private WeaponPose currentPose(double offsetSeconds) {
        return poseOf(state, offsetSeconds * clockRate(state), smoothedForward, smoothedRight);
    }

    /**
     * Samples one state's controller at a given animation time offset.
     *
     * @param which       the state to sample
     * @param clockOffset the sub-tick offset already scaled to the animation clock
     * @param forward     the longitudinal direction weight to sample with
     * @param right       the lateral direction weight to sample with
     * @return the pose, or {@code null} when that state contributes nothing
     */
    private WeaponPose poseOf(LocomotionState which, double clockOffset, double forward, double right) {
        return poseOf(which, clockOffset, forward, right, verticalResponse);
    }

    /**
     * Samples one state's controller at a given animation time offset, with an explicit vertical response.
     *
     * @param which       the state to sample
     * @param clockOffset the sub-tick offset already scaled to the animation clock
     * @param forward     the longitudinal direction weight to sample with
     * @param right       the lateral direction weight to sample with
     * @param response    how much of the authored airborne vertical motion to apply, in {@code [0, 1]}
     * @return the pose, or {@code null} when that state contributes nothing
     */
    private WeaponPose poseOf(LocomotionState which, double clockOffset, double forward, double right, double response) {
        return switch (which) {
            case NONE, STANDING -> frozenPose;
            case WALKING, WALKING_BACKWARD, WALKING_LEFT, WALKING_RIGHT -> walkingPose(clockOffset, forward, right);
            case WALKING_AIMING -> has(WALK_AIMING)
                    ? sampleOr(WALK_AIMING, walkPhase + clockOffset, () -> walkingPose(clockOffset, forward, right))
                    : walkingPose(clockOffset, forward, right);
            case PREPARE_RUNNING -> runFamilyPose(RUN_START, prepareTime + clockOffset, which, clockOffset, forward,
                    right, () -> runningFallback(clockOffset));
            case RUNNING -> inspectGroundedWalk
                    // A grounded inspection renders the directional walk in place of the run. The weights must be the
                    // *frame's* interpolated ones - the same values every walking state is sampled with - and not the
                    // layer's tick-resolved fields: those only move at the 20 Hz tick, so a direction change during an
                    // inspection advanced the left/right blend in one jump per tick and then held it for the tick's
                    // frames. That staircase is the reported jitter when sprinting diagonally, or changing between left
                    // and right, while inspecting. Sampling with the interpolated pair turns the same ramp into a
                    // continuous per-frame motion.
                    ? walkingPose(clockOffset, forward, right)
                    : runFamilyPose(RUN, runTime + clockOffset, which, clockOffset, forward, right,
                            () -> runningFallback(clockOffset));
            case COMPLETE_RUNNING -> runFamilyPose(RUN_END, completeTime + clockOffset, which, clockOffset, forward,
                    right, () -> null);
            case OFF_GROUND -> airbornePose(clockOffset, forward, right, false, response);
            case OFF_GROUND_SPRINTING -> airbornePose(clockOffset, forward, right, true, response);
        };
    }

    /**
     * Samples the airborne pose: the jumping ladder first, then Point Blank's single airborne clip, then the held gait.
     *
     * <h2>The ladder</h2>
     * <ol>
     *   <li>{@code jump_start} (or {@code sprint_jump_start}) plays once from the frame the player left the ground;</li>
     *   <li>it cross-fades into {@code jump_loop} (or {@code sprint_jump_loop}) over the last
     *   {@link #JUMP_HANDOVER_SECONDS} of the take-off clip, and the loop then advances with the airborne clock - it is never
     *   restarted, because it is sampled from {@code airTime} and not from the tick;</li>
     *   <li>a pack that authors only the loop plays it from the start of the jump; a pack that authors only the take-off holds
     *   its last frame;</li>
     *   <li>a pack that authors neither keeps the legacy {@code off_ground} / {@code off_ground_sprinting} clip, and a pack
     *   with none of those holds the gait the player left the ground with - which is exactly the behaviour before jumping
     *   clips existed.</li>
     * </ol>
     *
     * @param clockOffset the sub-tick offset already scaled to the airborne clock
     * @param forward     the longitudinal direction weight to sample with
     * @param right       the lateral direction weight to sample with
     * @param sprinting   whether this is the sprinting branch
     * @param response    how much of the authored vertical displacement to keep, in {@code [0, 1]}; the rotations of the
     *                    airborne clip are always kept, only the translation settles onto the gait
     * @return the airborne pose, or {@code null}
     */
    /**
     * Blends the sprint-jump pose into the <em>tail</em> of an action's airborne recovery.
     *
     * <p>The recovery is authored to settle all the way down to rest, while the pose it hands the sprint back to is the
     * sprint-jump hold - several units away in the shipped content. The framework's own rule for that situation is the one
     * every action entry already follows: overlap the clip with the transition instead of postponing it. Doing the opposite
     * here (waiting for {@code completeFinished} and starting the cross-fade only then) put the whole distance into a movement
     * <em>after</em> the recovery, which is the visible repositioning this exists to remove.</p>
     *
     * <p>For the last {@link #AIRBORNE_TRANSITION_SECONDS} of the clip the displayed pose is therefore blended towards
     * {@link LocomotionState#OFF_GROUND_SPRINTING}, reaching it exactly when the clip ends. The authored clip still plays to
     * its last frame - its pose is the outgoing side of the blend the whole time - and the state change that follows starts
     * from a pose that is already the sprint pose, so it moves nothing.</p>
     *
     * <p>Only an action's exit is pre-rolled ({@link #airborneActionRecovery}); a released sprint keeps its plain post-clip
     * hand-over.</p>
     *
     * @param current     the pose the recovery rendered at this frame
     * @param offsetInTick the frame's sub-tick offset, in seconds
     * @param forward     the frame's interpolated longitudinal direction weight
     * @param right       the frame's interpolated lateral direction weight
     * @param response    how much of the airborne clip's authored vertical displacement to keep
     * @return the pose to display, {@code current} unchanged outside the recovery's tail
     */
    private WeaponPose withAirborneRecoveryTail(WeaponPose current, double offsetInTick, double forward, double right,
                                                double response) {
        if (!airborneActionRecovery || state != LocomotionState.COMPLETE_RUNNING) {
            return current;
        }
        double rate = Math.max(clockRate(LocomotionState.COMPLETE_RUNNING), 1.0E-6);
        double clipTime = completeTime + offsetInTick * rate;
        double remainingSeconds = (length(RUN_END) - clipTime) / rate;
        if (remainingSeconds > AIRBORNE_TRANSITION_SECONDS) {
            return current;
        }
        float ramp = (float) AnimationBlending.smoothstep(
                AnimationBlending.clamp01(1.0 - Math.max(0.0, remainingSeconds) / AIRBORNE_TRANSITION_SECONDS));
        LocomotionState target = airborneRecoveryTailTarget;
        WeaponPose handover = overlayLanding(
                poseOf(target, offsetInTick * clockRate(target), forward, right, response), offsetInTick, target);
        if (handover == null) {
            return current;
        }
        return WeaponPoseBlend.blend(current, handover, ramp);
    }

    private WeaponPose airbornePose(double clockOffset, double forward, double right, boolean sprinting,
                                    double response) {
        WeaponPose air = rawAirbornePose(clockOffset, forward, right, sprinting, response);
        // Keep the direction the player is still travelling in. The airborne clip usually owns the root, so without this a
        // strafe and a straight-up jump look identical in the air; the carry is sampled with the live direction weights so
        // it follows the movement for as long as the player is airborne.
        WeaponPose carry = sprinting ? sprintCarry() : walkingCarry(forward, right);
        return withDirectionalCarry(air, carry, forward, right);
    }

    /**
     * The airborne pose before the directional carry is merged in; see {@link #airbornePose}.
     *
     * @param clockOffset the sub-tick offset already scaled to the airborne clock
     * @param forward     the longitudinal direction weight to sample with
     * @param right       the lateral direction weight to sample with
     * @param sprinting   whether this is the sprinting branch
     * @param response    how much of the authored vertical displacement to keep, in {@code [0, 1]}
     * @return the airborne pose, or {@code null}
     */
    private WeaponPose rawAirbornePose(double clockOffset, double forward, double right, boolean sprinting,
                                       double response) {
        // Creative flight has no take-off: the jump ladder would play its start and then hold its loop for as long as the
        // player flies. The dedicated off-ground clip is the pose for an airtime that is not a jump, and it is sampled from the
        // airborne clock, so it loops continuously instead of restarting.
        WeaponPose jump = flying ? null : jumpPose(clockOffset, sprinting);
        if (jump != null) {
            // The authored clip owns the reaction (its rotations and its lateral motion), but its vertical offset is
            // authored for a whole jump and would otherwise hold the weapon above its gait for the entire airborne period.
            // The player's own vertical velocity decides how much of it is real: full while rising, none at the apex and
            // while falling. See JUMP_TAKEOFF_SPEED.
            WeaponPose carry = sprinting ? sprintCarry()
                    : standingAirborne && frozenPose != null ? frozenPose : walkingCarry(forward, right);
            if (carry == null || response >= 1.0) {
                return jump;
            }
            return scaleVerticalOffsets(jump, carry, response);
        }
        String legacy = sprinting ? OFF_GROUND_SPRINTING : OFF_GROUND;
        WeaponPose authored = has(legacy) ? sample(legacy, airTime + clockOffset) : null;
        if (authored != null) {
            return authored;
        }
        if (standingAirborne && frozenPose != null) {
            return frozenPose;
        }
        return sprinting ? sprintCarry() : walkingCarry(forward, right);
    }

    /**
     * Merges the directional walking/running carry into the airborne pose.
     *
     * <p>On a bone both poses animate, only the carry's <em>rotation</em> and <em>horizontal</em> translation are blended in;
     * the airborne vertical translation is kept untouched so the take-off/apex/fall response is unaffected. The blend weight
     * is scaled by the current directional magnitude, so a jump from a standstill receives none of it. A bone the airborne
     * clip does not animate but the carry does (a walk-only channel) is added at the same weight so a pack whose walk animates
     * an extra bone keeps it in the air; a bone the airborne clip owns keeps it. That is the channel-level rule "the airborne
     * reaction owns its channels, the direction survives on the rest".</p>
     *
     * @param air     the airborne pose, may be {@code null}
     * @param carry   the directional carry, may be {@code null}
     * @param forward the longitudinal direction weight in {@code [-1, 1]}
     * @param right   the lateral direction weight in {@code [-1, 1]}
     * @return the merged pose, exactly {@code air} when there is nothing to blend
     */
    private static WeaponPose withDirectionalCarry(WeaponPose air, WeaponPose carry, double forward, double right) {
        if (air == null || carry == null || air.isEmpty() || carry.isEmpty()) {
            return air;
        }
        double magnitude = Math.min(1.0, Math.sqrt(forward * forward + right * right));
        float weight = (float) (magnitude * AIRBORNE_DIRECTIONAL_CARRY_WEIGHT);
        if (!(weight > 0.0F)) {
            return air;
        }
        Map<String, SampledBone> bones = new LinkedHashMap<>(air.bones());
        for (Map.Entry<String, SampledBone> entry : carry.bones().entrySet()) {
            String name = entry.getKey();
            SampledBone carryBone = entry.getValue();
            SampledBone airBone = air.bone(name);
            if (airBone == null) {
                // A channel the airborne clip does not own: bring the carry's contribution in, faded from the identity so a
                // weight of 0 is exactly "not there".
                Vec3 rotation = carryBone.rotation() == null ? null
                        : WeaponPoseBlend.scaleDelta(carryBone.rotation(), weight);
                Vec3 position = carryBone.position() == null ? null
                        : new Vec3(carryBone.position().x() * weight, carryBone.position().y() * weight,
                                carryBone.position().z() * weight);
                bones.put(name, new SampledBone(name, rotation, position, carryBone.scale()));
                continue;
            }
            Vec3 airRotation = airBone.rotation();
            Vec3 carryRotation = carryBone.rotation();
            Vec3 airPosition = airBone.position();
            Vec3 carryPosition = carryBone.position();
            Vec3 rotation = airRotation == null || carryRotation == null ? airRotation
                    : WeaponPoseBlend.blendRotation(airRotation, carryRotation, weight);
            // Horizontal only: the airborne clip's vertical (and the response re-based onto the gait) is preserved.
            Vec3 position = airPosition == null ? airPosition : new Vec3(
                    carryPosition == null ? airPosition.x()
                            : airPosition.x() + (carryPosition.x() - airPosition.x()) * weight,
                    airPosition.y(),
                    carryPosition == null ? airPosition.z()
                            : airPosition.z() + (carryPosition.z() - airPosition.z()) * weight);
            bones.put(name, new SampledBone(name, rotation, position, airBone.scale()));
        }
        return new WeaponPose(air.animationName(), air.timeSeconds(), bones, air.issues());
    }

    /**
     * @return the sprinting gait pose captured at take-off, falling back to a live sample when the state was seeded without
     *         an entry (a restored timeline or a direct test)
     */
    private WeaponPose sprintCarry() {
        return sprintCarryPose != null ? sprintCarryPose : runningCarry();
    }

    /**
     * Blends the vertical components of a pose's position channels towards another pose.
     *
     * <p>Rotations and scale come from {@code pose} unchanged, and so do the lateral and longitudinal components of the
     * translation: only the vertical component is re-based, which is exactly the part of an airborne clip that made the
     * weapon "float". A bone the target does not animate is blended against the identity offset, because an unanimated
     * position channel is a delta of zero.</p>
     *
     * @param pose   the sampled airborne pose
     * @param target the pose the weapon must settle onto, may be {@code null}
     * @param weight how much of {@code pose}'s translation to keep, {@code 0..1}
     * @return the re-based pose, exactly {@code pose} when nothing can be blended
     */
    private static WeaponPose scaleVerticalOffsets(WeaponPose pose, WeaponPose target, double weight) {
        if (pose == null || pose.isEmpty() || target == null || weight >= 1.0) {
            return pose;
        }
        double clamped = AnimationBlending.clamp01(weight);
        Map<String, SampledBone> bones = new LinkedHashMap<>();
        for (Map.Entry<String, SampledBone> entry : pose.bones().entrySet()) {
            SampledBone bone = entry.getValue();
            Vec3 position = bone.position();
            if (position == null) {
                bones.put(entry.getKey(), bone);
                continue;
            }
            SampledBone targetBone = target.bone(entry.getKey());
            Vec3 base = targetBone == null ? null : targetBone.position();
            double baseY = base == null ? 0.0 : base.y();
            Vec3 blended = new Vec3(
                    position.x(),
                    (float) (baseY + (position.y() - baseY) * clamped),
                    position.z());
            bones.put(entry.getKey(), new SampledBone(entry.getKey(), bone.rotation(), blended, bone.scale()));
        }
        return new WeaponPose(pose.animationName(), pose.timeSeconds(), bones, pose.issues());
    }

    /**
     * The jumping ladder described in {@link #airbornePose}.
     *
     * @param clockOffset the sub-tick offset already scaled to the airborne clock
     * @param sprinting   whether this is the sprinting branch
     * @return the jump pose, or {@code null} when the pack authors no jumping clip at all
     */
    private WeaponPose jumpPose(double clockOffset, boolean sprinting) {
        String start = sprinting ? SPRINT_JUMP_START : JUMP_START;
        String loop = sprinting ? SPRINT_JUMP_LOOP : JUMP_LOOP;
        double startLength = length(start);
        boolean hasLoop = has(loop) && length(loop) > 0.0;
        if (startLength <= 0.0 && !hasLoop) {
            return null;
        }
        double time = airTime + clockOffset;
        WeaponPose takeOff = startLength > 0.0 ? sample(start, time) : null;
        if (!hasLoop) {
            return takeOff;
        }
        WeaponPose looping = null;
        // The hand-over may not swallow the take-off clip: a pack is free to author a jump_start shorter than the hand-over
        // window, and fading the whole clip into the loop would make the take-off invisible. Half the clip is the ceiling.
        double handover = Math.min(JUMP_HANDOVER_SECONDS, startLength * 0.5);
        double handoverStart = Math.max(0.0, startLength - handover);
        if (takeOff == null) {
            // The loop is the only clip: it starts with the jump.
            looping = sample(loop, time);
            return looping;
        }
        if (time <= handoverStart) {
            return takeOff;
        }
        looping = sample(loop, time - handoverStart);
        if (looping == null) {
            return takeOff;
        }
        float blend = (float) AnimationBlending.smoothstep(
                Math.min(1.0, (time - handoverStart) / Math.max(1.0E-9, handover)));
        return WeaponPoseBlend.blend(takeOff, looping, blend);
    }

    /**
     * The pose held while airborne when the pack authors no airborne clip: the walking blend at the frozen phase.
     *
     * <p>Frozen, not restarted, and frozen <em>including across the frames of a tick</em>: the walk clock does not advance in
     * the air, so adding the frame's sub-tick offset to it would move the held pose forward inside every tick and snap it
     * back at the tick boundary. That is a subtle artefact on a walk clip (its root travels a hundredth of a unit per tick);
     * on a run clip, whose root travels several tenths of a unit per tick, it is a visible seizure. The carry is therefore
     * sampled at the exact phase the player left the ground with, and only the interpolated direction weights change
     * between frames. When the pack has no walking clip either - a jump from a standstill - the pose that was on screen when
     * the state was entered is held instead, so a jump never loses the weapon pose.</p>
     *
     * @param forward the longitudinal direction weight to sample with
     * @param right   the lateral direction weight to sample with
     * @return the held pose, or {@code null}
     */
    private WeaponPose walkingCarry(double forward, double right) {
        WeaponPose walking = walkingPose(0.0, forward, right);
        return walking != null ? walking : frozenPose;
    }

    /**
     * The pose held while airborne during a sprint when the pack authors no {@code off_ground_sprinting} clip.
     *
     * <p>The running cycle itself, sampled at the phase the player left the ground with - not {@code run_hold}, which is a
     * single authored frame and therefore an arbitrary point of the cycle. The phase is frozen across the airborne period
     * and across the frames of a tick, for the same reason as {@link #walkingCarry(double, double)}: sampling a frozen
     * clock with a moving sub-tick offset makes the held pose march forward and snap back on every tick, which the fast run
     * clip turns into a very visible jitter.</p>
     *
     * @return the held pose, or {@code null}
     */
    private WeaponPose runningCarry() {
        // The carry the airborne sprint settles onto must be the same pose the sprint renders, so it goes through the same
        // walk mix: a sprint-jump that leaves a walk-blended sprint has to land back on it instead of on the bare loop.
        WeaponPose running = runFamilyPose(RUN, runTime, LocomotionState.RUNNING, 0.0, smoothedForward, smoothedRight,
                () -> sampleOr(RUN_HOLD, 0.0, () -> frozenPose));
        return running;
    }

    /**
     * The pose a run state falls back to when its own clip is missing.
     *
     * <p>{@code run_hold} first, because it is the pose a running player holds; then whatever was on screen, so a pack with a
     * single running clip still runs instead of dropping to the idle pose.</p>
     *
     * @param offsetSeconds the sub-tick offset
     * @return the fallback pose, or {@code null}
     */
    private WeaponPose runningFallback(double offsetSeconds) {
        return sampleOr(RUN_HOLD, offsetSeconds, () -> frozenPose);
    }

    /**
     * Samples one clip, falling back when it is missing or empty.
     *
     * @param suffix        the clip suffix
     * @param time          the time to sample at
     * @param fallback      the supplier of the fallback pose
     * @return the sampled pose, or the fallback
     */
    private WeaponPose sampleOr(String suffix, double time, java.util.function.Supplier<WeaponPose> fallback) {
        WeaponPose sampled = sample(suffix, time);
        return sampled != null ? sampled : fallback.get();
    }

    /**
     * @param suffix the clip suffix
     * @param time   the phase
     * @return the clip's pose, or {@code null} when that clip is not declared
     */
    private WeaponPose sample(String suffix, double time) {
        BedrockAnimation clip = clips.get(suffix);
        if (clip == null) {
            return null;
        }
        WeaponPose pose = stripScale(WeaponPose.fromSampledAnimation(AnimationSampler.sample(clip, time)));
        return pose == null || pose.isEmpty() ? null : pose;
    }

    /**
     * Blends the four directional walking clips by the smoothed input.
     *
     * <p>This is the part of the old implementation that is kept verbatim, because it is what this framework's content is
     * authored for: the four clips share one phase, so a diagonal is half of each, and a direction change moves the weights
     * instead of switching a clip. A pack that only authors Point Blank's single {@code walking} clip is supported as a
     * fallback.</p>
     *
     * @param offsetSeconds the sub-tick offset, already scaled to the animation clock
     * @param forwardWeight the longitudinal direction weight, {@code -1} backward to {@code 1} forward
     * @param rightWeight   the lateral direction weight, {@code -1} left to {@code 1} right
     * @return the blended pose, or {@code null} when no walk clip is declared
     */
    private WeaponPose walkingPose(double offsetSeconds, double forwardWeight, double rightWeight) {
        double time = walkPhase + offsetSeconds;
        double forward = Math.abs(forwardWeight) < DIRECTION_EPSILON ? 0.0 : forwardWeight;
        double right = Math.abs(rightWeight) < DIRECTION_EPSILON ? 0.0 : rightWeight;
        if (forward == 0.0 && right == 0.0) {
            // No direction (a player pushing a wall): the single clip, if the pack has one, keeps the bob alive exactly as
            // the reference's walking state does; otherwise there is nothing to sample.
            return sample(WALKING, time);
        }
        double positive = Math.max(0.0, forward);
        double negative = Math.max(0.0, -forward);
        double leftward = Math.max(0.0, -right);
        double rightward = Math.max(0.0, right);
        double longitudinal = positive + negative;
        double lateral = leftward + rightward;
        if (longitudinal + lateral <= DIRECTION_EPSILON) {
            return sample(WALKING, time);
        }
        WeaponPose along = blendDirections(WALK_FORWARD, positive, WALK_BACKWARD, negative, time);
        WeaponPose across = blendDirections(WALK_LEFT, leftward, WALK_RIGHT, rightward, time);
        if (along == null) {
            return across != null ? across : sample(WALKING, time);
        }
        if (across == null) {
            return along;
        }
        float lateralShare = (float) (lateral / (longitudinal + lateral));
        return WeaponPoseBlend.blend(along, across, lateralShare);
    }

    /**
     * Blends one axis of the walking input.
     *
     * @param positive       the suffix used for a positive input
     * @param positiveWeight its weight, may be {@code 0}
     * @param negative       the suffix used for a negative input
     * @param negativeWeight its weight, may be {@code 0}
     * @param time           the shared phase
     * @return the blended pose of that axis, or {@code null} when neither clip exists
     */
    private WeaponPose blendDirections(String positive, double positiveWeight, String negative, double negativeWeight,
                                       double time) {
        WeaponPose positivePose = positiveWeight <= 0.0 ? null : sample(positive, time);
        WeaponPose negativePose = negativeWeight <= 0.0 ? null : sample(negative, time);
        if (positivePose == null) {
            return negativePose;
        }
        if (negativePose == null) {
            return positivePose;
        }
        double total = positiveWeight + negativeWeight;
        if (total <= 0.0) {
            return positivePose;
        }
        return WeaponPoseBlend.blend(positivePose, negativePose, (float) (negativeWeight / total));
    }

    /**
     * The root ({@code base}) channel of a pose, or {@code null} when it has none.
     *
     * <p>The movement layer only ever animates the root bone - its clips are authored as a gait on top of whatever the
     * weapon is doing and leave the hands, the bolt and the {@code ads_offset} bone to the base clip. When an idle base pose
     * is borrowed as the layer's carry ({@code frozenPose}), only its root channel may be taken: carrying the whole idle pose
     * into the additive overlay would add the idle's hand/bolt channels a second time on top of the base clip that already
     * supplies them - the "arm twitch" on a jump started from idle.</p>
     *
     * @param pose the pose to reduce, may be {@code null}
     * @return a pose holding only the root bone's channels, or {@code null}
     */
    private static WeaponPose rootOnlyPose(WeaponPose pose) {
        if (pose == null || pose.isEmpty()) {
            return null;
        }
        SampledBone root = pose.bone(ModelBoneNames.BASE);
        if (root == null) {
            return null;
        }
        Map<String, SampledBone> bones = new LinkedHashMap<>();
        bones.put(root.boneName(), root);
        return new WeaponPose(pose.animationName(), pose.timeSeconds(), bones, pose.issues());
    }

    /**
     * @param suffix a clip suffix
     * @return its authored length in seconds, {@code 0} when it is not declared
     */
    private double length(String suffix) {
        BedrockAnimation clip = clips.get(suffix);
        return clip == null ? 0.0 : Math.max(0.0, clip.lengthSeconds());
    }

    /**
     * @param suffix a clip suffix
     * @return whether the clip declares itself as looping
     */
    private boolean isLooping(String suffix) {
        BedrockAnimation clip = clips.get(suffix);
        return clip != null && clip.isLooping();
    }

    /**
     * @param value the reached time
     * @param total the clip's length
     * @return how far into the clip the time is, in {@code [0, 1]}; {@code 1} when the length is unknown
     */
    private static double fraction(double value, double total) {
        return total > 0.0 ? AnimationBlending.clamp01(value / total) : 1.0;
    }

    /**
     * Drops every scale channel of a movement pose.
     *
     * <p>A movement clip is a root motion; a scale channel in it would rescale the whole weapon, which no movement animation
     * is allowed to do. Removing the channel is what makes such a clip harmless instead of destructive.</p>
     *
     * @param pose the sampled pose
     * @return the same pose without scale channels, or {@code null} when nothing but scale was animated
     */
    private static WeaponPose stripScale(WeaponPose pose) {
        if (pose == null || pose.isEmpty()) {
            return null;
        }
        Map<String, SampledBone> bones = new LinkedHashMap<>();
        for (Map.Entry<String, SampledBone> entry : pose.bones().entrySet()) {
            SampledBone bone = entry.getValue();
            if (bone.rotation() == null && bone.position() == null) {
                continue;
            }
            bones.put(entry.getKey(), new SampledBone(entry.getKey(), bone.rotation(), bone.position(), null));
        }
        if (bones.isEmpty()) {
            return null;
        }
        return new WeaponPose(pose.animationName(), pose.timeSeconds(), bones, pose.issues());
    }

    /** @return the vertical response as this tick resolved it, in {@code [0, 1]}; used by tests and diagnostics. */
    public double verticalResponse() {
        return verticalResponse;
    }

    /** @return the landing reaction clip that is active, or {@code null}; used by the focused landing tests. */
    String activeLandingClip() {
        return landClip;
    }

    /** @return the layer's fade weight as this tick resolved it, in {@code [0, 1]}; the renderer uses
     *         {@link #weightAt(double)} so the fade is evaluated at the frame's own timestamp
     */
    public float weight() {
        // A directional walk is a *weighted sum* of up to four clips, and the sum of its weights is the input magnitude: at
        // half a stick the bob has to be half as deep, and a reversal has to pass through the rest pose. The multiplier is
        // taken from the smoothed weights, never from the raw input, so it cannot flicker. The run and airborne poses are
        // complete clips and are always applied at the layer's own weight.
        double scale = weight;
        if (state.isWalking() && !(state == LocomotionState.WALKING_AIMING && has(WALK_AIMING))) {
            scale *= Math.min(1.0, Math.sqrt(smoothedForward * smoothedForward + smoothedRight * smoothedRight));
        }
        return (float) AnimationBlending.clamp01(AnimationBlending.smoothstep(clamp01(scale)));
    }

    /** @return the current locomotion state, for diagnostics and tests. */
    public LocomotionState state() {
        return state;
    }

    /**
     * The locomotion state whose pose this tick actually contributes, which is not always {@link #state()}.
     *
     * <p>{@link LocomotionState#STANDING} and {@link LocomotionState#NONE} render no clip of their own: they keep the pose of
     * the state the player just left so the gait can fade out instead of being cut. The action-versus-locomotion permissions
     * must classify <em>that</em> pose, not the label the machine has already moved to - a draw that forbids the run would
     * otherwise receive the run through the "standing" carry, because standing is the idle category and
     * {@code DRAW_WITH_IDLE} is permitted.</p>
     *
     * @return the state whose pose is contributed, or {@code null} when the contribution is the weapon's own base pose (a
     *         landing tail, a jump from a standstill) rather than a locomotion pose
     */
    public LocomotionState poseSource() {
        if (state == LocomotionState.STANDING || state == LocomotionState.NONE) {
            return frozenPoseSource;
        }
        return state;
    }

    /**
     * The locomotion states whose poses make up this tick's contribution, so a permission can be checked against all of
     * them.
     *
     * <p>{@link #poseSource()} answers "which state produced the pose", but a running cross-fade blends the pose of the state
     * being left with the pose of the state being entered. A draw that forbids the run must not receive the run through the
     * <em>outgoing</em> half of a RUNNING -> STANDING fade either, and a reload that forbids the airborne pose must not
     * receive it through the outgoing half of an OFF_GROUND -> WALKING landing fade. Whenever one side of the blend is
     * forbidden the whole contribution is dropped for that edge (it is a tenth to a fifth of a second), which is the only way
     * to guarantee that the forbidden pose is not on screen at all.</p>
     *
     * @return the contributing states, never {@code null}, possibly empty when the layer contributes the weapon's own base
     *         pose only
     */
    public java.util.List<LocomotionState> contributingStates() {
        LocomotionState primary = poseSource();
        if (outgoingState == null || outgoingState == primary) {
            return primary == null ? java.util.List.of() : java.util.List.of(primary);
        }
        return primary == null ? java.util.List.of(outgoingState)
                : java.util.List.of(primary, outgoingState);
    }

    /**
     * @param which a state that just ended
     * @return the state whose pose that state was rendering: itself, or - for a state without a clip - the state it was
     *         carrying
     */
    private LocomotionState sourceOf(LocomotionState which) {
        if (which == null) {
            return null;
        }
        return which == LocomotionState.STANDING || which == LocomotionState.NONE ? frozenPoseSource : which;
    }

    /**
     * @param inspecting whether a grounded inspection should render the walk in place of a running clip (see
     *                   {@link #inspectGroundedWalk}). Only affects a grounded {@link LocomotionState#RUNNING}; airborne and
     *                   walking states are untouched, so this never changes the state machine's own state.
     */
    public void setInspectGroundedWalk(boolean inspecting) {
        if (this.inspectGroundedWalk == inspecting) {
            this.inspectGroundedWalk = inspecting;
            return;
        }
        if (state == LocomotionState.RUNNING) {
            // The override is being engaged or withdrawn while the run branch owns the state. Either way the pose the player
            // is looking at is the one this layer rendered on the previous tick - *before* the mode changes - so it is
            // captured here, while the old mode can still sample it: re-sampling after the switch returns the other pose
            // (the walk when engaging, the lowered run when withdrawing), which is exactly the hard cut both directions
            // used to show.
            WeaponPose onScreen = pose(Math.max(0.0, tickSeconds - 1.0E-9));
            if (onScreen != null && !onScreen.isEmpty()) {
                if (inspecting) {
                    inspectWalkEntryPose = onScreen;
                } else {
                    inspectWalkReleasePose = onScreen;
                }
            }
        }
        this.inspectGroundedWalk = inspecting;
    }

    /** @return whether a grounded run is currently rendering the walking blend for an inspection (for tests/diagnostics). */
    public boolean isInspectGroundedWalkActive() {
        return inspectGroundedWalk && state == LocomotionState.RUNNING;
    }

    /** @return the shared walking phase in seconds, for diagnostics and tests. */
    public double walkPhase() {
        return walkPhase;
    }

    /** @return the prepare-running clip's playback time in seconds, for diagnostics and tests. */
    public double prepareTime() {
        return prepareTime;
    }

    /** @return the running clip's playback time in seconds, for diagnostics and tests. */
    public double runTime() {
        return runTime;
    }

    /** @return the complete-running clip's playback time in seconds, for diagnostics and tests. */
    public double completeTime() {
        return completeTime;
    }

    /** @return the airborne clock in seconds, for diagnostics and tests. */
    public double airTime() {
        return airTime;
    }

    /** @return the smoothed playback-rate multiplier, for diagnostics and tests. */
    public double speedScale() {
        return speedScale;
    }

    /** @return whether the layer currently contributes anything. */
    public boolean active() {
        return !clips.isEmpty() && weight > 0.0 && pose(0.0) != null;
    }
}









