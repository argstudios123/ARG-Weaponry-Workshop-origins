package com.arg_studios.arg_weaponry.optimization.vbo;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.ScissorState;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.renderer.DynamicGpuData;
import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.FeatureRenderer;
import net.minecraft.client.renderer.feature.FeatureRendererType;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Draws the weapon meshes kept on the GPU.
 *
 * <p>Registered with each loader's official feature-renderer API, so vanilla's own dispatcher calls it at the right moment:
 * {@link #prepareGroup} while the frame is prepared, {@link #executeGroup} inside the opaque phase of the same render pass
 * that draws every other entity. It mirrors what vanilla does for a custom-geometry draw
 * ({@code PreparedRenderType#draw}) step by step - same default uniforms, same textures and scissor from the same render type,
 * same model-view matrix - and differs only in where the vertices come from: the mesh's GPU copy instead of this frame's
 * shared vertex buffer, with the bone's pose applied by the twin pipeline's vertex shader.</p>
 *
 * <h2>Per-draw data</h2>
 * <p>Vanilla's per-draw block ({@code DynamicTransforms}) carries it, written through vanilla's own frame-scoped storage, so
 * no buffer of this feature has to be managed per frame:</p>
 * <ul>
 *   <li>{@code ModelViewMat}: the same matrix vanilla's custom-geometry draw uses;</li>
 *   <li>{@code TextureMat}: the bone's pose (the twin shader applies it; vanilla's entity shaders only read this field for
 *   glint or texture-matrix render types, which have no twin);</li>
 *   <li>{@code ModelOffset.xy}: the block and sky light, which vanilla writes per vertex;</li>
 *   <li>{@code ColorModulator}: white, as for any entity draw.</li>
 * </ul>
 *
 * <h2>Failure</h2>
 * <p>Any exception switches the GPU path off for the session (see {@link WeaponVbo#fail}). The meshes already submitted for
 * the current frame are then not drawn for that one frame; from the next frame on they take the normal path.</p>
 */
public final class WeaponVboFeatureRenderer implements FeatureRenderer<WeaponVboSubmit> {

    /** This feature's type; its name shows in profiler and debug-group output. */
    public static final FeatureRendererType<WeaponVboSubmit> TYPE = FeatureRendererType.create("ARG weapon meshes (GPU)");

    /** How many dispatchers have this renderer; the GPU path is only used once at least one has. */
    private static volatile int instances;

    /** [shader pack] The colour, offset and texture matrix of a shader-pack draw: vanilla's defaults. */
    private static final Vector4f WHITE = new Vector4f(1.0F, 1.0F, 1.0F, 1.0F);
    private static final Vector3f NO_OFFSET = new Vector3f();
    private static final Matrix4f IDENTITY = new Matrix4f();

    /** One list of prepared draws per group, indexed as the dispatcher indexes this feature's groups. */
    private final List<List<Draw>> groups = new ArrayList<>();

    public WeaponVboFeatureRenderer() {
        instances++;
    }

    /** @return whether a dispatcher has been given this renderer */
    static boolean isRegistered() {
        return instances > 0;
    }

    @Override
    public void prepareGroup(FeatureFrameContext context, List<WeaponVboSubmit> submits, boolean strictlyOrdered) {
        List<Draw> draws = new ArrayList<>(submits.size());
        groups.add(draws);
        if (!WeaponVbo.isUsable()) {
            return;
        }
        try {
            Matrix4f modelView = RenderSystem.getModelViewMatrixCopy();
            DynamicGpuData perDraw = RenderSystem.getDynamicUniforms();
            Map<RenderType, PreparedRenderType> prepared = new IdentityHashMap<>();
            // One light block per group: every part of one weapon is drawn with the same packed light, and the transform
            // write only reads the value, so one vector serves the whole group and nothing is allocated per draw.
            Vector3f lightOffset = new Vector3f();
            boolean lightOffsetSet = false;
            for (WeaponVboSubmit submit : submits) {
                PreparedRenderType renderType = prepared.computeIfAbsent(submit.renderType(), RenderType::prepare);
                if (submit.packFormat() != null) {
                    // [shader pack] Vanilla's entity pipeline, which Iris replaces with the pack's program; that program
                    // reads the vertex data in the layout the pipeline reports now, so a bake written in another layout
                    // (the pack was switched since) is not drawn.
                    if (!submit.packFormat().equals(submit.pipeline().getVertexFormatBinding(0))) {
                        VboDiagnostics.shaderPackDrawsSkipped++;
                        VboDiagnostics.once("pack-skip", "a baked static weapon was not drawn: it was written in the layout "
                                        + "{} but the pipeline now reports {}", submit.packFormat(),
                                submit.pipeline().getVertexFormatBinding(0));
                        continue;
                    }
                    // The weapon's pose goes into the model-view matrix, as for any vanilla vertex; colour, light and
                    // overlay are in the vertices, and the texture matrix stays the identity the pack expects.
                    GpuBufferSlice transform = perDraw.writeTransform(new Matrix4f(modelView).mul(submit.pose().pose()),
                            WHITE, NO_OFFSET, IDENTITY);
                    int indexCount = PrimitiveTopology.QUADS.indexCount(submit.gpuMesh().vertexCount());
                    // Grows the shared quad index buffer now, before the pass is open.
                    RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS).getBuffer(indexCount);
                    draws.add(new Draw(submit.pipeline(), renderType, transform, submit.gpuMesh(), indexCount));
                    continue;
                }
                if (!lightOffsetSet) {
                    // The value is captured into the mapped uniform block when it is written, so reusing this vector for
                    // the whole group cannot make two draws of the group read each other's light.
                    int light = submit.lightCoords();
                    lightOffset.set(light & 0xFFFF, light >>> 16 & 0xFFFF, 0.0F);
                    lightOffsetSet = true;
                }
                GpuBufferSlice transform = perDraw.writeTransform(modelView, WHITE, lightOffset, submit.pose().pose());
                draws.add(new Draw(submit.pipeline(), renderType, transform, submit.gpuMesh(), 0));
            }
            if (!strictlyOrdered) {
                sortByState(draws);
            }
        } catch (RuntimeException | LinkageError failure) {
            draws.clear();
            WeaponVbo.fail("preparing", failure);
        }
    }

    /** Groups draws that share a pipeline and a render type, so state is set once per run; opaque draws may reorder. */
    private static void sortByState(List<Draw> draws) {
        if (draws.size() < 3) {
            return;
        }
        Map<Object, List<Draw>> runs = new LinkedHashMap<>();
        for (Draw draw : draws) {
            runs.computeIfAbsent(new StateKey(draw.pipeline, draw.renderType), key -> new ArrayList<>()).add(draw);
        }
        draws.clear();
        for (List<Draw> run : runs.values()) {
            draws.addAll(run);
        }
    }

    @Override
    public void executeGroup(FeatureFrameContext context, @Nullable OitStage stage, RenderPass renderPass, int groupIndex,
                             List<WeaponVboSubmit> submits, boolean strictlyOrdered) {
        if (groupIndex < 0 || groupIndex >= groups.size()) {
            return;
        }
        List<Draw> draws = groups.get(groupIndex);
        if (draws.isEmpty() || !WeaponVbo.isUsable()) {
            return;
        }
        renderPass.pushDebugGroup(() -> "ARG weapon meshes (GPU)");
        try {
            RenderPipeline currentPipeline = null;
            PreparedRenderType currentRenderType = null;
            for (Draw draw : draws) {
                if (draw.mesh.buffer().isClosed()) {
                    continue;
                }
                if (draw.pipeline != currentPipeline) {
                    CompiledRenderPipeline compiled = RenderSystem.getCompiledPipelineNullable(draw.pipeline);
                    if (compiled == null) {
                        continue;
                    }
                    // Same order as PreparedRenderType#draw: pipeline, default uniforms, then the render type's own state.
                    renderPass.setPipeline(compiled);
                    RenderSystem.bindDefaultUniforms(renderPass);
                    currentPipeline = draw.pipeline;
                    currentRenderType = null;
                }
                if (draw.renderType != currentRenderType) {
                    ScissorState scissor = draw.renderType.scissorState();
                    if (scissor.enabled()) {
                        renderPass.enableScissor(scissor.x(), scissor.y(), scissor.width(), scissor.height());
                    }
                    for (PreparedRenderType.Texture texture : draw.renderType.textures()) {
                        renderPass.setUniform(texture.name(), texture.textureView(), texture.sampler());
                    }
                    currentRenderType = draw.renderType;
                }
                renderPass.setUniform("DynamicTransforms", draw.transform);
                renderPass.setVertexBuffer(0, draw.mesh.buffer().slice());
                if (draw.indexCount > 0) {
                    VboDiagnostics.shaderPackDraws++;
                    if (VboDiagnostics.wouldReport("pack-compiled")) {
                        // Resolved only while the line still has to be written: it walks the pipeline cache, and this is
                        // the per-draw path.
                        VboDiagnostics.once("pack-compiled", "shader-pack draws use the compiled pipeline {} for {}",
                                compiledName(draw.pipeline), draw.pipeline.getLocation());
                    }
                    // [shader pack] Quads, with vanilla's shared sequential index buffer, as PreparedRenderType#draw does.
                    RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
                    renderPass.setIndexBuffer(indices.getBuffer(draw.indexCount), indices.type());
                    renderPass.drawIndexed(draw.indexCount, 1, 0, 0, 0);
                } else {
                    renderPass.draw(draw.mesh.vertexCount(), 1, 0, 0);
                }
            }
        } catch (RuntimeException | LinkageError failure) {
            WeaponVbo.fail("drawing", failure);
        } finally {
            renderPass.popDebugGroup();
        }
    }

    private static String compiledName(RenderPipeline pipeline) {
        CompiledRenderPipeline compiled = RenderSystem.getCompiledPipelineNullable(pipeline);
        return compiled == null ? "none" : compiled.getClass().getName();
    }

    @Override
    public void finishExecute(FeatureFrameContext context) {
        groups.clear();
    }

    /** @param indexCount the index count of a shader-pack draw (indexed quads); 0 for a draw with the own shader */
    private record Draw(RenderPipeline pipeline, PreparedRenderType renderType, GpuBufferSlice transform, VboMesh mesh,
                        int indexCount) {
    }

    private record StateKey(RenderPipeline pipeline, PreparedRenderType renderType) {
        @Override
        public boolean equals(Object other) {
            return other instanceof StateKey key && key.pipeline == pipeline && key.renderType == renderType;
        }

        @Override
        public int hashCode() {
            return System.identityHashCode(pipeline) * 31 + System.identityHashCode(renderType);
        }
    }
}
