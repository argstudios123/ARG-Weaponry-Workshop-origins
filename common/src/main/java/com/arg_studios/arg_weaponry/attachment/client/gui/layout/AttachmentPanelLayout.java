package com.arg_studios.arg_weaponry.attachment.client.gui.layout;

/**
 * The geometry of the attachment screen, matching the reference composition.
 *
 * <pre>
 * +-------------------------------------------------------------+   +----------------------+
 * | ARG  WEAPONRY WORKSHOP ORIGINS  ///   ATTACHMENTS           |   | &lt; M100_DMR  1 / 20 &gt; |
 * +-------------------------+-----------------------------------+   +----------------------+
 * | ATTACHMENT SLOTS        | [icon] OPTIC &gt; HWS EXPS3  [Back]   |
 * | +---------------------+ | ATTACHMENT SLOTS (HWS EXPS3) 2 SLOTS|
 * | | icon Stock          | | +-------------------------------+ |
 * | +---------------------+ | | icon Optic Accessory        &gt; | |
 * | | icon Optic      &gt;   | | +-------------------------------+ |
 * | |      HWS EXPS3      | | +-------------------------------+ |
 * | |      Configure (2)  | | | icon Mount                  &gt; | |
 * | +---------------------+ | +-------------------------------+ |
 * | | ...                 | | +-------------------------------+ |
 * | |                     | | | [preview] name, category,     | |
 * | |                     | | |           description, stats  | |
 * +-------------------------+-----------------------------------+
 * | [E] Apply   [R] Remove   [F] Preview   [P] Presets  [Esc] Back |
 * +-------------------------------------------------------------+
 * </pre>
 *
 * <p>Three regions, exactly as the reference lays them out: the slot column on the left, the configuration
 * column beside it (navigation line, option cards, details box), and one full-width control bar under both. The
 * block stops well before the right of the window so the world and the first-person weapon stay visible, and the
 * weapon selector sits at the top-right corner of the screen, outside the block.</p>
 *
 * @param panel          the connected surface behind the header and the two columns
 * @param header         the branding / title bar
 * @param slots          the attachment-slot column
 * @param nav            the category breadcrumb line of the configuration column
 * @param options        the attachment-option section, below {@link #nav}
 * @param details        the selected attachment's box at the bottom of the configuration column
 * @param controls       the full-width control bar
 * @param weaponSelector the floating weapon selector in the top-right corner of the window
 * @param slotRowHeight  the height of one slot card
 * @param optionRowHeight the height of one attachment option card
 * @param padding        the space between a panel's edge and its content
 * @param titleHeight    the height of a section heading line
 */
