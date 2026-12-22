package com.arg_studios.arg_weaponry.client.render;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.client.animation.WeaponViewControllers;
import com.arg_studios.arg_weaponry.client.audio.WeaponReloadSounds;
import com.arg_studios.arg_weaponry.client.display.WeaponDisplay;
import com.arg_studios.arg_weaponry.client.model.AmmunitionItemModels;
import com.arg_studios.arg_weaponry.client.model.WeaponItemModels;
import com.arg_studios.arg_weaponry.client.model.WeaponStaticItemModel;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.features.magazine_override.MagazineBones;
import com.arg_studios.arg_weaponry.features.magazine_override.MagazineOverrideResolver;
import com.arg_studios.arg_weaponry.features.model_part_visibility.GunLiveState;
import com.arg_studios.arg_weaponry.features.model_part_visibility.HiddenBones;
import com.arg_studios.arg_weaponry.features.model_part_visibility.ModelPartVisibilityParser;
import com.arg_studios.arg_weaponry.features.model_part_visibility.ModelPartVisibilityResolver;
import com.arg_studios.arg_weaponry.features.model_part_visibility.RenderState;
import com.arg_studios.arg_weaponry.item.WeaponItem;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.arg_studios.arg_weaponry.weapon.animation.ReusableAnimations;
import com.arg_studios.arg_weaponry.weapon.animation.SampledBone;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponAnimationCache;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import com.arg_studios.arg_weaponry.weapon.model.BoneMesh;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.ModelBoneNames;
import com.arg_studios.arg_weaponry.weapon.model.ModelBoneNames.ArmSide;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import com.arg_studios.arg_weaponry.weapon.muzzle.MuzzleFlashSpriteSheet;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;


public final class WeaponRenderer {

    /**
     * Whether cube geometry is drawn.
     *
     * <p>It is: cube-only bones are ordinary model geometry and must not disappear just because the model
     * also contains {@code poly_mesh} parts. Arm rig bones are the single exception and are handled by
     * {@link PlayerArmRig}, not by this switch.</p>
     */
    public static final boolean DRAW_CUBE_GEOMETRY = true;

    /** Packed light for a fully lit vertex, used by the emissive flash geometry. */
    private static final int FULL_BRIGHT = 0xF000F0;

    private static boolean loggedFirstDraw;

    /** Arm-scale diagnostics already printed, keyed by {@code animation#bone}, so the log cannot flood. */
    private static final Set<String> reportedArmScales = ConcurrentHashMap.newKeySet();

    private WeaponRenderer() {
    }

    /**
     * Submits the first-person geometry of a weapon without animation.
     *
     * @param item        the weapon item being held
     * @param poseStack   the camera-space pose stack
     * @param collector   the submit node collector of the first-person pass
     * @param lightCoords the packed light coordinates of the player
     * @return {@code true} when geometry was submitted
     */
    public static boolean submitFirstPerson(WeaponItem item, PoseStack poseStack, SubmitNodeCollector collector,
                                            int lightCoords) {
        return submitFirstPerson(item, poseStack, collector, lightCoords, null);
    }

    /**
     * Submits the first-person geometry of a weapon with an optional animated pose.
     *
     * <p>Called from the first-person renderer hook with the pose stack in camera space. When the model,
     * texture or display configuration cannot be resolved, nothing is drawn; the reason has already been
     * reported as a diagnostic.</p>
     *
     * <p>A {@code null} pose renders the weapon statically. The pose is read-only here: nothing is written
     * back into the model, the display or the caches, so two draws with different poses cannot influence
     * each other.</p>
     *
     * @param item        the weapon item being held
     * @param poseStack   the camera-space pose stack
     * @param collector   the submit node collector of the first-person pass
     * @param lightCoords the packed light coordinates of the player
     * @param pose        the animation pose to apply, or {@code null} for static rendering
     * @return {@code true} when geometry was submitted
     */
    public static boolean submitFirstPerson(WeaponItem item, PoseStack poseStack, SubmitNodeCollector collector,
                                            int lightCoords, WeaponPose pose) {
        return submitFirstPerson(item, poseStack, collector, lightCoords, pose, null);
    }

    /**
     * Submits the first-person geometry of a weapon with an animated pose and the frame's arm rig.
     *
     * <p>Called from the first-person renderer hook with the pose stack in camera space and the arm rig resolved from
     * the frame's {@code AvatarRenderState}. When the model, texture or display configuration cannot be resolved,
     * nothing is drawn; the reason has already been reported as a diagnostic.</p>
     *
     * <p>A {@code null} pose renders the weapon statically, and a {@code null} rig means arm rig bones keep their
     * placeholder cubes hidden instead of drawing the player's arm - see {@link PlayerArmRig}. The pose is read-only
     * here: nothing is written back into the model, the display or the caches, so two draws with different poses
     * cannot influence each other.</p>
     *
     * @param item        the weapon item being held
     * @param poseStack   the camera-space pose stack
     * @param collector   the submit node collector of the first-person pass
     * @param lightCoords the packed light of the player
     * @param pose        the animation pose to apply, or {@code null} for static rendering
     * @param armRig      the frame's player-skin arm rig, or {@code null}
     * @return {@code true} when geometry was submitted
     */
    public static boolean submitFirstPerson(WeaponItem item, PoseStack poseStack, SubmitNodeCollector collector,
                                            int lightCoords, WeaponPose pose, PlayerArmRig.Rig armRig) {
        return submitFirstPerson(item, poseStack, collector, lightCoords, pose, armRig, null);
    }

