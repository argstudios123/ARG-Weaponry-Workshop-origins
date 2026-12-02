package com.arg_studios.arg_weaponry.client.hud.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Overlay-editing mode is a preview effect: it dims the preview only, and only when an overlay exists. */
class WeaponHudEditorPreviewModeTest {

    @Test
    void theScrimIsOnlyDrawnWhileEditingAnExistingOverlay() {
        assertEquals(WeaponHudEditorPreviewMode.SCRIM, WeaponHudEditorPreviewMode.scrim(true, true));
        assertEquals(0, WeaponHudEditorPreviewMode.scrim(true, false),
                "editing mode without an overlay must not dim the preview");
        assertEquals(0, WeaponHudEditorPreviewMode.scrim(false, true),
                "leaving the mode restores normal brightness");
        assertEquals(0, WeaponHudEditorPreviewMode.scrim(false, false));
    }
}
