package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.AttachmentHudRule;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentGuiAssets;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentGuiAssets.Patch;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentGuiAssets.Slice;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.List;

/**
 * The attachment screen's texture contract: every declared asset is really shipped and high definition, the icon mapping
 * always answers, each nine-slice frame matches the sheet it is drawn from, and the HUD rule only fires for this screen.
 */
class AttachmentGuiAssetTest {

    private static final String ROOT = "assets/arg_weaponry/textures/";

    @Test
    void theResourcePathIsTheKeyTheTextureManagerExpects() {
        // A plain GUI texture is addressed as ns:textures/<path>.png - the prefix and the extension are part of the key.
        assertEquals("textures/gui/attachments/panels/panel.png",
                AttachmentGuiAssets.resourcePath(AttachmentGuiAssets.PANEL));
        assertEquals("textures/gui/attachments/icons/scope.png",
                AttachmentGuiAssets.resourcePath(AttachmentGuiAssets.iconPath("scope")));
        assertTrue(AttachmentGuiAssets.PANEL.startsWith("gui/attachments/panels/"));
        assertTrue(AttachmentGuiAssets.SLOT_SELECTED.startsWith("gui/attachments/slots/"));
        assertTrue(AttachmentGuiAssets.BADGE.startsWith("gui/attachments/attachments/"));
        assertTrue(AttachmentGuiAssets.ACCENT.startsWith("gui/attachments/decorations/"));
    }

    @Test
    void everyDeclaredTextureIsShippedAndReadable() throws Exception {
        for (String path : AttachmentGuiAssets.ALL) {
            String resource = ROOT + path + ".png";
            try (InputStream in = getClass().getClassLoader().getResourceAsStream(resource)) {
                assertNotNull(in, "missing GUI texture: " + resource);
                BufferedImage image = ImageIO.read(in);
                assertNotNull(image, "unreadable GUI texture: " + resource);
                assertTrue(image.getWidth() > 0 && image.getHeight() > 0, "empty GUI texture: " + resource);
                assertTrue(image.getWidth() >= 8 && image.getHeight() >= 8,
                        "a GUI texture is never a degenerate strip: " + resource);
                assertTrue(image.getTransparency() != java.awt.Transparency.OPAQUE,
                        "the surfaces carry transparency so the world stays visible behind them: " + resource);
            }
        }
    }

    @Test
    void theSurfacesAreHighDefinition() throws Exception {
        assertTrue(size(AttachmentGuiAssets.PANEL) >= 256, "the panel sheet is a high-resolution asset");
        assertTrue(size(AttachmentGuiAssets.CARD) >= 256, "the card sheet is a high-resolution asset");
        assertTrue(size(AttachmentGuiAssets.iconPath("scope")) >= 256, "the icons are 256x256, not 16x16");
        assertTrue(size(AttachmentGuiAssets.PREVIEW_FRAME) >= 256);
        assertTrue(height(AttachmentGuiAssets.LOGO) >= 128);
        assertTrue(size(AttachmentGuiAssets.SLOT_SELECTED) >= 128);
        assertEquals(AttachmentGuiAssets.BACKDROP_TILE, size(AttachmentGuiAssets.BACKDROP),
                "the backdrop tile is drawn at exactly its authored size, so the pattern never blurs");
    }

    @Test
    void everySheetMatchesTheFrameItsSliceDeclares() throws Exception {
        assertSlice(AttachmentGuiAssets.PANEL, AttachmentGuiAssets.PANEL_SLICE);
        assertSlice(AttachmentGuiAssets.HEADER, AttachmentGuiAssets.BAR_SLICE);
        assertSlice(AttachmentGuiAssets.FOOTER, AttachmentGuiAssets.BAR_SLICE);
        assertSlice(AttachmentGuiAssets.CARD, AttachmentGuiAssets.CARD_SLICE);
        assertSlice(AttachmentGuiAssets.SLOT_NORMAL, AttachmentGuiAssets.ROW_SLICE);
        assertSlice(AttachmentGuiAssets.SLOT_HOVER, AttachmentGuiAssets.ROW_SLICE);
        assertSlice(AttachmentGuiAssets.SLOT_SELECTED, AttachmentGuiAssets.ROW_SLICE);
        assertSlice(AttachmentGuiAssets.BADGE, AttachmentGuiAssets.BADGE_SLICE);
        assertSlice(AttachmentGuiAssets.KEY_CHIP, AttachmentGuiAssets.KEY_CHIP_SLICE);
        assertSlice(AttachmentGuiAssets.BACKDROP, AttachmentGuiAssets.Slice.uniform(1, 1,
                AttachmentGuiAssets.BACKDROP_TILE));
        // The frames that are simply stretched must not claim a slice with caps larger than the sheet.
        assertTrue(AttachmentGuiAssets.PANEL_SLICE.sourceCapX() * 2 < AttachmentGuiAssets.PANEL_SLICE.textureWidth(),
                "the caps never eat the whole sheet");
        assertTrue(AttachmentGuiAssets.ROW_SLICE.sourceCapY() * 2 < AttachmentGuiAssets.ROW_SLICE.textureHeight());
    }

