package com.arg_studios.arg_weaponry.attachment.client.animation;

import com.arg_studios.arg_weaponry.weapon.animation.AnimationFile;
import com.arg_studios.arg_weaponry.weapon.animation.BedrockAnimation;
import com.arg_studios.arg_weaponry.weapon.animation.BoneInfluence;
import com.arg_studios.arg_weaponry.weapon.animation.LoopMode;
import com.arg_studios.arg_weaponry.weapon.animation.LocomotionIntent;
import com.arg_studios.arg_weaponry.weapon.animation.LocomotionState;
import com.arg_studios.arg_weaponry.weapon.animation.MovementLayer;
import com.arg_studios.arg_weaponry.weapon.animation.MovementState;
import com.arg_studios.arg_weaponry.weapon.animation.SampledBone;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponAnimationController;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPoseBlend;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPoseLayers;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponTransition;
import com.arg_studios.arg_weaponry.weapon.grip.GripPoseBlend;
import com.arg_studios.arg_weaponry.weapon.model.ModelBoneNames;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;


public final class AttachmentScreenLocomotion {

    /** The default length of a cross-fade: between two jump clips, and of the whole jump layer in and out. */
    public static final double DEFAULT_FADE_SECONDS = 0.12D;

    /** The identity scale, i.e. the scale a channel offset is measured from and towards. */
    private static final Vec3 UNIT_SCALE = new Vec3(1.0F, 1.0F, 1.0F);

    /** A reference scale component at or below this magnitude cannot define a ratio, so it contributes the identity. */
    private static final float SCALE_EPSILON = 1.0E-6F;

    /** An axis input at or below this magnitude is treated as "no input", not as a direction that reversed. */
    private static final double DIRECTION_EPSILON = 1.0E-4;

    /** The most a single tick may contribute, the same clamp the animation controller applies. */
    private static final double MAX_TICK_SECONDS = 0.25D;

    /**
     * How much faster the walking clip plays while the player sprints.
     *
     * <p>The screen deliberately has no running animation: sprinting is the walking clip at a higher playback rate, which is
     * what makes it read as "the same movement, faster" instead of a different animation taking over. The multiplier is fed
     * through {@link LocomotionIntent#speedScale()} - the project's playback-rate input - so `MovementLayer` smooths it and
     * the walk cycle keeps its phase; only the rate changes.</p>
     */
    public static final double SPRINT_RATE = 1.6D;

    /**
     * The length of the gait's blend in, in seconds.
     *
     * <p>The locomotion layer's own weight is scaled by the instantaneous input magnitude, so releasing the keys collapsed
     * the gait in one or two ticks - measured as a 22 degree step of the weapon root on the frame the player stopped. This
     * screen blends the gait with its own ramp instead, so idle hands over smoothly and the walk fades rather than being
     * replaced. The ramp is long enough that a full-amplitude gait enters in frames of a few degrees.</p>
     */
    public static final double WALK_IN_SECONDS = 0.2D;

    /**
     * The length of the gait's blend back out, in seconds.
     *
     * <p>Longer than the blend in: releasing the keys is the moment the weapon root relaxes back onto the screen pose, and a
     * quarter of a second is what turns that into a settle instead of a step - a 40 degree gait fades out in frames of about
     * seven degrees instead of twenty-two.</p>
     */
    public static final double WALK_OUT_SECONDS = 0.25D;

    /** The length of the input-magnitude smoothing, so a direction change is a weight change and not a step. */
    private static final double MAGNITUDE_BLEND_SECONDS = 0.12D;

    /**
     * The length of the cross-fade a direction reversal gets.
     *
     * <p>{@code MovementLayer} mixes the four directional clips by <em>unsigned</em> weights, so a directional clip is either
     * at full amplitude or absent: on a reversal both halves of an axis reach zero together, the axis contributes nothing for
     * a tick, and the opposite clip takes over at full amplitude. The layer's own smoothing is an exponential approach that
     * covers 68 percent of the change per tick, so the whole reversal happens inside one or two ticks - measured as a 12.4
     * degree step of the weapon root in a single frame. Weighting cannot fix that (the amplitude is already full), so the
     * reversal is a <em>pose</em> cross-fade here, over the same zero-velocity curve the jump hand-overs use.</p>
     */
    private static final double DIRECTION_BLEND_SECONDS = 0.2D;

    /** The jump life cycle. */
    public enum Jump {
        /** No dedicated airborne clip is playing. */
        NONE,
        /** {@code attachments_screen_jump_start} is playing once. */
        START,
        /** {@code attachments_screen_jump_loop} is looping. */
        LOOP,
        /** {@code attachments_screen_jump_end} is playing once. */
        END,
        /**
         * {@code attachments_screen_off_ground} is looping: the player is in the air without a jump transition of its own,
         * which is creative flight, a fall, or a weapon that authors no take-off clip.
         */
        OFF_GROUND
    }

    private final MovementLayer locomotion = new MovementLayer();
    private final WeaponAnimationController jumpController = new WeaponAnimationController();
    private final WeaponTransition jumpFade = new WeaponTransition();
    private final GripPoseBlend jumpWeight = new GripPoseBlend();

