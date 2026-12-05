package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.AttachmentHudRule;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentGuiAssets;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentGuiAssets.Patch;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The attachment screen's texture contract: every declared asset is really shipped, the icon mapping always answers, the
 * nine-slice geometry keeps its borders and never overdraws, and the HUD rule only fires for the attachment screen.
 */
class AttachmentGuiAssetTest {

    private static final String ROOT = "assets/arg_weaponry/textures/";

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
                assertTrue((image.getTransparency() != java.awt.Transparency.OPAQUE) || path.endsWith("accent"),
                        "the surfaces must carry transparency so the world stays visible behind them: " + resource);
            }
        }
    }

    @Test
    void thePanelAndRowTexturesHaveTheSizesTheirSlicesAssume() throws Exception {
        assertEquals(48, size(AttachmentGuiAssets.PANEL), "panel.png must match PANEL_TEXTURE");
        assertEquals(24, size(AttachmentGuiAssets.HEADER), "header.png must match HEADER_TEXTURE");
        assertEquals(24, size(AttachmentGuiAssets.SIDEBAR), "sidebar.png shares the header geometry");
        assertEquals(24, size(AttachmentGuiAssets.ROW_NORMAL));
        assertEquals(24, size(AttachmentGuiAssets.ROW_HOVER));
        assertEquals(24, size(AttachmentGuiAssets.ROW_SELECTED));
        assertEquals(16, height(AttachmentGuiAssets.ROW_NORMAL), "row textures are 24x16");
        assertEquals(16, height(AttachmentGuiAssets.CHIP), "chip textures are 24x16");
        assertEquals(16, height(AttachmentGuiAssets.CHIP_SELECTED));
        assertEquals(16, size(AttachmentGuiAssets.iconPath("scope")), "icons are 16x16");
        assertEquals(32, size(AttachmentGuiAssets.ITEM_ICON), "the inventory icon is 32x32");
    }

    @Test
    void anUnknownCategoryFallsBackToTheEmptyIcon() {
        assertEquals(AttachmentGuiAssets.ICON_FALLBACK, AttachmentGuiAssets.iconKeyFor(null));
        assertEquals(AttachmentGuiAssets.ICON_FALLBACK, AttachmentGuiAssets.iconKeyFor(""));
        assertEquals(AttachmentGuiAssets.ICON_FALLBACK, AttachmentGuiAssets.iconKeyFor("thermal_scope_thing"));
        assertEquals("scope", AttachmentGuiAssets.iconKeyFor("Scope"));
        assertEquals("grip", AttachmentGuiAssets.iconKeyFor(" underbarrel "));
        assertEquals("muzzle", AttachmentGuiAssets.iconKeyFor("suppressor"));
        assertNotEquals(AttachmentGuiAssets.ICON_FALLBACK, AttachmentGuiAssets.iconKeyFor("stock"));
        assertTrue(AttachmentGuiAssets.iconPath(null).endsWith("icons/empty"));
    }

    @Test
    void theNineSliceKeepsItsBordersAndNeverOverdraws() throws Exception {
        int textureSize = size(AttachmentGuiAssets.PANEL);
        int border = AttachmentGuiAssets.PANEL_BORDER;
        List<Patch> patches = AttachmentGuiAssets.slices(10, 20, 300, 120, border, textureSize);

        assertEquals(9, patches.size(), "a panel larger than its borders uses all nine patches");
        int drawn = 0;
        Set<String> cells = new HashSet<>();
        for (Patch patch : patches) {
            drawn += patch.width() * patch.height();
            assertTrue(patch.x() >= 10 && patch.y() >= 20, "patches stay inside the destination");
            assertTrue(patch.x() + patch.width() <= 310 && patch.y() + patch.height() <= 140,
                    "patches stay inside the destination");
            // The source band must lie inside the texture: sampling past it is what smears and bleeds.
            assertTrue(patch.u() >= 0 && patch.v() >= 0, "a source coordinate is never negative");
            assertTrue(patch.u() + patch.sourceWidth() <= textureSize,
                    "a source band never reads past the texture width (" + patch + ")");
            assertTrue(patch.v() + patch.sourceHeight() <= textureSize,
                    "a source band never reads past the texture height (" + patch + ")");
            cells.add(patch.x() + ":" + patch.y());
        }
        assertEquals(300 * 120, drawn, "the nine patches tile the destination exactly once");
        assertEquals(9, cells.size(), "no two patches start at the same place");
    }

    @Test
    void theCornersKeepTheirAuthoredSizeAndSampleTheAuthoredCorner() throws Exception {
        int border = AttachmentGuiAssets.PANEL_BORDER;
        int textureSize = size(AttachmentGuiAssets.PANEL);
        List<Patch> corners = AttachmentGuiAssets.slices(0, 0, 300, 120, border, textureSize).stream()
                .filter(patch -> (patch.x() == 0 || patch.x() == 300 - border)
                        && (patch.y() == 0 || patch.y() == 120 - border))
                .toList();

        assertEquals(4, corners.size(), "four corner patches");
        for (Patch corner : corners) {
            assertEquals(border, corner.width(), "a corner keeps its authored width, it is not stretched");
            assertEquals(border, corner.height(), "a corner keeps its authored height");
            assertEquals(border, corner.sourceWidth(), "and samples exactly that band");
            assertEquals(border, corner.sourceHeight());
            assertTrue(corner.u() == 0 || corner.u() == textureSize - border,
                    "a corner samples the left or the right cap");
            assertTrue(corner.v() == 0 || corner.v() == textureSize - border,
                    "and the top or the bottom cap");
        }
    }

    @Test
    void theEdgesStretchTheirOwnStripeAndTheCentreStretchesBothWays() throws Exception {
        int textureSize = size(AttachmentGuiAssets.PANEL);
        int border = AttachmentGuiAssets.PANEL_BORDER;
        List<Patch> patches = AttachmentGuiAssets.slices(0, 0, 300, 120, border, border, textureSize, textureSize);

        Patch topEdge = patches.stream()
                .filter(patch -> patch.y() == 0 && patch.x() == border).findFirst().orElseThrow();
        assertEquals(300 - 2 * border, topEdge.width(), "the top edge stretches horizontally");
        assertEquals(border, topEdge.height(), "but keeps the authored edge height");
        assertEquals(textureSize - 2 * border, topEdge.sourceWidth(), "and samples only the authored middle stripe");

        Patch centre = patches.stream()
                .filter(patch -> patch.x() == border && patch.y() == border).findFirst().orElseThrow();
        assertEquals(300 - 2 * border, centre.width());
        assertEquals(120 - 2 * border, centre.height());
        assertEquals(textureSize - 2 * border, centre.sourceWidth(), "the centre stretches from the authored middle band");
        assertEquals(textureSize - 2 * border, centre.sourceHeight());
    }

    @Test
    void everyTextureIsAddressedByItsFullResourcePath() throws Exception {
        for (String path : AttachmentGuiAssets.ALL) {
            String resource = AttachmentGuiAssets.resourcePath(path);
            assertTrue(resource.startsWith("textures/"), "a plain GUI texture is addressed below textures/: " + resource);
            assertTrue(resource.endsWith(".png"),
                    "TextureManager keys include the extension; without it the GUI draws the missing-texture checkerboard: "
                            + resource);
            assertFalse(resource.contains("//"), "no doubled separators: " + resource);
            assertTrue(resource.startsWith("textures/gui/") || resource.startsWith("textures/item/"),
                    "the assets live in this mod's own namespace tree: " + resource);
            try (InputStream in = AttachmentGuiAssetTest.class.getClassLoader()
                    .getResourceAsStream("assets/arg_weaponry/" + resource)) {
                assertNotNull(in, "the resource named by the identifier must exist: assets/arg_weaponry/" + resource);
            }
        }
    }

    @Test
    void aDestinationSmallerThanTheBordersDegradesInsteadOfBreaking() {
        List<Patch> tiny = AttachmentGuiAssets.slices(0, 0, 4, 4, 12, 48);
        assertFalse(tiny.isEmpty());
        for (Patch patch : tiny) {
            assertTrue(patch.width() > 0 && patch.height() > 0, "no zero or negative patch is produced");
        }
        assertTrue(AttachmentGuiAssets.slices(0, 0, 0, 10, 12, 48).isEmpty(), "nothing is drawn for an empty rectangle");
        assertTrue(AttachmentGuiAssets.slices(0, 0, 10, 0, 12, 48).isEmpty());
        List<Patch> rows = AttachmentGuiAssets.slices(0, 0, 40, 12, AttachmentGuiAssets.ROW_BORDER_X,
                AttachmentGuiAssets.ROW_BORDER_Y, 24, 16);
        assertFalse(rows.isEmpty(), "a 12-pixel row still slices");
    }

    @Test
    void theBordersAreThinEnoughToReadAsHairlines() throws Exception {
        assertTrue(AttachmentGuiAssets.PANEL_BORDER <= 8, "the panel frame is a hairline, not a heavy double border");
        assertTrue(AttachmentGuiAssets.HEADER_BORDER <= 4);
        assertTrue(AttachmentGuiAssets.ROW_BORDER_X <= 4 && AttachmentGuiAssets.ROW_BORDER_Y <= 3);
        assertTrue(AttachmentGuiAssets.PANEL_BORDER * 2 < size(AttachmentGuiAssets.PANEL),
                "the caps never eat the whole texture");
    }

    @Test
    void theHudHidesOnlyForTheAttachmentScreenInAWorld() {
        assertTrue(AttachmentHudRule.shouldHide(true, true));
        assertFalse(AttachmentHudRule.shouldHide(false, true), "the overlay returns as soon as the screen is gone");
        assertFalse(AttachmentHudRule.shouldHide(true, false), "nothing is hidden without a world");
        assertFalse(AttachmentHudRule.shouldHide(false, false));
    }

    private static int size(String path) throws Exception {
        return image(path).getWidth();
    }

    private static int height(String path) throws Exception {
        return image(path).getHeight();
    }

    private static BufferedImage image(String path) throws Exception {
        try (InputStream in = AttachmentGuiAssetTest.class.getClassLoader().getResourceAsStream(ROOT + path + ".png")) {
            assertNotNull(in, "missing texture: " + path);
            return ImageIO.read(in);
        }
    }
}
