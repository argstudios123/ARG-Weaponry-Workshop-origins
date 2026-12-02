package com.arg_studios.arg_weaponry.client.hud;

import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig.Anchor;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig.Element;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig.TextBlock;

/**
 * Where a {@link WeaponHudConfig} puts its rectangle and its elements on a given screen.
 *
 * <h2>Rules, so the future editor and every pack agree</h2>
 * <ol>
 *   <li>The HUD rectangle has the configured {@code hud_size}, in GUI pixels.</li>
 *   <li>{@code padding.X_axis} is the horizontal distance to the screen edge the location names; {@code padding.y_axis} the
 *   vertical one. For the bottom locations it is measured from the bottom of the screen, for the top locations from the
 *   top.</li>
 *   <li>An element is placed at {@code origin + (x, y)}, and its {@code size} multiplies the font scale <em>around its own
 *   anchor point</em>, so increasing the size never moves the element's anchor.</li>
 *   <li>A notification ({@code reloading_text}, {@code low_ammo_text_on_crosshair}) is <em>not</em> placed inside the HUD
 *   rectangle: its {@code location} names a point on the <strong>whole GUI</strong> - {@code left}, {@code center} or
 *   {@code right}, at the screen's vertical centre - and its {@code x}/{@code y} are added to that point. A centred
 *   notification with {@code x: 0, y: 0} therefore sits dead centre on the screen whatever corner the HUD itself uses; see
 *   {@link #notificationAnchorX} and {@link #notificationAnchorY}.</li>
 *   <li>An element is <em>not</em> clamped to the screen: a pack that places an element outside its own rectangle gets it
 *   outside, which is what makes a layout predictable - and what the editor will show. Only the HUD rectangle itself is kept
 *   on screen.</li>
 *   <li>If the HUD does not fit the GUI area at all, it is pinned to the top-left corner instead of being drawn partly (or
 *   completely) outside it. That can only happen on a GUI area smaller than the configured {@code hud_size}.</li>
 * </ol>
 *
 * <h2>Coordinates</h2>
 * <p>Everything here is in <strong>GUI-scaled pixels</strong> - the same units {@code GuiGraphicsExtractor} draws in and the
 * units {@code guiWidth()}/{@code guiHeight()} report. The renderer passes those two numbers in, so the same layout lands on
 * the same corner at every GUI scale and every window size without a single multiplication by the scale factor: Minecraft has
 * already applied it.</p>
 *
 * <p>Pure: no Minecraft types, no clock. The renderer measures the text with the fonts and asks this class where the result
 * goes, so every position can be asserted without a game.</p>
 *
 * @param screenWidth  the GUI width the layout was computed for
 * @param screenHeight the GUI height the layout was computed for
 * @param x            the HUD rectangle's left edge
 * @param y            the HUD rectangle's top edge
 * @param width        the HUD rectangle's width
 * @param height       the HUD rectangle's height
 */
public record WeaponHudLayout(int screenWidth, int screenHeight, int x, int y, int width, int height) {

    /**
     * Computes the HUD rectangle for a screen.
     *
     * @param config       the configuration to place
     * @param screenWidth  the GUI width, in GUI pixels
     * @param screenHeight the GUI height, in GUI pixels
     * @return the rectangle, never {@code null}
     */
    public static WeaponHudLayout of(WeaponHudConfig config, int screenWidth, int screenHeight) {
        WeaponHudConfig hud = config == null ? WeaponHudConfig.defaults() : config;
        int width = Math.max(WeaponHudConfig.MIN_DIMENSION, hud.width());
        int height = Math.max(WeaponHudConfig.MIN_DIMENSION, hud.height());
        int left = switch (hud.location()) {
            case BOTTOM_LEFT, TOP_LEFT -> hud.paddingX();
            case BOTTOM_RIGHT, TOP_RIGHT -> screenWidth - hud.paddingX() - width;
        };
        int top = switch (hud.location()) {
            case TOP_LEFT, TOP_RIGHT -> hud.paddingY();
            case BOTTOM_LEFT, BOTTOM_RIGHT -> screenHeight - hud.paddingY() - height;
        };
        return new WeaponHudLayout(screenWidth, screenHeight, clampToScreen(left, width, screenWidth),
                clampToScreen(top, height, screenHeight), width, height);
    }

    /**
     * Moves the whole rectangle by a displacement, which is how {@code inertia} shifts the HUD without touching its anchor.
     *
     * @param dx GUI pixels to move right
     * @param dy GUI pixels to move down
     * @return the moved rectangle, {@code this} when the displacement is zero
     */
    public WeaponHudLayout shifted(int dx, int dy) {
        return dx == 0 && dy == 0 ? this
                : new WeaponHudLayout(screenWidth, screenHeight, x + dx, y + dy, width, height);
    }

    /**
     * @return the same rectangle pulled back inside the GUI area, {@code this} when it already fits
     */
    public WeaponHudLayout clamped() {
        int clampedX = clampToScreen(x, width, screenWidth);
        int clampedY = clampToScreen(y, height, screenHeight);
        return clampedX == x && clampedY == y ? this
                : new WeaponHudLayout(screenWidth, screenHeight, clampedX, clampedY, width, height);
    }