public record AttachmentPanelLayout(Rect panel, Rect header, Rect slots, Rect nav, Rect options, Rect details,
                                    Rect controls, Rect weaponSelector, int slotRowHeight, int optionRowHeight,
                                    int padding, int titleHeight) {

    /** The share of the window width the interface aims for, matching the reference's left block. */
    public static final double WIDTH_SHARE = 0.56D;

    /** The largest share of the window width the interface may ever take, so the weapon stays prominent. */
    public static final double MAXIMUM_WIDTH_SHARE = 0.66D;

    /** The smallest total width the interface keeps before it simply clips to the window. */
    public static final int MINIMUM_PANEL_WIDTH = 300;

    /**
     * The hard ceiling on the panel's share of the canvas, whatever the component scale asks for: the weapon has to stay
     * visible beside the interface.
     */
    public static final float ELEMENT_WIDTH_CAP = 0.72F;

    public AttachmentPanelLayout {
        if (panel == null || header == null || slots == null || nav == null || options == null || details == null
                || controls == null || weaponSelector == null) {
            throw new IllegalArgumentException("A layout needs all eight regions");
        }
    }

    private static int clamp(int value, int minimum, int maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    /**
     * Computes the layout for one GUI size.
     *
     * @param screenWidth  the GUI width
     * @param screenHeight the GUI height
     * @return the layout
     */
    public static AttachmentPanelLayout of(int screenWidth, int screenHeight) {
        return of(screenWidth, screenHeight, 1.0F);
    }

    /**
     * Computes the layout for one canvas and one component scale.
     *
     * <p>The component scale is applied <em>here</em>, to the dimensions the composition is built from - margins, bar
     * heights, card heights, paddings, title bands and the panel share - while the shares of the canvas stay shares. That is
     * what makes it different from the global zoom, which multiplies the finished composition: a larger element scale makes
     * the components physically bigger inside the same canvas, so fewer rows fit and the text, icons and borders grow with
     * them. At {@code 1.0} the method produces exactly the reference composition.</p>
     *
     * @param screenWidth  the canvas width, in design units
     * @param screenHeight the canvas height, in design units
     * @param elementScale the size of the components relative to the canvas, {@code 1.0} for the reference
     * @return the layout
     */
    public static AttachmentPanelLayout of(int screenWidth, int screenHeight, float elementScale) {
        int width = Math.max(0, screenWidth);
        int height = Math.max(0, screenHeight);
        float e = Float.isFinite(elementScale) && elementScale > 0.0F ? elementScale : 1.0F;
        int margin = clamp(Math.round(Math.min(width, height) * 0.024F * e), 3, Math.max(3, Math.round(20 * e)));
        int available = Math.max(0, width - 2 * margin);
        int floor = Math.min((int) Math.round(MINIMUM_PANEL_WIDTH * e), available);
        int blockWidth = Math.max(0, Math.min(available,
                Math.max(floor, (int) Math.round(width * WIDTH_SHARE * e))));
        int shareCap = (int) Math.floor(width * Math.min(MAXIMUM_WIDTH_SHARE * e, ELEMENT_WIDTH_CAP));
        blockWidth = Math.max(0, Math.min(blockWidth, shareCap - margin));

        int headerHeight = clamp(Math.round(height * 0.087F * e), Math.round(24 * e), Math.round(56 * e));
        int controlsHeight = clamp(Math.round(height * 0.076F * e), Math.round(20 * e), Math.round(48 * e));
        // The reference leaves a wider gutter under the body than above the header, and the control bar is a
        // separate bar rather than the panel's own foot.
        int bottomMargin = clamp(Math.round(height * 0.034F * e), Math.max(2, Math.round(6 * e)),
                Math.round(28 * e));
        int bodyGap = clamp(Math.round(height * 0.024F * e), 2, Math.round(18 * e));
        int gap = Math.max(1, Math.round(2 * e));
        int headerTop = margin;
        int bodyTop = headerTop + headerHeight;
        int controlsTop = Math.max(bodyTop, height - bottomMargin - controlsHeight);
        int bodyBottom = Math.max(bodyTop, controlsTop - bodyGap);

        int padding = clamp(Math.round(blockWidth * 0.009F * e), Math.max(2, Math.round(3 * e)),
                Math.round(9 * e));
        int columnGap = clamp(Math.round(padding * 1.4F), Math.max(2, Math.round(3 * e)),
                Math.round(11 * e));
        int innerWidth = Math.max(0, blockWidth - 2 * padding);
        int slotsWidth = Math.max(0, Math.round(innerWidth * 0.317F));
        int configWidth = Math.max(0, innerWidth - slotsWidth - columnGap);

        int bodyHeight = Math.max(0, bodyBottom - bodyTop);
        // The navigation line and the section heading of the configuration column share one title band in the
        // reference: a breadcrumb row, then the ATTACHMENT SLOTS heading with its count.
        int navHeight = clamp(Math.round(height * 0.062F * e), Math.round(16 * e), Math.round(38 * e));
        int detailsHeight = Math.min(bodyHeight,
                clamp(Math.round(bodyHeight * 0.35F * e), Math.round(40 * e), Math.round(190 * e)));
        int optionsTop = bodyTop + navHeight + gap;
        int optionsBottom = Math.max(optionsTop, bodyBottom - detailsHeight - Math.max(2, Math.round(10 * e)));
        int optionsHeight = Math.max(0, optionsBottom - optionsTop);

        // 52.8 design units of pitch for a card of 50.5, and a slightly taller option card: the reference's rows
        // are almost touching, which is what makes the column read as a stack of cards rather than a list.
        int slotCardHeight = clamp(Math.round(bodyHeight * 0.13F * e), Math.round(20 * e), Math.round(72 * e));
        int optionCardHeight = clamp(Math.round(bodyHeight * 0.132F * e), Math.round(20 * e), Math.round(72 * e));
        int titleHeight = clamp(Math.round(height * 0.062F * e), Math.round(14 * e), Math.round(40 * e));

        Rect header = new Rect(margin, headerTop, blockWidth, headerHeight);
        Rect panel = new Rect(margin, headerTop, blockWidth, Math.max(0, bodyBottom - headerTop));
        Rect slots = new Rect(margin + padding, bodyTop, slotsWidth, bodyHeight);
        Rect nav = new Rect(slots.right() + columnGap, bodyTop, configWidth, navHeight);
        Rect options = new Rect(nav.x(), optionsTop, configWidth, optionsHeight);
        Rect details = new Rect(nav.x(), Math.max(optionsTop, bodyBottom - detailsHeight), configWidth,
                Math.max(0, detailsHeight));
        Rect controls = new Rect(margin, controlsTop, blockWidth, controlsHeight);

        int selectorWidth = clamp(Math.round(width * 0.185F * e), Math.round(84 * e), Math.round(210 * e));
        selectorWidth = Math.min(selectorWidth, Math.max(0, width - (margin + blockWidth) - 2 * margin));
        int selectorHeight = clamp(Math.round(height * 0.058F * e), Math.round(14 * e), Math.round(34 * e));
        Rect weaponSelector = new Rect(width - margin - selectorWidth, headerTop + 1, selectorWidth,
                selectorHeight);

        return new AttachmentPanelLayout(panel, header, slots, nav, options, details, controls, weaponSelector,
                slotCardHeight, optionCardHeight, padding, titleHeight);
    }

    /** @return the rows area of the slot column: below its heading, inside its edge. */
    public Rect slotRows() {
        int inset = rowInset();
        int top = slots.y() + titleHeight;
        return new Rect(slots.x() + inset, top, Math.max(0, slots.width() - 2 * inset),
                Math.max(0, slots.bottom() - inset - top));
    }

    /**
     * The card behind the whole configuration column: the navigation line, the option cards and the details box
     * all sit on this one surface, which is what makes the column read as a single panel in the reference.
     *
     * @return the configuration card's rectangle
     */
    public Rect configCard() {
        int inset = Math.max(1, padding / 3);
        int left = nav.x() - inset;
        int top = nav.y();
        int right = details.right() + inset;
        int bottom = Math.max(details.bottom(), options.bottom()) + inset;
        return new Rect(left, top, Math.max(0, right - left), Math.max(0, bottom - top));
    }

    /** @return the rows area of the option section: below its heading, inside its edge. */
    public Rect optionRows() {
        int inset = rowInset();
        int top = options.y() + titleHeight;
        return new Rect(options.x() + inset, top, Math.max(0, options.width() - 2 * inset),
                Math.max(0, options.bottom() - top));
    }

    /** @return the space between a panel's edge and its content. */
    public int rowInset() {
        return Math.max(2, padding / 2);
    }
}
