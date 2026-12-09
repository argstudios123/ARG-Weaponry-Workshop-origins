package com.arg_studios.arg_weaponry.client.tooltip;

import com.arg_studios.arg_weaponry.features.tooltip.GunTooltipBuilder;
import com.arg_studios.arg_weaponry.features.tooltip.GunTooltipBuilder.Kind;
import com.arg_studios.arg_weaponry.features.tooltip.GunTooltipBuilder.Plan;
import com.arg_studios.arg_weaponry.features.tooltip.GunTooltipBuilder.Row;
import com.arg_studios.arg_weaponry.item.ItemNames;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Draws the gun tooltip as one flat picture: a dark panel with a purple strip on top, the header, the stat columns with
 * their thin bars, dividers, the attachment list, the description and the Shift hint.
 *
 * <p>Everything it draws comes from {@link GunTooltipBuilder.Plan}, so the layout is a pure function of the content and the
 * only thing this class adds is pixels.</p>
 */
public final class GunTooltipClientComponent implements ClientTooltipComponent {

    /** The panel background. */
    private static final int BACKGROUND = 0x120A1E;

    /** The accent of the top strip, the section headers and the type tag. */
    private static final int ACCENT = 0xA070FF;

    /** The colour of the gun name. */
    private static final int TITLE = 0xFFFFFF;

    /** The colour of the pack name, the description and the dividers' siblings. */
    private static final int MUTED = 0x7E7396;

    /** The colour of a divider. */
    private static final int DIVIDER = 0x3A2A55;

    /** The colour of the tracked part of a bar. */
    private static final int TRACK = 0x3A2A55;

    /** Horizontal padding. */
    private static final int PAD = 7;

    /** Vertical padding. */
    private static final int PAD_Y = 5;

    /** The height of one text row. */
    private static final int LINE = 10;

    /** The width of the panel. */
    private static final int WIDTH = 148;

    /** Where the value column starts. */
    private static final int VALUE_X = 62;

    /** Where the bar starts. */
    private static final int BAR_X = 100;

    /** The width of a bar. */
    private static final int BAR_WIDTH = 40;

    /** The wrapped description lines of each row, resolved once when the tooltip is built. */
    private final List<List<String>> wrapped = new ArrayList<>();

    /** Every wrapped description line, in reading order. */
    private final List<String> description = new ArrayList<>();

    private final Plan plan;

    public GunTooltipClientComponent(Plan plan) {
        this.plan = plan;
        for (Row row : plan.rows()) {
            if (row.kind() == Kind.DESCRIPTION && row.key() != null) {
                List<String> lines = GunTooltipBuilder.wrap(Component.translatable(row.key()).getString(),
                        Math.max(1, row.maxChars()));
                wrapped.add(lines);
                description.addAll(lines);
            } else {
                wrapped.add(List.of());
            }
        }
    }

    @Override
    public int getWidth(Font font) {
        return WIDTH + 2 * PAD;
    }

    @Override
    public int getHeight(Font font) {
        return height();
    }

    private int height() {
        int height = PAD_Y + LINE + LINE + 2;
        for (Row row : plan.rows()) {
            height += switch (row.kind()) {
                case DIVIDER -> 5;
                case DESCRIPTION -> row.key() == null ? 0 : 0;
                default -> LINE;
            };
        }
        height += Math.max(0, description.size() - 1) * LINE;
        return height + PAD_Y;
    }

    @Override
    public void extractImage(Font font, int x, int y, int width, int height, GuiGraphicsExtractor graphics) {
        int left = x;
        int right = x + getWidth(font);
        graphics.fill(left, y, right, y + height, 0xFF000000 | BACKGROUND);
        graphics.fill(left, y, right, y + 2, 0xFF000000 | ACCENT);

        int cursor = y + PAD_Y + 1;
        String name = ItemNames.of(plan.titleKey(), plan.titleFallback()).getString();
        graphics.text(font, Component.literal(name).withStyle(net.minecraft.ChatFormatting.BOLD), left + PAD, cursor,
                0xFF000000 | TITLE, true);
        String tag = typeTag();
        if (tag != null) {
            graphics.text(font, tag, right - PAD - font.width(tag), cursor, 0xFF000000 | ACCENT, true);
        }
        cursor += LINE;
        String pack = packName();
        if (pack != null) {
            graphics.text(font, pack, left + PAD, cursor, 0xFF000000 | MUTED, false);
        }
        cursor += LINE;

        for (int index = 0; index < plan.rows().size(); index++) {
            Row row = plan.rows().get(index);
            switch (row.kind()) {
                case DIVIDER -> {
                    graphics.fill(left + PAD, cursor + 2, right - PAD, cursor + 3, 0xFF000000 | DIVIDER);
                    cursor += 5;
                }
                case SECTION -> {
                    graphics.text(font, Component.translatable(row.key()), left + PAD, cursor,
                            0xFF000000 | ACCENT, false);
                    cursor += LINE;
                }
                case ITEM -> {
                    graphics.text(font, row.text() == null ? "" : row.text(), left + PAD + 2, cursor,
                            0xFF000000 | row.valueRgb(), false);
                    cursor += LINE;
                }
                case STAT -> {
                    graphics.text(font, Component.translatable(row.key()), left + PAD, cursor,
                            0xFF000000 | row.labelRgb(), false);
                    if (row.value() != null) {
                        graphics.text(font, row.value(), left + PAD + VALUE_X, cursor,
                                0xFF000000 | row.valueRgb(), false);
                    }
                    if (row.barFilled() >= 0) {
                        drawBar(graphics, left + PAD + BAR_X, cursor + 4, row);
                    }
                    cursor += LINE;
                }
                case DESCRIPTION -> {
                    for (String line : wrapped.get(index)) {
                        graphics.text(font, line, left + PAD, cursor, 0xFF000000 | row.labelRgb(), false);
                        cursor += LINE;
                    }
                }
                case HINT -> {
                    graphics.text(font, Component.translatable(row.key()), left + PAD, cursor,
                            0xFF000000 | row.labelRgb(), false);
                    cursor += LINE;
                }
            }
        }
    }

    private void drawBar(GuiGraphicsExtractor graphics, int x, int y, Row row) {
        int segment = BAR_WIDTH / GunTooltipBuilder.BAR_SEGMENTS;
        graphics.fill(x, y, x + BAR_WIDTH, y + 2, 0xFF000000 | TRACK);
        int filled = row.barFilled() * segment;
        if (filled > 0) {
            graphics.fill(x, y, x + filled, y + 2, 0xFF000000 | row.barColor());
        }
    }

    private String typeTag() {
        if (plan.typeTagKey() == null || !Language.getInstance().has(plan.typeTagKey())) {
            return null;
        }
        return Component.translatable(plan.typeTagKey()).getString().toUpperCase(java.util.Locale.ROOT);
    }

    private String packName() {
        if (plan.packNameKey() == null) {
            return plan.packName();
        }
        return Language.getInstance().has(plan.packNameKey())
                ? Component.translatable(plan.packNameKey()).getString() : plan.packName();
    }
}