    /** The gait's own in/out ramp; see {@link #WALK_IN_SECONDS} and {@link #WALK_OUT_SECONDS}. */
    private final GripPoseBlend walkWeight = new GripPoseBlend();

    /** The previous tick's gait weight, so a fade is a ramp inside the tick and not a staircase. */
    private float previousWalkWeight;

    /**
     * The last gait pose that was sampled.
     *
     * <p>{@code MovementLayer} deliberately produces no pose in its standing state, so the instant the state machine leaves
     * the walk the layer has nothing to give - and a fade-out that still had weight left would be cut to the screen pose in
     * one frame. Holding the last sampled gait pose for the length of the fade is the same rule the controller applies to a
     * one-shot clip: the outgoing contribution holds its final frame until the transition completes.</p>
     */
    private WeaponPose lastGaitPose;

    /** Whether the gait is wanted this tick; the last pose is only held while it is fading <em>out</em>. */
    private boolean walkWanted;

    /** The smoothed input magnitude, in {@code [0, 1]}: how much of the walk cycle the player is actually asking for. */
    private double magnitudeGain;
    private double previousMagnitudeGain;

    /** The gait's direction cross-fade: the reversal is blended in pose space, not in weight space. */
    private final WeaponTransition gaitFade = new WeaponTransition();

    /**
     * The last direction each axis of the input actually pointed in, used to recognise the tick a direction reverses on.
     *
     * <p>Kept across neutral ticks on purpose: a player switching from left to right releases one key before pressing the
     * other, and holding both for a tick cancels them to exactly zero as well, so the lateral axis is neutral on the tick
     * between the two directions. Comparing with the last <em>non-neutral</em> direction is what still recognises that
     * reversal when the opposite key takes over.</p>
     */
    private double previousForward;
    private double previousRight;

    /**
     * Whether a reversal was recognised on a tick the locomotion layer had no pose for yet.
     *
     * <p>After a neutral tick the state machine may re-enter the walk a tick later than the key that caused it, so the pose
     * to fade <em>from</em> is the held one and the cross-fade has to start on the first tick a live pose exists.</p>
     */
    private boolean pendingReversal;

    /**
     * The jump clip's own first frame, captured when the jump starts.
     *
     * <p>The jump clips are authored as poses for the same rig as the screen clips, so the honest question is not "what pose
     * should the weapon be in" - the screen and the locomotion already answer that - but "how far does the jump move it from
     * where the jump starts". Every channel the jump authors is therefore applied as a delta from this reference, which is
     * what makes the airborne pose ride on top of the screen pose instead of replacing it, and what makes entering it a
     * hand-over with no step.</p>
     */
    private WeaponPose jumpReference;

    /** The jump clip the running cross-fade is leaving, so its coverage is reported for the fade's whole length. */
    private BedrockAnimation outgoingJumpClip;
    private double outgoingJumpTime;
    private boolean outgoingJumpHolds;

    private BedrockAnimation jumpStart;
    private BedrockAnimation jumpLoop;
    private BedrockAnimation jumpEnd;

    /**
     * {@code attachments_screen_off_ground}: the airtime that has no jump transition of its own, played as a loop.
     *
     * <p>Optional content like the jump clips. It is what covers creative flight, a fall, or a weapon that authors no
     * take-off clip, so the grounded walk cycle is never what plays while the player is in the air.</p>
     */
    private BedrockAnimation offGround;

    private Jump jump = Jump.NONE;
    private boolean wasAirborne;
    private float previousJumpWeight;
    private WeaponPose lastJumpPose;
    private double fadeSeconds = DEFAULT_FADE_SECONDS;
    private double tickSeconds = 0.05D;

    /**
     * Binds the clips this layer may play.
     *
     * <p>Every argument is optional: no locomotion file means no gait, and no jump clip means the gait keeps the pose for the
     * whole jump. Nothing is invented and the gameplay jump clips are never substituted.</p>
     *
     * @param locomotionFile the weapon's locomotion clips, may be {@code null}
     * @param jumpStartClip  {@code attachments_screen_jump_start}, may be {@code null}
     * @param jumpLoopClip   {@code attachments_screen_jump_loop}, may be {@code null}
     * @param jumpEndClip    {@code attachments_screen_jump_end}, may be {@code null}
     * @return whether anything can be composed at all
     */
    public boolean bind(AnimationFile locomotionFile, BedrockAnimation jumpStartClip, BedrockAnimation jumpLoopClip,
                        BedrockAnimation jumpEndClip) {
        return bind(locomotionFile, jumpStartClip, jumpLoopClip, jumpEndClip, null);
    }

