package com.arg_studios.arg_weaponry.optimization.vbo;

import com.arg_studios.arg_weaponry.Constants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;

/**
 * The GPU path's render pipelines: one twin for each vanilla entity pipeline the weapons are drawn with.
 *
 * <h2>Only a short, explicit list</h2>
 * <p>Only {@code entity_cutout}, {@code entity_cutout_cull} and {@code entity_solid} have a twin - the opaque pipelines the
 * mod draws weapon bodies with. Anything else (glowing parts, muzzle flashes, scope overlays, translucent attachments, any
 * render type another mod swaps in) has no twin and keeps the normal path. A twin copies every piece of state from its
 * vanilla pipeline at runtime - bind groups, depth, cull, colour targets, polygon mode - and is checked against it after it is
 * built: if a future Minecraft changes that pipeline in a way the twin does not reproduce (its shader defines or bind
 * groups), the twin is discarded with a log line and the weapon keeps the normal path, instead of being drawn wrongly.</p>
 *
 * <h2>What differs from the vanilla pipeline</h2>
 * <ul>
 *   <li>the vertex shader, {@code arg_weaponry:core/weapon_vbo}, which applies the bone's pose on the GPU; its outputs match
 *   {@code core/entity}'s location by location, so</li>
 *   <li>the fragment shader is vanilla's own (whatever the vanilla pipeline uses), unchanged;</li>
 *   <li>the vertex layout ({@link VboVertexData}) and the topology: a plain triangle list instead of quads.</li>
 * </ul>
 */
final class VboPipelines {

    /** The {@link VboVertexData} layout. Attributes are matched to shader inputs by name. */
    static final VertexFormat FORMAT = VertexFormat.builder(0)
            .addAttribute("Position", GpuFormat.RGB32_FLOAT)
            .addAttribute("UV0", GpuFormat.RG32_FLOAT)
            .addAttribute("Normal", GpuFormat.RGBA8_SNORM)
            .build();

    private static final Identifier VERTEX_SHADER = Identifier.fromNamespaceAndPath(Constants.MOD_ID, "core/weapon_vbo");

    /** Vanilla pipeline to its twin; a missing entry means "no twin". Built once, on first use, on the render thread. */
    private static Map<RenderPipeline, RenderPipeline> twins;

    /**
     * Twins already checked against the device: vanilla pipeline to the twin that may be drawn with.
     *
     * <p>The question {@link #twinOf} answers - does this twin have a pipeline compiled on this device - is asked for
     * every mesh of every weapon, every frame, and its answer cannot change during a session. Remembering the ones that
     * passed makes the hot path one identity lookup instead of a walk through the pipeline cache.</p>
     */
    private static final Map<RenderPipeline, RenderPipeline> RESOLVED = new IdentityHashMap<>();

    /** Twins that could not be compiled; never tried again. */
    private static final Map<RenderPipeline, Boolean> FAILED = new IdentityHashMap<>();

    private VboPipelines() {
    }

    /**
     * @param source the pipeline of the render type a mesh is submitted with
     * @return its twin when it has one and the twin compiles on this device, otherwise {@code null}
     */
    static RenderPipeline twinOf(RenderPipeline source) {
        if (source == null) {
            return null;
        }
        RenderPipeline resolved = RESOLVED.get(source);
        if (resolved != null) {
            return resolved;
        }
        if (twins == null) {
            twins = buildTwins();
        }
        RenderPipeline twin = twins.get(source);
        if (twin == null || FAILED.containsKey(twin)) {
            return null;
        }
        CompiledRenderPipeline compiled;
        try {
            compiled = RenderSystem.getCompiledPipelineNullable(twin);
        } catch (RuntimeException failure) {
            Constants.LOG.warn("[ARG] Render optimization: compiling {} failed", twin.getLocation(), failure);
            compiled = null;
        }
        if (compiled == null) {
            FAILED.put(twin, Boolean.TRUE);
            Constants.LOG.warn("[ARG] Render optimization: the GPU pipeline {} could not be compiled on this device; "
                    + "weapons drawn with {} keep the normal path", twin.getLocation(), source.getLocation());
            return null;
        }
        RESOLVED.put(source, twin);
        return twin;
    }

