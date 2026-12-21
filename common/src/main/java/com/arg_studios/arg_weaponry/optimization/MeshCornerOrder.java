package com.arg_studios.arg_weaponry.optimization;

/**
 * Which mesh corner a bulk writer emits at a given position of the vertex stream.
 *
 * <p>The vanilla path in {@code MeshVertexWriter#writeQuads} walks the mesh's quad-corner table four entries at a time and,
 * inside each group, emits the entries in the renderer's corner order ({@code {0, 2, 1, 1}}). A bulk writer emits the same
 * stream as one flat run, so it needs the corner of the {@code slot}-th vertex directly; this is that mapping, kept apart so
 * the equivalence with the vanilla loop can be tested without a game.</p>
 */
final class MeshCornerOrder {

    private MeshCornerOrder() {
    }

    /**
     * @param quadCorners the mesh's quad-corner table ({@code BoneMesh#quadCornerIndicesUnsafe()}), four entries per primitive
     * @param cornerOrder the renderer's corner order within each primitive of four
     * @param slot        the position in the emitted vertex stream, {@code 0 <= slot < quadCorners.length}
     * @return the index of the mesh corner emitted at that position
     */
    static int cornerAt(int[] quadCorners, int[] cornerOrder, int slot) {
        return quadCorners[(slot & ~3) + cornerOrder[slot & 3]];
    }
}