    /**
     * Binds the clips this layer may play, including the dedicated off-ground pose.
     *
     * @param locomotionFile the weapon's locomotion clips, may be {@code null}
     * @param jumpStartClip  {@code attachments_screen_jump_start}, may be {@code null}
     * @param jumpLoopClip   {@code attachments_screen_jump_loop}, may be {@code null}
     * @param jumpEndClip    {@code attachments_screen_jump_end}, may be {@code null}
     * @param offGroundClip  {@code attachments_screen_off_ground}, may be {@code null}
     * @return whether anything can be composed at all
     */
    public boolean bind(AnimationFile locomotionFile, BedrockAnimation jumpStartClip, BedrockAnimation jumpLoopClip,
                        BedrockAnimation jumpEndClip, BedrockAnimation offGroundClip) {
        boolean bound = locomotion.bind(locomotionFile);
        jumpStart = jumpStartClip;
        jumpLoop = jumpLoopClip;
        jumpEnd = jumpEndClip;
        offGround = offGroundClip;
        jumpController.stop();
        jumpFade.clear();
        jumpWeight.reset();
        outgoingJumpClip = null;
        jump = Jump.NONE;
        wasAirborne = false;
        lastJumpPose = null;
        jumpReference = null;
        walkWeight.reset();
        previousWalkWeight = 0.0F;
        magnitudeGain = 0.0;
        previousMagnitudeGain = 0.0;
        gaitFade.clear();
        previousForward = 0.0;
        previousRight = 0.0;
        pendingReversal = false;
        return bound || hasJump() || hasOffGround();
    }

    /**
     * Continues the locomotion track the held weapon's own controller is at.
     *
     * <p>The gameplay controller keeps running while the screen is open, so without this the screen's gait would start at
     * phase zero while the weapon's own gait is halfway through a step: the two would disagree for as long as the screen is
     * open, and closing it would step the weapon root by that difference. Adopting the timeline - the phase, the direction
     * weights, the state and the weight, which is exactly what {@code MovementLayer#restore} is for - makes the two gaits the
     * same gait, so the hand-off back to gameplay is continuous.</p>
     *
     * @param timeline the drawn weapon's locomotion timeline, may be {@code null}
     */
    public void syncLocomotion(MovementLayer.Timeline timeline) {
        locomotion.restore(timeline);
    }

    /** @return whether a locomotion clip is bound, so the gait can contribute. */
    public boolean hasLocomotion() {
        return !locomotion.isEmpty();
    }

    /** @return whether at least one dedicated jump clip is bound. */
    public boolean hasJump() {
        return jumpStart != null || jumpLoop != null || jumpEnd != null;
    }

    /** @return whether the dedicated off-ground clip is bound, so an airtime without a jump has its own pose. */
    public boolean hasOffGround() {
        return offGround != null;
    }

    /** @return the gait state the locomotion layer resolved this tick, for diagnostics and tests. */
    public LocomotionState state() {
        return locomotion.state();
    }

    /** @return the jump life cycle this tick, for diagnostics and tests. */
    public Jump jump() {
        return jump;
    }

    /** @return the weight of the jump layer in {@code [0, 1]}, for diagnostics and tests. */
    public float jumpWeight() {
        return jumpWeight.weight();
    }

    /** @return the playback-rate multiplier the gait is running at, for diagnostics and tests. */
    public double speedScale() {
        return locomotion.speedScale();
    }

    /** @return the clip the jump layer is playing, or {@code null}; for diagnostics and tests. */
    public String jumpClipName() {
        return jumpController.animationName();
    }

    /** Overrides the cross-fade length; a non-positive or non-finite value restores the default. */
    /** @return the weight of the walking contribution for this frame, for diagnostics and tests. */
    public double sprintRate() {
        return SPRINT_RATE;
    }

    public void setFadeSeconds(double seconds) {
        fadeSeconds = Double.isFinite(seconds) && seconds > 0.0 ? seconds : DEFAULT_FADE_SECONDS;
    }

    /** Forgets both layers, e.g. when the screen closes or the weapon changes. */
    public void reset() {
        locomotion.reset();
        walkWeight.reset();
        previousWalkWeight = 0.0F;
        magnitudeGain = 0.0;
        previousMagnitudeGain = 0.0;
        jumpController.stop();
        jumpFade.clear();
        jumpWeight.reset();
        jump = Jump.NONE;
        wasAirborne = false;
        lastJumpPose = null;
        jumpReference = null;
        gaitFade.clear();
        previousForward = 0.0;
        previousRight = 0.0;
        pendingReversal = false;
    }

