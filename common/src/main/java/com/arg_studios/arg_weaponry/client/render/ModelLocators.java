package com.arg_studios.arg_weaponry.client.render;

import com.arg_studios.arg_weaponry.weapon.animation.SampledBone;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import com.arg_studios.arg_weaponry.weapon.model.BoneTransformPolicy;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.ModelBoneNames;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.List;

/**
 * Resolves a locator name to the place that bone currently occupies on the weapon model, using that bone's
 * <em>animated</em> transform.
 *
 * <h2>What a locator is here</h2>
 * <p>A particle keyframe's {@code locator} names a place on the model. This engine knows the model's bones, so the
 * locator is resolved against them by name: the locator is the bone of that name. Its place is the bone's pivot moved
 * by every transform the current pose applies - its ancestors' and its own - which is exactly the chain
 * {@link AnimatedBoneTransform} builds for the renderer, so the locator sits where the bone is drawn on this very frame
 * and follows the animation as it plays.</p>
 *
 * <h2>Rotation and scale travel with it</h2>
 * <p>Bones rotate and scale as well as move, and a particle emitter hangs off the frame of the place it names, not only
 * its point. {@link Locator#offset(Vec3)} therefore passes a local offset through the bone's animated rotation and
 * scale (its animated <em>frame</em>), which is how a script's offset and velocity can point along the barrel and grow
 * with an animated scale.</p>
 *
 * <p>Nothing here is specific to an animation: the pose is whatever the controller currently draws, so the same
 * resolution works for every clip of every weapon, in any animation added later.</p>
 */
public final class ModelLocators {

    private ModelLocators() {
    }

    /**
     * One resolved locator: the bone's animated frame in model space.
     *
     * @param position   the bone's animated pivot, in Bedrock model units, in model space
     * @param frame      the bone chain's transform in model space: rotation, scale and the pivot sandwich of every
     *                   bone from the root down to this one
     * @param pivot      the bone's authored pivot, the point {@code frame} keeps fixed under the bone's own rotation
     *                   and scale
     */
    public record Locator(Vec3 position, Matrix4f frame, Vec3 pivot) {

        /**
         * Passes a point given in the bone's own frame - measured from its pivot, in model units - through the bone's
         * animated rotation and scale, and returns where it ends up in model space.
         *
         * @param localX the offset along the bone's local X, in model units
         * @param localY the offset along the bone's local Y, in model units
         * @param localZ the offset along the bone's local Z, in model units
         * @return the point in model space, rotation and scale applied
         */
        public Vec3 offset(double localX, double localY, double localZ) {
            Vector3f moved = frame.transformPosition(new Vector3f((float) (pivot.x() + localX),
                    (float) (pivot.y() + localY), (float) (pivot.z() + localZ)));
            return new Vec3(moved.x() - position.x(), moved.y() - position.y(), moved.z() - position.z());
        }
    }

    /**
     * Resolves a locator against the model's bones.
     *
     * @param model   the weapon model, may be {@code null}
     * @param pose    the pose currently drawn, may be {@code null} for the rest pose
     * @param locator the locator name from the keyframe, may be {@code null} or blank - an attachment prefix
     *                ({@code attachment:bone}) is not interpreted, only the name as written is looked up
     * @return the resolved locator, or {@code null} when the model has no bone with that name
     */
    public static Locator resolve(WeaponModel model, WeaponPose pose, String locator) {
        if (model == null || locator == null || locator.isBlank()) {
            return null;
        }
        String name = locator.trim();
        List<ModelBone> chain = ViewBoneTransform.anchorChain(model, name);
        if (chain.isEmpty()) {
            return null;
        }
        // The same composition the renderer applies: the pure policy decides the steps, and they are executed here on a
        // plain matrix (no render state), which keeps the resolution usable outside the draw and in a test.
        Matrix4f frame = new Matrix4f();
        for (ModelBone bone : chain) {
            SampledBone animated = pose == null || pose.isEmpty()
                    || ModelBoneNames.CAMERA.equals(bone.name()) ? null : pose.bone(bone.name());
            for (BoneTransformPolicy.Step step : BoneTransformPolicy.steps(bone,
                    animated == null ? null : animated.position(), animated == null ? null : animated.rotation(),
                    animated == null ? null : animated.scale())) {
                Vec3 value = step.value();
                switch (step.kind()) {
                    case TRANSLATE -> frame.translate(value.x(), value.y(), value.z());
                    case ROTATE_Z -> frame.rotateZ((float) Math.toRadians(value.z()));
                    case ROTATE_Y -> frame.rotateY((float) Math.toRadians(value.y()));
                    case ROTATE_X -> frame.rotateX((float) Math.toRadians(value.x()));
                    case SCALE -> frame.scale(value.x(), value.y(), value.z());
                }
            }
        }
        ModelBone target = chain.get(chain.size() - 1);
        Vec3 pivot = target.pivot();
        Vector3f resolved = frame.transformPosition(new Vector3f(pivot.x(), pivot.y(), pivot.z()));
        return new Locator(new Vec3(resolved.x(), resolved.y(), resolved.z()), frame, pivot);
    }
}
