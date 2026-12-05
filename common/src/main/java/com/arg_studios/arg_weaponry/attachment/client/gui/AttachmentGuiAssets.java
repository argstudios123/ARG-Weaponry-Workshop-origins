package com.arg_studios.arg_weaponry.attachment.client.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The attachment screen's texture paths, icon mapping and nine-slice geometry - with no Minecraft type in sight.
 *
 * <p>Separated from {@code AttachmentGuiTextures} so the whole asset contract is testable on a headless classpath: the file
 * names below are checked to exist in this mod's resources, the icon fallback is asserted, and the nine-slice maths is
 * asserted without a framebuffer. The Minecraft-facing class only turns these names into identifiers and blits them.</p>
 */
public final class AttachmentGuiAssets {

    /** Directory of the screen's assets, relative to {@code textures/}. */
    public static final String DIRECTORY = "gui/attachments/";

    /** The connected panel surface. */
    public static final String PANEL = DIRECTORY + "panel";

    /** The header and footer bar surface. */
    public static final String HEADER = DIRECTORY + "header";

    /** The connector sidebar surface. */
    public static final String SIDEBAR = DIRECTORY + "sidebar";

    /** A preset chip in its idle state. */
    public static final String CHIP = DIRECTORY + "chip";

    /** A preset chip that is selected. */
    public static final String CHIP_SELECTED = DIRECTORY + "chip_selected";

    /** A list row in its normal state. */
    public static final String ROW_NORMAL = DIRECTORY + "row_normal";

    /** A list row under the pointer. */
    public static final String ROW_HOVER = DIRECTORY + "row_hover";

    /** A list row that is selected. */
    public static final String ROW_SELECTED = DIRECTORY + "row_selected";

    /** The purple accent stripe. */
    public static final String ACCENT = DIRECTORY + "accent";

    /** The attachment item's inventory icon. */
    public static final String ITEM_ICON = "item/attachment";

    /** The icon used when nothing specific matches. */
    public static final String ICON_FALLBACK = "empty";

    /** Every texture this screen needs, as paths relative to {@code textures/}, without an extension. */
    public static final List<String> ALL = List.of(PANEL, HEADER, SIDEBAR, ROW_NORMAL, ROW_HOVER, ROW_SELECTED, CHIP,
            CHIP_SELECTED, ACCENT,
            DIRECTORY + "icons/scope", DIRECTORY + "icons/grip", DIRECTORY + "icons/muzzle",
            DIRECTORY + "icons/stock", DIRECTORY + "icons/accessory", DIRECTORY + "icons/preset",
            DIRECTORY + "icons/" + ICON_FALLBACK, ITEM_ICON);

    /**
     * The border width of {@link #PANEL}, in pixels.
     *
     * <p>Eight pixels is a single hairline frame plus a little breathing room: the first draft used twelve and read as a heavy
     * double border at every GUI scale. The same reasoning reduced the header to four, the rows to four by three and removed the
     * bright inner ring from the artwork.</p>
     */
    public static final int PANEL_BORDER = 8;

    /** The border width of {@link #HEADER}, in pixels. */
    public static final int HEADER_BORDER = 4;

    /** The horizontal border width of the row textures, in pixels. */
    public static final int ROW_BORDER_X = 4;

    /** The vertical border width of the row textures, in pixels. */
    public static final int ROW_BORDER_Y = 3;

    private AttachmentGuiAssets() {
    }

    /**
     * The resource path of one of these textures.
     *
     * <p>This is the string a plain GUI texture has to be addressed by, and it is the shape the checkerboard regression came
     * from: {@code GuiGraphicsExtractor#blit(Identifier, ...)} resolves through {@code TextureManager#getTexture}, so the key
     * is the full resource path with the {@code textures/} prefix <em>and</em> the {@code .png} extension - exactly what
     * vanilla writes for its container textures.</p>
     *
     * @param path a path relative to {@code textures/}, without an extension
     * @return the resource path, for example {@code textures/gui/attachments/panel.png}
     */
    public static String resourcePath(String path) {
        return "textures/" + path + ".png";
    }

    /**
     * @param category an attachment category or connector slot name, may be {@code null}
     * @return the icon file name, never {@code null}; {@link #ICON_FALLBACK} when nothing specific matches
     */
    public static String iconKeyFor(String category) {
        String key = category == null ? "" : category.trim().toLowerCase(Locale.ROOT);
        return switch (key) {
            case "scope", "sight", "optic" -> "scope";
            case "grip", "underbarrel", "foregrip" -> "grip";
            case "muzzle", "barrel", "suppressor" -> "muzzle";
            case "stock" -> "stock";
            case "accessory", "rail", "laser", "light" -> "accessory";
            case "preset" -> "preset";
            default -> ICON_FALLBACK;
        };
    }

