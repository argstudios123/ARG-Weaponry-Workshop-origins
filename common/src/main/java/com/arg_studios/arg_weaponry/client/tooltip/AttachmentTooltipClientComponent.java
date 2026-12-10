package com.arg_studios.arg_weaponry.client.tooltip;

import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.features.tooltip.AttachmentTooltipBuilder;
import com.arg_studios.arg_weaponry.features.tooltip.GunTooltip;
import com.arg_studios.arg_weaponry.features.tooltip.GunTooltipBuilder;
import com.arg_studios.arg_weaponry.features.tooltip.GunTooltipBuilder.Kind;
import com.arg_studios.arg_weaponry.features.tooltip.GunTooltipBuilder.Plan;
import com.arg_studios.arg_weaponry.features.tooltip.GunTooltipBuilder.Row;
import com.arg_studios.arg_weaponry.features.tooltip.GunTooltipLayout;
import com.arg_studios.arg_weaponry.features.tooltip.GunTooltipLayout.Line;
import com.arg_studios.arg_weaponry.features.tooltip.GunTooltipLayout.Placed;
import com.arg_studios.arg_weaponry.item.AttachmentItem;
import com.arg_studios.arg_weaponry.item.ItemDisplayName;
import com.arg_studios.arg_weaponry.item.ItemNames;
import com.arg_studios.arg_weaponry.item.WeaponRegistration;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Draws an attachment tooltip exactly like a gun tooltip: the same panel, strip, dividers, columns and wrapping, plus a grid of
 * weapon icons under the supported-weapons section.
 *
 * <p>Every measurement comes from {@link GunTooltipLayout}, so a longer value, a longer description or more icons widen the
 * panel instead of drawing outside it. The Shift state is re-read while drawing, so the hint and the held descriptions swap
 * even when the host keeps a built tooltip alive.</p>
 */
public final class AttachmentTooltipClientComponent implements ClientTooltipComponent {

    /** The panel background. */
    private static final int BACKGROUND = 0x120A1E;

    /** The accent of the strip and of the section headers. */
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

    private GunTooltipLayout.Layout layout;

