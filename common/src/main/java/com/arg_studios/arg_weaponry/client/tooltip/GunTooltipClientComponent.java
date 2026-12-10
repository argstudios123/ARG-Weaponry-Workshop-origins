package com.arg_studios.arg_weaponry.client.tooltip;

import com.arg_studios.arg_weaponry.features.tooltip.GunTooltip;
import com.arg_studios.arg_weaponry.features.tooltip.GunTooltipBuilder;
import com.arg_studios.arg_weaponry.features.tooltip.GunTooltipBuilder.Kind;
import com.arg_studios.arg_weaponry.features.tooltip.GunTooltipBuilder.Plan;
import com.arg_studios.arg_weaponry.features.tooltip.GunTooltipBuilder.Row;
import com.arg_studios.arg_weaponry.features.tooltip.GunTooltipLayout;
import com.arg_studios.arg_weaponry.features.tooltip.GunTooltipLayout.Line;
import com.arg_studios.arg_weaponry.features.tooltip.GunTooltipLayout.Placed;
import com.arg_studios.arg_weaponry.item.ItemDisplayName;
import com.arg_studios.arg_weaponry.item.ItemNames;
import com.arg_studios.arg_weaponry.item.WeaponItem;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Draws the gun tooltip as one flat picture: a dark panel with a purple strip on top, the header, the stat columns with
 * their thin bars, dividers, the attachment list, the description and the Shift hint.
 *
 * <p>Nothing here decides a coordinate on its own. The panel is measured once by {@link GunTooltipLayout} from the real
 * font, and every row, column and bar is drawn at the place that measurement produced, so a long value or a long
 * description widens the panel instead of drawing outside it.</p>
 */
public final class GunTooltipClientComponent implements ClientTooltipComponent {

    /** The panel background. */
    private static final int BACKGROUND = 0x120A1E;

    /** The accent of the top strip, the section headers and the type tag. */
    private static final int ACCENT = 0xA070FF;

    /** The colour of the pack name. */
    private static final int MUTED = 0x7E7396;

    /** The colour of a divider. */
    private static final int DIVIDER = 0x3A2A55;

    /** The colour of the tracked part of a bar. */
    private static final int TRACK = 0x3A2A55;

    /** Resolves a display name through the game's language file, or {@code null} when the key is untranslated. */
    private static final GunTooltipBuilder.Names NAMES = (key, fallback) ->
            Language.getInstance().has(key) ? Component.translatable(key).getString() : null;

    private final String title;

    private final boolean titleBold;

    private final boolean titleItalic;

    private final int titleRgb;

    private final String typeTag;

    private final boolean tagBold;

    private final boolean tagItalic;

    private final int tagRgb;

    private final String packName;

    private Plan plan;

    private List<Line> lines;

    /** The measured panel, computed once per plan because a tooltip is measured and drawn from the same instance. */
    private GunTooltipLayout.Layout layout;

    public GunTooltipClientComponent(Plan plan) {
        this.plan = plan;
        this.title = title(plan);
        this.titleBold = plan.header().bold();
        this.titleItalic = plan.header().italic();
        this.titleRgb = plan.header().rgb();
        this.typeTag = tagText(plan);
        this.tagBold = plan.tag() != null && plan.tag().bold();
        this.tagItalic = plan.tag() != null && plan.tag().italic();
        this.tagRgb = plan.tag() == null ? GunTooltip.DEFAULT_TYPE_TAG_RGB : plan.tag().rgb();
        this.packName = packName(plan);
        this.lines = lines(plan);
    }

    @Override
    public int getWidth(Font font) {
        return layout(font).width();
    }

    @Override
    public int getHeight(Font font) {
        return layout(font).height();
    }

    /**
     * @param font the font every width is measured with
     * @return the measured panel
     */
    private GunTooltipLayout.Layout layout(Font font) {
        refresh();
        if (layout == null) {
            layout = GunTooltipLayout.layout(title, titleBold, typeTag, tagBold, packName, lines, widths(font));
        }
        return layout;
    }

    /**
     * Re-plans the tooltip when the Shift key differs from the state the plan was built with.
     *
     * <p>The plan is made by the item, which reads Shift when the game asks for the tooltip. A tooltip that is built once
     * and then reused - a screen that only rebuilds its tooltip when the hovered item changes, or a component caught
     * between frames - would keep the rows of the state it was built in, which is exactly how the "Hold Shift" hint can
     * survive the key press. Reading the key here, while drawing, removes that dependency on the caller.</p>
     */
    private void refresh() {
        boolean shift = shiftDown();
        if (shift == plan.shiftDown()) {
            return;
        }
        WeaponItem weapon = weaponOf(plan);
        WeaponDefinition definition = weapon == null ? null : weapon.definition();
        if (definition == null) {
            return;
        }
        Plan replanned = GunTooltipBuilder.plan(definition, shift, Language.getInstance()::has, NAMES);
        if (replanned == null) {
            return;
        }
        boolean sameRows = replanned.rows().equals(plan.rows());
        plan = replanned;
        if (!sameRows) {
            lines = lines(replanned);
            layout = null;
        }
    }

