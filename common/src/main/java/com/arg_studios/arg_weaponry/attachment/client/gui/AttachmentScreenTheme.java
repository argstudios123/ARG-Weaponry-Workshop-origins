package com.arg_studios.arg_weaponry.attachment.client.gui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The attachment screen's palette and its small text and marker helpers.
 *
 * <p>Dedicated to this one screen: no other interface reads these colours, and changing them cannot affect the HUD, the
 * display editor or any vanilla screen. The palette is the reference design's: a near-black charcoal interface, a violet
 * accent used only for selection, focus and emphasis, off-white primary text and muted grey secondary text, with green and
 * red reserved for the direction of a stat change.</p>
 */
public final class AttachmentScreenTheme {

    /** Primary text. */
    public static final int TEXT = 0xFFF2ECFA;

    /** Secondary text: brands, section titles, action names. */
    public static final int TEXT_SECONDARY = 0xFFA99DBD;

    /** Muted text: empty states, hints. */
    public static final int TEXT_MUTED = 0xFF7C7290;

    /** Emphasised violet text: the selected row's name, an equipped attachment. */
    public static final int TEXT_ACCENT = 0xFFD9ADFF;

    /** The selection violet, used for the accent line and the keycaps' frames. */
    public static final int ACCENT = 0xFFB06CF0;

    /** A beneficial stat change. */
    public static final int POSITIVE = 0xFF63E39B;

    /** A detrimental stat change. */
    public static final int NEGATIVE = 0xFFFF8091;

    /** A refusal or warning. */
    public static final int WARNING = 0xFFFFA45C;

    /**
     * The opacity every glyph is drawn at this frame, {@code 0}-{@code 1}.
     *
     * <p>Set once per frame by the screen while the interface fades in or out. It is a compositor value, not a colour: the
     * caller keeps passing the theme's own colours, and this factor is multiplied into their alpha here, so no screen code
     * has to know that a transition is running.</p>
     */
    private static float fade = 1.0F;

    /**
     * The pose scale the whole composition is drawn with this frame.
     *
     * <p>Glyphs are laid out in design units and then magnified by this factor. Snapping their origin to a window pixel
     * through this value is what stops a fractional canvas scale from sampling the atlas between texels.</p>
     */
    private static float canvasScale = 1.0F;

    private AttachmentScreenTheme() {
    }

    /**
     * Sets the opacity every subsequent glyph uses.
     *
     * @param opacity {@code 0} to draw nothing, {@code 1} for the authored colours
     */
    public static void setFade(float opacity) {
        fade = Float.isFinite(opacity) ? Math.max(0.0F, Math.min(1.0F, opacity)) : 1.0F;
    }

    /** @return the opacity this frame's glyphs are drawn at. */
    public static float fade() {
        return fade;
    }

    /**
     * Records the pose scale the composition is drawn with this frame, so glyph origins can snap to window pixels.
     *
     * @param scale the canvas zoom, {@code 1} for design units that already match the window
     */
    public static void setCanvasScale(float scale) {
        canvasScale = Float.isFinite(scale) && scale > 0.01F ? scale : 1.0F;
    }

    /** @return the composition zoom this frame. */
    public static float canvasScale() {
        return canvasScale;
    }

    /**
     * @param design a coordinate in design units
     * @return that coordinate snapped so the glyph origin lands on a window pixel after the canvas scale
     */
    public static float snap(float design) {
        return Math.round(design * canvasScale) / canvasScale;
    }

    /**
     * @param colour an ARGB colour
     * @return the colour with the frame's fade multiplied into its alpha
     */
    public static int faded(int colour) {
        if (fade >= 0.999F) {
            return colour;
        }
        int alpha = Math.round(((colour >>> 24) & 0xFF) * fade);
        return (alpha << 24) | (colour & 0x00FFFFFF);
    }

    /**
     * Draws a line of text without the vanilla drop shadow: the panels are dark, so the shadow only made the small type
     * muddy.
     *
     * @param graphics the extractor of the frame
     * @param font     the font
     * @param value    the text, may be {@code null}
     * @param x        the left edge
     * @param y        the top edge
     * @param colour   the ARGB colour
     */
    public static void text(GuiGraphicsExtractor graphics, Font font, String value, int x, int y, int colour) {
        if (value == null || value.isEmpty()) {
            return;
        }
        graphics.pose().pushMatrix();
        graphics.pose().translate(snap(x), snap(y));
        graphics.text(font, value, 0, 0, faded(colour), false);
        graphics.pose().popMatrix();
    }

