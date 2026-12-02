package com.arg_studios.arg_weaponry.client.display;

import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import org.joml.Matrix4f;

/**
 * Composes the placement a static (non-first-person) weapon render uses.
 *
 * <h2>Two halves, applied in two places</h2>
 * <p>The placement is split so that each half lives where it belongs:</p>
 * <ol>
 *   <li><strong>the per-context display transform</strong> - authored by the content pack in {@code display_views} - becomes the
 *   item render state's <em>local transform</em> ({@link DisplayTransformMatrix}). Vanilla applies it before it calls the
 *   special renderer and also applies it to the reported extents, so the model and its bounding box cannot disagree;</li>
 *   <li><strong>the model-to-item normalisation</strong> - the Bedrock model geometry is converted from 1/16-block model units to
 *   item block space, X-handedness is corrected and the model's item origin (the centre of the 16-unit block,
 *   {@code (0, 8, 0)}) is aligned onto the item origin by {@code ViewBoneTransform.staticItemPlacement()}, applied by the
 *   static renderer itself. That alignment is exactly the model-group position Blockbench's Display mode gives the model
 *   inside {@code display_base}, so a preview and the game cannot disagree about where the origin is. The first-person project
 *   scale and view anchor deliberately do not appear: a static context scales only with its authored {@code display_views}
 *   scale.</li>
 * </ol>
 *
 * <p>Both halves are unit-tested; the only thing that cannot be proven without the game running is whether a pack's authored
 * offsets place the model where its author intended, because that is an authoring choice, not a code path.</p>
 *
 * <h2>Vanilla's model centring</h2>
 * <p>There is a third, invisible term: {@code ItemTransform#apply} ends with {@code translate(-0.5, -0.5, -0.5)} on
 * <em>both</em> of its branches (bytecode-verified for 26.3), not only on the {@code NO_TRANSFORM} one. A weapon layer therefore
 * has to neutralise it with the inverse translation, or every context would sit half a block low in all three axes. That is the
 * one job of {@link #centringCancellation(boolean)}, whose X sign accounts for vanilla negating a left-hand item transform's
 * X translation. Everything the player is meant to see - the authored transform and the model origin - is applied exactly once,
 * by the two halves above.</p>
 */
public final class StaticWeaponPlacement {

    /**
     * The model-cube centring vanilla applies to every item layer, in blocks.
     *
     * <p>{@code ItemTransform#apply} translates by {@code (-0.5, -0.5, -0.5)} in both of its branches, so it is not possible to
     * opt out by supplying a different transform. A Bedrock weapon is not a vanilla {@code [0, 1]} cube - its X and Z are already
     * centred and its own origin alignment is applied by the static renderer - so this term has to be cancelled explicitly.</p>
     */
    public static final float VANILLA_CENTRING = 0.5F;

    private StaticWeaponPlacement() {
    }

    /**
     * The local transform a static weapon layer carries for one display context.
     *
     * <p>This is the <em>only</em> per-context placement between vanilla's item transform and the model
     * normalisation: the authored {@code display_views} numbers, composed as
     * {@code T(translation / 16) * Rz * Ry * Rx * S}. No context receives an extra frame rotation.
     * That matters because Blockbench's Display editor applies exactly this transform to
     * {@code display_base} and nothing else, so any hidden per-context rotation here would rotate the
     * authored translation into a frame the author cannot see. The third-person hand frame is
     * vanilla's own ({@code ItemInHandLayer}); a Bedrock weapon that needs to be pitched in the hand
     * authors that pitch in its display rotation, exactly like a vanilla {@code item/handheld} model.</p>
     *
     * @param transform the authored transform of the context, may be {@code null}
     * @param leftHand  whether vanilla treats the context as left-handed (it negates translation X and rotation Y/Z)
     * @return the layer's local transform
     */
    public static Matrix4f localTransform(DisplayTransform transform, boolean leftHand) {
        return DisplayTransformMatrix.of(transform, leftHand);
    }

    /**
     * @param display     the parsed display configuration
     * @param contextName the serialized display-context name, may be {@code null}
     * @return {@code true} when that context resolves to a transform that would draw nothing
     */
    public static boolean isHidden(WeaponDisplay display, String contextName) {
        if (display == null) {
            return true;
        }
        return DisplayTransformMatrix.isCollapsed(DisplayTransformMatrix.of(display.transform(contextName)));
    }

    /**
     * The item-transform translation that cancels {@link #VANILLA_CENTRING}, in blocks.
     *
     * <p>Vanilla negates an item transform's translation X, rotation Y and rotation Z when the context is left-handed
     * ({@code ItemDisplayContext#leftHand()}), so the X sign is pre-inverted for that hand. The resulting transform has no
     * rotation and unit scale, so its composed effect is exactly {@code T(+0.5, +0.5, +0.5) * T(-0.5, -0.5, -0.5)} - the
     * identity.</p>
     *
     * @param leftHand whether the display context is a left-hand context
     * @return the translation to put on the layer's item transform
     */
    public static Vec3 centringCancellation(boolean leftHand) {
        return new Vec3(leftHand ? -VANILLA_CENTRING : VANILLA_CENTRING, VANILLA_CENTRING, VANILLA_CENTRING);
    }
}