    /**
     * @param iconKey an icon file name from {@link #iconKeyFor(String)}
     * @return its path relative to {@code textures/}
     */
    public static String iconPath(String iconKey) {
        return DIRECTORY + "icons/" + (iconKey == null || iconKey.isBlank() ? ICON_FALLBACK : iconKey);
    }

    /**
     * One nine-slice patch: where it goes and which part of the texture it comes from.
     *
     * @param x            destination x
     * @param y            destination y
     * @param width        destination width
     * @param height       destination height
     * @param u            source u
     * @param v            source v
     * @param sourceWidth  source width
     * @param sourceHeight source height
     */
    public record Patch(int x, int y, int width, int height, int u, int v, int sourceWidth, int sourceHeight) {

        /** @return whether the patch draws anything at all. */
        public boolean visible() {
            return width > 0 && height > 0 && sourceWidth > 0 && sourceHeight > 0;
        }
    }

    /**
     * @param x      destination x
     * @param y      destination y
     * @param width  destination width
     * @param height destination height
     * @param border the texture's border width in pixels, the same on both axes
     * @param textureSize the texture's square source size, matching the PNG
     * @return the patches that draw something, corners first
     */
    public static List<Patch> slices(int x, int y, int width, int height, int border, int textureSize) {
        return slices(x, y, width, height, border, border, textureSize, textureSize);
    }

    /**
     * Cuts a destination rectangle into the nine patches of a bordered texture.
     *
     * <p>The destination bands are the four caps at their authored size and the middle stretched to fill the rest. The
     * <em>source</em> bands are the authored border regions of the texture - {@code (0,0,border,border)} for the top-left
     * corner, {@code (border,0,w-2b,border)} for the top edge, and so on - so a stretched edge samples its own authored
     * stripe and nothing outside it. Getting that wrong is what smears the texture: sampling the destination width as a
     * source coordinate reads past the texture and clamps at its edge.</p>
     *
     * <p>A destination smaller than two borders clamps the caps and drops the empty middle band; no patch with a zero or
     * negative size is ever produced, so nothing bleeds and nothing divides by zero.</p>
     *
     * @param x             destination x
     * @param y             destination y
     * @param width         destination width
     * @param height        destination height
     * @param borderX       the horizontal border width of the texture
     * @param borderY       the vertical border width of the texture
     * @param textureWidth  the texture's source width
     * @param textureHeight the texture's source height
     * @return the patches that draw something
     */
    public static List<Patch> slices(int x, int y, int width, int height, int borderX, int borderY, int textureWidth,
                                     int textureHeight) {
        List<Patch> patches = new ArrayList<>(9);
        if (width <= 0 || height <= 0) {
            return patches;
        }
        int capX = Math.max(0, Math.min(Math.min(borderX, textureWidth / 2), width / 2));
        int capY = Math.max(0, Math.min(Math.min(borderY, textureHeight / 2), height / 2));
        int middleWidth = Math.max(0, width - 2 * capX);
        int middleHeight = Math.max(0, height - 2 * capY);
        // Authored source bands: cap, stretched middle, cap.
        int sourceCapX = Math.min(borderX, textureWidth / 2);
        int sourceCapY = Math.min(borderY, textureHeight / 2);
        int sourceMiddleWidth = Math.max(0, textureWidth - 2 * sourceCapX);
        int sourceMiddleHeight = Math.max(0, textureHeight - 2 * sourceCapY);
        int[] destX = {x, x + capX, x + capX + middleWidth};
        int[] destWidth = {capX, middleWidth, capX};
        int[] sourceX = {0, sourceCapX, sourceCapX + sourceMiddleWidth};
        int[] sourceWidth = {sourceCapX, sourceMiddleWidth, sourceCapX};
        int[] destY = {y, y + capY, y + capY + middleHeight};
        int[] destHeight = {capY, middleHeight, capY};
        int[] sourceY = {0, sourceCapY, sourceCapY + sourceMiddleHeight};
        int[] sourceHeight = {sourceCapY, sourceMiddleHeight, sourceCapY};
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 3; column++) {
                Patch patch = new Patch(destX[column], destY[row], destWidth[column], destHeight[row],
                        sourceX[column], sourceY[row], sourceWidth[column], sourceHeight[row]);
                if (patch.visible()) {
                    patches.add(patch);
                }
            }
        }
        return patches;
    }
}