    /**
     * Draws an upper-case heading with extra letter spacing, which is what makes the vanilla font read as a modern
     * interface title instead of a chat line.
     *
     * @param graphics the extractor of the frame
     * @param font     the font
     * @param value    the text, upper-cased here
     * @param x        the left edge
     * @param y        the top edge
     * @param colour   the ARGB colour
     * @param spacing  extra pixels between two glyphs
     */
    public static void heading(GuiGraphicsExtractor graphics, Font font, String value, int x, int y, int colour,
                               int spacing) {
        if (value == null || value.isEmpty()) {
            return;
        }
        String upper = value.toUpperCase(Locale.ROOT);
        int cursor = x;
        for (int index = 0; index < upper.length(); index++) {
            String glyph = String.valueOf(upper.charAt(index));
            graphics.text(font, glyph, cursor, y, faded(colour), false);
            cursor += font.width(glyph) + spacing;
        }
    }

    /**
     * @param font    the font
     * @param value   the text
     * @param spacing extra pixels between two glyphs
     * @return how wide {@link #heading} would draw it
     */
    public static int headingWidth(Font font, String value, int spacing) {
        if (value == null || value.isEmpty()) {
            return 0;
        }
        String upper = value.toUpperCase(Locale.ROOT);
        int width = 0;
        for (int index = 0; index < upper.length(); index++) {
            width += font.width(String.valueOf(upper.charAt(index))) + spacing;
        }
        return Math.max(0, width - spacing);
    }


    /**
     * @param font  the font
     * @param text  the text to show
     * @param width the available width
     * @return the text, truncated with an ellipsis when it does not fit
     */
    public static String fit(Font font, String text, int width) {
        if (text == null || width <= 0) {
            return "";
        }
        if (font.width(text) <= width) {
            return text;
        }
        String ellipsis = "...";
        int available = Math.max(0, width - font.width(ellipsis));
        int end = text.length();
        while (end > 0 && font.width(text.substring(0, end)) > available) {
            end--;
        }
        return text.substring(0, end).stripTrailing() + ellipsis;
    }

    /**
     * Wraps a message into at most {@code maxLines} lines, so a long description cannot overflow its card.
     *
     * @param font     the font
     * @param value    the message, may be {@code null}
     * @param width    the available width in pixels
     * @param maxLines how many lines to produce at most
     * @return the wrapped lines, empty when there is nothing to show
     */
    public static List<String> wrap(Font font, String value, int width, int maxLines) {
        List<String> lines = new ArrayList<>();
        if (value == null || value.isBlank() || width <= 0 || maxLines <= 0) {
            return lines;
        }
        StringBuilder current = new StringBuilder();
        for (String word : value.trim().split("\\s+")) {
            String candidate = current.isEmpty() ? word : current + " " + word;
            if (font.width(candidate) <= width) {
                current.setLength(0);
                current.append(candidate);
                continue;
            }
            if (!current.isEmpty()) {
                lines.add(current.toString());
                current.setLength(0);
                if (lines.size() == maxLines) {
                    lines.set(maxLines - 1, fit(font, lines.get(maxLines - 1) + " " + word, width));
                    return lines;
                }
            }
            if (font.width(word) > width) {
                lines.add(fit(font, word, width));
                if (lines.size() == maxLines) {
                    return lines;
                }
            } else {
                current.append(word);
            }
        }
        if (!current.isEmpty() && lines.size() < maxLines) {
            lines.add(current.toString());
        }
        return lines;
    }


    /**
     * @param font  the font
     * @param value the text
     * @param scale the multiplier it is drawn with
     * @return how wide it will be on screen
     */
    public static int scaledWidth(Font font, String value, float scale) {
        return value == null || value.isEmpty() ? 0 : Math.round(font.width(value) * scale);
    }

    /**
     * @param font  the font
     * @param scale the multiplier it is drawn with
     * @return the line height it occupies on screen
     */
    public static int scaledLineHeight(Font font, float scale) {
        return Math.round(font.lineHeight * scale);
    }