    /**
     * Keeps the HUD rectangle inside the GUI area.
     *
     * <p>A layout that fits is returned unchanged: the anchor and the padding are exactly what the document asked for. Only a
     * layout that would start off-screen (a GUI scale so high, or a window so small, that the HUD does not fit) is moved back,
     * and one that cannot fit at all is pinned to the origin rather than drawn half outside the screen.</p>
     *
     * @param origin the edge the anchor computed, in GUI pixels
     * @param size   the HUD's size along that axis, in GUI pixels
     * @param screen the GUI area's size along that axis, in GUI pixels
     * @return the edge to draw at, never negative
     */
    private static int clampToScreen(int origin, int size, int screen) {
        int highest = Math.max(0, screen - size);
        return Math.max(0, Math.min(origin, highest));
    }

    /** @return the HUD rectangle's right edge, exclusive. */
    public int right() {
        return x + width;
    }

    /** @return the HUD rectangle's bottom edge, exclusive. */
    public int bottom() {
        return y + height;
    }

    /** @return the HUD rectangle's horizontal centre, as the {@code center} anchor uses it. */
    public int centerX() {
        return x + width / 2;
    }

    /**
     * @param element the element to place
     * @return the element's anchor x on the screen
     */
    public int elementX(Element element) {
        return x + (int) Math.round(element.x());
    }

    /**
     * @param element the element to place
     * @return the element's anchor y on the screen, i.e. the top of its text line
     */
    public int elementY(Element element) {
        return y + (int) Math.round(element.y());
    }

    /**
     * The x a notification's anchor point sits at, measured on the <strong>full GUI</strong> rather than on the HUD rectangle.
     *
     * <p>{@code location} names the anchor point: {@code left} is the screen's left edge, {@code center} its horizontal centre
     * and {@code right} its right edge. The document's {@code x} is added afterwards with its own sign, so a positive offset
     * moves the notification right and a negative one moves it left - and because the HUD's own corner plays no part, the same
     * document puts a notification in the same place whether the HUD sits bottom-right or top-left.</p>
     *
     * @param block the notification to place
     * @return the anchor x in GUI pixels, before the text's own width is applied
     */
    public int notificationAnchorX(TextBlock block) {
        int anchor = switch (block.anchor()) {
            case LEFT -> 0;
            case CENTER -> screenWidth / 2;
            case RIGHT -> screenWidth;
        };
        return anchor + (int) Math.round(block.x());
    }

    /**
     * The y a notification's anchor point sits at: the screen's vertical centre, plus the document's {@code y}.
     *
     * <p>A notification's {@code location} only describes horizontal alignment, so the vertical anchor is the middle of the
     * GUI for all three values - which is what makes the shipped {@code low_ammo_text_on_crosshair} appear around the
     * crosshair, since the crosshair is the centre of the screen.</p>
     *
     * @param block the notification to place
     * @return the anchor y in GUI pixels, i.e. the top of the text line
     */
    public int notificationAnchorY(TextBlock block) {
        return screenHeight / 2 + (int) Math.round(block.y());
    }

    /**
     * Turns an anchor and a measured text width into the left edge the text is drawn at.
     *
     * @param anchorX the anchor position, i.e. {@link #elementX} for an element or {@link #notificationAnchorX} for a
     *                notification
     * @param width   the text width in GUI pixels, unscaled
     * @param size    the scale the text is drawn at
     * @param anchor  the anchor to apply
     * @return the left edge of the drawn text
     */
    public static int anchorLeft(int anchorX, int width, double size, Anchor anchor) {
        double scaled = width * Math.max(0.0, size);
        return switch (anchor) {
            case LEFT -> anchorX;
            case CENTER -> (int) Math.round(anchorX - scaled / 2.0);
            case RIGHT -> (int) Math.round(anchorX - scaled);
        };
    }

    /**
     * The four edges a texture covering the HUD rectangle is drawn between.
     *
     * <p>{@code GuiGraphicsExtractor.blit} takes edges - {@code (x0, y0, x1, y1)} - and not an origin plus a size, so this is
     * the single place that turns the rectangle into the values the extractor expects. It is public and pure so a test can pin
     * the exact numbers; passing a width where the extractor expects {@code x1} silently draws nothing.</p>
     *
     * @param layout the placed HUD rectangle
     * @return {@code {x0, y0, x1, y1}}
     */
    public static int[] textureEdges(WeaponHudLayout layout) {
        return new int[]{layout.x(), layout.y(), layout.right(), layout.bottom()};
    }

    /**
     * Advances a smoothed value towards its target, the way {@code inertia} is applied to the HUD's origin.
     *
     * <p>{@code inertia} is a number of ticks: {@code 0} snaps, {@code 2.5} takes a couple of ticks to catch up. The step is
     * frame-rate independent (the closed form of an exponential approach), so a 30 fps client and a 240 fps client settle at
     * the same speed, and it never overshoots.</p>
     *
     * @param current the current value
     * @param target  the value to move towards
     * @param inertia the configured inertia in ticks; {@code 0} or less snaps
     * @param delta   the frame time in seconds
     * @return the new value
     */
    public static double approach(double current, double target, double inertia, double delta) {
        if (!Double.isFinite(current)) {
            return target;
        }
        if (!Double.isFinite(target)) {
            return current;
        }
        if (!(inertia > 0.0) || !(delta > 0.0)) {
            return target;
        }
        double timeConstant = Math.max(1.0E-3, inertia / 20.0);
        double alpha = Math.min(1.0, Math.max(0.0, 1.0 - Math.exp(-delta / timeConstant)));
        double next = current + (target - current) * alpha;
        return Math.abs(target - next) < 0.5 ? target : next;
    }
}