    private static Map<RenderPipeline, RenderPipeline> buildTwins() {
        Map<RenderPipeline, RenderPipeline> built = new IdentityHashMap<>();
        addTwin(built, RenderPipelines.ENTITY_CUTOUT, "entity_cutout",
                builder -> builder.withShaderDefine("ALPHA_CUTOUT", 0.1F).withShaderDefine("PER_FACE_LIGHTING"));
        addTwin(built, RenderPipelines.ENTITY_CUTOUT_CULL, "entity_cutout_cull",
                builder -> builder.withShaderDefine("ALPHA_CUTOUT", 0.1F));
        addTwin(built, RenderPipelines.ENTITY_SOLID, "entity_solid", builder -> builder);
        return built;
    }

    private static void addTwin(Map<RenderPipeline, RenderPipeline> built, RenderPipeline source, String name,
                                UnaryOperator<RenderPipeline.Builder> defines) {
        try {
            RenderPipeline.Builder builder = RenderPipeline.builder()
                    .withLocation(Identifier.fromNamespaceAndPath(Constants.MOD_ID, "pipeline/weapon_vbo_" + name))
                    .withVertexShader(VERTEX_SHADER)
                    .withFragmentShader(source.getShaders().get(ShaderType.FRAGMENT))
                    .withVertexBinding(0, FORMAT)
                    .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
                    .withCull(source.isCull())
                    .withPolygonMode(source.getPolygonMode())
                    .withDepthStencilState(Optional.ofNullable(source.getDepthStencilState()));
            for (BindGroupLayout layout : source.getBindGroupLayouts()) {
                builder.withBindGroupLayout(layout);
            }
            List<ColorTargetState> targets = source.getColorTargetStates();
            for (int index = 0; index < targets.size(); index++) {
                ColorTargetState target = targets.get(index);
                if (target != null) {
                    builder.withColorTargetState(index, target);
                } else {
                    builder.withUnusedColorTargetState(index);
                }
            }
            RenderPipeline twin = defines.apply(builder).build();
            String mismatch = mismatch(source, twin);
            if (mismatch != null) {
                Constants.LOG.warn("[ARG] Render optimization: {} no longer matches what the GPU path reproduces ({}); "
                        + "weapons drawn with it keep the normal path", source.getLocation(), mismatch);
                return;
            }
            built.put(source, twin);
        } catch (RuntimeException failure) {
            Constants.LOG.warn("[ARG] Render optimization: no GPU pipeline for {}; weapons drawn with it keep the normal "
                    + "path", source.getLocation(), failure);
        }
    }

    /** @return what differs between the vanilla pipeline and its twin, beyond what is meant to, or {@code null} */
    private static String mismatch(RenderPipeline source, RenderPipeline twin) {
        if (!twin.getShaderDefines().equals(source.getShaderDefines())) {
            return "shader defines " + source.getShaderDefines() + " vs " + twin.getShaderDefines();
        }
        if (!new HashSet<>(twin.getBindGroupLayouts()).equals(new HashSet<>(source.getBindGroupLayouts()))) {
            return "bind groups";
        }
        if (!twin.getColorTargetStates().equals(source.getColorTargetStates())) {
            return "colour targets";
        }
        if (twin.isCull() != source.isCull() || twin.getPolygonMode() != source.getPolygonMode()) {
            return "rasterizer state";
        }
        if (!java.util.Objects.equals(twin.getDepthStencilState(), source.getDepthStencilState())) {
            return "depth state";
        }
        if (!java.util.Objects.equals(source.getShaders().get(ShaderType.VERTEX),
                Identifier.withDefaultNamespace("core/entity"))) {
            return "vertex shader " + source.getShaders().get(ShaderType.VERTEX);
        }
        return null;
    }

    /** Forgets the twins; called when the GPU path is switched off. Compiled pipelines belong to the pipeline cache. */
    /**
     * @param pipeline a render type's pipeline
     * @return whether a static weapon in that pipeline may be drawn with the pipeline itself while a shader pack is in use:
     *         one of the vanilla entity pipelines Iris replaces with the pack's entity programs, the same three that have twins
     */
    static boolean drawsWithShaderPack(RenderPipeline pipeline) {
        return pipeline == RenderPipelines.ENTITY_CUTOUT || pipeline == RenderPipelines.ENTITY_CUTOUT_CULL
                || pipeline == RenderPipelines.ENTITY_SOLID;
    }

    static void clear() {
        twins = null;
        RESOLVED.clear();
        FAILED.clear();
    }
}
