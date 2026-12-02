package com.arg_studios.arg_weaponry.client.hud;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Feeds ordinary GUI vertices through a HUD projection matrix.
 *
 * <p>Minecraft's GUI vertex format has no projective coordinate: {@link VertexConsumer#addVertex(float, float, float)}
 * stores a plain position. A 2.5D/3D HUD therefore projects each vertex before submitting it. Text and fills are made of small
 * quads, so this is visually exact; large texture quads are subdivided by {@link HudProjectedBlitState} so their texture
 * mapping stays close to perspective-correct.</p>
 */
final class HudProjectingVertexConsumer implements VertexConsumer {

    private final VertexConsumer delegate;
    private final Matrix4f matrix;
    private final Vector3f projected = new Vector3f();

    HudProjectingVertexConsumer(VertexConsumer delegate, Matrix4f matrix) {
        this.delegate = delegate;
        this.matrix = matrix;
    }

    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
        matrix.transformPosition(x, y, z, projected);
        if (!projected.isFinite()) {
            projected.set(x, y, 0.0F);
        }
        // GUI render states have no depth sorting; keeping z at zero avoids clipping and depth-test surprises while the
        // perspective divide still shapes X/Y exactly as the authored rotation asks.
        delegate.addVertex(projected.x, projected.y, 0.0F);
        return this;
    }

    @Override
    public VertexConsumer setColor(int red, int green, int blue, int alpha) {
        delegate.setColor(red, green, blue, alpha);
        return this;
    }

    @Override
    public VertexConsumer setColor(int color) {
        delegate.setColor(color);
        return this;
    }

    @Override
    public VertexConsumer setUv(float u, float v) {
        delegate.setUv(u, v);
        return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v) {
        delegate.setUv1(u, v);
        return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v) {
        delegate.setUv2(u, v);
        return this;
    }

    @Override
    public VertexConsumer setUv3(float u, float v) {
        delegate.setUv3(u, v);
        return this;
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
        delegate.setNormal(x, y, z);
        return this;
    }

    @Override
    public VertexConsumer setLineWidth(float width) {
        delegate.setLineWidth(width);
        return this;
    }
}