    @Test
    void theCornersOfTheLargeSurfacesAreSquare() throws Exception {
        // The panel, the header, the footer and the inner cards are nine-sliced across the whole interface, so their
        // corners must stay straight: a radius authored in the sheet would be stretched into a smear. The row states and
        // the keycaps are drawn at their own size and carry a radius on purpose (see the two tests below), which is why
        // they are not in this list.
        for (String path : List.of(AttachmentGuiAssets.PANEL, AttachmentGuiAssets.CARD, AttachmentGuiAssets.HEADER,
                AttachmentGuiAssets.FOOTER)) {
            BufferedImage sheet = image(path);
            int left = sheet.getWidth() - 1;
            int bottom = sheet.getHeight() - 1;
            for (int[] corner : new int[][] {{0, 0}, {left, 0}, {0, bottom}, {left, bottom}}) {
                int alpha = (sheet.getRGB(corner[0], corner[1]) >>> 24) & 0xFF;
                assertTrue(alpha > 0, path + " must have a straight corner at " + corner[0] + "," + corner[1]
                        + " - a transparent pixel there means the sheet still carries a radius");
            }
        }
    }

    @Test
    void theRowsAreRoundedLikeTheReference() throws Exception {
        // The rows are drawn at their destination size, so a radius survives: the reference rounds every card. The frame
        // starts a few pixels inside the sheet (the selection halo needs that margin), the middle of each edge is solid,
        // and the corner inside that margin is cut.
        for (String path : List.of(AttachmentGuiAssets.SLOT_NORMAL, AttachmentGuiAssets.SLOT_HOVER,
                AttachmentGuiAssets.SLOT_SELECTED)) {
            BufferedImage sheet = image(path);
            assertTrue(alpha(sheet, 40, 16) > 200, path + " is solid along the middle of its top edge");
            assertTrue(alpha(sheet, 16, 40) > 200, path + " is solid along the middle of its left edge");
            assertTrue(alpha(sheet, 8, 8) < 160, path + " rounds its corner off");
        }
    }

    @Test
    void theKeycapsAreRoundedLikeTheReference() throws Exception {
        BufferedImage sheet = image(AttachmentGuiAssets.KEY_CHIP);
        assertTrue(alpha(sheet, 40, 6) > 200, "the keycap is solid along the middle of its top edge");
        assertTrue(alpha(sheet, 6, 24) > 200, "the keycap is solid along the middle of its left edge");
        assertTrue(alpha(sheet, 6, 6) <= 8, "the keycap rounds its corner off (a radius leaves the corner near-transparent,"
                + " not opaque)");
    }

    private static int alpha(BufferedImage image, int x, int y) {
        return (image.getRGB(x, y) >>> 24) & 0xFF;
    }

    @Test
    void anUnknownCategoryFallsBackToTheEmptyIcon() {
        assertEquals(AttachmentGuiAssets.ICON_FALLBACK, AttachmentGuiAssets.iconKeyFor(null));
        assertEquals(AttachmentGuiAssets.ICON_FALLBACK, AttachmentGuiAssets.iconKeyFor(""));
        assertEquals(AttachmentGuiAssets.ICON_FALLBACK, AttachmentGuiAssets.iconKeyFor("thermal_scope_thing"));
        assertEquals("scope", AttachmentGuiAssets.iconKeyFor("Scope"));
        assertEquals("scope", AttachmentGuiAssets.iconKeyFor("optics"));
        assertEquals("grip", AttachmentGuiAssets.iconKeyFor(" underbarrel "));
        assertEquals("grip", AttachmentGuiAssets.iconKeyFor("grips"));
        assertEquals("muzzle", AttachmentGuiAssets.iconKeyFor("suppressor"));
        assertEquals("barrel", AttachmentGuiAssets.iconKeyFor("barrels"));
        assertEquals("stock", AttachmentGuiAssets.iconKeyFor("stocks"));
        assertEquals("magazine", AttachmentGuiAssets.iconKeyFor("magazine"));
        assertEquals("accessory", AttachmentGuiAssets.iconKeyFor("rail"));
        assertNotEquals(AttachmentGuiAssets.ICON_FALLBACK, AttachmentGuiAssets.iconKeyFor("stock"));
        assertTrue(AttachmentGuiAssets.iconPath(null).endsWith("icons/empty"));
    }

