package com.arg_studios.arg_weaponry.attachment.client.scope;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The bounded reticle displacement of an optic that declares {@code "parallax": true}.
 *
 * <h2>What parallax means here</h2>
 * <p>In a real optic the reticle sits in front of the eye, so when the eye is not on the tube's axis the reticle appears
 * displaced against the tube: move your head right and the crosshair drifts left. This class reproduces that single,
 * bounded optical cue. It is <em>not</em> an optical simulation and it is not a second camera: it shifts the four corners
 * of the existing overlay quad inside the lens, so the quad still belongs to the optic and still inherits every transform
 * the weapon has.</p>
 *
 * <h2>The maths: the eye axis meets the lens plane</h2>
 * <p>In the first-person pass the camera is the origin looking down {@code -Z}, so the eye's line of sight is that axis.
 * The overlay bone's pose maps bone space to view space; its inverse maps the axis into bone space, where the lens plane is
 * simply {@code z = planeZ}. The crossing point of the axis and that plane is what the player is looking through, so the
 * reticle is centred on it:</p>
 * <pre>
 *   o = M^-1 * (0, 0, 0)            the eye, in bone space
 *   d = M^-1 * (0, 0, -1)           the line of sight, in bone space
 *   t = (planeZ - o.z) / d.z        distance along the line of sight to the lens plane
 *   hit = o + d * t                 where the eye axis crosses the lens
 *   offset = hit.xy - lensCentre.xy
 * </pre>
 * <p>On the optic's axis the crossing point is the lens centre and the offset is zero. As the view moves relative to the
 * optic - the weapon sways, the aim transition eases in, recoil kicks - the crossing point slides away from the centre and
 * the reticle lags the eye, which is the direction the optical effect reads as.</p>
 *
 * <h2>Bounds</h2>
 * <p>The offset is clamped to {@link #LENS_MARGIN} of the lens' own half extents <em>and</em> to
 * {@link #MAX_OFFSET_UNITS}, so a wild pose can never push the reticle out of the glass. A pose whose plane is behind the
 * camera - a world-space weapon, for instance - produces no offset at all rather than a random shift.</p>
 *
 * <p>Pure: JOML only, no allocation on the hot path, so every rule above is unit tested.</p>
 */
public final class ScopeParallax {

    /** The strength used for {@code "parallax": true}; the content schema has no strength field. */
    public static final float DEFAULT_STRENGTH = 1.0F;

    /** The largest displacement, in model units, whatever the lens size is. */
    public static final float MAX_OFFSET_UNITS = 0.6F;

    /** How much of the lens' half extent the reticle centre may travel; the rest keeps it visibly inside the glass. */
    public static final float LENS_MARGIN = 0.92F;

    /** How much of the target offset one smoothing step takes; a stable value that cannot oscillate. */
    public static final float SMOOTHING = 0.35F;

    /** Offsets below this are snapped to zero, so a settled optic stops updating its state. */
    public static final float SNAP_EPSILON = 1.0E-4F;

    /** The smallest {@code |d.z|} that still describes a lens plane the line of sight can meet. */
    private static final float MIN_RATE = 1.0E-6F;

    /** A zero displacement. Treat as read-only. */
    public static final float[] NONE = new float[] {0.0F, 0.0F};

    private ScopeParallax() {
    }

    /**
     * Computes the target displacement of one overlay and writes it into {@code out}.
     *
     * <p>No allocation: the caller owns the inverse matrix, the two scratch vectors and the output array, so a per-frame
     * call costs one matrix inversion and a handful of multiplications. Nothing is raycast into the world - the only
     * geometry involved is the lens plane the overlay already lives on.</p>
     *
     * @param viewToBone  the inverse of the overlay bone's pose (view space to bone space), may be {@code null}
     * @param eyeScratch  a caller-owned vector, used for the eye position in bone space
     * @param sightScratch a caller-owned vector, used for the line of sight in bone space
     * @param planeZ      the lens plane's {@code z} in the bone's own space
     * @param centreX     the lens centre's {@code x} in the bone's own space
     * @param centreY     the lens centre's {@code y} in the bone's own space
     * @param halfX       half the lens extent along {@code x}, in model units
     * @param halfY       half the lens extent along {@code y}, in model units
     * @param strength    the configured strength; {@code 0} or less means no parallax
     * @param aimProgress the eased aim progress; the effect fades with it so releasing the aim returns the reticle
     * @param out         receives {@code {dx, dy}}; must have at least two slots
     * @return {@code true} when a non-zero displacement was written
     */
    public static boolean offsetInto(Matrix4f viewToBone, Vector3f eyeScratch, Vector3f sightScratch,
                                     float planeZ, float centreX, float centreY, float halfX, float halfY,
                                     float strength, float aimProgress, float[] out) {
        if (out == null || out.length < 2) {
            return false;
        }
        out[0] = 0.0F;
        out[1] = 0.0F;
        if (viewToBone == null || eyeScratch == null || sightScratch == null
                || !(strength > 0.0F) || !(aimProgress > 0.0F)) {
            return false;
        }
        if (!Float.isFinite(planeZ) || !Float.isFinite(centreX) || !Float.isFinite(centreY)
                || !Float.isFinite(halfX) || !Float.isFinite(halfY) || halfX <= 0.0F || halfY <= 0.0F) {
            return false;
        }
        float aim = Math.min(1.0F, aimProgress);

        viewToBone.transformPosition(0.0F, 0.0F, 0.0F, eyeScratch);
        viewToBone.transformDirection(0.0F, 0.0F, -1.0F, sightScratch);
        if (!Float.isFinite(eyeScratch.z) || !Float.isFinite(sightScratch.z)
                || Math.abs(sightScratch.z) < MIN_RATE) {
            // The lens plane is parallel to the line of sight: there is no crossing point to speak of.
            return false;
        }
        float distance = (planeZ - eyeScratch.z) / sightScratch.z;
        if (!Float.isFinite(distance) || distance <= 0.0F) {
            // The lens is behind the eye, so the numbers have no optical meaning.
            return false;
        }
        float hitX = eyeScratch.x + sightScratch.x * distance;
        float hitY = eyeScratch.y + sightScratch.y * distance;
        if (!Float.isFinite(hitX) || !Float.isFinite(hitY)) {
            return false;
        }

        float limitX = Math.min(MAX_OFFSET_UNITS, halfX * LENS_MARGIN);
        float limitY = Math.min(MAX_OFFSET_UNITS, halfY * LENS_MARGIN);
        float dx = clamp((hitX - centreX) * strength * aim, limitX);
        float dy = clamp((hitY - centreY) * strength * aim, limitY);
        out[0] = dx;
        out[1] = dy;
        return dx != 0.0F || dy != 0.0F;
    }

    /**
     * Moves a value one step toward a target.
     *
     * @param previous the value shown last frame
     * @param target   the value this frame's maths produced
     * @param alpha    how much of the step to take, clamped into {@code [0, 1]}
     * @return the smoothed value; identical to {@code target} when either side is not finite
     */
    public static float smooth(float previous, float target, float alpha) {
        if (!Float.isFinite(previous) || !Float.isFinite(target)) {
            return 0.0F;
        }
        float step = Float.isFinite(alpha) ? Math.max(0.0F, Math.min(1.0F, alpha)) : SMOOTHING;
        return previous + (target - previous) * step;
    }

    private static float clamp(float value, float limit) {
        if (!Float.isFinite(value) || limit <= 0.0F) {
            return 0.0F;
        }
        return Math.max(-limit, Math.min(limit, value));
    }
}