    /**
     * Advances the gait and the jump life cycle by one client tick.
     *
     * @param movement     the player's movement this tick, may be {@code null} for "not moving"
     * @param deltaSeconds the tick length in seconds
     */
    public void tick(MovementState movement, double deltaSeconds) {
        double delta = Double.isFinite(deltaSeconds) ? Math.max(0.0, Math.min(MAX_TICK_SECONDS, deltaSeconds)) : 0.0;
        MovementState state = movement == null ? MovementState.STILL : movement;
        tickSeconds = delta > 0.0 ? delta : tickSeconds;
        // Three facts are masked on the way into the layer, and each has its reason:
        //   airborne / vertical velocity - the gait is this screen's ground cycle and the dedicated jump clips cover the
        //     air; without the mask MovementLayer would play its gameplay jump and landing clips.
        //   sprinting / sprintIntent - the screen has no running animation. Sprinting is the walking clip at a higher
        //     playback rate, so the state machine must never reach PREPARE_RUNNING or RUNNING.
        //   speedScale - multiplied by SPRINT_RATE while sprinting, which is the rate the walk cycle advances at.
        LocomotionIntent source = state.intent();
        LocomotionIntent intent = new LocomotionIntent(source.movementIntent(), false, source.forwardKey(),
                source.backwardKey(), source.leftKey(), source.rightKey(), source.slow(), source.offGroundAllowed(),
                source.speedScale() * (state.sprinting() ? SPRINT_RATE : 1.0));
        MovementState grounded = new MovementState(state.forward(), state.right(), false, false, intent, 0.0);
        // The walk cycle stays uncomposed while the player is in the air: an airborne player is not walking, and composing the
        // gait under the jump was what made a jump or a creative flight read as "still running". The gait's own ramp takes it
        // out and back in, so the hand-over on both edges is a blend and not a cut.
        locomotion.update(grounded, delta, false, 1.0, false, false, null);
        advanceWalk(grounded, state.airborne(), delta);
        advanceJump(state.airborne(), state.flying(), delta);
    }

    /**
     * The screen pose with the gait and the jump composed over it, in authored space.
     *
     * <p>Three independent layers contribute, in this order, and each one only ever adds:</p>
     * <ol>
     *   <li>the screen pose itself, which owns everything neither of the other two animates;</li>
     *   <li>the gait - idle, walking, strafing, diagonal, sprinting - added on the weapon root and cross-faded in pose space
     *       when the player reverses direction, and faded out entirely while the player is airborne;</li>
     *   <li>the dedicated airborne clips - the jump ladder, or the off-ground pose when the airtime has no jump behind it -
     *       added as a reference-relative delta so they ride on the screen pose.</li>
     * </ol>
     *
     * @param screenPose    the pose the screen timeline produced this frame, may be {@code null}
     * @param offsetSeconds the frame's sub-tick offset in seconds
     * @return the pose the grip composition must consume; {@code screenPose} itself when neither layer contributes
     */
    public WeaponPose compose(WeaponPose screenPose, double offsetSeconds) {
        if (screenPose == null) {
            // Nothing to compose over: the screen no longer owns the pose (it closed, or the timeline is inactive).
            return null;
        }
        WeaponPose result = screenPose;
        if (!locomotion.isEmpty()) {
            float weight = walkWeightAt(offsetSeconds);
            WeaponPose gait = locomotion.pose(offsetSeconds);
            if (gait != null) {
                // A direction reversal is cross-faded in pose space, from the pose that is on screen to the live one.
                WeaponPose faded = gaitFade.apply(gait, offsetSeconds);
                gait = faded == null ? gait : faded;
                lastGaitPose = gait;
            } else if (weight > 0.0F && !walkWanted && lastGaitPose != null) {
                // The layer stopped producing a pose while this fade still has weight: hold its last frame, exactly like a
                // one-shot clip holds its final pose until the transition finishes. Only a pose from the last couple of ticks
                // is held, so a fresh walk-in can never resurrect an old one.
                gait = lastGaitPose;
            }
            if (weight <= 0.0F) {
                lastGaitPose = null;
                gaitFade.clear();
            }
            if (gait != null && weight > 0.0F) {
                // Additive on the master bone: the screen keeps the root motion it authored and the gait rides on top, exactly
                // like the gameplay controller composes movement into a pose an action owns.
                result = WeaponPoseLayers.composeActionMovement(result, gait, result, false, weight);
            }
        }
        float weight = jumpWeightAt(offsetSeconds);
        WeaponPose jumpPose = jumpPose(offsetSeconds);
        if (jumpPose != null && weight > 0.0F) {
            result = addDelta(result, jumpPose, jumpReference, weight);
        }
        return result == null ? screenPose : result;
    }

    /**
     * The authored coverage of this frame: the jump clip the screen composes with, so the grip composition knows which arm
     * channels the jump layer moves. The gait animates the weapon root only, which the arm composition never reads.
     *
     * @param offsetSeconds the frame's sub-tick offset in seconds
     * @return the coverage, {@link BoneInfluence#NONE} when nothing is composed
     */
    public BoneInfluence influence(double offsetSeconds) {
        BedrockAnimation clip = jumpController.clip();
        if (clip == null || jumpWeight.weight() <= 0.0F) {
            return BoneInfluence.NONE;
        }
        boolean holds = jumpController.effectiveLoopMode() != LoopMode.LOOP;
        BoneInfluence coverage = BoneInfluence.of(List.of(new BoneInfluence.Track(clip,
                jumpController.sampledTime(offsetSeconds), 1.0F, holds)));
        if (jumpFade.isActive() && outgoingJumpClip != null && outgoingJumpClip != clip) {
            coverage = coverage.union(BoneInfluence.of(List.of(new BoneInfluence.Track(outgoingJumpClip,
                    outgoingJumpTime, 1.0F, outgoingJumpHolds))));
        }
        return coverage.armsOnly();
    }

