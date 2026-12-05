package com.arg_studios.arg_weaponry.attachment.client.render;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.mixin.client.RenderTypeAccessor;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * The two render state configurations the scope lens needs, and nothing else.
 *
 * <h2>Why custom state at all</h2>
 * <p>A scope that is see-through without touching the model needs two things vanilla has no render type for: a pass that
 * writes <em>only</em> depth (no colour) and a pass that draws the lens artwork <em>without</em> depth testing. Both are the
 * same state choices Point Blank's {@code SEE_THROUGH_MASK} and {@code SEE_THROUGH_OVERLAY} pipelines make, and both are
 * expressed with the stock shaders: {@code core/rendertype_water_mask} for the depth-only pass (the shader vanilla uses for
 * its own water depth mask) and {@code core/position_tex_color} for the artwork. No shader is written, so nothing new is
 * added for a shader pack to replace.</p>
 *
 * <h2>The punch</h2>
 * <p>{@link #punch()} writes depth with the colour target disabled ({@code WRITE_NONE}). Drawing the aperture with it
 * <em>before</em> the optic's geometry makes every fragment of that geometry which lies inside the aperture and behind the
 * lens plane fail the depth test, so the world the main camera already rendered stays visible - while the geometry itself
 * is untouched, still submitted, and drawn normally everywhere else. This is the depth equivalent of Point Blank's
 * {@code StencilState.MAIN_ITEM}, which draws the item with {@code GL_NOTEQUAL} so it is rejected inside the lens mask. It
 * uses depth rather than stencil because depth state is part of the pipeline on every backend, while Point Blank applies
 * stencil with raw OpenGL calls.</p>
 *
 * <h2>The overlay</h2>
 * <p>{@link #overlay(Identifier)} is a translucent, <strong>depth-less</strong> quad pipeline: the mask, vignette and
 * reticle must composite over the aperture whatever depth the punch left there, exactly as Point Blank's
 * {@code SEE_THROUGH_OVERLAY} does with its {@code NO_DEPTH_STENCIL} state.</p>
 *
 * <h2>The aperture ring is not here</h2>
 * <p>The creator's {@code scope_aperture_ring} used to have a third pipeline in this class, drawing it above the optical
 * contents with the depth test switched off. That state cannot preserve the ring's own occlusion - it blended the far side,
 * the inner walls and the back faces of its cubes over the near side, which is exactly the artifact it was reported to
 * produce - and a depth test against the hand pass's buffer cannot work either, because the punch's plane is by
 * construction in front of the whole model. The ring therefore draws with the <em>optic's own render type</em>, in a pass of
 * its own with a depth buffer of its own: see {@link ForegroundRingPass}.</p>
 */
public final class ScopeRenderPipelines {

    /** Built from {@link ScopeLensState}, so the tested values and the pipeline can never disagree. */
    private static final ColorTargetState LENS_COLOUR = new ColorTargetState(Optional.empty(), GpuFormat.RGBA8_UNORM,
            ScopeLensState.PUNCH_WRITES_COLOUR ? ColorTargetState.WRITE_ALL : ColorTargetState.WRITE_NONE);

    private static final DepthStencilState LENS_DEPTH = new DepthStencilState(
            ScopeLensState.REVERSED_DEPTH ? CompareOp.GREATER_THAN_OR_EQUAL : CompareOp.LESS_THAN_OR_EQUAL,
            ScopeLensState.PUNCH_WRITES_DEPTH);

    /** No depth test and no depth write, for artwork that belongs on top of the aperture. */
    private static final Optional<DepthStencilState> OVERLAY_DEPTH = ScopeLensState.OVERLAY_TESTS_DEPTH
            ? Optional.of(DepthStencilState.DEFAULT) : Optional.empty();

    private static final RenderPipeline PUNCH = RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(Constants.MOD_ID, "pipeline/scope_lens_punch"))
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            .withVertexShader("core/rendertype_water_mask")
            .withFragmentShader("core/rendertype_water_mask")
            .withVertexBinding(0, DefaultVertexFormat.POSITION)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withCull(ScopeLensState.PUNCH_CULLS)
            .withColorTargetState(LENS_COLOUR)
            .withDepthStencilState(LENS_DEPTH)
            .build();

    private static final RenderPipeline OVERLAY = RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(Constants.MOD_ID, "pipeline/scope_lens_overlay"))
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexShader("core/position_tex_color")
            .withFragmentShader("core/position_tex_color")
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withCull(false)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(OVERLAY_DEPTH)
            .build();

    private static RenderType punch;

    private static final Map<Identifier, RenderType> OVERLAYS = new HashMap<>();

    private ScopeRenderPipelines() {
    }

    /**
     * @return the depth-only type the aperture is punched with, or {@code null} when the backend cannot build it
     */
    public static synchronized RenderType punch() {
        if (punch == null) {
            try {
                punch = RenderTypeAccessor.argWeaponry$create("arg_scope_lens_punch",
                        RenderSetup.builder(PUNCH).createRenderSetup());
            } catch (RuntimeException e) {
                Constants.LOG.warn("[ARG] The scope lens depth pass could not be created ({}); the scope lens keeps its"
                        + " model geometry and is not see-through", e.getMessage());
                return null;
            }
        }
        return punch;
    }

    /**
     * @param texture the configured scope/mask texture
     * @return the depth-less translucent type the lens artwork is drawn with, never {@code null}
     */
    public static RenderType overlay(Identifier texture) {
        if (texture == null) {
            return null;
        }
        synchronized (OVERLAYS) {
            return OVERLAYS.computeIfAbsent(texture, key -> {
                try {
                    return RenderTypeAccessor.argWeaponry$create("arg_scope_lens_overlay",
                            RenderSetup.builder(OVERLAY).withTexture("Sampler0", key).sortOnUpload()
                                    .createRenderSetup());
                } catch (RuntimeException e) {
                    Constants.LOG.warn("[ARG] The scope lens overlay pipeline could not be created ({}); the ordinary"
                            + " translucent pipeline is used instead", e.getMessage());
                    return AttachmentRenderTypes.overlay(key);
                }
            });
        }
    }

    /** Drops the memoized overlay types; called with the other render caches on a resource reload. */
    public static void invalidate() {
        synchronized (OVERLAYS) {
            OVERLAYS.clear();
        }
    }
}