    /**
     * Submits the first-person geometry with an explicit placement instead of the ordinary anchor.
     *
     * <p>Milestone 10S blends the {@code default_view} placement into the {@code aiming_view} placement while aiming, so the
     * renderer has to accept the resulting matrix rather than resolving the anchor itself. A {@code null} placement keeps
     * the established behaviour - the weapon's own {@code default_view} anchor - so every existing caller and every weapon
     * without an aiming bone is unaffected.</p>
     *
     * @param item        the weapon item being held
     * @param poseStack   the camera-space pose stack
     * @param collector   the submit node collector of the first-person pass
     * @param lightCoords the packed light of the player
     * @param pose        the animation pose to apply, or {@code null} for static rendering
     * @param armRig      the frame's player-skin arm rig, or {@code null}
     * @param placement   the placement to apply, or {@code null} for the weapon's {@code default_view} anchor
     * @return {@code true} when geometry was submitted
     */
    public static boolean submitFirstPerson(WeaponItem item, PoseStack poseStack, SubmitNodeCollector collector,
                                            int lightCoords, WeaponPose pose, PlayerArmRig.Rig armRig,
                                            org.joml.Matrix4f placement) {
        return submitFirstPerson(item, poseStack, collector, lightCoords, pose, armRig, placement, null);
    }

    /**
     * Submits the first-person geometry with an explicit placement and, optionally, the frame's muzzle flash.
     *
     * <p>The flashes are resolved by the caller from the hand that is being drawn ({@link MuzzleFlash#activeFor}), because
     * a weapon can be held in either hand and the renderer never inspects the player. An empty list is the ordinary case
     * of "no shot in the last few milliseconds" and changes nothing about the draw; several entries mean several shots
     * are still animating, and each is drawn with its own sprite.</p>
     *
     * @param item        the weapon item being held
     * @param poseStack   the camera-space pose stack
     * @param collector   the submit node collector of the pass
     * @param lightCoords the packed light of the player
     * @param pose        the animation pose to apply, or {@code null} for static rendering
     * @param armRig      the frame's player-skin arm rig, or {@code null}
     * @param placement   the placement to apply, or {@code null} for the weapon's {@code default_view} anchor
     * @param muzzleFlashes the flashes running on this hand, never {@code null} (empty when nothing is flashing)
     * @return {@code true} when geometry was submitted
     */
    public static boolean submitFirstPerson(WeaponItem item, PoseStack poseStack, SubmitNodeCollector collector,
                                            int lightCoords, WeaponPose pose, PlayerArmRig.Rig armRig,
                                            org.joml.Matrix4f placement, List<MuzzleFlash.Active> muzzleFlashes) {
        return submitFirstPerson(item, poseStack, collector, lightCoords, pose, armRig, placement, muzzleFlashes,
                com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree.EMPTY, 0.0F);
    }

    /**
     * Submits the first-person geometry together with the attachments installed on the weapon.
     *
     * <p>[Attachment hook] This is the only change the attachment subsystem asks of the weapon renderer: one extra
     * argument that carries the weapon's installed tree, so the hierarchy walk can hand the connector bones to
     * {@code AttachmentRenderer}. The attachments are drawn from inside that walk, under the pose this method already
     * built, which is why they inherit placement, aiming, recoil, sway and every animated bone transform without a
     * second renderer.</p>
     *
     * @param item          the weapon item being held
     * @param poseStack     the camera-space pose stack
     * @param collector     the submit node collector of the pass
     * @param lightCoords   the packed light of the player
     * @param pose          the animation pose to apply, or {@code null} for static rendering
     * @param armRig        the frame's player-skin arm rig, or {@code null}
     * @param placement     the placement to apply, or {@code null} for the weapon's {@code default_view} anchor
     * @param muzzleFlashes the flashes running on this hand, never {@code null} (empty when nothing is flashing)
     * @param attachments   the attachments installed on the stack being drawn, never {@code null}
     * @param scopeAimProgress the eased aim progress, used to fade the scope mask and drive the optical parallax
     * @return {@code true} when geometry was submitted
     */
    public static boolean submitFirstPerson(WeaponItem item, PoseStack poseStack, SubmitNodeCollector collector,
                                            int lightCoords, WeaponPose pose, PlayerArmRig.Rig armRig,
                                            org.joml.Matrix4f placement, List<MuzzleFlash.Active> muzzleFlashes,
                                            com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree attachments,
                                            float scopeAimProgress) {
        // A caller that does not know the stack's ammunition count (the recoil previewer draws a preview weapon) leaves
        // the count unknown, which makes an ammo_count visibility rule skip itself instead of guessing.
        return submitFirstPerson(item, poseStack, collector, lightCoords, pose, armRig, placement, muzzleFlashes,
                attachments, scopeAimProgress, RenderState.UNKNOWN_AMMO_COUNT);
    }

    /**
     * Submits the first-person geometry together with the attachments installed on the weapon and the weapon's
     * ammunition count.
     *
     * <p>The count is what a {@code model_part_visibility} rule conditioned on {@code ammoCount} reads - the same value
     * the animation conditions see, so "hide the ironsights while the magazine is empty" means the same thing to both.
     * It is read once per draw by the caller that owns the stack, never by the renderer, which has no player.</p>
     *
     * @param item             the weapon item being held
     * @param poseStack        the camera-space pose stack
     * @param collector        the frame's submit node collector
     * @param lightCoords      the packed light of the player
     * @param pose             the animation pose to apply, or {@code null} for static rendering
     * @param armRig           the frame's player-skin arm rig, or {@code null}
     * @param placement        the placement to apply, or {@code null} for the weapon's {@code default_view} anchor
     * @param muzzleFlashes    the flashes running on this hand, never {@code null}
     * @param attachments      the attachments installed on the stack being drawn, never {@code null}
     * @param scopeAimProgress the eased aim progress, used to fade the scope mask and drive the optical parallax
     * @param ammoCount        the stack's ammunition count, or {@link RenderState#UNKNOWN_AMMO_COUNT}
     * @return {@code true} when geometry was submitted
     */
    public static boolean submitFirstPerson(WeaponItem item, PoseStack poseStack, SubmitNodeCollector collector,
                                            int lightCoords, WeaponPose pose, PlayerArmRig.Rig armRig,
                                            org.joml.Matrix4f placement, List<MuzzleFlash.Active> muzzleFlashes,
                                            com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree attachments,
                                            float scopeAimProgress, int ammoCount) {
        return submitFirstPerson(item, poseStack, collector, lightCoords, pose, armRig, placement, muzzleFlashes,
                attachments, scopeAimProgress, ammoCount, GunLiveState.UNKNOWN);
    }