    /**
     * Draws text at a multiple of its authored size.
     *
     * <p>The reference sets its headings and names noticeably larger than its body text. Scaling the glyphs through the
     * pose keeps that hierarchy with the font the game already has, and keeps the measurement in one place so a future
     * custom typeface only has to change the font, not every call site.</p>
     *
     * @param graphics the extractor of the frame
     * @param font     the font
     * @param value    the text, may be {@code null}
     * @param x        the left edge
     * @param y        the top edge
     * @param scale    the multiplier, {@code 1} for the authored size
     * @param colour   the ARGB colour
     */
    /**
     * Draws one line of text that the font has already split, at a multiple of the authored size.
     *
     * <p>A {@code FormattedCharSequence} is a prepared line: it carries the styles and the exact glyph order Minecraft's
     * renderer expects, and it has no readable {@code toString()}. Converting one to a string and drawing that prints the
     * implementation's class name - the {@code FormattedCharSequence$Lambda...} that used to appear under an empty slot and
     * in the details box. This overload hands the sequence straight to the text renderer instead, so formatting survives and
     * nothing about the implementation can reach the screen.</p>
     *
     * @param graphics the extractor of the frame
     * @param font     the font
     * @param value    the prepared line, may be {@code null}
     * @param x        the left edge
     * @param y        the top edge
     * @param scale    the multiplier, {@code 1} for the authored size
     * @param colour   the ARGB colour
     */
    public static void scaledText(GuiGraphicsExtractor graphics, Font font,
                                  net.minecraft.util.FormattedCharSequence value, int x, int y, float scale,
                                  int colour) {
        if (value == null) {
            return;
        }
        float drawX = snap(x);
        float drawY = snap(y);
        if (Math.abs(scale - 1.0F) < 0.01F) {
            graphics.text(font, value, Math.round(drawX), Math.round(drawY), faded(colour), false);
            return;
        }
        graphics.pose().pushMatrix();
        graphics.pose().translate(drawX, drawY);
        graphics.pose().scale(scale, scale);
        graphics.text(font, value, 0, 0, faded(colour), false);
        graphics.pose().popMatrix();
    }

    public static void scaledText(GuiGraphicsExtractor graphics, Font font, String value, int x, int y, float scale,
                                  int colour) {
        if (value == null || value.isEmpty()) {
            return;
        }
        float drawX = snap(x);
        float drawY = snap(y);
        if (Math.abs(scale - 1.0F) < 0.01F) {
            graphics.text(font, value, Math.round(drawX), Math.round(drawY), faded(colour), false);
            return;
        }
        graphics.pose().pushMatrix();
        graphics.pose().translate(drawX, drawY);
        graphics.pose().scale(scale, scale);
        graphics.text(font, value, 0, 0, faded(colour), false);
        graphics.pose().popMatrix();
    }

    /**
     * @param font  the font
     * @param value the text
     * @param left  the left edge of the box
     * @param width the box width
     * @param scale the multiplier it is drawn with
     * @return the x that centres the text in that box
     */
    public static int centeredX(Font font, String value, int left, int width, float scale) {
        int textWidth = scaledWidth(font, value, scale);
        return left + Math.max(0, (width - textWidth) / 2);
    }

    /**
     * @param font   the font
     * @param top    the top of the box
     * @param height the box height
     * @param scale  the multiplier it is drawn with
     * @return the y that centres one line of text in that box
     */
    public static int centeredY(Font font, int top, int height, float scale) {
        return top + Math.max(0, (height - scaledLineHeight(font, scale)) / 2);
    }

    /**
     * Draws one line of text centred in a box, both horizontally and vertically.
     *
     * @param graphics the extractor of the frame
     * @param font     the font
     * @param value    the text, may be {@code null}
     * @param left     the left edge of the box
     * @param top      the top edge of the box
     * @param width    the box width
     * @param height   the box height
     * @param scale    the multiplier, {@code 1} for the authored size
     * @param colour   the ARGB colour
     */
    public static void scaledTextCentered(GuiGraphicsExtractor graphics, Font font, String value, int left, int top,
                                          int width, int height, float scale, int colour) {
        if (value == null || value.isEmpty() || width <= 0) {
            return;
        }
        scaledText(graphics, font, value, centeredX(font, value, left, width, scale),
                centeredY(font, top, height, scale), scale, colour);
    }


