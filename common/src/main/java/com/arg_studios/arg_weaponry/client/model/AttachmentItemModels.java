package com.arg_studios.arg_weaponry.client.model;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.item.AttachmentItemRegistration;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.resources.Identifier;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Supplies the item model of every dynamically registered attachment.
 *
 * <p>GUI and hotbar keep the baked slot icon {@code ContentPackClientPack} synthesises from the display {@code slot}
 * texture, or the shared placeholder in this mod's namespace when no slot PNG exists. Every other context is wrapped in
 * {@link AttachmentStaticItemModel}, which draws the attachment's own Bedrock model from the same display file.</p>
 */
public final class AttachmentItemModels {

    /** The shared item model used when an attachment has no slot texture, from {@code assets/arg_weaponry/items/attachment.json}. */
    public static final Identifier ITEM_MODEL =
            Identifier.fromNamespaceAndPath(Constants.MOD_ID, "attachment");

    private static final Set<String> LOGGED = ConcurrentHashMap.newKeySet();

    private static final Map<ItemModel, ItemModel> WRAPPERS =
            Collections.synchronizedMap(new WeakHashMap<>());

    private static final ItemModel NO_ICON_WRAPPER = new AttachmentStaticItemModel(null);

    private AttachmentItemModels() {
    }

    /**
     * @param models the baked item models, keyed by item id
     * @param id     the item id being resolved
     * @return the model to use, or {@code null} when this id is not an attachment
     */
    public static ItemModel modelFor(Map<Identifier, ItemModel> models, Identifier id) {
        if (models == null || id == null) {
            return null;
        }
        if (AttachmentItemRegistration.byItemId(id) == null) {
            return null;
        }
        ItemModel own = models.get(id);
        ItemModel placeholder = models.get(ITEM_MODEL);
        ItemModel icon = own != null ? own : placeholder;
        if (own != null) {
            logOnce("slot:" + id, "Attachment item '" + id + "' uses its authored slot icon in GUI contexts");
        } else if (placeholder != null) {
            logOnce("placeholder:" + id, "Attachment item '" + id + "' uses the shared placeholder icon '"
                    + ITEM_MODEL + "' in GUI contexts (no slot texture was baked)");
        } else {
            logOnce("none:" + id, "Attachment item '" + id + "' has no GUI icon model; world contexts still draw its 3D model");
        }
        return wrapperFor(icon);
    }

    private static ItemModel wrapperFor(ItemModel icon) {
        if (icon == null) {
            return NO_ICON_WRAPPER;
        }
        return WRAPPERS.computeIfAbsent(icon, AttachmentStaticItemModel::new);
    }

    /** Forgets the logged ids and wrappers; called on a resource reload. */
    public static void invalidate() {
        LOGGED.clear();
        WRAPPERS.clear();
        AttachmentStaticItemModel.clearLog();
    }

    private static void logOnce(String key, String message) {
        if (LOGGED.add(key)) {
            Constants.LOG.info("[ARG] {}", message);
        }
    }
}
