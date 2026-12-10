package com.arg_studios.arg_weaponry.attachment.client.render;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.attachment.client.AttachmentPreview;
import com.arg_studios.arg_weaponry.attachment.client.scope.ScopeRenderer;
import com.arg_studios.arg_weaponry.attachment.connector.AttachmentConnector;
import com.arg_studios.arg_weaponry.attachment.connector.ConnectorCatalog;
import com.arg_studios.arg_weaponry.attachment.connector.ConnectorResolver;
import com.arg_studios.arg_weaponry.attachment.connector.ConnectorTransform;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.definition.feature.BoneOverlayFeature;
import com.arg_studios.arg_weaponry.attachment.definition.feature.ScopeViewFeature;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentLimits;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRepository;
import com.arg_studios.arg_weaponry.client.render.AnimatedBoneTransform;
import com.arg_studios.arg_weaponry.client.render.BedrockCubeRenderer;
import com.arg_studios.arg_weaponry.client.render.BoneOverlayQuad;
import com.arg_studios.arg_weaponry.client.render.BoneOverlayRenderer;
import com.arg_studios.arg_weaponry.client.render.MuzzleFlashDraw;
import com.arg_studios.arg_weaponry.client.render.PolyMeshRenderer;
import com.arg_studios.arg_weaponry.features.model_part_visibility.HiddenBones;
import com.arg_studios.arg_weaponry.features.model_part_visibility.ModelPartVisibilityFeature;
import com.arg_studios.arg_weaponry.features.model_part_visibility.ModelPartVisibilityResolver;
import com.arg_studios.arg_weaponry.features.model_part_visibility.RenderState;
import com.arg_studios.arg_weaponry.item.WeaponItem;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.weapon.model.BoneMesh;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Draws the installed attachment tree of a weapon, at the connectors the host model declares.
 *
 * <h2>One walk, no second renderer</h2>
 * <p>This is not a weapon renderer. It is called <em>from</em> the existing hierarchy walk, at the exact moment the walk
 * stands on a connector bone, and it reuses everything that walk already set up: the pose stack (placement, recoil, sway,
 * aiming blend and the animated weapon pose), the submit collector, the light, {@link AnimatedBoneTransform} for the
 * attachment's own authored bone transforms, and the cube/poly submission helpers. An attachment therefore inherits the
 * whole weapon animation for free, and there is no second skeleton, no second cache and no second pipeline.</p>
 *
 * <h2>Nesting</h2>
 * <p>Inside an attachment's model, a connector bone recurses into this same method with that attachment's path as the new
 * host path. Three levels deep is therefore the same code as one level deep: {@code weapon → scope → red dot →
 * killflash} needs no special case. The recursion is bounded by {@link AttachmentLimits#maxDepth()}, and the authority
 * already refuses deeper installations.</p>
 *
 * <h2>What is drawn for one attachment</h2>
 * <ol>
 *   <li>the alignment matrix that puts its own connector frame on the host connector frame
 *   ({@link ConnectorTransform});</li>
 *   <li>its model, bone by bone, with authored transforms only - an attachment model carries no animation document in
 *   this milestone, so the host's animation is the only animation it follows;</li>
 *   <li>every bone overlay it declares ({@code scope_view}, {@code reticle}, …), in the configured overlay bone's
 *   frame, through the generic {@code BoneOverlayRenderer}. A reticle that asks to glow is drawn emissive and submitted at
 *   {@link ReticleGlow#ORDER}, so it lands after the glass and the lens artwork;</li>
 *   <li>its nested attachments, at its own connectors.</li>
 * </ol>
 *
 * <h2>What is deliberately <em>not</em> drawn</h2>
 * <p>A bone that carries a declared overlay is a reference plate: its cube positions and sizes the overlay quad and is
 * itself skipped ({@link OverlayReferenceBones}). That is what makes an optic see-through - the world the main camera
 * already rendered shows through the hole where the lens plate would have been - and it needs no second camera, render
 * target or world pass. The overlay's strength comes from {@code ScopeRenderer}: the lens mask and any reticle that declares
 * {@code "reticle_visibility": "aiming_only"} - the default - follow the aim transition, so they are absent at the hip and
 * fade in with the ADS animation; a reticle that declares {@code "always"} is drawn at full strength at every progress.</p>
 */
public final class AttachmentRenderer {

    /** Diagnostics already reported, keyed by attachment and slot, so a broken save cannot flood the log per frame. */
    private static final java.util.Set<String> REPORTED = java.util.concurrent.ConcurrentHashMap.newKeySet();



    private AttachmentRenderer() {
    }

    /**
     * @param item a weapon item
     * @return a stable key for the weapon, used to scope the client-side preview
     */
    public static String weaponKey(WeaponItem item) {
        if (item == null || item.definition() == null) {
            return "";
        }
        return item.packId() + "|" + (item.definition().authoritativeId() == null
                ? item.definition().fileIdentity().asString() : item.definition().authoritativeId().asString());
    }

    /**
     * Submits whatever is installed on one connector bone.
     *
     * <p>Called by the weapon renderer's hierarchy walk for every bone. A bone that is not a connector, a tree that is
     * empty and an attachment that no longer resolves all return immediately.</p>
     *
     * @param tree        the weapon's installed attachments
     * @param key         the weapon key, for the preview ghost
     * @param hostPath    the path of the host this bone belongs to; the empty string for the weapon itself
     * @param bone        the bone the walk stands on
     * @param poseStack   the pose stack, already at that bone
     * @param collector   the frame's submit node collector
     * @param lightCoords the packed light of the draw
     * @param depth       how many attachments deep this submission already is
     * @param aimProgress the eased aim progress, used to fade the scope mask and the parallax
     * @param flashes     the muzzle-flash draws of this frame; only the ones this attachment owns are submitted
     * @param weaponState the state of the gun this bone belongs to - its fitted attachments, their tag groups and its
     *                    ammunition count - used by a {@code model_part_visibility} rule that asks about them
     */
    public static void submitAtBone(AttachmentTree tree, String key, String hostPath, WeaponModel hostModel, ModelBone bone,
                                    PoseStack poseStack, SubmitNodeCollector collector, int lightCoords, int depth,
                                    float aimProgress, List<MuzzleFlashDraw> flashes, RenderState weaponState) {
        AttachmentConnector connector = AttachmentConnector.parse(bone == null ? null : bone.name());
        if (connector == null || collector == null || poseStack == null) {
            return;
        }
        String path = hostPath == null || hostPath.isEmpty()
                ? connector.slotName() : hostPath + AttachmentInstall.SEPARATOR + connector.slotName();
        // The pose stack at a bone carries the chain's rotation only - every bone is drawn as T(pivot) R T(-pivot) about an
        // absolute pivot, so the translations cancel. The mount's own pivot translation therefore has to be added here, once,
        // before the attachment's inverse frame is applied. Adding it twice would move the attachment a pivot-length away.
        poseStack.pushPose();
        try {
            poseStack.mulPose(ConnectorTransform.mountPlacement(hostModel, bone.name()));
            submitAttachment(tree, key, path, poseStack, collector, lightCoords, depth, aimProgress, flashes,
                    weaponState);
        } finally {
            poseStack.popPose();
        }
    }

    /**
     * Submits the attachment installed at one slot path, if any.
     *
     * @param tree        the weapon's installed attachments, may be {@code null}
     * @param key         the weapon key, for the preview ghost
     * @param path        the slot path to draw
     * @param poseStack   the pose stack at the host connector
     * @param collector   the frame's submit node collector
     * @param lightCoords the packed light
     * @param depth       how many attachments deep this submission already is
     * @param aimProgress the eased aim progress
     * @param flashes     the muzzle-flash draws of this frame
     * @param weaponState the state of the gun this attachment is fitted to, may be {@code null} (read as "fitted to a gun
     *                    whose configuration is not known")
     */
    public static void submitAttachment(AttachmentTree tree, String key, String path, PoseStack poseStack,
                                        SubmitNodeCollector collector, int lightCoords, int depth,
                                        float aimProgress, List<MuzzleFlashDraw> flashes, RenderState weaponState) {
        if (depth >= AttachmentLimits.current().maxDepth()) {
            return;
        }
        AttachmentInstall install = tree == null ? null : tree.installAt(path);
        boolean ghost = false;
        if (install == null) {
            install = AttachmentPreview.ghostFor(key, path);
            ghost = install != null;
        }
        if (install == null) {
            return;
        }

        AttachmentRegistry registry = AttachmentRepository.registry();
        AttachmentDefinition definition = registry.find(install.attachmentId()).orElse(null);
        if (definition == null) {
            // The definition was removed from the content packs (or never loaded); the install stays in the save so a
            // re-added pack restores it, and nothing is drawn in the meantime.
            return;
        }
        ContentPack pack = registry.packOf(definition.id());
        WeaponModel model = ConnectorCatalog.instance().model(pack, definition.model());
        Identifier texture = AttachmentTextures.model(registry, definition.id());
        if (model == null || texture == null) {
            return;
        }
        RenderType renderType = ghost
                ? AttachmentRenderTypes.overlay(texture) : AttachmentRenderTypes.body(texture);

        AttachmentConnector own = ConnectorResolver.find(model, slotNameOf(path));
        if (own == null) {
            // The installation was validated against the attachment's own connector, so this only happens for a tree
            // written by an older build or by hand. Drawing it at an arbitrary bone would be worse than not drawing it:
            // report once and skip.
            reportOnce(definition.idString() + "@" + path, "The attachment '" + definition.idString() + "' has no"
                    + " connector for the slot path '" + path + "', so it is not drawn there");
            return;
        }
        ResolvedOverlays resolvedOverlays = overlays(registry, definition);
        // [model_part_visibility] The bones this attachment hides while it is drawn as part of the gun's stack. The
        // rules are compiled against this model once per attachment and remembered, and the answer for this draw is
        // resolved once from the gun's own state - its fitted attachments, their tag groups and its ammunition count - so
        // the bone loop below pays one set lookup. An attachment that does not declare the feature gets the empty
        // resolver and is drawn exactly as before.
        RenderState attachmentState = RenderState.asAttachedToWeapon(weaponState);
        ModelPartVisibilityResolver visibility = ModelPartVisibilityResolver.of(definition.idString(), model,
                () -> modelPartVisibility(definition));
        HiddenBones hidden = visibility.resolve(attachmentState);
        String overlayKey = definition.idString() + "@" + path;
        // The aperture ring's foreground layer. A ghost preview never lifts the ring: it is not an optic the player is looking
        // through, and lifting it would paint a ring over the preview panel's own content.
        ForegroundRing.Plan ringPlan = ghost ? ForegroundRing.Plan.NONE
                : ForegroundRing.plan(scopeViewOf(definition), model, aimProgress);
        // The ring is drawn by a pass of its own (see ForegroundRingPass): the first-person weapon pass opens the sink below,
        // and the ring's own depth buffer is what lets it be both on top of the optical contents and correctly self-occluded.
        // Without a sink - a ghost preview, the display editor, the recoil preview, a world-space draw - the ring simply stays
        // inside the optic, which is how every one of those paths drew it before the pass existed.
        SubmitNodeCollector ringCollector = ringPlan.isForeground() ? ForegroundRingPass.collector() : null;
        if (ringCollector == null) {
            ringPlan = ForegroundRing.Plan.NONE;
        } else {
            ForegroundRingPass.noteCollected();
            ForegroundRingState.record(overlayKey, ForegroundRing.triangles(model, ringPlan.boneName()), System.nanoTime());
        }

        poseStack.pushPose();
        try {
            poseStack.mulPose(ConnectorTransform.attachmentPlacement(model, own));
            // The lens pass: while aiming, the aperture declared by the scope_view plate is punched into the depth
            // buffer before the optic's own geometry is submitted. Nothing in the model changes - the GPU simply rejects
            // the fragments inside the aperture, so the world the main camera already rendered stays visible through it
            // while the housing, frame and every other surface draw exactly as authored.
            boolean lensOverlay = ScopeLens.submit(definition, model, poseStack, collector, aimProgress);
            for (ModelBone root : model.roots()) {
                submitBone(root, resolvedOverlays, overlayKey, renderType, ringPlan, ringCollector, tree, key, path, model,
                        poseStack, collector, lightCoords, depth + 1, aimProgress, lensOverlay, false, flashes,
                        hidden, attachmentState);
            }
        } finally {
            poseStack.popPose();
        }
    }

    /**
     * Resolves every overlay one definition declares, once per attachment per frame.
     *
     * <p>The list is built from {@link AttachmentDefinition#overlays()}, so a definition may paint a scope texture on one
     * bone and a reticle on another - or two textures on the same bone - without any of them being special. A texture that
     * cannot be resolved is kept as a {@code null}-texture entry so the generic renderer can report it once and draw nothing
     * for it, instead of the whole attachment disappearing.</p>
     *
     * <p>The reference bones are collected in the same pass: a bone an overlay positions its texture on must not also draw
     * its own cube, or the opaque plate would cover the lens the world is meant to show through.</p>
     *
     * @param registry   the current registry
     * @param definition the attachment being drawn
     * @return the overlays and the bones whose ordinary geometry they replace
     */
    private static ResolvedOverlays overlays(AttachmentRegistry registry, AttachmentDefinition definition) {
        List<BoneOverlayFeature> declared = definition.overlays();
        if (declared.isEmpty()) {
            return ResolvedOverlays.NONE;
        }
        List<ResolvedOverlay> overlays = new ArrayList<>(declared.size());
        for (BoneOverlayFeature feature : declared) {
            if (feature instanceof ScopeViewFeature scope && !scope.hasOverlay()) {
                // An optic may be see-through with no lens artwork at all: its aperture and its ring are the model. The
                // plate bone is still a reference bone, so it stays hidden; there is simply nothing to draw on it.
                continue;
            }
            overlays.add(new ResolvedOverlay(feature,
                    AttachmentTextures.overlay(registry, definition.id(), feature)));
        }
        return new ResolvedOverlays(List.copyOf(overlays), OverlayReferenceBones.of(declared));
    }

    private static void submitBone(ModelBone bone, ResolvedOverlays overlays, String overlayKey,
                                   RenderType renderType, ForegroundRing.Plan ringPlan, SubmitNodeCollector ringCollector,
                                   AttachmentTree tree, String key,
                                   String hostPath, WeaponModel model, PoseStack poseStack, SubmitNodeCollector collector,
                                   int lightCoords, int depth, float aimProgress, boolean lensOverlay,
                                   boolean insideRing, List<MuzzleFlashDraw> flashes,
                                   HiddenBones hidden, RenderState weaponState) {
        poseStack.pushPose();
        try {
            // An attachment model carries no animation document in this milestone: the authored transform is the pose,
            // and the host's animation reaches it through the pose stack.
            AnimatedBoneTransform.apply(poseStack, bone, null);
            // [model_part_visibility] A bone the definition hides in this render state is not submitted at all, and
            // neither is anything below it: its cubes, its overlay quad, a nested attachment mounted on it and every
            // child bone are part of the hidden part, which is exactly what "hiding a bone hides its children" means.
            // The set was resolved once for this attachment and this draw, so this is one set lookup - no rule is
            // evaluated here.
            if (hidden.contains(bone.name())) {
                return;
            }
            // A bone an overlay positions its texture on is a reference plate: its cube is geometry for the renderer to
            // read (position, orientation, size), never geometry to draw. Submitting it would cover the lens the world is
            // seen through, and its mesh data stays available to the overlay quad, which is what keeps the dimensions.
            boolean ring = ForegroundRing.lifts(insideRing, bone.name(), ringPlan, ringCollector != null);
            if (!OverlayReferenceBones.hidesGeometry(bone.name(), overlays.referenceBones())) {
                // Inside the ring group every mesh is submitted exactly once - into the optic's own pass, or into the
                // foreground ring pass - never both. The meshes themselves, the render type and the pose are untouched: only
                // the collector differs, which is what keeps the ring pixel-identical to the same geometry on the optic.
                OrderedSubmitNodeCollector target = ring ? ringCollector : collector;
                for (BoneMesh mesh : bone.meshes()) {
                    switch (mesh.source()) {
                        case CUBE -> BedrockCubeRenderer.submit(mesh, poseStack, target, renderType, lightCoords);
                        case POLY_MESH -> PolyMeshRenderer.submit(mesh, poseStack, target, renderType, lightCoords);
                    }
                }
            }
            for (ResolvedOverlay overlay : overlays.entries()) {
                if (overlay.feature().overlayBone().equals(bone.name())) {
                    float alpha = ScopeRenderer.alphaFor(overlay.feature(), aimProgress);
                    if (alpha < ScopeRenderer.MIN_VISIBLE_ALPHA) {
                        continue;
                    }
                    // An optic whose aperture is punched draws its artwork without depth testing: the punch left the
                    // near plane's depth inside the aperture, so a depth-tested quad would be invisible there. A reticle
                    // that asks to glow is drawn emissive, which is what makes it read as a lit dot rather than printed art.
                    boolean glow = overlay.feature().glow();
                    RenderType overlayType = lensOverlay ? ScopeRenderPipelines.overlay(overlay.texture())
                            : glow ? AttachmentRenderTypes.glow(overlay.texture())
                            : null;
                    // A glowing reticle is submitted at a later order, so it is drained after the optic's own geometry and
                    // after every overlay at the default order - the glass and the lens artwork included. That ordering, not
                    // a depth hack, is what puts the dot on top of the optic it is painted on.
                    OrderedSubmitNodeCollector overlayTarget = glow ? collector.order(ReticleGlow.ORDER) : collector;
                    BoneOverlayRenderer.submit(overlayKey, overlay.feature(), overlay.texture(), bone, alpha,
                            aimProgress, overlayType, poseStack, overlayTarget);
                }
            }
            AttachmentConnector connector = AttachmentConnector.parse(bone.name());
            if (connector != null) {
                // A nested attachment is mounted on this attachment's connector, so this model is its host and the same
                // mount-then-inverse-frame rule applies one level down.
                submitAtBone(tree, key, hostPath, model, bone, poseStack, collector, lightCoords, depth, aimProgress,
                        flashes, weaponState);
            }
            if (!flashes.isEmpty()) {
                // A muzzle device may claim the weapon's flash for one of its own bones. The pose stack is exactly the one
                // this bone's geometry was drawn with - the mount, the connector alignment and every authored transform
                // above it - so the quad lands on the attachment's muzzle and nothing is drawn by the weapon's walk.
                for (MuzzleFlashDraw flash : flashes) {
                    if (flash.matches(hostPath, bone.name())) {
                        flash.submit(bone, poseStack, collector);
                    }
                }
            }
            for (ModelBone child : bone.children()) {
                submitBone(child, overlays, overlayKey, renderType, ringPlan, ringCollector, tree, key, hostPath, model,
                        poseStack, collector, lightCoords, depth, aimProgress, lensOverlay, ring, flashes, hidden,
                        weaponState);
            }
        } finally {
            poseStack.popPose();
        }
    }

    /**
     * One declared overlay and the texture it resolved to.
     *
     * @param feature the parsed feature
     * @param texture the uploaded texture, or {@code null} when the pack does not provide it
     */
    private record ResolvedOverlay(BoneOverlayFeature feature, Identifier texture) {
    }

    /**
     * The overlays of one attachment together with the bones they use as reference.
     *
     * @param entries        one entry per declared overlay, in declaration order
     * @param referenceBones the bones whose ordinary geometry those overlays replace
     */
    private record ResolvedOverlays(List<ResolvedOverlay> entries, Set<String> referenceBones) {

        /** An attachment with no overlay: nothing to draw and no bone to hide. */
        private static final ResolvedOverlays NONE = new ResolvedOverlays(List.of(), Set.of());
    }

    /**
     * @param definition an attachment definition
     * @return its {@code scope_view} feature, or {@code null} when it is not an optic
     */
    private static ScopeViewFeature scopeViewOf(AttachmentDefinition definition) {
        for (BoneOverlayFeature overlay : definition.overlays()) {
            if (overlay instanceof ScopeViewFeature candidate) {
                return candidate;
            }
        }
        return null;
    }

    /**
     * @param definition an attachment definition
     * @return its {@code model_part_visibility} feature, or {@code null} when it declares none
     */
    private static ModelPartVisibilityFeature modelPartVisibility(AttachmentDefinition definition) {
        return definition.feature(ModelPartVisibilityFeature.class);
    }

    /**
     * @param path a slot path
     * @return its last segment, i.e. the slot of the host connector
     */
    private static String slotNameOf(String path) {
        if (path == null || path.isEmpty()) {
            return "";
        }
        int separator = path.lastIndexOf(AttachmentInstall.SEPARATOR);
        return separator < 0 ? path : path.substring(separator + 1);
    }

    /**
     * @param key     a stable key for the diagnostic
     * @param message the message
     */
    private static void reportOnce(String key, String message) {
        if (REPORTED.add(key)) {
            Constants.LOG.warn("[ARG] {}", message);
        }
    }

    /** Drops the attachment render caches; called from {@code WeaponRenderer.invalidateCaches()}. */
    public static void invalidate() {
        AttachmentRenderTypes.invalidate();
        AttachmentTextures.invalidate();
        BoneOverlayRenderer.invalidate();
        ScopeRenderPipelines.invalidate();
        ScopeLens.invalidate();
        AttachmentPreview.clear();
        com.arg_studios.arg_weaponry.attachment.client.render.AttachmentViewAnchors.invalidate();
        ConnectorCatalog.instance().clear();
        com.arg_studios.arg_weaponry.attachment.connector.AttachmentConnectors.clear();
        com.arg_studios.arg_weaponry.attachment.networking.AttachmentHosts.clear();
        REPORTED.clear();
        com.arg_studios.arg_weaponry.attachment.weapon.AttachmentDefaults.invalidate();
        com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentIconCache.invalidate();
        ForegroundRingState.clear();
        ForegroundRingPass.invalidate();
    }

    /**
     * Drops the state that depends on one weapon's installed tree, without touching any content cache.
     *
     * <p>Called when the server answers an attachment request: the authoritative tree has changed, so a preview ghost of
     * the previous configuration must not keep drawing (a removed optic whose ghost was shown would otherwise stay
     * visible), and a cached aiming anchor of the previous optic must not survive the change. Nothing parsed from the
     * content packs is re-read, so this is cheap enough to run on every accepted install or removal.</p>
     */
    public static void onInstalledTreeChanged() {
        AttachmentPreview.clear();
        com.arg_studios.arg_weaponry.attachment.client.render.AttachmentViewAnchors.invalidate();
        // A removed or replaced optic must not leave a foreground ring in the ledger: nothing is pending, but the report and
        // the frame counts describe an optic that is no longer installed.
        ForegroundRingState.clear();
    }
}

