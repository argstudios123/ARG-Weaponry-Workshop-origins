package com.arg_studios.arg_weaponry.attachment.client.render;

import com.arg_studios.arg_weaponry.attachment.connector.ConnectorCatalog;
import com.arg_studios.arg_weaponry.attachment.connector.ConnectorResolver;
import com.arg_studios.arg_weaponry.attachment.connector.ConnectorTransform;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRepository;
import com.arg_studios.arg_weaponry.client.render.ViewBoneTransform;
import com.arg_studios.arg_weaponry.item.WeaponItem;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.ModelBoneNames;
import com.arg_studios.arg_weaponry.weapon.model.RotationConvention;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import org.joml.Matrix4f;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Resolves the aiming placement an installed attachment supplies through its {@code scope_view} bone.
 *
 * <h2>Why an attachment anchor instead of the weapon's own</h2>
 * <p>The weapon's {@code aiming_view} is its iron-sight alignment. An optic that sits higher, further forward or at an
 * angle needs a different camera position, and the creator already authored it: the optic's model carries a
 * {@code scope_view} bone where the eye should be. This class turns that bone - through the connector mount, the
 * attachment's inverse connector frame and the attachment's own ancestors - into the same kind of placement
 * {@link ViewBoneTransform#placement(WeaponModel, String)} produces for a weapon anchor, so the two can be blended and
 * applied interchangeably.</p>
 *
 * <h2>Selection is dynamic and attachment-agnostic</h2>
 * <p>Every installed attachment is considered in tree order (weapon-level first, then nested) and the first one whose
 * model actually declares {@code scope_view} wins. Nothing here knows an attachment's category, id or feature list, so a
 * new optic works by modelling the bone, and removing or replacing the optic changes the anchor on the very next frame.
 * An attachment without the bone is skipped, which is the documented fallback to the weapon's {@code aiming_view}.</p>
 *
 * <h2>What it composes</h2>
 * <p>For a nested installation the chain is walked level by level: host connector chain, mount pivot, the attachment's
 * inverse connector frame - exactly the matrices {@link AttachmentRenderer} applies while drawing - and finally the
 * attachment's own ancestor chain down to {@code scope_view}. The bone's pivot and linear part of the resulting matrix
 * are then turned into {@code S * mirror * R^-1 * T(-q)}, the same formula (and the same constants) as the weapon
 * anchors. Only authored geometry is used: no animation, no recoil and no sway is part of an anchor - those are applied
 * on top by the first-person pass.</p>
 *
 * <p>The result is cached per weapon and installed tree, because resolving an attachment model checks the file on disk
 * and the aim path runs every frame. {@link #invalidate()} is called by a content reload and by an accepted
 * install/removal.</p>
 */
public final class AttachmentViewAnchors {

    /** Upper bound on remembered trees; the cache is a session convenience, not a data structure. */
    private static final int MAX_ENTRIES = 256;

    /**
     * Resolved placements, keyed by weapon identity and installed tree.
     *
     * <p>{@link Optional}-like semantics without importing {@code Optional} per frame: a value is a non-null matrix, an
     * absence is {@link #NONE}. Both are cached, so a weapon with no optic does not re-resolve every frame.</p>
     */
    private static final Map<String, Matrix4f> CACHE = new ConcurrentHashMap<>();

    /** Marks a cached "this weapon has no scope view" answer. Distinguished from a real placement by identity. */
    private static final Matrix4f NONE = new Matrix4f();

    private AttachmentViewAnchors() {
    }

    /**
     * The aiming placement of the first installed attachment that declares a {@code scope_view} bone.
     *
     * @param item        the weapon item, may be {@code null}
     * @param weaponModel the weapon's model, may be {@code null}
     * @param tree        the weapon's installed attachments, may be {@code null}
     * @return the placement, or {@code null} when no installed attachment supplies one
     */
    public static Matrix4f scopeViewPlacement(WeaponItem item, WeaponModel weaponModel, AttachmentTree tree) {
        if (item == null || weaponModel == null) {
            return null;
        }
        String key = keyOf(item, tree);
        Matrix4f cached = CACHE.get(key);
        if (cached == null) {
            Matrix4f resolved = resolve(weaponModel, tree, AttachmentRepository.registry());
            cached = resolved == null ? NONE : resolved;
            if (CACHE.size() >= MAX_ENTRIES) {
                CACHE.clear();
            }
            CACHE.put(key, cached);
        }
        return cached == NONE ? null : new Matrix4f(cached);
    }

    /**
     * @param item        the weapon item
     * @param weaponModel the weapon's model
     * @param tree        the weapon's installed attachments
     * @return whether an installed attachment supplies a {@code scope_view} aiming anchor
     */
    public static boolean hasScopeView(WeaponItem item, WeaponModel weaponModel, AttachmentTree tree) {
        return scopeViewPlacement(item, weaponModel, tree) != null;
    }

    /** Forgets every resolved placement; called on a content reload and on an accepted install or removal. */
    public static void invalidate() {
        CACHE.clear();
    }

    /**
     * Walks the installed tree and returns the first placement a {@code scope_view} bone produces.
     *
     * <p>This is the cache-free form, taking the registry explicitly, so the rule can be exercised against a fixture
     * registry without touching the running one. The game calls {@link #scopeViewPlacement(WeaponItem, WeaponModel,
     * AttachmentTree)}, which adds the per-tree cache.</p>
     *
     * @param weaponModel the weapon's model
     * @param tree        the installed tree
     * @param registry    the attachment registry to resolve installed ids against
     * @return the placement, or {@code null} when no installed attachment declares {@code scope_view}
     */
    public static Matrix4f resolve(WeaponModel weaponModel, AttachmentTree tree, AttachmentRegistry registry) {
        Anchor anchor = scopeViewAnchor(weaponModel, tree, registry);
        return anchor == null ? null : placementOf(anchor);
    }

    /**
     * The point, in the weapon's own (Bedrock) model space, that a {@code scope_view} bone puts the eye at.
     *
     * <p>Exposed next to {@link #resolve} for diagnostics and for asserting the placement headlessly: a placement is
     * correct exactly when it maps this point to the camera origin. It is the same walk, so the two cannot disagree.</p>
     *
     * @param weaponModel the weapon's model
     * @param tree        the installed tree
     * @param registry    the attachment registry to resolve installed ids against
     * @return the anchor point, or {@code null} when no installed attachment declares {@code scope_view}
     */
    public static Vec3 anchorPoint(WeaponModel weaponModel, AttachmentTree tree, AttachmentRegistry registry) {
        Anchor anchor = scopeViewAnchor(weaponModel, tree, registry);
        return anchor == null ? null : anchor.point();
    }

    /**
     * Solves the anchor frame of the first installed attachment that declares {@code scope_view}.
     *
     * @param weaponModel the weapon's model
     * @param tree        the installed tree
     * @param registry    the attachment registry
     * @return the anchor, or {@code null}
     */
    private static Anchor scopeViewAnchor(WeaponModel weaponModel, AttachmentTree tree, AttachmentRegistry registry) {
        if (weaponModel == null || registry == null || tree == null || tree.isEmpty()) {
            return null;
        }
        for (AttachmentInstall install : tree.installs()) {
            Frame frame = frameOf(weaponModel, tree, install, registry);
            if (frame == null) {
                continue;
            }
            ModelBone bone = frame.model().bone(ModelBoneNames.SCOPE_VIEW);
            if (bone == null) {
                continue;
            }
            Matrix4f boneFrame = new Matrix4f(frame.matrix());
            for (ModelBone ancestor : ConnectorTransform.chain(frame.model(), ModelBoneNames.SCOPE_VIEW)) {
                boneFrame.mul(sandwich(ancestor));
            }
            org.joml.Vector3f point = boneFrame.transformPosition(
                    new org.joml.Vector3f(bone.pivot().x(), bone.pivot().y(), bone.pivot().z()));
            Matrix4f rotation = new Matrix4f(boneFrame).setTranslation(0.0F, 0.0F, 0.0F);
            return new Anchor(new Vec3(point.x, point.y, point.z), rotation);
        }
        return null;
    }

    /**
     * Composes the transform that takes the model space of one installed attachment into weapon model space.
     *
     * <p>Level by level, this is exactly what {@link AttachmentRenderer} multiplies while drawing: the host's connector
     * chain, the host mount pivot, and the attachment's inverse connector frame. A nested path therefore resolves the
     * same way a direct one does, and a level that cannot resolve aborts that candidate instead of guessing.</p>
     *
     * @param weaponModel the weapon's model
     * @param tree        the installed tree
     * @param install     the installation whose model ends the chain
     * @param registry    the current registry
     * @return the final model and its transform, or {@code null} when a level cannot be resolved
     */
    private static Frame frameOf(WeaponModel weaponModel, AttachmentTree tree, AttachmentInstall install,
                                 AttachmentRegistry registry) {
        WeaponModel host = weaponModel;
        Matrix4f matrix = new Matrix4f();
        String path = "";
        for (String slot : install.slotPath()) {
            com.arg_studios.arg_weaponry.attachment.connector.AttachmentConnector hostConnector =
                    ConnectorResolver.find(host, slot);
            if (hostConnector == null) {
                return null;
            }
            matrix.mul(chainMatrix(host, hostConnector.boneName()));
            matrix.mul(ConnectorTransform.mountPlacement(host, hostConnector.boneName()));

            path = path.isEmpty() ? slot : path + AttachmentInstall.SEPARATOR + slot;
            AttachmentInstall level = tree.installAt(path);
            if (level == null) {
                return null;
            }
            AttachmentDefinition definition = registry.find(level.attachmentId()).orElse(null);
            if (definition == null) {
                return null;
            }
            ContentPack pack = registry.packOf(definition.id());
            WeaponModel attachment = ConnectorCatalog.instance().model(pack, definition.model());
            if (attachment == null) {
                return null;
            }
            com.arg_studios.arg_weaponry.attachment.connector.AttachmentConnector own =
                    ConnectorResolver.find(attachment, slot);
            if (own == null) {
                return null;
            }
            matrix.mul(ConnectorTransform.attachmentPlacement(attachment, own));
            host = attachment;
        }
        return new Frame(host, matrix);
    }

    /**
     * @param model    a model
     * @param boneName a bone of it
     * @return the product of the authored transforms from the root down to that bone
     */
    private static Matrix4f chainMatrix(WeaponModel model, String boneName) {
        Matrix4f matrix = new Matrix4f();
        for (ModelBone bone : ConnectorTransform.chain(model, boneName)) {
            matrix.mul(sandwich(bone));
        }
        return matrix;
    }

    /**
     * One bone's authored transform, in the composition order the renderer uses.
     *
     * <p>{@code T(pivot) * Rz * Ry * Rx * T(-pivot)}, with the rotation converted by
     * {@link RotationConvention#toRenderSpace(Vec3)} first - the same two steps {@code AnimatedBoneTransform} performs,
     * so an anchor cannot end up in a different frame from the geometry it anchors.</p>
     *
     * @param bone the bone
     * @return the transform
     */
    private static Matrix4f sandwich(ModelBone bone) {
        Vec3 pivot = bone.pivot();
        Vec3 rotation = RotationConvention.toRenderSpace(bone.rotation());
        return new Matrix4f()
                .translate(pivot.x(), pivot.y(), pivot.z())
                .rotateZ((float) Math.toRadians(rotation.z()))
                .rotateY((float) Math.toRadians(rotation.y()))
                .rotateX((float) Math.toRadians(rotation.x()))
                .translate(-pivot.x(), -pivot.y(), -pivot.z());
    }

    /**
     * Turns a solved anchor into the first-person placement.
     *
     * <p>{@code S * mirror * R^-1 * T(-q)}, the identical formula and constants
     * {@code ViewBoneTransform#placement(WeaponModel, String)} uses, so a scope placement and an iron-sight placement can
     * be blended by {@code ViewPlacement} without either being special.</p>
     *
     * @param anchor the solved anchor frame
     * @return the placement
     */
    private static Matrix4f placementOf(Anchor anchor) {
        Matrix4f rotation = new Matrix4f(anchor.rotation()).invert();
        float scale = ViewBoneTransform.SCALE / ViewBoneTransform.MODEL_UNITS_PER_BLOCK;
        Vec3 point = anchor.point();
        return new Matrix4f()
                .scaling(scale, scale, scale)
                .scale(-1.0F, 1.0F, 1.0F)
                .mul(rotation)
                .translate(-point.x(), -point.y(), -point.z());
    }

    /**
     * A solved anchor: where the eye goes in weapon model space, and the orientation the eye looks along.
     *
     * @param point    the anchor pivot in the weapon's Bedrock model space
     * @param rotation the anchor frame's rotation (the linear part of the composed transform)
     */
    private record Anchor(Vec3 point, Matrix4f rotation) {
    }

    /**
     * @param item the weapon item
     * @param tree the installed tree
     * @return the cache key: the weapon identity plus every installation
     */
    private static String keyOf(WeaponItem item, AttachmentTree tree) {
        StringBuilder key = new StringBuilder(AttachmentRenderer.weaponKey(item));
        if (tree != null) {
            for (AttachmentInstall install : tree.installs()) {
                key.append('|').append(install.attachmentId()).append('@').append(install.path());
            }
        }
        return key.toString();
    }

    /**
     * The final model of a nested chain and the transform that maps its space into the weapon's.
     *
     * @param model  the installed attachment's model
     * @param matrix the composed transform
     */
    private record Frame(WeaponModel model, Matrix4f matrix) {
    }
}
