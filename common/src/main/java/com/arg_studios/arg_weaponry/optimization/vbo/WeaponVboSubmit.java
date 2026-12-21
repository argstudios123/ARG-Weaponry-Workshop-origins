package com.arg_studios.arg_weaponry.optimization.vbo;

import com.mojang.renderpearl.api.vertex.VertexFormat;
import org.jetbrains.annotations.Nullable;
import com.arg_studios.arg_weaponry.weapon.model.BoneMesh;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.renderer.feature.FeatureRendererType;
import net.minecraft.client.renderer.feature.submit.SubmitNode;
import net.minecraft.client.renderer.rendertype.RenderType;

/**
 * One mesh to draw from the GPU this frame.
 *
 * <p>One mesh, or one baked weapon (see {@link StaticWeaponBatch}). Submitted into the opaque ({@code solid}) phase, exactly where vanilla puts the same mesh's custom geometry, and drawn by
 * {@link WeaponVboFeatureRenderer}.</p>
 *
 * @param pose        a copy of the bone's pose (for a baked weapon: the weapon's own pose), as vanilla's custom-geometry
 *                    submit keeps it
 * @param renderType  the render type the mesh was submitted with; its textures and scissor are used as they are
 * @param pipeline    the GPU twin of that render type's pipeline
 * @param mesh        the mesh, held strongly so its GPU copy cannot be released before this frame is drawn; {@code null} for a
 *                    baked weapon, whose bake is kept by {@link StaticWeaponBatch} while it is in use
 * @param gpuMesh     the mesh's GPU copy
 * @param lightCoords the packed light of the draw
 * @param packFormat  {@code null} for a draw with this mod's own shader; for a shader-pack draw (see
 *                    {@link StaticWeaponBatch}) the vertex format the bake was written in - the draw then uses
 *                    {@code pipeline} (a vanilla entity pipeline) with indexed quads, and is skipped if the pipeline's
 *                    format is no longer this one
 */
public record WeaponVboSubmit(PoseStack.Pose pose, RenderType renderType, RenderPipeline pipeline, BoneMesh mesh,
                              VboMesh gpuMesh, int lightCoords, @Nullable VertexFormat packFormat) implements SubmitNode {

    @Override
    public FeatureRendererType<WeaponVboSubmit> featureType() {
        return WeaponVboFeatureRenderer.TYPE;
    }
}
