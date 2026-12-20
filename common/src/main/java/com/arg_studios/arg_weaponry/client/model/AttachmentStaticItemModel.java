package com.arg_studios.arg_weaponry.client.model;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.attachment.client.display.AttachmentStaticContexts;
import com.arg_studios.arg_weaponry.client.display.DisplayTransform;
import com.arg_studios.arg_weaponry.client.display.DisplayTransformMatrix;
import com.arg_studios.arg_weaponry.client.display.StaticWeaponPlacement;
import com.arg_studios.arg_weaponry.client.display.WeaponDisplay;
import com.arg_studios.arg_weaponry.client.render.AttachmentStaticRenderer;
import com.arg_studios.arg_weaponry.client.render.WeaponDisplayCache;
import com.arg_studios.arg_weaponry.client.render.WeaponModelCache;
import com.arg_studios.arg_weaponry.client.render.WeaponStaticRenderer;
import com.arg_studios.arg_weaponry.client.render.WeaponTextureCache;
import com.arg_studios.arg_weaponry.item.AttachmentItem;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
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
 * The item model of an attachment: the authored slot icon in GUI, the 3D model everywhere else.
 *
 * <p>Attachment item ids come from content packs, so Minecraft bakes no {@code items/<id>.json} unless
 * {@code ContentPackClientPack} synthesises one from the display {@code slot} texture. This wrapper sits on top of that
 * icon (or the shared placeholder) and, for every non-GUI context, draws the Bedrock model named by the same display
 * file with the matching {@code display_views} transform.</p>
 */
public final class AttachmentStaticItemModel implements ItemModel {

    private static final Set<String> LOGGED = ConcurrentHashMap.newKeySet();

    private static final ItemTransform RIGHT_HAND_ITEM_TRANSFORM = centringCancellation(false);
    private static final ItemTransform LEFT_HAND_ITEM_TRANSFORM = centringCancellation(true);

    private final ItemModel fallback;

    private static ItemTransform centringCancellation(boolean leftHand) {
        Vec3 translation = StaticWeaponPlacement.centringCancellation(leftHand);
        return new ItemTransform(new Vector3f(),
                new Vector3f(translation.x(), translation.y(), translation.z()),
                new Vector3f(1.0F, 1.0F, 1.0F));
    }

    /**
     * @param fallback the flat slot icon used in GUI and on every failure path, or {@code null}
     */
    public AttachmentStaticItemModel(ItemModel fallback) {
        this.fallback = fallback;
    }

    @Override
    public void update(ItemStackRenderState output, ItemStack item, ItemModelResolver resolver,
                       ItemDisplayContext displayContext, @Nullable ClientLevel level, @Nullable ItemOwner owner,
                       int seed) {
        if (!renderStatic(output, item, displayContext) && fallback != null) {
            fallback.update(output, item, resolver, displayContext, level, owner, seed);
        }
    }

    private boolean renderStatic(ItemStackRenderState output, ItemStack item, ItemDisplayContext displayContext) {
        if (output == null || item == null || displayContext == null) {
            return false;
        }
        String contextName = displayContext.getSerializedName();
        if (!AttachmentStaticContexts.rendersStatically(contextName)) {
            return false;
        }
        if (!(item.getItem() instanceof AttachmentItem attachment)) {
            return false;
        }
        ResourceId displayId = attachment.definition().displayDocument();
        WeaponDisplay display = displayId == null ? null
                : WeaponDisplayCache.instance().get(attachment.pack(), displayId).orElse(null);
        if (display == null) {
            logOnce("fallback|" + attachment.attachmentId() + "|" + contextName,
                    "[ARG] Attachment item '{}' falls back to its icon in '{}': its display configuration could not be "
                            + "resolved", attachment.attachmentId(), contextName);
            return false;
        }
        // A display document that resolves but declares no model (or no texture) describes an attachment that is drawn
        // as its flat icon on purpose - a magazine that only swaps bones is one, since it has no geometry to mount. That
        // is its design, not a failure, so nothing is reported: the item keeps its icon and the world keeps its frame.
        if (!display.isRenderable()) {
            return false;
        }
        WeaponModel model = WeaponModelCache.instance().get(attachment.pack(), display.model());
        Identifier texture = WeaponTextureCache.instance().get(attachment.pack(), display.texture());
        if (model == null || texture == null) {
            logOnce("fallback|" + attachment.attachmentId() + "|" + contextName,
                    "[ARG] Attachment item '{}' falls back to its icon in '{}': {} could not be loaded",
                    attachment.attachmentId(), contextName, model == null ? "geometry " + display.model()
                            : "texture " + display.texture());
            return false;
        }
        DisplayTransform transform = AttachmentStaticContexts.transform(display, contextName);
        if (DisplayTransformMatrix.isCollapsed(DisplayTransformMatrix.of(transform))) {
            logOnce("hidden|" + attachment.attachmentId() + "|" + contextName,
                    "[ARG] Attachment item '{}' is hidden in '{}': its display_views scale collapses to zero",
                    attachment.attachmentId(), contextName);
            return true;
        }
        ItemStackRenderState.LayerRenderState layer = output.newLayer();
        layer.setupSpecialModel(AttachmentStaticRenderer.INSTANCE,
                new AttachmentStaticRenderer.Target(attachment, model, texture));
        layer.setItemTransform(displayContext.leftHand() ? LEFT_HAND_ITEM_TRANSFORM : RIGHT_HAND_ITEM_TRANSFORM);
        layer.setLocalTransform(StaticWeaponPlacement.localTransform(transform, displayContext.leftHand()));
        layer.setExtents(WeaponStaticRenderer.extents(model));
        logOnce("static|" + attachment.attachmentId() + "|" + contextName,
                "[ARG] Attachment item '{}' draws in '{}' from display '{}' with geometry '{}' and texture {}",
                attachment.attachmentId(), contextName, display.id(), display.model(), texture);
        return true;
    }

    private static void logOnce(String key, String message, Object... args) {
        if (LOGGED.add(key)) {
            Constants.LOG.info(message, args);
        }
    }

    /** Forgets the reported decisions, so a resource reload reports them again. */
    public static void clearLog() {
        LOGGED.clear();
    }
}