    /**
     * Submits the first-person geometry with the live gun state a {@code model_part_visibility} condition can read
     * (selected fire mode, held context, reload and aiming).
     *
     * @param liveState the live state of this draw, never {@code null} (use {@link GunLiveState#UNKNOWN})
     * @return {@code true} when geometry was submitted
     */
    public static boolean submitFirstPerson(WeaponItem item, PoseStack poseStack, SubmitNodeCollector collector,
                                            int lightCoords, WeaponPose pose, PlayerArmRig.Rig armRig,
                                            org.joml.Matrix4f placement, List<MuzzleFlash.Active> muzzleFlashes,
                                            com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree attachments,
                                            float scopeAimProgress, int ammoCount, GunLiveState liveState) {
        Resolved resolved = resolve(item);
        if (resolved == null) {
            return false;
        }
        WeaponModel model = resolved.model();
        Identifier texture = resolved.texture();

        // Development-only fixture: returns null unless -Darg_weaponry.dev_animation_pose=true and the
        // development weapons are enabled, so a normal client always takes the static path below.
        WeaponPose appliedPose = pose != null ? pose : DevelopmentAnimationPose.poseFor(item.pack(), resolved.display());

        Materials materials = materials(item, model, texture, muzzleFlashes, attachments, scopeAimProgress, ammoCount,
                liveState);


        poseStack.pushPose();
        try {
            poseStack.mulPose(placement != null ? placement
                    : ViewBoneTransform.placement(model, ModelBoneNames.DEFAULT_VIEW));
            for (ModelBone root : model.roots()) {
                submitBone(root, poseStack, collector, materials, lightCoords, appliedPose, armRig);
            }
        } finally {
            poseStack.popPose();
        }

        if (!loggedFirstDraw) {
            loggedFirstDraw = true;
            Vec3 anchor = ViewBoneTransform.anchorPivot(model, ModelBoneNames.DEFAULT_VIEW);
            Vec3 viewAnchor = ViewBoneTransform.toMinecraftSpace(anchor);
            Constants.LOG.info("[ARG] Rendering weapon '{}' in first person: {} bone(s), {} triangle(s), texture {}, "
                            + "anchor '{}' at bedrock ({}, {}, {}), minecraft/blockbench ({}, {}, {})",
                    item.definition().name(), model.bonesInOrder().size(), model.triangleCount(), texture,
                    ModelBoneNames.DEFAULT_VIEW, anchor.x(), anchor.y(), anchor.z(),
                    viewAnchor.x(), viewAnchor.y(), viewAnchor.z());
            logGeometrySummary(model);
        }
        return true;
    }

    /**
     * Answers whether {@link #submitFirstPerson} would draw something for a weapon.
     *
     * <p>The vanilla hand pass asks this before it decides to skip its own arm/item rendering for a
     * held weapon, so the decision cannot depend on state carried between two hooks: both sides resolve
     * the same three caches and therefore always agree. When this returns {@code false} the weapon is
     * not drawn by the mod and vanilla keeps rendering the item model as a visible placeholder.</p>
     *
     * @param item the weapon item being held
     * @return {@code true} when the display, model and texture all resolve
     */
    public static boolean isFirstPersonRenderable(WeaponItem item) {
        return resolve(item) != null;
    }

    /**
     * Resolves the display configuration, geometry and texture of one weapon.
     *
     * @param item the weapon item being held
     * @return the three resources, or {@code null} when any of them is missing
     */
    private static Resolved resolve(WeaponItem item) {
        WeaponDisplay display = WeaponDisplayCache.instance().get(item.pack(), item.definition()).orElse(null);
        if (display == null || !display.isRenderable()) {
            return null;
        }

        WeaponModel model = WeaponModelCache.instance().get(item.pack(), display.model());
        if (model == null) {
            return null;
        }

        Identifier texture = WeaponTextureCache.instance().get(item.pack(), display.texture());
        if (texture == null) {
            return null;
        }
        return new Resolved(display, model, texture);
    }

    /** The three resources one first-person draw needs, resolved together so the checks cannot diverge. */
    private record Resolved(WeaponDisplay display, WeaponModel model, Identifier texture) {
    }

    /**
     * Reports what one model contributes to the draw, once per model: cube triangles, polygon triangles and the
     * bones whose cubes were replaced by the player's own arm.
     *
     * <p>A hybrid model is expected to show both kinds; a model that reports zero cube triangles while declaring
     * cube bones, or zero polygon triangles while declaring {@code poly_mesh} data, is telling the log that a
     * geometry path is not reaching the renderer.</p>
     *
     * @param model the model being drawn
     */
    private static void logGeometrySummary(WeaponModel model) {
        int cubeTriangles = 0;
        int polygonTriangles = 0;
        List<String> armBones = new ArrayList<>();
        for (ModelBone bone : model.bonesInOrder()) {
            ArmSide side = ModelBoneNames.armSideOf(bone.name());
            boolean hasCubes = carriesCubeGeometry(bone);
            if (side != ArmSide.NONE && hasCubes) {
                armBones.add(bone.name() + "=" + side);
            }
            for (BoneMesh mesh : bone.meshes()) {
                if (mesh.source() == BoneMesh.Source.CUBE) {
                    cubeTriangles += mesh.triangleCount();
                } else {
                    polygonTriangles += mesh.triangleCount();
                }
            }
        }
        Constants.LOG.info("[ARG] Geometry of '{}': {} cube triangle(s), {} polygon triangle(s), {} arm bone(s) {}",
                model.id(), cubeTriangles, polygonTriangles, armBones.size(), armBones);
    }

