package com.arg_studios.arg_weaponry.weapon.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.weapon.ResourceId;

/**
 * The master-bone rule: only {@code base} is recognised.
 *
 * <p>A missing model or a model without that bone resolves to {@code null}; no caller has to throw or invent a name, and
 * the historical {@code main}/{@code root} names are ordinary geometry.</p>
 */
class ModelBoneNamesTest {

    @Test
    void baseIsTheOnlyMasterBone() {
        assertEquals(ModelBoneNames.BASE, ModelBoneNames.masterBone(model("base")));
        assertEquals("base", ModelBoneNames.BASE);
    }

    @Test
    void theOldNamesAreNotMasterBones() {
        assertNull(ModelBoneNames.masterBone(model("main")));
        assertNull(ModelBoneNames.masterBone(model("root")));
        assertNull(ModelBoneNames.masterBone(model("weapon_base")));
        assertNull(ModelBoneNames.masterBone(model("main", "root", "weapon_base")),
                "a model that only carries the old names has no master bone");
        assertEquals(ModelBoneNames.BASE, ModelBoneNames.masterBone(model("main", "root", "base")),
                "base wins when it is present; the old names are simply ignored");
    }

    @Test
    void aModelWithoutTheBoneFailsGracefully() {
        assertNull(ModelBoneNames.masterBone(model("gunbody")));
        assertNull(ModelBoneNames.masterBone(model()));
        assertNull(ModelBoneNames.masterBone(null));
    }

    private static WeaponModel model(String... names) {
        List<ModelBone> bones = java.util.Arrays.stream(names)
                .map(name -> new ModelBone(name, null, Vec3.ZERO, Vec3.ZERO, List.of(), List.of()))
                .toList();
        return new WeaponModel(new ResourceId("test", "model"), "geometry.test", "1.8.0", 64, 64,
                bones, bones, 0, 0);
    }
}
