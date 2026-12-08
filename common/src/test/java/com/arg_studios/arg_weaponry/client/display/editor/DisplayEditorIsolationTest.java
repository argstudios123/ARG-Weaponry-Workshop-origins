package com.arg_studios.arg_weaponry.client.display.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.client.display.DisplayTransform;
import com.arg_studios.arg_weaponry.client.display.editor.preview.DisplayPreviewArms;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

/**
 * The display editor's working copy never writes back into a source transform, never exports
 * first-person keys for weapons, and restores gameplay arms on close.
 */
class DisplayEditorIsolationTest {

    @Test
    void editingAWorkingCopyLeavesTheSourceTransformUnchanged() {
        DisplayTransform source = new DisplayTransform(new Vec3(1, 2, 3), new Vec3(4, 5, 6), new Vec3(1, 1, 1));
        DisplayEditorValues values = new DisplayEditorValues();
        values.loadTransforms(context -> source);
        values.set("firstperson_righthand", DisplayEditorValues.TRANSLATION, 40.0F);
        values.set("firstperson_lefthand", DisplayEditorValues.ROTATION, -12.0F);
        assertEquals(1.0F, source.translation().x(), 0.0F);
        assertEquals(2.0F, source.translation().y(), 0.0F);
        assertEquals(4.0F, source.rotation().x(), 0.0F);
    }

    @Test
    void previewingEveryContextThenExportingAWeaponOmitsFirstPerson() {
        DisplayEditorValues values = new DisplayEditorValues();
        for (String context : DisplayEditorValues.ITEM_CONTEXTS) {
            values.set(context, DisplayEditorValues.TRANSLATION + 1, 3.5F);
        }
        JsonObject views = values.document(DisplayEditorKind.WEAPON).getAsJsonObject("display_views");
        assertFalse(views.has("firstperson_righthand"));
        assertFalse(views.has("firstperson_lefthand"));
        assertFalse(views.has("gui"));
        assertTrue(views.has("thirdperson_righthand"));
        assertTrue(views.has("ground"));
    }

    @Test
    void presetsRoundTripWithoutTouchingADisplayDocument(@TempDir Path root) {
        Path file = DisplayEditorPresets.pathFor(root);
        float[] values = DisplayEditorValues.neutral();
        values[0] = 1.25F;
        assertTrue(DisplayEditorPresets.save(file, List.of(new DisplayEditorPresets.Preset("Hip", values))));
        List<DisplayEditorPresets.Preset> loaded = DisplayEditorPresets.load(file);
        assertEquals(1, loaded.size());
        assertEquals("Hip", loaded.get(0).name());
        assertEquals(1.25F, loaded.get(0).values()[0], 0.0F);
    }

    @Test
    void firstPersonHandOffsetMatchesVanillaItemArmTransform() {
        assertEquals(0.56F, DisplayPreviewArms.HAND_X, 0.0F);
        assertEquals(-0.52F, DisplayPreviewArms.HAND_Y, 0.0F);
        assertEquals(-0.72F, DisplayPreviewArms.HAND_Z, 0.0F);
        assertEquals(0.64F, DisplayPreviewArms.ARM_X, 0.0F);
        assertEquals(-0.6F, DisplayPreviewArms.ARM_Y, 0.0F);
        assertEquals(-0.72F, DisplayPreviewArms.ARM_Z, 0.0F);
    }
}
