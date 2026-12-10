package com.arg_studios.arg_weaponry.client.display.editor.preview;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.mixin.client.RenderTypeAccessor;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

/**
 * Submits the display-editor gizmo and the scene grid/axes as 3D coloured quads in the preview pass.
 *
 * <p>The gizmo pipeline tests depth with {@code ALWAYS} and does not write it, so the gizmo stays on
 * top. The scene (grid and world axes) uses reversed-Z {@code GREATER_THAN_OR_EQUAL} with depth write,
 * so the player and item cover them. Geometry is unit-sized; the caller places
 * {@link DisplayPreviewProjection#gizmoPose} on the pose stack for the gizmo.</p>
 */
public final class DisplayPreviewGizmoDraw {

    private static final float SHAFT = 0.72F;
    private static final float SHAFT_HALF = 0.028F;
    private static final float CONE_BASE = 0.70F;
    private static final float CONE_RADIUS = 0.085F;
    private static final float HUB = 0.045F;
    private static final float RING_TUBE = 0.028F;
    private static final int CONE_SIDES = 8;
    private static final int RING_SEGMENTS = DisplayPreviewProjection.RING_SAMPLES;

    private static final RenderPipeline PIPELINE = RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(Constants.MOD_ID, "pipeline/display_preview_gizmo"))
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            .withVertexShader("core/position_color")
            .withFragmentShader("core/position_color")
            .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withCull(false)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
            .build();

    private static final RenderPipeline SCENE_PIPELINE = RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(Constants.MOD_ID, "pipeline/display_preview_scene"))
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            .withVertexShader("core/position_color")
            .withFragmentShader("core/position_color")
            .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withCull(false)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, true))
            .build();

    private static RenderType type;
    private static RenderType sceneType;
    private static boolean failed;
    private static boolean sceneFailed;

    private DisplayPreviewGizmoDraw() {
    }

    /**
     * Draws the move arrows or rotate rings at the current pose (item pivot, constant size).
     *
     * @param poseStack the pose stack, already at {@link DisplayPreviewProjection#gizmoPose}
     * @param collector the PIP submit collector
     * @param mode      move or rotate
     * @param active    hovered or dragged axis, or {@code null}
     */
    public static void submitGizmo(PoseStack poseStack, SubmitNodeCollector collector, DisplayPreviewGizmo.Mode mode,
                                   DisplayPreviewGizmo.Axis active) {
        submitGizmo(poseStack, collector, mode, active, 0.70F);
    }

    /**
     * @param poseStack the pose stack, already at {@link DisplayPreviewProjection#gizmoPose}
     * @param collector the PIP submit collector
     * @param mode      move or rotate
     * @param active    hovered or dragged axis, or {@code null}
     * @param opacity   0..1 gizmo opacity
     */
    public static void submitGizmo(PoseStack poseStack, SubmitNodeCollector collector, DisplayPreviewGizmo.Mode mode,
                                   DisplayPreviewGizmo.Axis active, float opacity) {
        RenderType renderType = type();
        if (renderType == null || poseStack == null || collector == null) {
            return;
        }
        float alpha = Math.max(0.05F, Math.min(1.0F, opacity));
        collector.submitCustomGeometry(poseStack, renderType, (pose, buffer) -> {
            if (mode == DisplayPreviewGizmo.Mode.ROTATE) {
                for (int axis = 0; axis < 3; axis++) {
                    int colour = withAlpha(DisplayPreviewGizmo.colour(DisplayPreviewGizmo.COLOURS[axis],
                            active != null && active.ordinal() == axis), alpha);
                    ring(pose, buffer, axis, colour);
                }
            } else {
                for (int axis = 0; axis < 3; axis++) {
                    int colour = withAlpha(DisplayPreviewGizmo.colour(DisplayPreviewGizmo.COLOURS[axis],
                            active != null && active.ordinal() == axis), alpha);
                    arrow(pose, buffer, axis, colour);
                }
            }
            cube(pose, buffer, -HUB, -HUB, -HUB, HUB, HUB, HUB, withAlpha(DisplayPreviewGizmo.HIGHLIGHT, alpha));
        });
    }

    /**
     * World X/Y/Z gnomon through the scene origin, in the current pose (view space).
     *
     * @param poseStack the pose stack after the view matrix
     * @param collector the PIP submit collector
     */
    public static void submitWorldAxes(PoseStack poseStack, SubmitNodeCollector collector) {
        RenderType renderType = sceneType();
        if (renderType == null || poseStack == null || collector == null) {
            return;
        }
        collector.order(-10).submitCustomGeometry(poseStack, renderType, (pose, buffer) -> {
            float length = 1.1F;
            float half = 0.012F;
            axisBar(pose, buffer, 0, length, half, DisplayPreviewGizmo.COLOURS[0]);
            axisBar(pose, buffer, 1, length, half, DisplayPreviewGizmo.COLOURS[1]);
            axisBar(pose, buffer, 2, length, half, DisplayPreviewGizmo.COLOURS[2]);
        });
    }

    /**
     * Floor grid lines through the scene origin, in the current pose (view space).
     *
     * @param poseStack the pose stack after the view matrix
     * @param collector the PIP submit collector
     */
    public static void submitGrid(PoseStack poseStack, SubmitNodeCollector collector) {
        RenderType renderType = sceneType();
        if (renderType == null || poseStack == null || collector == null) {
            return;
        }
        collector.order(-10).submitCustomGeometry(poseStack, renderType, (pose, buffer) -> {
            float extent = 1.5F;
            float step = 0.5F;
            float half = 0.006F;
            int colour = 0xFF5A4A32;
            for (float x = -extent; x <= extent + 0.01F; x += step) {
                cube(pose, buffer, x - half, -half, -extent, x + half, half, extent, colour);
            }
            for (float z = -extent; z <= extent + 0.01F; z += step) {
                cube(pose, buffer, -extent, -half, z - half, extent, half, z + half, colour);
            }
        });
    }

    private static synchronized RenderType type() {
        if (type != null) {
            return type;
        }
        if (failed) {
            return RenderTypes.debugQuads();
        }
        try {
            type = RenderTypeAccessor.argWeaponry$create("arg_display_preview_gizmo",
                    RenderSetup.builder(PIPELINE).createRenderSetup());
            return type;
        } catch (RuntimeException exception) {
            failed = true;
            Constants.LOG.warn("[ARG] Display editor gizmo pipeline could not be created ({}); debug quads are used",
                    exception.getMessage());
            return RenderTypes.debugQuads();
        }
    }

    private static synchronized RenderType sceneType() {
        if (sceneType != null) {
            return sceneType;
        }
        if (sceneFailed) {
            return type();
        }
        try {
            sceneType = RenderTypeAccessor.argWeaponry$create("arg_display_preview_scene",
                    RenderSetup.builder(SCENE_PIPELINE).createRenderSetup());
            return sceneType;
        } catch (RuntimeException exception) {
            sceneFailed = true;
            Constants.LOG.warn("[ARG] Display editor scene pipeline could not be created ({}); gizmo pipeline is used",
                    exception.getMessage());
            return type();
        }
    }

    private static int withAlpha(int colour, float opacity) {
        int source = (colour >>> 24) & 0xFF;
        int alpha = Math.round(source * Math.max(0.0F, Math.min(1.0F, opacity)));
        return (alpha << 24) | (colour & 0x00FFFFFF);
    }

    private static void arrow(PoseStack.Pose pose, VertexConsumer buffer, int axis, int colour) {
        float[] a = dir(axis);
        float[] u = orthogonal(a);
        float[] v = cross(a, u);
        float[] origin = {0.0F, 0.0F, 0.0F};
        float[] base = scale(a, SHAFT);
        tube(pose, buffer, origin, base, u, v, SHAFT_HALF, colour);
        float[] coneBase = scale(a, CONE_BASE);
        float[] tip = scale(a, 1.0F);
        cone(pose, buffer, coneBase, tip, u, v, CONE_RADIUS, colour);
    }

    private static void ring(PoseStack.Pose pose, VertexConsumer buffer, int axis, int colour) {
        float[][] samples = DisplayPreviewGizmo.ring(axis, RING_SEGMENTS);
        float[] normal = dir(axis);
        for (int i = 0; i < samples.length; i++) {
            float[] p0 = samples[i];
            float[] p1 = samples[(i + 1) % samples.length];
            float[] tangent = normalize(sub(p1, p0));
            float[] bitangent = cross(normal, tangent);
            tube(pose, buffer, p0, p1, bitangent, normal, RING_TUBE, colour);
        }
    }

    private static void axisBar(PoseStack.Pose pose, VertexConsumer buffer, int axis, float length, float half,
                                int colour) {
        float[] min = {-half, -half, -half};
        float[] max = {half, half, half};
        min[axis] = 0.0F;
        max[axis] = length;
        cube(pose, buffer, min[0], min[1], min[2], max[0], max[1], max[2], colour);
    }

    private static void tube(PoseStack.Pose pose, VertexConsumer buffer, float[] from, float[] to, float[] u,
                             float[] v, float radius, int colour) {
        float[][] start = ringCorners(from, u, v, radius);
        float[][] end = ringCorners(to, u, v, radius);
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) % 4;
            quad(pose, buffer, start[i], start[j], end[j], end[i], colour);
        }
    }

    private static void cone(PoseStack.Pose pose, VertexConsumer buffer, float[] base, float[] tip, float[] u,
                             float[] v, float radius, int colour) {
        float[][] corners = new float[CONE_SIDES][3];
        for (int i = 0; i < CONE_SIDES; i++) {
            float a = (float) (i * Math.PI * 2.0 / CONE_SIDES);
            float c = (float) Math.cos(a);
            float s = (float) Math.sin(a);
            corners[i] = add(base, add(scale(u, c * radius), scale(v, s * radius)));
        }
        for (int i = 0; i < CONE_SIDES; i++) {
            int j = (i + 1) % CONE_SIDES;
            quad(pose, buffer, corners[i], corners[j], tip, tip, colour);
        }
    }

    private static float[][] ringCorners(float[] centre, float[] u, float[] v, float radius) {
        return new float[][] {
                add(centre, add(scale(u, radius), scale(v, radius))),
                add(centre, add(scale(u, -radius), scale(v, radius))),
                add(centre, add(scale(u, -radius), scale(v, -radius))),
                add(centre, add(scale(u, radius), scale(v, -radius)))
        };
    }

    private static void cube(PoseStack.Pose pose, VertexConsumer buffer, float x0, float y0, float z0, float x1,
                             float y1, float z1, int colour) {
        float[][] p = {
                {x0, y0, z0}, {x1, y0, z0}, {x1, y1, z0}, {x0, y1, z0},
                {x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}, {x0, y1, z1}
        };
        quad(pose, buffer, p[0], p[1], p[2], p[3], colour);
        quad(pose, buffer, p[5], p[4], p[7], p[6], colour);
        quad(pose, buffer, p[4], p[0], p[3], p[7], colour);
        quad(pose, buffer, p[1], p[5], p[6], p[2], colour);
        quad(pose, buffer, p[3], p[2], p[6], p[7], colour);
        quad(pose, buffer, p[4], p[5], p[1], p[0], colour);
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer buffer, float[] a, float[] b, float[] c, float[] d,
                             int colour) {
        vertex(pose, buffer, a, colour);
        vertex(pose, buffer, b, colour);
        vertex(pose, buffer, c, colour);
        vertex(pose, buffer, d, colour);
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, float[] p, int colour) {
        buffer.addVertex(pose, p[0], p[1], p[2]).setColor(colour);
    }

    private static float[] dir(int axis) {
        return switch (axis) {
            case 0 -> new float[] {1.0F, 0.0F, 0.0F};
            case 1 -> new float[] {0.0F, 1.0F, 0.0F};
            default -> new float[] {0.0F, 0.0F, 1.0F};
        };
    }

    private static float[] orthogonal(float[] axis) {
        if (Math.abs(axis[1]) < 0.9F) {
            return normalize(cross(axis, new float[] {0.0F, 1.0F, 0.0F}));
        }
        return normalize(cross(axis, new float[] {1.0F, 0.0F, 0.0F}));
    }

    private static float[] cross(float[] a, float[] b) {
        return new float[] {
                a[1] * b[2] - a[2] * b[1],
                a[2] * b[0] - a[0] * b[2],
                a[0] * b[1] - a[1] * b[0]
        };
    }

    private static float[] add(float[] a, float[] b) {
        return new float[] {a[0] + b[0], a[1] + b[1], a[2] + b[2]};
    }

    private static float[] sub(float[] a, float[] b) {
        return new float[] {a[0] - b[0], a[1] - b[1], a[2] - b[2]};
    }

    private static float[] scale(float[] a, float s) {
        return new float[] {a[0] * s, a[1] * s, a[2] * s};
    }

    private static float[] normalize(float[] a) {
        float len = (float) Math.sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]);
        if (len < 1.0E-5F) {
            return new float[] {1.0F, 0.0F, 0.0F};
        }
        return new float[] {a[0] / len, a[1] / len, a[2] / len};
    }
}
