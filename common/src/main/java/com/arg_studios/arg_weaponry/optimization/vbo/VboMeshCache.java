package com.arg_studios.arg_weaponry.optimization.vbo;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.weapon.model.BoneMesh;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import org.lwjgl.system.MemoryUtil;

import java.lang.ref.Reference;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;

/**
 * The GPU copies of the meshes, one per mesh, made on first use and released when the mesh is gone.
 *
 * <p>A mesh is immutable once parsed, so its GPU copy never has to be updated. The cache holds the mesh weakly: a resource
 * reload parses new meshes, the old ones become unreachable, and their buffers are closed the next time the cache is used.
 * A mesh cannot disappear while a draw of it is pending, because each submit holds the mesh strongly until the frame that
 * draws it is over.</p>
 *
 * <p>Render thread only.</p>
 */
final class VboMeshCache {

    private static final ReferenceQueue<BoneMesh> RELEASED = new ReferenceQueue<>();
    private static final Map<Key, VboMesh> MESHES = new HashMap<>();

    private VboMeshCache() {
    }

    /**
     * @param mesh        the mesh
     * @param cornerOrder the renderer's corner order
     * @return the mesh's GPU copy, uploaded now if this is its first use
     * @throws RuntimeException when the buffer cannot be created; the caller switches the GPU path off
     */
    static VboMesh getOrUpload(BoneMesh mesh, int[] cornerOrder) {
        releaseCollected();
        Key lookup = new Key(mesh, null);
        VboMesh known = MESHES.get(lookup);
        if (known != null) {
            return known;
        }
        VboMesh uploaded = upload(mesh, cornerOrder);
        MESHES.put(new Key(mesh, RELEASED), uploaded);
        return uploaded;
    }

    private static VboMesh upload(BoneMesh mesh, int[] cornerOrder) {
        ByteBuffer packed = VboVertexData.pack(mesh, cornerOrder);
        ByteBuffer direct = MemoryUtil.memAlloc(packed.remaining());
        try {
            direct.put(packed).flip();
            GpuBuffer buffer = RenderSystem.getDevice().createBuffer(() -> "ARG weapon mesh", GpuBuffer.USAGE_VERTEX, direct);
            return new VboMesh(buffer, VboVertexData.vertexCount(mesh));
        } finally {
            MemoryUtil.memFree(direct);
        }
    }

    /** Closes the buffers of meshes that no longer exist. */
    private static void releaseCollected() {
        Reference<? extends BoneMesh> reference;
        while ((reference = RELEASED.poll()) != null) {
            VboMesh released = MESHES.remove((Key) reference);
            if (released != null) {
                try {
                    released.close();
                } catch (RuntimeException failure) {
                    Constants.LOG.debug("[ARG] Render optimization: a released weapon mesh buffer could not be closed",
                            failure);
                }
            }
        }
    }

    /** Closes every buffer; called when the GPU path is switched off. */
    static void clear() {
        for (VboMesh mesh : MESHES.values()) {
            try {
                mesh.close();
            } catch (RuntimeException ignored) {
                // Already unusable; nothing more to release.
            }
        }
        MESHES.clear();
        while (RELEASED.poll() != null) {
            // Drain: the entries are gone already.
        }
    }

    /** @return how many meshes are on the GPU; for the log. */
    static int size() {
        return MESHES.size();
    }

    /**
     * A weak, identity-based key: two keys are equal when they refer to the same mesh object.
     *
     * <p>Package-private so the cache's reuse contract - one GPU copy per mesh, found again by a key rebuilt from the
     * same mesh, and released by the key the reference queue hands back - can be pinned by a unit test.</p>
     */
    static final class Key extends WeakReference<BoneMesh> {
        private final int hash;

        Key(BoneMesh mesh, ReferenceQueue<BoneMesh> queue) {
            super(mesh, queue);
            this.hash = System.identityHashCode(mesh);
        }

        @Override
        public int hashCode() {
            return hash;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof Key key) || key.hash != hash) {
                return false;
            }
            BoneMesh mine = get();
            return mine != null && mine == key.get();
        }
    }
}
