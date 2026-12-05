package com.arg_studios.arg_weaponry.attachment.client.gui.layout;

/**
 * The geometry of the attachment screen.
 *
 * <h2>The shape it lays out</h2>
 * <pre>
 * +-------------------------------------------------------------+
 * | header: ARG    ATTACHMENTS                         weapon    |
 * +----------------------+--------------------------------------+
 * | slots (sidebar)      | available attachments                |   &lt;- world visible
 * |                      |                                      |      to the right
 * +----------------------+--------------------------------------+
 * | selected attachment information                              |
 * +-------------------------------------------------------------+
 * | footer: controls                                             |
 * +-------------------------------------------------------------+
 * </pre>
 *
 * <p>The two upper panels share one background block, so they read as one connected interface - the ArcCW arrangement -
 * and the whole block ends well before the right half of the screen, which is what keeps the world and the first-person
 * weapon visible. Everything is computed from the GUI size, so a small window shrinks the panels instead of pushing the
 * footer off screen.</p>
 *
 * @param header the title/identity bar
 * @param slots  the attachment-slot sidebar
 * @param list   the compatible-attachment list, physically adjacent to the sidebar
 * @param info   the selected attachment's information
 * @param footer the control hints
 */
/**
 * The geometry of the attachment screen.
 *
 * <p>Six rectangles: the header bar, the connector sidebar, the candidate list, the information panel, the preset strip
 * that forms the last line of the information panel, and the footer bar. The strip and the footer are carved out of the
 * existing proportions, so adding presets did not change the approved silhouette.</p>
 */
public record AttachmentPanelLayout(Rect header, Rect slots, Rect list, Rect info, Rect presets, Rect footer) {

    /** The row height of the slot and candidate lists. */
    public static final int ROW_HEIGHT = 12;

    /** The smallest total width the connected panels may take. */
    public static final int MINIMUM_PANEL_WIDTH = 300;

    /** The largest share of the screen width the connected panels may take. */
    public static final double MAXIMUM_WIDTH_SHARE = 0.52D;

    /** The height reserved for the information panel, including the preset strip at its bottom. */
    public static final int INFO_HEIGHT = 90;

    /** The height of the preset strip inside the information panel. */
    public static final int PRESET_HEIGHT = 12;

    /** The height of the header and the footer bars. */
    public static final int BAR_HEIGHT = 14;

    /** The margin between the screen edge and the interface. */
    public static final int MARGIN = 6;

    public AttachmentPanelLayout {
        if (header == null || slots == null || list == null || info == null || footer == null
                || presets == null) {
            throw new IllegalArgumentException("A layout needs all five panels");
        }
    }

    /**
     * Computes the layout for one GUI size.
     *
     * @param screenWidth  the GUI width
     * @param screenHeight the GUI height
     * @return the layout
     */
    public static AttachmentPanelLayout of(int screenWidth, int screenHeight) {
        int margin = Math.min(MARGIN, Math.max(0, Math.min(screenWidth, screenHeight) / 8));
        int totalWidth = (int) Math.min(Math.max(0, screenWidth - 2 * margin),
                Math.max(MINIMUM_PANEL_WIDTH, screenWidth * MAXIMUM_WIDTH_SHARE));
        int sidebarWidth = Math.max(0, (int) (totalWidth * 0.42D));
        int listWidth = Math.max(0, totalWidth - sidebarWidth);

        int availableHeight = Math.max(0, screenHeight - 2 * margin);
        int infoHeight = Math.min(INFO_HEIGHT, Math.max(0, availableHeight / 3));
        int footerTop = margin + availableHeight - BAR_HEIGHT;
        int bodyTop = margin + BAR_HEIGHT;
        int bodyBottom = footerTop - infoHeight;
        int bodyHeight = Math.max(0, bodyBottom - bodyTop);

        Rect header = new Rect(margin, margin, totalWidth, BAR_HEIGHT);
        Rect slots = new Rect(margin, bodyTop, sidebarWidth, bodyHeight);
        Rect list = new Rect(margin + sidebarWidth, bodyTop, listWidth, bodyHeight);
        Rect info = new Rect(margin, bodyBottom, totalWidth, infoHeight);
        Rect footer = new Rect(margin, footerTop, totalWidth, BAR_HEIGHT);
        // The preset strip is the last line of the information panel: no new panel, no new proportions.
        int presetHeight = Math.min(PRESET_HEIGHT, info.height());
        Rect presets = new Rect(info.x(), info.bottom() - presetHeight, info.width(), presetHeight);
        return new AttachmentPanelLayout(header, slots, list, info, presets, footer);
    }

    /** @return the rectangle of the whole connected interface. */
    public Rect panel() {
        int left = header.x();
        int top = header.y();
        int right = header.right();
        int bottom = footer.bottom();
        return new Rect(left, top, right - left, bottom - top);
    }

    /** @return the width of the two connected upper panels together. */
    public int bodyWidth() {
        return slots.width() + list.width();
    }
}