    /**
     * Drops every renderer-related cache: parsed models, display configurations, uploaded textures and parsed
     * animation documents, and resets the development playback fixtures, the Animation Tester and the
     * gameplay view controllers.
     *
     * <p>This is the single client-side entry point for invalidation. Both loaders' resource-reload listeners
     * call it, so Fabric and NeoForge cannot drift apart on which caches a reload clears.</p>
     *
     * <p>Resetting the view controllers matters as much as clearing the animation cache: a controller keeps
     * the resolved {@code BedrockAnimation} it is playing, so without this it would keep sampling a document
     * from the previous resource generation. The next frame binds it again through the fresh cache.</p>
     */
    public static void invalidateCaches() {
        WeaponDisplayCache.instance().clear();
        WeaponModelCache.instance().clear();
        WeaponTextureCache.instance().clear();
        WeaponAnimationCache.instance().clear();
        ReusableAnimations.resetDiagnostics();
        // The static world render caches a bounding box per model and resolves the model and texture per frame, so it has to
        // forget the boxes together with the models they belong to.
        WeaponStaticRenderer.clearExtents();
        // [Attachment hook] The attachment subsystem re-reads pack files too (models, atlases, scope overlays), so it
        // forgets everything it resolved in this generation. One invalidation entry point, no second reload listener.
        com.arg_studios.arg_weaponry.attachment.client.render.AttachmentRenderer.invalidate();
        // A punch is silent when it works: state what every optic's lens resolved to, once per content generation, so a
        // missing aperture group or an unresolvable texture is a log line instead of an unexplained opaque scope.
        com.arg_studios.arg_weaponry.attachment.client.render.ScopeLens.diagnose();
        // The item-model selection and the per-context static draw report themselves once; a reload re-reads every pack, so the
        // decisions have to be reportable again.
        WeaponItemModels.clearLog();
        WeaponStaticItemModel.clearLog();
        com.arg_studios.arg_weaponry.client.model.AttachmentItemModels.invalidate();
        AmmunitionDisplayCache.instance().clear();
        // The weapon HUD reads its documents, textures and fonts from the same packs, so a reload has to re-read them too.
        com.arg_studios.arg_weaponry.client.hud.WeaponHudRenderer.invalidate();
        AmmunitionItemModels.clearLog();
        WeaponReloadSounds.reset();
        PlayerArmModels.invalidate();
        com.arg_studios.arg_weaponry.client.camera.FirstPersonCamera.reset();
        DevelopmentAnimationPose.reset();
        DevelopmentAnimationPlayback.reset();
        WeaponViewControllers.instance().reset();
        PlayerArmRig.resetDiagnostics();
        reportedArmScales.clear();
        // Glowing bone selections are a function of the parsed model and of the definition, so a reload that re-reads a
        // pack has to drop them together with the models they were resolved from. The flash render types are bound to the
        // uploaded sprite sheets, which are re-created by the same reload.
        GlowingWeaponParts.invalidate();
        // [model_part_visibility] The compiled bone-visibility rules are a function of the parsed definition and of the
        // model they were compiled against, so a reload that re-reads a pack has to drop them with the models.
        ModelPartVisibilityResolver.invalidate();
        // [magazine_override] The compiled magazine-bone swap is a function of the same definition and model, so it is
        // dropped with the rest of the render caches.
        MagazineBones.invalidate();
        MuzzleFlash.invalidate();
        // Glow and flash pipelines are bound to the uploaded textures, which are re-created by the same reload; dropping
        // them keeps one render type per texture instead of one per texture version.
        WeaponRenderTypes.invalidate();
        // Bullet-hole decals resolve their texture through the resource manager and cache one render type per texture;
        // both must be dropped when the packs behind them are re-read.
        com.arg_studios.arg_weaponry.client.bulletholes.BulletHoleClient.onResourceReload();
        // Bullet trails resolve their texture the same way and cache one render type per texture.
        com.arg_studios.arg_weaponry.client.bullettrails.BulletTrails.onResourceReload();
        // The dynamic crosshair resolves one texture per weapon through the resource manager; a resource pack can add or
        // remove those textures, so the resolved identifiers are dropped with the rest.
        com.arg_studios.arg_weaponry.client.crosshair.DynamicCrosshairRenderer.invalidate();
        Constants.LOG.info("[ARG] Weapon render caches invalidated; content-pack resources are re-read on next use");
    }

    /**
     * Chooses the pipeline for weapon geometry.
     *
     * <p>Content-pack weapon textures are UV atlases with alpha padding: the M100 DMR's 512x512 PNG
     * is 79% fully transparent, and the unused area is black. {@code entitySolid} ignores alpha and
     * therefore painted that padding black onto the model, so the geometry uses the cutout family, which
     * discards those fragments.</p>
     *
     * <p><strong>Culling is off.</strong> Milestone 10M used {@code entityCutoutCull} on the assumption that
     * the mesh was closed and consistently wound. The shipped M100 DMR is neither: its polygons are an open
     * surface soup exported by a mesh generator, and 3018 of its 4501 polygons are wound <em>against</em> the
     * normals they carry (1483 agree). The parser reorders each triangle to agree with the shading normal it
     * derives from those authored normals, so with back-face culling a polygon whose authored normal points
     * the other way is thrown away and its surface simply disappears - which is what "missing or incomplete
     * texture" on the weapon looked like. The reference implementation makes the same choice: TaCZ renders its
     * {@code PolyMesh} through {@code RenderTypes.entityCutout}, without culling.</p>
     *
     * <p>What the pipeline does with the vertex data, from {@code RenderPipelines.ENTITY_CUTOUT} and
     * {@code core/entity.vsh} in this Minecraft version:</p>
     * <ul>
     *   <li>it binds the lightmap ({@code useLightmap()}) and the overlay texture, so the packed block and
     *       sky light this renderer supplies is sampled rather than ignored;</li>
     *   <li>it defines {@code ALPHA_CUTOUT} 0.1, which performs the cutout;</li>
     *   <li>it defines neither {@code NO_CARDINAL_LIGHTING} nor {@code PER_FACE_LIGHTING}, so the shader
     *       takes the default branch {@code vertexColor = minecraft_mix_light(Light0, Light1, Normal,
     *       Color)}: the supplied normal really does drive directional lighting, with vanilla's 0.4
     *       ambient and 0.6 directional split. Nothing unlit is being used;</li>
     *   <li>its primitive topology is {@code QUADS}, not triangles - see {@link MeshVertexWriter};</li>
     *   <li>the {@code NORMAL} vertex element is part of {@code DefaultVertexFormat.ENTITY}, and
     *       {@code VertexConsumer#setNormal(PoseStack.Pose, ...)} transforms it by the pose's normal matrix
     *       once (normalising it when the pose is not known to be orthonormal), so bone rotations tilt the
     *       lighting correctly and the uniform weapon scale does not change its magnitude.</li>
     * </ul>
     */
    private static RenderType renderTypeFor(Identifier texture) {
        return RenderTypes.entityCutout(texture);
    }