    public AttachmentTooltipClientComponent(Plan plan) {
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

    private GunTooltipLayout.Layout layout(Font font) {
        refresh();
        if (layout == null) {
            layout = GunTooltipLayout.layout(title, titleBold, typeTag, tagBold, packName, lines, widths(font));
        }
        return layout;
    }

    /** Re-plans while the Shift key differs from the state the plan was built with. */
    private void refresh() {
        boolean shift = shiftDown();
        if (shift == plan.shiftDown()) {
            return;
        }
        AttachmentItem item = attachmentOf(plan);
        AttachmentDefinition definition = item == null ? null : item.definition();
        if (definition == null) {
            return;
        }
        Plan replanned = AttachmentTooltipBuilder.plan(definition, shift, Language.getInstance()::has, NAMES,
                weapons());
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

    private static boolean shiftDown() {
        return InputConstants.isKeyDown(InputConstants.KEY_LSHIFT) || InputConstants.isKeyDown(InputConstants.KEY_RSHIFT);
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
            graphics.text(font, packName, left + GunTooltipLayout.PAD, top + panel.packY(), 0xFF000000 | MUTED, false);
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
            case WEAPONS -> drawIcons(graphics, row, left, rowY);
            case DESCRIPTION -> {
                int lineY = rowY;
                for (String value : row.valueLines()) {
                    graphics.text(font, value, left + GunTooltipLayout.PAD, lineY, 0xFF000000 | row.labelRgb(), false);
                    lineY += GunTooltipLayout.LINE;
                }
            }
            case STAT -> {
                graphics.text(font, row.label(), left + GunTooltipLayout.PAD, rowY, 0xFF000000 | row.labelRgb(),
                        false);
                int valueY = row.valueBelowLabel() ? rowY + GunTooltipLayout.LINE : rowY;
                for (String value : row.valueLines()) {
                    graphics.text(font, value, left + panel.valueX(), valueY, 0xFF000000 | row.valueRgb(), false);
                    valueY += GunTooltipLayout.LINE;
                }
                if (row.barFilled() >= 0) {
                    int barX = left + panel.barX();
                    int barY = rowY + GunTooltipLayout.BAR_OFFSET;
                    graphics.fill(barX, barY, barX + GunTooltipLayout.BAR_WIDTH, barY + GunTooltipLayout.BAR_HEIGHT,
                            0xFF000000 | TRACK);
                    int filled = row.barFilled() * GunTooltipLayout.BAR_WIDTH / GunTooltipBuilder.BAR_SEGMENTS;
                    if (filled > 0) {
                        graphics.fill(barX, barY, barX + filled, barY + GunTooltipLayout.BAR_HEIGHT,
                                0xFF000000 | row.barColor());
                    }
                }
            }
        }
    }

    /** Draws the small, airy, letter spaced section header, exactly like the gun tooltip. */
    private void drawSection(Font font, GuiGraphicsExtractor graphics, Placed row, int left, int rowY) {
        int x = left + GunTooltipLayout.PAD;
        for (char letter : row.label().toCharArray()) {
            String text = String.valueOf(letter);
            graphics.text(font, text, x, rowY, 0xFF000000 | row.labelRgb(), false);
            x += font.width(text) + GunTooltipLayout.SECTION_LETTER_SPACING;
        }
    }

    /** Draws the weapon icons of the supported-weapons grid, {@value GunTooltipLayout#ICONS_PER_ROW} per row. */
    private void drawIcons(GuiGraphicsExtractor graphics, Placed row, int left, int rowY) {
        String ids = row.label();
        if (ids == null || ids.isBlank()) {
            return;
        }
        int x = left + GunTooltipLayout.PAD;
        int y = rowY;
        int column = 0;
        for (String id : ids.split(GunTooltipLayout.ICON_SEPARATOR, -1)) {
            ItemStack stack = stack(id);
            if (stack != null) {
                graphics.item(stack, x, y);
            }
            column++;
            if (column == GunTooltipLayout.ICONS_PER_ROW) {
                column = 0;
                x = left + GunTooltipLayout.PAD;
                y += GunTooltipLayout.ICON_SIZE + GunTooltipLayout.ICON_GAP;
            } else {
                x += GunTooltipLayout.ICON_SIZE + GunTooltipLayout.ICON_GAP;
            }
        }
    }

    private static ItemStack stack(String id) {
        Identifier identifier = Identifier.tryParse(id);
        Item item = identifier == null ? null : BuiltInRegistries.ITEM.getValue(identifier);
        return item == null ? null : new ItemStack(item);
    }

    /**
     * @return every registered weapon, so the grid can name the ones the attachment fits
     */
    private static List<AttachmentTooltipBuilder.SupportedWeapon> weapons() {
        List<AttachmentTooltipBuilder.SupportedWeapon> weapons = new ArrayList<>();
        for (WeaponRegistration.RegisteredWeapon weapon : WeaponRegistration.registeredWeapons()) {
            if (weapon.plan() != null && weapon.plan().definition() != null) {
                weapons.add(AttachmentTooltipBuilder.SupportedWeapon.of(String.valueOf(weapon.itemId()),
                        weapon.plan().definition()));
            }
        }
        return weapons;
    }

    private static String title(Plan plan) {
        String override = plan.header().overrideKey();
        if (override != null && Language.getInstance().has(override)) {
            return Component.translatable(override).getString();
        }
        return ItemNames.of(plan.titleKey(), plan.titleFallback()).getString();
    }

    private static String tagText(Plan plan) {
        if (plan.tag() == null) {
            return null;
        }
        // A key the pack has not translated yet is drawn as written: the tag is part of the header the block asked for, so a
        // missing line must never make it disappear.
        String text = Language.getInstance().has(plan.tag().key())
                ? Component.translatable(plan.tag().key()).getString() : plan.tag().key();
        return plan.tag().uppercase() ? text.toUpperCase(Locale.ROOT) : text;
    }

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

    private static GunTooltipLayout.Widths widths(Font font) {
        return (text, bold) -> bold ? font.width(styled(text, true, false)) : font.width(text);
    }

    private static String packName(Plan plan) {
        AttachmentItem item = attachmentOf(plan);
        ContentPack pack = item == null ? null : item.pack();
        if (pack == null) {
            return plan.packName();
        }
        String declared = pack.metadata() == null ? null : pack.metadata().nameKey();
        if (declared != null && !declared.isBlank()) {
            return declared.indexOf('.') >= 0 && declared.indexOf(' ') < 0 && Language.getInstance().has(declared)
                    ? Component.translatable(declared).getString() : declared;
        }
        return ItemDisplayName.humanize(pack.id());
    }

    private static AttachmentItem attachmentOf(Plan plan) {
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
        return item instanceof AttachmentItem attachment ? attachment : null;
    }

    private static List<Line> lines(Plan plan) {
        List<Line> lines = new ArrayList<>();
        for (Row row : plan.rows()) {
            lines.add(switch (row.kind()) {
                case DIVIDER -> new Line(Kind.DIVIDER, null, null, List.of(), row.labelRgb(), row.valueRgb(), -1, 0);
                case SECTION -> new Line(Kind.SECTION, translate(row.key()), null, List.of(), row.labelRgb(),
                        row.valueRgb(), -1, 0);
                case ITEM -> new Line(Kind.ITEM, row.text() == null ? "" : row.text(), null, List.of(), row.labelRgb(),
                        row.valueRgb(), -1, 0);
                case HINT -> new Line(Kind.HINT, translate(row.key()), null, List.of(), row.labelRgb(), row.valueRgb(),
                        -1, 0);
                case WEAPONS -> new Line(Kind.WEAPONS, row.text(), null, List.of(), row.labelRgb(), row.valueRgb(), -1,
                        0);
                case STAT -> new Line(Kind.STAT, translate(row.key()), row.value(), List.of(), row.labelRgb(),
                        row.valueRgb(), row.barFilled(), row.barColor());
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
