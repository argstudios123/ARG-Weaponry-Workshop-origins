package com.arg_studios.arg_weaponry.client.recoil.preview;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Local layout persistence and resolution-change clamping. */
class RecoilPreviewWindowStoreTest {

    @Test
    void missingFileUsesTheDefaultLayout(@TempDir Path gameDirectory) {
        RecoilPreviewWindowLayout.Bounds loaded = RecoilPreviewWindowStore.load(gameDirectory);

        assertEquals(RecoilPreviewWindowStore.defaultBounds(), loaded);
    }

    @Test
    void savedLayoutIsRestored(@TempDir Path gameDirectory) {
        RecoilPreviewWindowLayout.Bounds saved =
                new RecoilPreviewWindowLayout.Bounds(120, 80, 500, 380);

        assertTrue(RecoilPreviewWindowStore.save(gameDirectory, saved));

        assertEquals(saved, RecoilPreviewWindowStore.load(gameDirectory));
    }

    @Test
    void edgeResizedDimensionsAreRestoredExactly(@TempDir Path gameDirectory) {
        RecoilPreviewWindowLayout.Bounds resized =
                new RecoilPreviewWindowLayout.Bounds(42, 36, 612, 418);

        assertTrue(RecoilPreviewWindowStore.save(gameDirectory, resized));

        assertEquals(resized, RecoilPreviewWindowStore.load(gameDirectory),
                "the four rectangle values are persisted, so an edge-resized window reopens at the same size");
    }

    @Test
    void corruptFileFallsBackInsteadOfFailing(@TempDir Path gameDirectory) throws Exception {
        Path file = RecoilPreviewWindowStore.file(gameDirectory);
        Files.createDirectories(file.getParent());
        Files.writeString(file, "{ this is not json", StandardCharsets.UTF_8);

        assertEquals(RecoilPreviewWindowStore.defaultBounds(), RecoilPreviewWindowStore.load(gameDirectory));
    }

    @Test
    void aSavedLayoutIsClampedWhenTheResolutionChanges(@TempDir Path gameDirectory) {
        RecoilPreviewWindowStore.save(gameDirectory,
                new RecoilPreviewWindowLayout.Bounds(900, 700, 800, 600));

        RecoilPreviewWindowLayout.Bounds restored = RecoilPreviewWindowStore.load(gameDirectory);
        RecoilPreviewWindowLayout.Bounds clamped = RecoilPreviewWindowLayout.clamp(restored, 640, 360);

        assertTrue(clamped.right() <= 640);
        assertTrue(clamped.bottom() <= 360);
        assertTrue(clamped.width() >= RecoilPreviewWindowLayout.MIN_WIDTH);
        assertTrue(clamped.height() >= RecoilPreviewWindowLayout.MIN_HEIGHT);
    }
}
