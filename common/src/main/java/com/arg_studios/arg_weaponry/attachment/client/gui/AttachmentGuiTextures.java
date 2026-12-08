package com.arg_studios.arg_weaponry.attachment.client.gui;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentGuiAssets.Slice;
import net.minecraft.resources.Identifier;

/**
 * The attachment screen's texture identifiers and their nine-slice frames.
 *
 * <p>This is the only place where the artwork meets Minecraft: a path from {@link AttachmentGuiAssets} becomes an
 * {@link Identifier} and a {@link Slice} becomes the caps the renderer blits. Nothing here decides what the screen looks
 * like or where anything goes.</p>
 *
 * <h2>The identifier is a resource key, not a sprite key</h2>
 * <p>{@code GuiGraphicsExtractor#blit} resolves its identifier through {@code TextureManager#getTexture}, so the key is
 * the full resource path with the {@code textures/} prefix <strong>and the {@code .png} extension</strong>, exactly as
 * vanilla writes {@code minecraft:textures/gui/container/inventory.png}. Without the extension the texture manager finds
 * no resource, registers the missing-texture fallback for the unknown key, and every panel draws the black-and-magenta
 * checkerboard.</p>
 *
 * <h2>The artwork</h2>
 * <ul>
 *   <li>{@code panels/panel}, {@code header}, {@code footer}, {@code card} - 128-256 pixel surfaces with a hairline frame
 *   and rounded corners, sliced so the frame stays one pixel wide at every size;</li>
 *   <li>{@code slots/slot_normal}, {@code slot_hover}, {@code slot_selected} - 256x128 row states, the selected one
 *   carrying the purple wash and its soft halo;</li>
 *   <li>{@code attachments/badge} - the "equipped" pill;</li>
 *   <li>{@code decorations/*} - the ARG wordmark, the diagonal marks, the title accent, the hairline, the keycap and the
 *   preview frame;</li>
 *   <li>{@code icons/*} - 256x256 category icons and the badge's tick.</li>
 * </ul>
 */
public final class AttachmentGuiTextures {

    /** The connected surface behind the whole interface. */
    public static final Identifier PANEL = id(AttachmentGuiAssets.PANEL);

    /** The header band. */
    public static final Identifier HEADER = id(AttachmentGuiAssets.HEADER);

    /** The footer band. */
    public static final Identifier FOOTER = id(AttachmentGuiAssets.FOOTER);

    /** An inner card. */
    public static final Identifier CARD = id(AttachmentGuiAssets.CARD);

    /** The seamless technical tile repeated behind the interface. */
    public static final Identifier BACKDROP = id(AttachmentGuiAssets.BACKDROP);

    /** A list row at rest. */
    public static final Identifier SLOT_NORMAL = id(AttachmentGuiAssets.SLOT_NORMAL);

    /** A list row under the pointer. */
    public static final Identifier SLOT_HOVER = id(AttachmentGuiAssets.SLOT_HOVER);

    /** A selected list row. */
    public static final Identifier SLOT_SELECTED = id(AttachmentGuiAssets.SLOT_SELECTED);

    /** The "equipped" pill. */
    public static final Identifier BADGE = id(AttachmentGuiAssets.BADGE);

    /** The ARG wordmark. */
    public static final Identifier LOGO = id(AttachmentGuiAssets.LOGO);

    /** The three diagonal marks beside the branding. */
    public static final Identifier SLASHES = id(AttachmentGuiAssets.SLASHES);

    /** The bright underline below the title. */
    public static final Identifier ACCENT = id(AttachmentGuiAssets.ACCENT);

    /** A hairline between two sections. */
    public static final Identifier DIVIDER = id(AttachmentGuiAssets.DIVIDER);

    /** A keycap for the control bar. */
    public static final Identifier KEY_CHIP = id(AttachmentGuiAssets.KEY_CHIP);

    /** The frame around the model preview. */
    public static final Identifier PREVIEW_FRAME = id(AttachmentGuiAssets.PREVIEW_FRAME);

    /** The wide horizontal scrim that darkens the world on the interface's side of the screen. */
    public static final Identifier SCRIM = id(AttachmentGuiAssets.SCRIM);

    /** The tick inside the "equipped" pill. */
    public static final Identifier CHECK = id(AttachmentGuiAssets.iconPath("check"));

    /** The padlock of a supported attachment the player does not own. */
    public static final Identifier LOCK = id(AttachmentGuiAssets.iconPath("lock"));

    /** The right-pointing chevron of a row that can be entered; mirrored for the left-pointing one. */
    public static final Identifier CHEVRON = id(AttachmentGuiAssets.iconPath("chevron"));

    /** The sliders glyph of the compact settings control. */
    public static final Identifier SETTINGS = id(AttachmentGuiAssets.iconPath("settings"));

    /** The icon shown for a connector or attachment with no specific icon. */
    public static final Identifier FALLBACK_ICON = id(AttachmentGuiAssets.iconPath(null));

    /** The attachment item's inventory icon, referenced by its item model. */
    public static final Identifier ITEM_ICON = id(AttachmentGuiAssets.ITEM_ICON);

    /** The frame of {@link #PANEL}: a twelve-pixel corner drawn from the sheet's forty-eight. */
    public static final Slice PANEL_SLICE = AttachmentGuiAssets.PANEL_SLICE;

    /** The frame of {@link #HEADER} and {@link #FOOTER}. */
    public static final Slice HEADER_SLICE = AttachmentGuiAssets.BAR_SLICE;

    /** The frame of {@link #FOOTER}. */
    public static final Slice FOOTER_SLICE = AttachmentGuiAssets.BAR_SLICE;

    /** The frame of {@link #CARD}: an eight-pixel corner drawn from the sheet's thirty-two. */
    public static final Slice CARD_SLICE = AttachmentGuiAssets.CARD_SLICE;

    /** The frame of every row state. */
    public static final Slice ROW_SLICE = AttachmentGuiAssets.ROW_SLICE;

    /** The frame of the "equipped" pill. */
    public static final Slice BADGE_SLICE = AttachmentGuiAssets.BADGE_SLICE;

    /** The frame of a keycap. */
    public static final Slice KEY_CHIP_SLICE = AttachmentGuiAssets.KEY_CHIP_SLICE;

    /** The wordmark's width divided by its height; the header keeps that ratio when it sizes the logo. */
    public static final float LOGO_ASPECT = AttachmentGuiAssets.LOGO_ASPECT;

    /** The edge length of every category icon, in texels. */
    public static final int ICON_TEXTURE = AttachmentGuiAssets.ICON_TEXTURE;

    private AttachmentGuiTextures() {
    }

    /**
     * Builds the identifier {@code GuiGraphicsExtractor} expects for a plain texture.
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
