package com.arg_studios.arg_weaponry.optimization;

import com.arg_studios.arg_weaponry.weapon.model.BoneMesh;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

/**
 * Writes one mesh into a vertex consumer faster than the per-vertex vanilla calls, when the consumer supports it.
 *
 * <p>The one implementation, {@link SodiumBulkVertexWriter}, binds an optional mod's (Sodium's) API by name, because the common
 * module never compiles against that mod. It is registered only after a loader has confirmed the mod is installed.</p>
 *
 * <p>The contract is strict, because the result has to be indistinguishable from the vanilla path:</p>
 * <ul>
 *   <li>the same corners in the same order ({@code cornerOrder} is the renderer's own table, passed in so there is exactly
 *   one source of truth), each with the same position, colour, UV, overlay, light and normal;</li>
 *   <li>{@code false} and nothing written when the consumer cannot be written in bulk - the caller then takes the vanilla
 *   path;</li>
 *   <li>never throw for an unsupported consumer; an exception means a real failure, and the caller switches the writer off.</li>
 * </ul>
 */
public interface FastVertexWriter {

    /**
     * @param mesh        the mesh to write
     * @param pose        the pose of the bone the mesh belongs to
     * @param buffer      the consumer vanilla handed to the custom-geometry callback
     * @param lightCoords the packed light of the draw
     * @param cornerOrder the corner order inside each primitive of four, e.g. {@code {0, 2, 1, 1}}
     * @return {@code true} when the whole mesh was written; {@code false} when nothing was written
     */
    boolean write(BoneMesh mesh, PoseStack.Pose pose, VertexConsumer buffer, int lightCoords, int[] cornerOrder);

    /** @return a short name for the log */
    String name();
}
