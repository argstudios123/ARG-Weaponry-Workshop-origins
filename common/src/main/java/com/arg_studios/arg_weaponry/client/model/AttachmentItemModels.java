package com.arg_studios.arg_weaponry.client.model;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.item.AttachmentItemRegistration;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.resources.Identifier;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Chooses the inventory icon of a dynamically registered attachment item.
 *
 * <p>Attachment ids come from content packs ({@code arg_pack:dmr_scope}), and content packs are deliberately not mounted as
 * vanilla resource packs, so Minecraft bakes no {@code items/skeleton_grip.json} for them and would fall back to the
 * missing-model placeholder. The selector therefore points every attachment item at one model shipped in this mod's own
 * namespace - {@link #ITEM_MODEL}, whose texture is {@code textures/item/attachment.png} - exactly the way
 * {@code AmmunitionItemModels} points ammunition at a declared or fallback model.</p>
 *
 * <p>An id that a real resource pack does provide keeps its own model: the check runs only when nothing was baked for the
 * item id, so a pack that ships icons later wins without any change here.</p>
 */
public final class AttachmentItemModels {

    /** The shared item model every attachment item uses, from {@code assets/arg_weaponry/items/attachment.json}. */
    public static final Identifier ITEM_MODEL =
            Identifier.fromNamespaceAndPath(Constants.MOD_ID, "attachment");

    private static final Set<String> LOGGED = ConcurrentHashMap.newKeySet();

    private AttachmentItemModels() {
    }

    /**
     * @param models the baked item models, keyed by item id
     * @param id     the item id being resolved
     * @return the model to use, or {@code null} when this id is not an attachment or already has its own model
     */
    public static ItemModel modelFor(Map<Identifier, ItemModel> models, Identifier id) {
        if (models == null || id == null || models.containsKey(id)) {
            return null;
        }
        if (AttachmentItemRegistration.byItemId(id) == null) {
            return null;
        }
        ItemModel model = models.get(ITEM_MODEL);
        if (model == null) {
            logOnce("missing:" + id, "The shared attachment item model '" + ITEM_MODEL + "' was not baked; attachment"
                    + " item '" + id + "' will render as the missing-model placeholder");
            return null;
        }
        logOnce("icon:" + id, "Attachment item '" + id + "' uses the shared item model '" + ITEM_MODEL + "'");
        return model;
    }

    /** Forgets the logged ids; called on a resource reload. */
    public static void invalidate() {
        LOGGED.clear();
    }

    private static void logOnce(String key, String message) {
        if (LOGGED.add(key)) {
            Constants.LOG.info("[ARG] {}", message);
        }
    }
}
