package com.arg_studios.arg_weaponry.attachment.client.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The attachment screen's texture paths, icon mapping and nine-slice geometry - with no Minecraft type in sight.
 *
 * <h2>High-definition artwork</h2>
 * <p>Every surface of this screen is an original 32-bit PNG authored at 128-512 pixels and downsampled from a
 * supersampled source, all of it inside this mod's own namespace ({@code arg_weaponry}). Nothing is drawn as a pile of
 * {@code fill}/{@code outline} calls any more: the panels have real hairline frames, rounded corners and soft selection
 * halos, and they stay crisp when the GUI scale shrinks the frame to a couple of screen pixels.</p>
 *
 * <h2>Source pixels versus screen pixels</h2>
 * <p>A nine-slice texture has two independent frame widths. {@link Slice#sourceCapX()} is how many texels of the artwork
 * the corner occupies, and {@link Slice#destCapX()} is how many GUI pixels that corner is drawn into. Keeping them apart
 * is what lets a 256-pixel sheet render a one-pixel hairline: the whole cap region is scaled down, so the authored corner
 * arc and border never smear. Treating the destination width as a source coordinate is exactly what smears a sheet.</p>
 *
 * <h2>Why this class is Minecraft-free</h2>
 * <p>The file names, the icon fallback and the slice maths are asserted headlessly: the assets are checked to exist and
 * to be readable, and the geometry is checked to never overdraw, without a framebuffer. {@link AttachmentGuiTextures}
 * only turns these names into identifiers.</p>
 */
public final class AttachmentGuiAssets {

    /** Directory of the screen's assets, relative to {@code textures/}. */
    public static final String DIRECTORY = "gui/attachments/";

    /** The panels and bars of the interface. */
    public static final String PANELS = DIRECTORY + "panels/";

    /** The row states shared by the slot list and the attachment list. */
    public static final String SLOTS = DIRECTORY + "slots/";

    /** Attachment-specific pieces, such as the equipped badge. */
    public static final String ATTACHMENTS = DIRECTORY + "attachments/";

    /** Wordmark, slashes, accent, hairline, keycap and preview frame. */
    public static final String DECORATIONS = DIRECTORY + "decorations/";

    /** The category icons. */
    public static final String ICONS = DIRECTORY + "icons/";

    /** The connected surface behind the header, the cards and the footer. */
    public static final String PANEL = PANELS + "panel";

    /** The header band. */
    public static final String HEADER = PANELS + "header";

    /** The footer band. */
    public static final String FOOTER = PANELS + "footer";

    /** An inner card: the slot column and the attachment column. */
    public static final String CARD = PANELS + "card";

    /**
     * The seamless technical tile that is repeated behind the interface.
     *
     * <p>It is a separate sheet on purpose: the screen repeats it at a configurable opacity, so it can be edited (or
     * replaced by a different material) without touching any panel.</p>
     */
    public static final String BACKDROP = PANELS + "backdrop";

    /** A list row at rest. */
    public static final String SLOT_NORMAL = SLOTS + "slot_normal";

    /** A list row under the pointer. */
    public static final String SLOT_HOVER = SLOTS + "slot_hover";

    /** A list row that is selected: a purple wash, a bright frame and a soft halo. */
    public static final String SLOT_SELECTED = SLOTS + "slot_selected";

    /** The "equipped" pill. */
    public static final String BADGE = ATTACHMENTS + "badge";

    /** The ARG wordmark. */
    public static final String LOGO = DECORATIONS + "logo";

    /** The three diagonal marks beside the branding. */
    public static final String SLASHES = DECORATIONS + "slashes";

    /** The bright underline below the panel title. */
    public static final String ACCENT = DECORATIONS + "accent";

    /** A hairline that separates two sections of a card. */
    public static final String DIVIDER = DECORATIONS + "divider";

    /** A keycap for the control bar. */
    public static final String KEY_CHIP = DECORATIONS + "key_chip";

    /** The frame around the selected attachment's model preview. */
    public static final String PREVIEW_FRAME = DECORATIONS + "preview_frame";

    /**
     * The horizontal scrim that darkens the world behind and around the interface.
     *
     * <p>It is one wide gradient strip rather than a per-column fill: the reference fades the whole left side of
     * the screen, and a stretched strip is the only way to get that falloff without banding.</p>
     */
    public static final String SCRIM = DECORATIONS + "scrim";

    /** The attachment item's inventory icon, referenced by its item model. */
    public static final String ITEM_ICON = "item/attachment";

    /** The icon used when nothing specific matches. */
    public static final String ICON_FALLBACK = "empty";

    /** The edge length of every file under {@link #ICONS}, in texels. */
    public static final int ICON_TEXTURE = 256;

    /**
     * The frame of {@link #PANEL}: a three-pixel corner drawn from the sheet's twelve.
     *
     * <p>The corners are straight, so the cap only has to cover the hairline frame and the inset line behind it. Every
     * frame in this interface uses the same convention - one drawn pixel from four authored texels - which is what keeps
     * the geometry sharp at any GUI scale.</p>
     */
    public static final Slice PANEL_SLICE = Slice.uniform(3, 12, 256);

    /** The frame of {@link #HEADER} and {@link #FOOTER}: a three-pixel corner from the sheet's twelve. */
    public static final Slice BAR_SLICE = Slice.of(3, 3, 12, 12, 256, 128);

    /** The frame of {@link #CARD}: a three-pixel corner drawn from the sheet's twelve. */
    public static final Slice CARD_SLICE = Slice.uniform(3, 12, 256);

    /**
     * The frame of every row state: a four-pixel corner drawn from the sheet's sixteen.
     *
     * <p>The selected state clips its top-left and bottom-right corners, so its cap has to be wide enough to hold that
     * cut - which is why a row speaks about sixteen authored texels while a panel speaks about twelve.</p>
     */
    public static final Slice ROW_SLICE = Slice.of(4, 4, 16, 16, 256, 128);

    /** The frame of the "equipped" tag. */
    public static final Slice BADGE_SLICE = Slice.of(2, 2, 8, 8, 128, 64);

    /** The frame of a keycap. */
    public static final Slice KEY_CHIP_SLICE = Slice.of(2, 2, 8, 8, 128, 64);

    /** The edge length of {@link #BACKDROP}, in texels; the screen repeats it at exactly this size. */
    public static final int BACKDROP_TILE = 256;

    /** The wordmark's width divided by its height; the header keeps that ratio when it sizes the logo. */
    public static final float LOGO_ASPECT = 415.0F / 160.0F;

    /** Every texture this screen needs, as paths relative to {@code textures/}, without an extension. */
    public static final List<String> ALL = List.of(PANEL, HEADER, FOOTER, CARD, BACKDROP, SLOT_NORMAL, SLOT_HOVER,
            SLOT_SELECTED, BADGE, LOGO, SLASHES, ACCENT, DIVIDER, KEY_CHIP, PREVIEW_FRAME,
            ICONS + "scope", ICONS + "grip", ICONS + "muzzle", ICONS + "barrel", ICONS + "stock", ICONS + "magazine",
            ICONS + "accessory", ICONS + "preset", ICONS + "check", ICONS + "settings", ICONS + "chevron",
            ICONS + "lock", ICONS + ICON_FALLBACK,
            ITEM_ICON);

    private AttachmentGuiAssets() {
    }

    /**
     * @param path a path inside this mod's {@code textures} directory, without the extension
     * @return the resource path, for example {@code textures/gui/attachments/panels/panel.png}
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
            case "scope", "scopes", "sight", "sights", "optic", "optics" -> "scope";
            case "grip", "grips", "underbarrel", "foregrip" -> "grip";
            case "muzzle", "muzzles", "suppressor", "silencer", "compensator", "brake" -> "muzzle";
            case "barrel", "barrels" -> "barrel";
            case "stock", "stocks" -> "stock";
            case "magazine", "magazines", "mag", "ammo" -> "magazine";
            case "accessory", "accessories", "rail", "laser", "light", "tactical" -> "accessory";
            case "preset", "presets" -> "preset";
            case "settings", "scale", "options" -> "settings";
            case "chevron", "arrow", "next" -> "chevron";
            case "lock", "locked" -> "lock";
            default -> ICON_FALLBACK;
        };
    }

    /**
     * @param iconKey an icon file name from {@link #iconKeyFor(String)}
     * @return its path relative to {@code textures/}
     */
    public static String iconPath(String iconKey) {
        return ICONS + (iconKey == null || iconKey.isBlank() ? ICON_FALLBACK : iconKey);
    }

    /**
     * The frame width of one nine-slice sheet, in texels of the artwork and in GUI pixels on screen.
     *
     * @param destCapX      the corner's width when drawn, in GUI pixels
     * @param destCapY      the corner's height when drawn, in GUI pixels
     * @param sourceCapX    the corner's width in the sheet, in texels
     * @param sourceCapY    the corner's height in the sheet, in texels
     * @param textureWidth  the sheet's width, in texels
     * @param textureHeight the sheet's height, in texels
     */
    public record Slice(int destCapX, int destCapY, int sourceCapX, int sourceCapY, int textureWidth,
                        int textureHeight) {

        /**
         * @param destCap     the corner size when drawn, in GUI pixels, the same on both axes
         * @param sourceCap   the corner size in the sheet, in texels, the same on both axes
         * @param textureSize the sheet's square size, in texels
         * @return the slice
         */
        public static Slice uniform(int destCap, int sourceCap, int textureSize) {
            return new Slice(destCap, destCap, sourceCap, sourceCap, textureSize, textureSize);
        }

        /**
         * @param destCapX      the corner's drawn width, in GUI pixels
         * @param destCapY      the corner's drawn height, in GUI pixels
         * @param sourceCapX    the corner's width in the sheet, in texels
         * @param sourceCapY    the corner's height in the sheet, in texels
         * @param textureWidth  the sheet's width, in texels
         * @param textureHeight the sheet's height, in texels
         * @return the slice
         */
        public static Slice of(int destCapX, int destCapY, int sourceCapX, int sourceCapY, int textureWidth,
                               int textureHeight) {
            return new Slice(destCapX, destCapY, sourceCapX, sourceCapY, textureWidth, textureHeight);
        }
    }

    /**
     * One nine-slice patch: where it goes and which part of the sheet it comes from.
     *
     * @param x            destination x
     * @param y            destination y
     * @param width        destination width
     * @param height       destination height
     * @param u            source u, in texels
     * @param v            source v, in texels
     * @param sourceWidth  source width, in texels
     * @param sourceHeight source height, in texels
     */
    public record Patch(int x, int y, int width, int height, int u, int v, int sourceWidth, int sourceHeight) {

        /** @return whether the patch draws anything at all. */
        public boolean visible() {
            return width > 0 && height > 0 && sourceWidth > 0 && sourceHeight > 0;
        }
    }

    /**
     * Cuts a destination rectangle into the nine patches of a {@link Slice}.
     *
     * <p>The destination bands are the four caps at their drawn size and the middle stretched to fill the rest. The
     * <em>source</em> bands are the authored corner regions of the sheet, so a stretched edge samples its own stripe and
     * nothing outside it. A destination smaller than two caps clamps the caps and drops the empty middle band; no patch
     * with a zero or negative size is ever produced.</p>
     *
     * @param x      destination x
     * @param y      destination y
     * @param width  destination width
     * @param height destination height
     * @param slice  the sheet's frame geometry
     * @return the patches that draw something, corners first
     */
    public static List<Patch> slices(int x, int y, int width, int height, Slice slice) {
        List<Patch> patches = new ArrayList<>(9);
        if (slice == null || width <= 0 || height <= 0) {
            return patches;
        }
        int destCapX = clampCap(slice.destCapX(), width);
        int destCapY = clampCap(slice.destCapY(), height);
        int sourceCapX = Math.max(0, Math.min(slice.sourceCapX(), slice.textureWidth() / 2));
        int sourceCapY = Math.max(0, Math.min(slice.sourceCapY(), slice.textureHeight() / 2));
        int middleWidth = Math.max(0, width - 2 * destCapX);
        int middleHeight = Math.max(0, height - 2 * destCapY);
        int sourceMiddleWidth = Math.max(0, slice.textureWidth() - 2 * sourceCapX);
        int sourceMiddleHeight = Math.max(0, slice.textureHeight() - 2 * sourceCapY);
        int[] destX = {x, x + destCapX, x + destCapX + middleWidth};
        int[] destWidth = {destCapX, middleWidth, destCapX};
        int[] sourceX = {0, sourceCapX, sourceCapX + sourceMiddleWidth};
        int[] sourceWidth = {sourceCapX, sourceMiddleWidth, sourceCapX};
        int[] destY = {y, y + destCapY, y + destCapY + middleHeight};
        int[] destHeight = {destCapY, middleHeight, destCapY};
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

    private static int clampCap(int cap, int length) {
        return Math.max(0, Math.min(cap, length / 2));
    }
}