    @Test
    void theNineSliceNeverOverdrawsAndKeepsItsSourceInsideTheSheet() {
        Slice slice = AttachmentGuiAssets.PANEL_SLICE;
        List<Patch> patches = AttachmentGuiAssets.slices(10, 20, 200, 100, slice);
        assertFalse(patches.isEmpty());
        int area = 0;
        for (Patch patch : patches) {
            area += patch.width() * patch.height();
            assertTrue(patch.u() >= 0 && patch.v() >= 0, "no patch samples outside the sheet");
            assertTrue(patch.u() + patch.sourceWidth() <= slice.textureWidth());
            assertTrue(patch.v() + patch.sourceHeight() <= slice.textureHeight());
            assertTrue(patch.x() >= 10 && patch.x() + patch.width() <= 210, "a patch never leaves its rectangle");
            assertTrue(patch.y() >= 20 && patch.y() + patch.height() <= 120);
        }
        assertEquals(200 * 100, area, "the nine patches cover the destination exactly once");
    }

    @Test
    void aDestinationSmallerThanTheCapsDegradesInsteadOfBreaking() {
        List<Patch> tiny = AttachmentGuiAssets.slices(0, 0, 4, 4, AttachmentGuiAssets.ROW_SLICE);
        assertFalse(tiny.isEmpty());
        for (Patch patch : tiny) {
            assertTrue(patch.width() > 0 && patch.height() > 0, "no zero or negative patch is produced");
        }
        assertTrue(AttachmentGuiAssets.slices(0, 0, 0, 10, AttachmentGuiAssets.ROW_SLICE).isEmpty(),
                "nothing is drawn for an empty rectangle");
        assertTrue(AttachmentGuiAssets.slices(0, 0, 10, 0, AttachmentGuiAssets.ROW_SLICE).isEmpty());
        assertTrue(AttachmentGuiAssets.slices(0, 0, 10, 10, null).isEmpty());
        List<Patch> rows = AttachmentGuiAssets.slices(0, 0, 40, 12, AttachmentGuiAssets.ROW_SLICE);
        assertEquals(40 * 12, rows.stream().mapToInt(patch -> patch.width() * patch.height()).sum());
    }

    @Test
    void theFramesStayHairlinesOnScreenEvenThoughTheSheetsAreLarge() {
        for (Slice slice : List.of(AttachmentGuiAssets.PANEL_SLICE, AttachmentGuiAssets.BAR_SLICE,
                AttachmentGuiAssets.CARD_SLICE, AttachmentGuiAssets.ROW_SLICE, AttachmentGuiAssets.BADGE_SLICE,
                AttachmentGuiAssets.KEY_CHIP_SLICE)) {
            assertTrue(slice.destCapX() >= 1 && slice.destCapY() >= 1,
                    "a drawn corner covers at least the hairline frame");
            assertTrue(slice.destCapX() <= 12 && slice.destCapY() <= 12,
                    "a drawn corner is at most twelve GUI pixels");
            assertTrue(slice.sourceCapX() >= slice.destCapX() && slice.sourceCapY() >= slice.destCapY(),
                    "the frame is downsampled from the artwork, never invented");
        }
    }

    @Test
    void theHudHidesOnlyForTheAttachmentScreenInAWorld() {
        assertTrue(AttachmentHudRule.shouldHide(true, true));
        assertFalse(AttachmentHudRule.shouldHide(false, true), "the overlay returns as soon as the screen is gone");
        assertFalse(AttachmentHudRule.shouldHide(true, false), "nothing is hidden without a world");
        assertFalse(AttachmentHudRule.shouldHide(false, false));
    }

    private static void assertSlice(String path, Slice slice) throws Exception {
        BufferedImage image = image(path);
        assertEquals(slice.textureWidth(), image.getWidth(), path + " must match the declared frame width");
        assertEquals(slice.textureHeight(), image.getHeight(), path + " must match the declared frame height");
    }

    private static int size(String path) throws Exception {
        return image(path).getWidth();
    }

    private static int height(String path) throws Exception {
        return image(path).getHeight();
    }

    private static BufferedImage image(String path) throws Exception {
        try (InputStream in = AttachmentGuiAssetTest.class.getClassLoader()
                .getResourceAsStream(ROOT + path + ".png")) {
            assertNotNull(in, "missing texture: " + path);
            return ImageIO.read(in);
        }
    }
}