    /**
     * Advances the airborne life cycle: take-off starts it, landing ends it, and the controller's own end moves it on.
     *
     * @param airborne     whether the player is off the ground this tick
     * @param flying       whether the player is flying (creative flight), i.e. airborne without a jump transition
     * @param deltaSeconds the tick length
     */
    private void advanceJump(boolean airborne, boolean flying, double deltaSeconds) {
        // Advance the fade that was already running before this tick's edges are examined, so a fade started by this tick
        // begins at zero on the first rendered frame instead of already being a tick into its curve.
        jumpFade.advance(deltaSeconds);
        boolean takeoff = airborne && !wasAirborne;
        boolean landing = !airborne && wasAirborne;
        wasAirborne = airborne;
        if (takeoff) {
            beginAirborne(flying);
        }
        if (airborne && jump == Jump.NONE) {
            // Airborne with nothing of its own to play - the screen was opened in the air, or no take-off clip is authored -
            // is exactly the off-ground pose: a loop, started once and never restarted while the player stays up.
            beginOffGround();
        }
        if (landing) {
            beginLanding();
        }
        if (jump != Jump.NONE) {
            jumpController.tick(deltaSeconds);
            if (jumpController.isFinished()) {
                switch (jump) {
                    case START -> beginLoop();
                    case END -> endJump();
                    default -> {
                        // A loop never finishes.
                    }
                }
            }
        }
        previousJumpWeight = jumpWeight.weight();
        jumpWeight.advance(deltaSeconds, jump != Jump.NONE, fadeSeconds, fadeSeconds);
        if (jumpWeight.isIdle()) {
            lastJumpPose = null;
            jumpReference = null;
        }
    }

    /**
     * The player left the ground: a jump plays its own ladder, while flight has no take-off and goes straight to the
     * off-ground pose.
     *
     * @param flying whether the player is flying, so the airtime is not a jump
     */
    private void beginAirborne(boolean flying) {
        if (flying) {
            // Creative flight: the player did not jump and is not going to land on the jump's arc, so the jump ladder would
            // play a take-off reaction to nothing. The dedicated off-ground loop is the whole airtime.
            beginOffGround();
            return;
        }
        beginJump();
    }

    /** Take-off: the dedicated opening clip, or the loop directly, or the off-ground pose. */
    private void beginJump() {
        if (jumpStart != null) {
            startJumpClip(jumpStart, LoopMode.ONCE, Jump.START);
        } else if (jumpLoop != null) {
            startJumpClip(jumpLoop, LoopMode.LOOP, Jump.LOOP);
        } else {
            // No dedicated take-off clip: the off-ground pose covers the airtime when it is authored, and otherwise the gait
            // keeps the pose through the jump. The gameplay jump clips are never substituted.
            beginOffGround();
            return;
        }
        // The pose the jump starts from is the reference every authored channel is measured against. Capturing it from the
        // clip itself means the delta is zero on the first frame - no take-off pop - whatever space the author worked in: a
        // clip authored from the screen pose contributes its motion, and a clip authored as a bare offset contributes itself.
        jumpReference = jumpController.poseAt(0.0);
    }

    /**
     * The dedicated off-ground pose: the airtime that carries no jump transition of its own - creative flight, a fall, or a
     * weapon that authors no take-off clip - loops {@code attachments_screen_off_ground} until the player touches down.
     *
     * <p>It is deliberately one clip with no life cycle: it is started once when the player becomes airborne without a jump
     * and only ever hands over (to the landing clip, or by fading out), so a flight that lasts a minute is one continuous
     * loop and not a restart per state change.</p>
     */
    private void beginOffGround() {
        if (offGround == null || jump == Jump.OFF_GROUND) {
            return;
        }
        startJumpClip(offGround, LoopMode.LOOP, Jump.OFF_GROUND);
        // As for the jump, the clip's own first frame is the reference its authored channels are measured against, so entering
        // the off-ground pose is a hand-over with no step even though the clip is an absolute pose for the rig.
        jumpReference = jumpController.poseAt(0.0);
    }

    /** The opening clip finished while still airborne: hand over to the loop, or hold the opening pose if there is none. */
    private void beginLoop() {
        if (jumpLoop != null) {
            startJumpClip(jumpLoop, LoopMode.LOOP, Jump.LOOP);
        }
    }

    /**
     * Landing: the dedicated landing clip, or - when the weapon authors none - the current jump pose fading out while the gait
     * takes the pose back.
     */
    private void beginLanding() {
        if (jump == Jump.NONE) {
            return;
        }
        if (jumpEnd != null) {
            startJumpClip(jumpEnd, LoopMode.ONCE, Jump.END);
            return;
        }
        jump = Jump.NONE;
        jumpController.stop();
        jumpFade.clear();
    }

    /** The landing clip finished: the layer fades out and the locomotion state that is current takes over. */
    private void endJump() {
        jump = Jump.NONE;
        jumpController.stop();
    }