    /**
     * Submits a weapon as a <strong>static</strong> model: the authored geometry and texture, at the current pose stack, with no
     * animation, no first-person arms and no view anchor.
     *
     * <p>This is the world-space half of the renderer. The first-person pass places the model with
     * {@code ViewBoneTransform.placement(...)} and draws the player's own arms at the rig bones; a weapon seen in another
     * player's hand, on the ground, in an item frame or on a shelf must show the gun and nothing else, so this method</p>
     * <ul>
     *   <li>applies <em>no</em> placement - the caller decides where the item is, because that is a display-context transform
     *   that comes from the weapon's own {@code display_views};</li>
     *   <li>uses the authored transform of every bone ({@code pose == null}), so no animation channel is applied in world
     *   space;</li>
     *   <li>skips every arm-rig bone entirely instead of drawing the player's skin arm, which is what "only the 3D gun
     *   model" means.</li>
     * </ul>
     *
     * @param item        the weapon item being drawn
     * @param poseStack   the pose stack of the item, already transformed for the display context
     * @param collector   the submit node collector of the pass
     * @param lightCoords the packed light at the item
     * @return {@code true} when geometry was submitted
     */
    public static boolean submitStatic(WeaponItem item, PoseStack poseStack, SubmitNodeCollector collector,
                                       int lightCoords) {
        return submitStatic(item, poseStack, collector, lightCoords,
                com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree.EMPTY);
    }

    /**
     * Submits a weapon as a static model together with whatever is installed on it.
     *
     * <p>The attachment tree is passed in rather than read from any client-side cache: the caller that owns the
     * {@code ItemStack} - the item model, which receives the stack from vanilla - supplies the state that belongs to
     * <em>that</em> stack. A weapon on the ground, in another player's hand or in an item frame therefore shows exactly its
     * own attachments, and no state has to be guessed from whatever the local player is holding.</p>
     *
     * @param item        the weapon item being drawn
     * @param poseStack   the pose stack of the item, already transformed for the display context
     * @param collector   the submit node collector of the pass
     * @param lightCoords the packed light at the item
     * @param attachments the attachments installed on this stack
     * @return {@code true} when geometry was submitted
     */
    public static boolean submitStatic(WeaponItem item, PoseStack poseStack, SubmitNodeCollector collector,
                                       int lightCoords,
                                       com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree attachments) {
        return submitStatic(item, poseStack, collector, lightCoords, attachments, RenderState.UNKNOWN_AMMO_COUNT);
    }

    /**
     * Submits a weapon as a static model together with its attachments and the stack's ammunition count.
     *
     * <p>The count is read by the caller that owns the {@link net.minecraft.world.item.ItemStack} - the item model in
     * practice - so a weapon lying on the ground, sitting in an item frame or on a shelf shows exactly the geometry its
     * own magazine state calls for, and no state has to be guessed from whatever the local player is holding.</p>
     *
     * @param item        the weapon item being drawn
     * @param poseStack   the pose stack of the item, already transformed for the display context
     * @param collector   the submit node collector of the pass
     * @param lightCoords the packed light at the item
     * @param attachments the attachments installed on this stack
     * @param ammoCount   the stack's ammunition count, or {@link RenderState#UNKNOWN_AMMO_COUNT}
     * @return {@code true} when geometry was submitted
     */
    public static boolean submitStatic(WeaponItem item, PoseStack poseStack, SubmitNodeCollector collector,
                                       int lightCoords,
                                       com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree attachments,
                                       int ammoCount) {
        return submitStatic(item, poseStack, collector, lightCoords, attachments, ammoCount, GunLiveState.UNKNOWN);
    }

    /**
     * Submits a weapon as a static model with its attachments, ammunition count and live gun state.
     *
     * @param liveState the live state this display context knows, never {@code null}
     * @return {@code true} when geometry was submitted
     */
    public static boolean submitStatic(WeaponItem item, PoseStack poseStack, SubmitNodeCollector collector,
                                       int lightCoords,
                                       com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree attachments,
                                       int ammoCount, GunLiveState liveState) {
        Resolved resolved = resolve(item);
        if (resolved == null) {
            return false;
        }
        // Glowing parts are part of the weapon, not of the first-person view, so the static draw uses the same
        // materials. A flash is deliberately absent: it belongs to a shot, and a shot only happens in first person.
        Materials materials = materials(item, resolved.model(), resolved.texture(), null, attachments, 0.0F, ammoCount,
                liveState);
        boolean submitted = false;
        // [render_optimization] With the experimental GPU path on, the whole static weapon is drawn as one baked buffer
        // shared by every identical copy in the world; otherwise this batch does nothing. The loop itself is unchanged.
        try (var batch = com.arg_studios.arg_weaponry.optimization.RenderOptimization.batchStaticWeapon(poseStack,
                collector)) {
            for (ModelBone root : resolved.model().roots()) {
                submitted |= submitStaticBone(root, poseStack, collector, materials, lightCoords);
            }
        }
        return submitted;
    }

