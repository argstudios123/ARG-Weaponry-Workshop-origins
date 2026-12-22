package com.arg_studios.arg_weaponry.client.render;

import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Where the weapon model's locators are in the world <em>right now</em>: the frame the first-person pass drew the
 * weapon with, so a particle keyframe can be spawned at a locator the same way it is drawn.
 *
 * <h2>Why the renderer supplies the frame</h2>
 * <p>A locator's world position is the whole transform chain the weapon is drawn with - the model's bone animation,
 * the view placement (including the aim-down-sights blend), recoil, sway and the camera - applied to the bone's
 * animated pivot. Rebuilding that chain outside the renderer would be a second implementation of the same thing and
 * would drift from it; instead the first-person pass hands over the matrix it is about to draw with, and this class
 * only carries the result. It is the same matrix, so the particle is spawned exactly where the locator is drawn on that
 * frame, and it follows the model as it animates.</p>
 *
 * <h2>Third person</h2>
 * <p>With the camera outside the player the weapon is not drawn by the first-person pass, so the frame is supplied by
 * the client tick instead: the same model, the same current pose and the same placement, hung at the player's eye and
 * turned by the player's view. A locator therefore keeps following the animation and the aim in third person too,
 * instead of being frozen at the last first-person frame or dropping back to the player's feet.</p>
 *
 * <p>No animation name appears here: the frame carries whatever model and pose are playing.</p>
 */
public final class WeaponLocatorPositions {

    /**
     * One frame's worth of transform.
     *
     * @param model          the model that is drawn
     * @param pose           the pose it is drawn with
     * @param modelToCamera  Bedrock model space to camera space (the pose stack the renderer draws with)
     * @param cameraPosition the camera's world position, where {@code modelToCamera}'s origin sits in the world
     * @param firstPerson    whether the frame came from the first-person pass
     * @param tick           the client tick the frame was captured in
     */
    public record Frame(WeaponModel model, WeaponPose pose, Matrix4f modelToCamera, Vec3 cameraPosition,
                        boolean firstPerson, long tick) {
    }

    /**
     * A locator placed in the world.
     *
     * @param modelToWorld the full transform from the bone's own frame to world space, rotation and scale included
     * @param pivot        the bone's authored pivot, in model units
     * @param origin       the camera's world position
     */
    public record Placed(Matrix4f modelToWorld, Vec3 pivot, Vec3 origin) {

        /** @return the locator's animated position in world blocks. */
        public Vec3 position() {
            Vector3f point = modelToWorld.transformPosition(new Vector3f(pivot.x(), pivot.y(), pivot.z()));
            return new Vec3(origin.x() + point.x(), origin.y() + point.y(), origin.z() + point.z());
        }

        /**
         * Turns an offset given in blocks, measured from the locator along its own axes, into a world-space
         * displacement: the locator's animated rotation and scale apply, which is what makes a script's offset point
         * along the barrel and grow with an animated scale.
         *
         * @param x blocks along the locator's local X
         * @param y blocks along the locator's local Y
         * @param z blocks along the locator's local Z
         * @return the displacement in world blocks
         */
        public Vec3 offsetBlocks(double x, double y, double z) {
            double unitsPerBlock = ViewBoneTransform.MODEL_UNITS_PER_BLOCK / ViewBoneTransform.SCALE;
            Vector3f moved = modelToWorld.transformPosition(new Vector3f(
                    (float) (pivot.x() + x * unitsPerBlock), (float) (pivot.y() + y * unitsPerBlock),
                    (float) (pivot.z() + z * unitsPerBlock)));
            Vector3f base = modelToWorld.transformPosition(new Vector3f(pivot.x(), pivot.y(), pivot.z()));
            return new Vec3(moved.x() - base.x(), moved.y() - base.y(), moved.z() - base.z());
        }
    }

    private static volatile Frame frame;
    private static long tick;

    private WeaponLocatorPositions() {
    }

    /**
     * Records the transform the first-person pass is about to draw the weapon with.
     *
     * @param model          the model being drawn
     * @param pose           the pose being drawn
     * @param modelToCamera  Bedrock model space to camera space, i.e. the pose stack after the placement
     * @param cameraPosition the camera's world position
     */
    public static void captureFirstPerson(WeaponModel model, WeaponPose pose, Matrix4f modelToCamera,
                                          Vec3 cameraPosition) {
        if (model == null || modelToCamera == null || cameraPosition == null) {
            return;
        }
        frame = new Frame(model, pose, new Matrix4f(modelToCamera), cameraPosition, true, tick);
    }

    /**
     * Records a third-person frame - the same model and pose hung at the player's eye and turned by their view.
     *
     * <p>A first-person frame from this or the previous tick is never replaced: when the first-person pass is drawing
     * the weapon, its matrix is the one that matches what the player sees.</p>
     *
     * @param model          the model
     * @param pose           the pose currently drawn
     * @param modelToCamera  model space to camera space at the player's eye
     * @param cameraPosition the eye's world position
     */
    public static void captureAtPlayer(WeaponModel model, WeaponPose pose, Matrix4f modelToCamera,
                                       Vec3 cameraPosition) {
        if (model == null || modelToCamera == null || cameraPosition == null) {
            return;
        }
        Frame current = frame;
        if (current != null && current.firstPerson() && tick - current.tick() <= 1L) {
            return;
        }
        frame = new Frame(model, pose, new Matrix4f(modelToCamera), cameraPosition, false, tick);
    }

    /** Advances the client tick, so a stale frame can be recognised. */
    public static void advanceTick() {
        tick++;
    }

    /** Forgets the frame, e.g. when no weapon is held. */
    public static void clear() {
        frame = null;
    }

    /** @return the current frame, or {@code null} when nothing has been captured yet. */
    public static Frame frame() {
        return frame;
    }

    /**
     * Places one locator in the world.
     *
     * @param locator the locator name from a particle keyframe
     * @return the placement, or {@code null} when there is no frame or the model has no such bone
     */
    public static Placed place(String locator) {
        Frame current = frame;
        if (current == null) {
            return null;
        }
        ModelLocators.Locator resolved = ModelLocators.resolve(current.model(), current.pose(), locator);
        if (resolved == null) {
            return null;
        }
        Matrix4f modelToWorld = new Matrix4f(current.modelToCamera()).mul(resolved.frame());
        return new Placed(modelToWorld, resolved.pivot(), current.cameraPosition());
    }
}
