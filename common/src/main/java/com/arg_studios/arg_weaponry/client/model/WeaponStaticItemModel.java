package com.arg_studios.arg_weaponry.client.model;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.client.display.StaticWeaponContexts;
import com.arg_studios.arg_weaponry.client.display.StaticWeaponPlacement;
import com.arg_studios.arg_weaponry.client.display.WeaponDisplay;
import com.arg_studios.arg_weaponry.client.render.WeaponDisplayCache;
import com.arg_studios.arg_weaponry.client.render.WeaponModelCache;
import com.arg_studios.arg_weaponry.client.render.WeaponStaticRenderer;
import com.arg_studios.arg_weaponry.client.render.WeaponTextureCache;
import com.arg_studios.arg_weaponry.features.model_part_visibility.GunLiveState;
import com.arg_studios.arg_weaponry.item.WeaponItem;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import com.arg_studios.arg_weaponry.weapon.state.WeaponState;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.joml.Vector3f;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The item model of a weapon: a static 3D model in every context that is not first person.
 *
 * <h2>Why an item model at all</h2>
 * <p>Weapon ids come from content packs, so Minecraft finds no item-model definition for them and would draw the missing-model
 * placeholder. {@code ModelManagerMixin} already routes those ids here; this class decides what the route produces.</p>
 *
 * <h2>Why this is the right seam for the third-person model</h2>
 * <p>{@link ItemModel#update} is the only place that receives all three things a world-space weapon needs: the
 * {@link ItemStack}, the {@link ItemDisplayContext} and the render state to fill. Every static context - another player's hand,
 * the GUI, the ground, a worn head slot, an item frame, a shelf, a container - obtains its item render state from this method,
 * so one implementation covers them all without patching any entity renderer, and the animated first-person pass stays completely
 * separate: it never asks the item-model system for anything.</p>
 *
 * <h2>What it fills in</h2>
 * <ul>
 *   <li>one layer whose geometry is drawn by {@link WeaponStaticRenderer} (the weapon's own Bedrock model and texture);</li>
 *   <li>an item transform that cancels vanilla's centring of the {@code [0, 1]} model cube, because the model's item origin is
 *   already aligned by {@link com.arg_studios.arg_weaponry.client.render.ViewBoneTransform#staticItemPlacement()}
 *   (see {@link #RIGHT_HAND_ITEM_TRANSFORM});</li>
 *   <li>the display transform authored for that context in {@code display_views}, as the layer's local transform, so vanilla
 *   applies it to the model <em>and</em> to the reported extents;</li>
 *   <li>the model's real extents, so a dropped gun sits on the ground and a shelved gun rests on the shelf.</li>
 * </ul>
 * <p>The GUI and the hotbar are deliberately <em>not</em> drawn here: {@code StaticWeaponContexts} routes them to the flat
 * {@code slot} icon, so the inventory keeps its 2D texture and {@code display_views.gui} has no runtime effect.</p>
 * <p>Every failure path falls back to the model this instance was created with - the item model Minecraft baked for the
 * weapon's id (a pack's own {@code items/<id>.json}, or the slot icon this mod synthesises for the GUI), or the built-in
 * placeholder when nothing was baked - which is exactly what the weapon rendered as before: a missing display document, a
 * missing geometry, a missing texture, a context whose scale is zero (a pack hiding the weapon in that context) and the
 * first-person contexts themselves.</p>
 *
 * <h2>Runtime evidence</h2>
 * <p>Which of those two happened is reported once per weapon and display context, as {@code [ARG] Static weapon model: ...}
 * lines naming the display, geometry and texture that were resolved - or the reason the static model could not draw. A weapon
 * that never appears in the world can therefore be diagnosed from the log instead of from the screen.</p>
 */
public final class WeaponStaticItemModel implements ItemModel {

    /** Decisions already reported, keyed by weapon, context and outcome, so a per-frame call cannot flood the log. */
    private static final Set<String> LOGGED = ConcurrentHashMap.newKeySet();

    /**
     * The item transform that cancels vanilla's model-cube centring, one per hand.
     *
     * <p>Vanilla's {@code ItemTransform#apply} ends with {@code translate(-0.5, -0.5, -0.5)} on both of its branches, so every
     * layer - including one drawn by a special model renderer - is shifted half a block in all three axes. A Bedrock weapon is
     * not a vanilla {@code [0, 1]} cube: its X and Z are already centred on zero and {@code ViewBoneTransform} aligns its own
     * origin, so that term has to be cancelled instead of used. The inverse translation is {@code +0.5} on every axis; the
     * left-hand transform stores a pre-negated X because vanilla negates a left-hand item transform's X translation before
     * applying it. Both hands therefore compose to exactly the identity, which is verified by
     * {@code M100DmrDisplayCompatibilityTest}.</p>
     *
     * <p>These are deliberately two real transformer instances rather than {@code ItemTransform.NO_TRANSFORM}: the singleton is
     * special-cased, and none of its values can be expressed through it.</p>
     */
    private static final ItemTransform RIGHT_HAND_ITEM_TRANSFORM = centringCancellation(false);
    private static final ItemTransform LEFT_HAND_ITEM_TRANSFORM = centringCancellation(true);

    private final ItemModel fallback;

    /**
     * @param leftHand whether the display context is left-handed
     * @return the item transform that cancels vanilla's centring for that hand
     */
    private static ItemTransform centringCancellation(boolean leftHand) {
        Vec3 translation = StaticWeaponPlacement.centringCancellation(leftHand);
        return new ItemTransform(new Vector3f(),
                new Vector3f(translation.x(), translation.y(), translation.z()),
                new Vector3f(1.0F, 1.0F, 1.0F));
    }

    /**
     * @param fallback the flat icon model to use where the static path does not draw - the first-person contexts and every
     *                 failure path - or {@code null} when no icon is available at all
     */
    public WeaponStaticItemModel(ItemModel fallback) {
        this.fallback = fallback;
    }

    @Override
    public void update(ItemStackRenderState output, ItemStack item, ItemModelResolver resolver,
                       ItemDisplayContext displayContext, @Nullable ClientLevel level, @Nullable ItemOwner owner, int seed) {
        if (!renderStatic(output, item, displayContext)) {
            if (fallback != null) {
                fallback.update(output, item, resolver, displayContext, level, owner, seed);
            }
        }
    }

    /**
     * Fills the render state with the static weapon layer.
     *
     * @param output         the render state to fill
     * @param item           the stack being drawn
     * @param displayContext the context it is drawn in
     * @return {@code false} when this context or this weapon cannot be drawn statically, so the caller must fall back
     */
    private boolean renderStatic(ItemStackRenderState output, ItemStack item, ItemDisplayContext displayContext) {
        if (output == null || item == null || displayContext == null) {
            return false;
        }
        String contextName = displayContext.getSerializedName();
        if (!StaticWeaponContexts.rendersStatically(contextName)
                || StaticWeaponContexts.ignoresAuthoredTransform(contextName)) {
            // The GUI is the icon context: its authored transform is stored but never applied to the 3D model.
            return false;
        }
        if (!(item.getItem() instanceof WeaponItem weapon)) {
            return false;
        }
        WeaponDisplay display = WeaponDisplayCache.instance().get(weapon.pack(), weapon.definition()).orElse(null);
        if (display == null || !display.isRenderable()) {
            logFallback(weapon, contextName, "its display configuration could not be resolved");
            return false;
        }
        WeaponModel model = WeaponModelCache.instance().get(weapon.pack(), display.model());
        Identifier texture = WeaponTextureCache.instance().get(weapon.pack(), display.texture());
        if (model == null || texture == null) {
            logFallback(weapon, contextName, model == null
                    ? "the geometry '" + display.model() + "' could not be parsed"
                    : "the texture '" + display.texture() + "' could not be uploaded");
            return false;
        }
        // A context the pack collapses to zero scale ("head": scale 0) means "do not show the weapon here". Falling back would
        // draw the placeholder instead, so this returns true with an empty layer: nothing is drawn at all.
        if (StaticWeaponPlacement.isHidden(display, contextName)) {
            logOnce("hidden|" + identity(weapon, contextName),
                    "[ARG] Static weapon model: weapon '{}' of pack '{}' is hidden in '{}'; its display_views transform for that "
                            + "context collapses to zero scale, so no layer is created and the icon is not drawn either",
                    nameOf(weapon), weapon.packId(), contextName);
            return true;
        }

        ItemStackRenderState.LayerRenderState layer = output.newLayer();
        // The stack is right here, so its own attachment state travels with the layer: no global lookup, no leakage
        // between two stacks of the same weapon.
        // The live gun state a visibility condition can read is resolved here too: the fire mode is this stack's own,
        // and 'isGunInHands' is known from the display context (third-person hand contexts are held; ground, head,
        // item frame and shelf are not). Reload and aiming are per-player runtime state this static draw does not own,
        // so they stay unknown and any rule asking about them is skipped instead of guessed.
        WeaponState state = weapon.state(item);
        String fireMode = state == null ? null : state.fireMode().serializedName();
        Boolean inHands = "thirdperson_righthand".equals(contextName) || "thirdperson_lefthand".equals(contextName)
                ? Boolean.TRUE : Boolean.FALSE;
        GunLiveState liveState = new GunLiveState(fireMode, inHands, null, null, null);
        layer.setupSpecialModel(WeaponStaticRenderer.INSTANCE, new WeaponStaticRenderer.Target(weapon, model, texture,
                com.arg_studios.arg_weaponry.attachment.persistence.AttachmentStorage.tree(item),
                // The stack is right here, so its ammunition count travels with the layer too: a rule conditioned on
                // 'ammoCount' sees this stack's magazine, never the local player's.
                weapon.animationAmmoCount(item), liveState));
        // Cancel vanilla's model-cube centring, then apply the authored per-context transform about the item origin. This is
        // the only per-context transform: Blockbench applies exactly the same numbers to display_base, so no hand frame
        // correction may be added here. See RIGHT_HAND_ITEM_TRANSFORM / StaticWeaponPlacement#localTransform.
        layer.setItemTransform(displayContext.leftHand() ? LEFT_HAND_ITEM_TRANSFORM : RIGHT_HAND_ITEM_TRANSFORM);
        layer.setLocalTransform(StaticWeaponPlacement.localTransform(display.transform(contextName),
                displayContext.leftHand()));
        layer.setExtents(WeaponStaticRenderer.extents(model));
        logOnce("static|" + identity(weapon, contextName),
                "[ARG] Static weapon model: weapon '{}' of pack '{}' draws in '{}' from display '{}' with geometry '{}' and "
                        + "texture {}", nameOf(weapon), weapon.packId(), contextName, display.id(), display.model(), texture);
        return true;
    }

    /**
     * Reports once per weapon and context that the flat icon model is used instead of the 3D model, and why.
     *
     * <p>This is the diagnostic that makes a silent fallback visible: a weapon that never reaches the world is otherwise
     * indistinguishable from one that is drawn somewhere the player is not looking.</p>
     */
    private static void logFallback(WeaponItem weapon, String contextName, String reason) {
        logOnce("fallback|" + identity(weapon, contextName),
                "[ARG] Static weapon model: weapon '{}' of pack '{}' cannot draw in '{}' because {}; the flat icon model is used "
                        + "instead", nameOf(weapon), weapon.packId(), contextName, reason);
    }

    /** @return a stable key for the one-shot diagnostics. */
    private static String identity(WeaponItem weapon, String contextName) {
        return weapon.packId() + "|" + nameOf(weapon) + "|" + contextName;
    }

    /** @return the declared weapon name, or a placeholder when the definition carries none. */
    private static String nameOf(WeaponItem weapon) {
        return weapon.definition() == null || weapon.definition().name() == null ? "?" : weapon.definition().name();
    }

    /** Logs a message once per key, so a per-frame call cannot flood the log. */
    private static void logOnce(String key, String message, Object... arguments) {
        if (LOGGED.add(key)) {
            Constants.LOG.info(message, arguments);
        }
    }

    /** Forgets the reported decisions, so a resource reload reports them again. */
    public static void clearLog() {
        LOGGED.clear();
    }

    /** @return the model used when the static path cannot draw. */
    public ItemModel fallback() {
        return fallback;
    }
}