    /**
     * Starts one jump clip, cross-fading from the pose that is on screen.
     *
     * <p>This is what makes a landing that happens while the opening clip is still playing, or a second take-off during a
     * landing, a blend instead of a cut: the outgoing pose is the last jump pose that was sampled, and the transition covers
     * the gap with a zero-velocity curve at both ends.</p>
     */
    private void startJumpClip(BedrockAnimation animation, LoopMode mode, Jump next) {
        if (lastJumpPose != null) {
            jumpFade.start(lastJumpPose, fadeSeconds);
            // Remember which clip is being left: its coverage has to stay part of this frame's ownership until the fade has
            // finished, or a channel only it keys would be pulled back to the grip base in the middle of the hand-over.
            outgoingJumpClip = jumpController.clip();
            outgoingJumpTime = jumpController.sampledTime(0.0);
            outgoingJumpHolds = jumpController.effectiveLoopMode() != LoopMode.LOOP;
        } else {
            jumpFade.clear();
            outgoingJumpClip = null;
        }
        jumpController.play(animation, mode);
        jump = next;
    }

    /** @return the jump pose this frame, cross-faded between jump clips, or the held pose while the layer fades out */
    private WeaponPose jumpPose(double offsetSeconds) {
        if (jumpController.clip() == null) {
            return lastJumpPose;
        }
        WeaponPose sampled = jumpController.poseAt(offsetSeconds);
        if (sampled == null || sampled.isEmpty()) {
            return lastJumpPose;
        }
        WeaponPose blended = jumpFade.apply(sampled, offsetSeconds);
        WeaponPose result = blended == null ? sampled : blended;
        lastJumpPose = result;
        return result;
    }

    /**
     * The jump layer's weight for this frame, interpolated across the tick so a fade is a ramp rather than a staircase.
     */
    private float jumpWeightAt(double offsetSeconds) {
        float current = jumpWeight.weight();
        if (!(tickSeconds > 0.0) || !Double.isFinite(offsetSeconds)) {
            return current;
        }
        double fraction = Math.max(0.0, Math.min(1.0, offsetSeconds / tickSeconds));
        return (float) (previousJumpWeight + (current - previousJumpWeight) * fraction);
    }

    /**
     * Adds one pose's own movement to another, bone by bone and channel by channel.
     *
     * <h2>Why a delta and not a replacement</h2>
     * <p>The dedicated jump clips are authored as poses for the same rig the screen clips animate, so blending one over the
     * locomotion-composed pose <em>replaces</em> every channel it touches - {@code base} included - and the gait disappears
     * for as long as the jump plays. That is measurable: with the shipped walk clip composed over the shipped screen loop,
     * the walk's root contribution was {@code +0.32} degrees before take-off and {@code -0.18} degrees at full jump weight
     * even though the walk never stopped. A jump is a movement, not a pose: what it contributes is how far it takes each
     * channel away from the pose it started at, and that is what is applied here.</p>
     *
     * <p>Position adds the reference-relative offset, rotation composes the reference-relative rotation after the base one,
     * and scale multiplies by the reference-relative ratio. A channel the jump does not author is left exactly as the base
     * has it, and a channel the base does not author starts from the model's own rest value, so neither layer is normalised,
     * clamped or discarded. The authored {@code (1, 1.5, 1)} stretch survives because the ratio against an identical
     * reference is the identity.</p>
     *
     * @param base      the pose that owns everything the delta does not move, may be {@code null}
     * @param pose      the pose whose movement is being added, may be {@code null}
     * @param reference the pose {@code pose} started from, i.e. its own first frame, may be {@code null}
     * @param weight    how much of the movement to apply, {@code 0..1}
     * @return the composed pose, or {@code base} when nothing applies
     */
    static WeaponPose addDelta(WeaponPose base, WeaponPose pose, WeaponPose reference, float weight) {
        float clamped = Float.isFinite(weight) ? Math.max(0.0F, Math.min(1.0F, weight)) : 0.0F;
        if (pose == null || pose.isEmpty() || clamped <= 0.0F) {
            return base;
        }
        WeaponPose anchorPose = reference == null ? WeaponPose.NONE : reference;
        WeaponPose source = base == null ? WeaponPose.NONE : base;
        Map<String, SampledBone> bones = new LinkedHashMap<>(source.bones());
        boolean applied = false;
        for (Map.Entry<String, SampledBone> entry : pose.bones().entrySet()) {
            SampledBone incoming = entry.getValue();
            SampledBone existing = source.bone(entry.getKey());
            SampledBone anchor = anchorPose.bone(entry.getKey());
            Vec3 rotation = deltaRotation(existing, incoming, anchor, clamped);
            Vec3 position = deltaPosition(existing, incoming, anchor, clamped);
            Vec3 scale = deltaScale(existing, incoming, anchor, clamped);
            if (rotation == null && position == null && scale == null) {
                continue;
            }
            bones.put(entry.getKey(), new SampledBone(entry.getKey(), rotation, position, scale));
            applied = true;
        }
        return applied ? new WeaponPose(source.animationName(), source.timeSeconds(), bones, source.issues()) : source;
    }