    /**
     * @return whether the player is holding either Shift key
     */
    private static boolean shiftDown() {
        return InputConstants.isKeyDown(InputConstants.KEY_LSHIFT)
                || InputConstants.isKeyDown(InputConstants.KEY_RSHIFT);
    }

    @Override
    public void extractImage(Font font, int x, int y, int width, int height, GuiGraphicsExtractor graphics) {
        GunTooltipLayout.Layout panel = layout(font);
        int left = x;
        int right = x + panel.width();
        int top = y;
        graphics.fill(left, top, right, top + panel.height(), 0xFF000000 | BACKGROUND);
        graphics.fill(left, top, right, top + GunTooltipLayout.STRIP_HEIGHT, 0xFF000000 | ACCENT);

        graphics.text(font, styled(title, titleBold, titleItalic), left + GunTooltipLayout.PAD, top + panel.titleY(),
                0xFF000000 | titleRgb, true);
        if (typeTag != null && panel.hasTag()) {
            graphics.text(font, styled(typeTag, tagBold, tagItalic), left + panel.tagX(), top + panel.titleY(),
                    0xFF000000 | tagRgb, true);
        }
        if (panel.hasPack()) {
            graphics.text(font, packName, left + GunTooltipLayout.PAD, top + panel.packY(), 0xFF000000 | MUTED,
                    false);
        }

        for (Placed row : panel.rows()) {
            drawRow(font, graphics, panel, row, left, right, top);
        }
    }

    private void drawRow(Font font, GuiGraphicsExtractor graphics, GunTooltipLayout.Layout panel, Placed row, int left,
                         int right, int top) {
        int rowY = top + row.y();
        switch (row.kind()) {
            case DIVIDER -> graphics.fill(left + GunTooltipLayout.PAD, rowY + GunTooltipLayout.DIVIDER_OFFSET,
                    right - GunTooltipLayout.PAD, rowY + GunTooltipLayout.DIVIDER_OFFSET + 1, 0xFF000000 | DIVIDER);
            case SECTION -> drawSection(font, graphics, row, left, rowY);
            case ITEM -> graphics.text(font, row.label(), left + GunTooltipLayout.PAD + GunTooltipLayout.ITEM_INDENT,
                    rowY, 0xFF000000 | row.valueRgb(), false);
            case HINT -> graphics.text(font, row.label(), left + GunTooltipLayout.PAD, rowY,
                    0xFF000000 | row.labelRgb(), false);
            case WEAPONS -> {
                // Only the attachment tooltip emits a grid; the gun tooltip never does.
            }
            case DESCRIPTION -> {
                int lineY = rowY;
                for (String value : row.valueLines()) {
                    graphics.text(font, value, left + GunTooltipLayout.PAD, lineY, 0xFF000000 | row.labelRgb(), false);
                    lineY += GunTooltipLayout.LINE;
                }
            }
            case STAT -> drawStat(font, graphics, panel, row, left, rowY);
        }
    }

    /**
     * Draws a section header one letter at a time, with one extra pixel between the letters.
     *
     * <p>A small, airy, non-bold header keeps it below the bold white title in the hierarchy, and the extra pixel of tracking
     * is what makes it read as a label rather than as another line of text. The width the layout reserved for it is measured
     * with the same tracking, so it still fits.</p>
     */
    private void drawSection(Font font, GuiGraphicsExtractor graphics, Placed row, int left, int rowY) {
        int x = left + GunTooltipLayout.PAD;
        for (char letter : row.label().toCharArray()) {
            String text = String.valueOf(letter);
            graphics.text(font, text, x, rowY, 0xFF000000 | row.labelRgb(), false);
            x += font.width(text) + GunTooltipLayout.SECTION_LETTER_SPACING;
        }
    }

    private void drawStat(Font font, GuiGraphicsExtractor graphics, GunTooltipLayout.Layout panel, Placed row, int left,
                          int rowY) {
        graphics.text(font, row.label(), left + GunTooltipLayout.PAD, rowY, 0xFF000000 | row.labelRgb(), false);
        int valueY = row.valueBelowLabel() ? rowY + GunTooltipLayout.LINE : rowY;
        for (String value : row.valueLines()) {
            graphics.text(font, value, left + panel.valueX(), valueY, 0xFF000000 | row.valueRgb(), false);
            valueY += GunTooltipLayout.LINE;
        }
        if (row.barFilled() >= 0) {
            int barX = left + panel.barX();
            int barY = (row.valueBelowLabel() ? rowY + GunTooltipLayout.LINE : rowY) + GunTooltipLayout.BAR_OFFSET;
            graphics.fill(barX, barY, barX + GunTooltipLayout.BAR_WIDTH, barY + GunTooltipLayout.BAR_HEIGHT,
                    0xFF000000 | TRACK);
            int filled = row.barFilled() * GunTooltipLayout.BAR_WIDTH / GunTooltipBuilder.BAR_SEGMENTS;
            if (filled > 0) {
                graphics.fill(barX, barY, barX + filled, barY + GunTooltipLayout.BAR_HEIGHT,
                        0xFF000000 | row.barColor());
            }
        }
    }

