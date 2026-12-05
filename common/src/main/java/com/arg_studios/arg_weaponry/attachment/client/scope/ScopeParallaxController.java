package com.arg_studios.arg_weaponry.attachment.client.scope;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The per-overlay state of the optical parallax, and the only place it is smoothed.
 *
 * <h2>What it does</h2>
 * <p>Once per frame, for each parallax-enabled overlay, the controller turns the overlay bone's pose into a bounded
 * displacement of the reticle (see {@link ScopeParallax}) and eases the shown value toward it. The pose already contains
 * everything the effect needs - the weapon sway, the aim transition, recoil, the optic's own offset from the eye - so no
 * camera is sampled and no world raycast happens; the only state is the previous displacement per overlay.</p>
 *
 * <h2>Lifecycle</h2>
 * <ul>
 *   <li>a feature without parallax clears its state and reports no offset, so the reticle is pinned to its bone;</li>
 *   <li>releasing the aim scales the target to zero, so the reticle eases back to the centre instead of snapping;</li>
 *   <li>{@link #reset()} drops every state - called on a resource reload and when the world unloads, so nothing from one
 *   world or one optic survives into the next.</li>
 * </ul>
 *
 * <h2>Allocation</h2>
 * <p>Every scratch object a frame needs - the inverse matrix, the two vectors and the two float pairs - is owned by the
 * per-overlay state and allocated once. A steady-state frame performs no allocation here.</p>
 *
 * <p>Pure apart from JOML: no Minecraft type, so the smoothing, the gating and the isolation between overlays are unit
 * tested headlessly.</p>
 */
public final class ScopeParallaxController {

    private static final ScopeParallaxController INSTANCE = new ScopeParallaxController();

    /** One entry per parallax-enabled overlay key. */
    private final Map<String, State> states = new ConcurrentHashMap<>();

    private ScopeParallaxController() {
    }

    /** @return the shared controller the overlay renderer uses. */
    public static ScopeParallaxController instance() {
        return INSTANCE;
    }

    /**
     * The displacement one overlay is drawn with this frame.
     *
     * @param key         a stable key for that overlay, for example {@code arg_pack:dmr_scope@scope#scope_overlay}
     * @param boneToView  the overlay bone's pose (bone space to view space), may be {@code null}
     * @param planeZ      the lens plane's {@code z} in the bone's own space
     * @param centreX     the lens centre's {@code x} in the bone's own space
     * @param centreY     the lens centre's {@code y} in the bone's own space
     * @param halfX       half the lens extent along {@code x}, in model units
     * @param halfY       half the lens extent along {@code y}, in model units
     * @param parallax    whether the feature asked for parallax
     * @param aimProgress the eased aim progress, {@code 0} at hip fire and {@code 1} at full aim
     * @return {@code {dx, dy}} in model units; the array belongs to the controller and must be read immediately
     */
    public float[] offsetFor(String key, Matrix4f boneToView, float planeZ, float centreX, float centreY, float halfX,
                             float halfY, boolean parallax, float aimProgress) {
        if (key == null || boneToView == null || !parallax) {
            if (key != null) {
                states.remove(key);
            }
            return ScopeParallax.NONE;
        }
        State state = states.computeIfAbsent(key, ignored -> new State());
        boneToView.invert(state.inverse);
        if (!Float.isFinite(state.inverse.m00())) {
            // A singular pose cannot be inverted; leaving the previous value would be worse than no effect.
            state.smoothed[0] = 0.0F;
            state.smoothed[1] = 0.0F;
            return state.smoothed;
        }
        ScopeParallax.offsetInto(state.inverse, state.eye, state.sight, planeZ, centreX, centreY, halfX, halfY,
                ScopeParallax.DEFAULT_STRENGTH, aimProgress, state.target);
        state.smoothed[0] = ScopeParallax.smooth(state.smoothed[0], state.target[0], ScopeParallax.SMOOTHING);
        state.smoothed[1] = ScopeParallax.smooth(state.smoothed[1], state.target[1], ScopeParallax.SMOOTHING);
        if (Math.abs(state.smoothed[0]) < ScopeParallax.SNAP_EPSILON
                && Math.abs(state.smoothed[1]) < ScopeParallax.SNAP_EPSILON) {
            state.smoothed[0] = 0.0F;
            state.smoothed[1] = 0.0F;
        }
        return state.smoothed;
    }

    /**
     * @param key an overlay key
     */
    public void forget(String key) {
        if (key != null) {
            states.remove(key);
        }
    }

    /** Forgets every displacement; called on a resource reload and when the world unloads. */
    public void reset() {
        states.clear();
    }

    /** @return how many overlays currently hold parallax state, for diagnostics and tests. */
    public int trackedOverlays() {
        return states.size();
    }

    /** Everything one overlay needs, allocated once. */
    private static final class State {

        private final Matrix4f inverse = new Matrix4f();
        private final Vector3f eye = new Vector3f();
        private final Vector3f sight = new Vector3f();
        private final float[] target = new float[2];
        private final float[] smoothed = new float[2];
    }
}