    /**
     * @return the base rotation with the reference-relative rotation of the added pose composed after it, at {@code weight}
     */
    private static Vec3 deltaRotation(SampledBone base, SampledBone incoming, SampledBone anchor, float weight) {
        Vec3 existing = base == null ? null : base.rotation();
        if (incoming.rotation() == null) {
            return existing;
        }
        Vec3 from = anchor == null ? null : anchor.rotation();
        return WeaponPoseBlend.compose(existing, WeaponPoseBlend.scaleDelta(
                WeaponPoseBlend.relative(from, incoming.rotation()), weight));
    }

    /**
     * @return the base position plus the reference-relative offset of the added pose, scaled by {@code weight}
     */
    private static Vec3 deltaPosition(SampledBone base, SampledBone incoming, SampledBone anchor, float weight) {
        Vec3 existing = base == null ? null : base.position();
        if (incoming.position() == null) {
            return existing;
        }
        Vec3 from = anchor == null || anchor.position() == null ? Vec3.ZERO : anchor.position();
        Vec3 target = existing == null ? Vec3.ZERO : existing;
        return new Vec3(target.x() + (incoming.position().x() - from.x()) * weight,
                target.y() + (incoming.position().y() - from.y()) * weight,
                target.z() + (incoming.position().z() - from.z()) * weight);
    }

    /**
     * @return the base scale multiplied by the reference-relative ratio of the added pose, blended from the identity
     */
    private static Vec3 deltaScale(SampledBone base, SampledBone incoming, SampledBone anchor, float weight) {
        Vec3 existing = base == null ? null : base.scale();
        if (incoming.scale() == null) {
            return existing;
        }
        Vec3 reference = anchor == null ? null : anchor.scale();
        Vec3 ratio = scaleRatio(incoming.scale(), reference);
        Vec3 target = existing == null ? UNIT_SCALE : existing;
        Vec3 delta = new Vec3(UNIT_SCALE.x() + (ratio.x() - UNIT_SCALE.x()) * weight,
                UNIT_SCALE.y() + (ratio.y() - UNIT_SCALE.y()) * weight,
                UNIT_SCALE.z() + (ratio.z() - UNIT_SCALE.z()) * weight);
        return new Vec3(target.x() * delta.x(), target.y() * delta.y(), target.z() * delta.z());
    }

    /**
     * @param value     the authored scale of the added pose
     * @param reference its own reference scale, may be {@code null}
     * @return the per-axis ratio; a reference component too small to divide by contributes the identity
     */
    private static Vec3 scaleRatio(Vec3 value, Vec3 reference) {
        if (reference == null) {
            return value;
        }
        return new Vec3(componentRatio(value.x(), reference.x()), componentRatio(value.y(), reference.y()),
                componentRatio(value.z(), reference.z()));
    }

    /** @return {@code value / reference}, or {@code 1} when the reference cannot define the ratio */
    private static float componentRatio(float value, float reference) {
        return Math.abs(reference) <= SCALE_EPSILON || !Float.isFinite(value) ? 1.0F : value / reference;
    }

    /**
     * Advances the gait's own blend and the smoothed input magnitude by one client tick.
     *
     * <p>{@code MovementLayer} advances the walk cycle every tick; this method only decides how much of it is composed.
     * The layer's own weight is scaled by the <em>instantaneous</em> input magnitude, which is why the gait used to collapse
     * in one or two ticks when the player stopped - a 22 degree step of the weapon root, measured. This ramp is the screen's
     * own: it fades in over {@link #WALK_IN_SECONDS} and out over {@link #WALK_OUT_SECONDS}, and the magnitude is smoothed,
     * so idle takes over smoothly and
     * a direction change is a weight change rather than a step.</p>
     *
     * @param grounded     the movement of this tick, with the airborne flag masked out of the layer itself
     * @param airborne     whether the player is off the ground, which is never a walking player
     * @param deltaSeconds the tick length in seconds
     */
    private void advanceWalk(MovementState grounded, boolean airborne, double deltaSeconds) {
        previousWalkWeight = walkWeight.weight();
        previousMagnitudeGain = magnitudeGain;
        // Advance the fade this layer already had running before this tick's direction is examined, so a fade started by this
        // tick begins at zero on the first rendered frame instead of already being a tick into its curve.
        gaitFade.advance(deltaSeconds);
        // An airborne player is not walking: the ground cycle must not play while the jump or the off-ground pose owns the
        // airtime. The gait's own ramp takes it out (and back in on touch-down), so both edges stay a blend.
        boolean moving = grounded.moving() && !airborne;
        // The ramp follows whether the gait actually contributes, not whether the player is pushing a key: the state machine
        // needs a tick or two to leave STANDING, and ramping the weight up before the layer produces a pose made the pose
        // appear at 60 percent strength in a single frame (a 5.9 degree step, measured on a strafe out of idle).
        WeaponPose live = moving ? locomotion.pose(0.0) : null;
        boolean contributing = live != null && !live.isEmpty();
        walkWanted = contributing;
        walkWeight.advance(deltaSeconds, contributing, WALK_IN_SECONDS, WALK_OUT_SECONDS);
        if (moving) {
            // The magnitude is smoothed so a direction change, or a key released for one tick, is a weight change and not a
            // step. It is deliberately frozen while the player is not moving: the fade-out is the walk weight's own ramp, and
            // letting the magnitude collapse at the same time multiplied two ramps together and made the first frame after
            // release drop more than half of the gait at once (measured as a 7.3 degree step).
            magnitudeGain = approach(magnitudeGain, Math.min(1.0, grounded.magnitude()), deltaSeconds,
                    MAGNITUDE_BLEND_SECONDS);
            // A reversal is the one direction change weights cannot smooth: the layer samples one clip until the axis crosses
            // zero and the opposite clip from then on, both at full amplitude, so the pose flips between them inside a tick.
            // Starting a pose cross-fade keeps the pose that is on screen and slerps it into the new gait over
            // DIRECTION_BLEND_SECONDS, so the walk changes direction instead of cutting to it.
            if (directionReversed(grounded)) {
                pendingReversal = true;
            }
            // The fade starts on the first tick the layer has a pose for the new direction: after a neutral tick the pose that
            // is on screen is the held one, and that is the pose the blend has to start from.
            if (pendingReversal && contributing && lastGaitPose != null) {
                gaitFade.start(lastGaitPose, DIRECTION_BLEND_SECONDS);
                pendingReversal = false;
            }
        }
        if (!contributing && lastGaitPose == null) {
            // There is no pose left to fade from, so a remembered reversal must not be spent on a later, unrelated walk-in.
            pendingReversal = false;
        }
        // Remember the last direction each axis pointed in. A neutral tick deliberately leaves it untouched, which is what
        // keeps a reversal that passes through zero recognisable when the opposite key takes over.
        if (Math.abs(grounded.forward()) > DIRECTION_EPSILON) {
            previousForward = grounded.forward();
        }
        if (Math.abs(grounded.right()) > DIRECTION_EPSILON) {
            previousRight = grounded.right();
        }
    }

