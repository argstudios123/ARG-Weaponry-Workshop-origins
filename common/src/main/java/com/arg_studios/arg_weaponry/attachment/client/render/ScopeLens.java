package com.arg_studios.arg_weaponry.attachment.client.render;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.attachment.connector.ConnectorCatalog;
import com.arg_studios.arg_weaponry.attachment.connector.ConnectorTransform;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRepository;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.attachment.client.scope.ScopeRenderer;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.definition.feature.BoneOverlayFeature;
import com.arg_studios.arg_weaponry.attachment.definition.feature.ScopeViewFeature;
import com.arg_studios.arg_weaponry.client.render.AnimatedBoneTransform;
import com.arg_studios.arg_weaponry.client.render.BoneOverlayQuad;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The scope lens pass: it opens the optic's bore in the depth buffer, before the optic is drawn.
 *
 * <h2>The mechanism, and why it is not a mesh edit</h2>
 * <p>The aperture is the <strong>creator's own geometry</strong>: the {@code scope_aperture} group named by the definition's
 * {@code aperture_bone}, read through its own bone chain so the attachment mount, the parent rotations and the authored
 * shapes all apply. {@link ApertureSilhouette} turns that group into the one opening it describes and places it at the
 * eye-side extreme of the optic; this pass submits it with a pipeline that writes no colour and writes depth. Everything the
 * optic draws inside the opening - the lens plate, the eyepiece lens, the body's interior, the far end cap - is behind that
 * plane and is rejected by the depth test; the tube's walls, the visible {@code scope_aperture_ring} border, the turrets and
 * the rail are outside the opening and are drawn exactly as authored. The world the main camera already rendered is what the
 * eye sees through the bore.</p>
 *
 * <p>An optic with no such group takes the compatibility path: {@link LensPunch} places a disc of the {@code scope_overlay}
 * plate's inscribed radius across the bore instead, which is what every definition written before the geometry-driven
 * aperture produces. Either way no triangle of the model is removed, hidden or rewritten.</p>
 *
 * <h2>Ordering</h2>
 * <p>The punch is submitted through {@code collector.order(}{@link #ORDER}{@code )}. Vanilla's submit storage keeps one
 * collection per order and drains them in ascending order, so order {@code -1} renders before the item's own order {@code 0},
 * independently of which render-type bucket either ends up in.</p>
 *
 * <h2>Space</h2>
 * <p>The opening is built in the aperture bone's space and submitted through the pose stack pushed to that same bone, so every
 * transform the model carries - mount, parent chain, authored rotation - applies to the punch exactly as it applies to the
 * geometry. The first-person pass sets its model-view matrix to the camera's view rotation and compensates it on its own pose
 * stack, so a quad built in camera space lands somewhere else on screen; that was the defect in the first version.</p>
 *
 * <h2>Cost</h2>
 * <p>The silhouette is built once per attachment and replayed as a vertex array, so an aimed frame allocates nothing here;
 * see {@link #invalidate()} for the reload hook and {@link #diagnose()} for the load-time report.</p>
 */
public final class ScopeLens {

    /** Rendered before the item's own submissions; the value and its rule live in {@link ScopeLensState}. */
    public static final int ORDER = ScopeLensState.PUNCH_ORDER;

    private static final ThreadLocal<float[]> RECT =
            ThreadLocal.withInitial(() -> new float[BoneOverlayQuad.RECT_FLOATS]);
    private static final ThreadLocal<float[]> VERTICES =
            ThreadLocal.withInitial(() -> new float[LensPunch.FLOATS]);

    /** The processed opening per attachment and aperture bone: the geometry does not animate, so it is built once. */
    private static final Map<String, ApertureSilhouette.Shape> SHAPES = new ConcurrentHashMap<>();

    /** Bores already found to have no usable geometry, so the warning is logged once instead of every frame. */
    private static final Set<String> UNUSABLE = ConcurrentHashMap.newKeySet();

    /** Attachments already told that they have no {@code scope_aperture}, so the fallback notice is logged once. */
    private static final Set<String> LEGACY = ConcurrentHashMap.newKeySet();

    /** Whether the per-content diagnostic pass already ran for this generation. */
    private static volatile boolean diagnosed;

    /** The bore's eye-side extreme per attachment, measured once: the model does not animate. */
    private static final Map<String, Float> EYE_MOST = new ConcurrentHashMap<>();

    private ScopeLens() {
    }

    /**
     * Submits the aperture punch for one attachment.
     *
     * @param definition  the attachment being drawn
     * @param model       its model
     * @param poseStack   the pose stack, already carrying the attachment mount and nothing else
     * @param collector   the frame's submit node collector
     * @param aimProgress the eased aim progress; the bore is not opened below the visibility threshold
     * @return whether the bore was punched, i.e. whether this attachment's overlays are lens artwork
     */
    public static boolean submit(AttachmentDefinition definition, WeaponModel model, PoseStack poseStack,
                                 SubmitNodeCollector collector, float aimProgress) {
        if (definition == null || model == null || poseStack == null || collector == null
                || !(aimProgress >= ScopeRenderer.MIN_VISIBLE_ALPHA)) {
            return false;
        }
        ScopeViewFeature scopeView = scopeViewOf(definition);
        if (scopeView == null) {
            return false;
        }
        RenderType punch = ScopeRenderPipelines.punch();
        if (punch == null) {
            return false;
        }
        ModelBone aperture = model.bone(scopeView.apertureBone());
        if (aperture != null) {
            return submitAuthored(definition, model, aperture, punch, poseStack, collector);
        }
        return submitLegacy(definition, model, scopeView, punch, poseStack, collector);
    }

    /**
     * Punches the opening the creator authored under {@code scope_aperture}, through that bone's own pose chain.
     *
     * @return whether something was punched
     */
    private static boolean submitAuthored(AttachmentDefinition definition, WeaponModel model, ModelBone aperture,
                                          RenderType punch, PoseStack poseStack, SubmitNodeCollector collector) {
        ApertureSilhouette.Shape shape = shapeOf(definition, model, aperture.name());
        if (shape == null) {
            return false;
        }
        float[] vertices = shape.vertices();
        int vertexCount = shape.quads() * 4;
        poseStack.pushPose();
        try {
            for (ModelBone link : ConnectorTransform.chain(model, aperture.name())) {
                AnimatedBoneTransform.apply(poseStack, link, null);
            }
            collector.order(ORDER).submitCustomGeometry(poseStack, punch, (pose, buffer) -> {
                for (int vertex = 0; vertex < vertexCount; vertex++) {
                    int index = vertex * 3;
                    buffer.addVertex(pose, vertices[index], vertices[index + 1], vertices[index + 2]);
                }
            });
        } finally {
            poseStack.popPose();
        }
        return true;
    }

    /**
     * The compatibility path for an optic with no {@code scope_aperture}: the {@code scope_overlay} plate's inscribed
     * circle, which is exactly what every definition before the geometry-driven aperture produced.
     *
     * @return whether something was punched
     */
    private static boolean submitLegacy(AttachmentDefinition definition, WeaponModel model, ScopeViewFeature scopeView,
                                        RenderType punch, PoseStack poseStack, SubmitNodeCollector collector) {
        ModelBone plate = model.bone(scopeView.overlayBone());
        if (plate == null) {
            return false;
        }
        float[] rect = RECT.get();
        BoneOverlayQuad.rectInto(plate, scopeView.overlaySize(), BoneOverlayQuad.DEPTH_OFFSET, rect);
        float radius = Math.min(rect[1] - rect[0], rect[3] - rect[2]) * 0.5F;
        LensPunch.Disc disc = LensPunch.disc((rect[0] + rect[1]) * 0.5F, (rect[2] + rect[3]) * 0.5F,
                eyeMostZ(definition, model, plate.name()), radius);
        float[] vertices = VERTICES.get();
        int vertexCount = LensPunch.write(disc, vertices);
        if (vertexCount == 0) {
            return false;
        }
        if (LEGACY.add(definition.idString() + "@" + plate.name())) {
            Constants.LOG.info("[ARG] '{}' has no '{}' bone, so its lens uses the compatibility circular aperture of the"
                            + " '{}' plate. Author a '{}' group to shape the opening.",
                    definition.idString(), scopeView.apertureBone(), scopeView.overlayBone(),
                    ScopeViewFeature.DEFAULT_APERTURE_BONE);
        }

        poseStack.pushPose();
        try {
            for (ModelBone link : ConnectorTransform.chain(model, plate.name())) {
                AnimatedBoneTransform.apply(poseStack, link, null);
            }
            collector.order(ORDER).submitCustomGeometry(poseStack, punch, (pose, buffer) -> {
                for (int vertex = 0; vertex < vertexCount; vertex++) {
                    int index = vertex * 3;
                    buffer.addVertex(pose, vertices[index], vertices[index + 1], vertices[index + 2]);
                }
            });
        } finally {
            poseStack.popPose();
        }
        return true;
    }

    /**
     * The aperture bone's processed opening, built once and cached.
     *
     * @param definition the attachment, for the cache key and the warning
     * @param model      its model
     * @param boneName   the aperture bone
     * @return the shape, or {@code null} when the group has no usable geometry
     */
    private static ApertureSilhouette.Shape shapeOf(AttachmentDefinition definition, WeaponModel model,
                                                    String boneName) {
        String key = definition.idString() + "@" + boneName + "#" + System.identityHashCode(model);
        ApertureSilhouette.Shape cached = SHAPES.get(key);
        if (cached != null) {
            return cached;
        }
        if (UNUSABLE.contains(key)) {
            return null;
        }
        ApertureSilhouette.Shape built = ApertureSilhouette.build(model, boneName);
        if (built == null || built.isEmpty()) {
            UNUSABLE.add(key);
            Constants.LOG.warn("[ARG] The '{}' group of '{}' encloses no opening this renderer can use, so the optic is"
                            + " not see-through. Author solid geometry - a cube, a capped cylinder, a closed mesh - around"
                            + " the area that should show the world.", boneName, definition.idString());
            return null;
        }
        SHAPES.put(key, built);
        if (built.fallback()) {
            Constants.LOG.warn("[ARG] '{}': the '{}' opening could not be closed into an outline (a boundary touching itself,"
                            + " or more than {} triangles), so its {} projected triangles are used directly. A hollow group"
                            + " will not open its interior; check the group for non-manifold geometry.",
                    definition.idString(), boneName, PolygonUnion.MAX_TRIANGLES, built.triangles());
        } else {
            Constants.LOG.info("[ARG] '{}' aperture '{}': {} exact triangles on z={} covering x {}..{} y {}..{}",
                    definition.idString(), boneName, built.triangles(), built.planeZ(),
                    built.minX(), built.maxX(), built.minY(), built.maxY());
        }
        return built;
    }

    /**
     * The bore's eye-side extreme, measured once per attachment.
     *
     * @param definition the attachment
     * @param model      its model
     * @param plateBone  the bone the aperture is expressed in
     * @return the {@code z} of the eye-most vertex, in the plate's space; {@code NaN} when the measurement failed
     */
    private static float eyeMostZ(AttachmentDefinition definition, WeaponModel model, String plateBone) {
        String key = definition.idString() + "@" + plateBone + "#" + System.identityHashCode(model);
        Float cached = EYE_MOST.get(key);
        if (cached != null) {
            return cached;
        }
        float measured = LensPunch.eyeMostZ(model, plateBone);
        if (Float.isFinite(measured)) {
            EYE_MOST.put(key, measured);
        }
        return measured;
    }

    /**
     * Logs what every loaded optic's lens resolved to, once per content load.
     *
     * <h4>Why this exists</h4>
     * <p>A punch is invisible when it works and silent when it does not: a missing aperture bone, a group whose geometry
     * encloses nothing, or a texture that no longer resolves all end in "the optic is simply opaque". This pass resolves the
     * same content the renderer resolves - registry, model, aperture bone, ring bone, artwork - once, at load, and states
     * the answer, so a broken pack can be diagnosed from the log instead of from a screenshot. It touches no GPU state and
     * is not on any frame path.</p>
     */
    public static void diagnose() {
        if (diagnosed) {
            return;
        }
        AttachmentRegistry registry = AttachmentRepository.registry();
        if (registry == null || registry.isEmpty()) {
            return;
        }
        diagnosed = true;
        for (AttachmentDefinition definition : registry.all()) {
            for (BoneOverlayFeature overlay : definition.overlays()) {
                if (overlay instanceof ScopeViewFeature scope) {
                    diagnose(registry, definition, scope);
                }
            }
        }
    }

    private static void diagnose(AttachmentRegistry registry, AttachmentDefinition definition, ScopeViewFeature scope) {
        ContentPack pack = registry.packOf(definition.id());
        WeaponModel model = pack == null ? null : ConnectorCatalog.instance().model(pack, definition.model());
        if (model == null) {
            Constants.LOG.warn("[ARG] '{}' declares a '{}' feature but its model could not be resolved, so it has no lens",
                    definition.idString(), ScopeViewFeature.TYPE);
            return;
        }
        ModelBone aperture = model.bone(scope.apertureBone());
        ModelBone ring = model.bone(scope.apertureRingBone());
        ModelBone plate = model.bone(scope.overlayBone());
        if (aperture == null) {
            Constants.LOG.info("[ARG] '{}' has no '{}' group: its lens uses the compatibility circular aperture of the"
                            + " '{}' plate ({}). Author a '{}' group to shape the opening.",
                    definition.idString(), scope.apertureBone(), scope.overlayBone(),
                    plate == null ? "which is missing too" : "present", ScopeViewFeature.DEFAULT_APERTURE_BONE);
            return;
        }
        ApertureSilhouette.Shape shape = ApertureSilhouette.build(model, aperture.name());
        if (shape == null || shape.isEmpty()) {
            Constants.LOG.warn("[ARG] '{}': the '{}' group encloses no usable opening, so the optic is not see-through",
                    definition.idString(), aperture.name());
        } else {
            Constants.LOG.info("[ARG] '{}': aperture '{}' opens {} exact triangles ({}x{} model units at z={}), ring '{}' {},"
                            + " artwork {}",
                    definition.idString(), aperture.name(), shape.triangles(),
                    shape.maxX() - shape.minX(), shape.maxY() - shape.minY(), shape.planeZ(),
                    scope.apertureRingBone(), ring == null ? "missing" : ring.triangleCount() + " triangles",
                    scope.hasOverlay() ? scope.overlayTexture() : "none");
        }
    }

    /** Forgets the processed openings and measured bores; called with the other content caches on a resource reload. */
    public static void invalidate() {
        SHAPES.clear();
        UNUSABLE.clear();
        LEGACY.clear();
        EYE_MOST.clear();
        diagnosed = false;
    }

    private static ScopeViewFeature scopeViewOf(AttachmentDefinition definition) {
        for (BoneOverlayFeature overlay : definition.overlays()) {
            if (overlay instanceof ScopeViewFeature candidate) {
                return candidate;
            }
        }
        return null;
    }
}