    /**
     * Submits one bone and its children statically, skipping the arm rig.
     *
     * @return whether any geometry was submitted
     */
    private static boolean submitStaticBone(ModelBone bone, PoseStack poseStack, SubmitNodeCollector collector,
                                            Materials materials, int lightCoords) {
        boolean submitted = false;
        poseStack.pushPose();
        try {
            // The authored transform only: a world-space weapon carries no pose.
            AnimatedBoneTransform.apply(poseStack, bone, null);
            // [model_part_visibility] A bone the weapon's own feature hides is not submitted with its children; the
            // attachments mounted on a hidden connector are part of that subtree and stay hidden with it.
            if (materials.isHidden(bone.name())) {
                return false;
            }
            if (ModelBoneNames.armSideOf(bone.name()) == ArmSide.NONE) {
                submitted = submitMeshes(bone, poseStack, collector, materials, lightCoords);
            }
            // A dropped, shelved or third-person weapon carries its attachments exactly like a held one: the same hook, in
            // the bone's own frame, so the connectors and the alignment matrix do the work and nothing is duplicated here.
            com.arg_studios.arg_weaponry.attachment.client.render.AttachmentRenderer.submitAtBone(
                    materials.attachments(),
                    com.arg_studios.arg_weaponry.attachment.client.render.AttachmentRenderer.weaponKey(materials.item()),
                    "", materials.model(), bone, poseStack, collector, lightCoords, 0,
                    materials.scopeAimProgress(), materials.flashes(), materials.renderState());
            for (ModelBone child : bone.children()) {
                submitted |= submitStaticBone(child, poseStack, collector, materials, lightCoords);
            }
        } finally {
            poseStack.popPose();
        }
        return submitted;
    }

    /** Submits one bone and, recursively, its children. */
    private static void submitBone(ModelBone bone, PoseStack poseStack, SubmitNodeCollector collector,
                                   Materials materials, int lightCoords, WeaponPose pose,
                                   PlayerArmRig.Rig armRig) {
        poseStack.pushPose();
        try {
            SampledBone animated = AnimatedBoneTransform.poseFor(bone, pose);
            AnimatedBoneTransform.apply(poseStack, bone, animated);
            // [model_part_visibility] A bone the weapon's own feature hides is not submitted with its children. The
            // flash and the attachments mounted on a hidden connector belong to that subtree and stay hidden with it.
            if (materials.isHidden(bone.name())) {
                return;
            }
            // One set lookup per bone decides the pipeline: the glowing bone set is the whole descendant closure of the
            // configured parents, so no recursion happens here and every mesh of a glowing bone - cube, poly_mesh or
            // several of either - is drawn with the emissive pipeline.
            RenderType renderType = materials.renderTypeFor(bone.name());
            ArmSide armSide = ModelBoneNames.armSideOf(bone.name());
            boolean armPlaceholder = armSide != ArmSide.NONE && carriesCubeGeometry(bone);
            if (armPlaceholder) {
                reportArmScale(pose, bone, animated);
                // The cubes of this bone are the player's arm, drawn from the skin instead of the weapon atlas.
                // They are never drawn with the weapon texture and never duplicated: exactly one arm is submitted,
                // and a failure to submit is reported once by PlayerArmRig itself. The bone keeps its transform - including
                // every authored position, rotation and scale channel - so the arm follows the pose of this rig reference
                // exactly as Blockbench previews it, and the arm is positioned against this bone's own cube geometry by
                // ArmPlacement. A clip's authored arm stretch is an intended part of the pose, not a proxy for the weapon.
                PlayerArmRig.submit(armRig, armSide, bone, poseStack, collector, lightCoords);
            } else {
                submitMeshes(bone, poseStack, collector, materials, lightCoords);
            }
            if (!materials.flashes().isEmpty()) {
                for (MuzzleFlashDraw flash : materials.flashes()) {
                    // Only the draws the weapon's own hierarchy owns: an attachment's flash is drawn by the attachment walk,
                    // in the attachment bone's frame, so a weapon bone of the same name can never draw a second one.
                    if (flash.matches("", bone.name())) {
                        flash.submit(bone, poseStack, collector);
                    }
                }
            }
            // [Attachment hook] Whatever is installed on this connector bone is submitted here, inside the bone's own
            // frame, so it inherits the whole weapon transform chain. A bone that is not a connector, or a weapon with
            // nothing installed, returns immediately.
            com.arg_studios.arg_weaponry.attachment.client.render.AttachmentRenderer.submitAtBone(
                    materials.attachments(),
                    com.arg_studios.arg_weaponry.attachment.client.render.AttachmentRenderer.weaponKey(materials.item()),
                    "", materials.model(), bone, poseStack, collector, lightCoords, 0,
                    materials.scopeAimProgress(), materials.flashes(), materials.renderState());
            for (ModelBone child : bone.children()) {
                submitBone(child, poseStack, collector, materials, lightCoords, pose, armRig);
            }
        } finally {
            poseStack.popPose();
        }
    }

    /**
     * Reports, once per animation and bone, that an animation scales one of the player's arm rig bones.
     *
     * <p>The arm rig bone carries a {@code 4x12x4} cube that stands for the player's arm, and the skin arm is drawn at that
     * bone, mapped onto the cube. A {@code scale} channel authored on such a bone therefore stretches the drawn arm, which is
     * a deliberate authoring feature: Blockbench previews it, the composition preserves it, and this log only names the clip
     * and the bone so an unexpected stretch can be traced to its clip.</p>
     *
     * @param pose     the pose being drawn, may be {@code null}
     * @param bone     the arm rig bone
     * @param animated its animated channels, may be {@code null}
     */
    private static void reportArmScale(WeaponPose pose, ModelBone bone, SampledBone animated) {
        if (animated == null || animated.scale() == null) {
            return;
        }
        String animation = pose == null ? "" : pose.animationName();
        if (!reportedArmScales.add(animation + "#" + bone.name())) {
            return;
        }
        Constants.LOG.info("[ARG] The animation '{}' scales the arm rig bone '{}' to ({}, {}, {}); the authored arm scale is "
                        + "applied to the drawn player arm",
                animation, bone.name(), animated.scale().x(), animated.scale().y(), animated.scale().z());
    }