    /**
     * Whether an axis of the movement reversed, which is exactly the tick a clip hand-over lands on.
     *
     * <p>This is a sign test and not a tuned threshold, and it is deliberately <em>not</em> a state comparison: the gait state
     * of a diagonal oscillates between {@code WALKING} and its dominant side every tick (measured, twenty ticks of
     * forward-left), because the dominant direction is read off the smoothed weights while they hover on the boundary. A
     * state change would therefore restart the cross-fade on every tick of every diagonal and freeze the pose instead of
     * blending it.</p>
     *
     * <p>The previous value is the last direction the axis actually pointed in, not the value of the previous tick, so a
     * direction change that passes through a neutral tick is still recognised as the reversal it is. It is the ordinary way a
     * player switches sides - the release of one key lands a tick before the other is pressed, and holding both for a tick
     * cancels to exactly zero - and skipping that tick is what used to make a fast left/right switch cut instead of
     * blend.</p>
     *
     * @param grounded the movement of this tick
     * @return whether either axis reversed on this tick
     */
    private boolean directionReversed(MovementState grounded) {
        return reversed(previousForward, grounded.forward()) || reversed(previousRight, grounded.right());
    }

    /**
     * @param previous the last direction the axis pointed in, which may be older than one tick
     * @param current  the axis of this tick
     * @return whether the axis points the other way than the last direction it pointed in
     */
    private static boolean reversed(double previous, double current) {
        return Math.abs(previous) > DIRECTION_EPSILON && Math.abs(current) > DIRECTION_EPSILON
                && Math.signum(previous) != Math.signum(current);
    }

    /**
     * @param offsetSeconds the frame's sub-tick offset in seconds
     * @return the gait's weight for this frame, interpolated across the tick so the fade is a ramp and not a staircase
     */
    private float walkWeightAt(double offsetSeconds) {
        float current = walkWeight.weight() * (float) magnitudeGain;
        float previous = previousWalkWeight * (float) previousMagnitudeGain;
        if (!(tickSeconds > 0.0) || !Double.isFinite(offsetSeconds)) {
            return current;
        }
        double fraction = Math.max(0.0, Math.min(1.0, offsetSeconds / tickSeconds));
        return (float) (previous + (current - previous) * fraction);
    }

    /**
     * @param value         the current value
     * @param target        the value to approach
     * @param deltaSeconds  the tick length
     * @param blendSeconds  the time a full change takes
     * @return the value moved towards the target, never past it
     */
    private static double approach(double value, double target, double deltaSeconds, double blendSeconds) {
        if (!(blendSeconds > 0.0) || !Double.isFinite(deltaSeconds) || deltaSeconds <= 0.0) {
            return target;
        }
        double step = Math.min(1.0, deltaSeconds / blendSeconds);
        return value + (target - value) * step;
    }

    /** @return the gait's weight for this frame, for diagnostics and tests. */
    public float walkWeight() {
        return walkWeight.weight() * (float) magnitudeGain;
    }

    /** @return whether a direction reversal is currently being cross-faded, for diagnostics and tests. */
    public boolean gaitFading() {
        return gaitFade.isActive();
    }

}