    /**
     * Draws an upper-case heading with extra letter spacing at a multiple of the authored size.
     *
     * <p>The reference's title is tracked out - the gaps between its letters are as much of its character as the
     * glyphs are - so the title cannot be drawn as one string. Measuring and drawing share this pair of helpers, so a
     * centred title stays centred at every scale.</p>
     *
     * @param graphics the extractor of the frame
     * @param font     the font
     * @param value    the text, upper-cased here
     * @param x        the left edge
     * @param y        the top edge
     * @param scale    the multiplier, {@code 1} for the authored size
     * @param colour   the ARGB colour
     * @param spacing  extra pixels between two glyphs
     */
    public static void scaledHeading(GuiGraphicsExtractor graphics, Font font, String value, int x, int y,
                                     float scale, int colour, int spacing) {
        if (value == null || value.isEmpty()) {
            return;
        }
        String upper = value.toUpperCase(Locale.ROOT);
        int cursor = x;
        for (int index = 0; index < upper.length(); index++) {
            String glyph = String.valueOf(upper.charAt(index));
            scaledText(graphics, font, glyph, cursor, y, scale, colour);
            cursor += scaledWidth(font, glyph, scale) + spacing;
        }
    }

    /**
     * @param font    the font
     * @param value   the text
     * @param scale   the multiplier it is drawn with
     * @param spacing extra pixels between two glyphs
     * @return the width {@link #scaledHeading} will occupy
     */
    public static int scaledHeadingWidth(Font font, String value, float scale, int spacing) {
        if (value == null || value.isEmpty()) {
            return 0;
        }
        String upper = value.toUpperCase(Locale.ROOT);
        int width = 0;
        for (int index = 0; index < upper.length(); index++) {
            width += scaledWidth(font, String.valueOf(upper.charAt(index)), scale);
            if (index < upper.length() - 1) {
                width += spacing;
            }
        }
        return width;
    }

    /**
     * @param font      the font
     * @param value     the text
     * @param width     the width it has to fit
     * @param preferred the scale wanted if it fits
     * @return the largest scale at or below {@code preferred} at which the text fits
     */
    public static float fittedScale(Font font, String value, int width, float preferred) {
        if (value == null || value.isEmpty() || width <= 0) {
            return preferred;
        }
        int authored = font.width(value);
        if (authored <= 0) {
            return preferred;
        }
        return Math.max(0.6F, Math.min(preferred, width / (float) authored));
    }

    /**
     * Wraps a paragraph so that every produced line fits a width measured in <em>scaled</em> pixels.
     *
     * <p>{@link #wrap(Font, String, int, int)} measures at the font's authored size, which is the size a line is drawn
     * at when it is passed straight to the renderer. A screen that draws its text larger has to give the wrapper the
     * width it will really occupy, or every line comes out wider than the box by exactly that factor - which is how a
     * description ends up hanging over the edge of its panel. This overload is that conversion, in one place.</p>
     *
     * @param font     the font
     * @param value    the paragraph, may be {@code null}
     * @param width    the available width on screen, in GUI pixels
     * @param scale    the multiplier the lines will be drawn with
     * @param maxLines how many lines to produce at most
     * @return the wrapped lines, empty when there is nothing to show
     */
    public static List<String> scaledWrap(Font font, String value, int width, float scale, int maxLines) {
        return wrap(font, value, Math.max(1, Math.round(width / Math.max(0.01F, scale))), maxLines);
    }

    /**
     * Truncates a string so that it fits a width once scaled.
     *
     * @param font  the font
     * @param text  the text
     * @param width the available width on screen
     * @param scale the multiplier it is drawn with
     * @return the text, ellipsised when needed
     */
    public static String scaledFit(Font font, String text, int width, float scale) {
        return fit(font, text, Math.max(1, Math.round(width / Math.max(0.01F, scale))));
    }

    /**
     * Draws the small triangle that marks the direction of a stat change.
     *
     * @param graphics the extractor of the frame
     * @param x        the left edge of the triangle's bounding box
     * @param y        the top edge
     * @param size     the triangle's height in pixels; its width is {@code 2 * size - 1}
     * @param up       whether the point faces up
     * @param colour   the ARGB colour
     */
    public static void arrow(GuiGraphicsExtractor graphics, int x, int y, int size, boolean up, int colour) {
        if (graphics == null || size <= 0) {
            return;
        }
        for (int row = 0; row < size; row++) {
            int half = up ? row : size - 1 - row;
            int centre = x + size - 1;
            graphics.fill(centre - half, y + row, centre + half + 1, y + row + 1, faded(colour));
        }
    }
}