    /**
     * @param bone a bone of the model
     * @return {@code true} when the bone carries at least one cube mesh
     */
    private static boolean carriesCubeGeometry(ModelBone bone) {
        for (BoneMesh mesh : bone.meshes()) {
            if (mesh.source() == BoneMesh.Source.CUBE) {
                return true;
            }
        }
        return false;
    }

    /**
     * Builds the pipelines and the flash of one draw call.
     *
     * <p>The glowing selection is resolved and remembered by {@link GlowingWeaponParts} - once per weapon and model, not
     * per frame - and the pipelines are vanilla ones, so nothing here creates a shader, a pass or a buffer of its own.</p>
     *
     * @param item        the weapon being drawn
     * @param model       its parsed model
     * @param texture     the weapon atlas
     * @param muzzleFlashes the flashes running on this hand, never {@code null}
     * @return the materials of this draw
     */
    private static Materials materials(WeaponItem item, WeaponModel model, Identifier texture,
                                       List<MuzzleFlash.Active> muzzleFlashes,
                                       com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree attachments,
                                       float scopeAimProgress, int ammoCount, GunLiveState liveState) {
        Set<String> glowingBones = GlowingWeaponParts.bonesOf(item.pack(), item.definition(), model);
        RenderType glow = glowingBones.isEmpty() ? null : glowRenderType(texture);
        com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree tree = attachments == null
                ? com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree.EMPTY : attachments;
        // [model_part_visibility] The state of this draw, built once: the gun's fitted attachments, the tag groups they
        // declare and its ammunition count. The bone walk below only asks the resolved set, so a frame never reads a
        // stack, a definition or a string per bone. The customization screen's previewed attachment is part of that
        // configuration too: the attachment walk draws it exactly like a fitted one, so the gun must hide for it as well.
        RenderState renderState = com.arg_studios.arg_weaponry.features.model_part_visibility.RenderStates
                .ofGun(tree, com.arg_studios.arg_weaponry.attachment.client.AttachmentPreview
                        .ghostOf(com.arg_studios.arg_weaponry.attachment.client.render.AttachmentRenderer
                                .weaponKey(item)), ammoCount)
                .withLive(liveState);
        ModelPartVisibilityResolver visibility = visibility(item, model);
        // [magazine_override] Every magazine bone except the one the fitted magazine selects is hidden; the gun's own
        // model_part_visibility rules are combined with that answer and hiding wins, so no bone either feature hides can
        // be drawn again. Both answers are cached (per weapon and model, and per fitted configuration), so a frame pays
        // two cached lookups and the bone loop pays the set lookups it already paid.
        HiddenBones magazineHidden = magazineBones(item, model)
                .resolve(renderState.attachmentIds(), renderState.attachmentGroups());
        return new Materials(renderTypeFor(texture), glow, glowingBones, flashDraws(item, muzzleFlashes), item, model,
                tree, Float.isFinite(scopeAimProgress) ? scopeAimProgress : 0.0F,
                HiddenBones.combine(visibility.resolve(renderState), magazineHidden), renderState);
    }

    /**
     * Resolves the bones the gun's own model hides.
     *
     * <p>The rules are the weapon's {@code advanced_features → model_part_visibility} entry, compiled once per weapon
     * and model by {@link ModelPartVisibilityResolver} and remembered until the next content reload. A weapon that does
     * not declare the feature - every weapon written before it existed - gets the empty resolver, so nothing about its
     * draw changes.</p>
     *
     * <p>A gun is never drawn as part of another gun's attachment stack, so the parser has already dropped any
     * {@code is_attached_to_the_weapon} rule with a warning. Every other condition is evaluated against the state built
     * from this stack: the gun's own fitted attachments, their tag groups and its ammunition count.</p>
     *
     * @param item  the weapon being drawn
     * @param model its parsed model
     * @return the resolver of this draw, never {@code null}
     */
    private static ModelPartVisibilityResolver visibility(WeaponItem item, WeaponModel model) {
        WeaponDefinition definition = item.definition();
        if (definition == null || definition.source() == null) {
            return ModelPartVisibilityResolver.none();
        }
        String identity = definition.authoritativeId() == null ? definition.fileIdentity().asString()
                : definition.authoritativeId().asString();
        return ModelPartVisibilityResolver.of("weapon|" + identity, model,
                // The definition parser has already reported this entry's problems at load time; this read is silent,
                // and it happens at most once per weapon and model.
                () -> ModelPartVisibilityParser.gunFromDocument(definition.source(), item.packId(), identity,
                        new ValidationReport()));
    }

    /**
     * Resolves the magazine bone swap of one weapon and model.
     *
     * <p>The feature is compiled against the model once per weapon and model - that is where a {@code magazine_bones} or
     * {@code show_bone} the geometry does not contain is reported, once - and the answer for a fitted configuration is
     * cached per visible bone, so redrawing the same magazine allocates nothing. A weapon that does not declare the
     * feature gets {@link MagazineBones#NONE}.</p>
     *
     * @param item  the weapon being drawn
     * @param model its parsed model
     * @return the resolver of this draw, never {@code null}
     */
    private static MagazineBones magazineBones(WeaponItem item, WeaponModel model) {
        WeaponDefinition definition = item.definition();
        if (definition == null) {
            return MagazineBones.NONE;
        }
        String identity = definition.authoritativeId() == null ? definition.fileIdentity().asString()
                : definition.authoritativeId().asString();
        return MagazineBones.of("weapon|" + identity, model, () -> MagazineOverrideResolver.featureOf(definition));
    }

