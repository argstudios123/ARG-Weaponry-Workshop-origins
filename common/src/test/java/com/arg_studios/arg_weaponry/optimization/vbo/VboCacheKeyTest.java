package com.arg_studios.arg_weaponry.optimization.vbo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.weapon.model.BoneMesh;
import java.lang.ref.ReferenceQueue;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * The two cache keys of the GPU path have to keep their promise: a mesh, a part list and a render type are found again
 * on the next frame - so the GPU copy and the bake are reused instead of being rebuilt and re-uploaded - and nothing
 * else is ever mistaken for them.
 *
 * <p>Both keys are pure Java, so the reuse contract is pinned here without a game: {@link VboMeshCache.Key} for one mesh
 * on the GPU, {@link StaticWeaponBatch.Key} for the parts of one baked static weapon.</p>
 */
class VboCacheKeyTest {

    /** One triangle on a unit square; two calls return equal-looking but different meshes, as two reloads would. */
    private static BoneMesh mesh() {
        float[] positions = {0, 0, 0, 1, 0, 0, 0, 1, 0};
        float[] normals = {0, 0, 1, 0, 0, 1, 0, 0, 1};
        float[] uvs = {0, 0, 1, 0, 0, 1};
        return new BoneMesh(positions, normals, uvs, new int[]{0, 1, 2}, 1, BoneMesh.Source.POLY_MESH);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // VboMeshCache.Key: the GPU copy of one mesh
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    void theSameMeshIsFoundAgainByAKeyRebuiltNextFrame() {
        BoneMesh mesh = mesh();
        Map<VboMeshCache.Key, String> cache = new HashMap<>();
        String gpuCopy = "VboMesh";

        cache.put(new VboMeshCache.Key(mesh, null), gpuCopy);

        // Next frame: the cache is asked with a freshly built key for the same mesh object (VboMeshCache#getOrUpload).
        String found = cache.get(new VboMeshCache.Key(mesh, null));
        assertSame(gpuCopy, found, "a mesh already on the GPU must be found again, never uploaded twice");
    }

    @Test
    void aKeyIsStableWhenTheSameMeshIsAskedForTwice() {
        BoneMesh mesh = mesh();
        VboMeshCache.Key first = new VboMeshCache.Key(mesh, null);
        VboMeshCache.Key second = new VboMeshCache.Key(mesh, null);

        assertEquals(first.hashCode(), second.hashCode(), "the hash must not depend on which key object asks");
        assertEquals(first, second);
        assertSame(mesh, first.get());
    }

    @Test
    void twoMeshesWithTheSameGeometryAreStillTwoGpuCopies() {
        // A resource reload parses new meshes; the old buffers belong to the old mesh objects, so identity is the key.
        VboMeshCache.Key first = new VboMeshCache.Key(mesh(), null);
        VboMeshCache.Key second = new VboMeshCache.Key(mesh(), null);

        assertNotSame(first.get(), second.get());
        assertFalse(first.equals(second), "a different mesh object is a different GPU copy");
    }

    @Test
    void aReleasedMeshIsRemovedByTheKeyTheQueueHandsBack() {
        BoneMesh mesh = mesh();
        ReferenceQueue<BoneMesh> released = new ReferenceQueue<>();
        VboMeshCache.Key stored = new VboMeshCache.Key(mesh, released);
        Map<VboMeshCache.Key, String> cache = new HashMap<>();
        cache.put(stored, "VboMesh");

        assertEquals("VboMesh", cache.remove(stored), "release removes the entry by the key object it was stored under");
        assertTrue(cache.isEmpty(), "a released mesh must not leave its buffer in the cache");
        assertNull(cache.get(new VboMeshCache.Key(mesh, null)));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // StaticWeaponBatch.Key: the parts of one baked static weapon
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    void theSamePartsInTheSameOrderFindTheirBakeAgain() {
        Object meshA = new Object();
        Object meshB = new Object();
        Object renderType = new Object();
        Map<StaticWeaponBatch.Key, String> bakes = new HashMap<>();
        String bake = "Bake";
        bakes.put(new StaticWeaponBatch.Key(new Object[]{meshA, renderType, meshB, renderType}), bake);

        String found = bakes.get(new StaticWeaponBatch.Key(new Object[]{meshA, renderType, meshB, renderType}));
        assertNotNull(found, "the same weapon state must reuse its bake instead of baking a new GPU buffer every frame");
        assertSame(bake, found);
    }

    @Test
    void aPartAppearingOrDisappearingIsADifferentState() {
        Object meshA = new Object();
        Object meshB = new Object();
        Object renderType = new Object();
        StaticWeaponBatch.Key both = new StaticWeaponBatch.Key(new Object[]{meshA, renderType, meshB, renderType});
        StaticWeaponBatch.Key onlyOne = new StaticWeaponBatch.Key(new Object[]{meshA, renderType});

        assertFalse(both.equals(onlyOne), "a hidden part makes a different state, so it needs its own bake");
        assertFalse(onlyOne.equals(both));
    }

    @Test
    void theOrderOfPartsIsPartOfTheState() {
        Object meshA = new Object();
        Object meshB = new Object();
        Object renderType = new Object();
        StaticWeaponBatch.Key forward = new StaticWeaponBatch.Key(new Object[]{meshA, renderType, meshB, renderType});
        StaticWeaponBatch.Key reversed = new StaticWeaponBatch.Key(new Object[]{meshB, renderType, meshA, renderType});

        assertFalse(forward.equals(reversed), "the bake writes the parts in recording order, so the order identifies it");
    }

    @Test
    void theSamePartListHasTheSameHashEveryFrame() {
        Object meshA = new Object();
        Object renderType = new Object();
        StaticWeaponBatch.Key first = new StaticWeaponBatch.Key(new Object[]{meshA, renderType});
        StaticWeaponBatch.Key second = new StaticWeaponBatch.Key(new Object[]{meshA, renderType});

        assertEquals(first.hashCode(), second.hashCode());
        assertEquals(first, second);
    }
}
