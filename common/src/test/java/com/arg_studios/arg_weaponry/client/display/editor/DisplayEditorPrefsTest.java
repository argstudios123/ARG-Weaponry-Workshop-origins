package com.arg_studios.arg_weaponry.client.display.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

class DisplayEditorPrefsTest {

    @Test
    void gizmoOpacityRoundTripsAndClamps(@TempDir Path root) {
        Path file = DisplayEditorPrefs.pathFor(root);
        assertEquals(DisplayEditorPrefs.DEFAULT_GIZMO_OPACITY, DisplayEditorPrefs.loadGizmoOpacity(file), 0.0F);
        assertTrue(DisplayEditorPrefs.saveGizmoOpacity(file, 0.42F));
        assertEquals(0.42F, DisplayEditorPrefs.loadGizmoOpacity(file), 1.0E-5F);
        assertTrue(DisplayEditorPrefs.saveGizmoOpacity(file, 4.0F));
        assertEquals(DisplayEditorPrefs.MAX_GIZMO_OPACITY, DisplayEditorPrefs.loadGizmoOpacity(file), 0.0F);
        assertTrue(DisplayEditorPrefs.saveGizmoOpacity(file, 0.0F));
        assertEquals(DisplayEditorPrefs.MIN_GIZMO_OPACITY, DisplayEditorPrefs.loadGizmoOpacity(file), 0.0F);
    }

    @Test
    void perspectiveDefaultsTrueAndRoundTrips(@TempDir Path root) {
        Path file = DisplayEditorPrefs.pathFor(root);
        assertTrue(DisplayEditorPrefs.loadPerspective(file));
        assertTrue(DisplayEditorPrefs.save(file, 0.7F, false));
        assertTrue(!DisplayEditorPrefs.loadPerspective(file));
        assertEquals(0.7F, DisplayEditorPrefs.loadGizmoOpacity(file), 1.0E-5F);
        assertTrue(DisplayEditorPrefs.save(file, 0.7F, true));
        assertTrue(DisplayEditorPrefs.loadPerspective(file));
    }
}
