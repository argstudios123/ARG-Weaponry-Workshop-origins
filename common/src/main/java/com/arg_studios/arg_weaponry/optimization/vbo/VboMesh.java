package com.arg_studios.arg_weaponry.optimization.vbo;

import com.mojang.renderpearl.api.buffers.GpuBuffer;

/**
 * One mesh uploaded to the GPU in the {@link VboVertexData} layout.
 *
 * @param buffer      the vertex buffer
 * @param vertexCount how many vertices to draw from it (a triangle list)
 */
public record VboMesh(GpuBuffer buffer, int vertexCount) {

    void close() {
        buffer.close();
    }
}