    /**
     * Resolves the frame of the muzzle flash this draw shows.
     *
     * <p>The frame is derived from the image the texture cache actually uploaded, so the sprite-sheet layout is never
     * assumed: {@link MuzzleFlashSpriteSheet} derives the frame count from the pixel size, and once the animation is over
     * nothing is returned and the flash simply stops.</p>
     *
     * <p>Every flash still running on the hand becomes one quad, each with the sprite its own seed selects, so two
     * shots in flight draw two independent flashes instead of one restarted animation.</p>
     *
     * @param item    the weapon being drawn
     * @param actives the flashes running on this hand, never {@code null}
     * @return the quads to draw, empty when there is nothing to draw
     */
    private static List<MuzzleFlashDraw> flashDraws(WeaponItem item, List<MuzzleFlash.Active> actives) {
        if (actives == null || actives.isEmpty()) {
            return List.of();
        }
        List<MuzzleFlashDraw> draws = new ArrayList<>(actives.size());
        for (MuzzleFlash.Active active : actives) {
            MuzzleFlashDraw draw = flashDraw(item, active);
            if (draw != null) {
                draws.add(draw);
            }
        }
        return draws.isEmpty() ? List.of() : draws;
    }

    /**
     * Resolves the quad of one running flash.
     *
     * @param item   the weapon being drawn
     * @param active the running flash
     * @return the quad to draw, or {@code null} when its animation is over
     */
    private static MuzzleFlashDraw flashDraw(WeaponItem item, MuzzleFlash.Active active) {
        if (active == null) {
            return null;
        }
        WeaponDefinition.MuzzleFlash configuration = item.definition().muzzleFlash();
        if (configuration == null || !configuration.isUsable()) {
            return null;
        }
        WeaponTextureCache.Uploaded sheet =
                WeaponTextureCache.instance().getUploaded(item.pack(), configuration.texture());
        if (sheet == null) {
            // The texture cache has already reported the missing or unreadable sheet once.
            return null;
        }
        // A declared grid wins: the sheet layout and its frame rate are what the pack says they are. Only a pack that
        // declares no grid falls back to deriving a horizontal strip from the uploaded texture's pixel size.
        // The authored duration, when there is one, decides how long the flash stays visible; the frame rate only
        // decides how fast the sprite advances. No duration means "the animation's own frames decide", as before.
        WeaponDefinition.MuzzleFlash.Sprites declared = configuration.sprites();
        double durationSeconds = configuration.durationSeconds();
        MuzzleFlashSpriteSheet.Frame frame = declared != null
                ? MuzzleFlashSpriteSheet.frameAt(active.elapsedSeconds(), declared, active.seed(), durationSeconds)
                : MuzzleFlashSpriteSheet.frameAt(active.elapsedSeconds(),
                        MuzzleFlashSpriteSheet.frameCount(sheet.width(), sheet.height()), durationSeconds);
        if (frame == null) {
            return null;
        }
        return new MuzzleFlashDraw(active.path(), active.bone(), frame, flashRenderType(sheet.texture()),
                (float) configuration.size());
    }

    /**
     * Chooses the pipeline for glowing geometry.
     *
     * <p>The pipeline itself, its emissive behaviour and the deliberate absence of any OpenGL call live in
     * {@link WeaponRenderTypes#glowing}, which also memoizes it per texture and degrades gracefully when a rendering mod
     * makes the emissive type unavailable. This method exists so the renderer has one named decision point.</p>
     *
     * @param texture the weapon atlas
     * @return the pipeline for glowing bones
     */
    private static RenderType glowRenderType(Identifier texture) {
        return WeaponRenderTypes.glowing(texture);
    }

    /**
     * Returns the additive emissive pipeline of one flash sprite sheet.
     *
     * <p>{@link WeaponRenderTypes#muzzleFlash} owns the pipeline choice, its per-sheet memoization and its graceful
     * degradation, so the renderer never builds a render type of its own.</p>
     *
     * @param texture the uploaded sprite sheet
     * @return the render type for the flash quad
     */
    private static RenderType flashRenderType(Identifier texture) {
        return WeaponRenderTypes.muzzleFlash(texture);
    }

    private record Materials(RenderType body, RenderType glow, Set<String> glowingBones, List<MuzzleFlashDraw> flashes,
                             WeaponItem item, WeaponModel model,
                             com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree attachments,
                             float scopeAimProgress, HiddenBones hidden, RenderState renderState) {

        /**
         * @param boneName a bone of the model
         * @return the pipeline that bone's geometry must be drawn with
         */
        RenderType renderTypeFor(String boneName) {
            return glow != null && glowingBones.contains(boneName) ? glow : body;
        }

        /**
         * @param boneName a bone of the model
         * @return whether this feature hides that bone - and with it every child bone - in this draw
         */
        boolean isHidden(String boneName) {
            // Resolved once for the whole draw, from the gun's own fitted attachments and ammunition count, so this is one
            // set lookup per bone and nothing else.
            return hidden.contains(boneName);
        }
    }


    private static boolean submitMeshes(ModelBone bone, PoseStack poseStack, SubmitNodeCollector collector,
                                        Materials materials, int lightCoords) {
        if (bone.meshes().isEmpty()) {
            return false;
        }
        RenderType renderType = materials.renderTypeFor(bone.name());
        boolean submitted = false;
        for (BoneMesh mesh : bone.meshes()) {
            submitted |= switch (mesh.source()) {
                case CUBE -> DRAW_CUBE_GEOMETRY
                        && BedrockCubeRenderer.submit(mesh, poseStack, collector, renderType, lightCoords);
                case POLY_MESH -> PolyMeshRenderer.submit(mesh, poseStack, collector, renderType, lightCoords);
            };
        }
        return submitted;
    }
}
