package com.arg_studios.arg_weaponry.attachment.client.gui;

import com.arg_studios.arg_weaponry.Constants;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/**
 * The attachment screen's texture assets and the nine-slice drawing they need.
 *
 * <h2>Why textures instead of drawn rectangles</h2>
 * <p>The first version of this screen was pure {@code fill}/{@code outline} calls: cheap, but it read as a prototype. Every
 * surface now comes from an original 32-bit PNG in this mod's own namespace, so the panels have real borders, corner accents
 * and translucent depth, while the layout, the behaviour and the keybindings are exactly what they were.</p>
 *
 * <h2>Nine-slice</h2>
 * <p>A panel has to grow with the window without its border stretching. Each texture is cut into nine patches - four corners
 * at their authored size, four edges stretched along one axis, and a stretched centre - and each patch is blitted from its
 * own source rectangle. {@code slices(int, int, int, int, int)} is the pure geometry behind that: it returns the patches for a
 * destination rectangle, so the edges can be asserted without a framebuffer, and a destination smaller than two borders
 * collapses into a centre patch instead of producing negative sizes.</p>
 *
 * <h2>Assets</h2>
 * <ul>
 *   <li>{@code textures/gui/attachments/panel} - the connected panel surface (48x48, 12-pixel caps);</li>
 *   <li>{@code .../header} - the header and footer bars (24x24, 6-pixel caps);</li>
 *   <li>{@code .../row_normal}, {@code row_hover}, {@code row_selected} - the three list-row states (24x16, 6x4 caps);</li>
 *   <li>{@code .../accent} - the purple stripe under the header;</li>
 *   <li>{@code .../icons/*} - 16x16 connector and attachment icons, with {@link #FALLBACK_ICON} for anything unknown;</li>
 *   <li>{@code textures/item/attachment} - the attachment item's inventory icon (32x32), used by its item model.</li>
 * </ul>
 */
public final class AttachmentGuiTextures {

    /** The connected panel surface. */
    public static final Identifier PANEL = id(AttachmentGuiAssets.PANEL);

    /** The header and footer bar surface. */
    public static final Identifier HEADER = id(AttachmentGuiAssets.HEADER);

    /** The connector sidebar surface. */
    public static final Identifier SIDEBAR = id(AttachmentGuiAssets.SIDEBAR);

    /** A preset chip in its idle state. */
    public static final Identifier CHIP = id(AttachmentGuiAssets.CHIP);

    /** A preset chip that is selected. */
    public static final Identifier CHIP_SELECTED = id(AttachmentGuiAssets.CHIP_SELECTED);

    /** A list row in its normal state. */
    public static final Identifier ROW_NORMAL = id(AttachmentGuiAssets.ROW_NORMAL);

    /** A list row under the pointer. */
    public static final Identifier ROW_HOVER = id(AttachmentGuiAssets.ROW_HOVER);

    /** A list row that is selected. */
    public static final Identifier ROW_SELECTED = id(AttachmentGuiAssets.ROW_SELECTED);

    /** The purple accent stripe. */
    public static final Identifier ACCENT = id(AttachmentGuiAssets.ACCENT);

    /** The icon shown for a connector or attachment with no specific icon. */
    public static final Identifier FALLBACK_ICON = id(AttachmentGuiAssets.iconPath(null));

    /** The attachment item's inventory icon, referenced by its item model. */
    public static final Identifier ITEM_ICON = id(AttachmentGuiAssets.ITEM_ICON);

    /** The border width of {@link #PANEL}, in pixels. */
    public static final int PANEL_BORDER = AttachmentGuiAssets.PANEL_BORDER;

    /** The border width of {@link #HEADER}, in pixels. */
    public static final int HEADER_BORDER = AttachmentGuiAssets.HEADER_BORDER;

    /** The horizontal border width of the row textures, in pixels. */
    public static final int ROW_BORDER_X = AttachmentGuiAssets.ROW_BORDER_X;

    /** The vertical border width of the row textures, in pixels. */
    public static final int ROW_BORDER_Y = AttachmentGuiAssets.ROW_BORDER_Y;

    private AttachmentGuiTextures() {
    }

    /**
     * Builds the identifier {@code GuiGraphicsExtractor} expects for a plain texture.
     *
     * <p>{@code GuiGraphicsExtractor#blit(Identifier, ...)} resolves the argument through
     * {@code TextureManager#getTexture}, i.e. it is a <em>resource</em> key, not a sprite key: the full path with the
     * {@code textures/} prefix <strong>and the {@code .png} extension</strong>, exactly as vanilla writes
     * {@code minecraft:textures/gui/container/inventory.png}. Without the extension the texture manager finds no resource,
     * registers the missing-texture fallback for the unknown key, and every panel draws the black-and-magenta checkerboard.</p>
     *
     * @param path a path inside this mod's {@code textures} directory, without the extension
     * @return the resource identifier of that PNG
     */
    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Constants.MOD_ID, AttachmentGuiAssets.resourcePath(path));
    }

    /**
     * @param category an attachment category or connector slot name, may be {@code null}
     * @return the identifier of the icon for it, or {@link #FALLBACK_ICON}
     */
    public static Identifier iconFor(String category) {
        return id(AttachmentGuiAssets.iconPath(AttachmentGuiAssets.iconKeyFor(category)));
    }
}