    /**
     * @param plan the planned tooltip
     * @return the title text: the block's own key when it declares one and the language has it, otherwise the item name
     */
    private static String title(Plan plan) {
        String override = plan.header().overrideKey();
        if (override != null && Language.getInstance().has(override)) {
            return Component.translatable(override).getString();
        }
        return ItemNames.of(plan.titleKey(), plan.titleFallback()).getString();
    }

    /**
     * @param plan the planned tooltip
     * @return the type tag as authored, upper cased only when the block asks for it, or {@code null} when it has none
     */
    private static String tagText(Plan plan) {
        if (plan.tag() == null || !Language.getInstance().has(plan.tag().key())) {
            return null;
        }
        String text = Component.translatable(plan.tag().key()).getString();
        return plan.tag().uppercase() ? text.toUpperCase(Locale.ROOT) : text;
    }

    /**
     * @param text   the text
     * @param bold   whether it is bold
     * @param italic whether it is italic
     * @return the component {@link #widths(Font)} and the drawing both use
     */
    private static Component styled(String text, boolean bold, boolean italic) {
        MutableComponent component = Component.literal(text);
        if (bold) {
            component = component.withStyle(ChatFormatting.BOLD);
        }
        if (italic) {
            component = component.withStyle(ChatFormatting.ITALIC);
        }
        return component;
    }

    /**
     * @param font the font
     * @return a measurer that accounts for bold text, which is wider than the plain font width
     */
    private static GunTooltipLayout.Widths widths(Font font) {
        return (text, bold) -> bold ? font.width(styled(text, true, false)) : font.width(text);
    }

    /**
     * Resolves the pack's display name from the weapon's own content pack.
     *
     * <p>{@code pack_id.json} declares it as {@code pack_name}, which is either a translation key or a display name; that is
     * the same field the creative tab shows. The plan cannot carry it, because the pack sits on the item, so it is read here
     * once per hover from the item id the plan already names.</p>
     *
     * @param plan the planned tooltip
     * @return the pack's display name, or the plan's last-resort name
     */
    private static String packName(Plan plan) {
        WeaponItem weapon = weaponOf(plan);
        ContentPack pack = weapon == null ? null : weapon.pack();
        if (pack == null) {
            return plan.packName();
        }
        String declared = pack.metadata() == null ? null : pack.metadata().nameKey();
        if (declared != null && !declared.isBlank()) {
            return declared.indexOf('.') >= 0 && declared.indexOf(' ') < 0
                    && Language.getInstance().has(declared)
                    ? Component.translatable(declared).getString() : declared;
        }
        return ItemDisplayName.humanize(pack.id());
    }

    /**
     * @param plan the planned tooltip
     * @return the weapon item the plan was built for, or {@code null}
     */
    private static WeaponItem weaponOf(Plan plan) {
        if (plan.titleKey() == null || !plan.titleKey().startsWith("item.")) {
            return null;
        }
        String key = plan.titleKey().substring("item.".length());
        int dot = key.indexOf('.');
        if (dot <= 0 || dot == key.length() - 1) {
            return null;
        }
        Identifier id = Identifier.tryParse(key.substring(0, dot) + ":" + key.substring(dot + 1));
        Item item = id == null ? null : BuiltInRegistries.ITEM.getValue(id);
        return item instanceof WeaponItem weapon ? weapon : null;
    }

    /**
     * Translates and wraps every planned row, so the layout can measure plain strings.
     *
     * @param plan the planned tooltip
     * @return the resolved rows, in display order
     */
    private static List<Line> lines(Plan plan) {
        List<Line> lines = new ArrayList<>();
        for (Row row : plan.rows()) {
            lines.add(switch (row.kind()) {
                case DIVIDER -> new Line(Kind.DIVIDER, null, null, List.of(), row.labelRgb(), row.valueRgb(), -1, 0);
                case SECTION -> new Line(Kind.SECTION, translate(row.key()), null, List.of(), row.labelRgb(),
                        row.valueRgb(), -1, 0);
                case ITEM -> new Line(Kind.ITEM, row.text() == null ? "" : row.text(), null, List.of(),
                        row.labelRgb(), row.valueRgb(), -1, 0);
                case HINT -> new Line(Kind.HINT, translate(row.key()), null, List.of(), row.labelRgb(), row.valueRgb(),
                        -1, 0);
                case STAT -> new Line(Kind.STAT, translate(row.key()), row.value(), List.of(), row.labelRgb(),
                        row.valueRgb(), row.barFilled(), row.barColor());
                case WEAPONS -> new Line(Kind.WEAPONS, row.text(), null, List.of(), row.labelRgb(), row.valueRgb(), -1,
                        0);
                case DESCRIPTION -> new Line(Kind.DESCRIPTION, null, null,
                        GunTooltipBuilder.wrap(translate(row.key()), Math.max(1, row.maxChars())), row.labelRgb(),
                        row.valueRgb(), -1, 0);
            });
        }
        return lines;
    }

    private static String translate(String key) {
        return key == null ? "" : Component.translatable(key).getString();
    }
}
