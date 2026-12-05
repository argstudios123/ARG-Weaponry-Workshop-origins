package com.arg_studios.arg_weaponry.attachment.client.gui.screen;

import com.arg_studios.arg_weaponry.attachment.client.AttachmentPreview;
import com.arg_studios.arg_weaponry.attachment.client.animation.AttachmentScreenVisuals;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentScreenModel;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentScreenSession;
import com.arg_studios.arg_weaponry.attachment.client.gui.component.AttachmentListEntry;
import com.arg_studios.arg_weaponry.attachment.client.gui.component.AttachmentSlotEntry;
import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentGuiRenderer;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentIconCache;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentMouseInput;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentRowHitTest;
import com.mojang.blaze3d.platform.InputConstants;
import com.arg_studios.arg_weaponry.attachment.client.gui.preview.AttachmentPreviewLayout;
import com.arg_studios.arg_weaponry.attachment.client.gui.preview.AttachmentPreviewState;
import com.arg_studios.arg_weaponry.attachment.client.render.AttachmentTextures;
import com.arg_studios.arg_weaponry.attachment.connector.ConnectorCatalog;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import net.minecraft.resources.Identifier;
import com.arg_studios.arg_weaponry.attachment.client.audio.AttachmentUiSoundCues;
import com.arg_studios.arg_weaponry.attachment.client.audio.AttachmentUiSounds;
import com.arg_studios.arg_weaponry.attachment.client.input.AttachmentMovement;
import com.arg_studios.arg_weaponry.attachment.connector.AttachmentConnectors;
import com.arg_studios.arg_weaponry.attachment.networking.AttachmentHosts;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRepository;
import com.arg_studios.arg_weaponry.attachment.networking.AttachmentRequestPayload;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentGuiTextures;
import com.arg_studios.arg_weaponry.attachment.client.gui.layout.AttachmentPanelLayout;
import com.arg_studios.arg_weaponry.attachment.preset.AttachmentPreset;
import com.arg_studios.arg_weaponry.attachment.preset.AttachmentPresetStorage;
import com.arg_studios.arg_weaponry.attachment.preset.AttachmentPresets;
import com.arg_studios.arg_weaponry.attachment.client.gui.layout.Rect;
import com.arg_studios.arg_weaponry.attachment.client.input.AttachmentKeys;
import com.arg_studios.arg_weaponry.attachment.client.render.AttachmentRenderer;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentLimits;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.networking.AttachmentHosts;
import com.arg_studios.arg_weaponry.attachment.persistence.AttachmentStorage;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRepository;
import com.arg_studios.arg_weaponry.item.WeaponItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * The ArcCW-inspired attachment customization screen.
 *
 * <h2>What it is</h2>
 * <p>A connected two-panel interface over the live world: the attachment-slot sidebar on the left, the compatible
 * attachments beside it, the selected attachment's information underneath and the controls in a footer. The right half of
 * the screen is left completely alone - no background, no blur, no darkening - so the world and the first-person weapon
 * stay visible while the weapon plays its authored customization pose.</p>
 *
 * <h2>What it is not</h2>
 * <p>It is not the authority. Installing and removing are requests; the server decides and the approved tree arrives on
 * the item stack. The screen only ever shows what the stack says, plus the last verdict, so it can never display an
 * installation the server refused.</p>
 */
public final class AttachmentScreen extends Screen {

    // --- the ARG purple identity -------------------------------------------------------------------------------

    private static final int PANEL_BORDER = 0xFF7A3FB0;
    private static final int PANEL_SEPARATOR = 0x66B15CE8;
    private static final int TEXT = 0xFFEDE6F5;
    private static final int TEXT_DIM = 0xFF9C8FB0;
    private static final int TEXT_ACCENT = 0xFFC88CF0;
    private static final int TEXT_INSTALLED = 0xFF7BE38A;
    private static final int TEXT_WARNING = 0xFFFF9C6B;
    private static final int PREVIEW_BACKGROUND = 0x66120C1C;
    private static final int PREVIEW_BORDER = 0x66A87CF0;
    private static final int ROW_SELECTED = 0x66B15CE8;
    private static final int ROW_HOVERED = 0x33B15CE8;

    private static final int ROW_HEIGHT = AttachmentPanelLayout.ROW_HEIGHT;

    private final WeaponItem weapon;
    private AttachmentPanelLayout layout;
    private AttachmentScreenModel model = AttachmentScreenModel.empty();
    private String selectedSlot = "";
    private int selectedCandidate;
    private int slotScroll;
    private int listScroll;
    private String selectedPreset = "";
    /** The answer count the screen has already reacted to. */
    private int answeredCues = AttachmentScreenSession.answered();

    /**
     * @param weapon the weapon being customized
     */
    public AttachmentScreen(WeaponItem weapon) {
        super(Component.literal("ARG Attachments"));
        this.weapon = weapon;
    }

    @Override
    protected void init() {
        layout = AttachmentPanelLayout.of(width, height);
        // A fresh screen starts silent: the hover gate is cleared so the first element the pointer touches is audible, and no
        // cue from a previous opening can be replayed.
        AttachmentUiSounds.reset();
        answeredCues = AttachmentScreenSession.answered();
        rebuild();
    }

    @Override
    public void tick() {
        rebuild();
        super.tick();
    }

    /**
     * Rebuilds the model from the stack's current state.
     *
     * <p>Cheap by construction: the registry is a snapshot, the connector slots come from the model cache and the
     * authority check is a handful of set lookups per candidate, so a per-tick rebuild is what keeps the panels live while
     * the server's replies arrive - without a client-side copy of the tree that could drift.</p>
     */
    private void rebuild() {
        AttachmentRegistry registry = AttachmentRepository.registry();
        ItemStack stack = heldStack();
        if (weapon == null || stack.isEmpty()) {
            model = AttachmentScreenModel.empty();
            return;
        }
        AttachmentTree tree = AttachmentStorage.tree(stack);
        AttachmentLimits limits = AttachmentLimits.current();
        model = AttachmentScreenModel.build(registry, tree,
                hostPath -> AttachmentHosts.resolve(registry, tree, hostPath, weapon.pack(), weapon.definition()),
                limits);
        if (model.slot(selectedSlot).isEmpty()) {
            selectedSlot = model.preferredSlot();
            selectedCandidate = 0;
            listScroll = 0;
        }
        List<AttachmentListEntry> candidates = model.candidatesFor(selectedSlot);
        if (selectedCandidate >= candidates.size()) {
            selectedCandidate = Math.max(0, candidates.size() - 1);
        }
        // A preset can disappear (deleted, or the weapon changed) while the screen is open: keep the selection valid and
        // fall back to the preset that matches the configuration on the weapon, if any.
        AttachmentPresets presets = presetList();
        if (selectedPreset.isEmpty() || presets.find(selectedPreset) == null) {
            AttachmentPreset matching = presets.matching(tree.installs());
            selectedPreset = matching == null ? "" : matching.name();
        }
        slotScroll = clampScroll(slotScroll, model.slots().size(), layout == null ? 0
                : layout.slots().rowCapacity(ROW_HEIGHT));
        listScroll = clampScroll(listScroll, candidates.size(), layout == null ? 0
                : layout.list().rowCapacity(ROW_HEIGHT));
    }

    private ItemStack heldStack() {
        Minecraft minecraft = this.minecraft;
        return minecraft == null || minecraft.player == null ? ItemStack.EMPTY : minecraft.player.getMainHandItem();
    }

    /** @return the presets stored on the held weapon. */
    private AttachmentPresets presetList() {
        ItemStack stack = heldStack();
        if (weapon == null || stack.isEmpty() || stack.getItem() != weapon) {
            return AttachmentPresets.EMPTY;
        }
        return AttachmentPresetStorage.presets(stack);
    }

    /** @return the name the save control should use: the selected preset, or the next free default name. */
    private String presetNameForSave() {
        if (!selectedPreset.isEmpty()) {
            return selectedPreset;
        }
        AttachmentPresets presets = presetList();
        for (int index = 1; index <= AttachmentPresets.MAX_PRESETS; index++) {
            String candidate = "Preset " + index;
            if (presets.find(candidate) == null) {
                return candidate;
            }
        }
        return "Preset " + AttachmentPresets.MAX_PRESETS;
    }

    /**
     * The clickable rectangles of the preset chips, in save order.
     *
     * <p>Computed from the layout alone, so drawing and hit-testing cannot disagree.</p>
     *
     * @return one rectangle per preset that fits on the strip
     */
    private List<Rect> presetRects() {
        if (layout == null) {
            return List.of();
        }
        Rect strip = layout.presets();
        List<Rect> rects = new java.util.ArrayList<>();
        int x = strip.x() + 4;
        int limit = strip.right() - 4;
        for (String name : presetList().names()) {
            int width = font.width(name) + 6;
            if (x + width > limit) {
                break;
            }
            rects.add(new Rect(x, strip.y() + 1, width, Math.max(0, strip.height() - 2)));
            x += width + 2;
        }
        return rects;
    }

    private static int clampScroll(int scroll, int rows, int capacity) {
        int maximum = Math.max(0, rows - capacity);
        return Math.max(0, Math.min(scroll, maximum));
    }

    /** @return the slot row that is currently selected, or {@code null}. */
    private AttachmentSlotEntry selectedSlotEntry() {
        return model.slot(selectedSlot).orElse(null);
    }

    /** @return the candidate row that is currently highlighted, or {@code null}. */
    private AttachmentListEntry selectedCandidateEntry() {
        List<AttachmentListEntry> candidates = model.candidatesFor(selectedSlot);
        if (selectedCandidate < 0 || selectedCandidate >= candidates.size()) {
            return null;
        }
        return candidates.get(selectedCandidate);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        // Deliberately empty: the world and the first-person weapon must stay visible behind the interface. Vanilla would
        // otherwise darken and blur them, which is exactly what this screen must not do.
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        AttachmentMovement.releaseAll();
        AttachmentPreview.clear();
        AttachmentScreenVisuals.close();
        super.onClose();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        if (layout == null) {
            layout = AttachmentPanelLayout.of(width, height);
        }
        drawPanels(graphics);
        drawHeader(graphics);
        drawSlots(graphics, mouseX, mouseY);
        drawCandidates(graphics, mouseX, mouseY);
        drawInfo(graphics);
        drawPreview(graphics);
        drawPresets(graphics, mouseX, mouseY);
        drawFooter(graphics);
        // Audio feedback: a hover tick only when the pointer enters a different element, and one confirmation per answer the
        // server sent - a refused action is silent instead of sounding like a success.
        AttachmentUiSounds.hover(hoverKeyAt(mouseX, mouseY));
        handleServerAnswer();
        super.extractRenderState(graphics, mouseX, mouseY, a);
    }

    private void drawPanels(GuiGraphicsExtractor graphics) {
        Rect panel = layout.panel();
        // One textured surface for the whole connected interface, so the sidebar, the list and the information panel read as
        // a single ArcCW-style block instead of three boxes. The nine-slice keeps the border at its authored thickness
        // whatever the window size is.
        AttachmentGuiRenderer.panel(graphics, AttachmentGuiTextures.PANEL, panel.x(), panel.y(), panel.width(),
                panel.height(), AttachmentGuiTextures.PANEL_BORDER, AttachmentGuiRenderer.PANEL_TEXTURE);
        Rect header = layout.header();
        AttachmentGuiRenderer.panel(graphics, AttachmentGuiTextures.HEADER, header.x(), header.y(), header.width(),
                header.height(), AttachmentGuiTextures.HEADER_BORDER, AttachmentGuiRenderer.HEADER_TEXTURE);
        AttachmentGuiRenderer.accent(graphics, header.x() + 2, header.bottom() - 1, header.width() - 4, 1);
        // The sidebar gets its own (slightly darker) surface so it reads as the connector column of one connected panel, and
        // the list keeps the panel behind it.
        Rect slots = layout.slots();
        AttachmentGuiRenderer.panel(graphics, AttachmentGuiTextures.SIDEBAR, slots.x(), slots.y(), slots.width(),
                slots.height(), AttachmentGuiTextures.HEADER_BORDER, AttachmentGuiRenderer.HEADER_TEXTURE);
        graphics.fill(slots.right(), slots.y(), slots.right() + 1, slots.bottom(), PANEL_SEPARATOR);
        Rect info = layout.info();
        graphics.fill(info.x(), info.y(), info.right(), info.y() + 1, PANEL_SEPARATOR);
        Rect footer = layout.footer();
        AttachmentGuiRenderer.panel(graphics, AttachmentGuiTextures.HEADER, footer.x(), footer.y(), footer.width(),
                footer.height(), AttachmentGuiTextures.HEADER_BORDER, AttachmentGuiRenderer.HEADER_TEXTURE);
    }

    private void drawHeader(GuiGraphicsExtractor graphics) {
        Rect header = layout.header();
        graphics.text(font, "ARG", header.x() + 3, header.y() + 3, TEXT_ACCENT);
        graphics.centeredText(font, "ATTACHMENTS", header.centreX(), header.y() + 3, TEXT);
        String weaponName = weapon == null ? "-" : weapon.definition().name();
        String counter = "  " + model.installedCount() + "/" + model.limits().maxTotal();
        String label = fit(weaponName + counter, header.width() / 2 - 6);
        graphics.text(font, label, header.right() - 3 - font.width(label), header.y() + 3, TEXT_DIM);
    }

    /**
     * @param mouseX the pointer
     * @param mouseY the pointer
     * @return a stable identity for the interactive element under the pointer, empty when there is none
     */
    private String hoverKeyAt(int mouseX, int mouseY) {
        if (layout == null) {
            return "";
        }
        List<Rect> presetRects = presetRects();
        for (int index = 0; index < presetRects.size(); index++) {
            if (presetRects.get(index).contains(mouseX, mouseY)) {
                return "preset:" + index;
            }
        }
        int slotRow = rowAt(layout.slots(), 11, slotScroll, mouseX, mouseY);
        if (slotRow >= 0 && slotRow < model.slots().size()) {
            return "slot:" + model.slots().get(slotRow).path();
        }
        int candidateRow = rowAt(layout.list(), 11, listScroll, mouseX, mouseY);
        if (candidateRow >= 0) {
            List<AttachmentListEntry> candidates = model.candidatesFor(selectedSlot);
            if (candidateRow < candidates.size()) {
                return "attachment:" + candidates.get(candidateRow).definition().idString();
            }
        }
        return "";
    }

    /**
     * Reacts to the last answer the server sent, exactly once.
     *
     * <p>The count of answered requests is the trigger, so a screen that renders several frames between two answers does
     * nothing twice. An accepted answer means the authoritative tree on the stack has changed, and everything derived from
     * the previous tree is dropped here:</p>
     * <ul>
     *   <li>the preview ghost - a removed optic that was being previewed would otherwise keep drawing on the weapon;</li>
     *   <li>the cached aiming anchor of the previous optic, so the next frame aligns the camera through the optic that is
     *   actually installed;</li>
     *   <li>the cycled magnification level of the stack, because the levels belong to the optic that was fitted.</li>
     * </ul>
     * <p>A refusal changes nothing, and a removal is silent instead of sounding like a success.</p>
     */
    private void handleServerAnswer() {
        int answered = AttachmentScreenSession.answered();
        if (answered == answeredCues) {
            return;
        }
        answeredCues = answered;
        if (!AttachmentScreenSession.lastAccepted()) {
            return;
        }
        AttachmentPreview.clear();
        AttachmentRenderer.onInstalledTreeChanged();
        com.arg_studios.arg_weaponry.attachment.client.aiming.ScopeZoomSelection.forget(minecraft == null ? null
                : minecraft.player, heldStack());
        AttachmentRequestPayload.Action action = AttachmentScreenSession.lastAction();
        if (action == null) {
            return;
        }
        switch (action) {
            case INSTALL -> AttachmentUiSounds.play(AttachmentUiSoundCues.Action.APPLY);
            case REMOVE -> AttachmentUiSounds.play(AttachmentUiSoundCues.Action.REMOVE);
            case SAVE_PRESET, LOAD_PRESET, DELETE_PRESET ->
                    AttachmentUiSounds.play(AttachmentUiSoundCues.Action.PRESET);
            default -> {
            }
        }
    }

    private void drawSlots(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        Rect area = layout.slots();
        graphics.text(font, "SLOTS", area.x() + 3, area.y() + 2, TEXT_DIM);
        Rect rows = new Rect(area.x(), area.y() + 11, area.width(), Math.max(0, area.height() - 11));
        List<AttachmentSlotEntry> slots = model.slots();
        if (slots.isEmpty()) {
            // Never show a bare "No connectors": name the step that failed, so a missing model, a missing display
            // document and a model without any ac_/am_ bone are distinguishable without reading the log.
            drawWrapped(graphics, "No connectors", rows.x() + 3, rows.y() + 2, rows.width() - 6, TEXT_WARNING);
            drawWrapped(graphics, noConnectorReason(), rows.x() + 3, rows.y() + 13, rows.width() - 6, TEXT_DIM);
            return;
        }
        int capacity = rows.rowCapacity(ROW_HEIGHT);
        for (int index = 0; index < capacity; index++) {
            int slotIndex = index + slotScroll;
            if (slotIndex >= slots.size()) {
                break;
            }
            AttachmentSlotEntry entry = slots.get(slotIndex);
            Rect row = rows.row(ROW_HEIGHT, index);
            boolean selected = entry.path().equals(selectedSlot);
            boolean hovered = row.contains(mouseX, mouseY);
            if (selected) {
                AttachmentGuiRenderer.row(graphics, AttachmentGuiTextures.ROW_SELECTED, row.x() + 1, row.y(),
                        row.width() - 2, row.height() - 1);
            } else if (hovered) {
                AttachmentGuiRenderer.row(graphics, AttachmentGuiTextures.ROW_HOVER, row.x() + 1, row.y(),
                        row.width() - 2, row.height() - 1);
            } else {
                AttachmentGuiRenderer.row(graphics, AttachmentGuiTextures.ROW_NORMAL, row.x() + 1, row.y(),
                        row.width() - 2, row.height() - 1);
            }
            int indent = 3 + entry.depth() * 6;
            int colour = selected ? TEXT : (entry.isOccupied() ? TEXT_INSTALLED : TEXT_DIM);
            AttachmentGuiRenderer.icon(graphics,
                    AttachmentGuiRenderer.icon(entry.isOccupied() && entry.installed() != null
                            ? entry.installed().category().id() : entry.slot()), row.x() + indent, row.y() + 1, 10);
            graphics.text(font, fit(entry.label(), row.width() - indent - 18), row.x() + indent + 12, row.y() + 2,
                    colour);
        }
    }

    /**
     * @return why the equipped weapon offers no connector, in the words of the resolution that failed
     */
    private String noConnectorReason() {
        if (weapon == null) {
            return "no weapon is being customized";
        }
        return AttachmentHosts.status(weapon.pack(), weapon.definition())
                .describeFailure(weapon.definition().name());
    }

    /**
     * Draws a wrapped block of text.
     *
     * @param graphics the graphics of the frame
     * @param text     the text
     * @param x        the left edge
     * @param y        the top edge
     * @param width    the available width
     * @param colour   the text colour
     * @return the height the text used, so a caller can stack another block under it
     */
    private int drawWrapped(GuiGraphicsExtractor graphics, String text, int x, int y, int width, int colour) {
        if (text == null || text.isBlank() || width <= 0) {
            return 0;
        }
        List<net.minecraft.util.FormattedCharSequence> lines =
                font.split(Component.literal(text), width);
        int lineHeight = font.lineHeight;
        int limit = Math.min(lines.size(), 6);
        for (int index = 0; index < limit; index++) {
            graphics.text(font, lines.get(index), x, y + index * lineHeight, colour);
        }
        return limit * lineHeight;
    }

    private void drawCandidates(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        Rect area = layout.list();
        graphics.text(font, "AVAILABLE ATTACHMENTS", area.x() + 3, area.y() + 2, TEXT_DIM);
        Rect rows = new Rect(area.x(), area.y() + 11, area.width(), Math.max(0, area.height() - 11));
        List<AttachmentListEntry> candidates = model.candidatesFor(selectedSlot);
        if (candidates.isEmpty()) {
            graphics.text(font, selectedSlot.isEmpty() ? "Select a slot" : "No compatible attachment",
                    rows.x() + 3, rows.y() + 2, TEXT_WARNING);
            if (!selectedSlot.isEmpty()) {
                // Name the first refusal instead of staying silent: a definition whose model or connector cannot be resolved
                // used to make the list simply empty, with no way to tell why.
                String reason = AttachmentScreenModel.rejectionReason(AttachmentRepository.registry(),
                        AttachmentStorage.tree(heldStack()),
                        hostPath -> AttachmentHosts.resolve(AttachmentRepository.registry(),
                                AttachmentStorage.tree(heldStack()), hostPath, weapon == null ? null : weapon.pack(),
                                weapon == null ? null : weapon.definition()),
                        AttachmentConnectors::slots, selectedSlot, model.limits());
                if (!reason.isEmpty()) {
                    drawWrapped(graphics, reason, rows.x() + 3, rows.y() + 13, rows.width() - 6, TEXT_DIM);
                }
            }
            return;
        }
        int capacity = rows.rowCapacity(ROW_HEIGHT);
        for (int index = 0; index < capacity; index++) {
            int candidateIndex = index + listScroll;
            if (candidateIndex >= candidates.size()) {
                break;
            }
            AttachmentListEntry entry = candidates.get(candidateIndex);
            Rect row = rows.row(ROW_HEIGHT, index);
            boolean selected = candidateIndex == selectedCandidate;
            boolean hovered = row.contains(mouseX, mouseY);
            if (selected) {
                AttachmentGuiRenderer.row(graphics, AttachmentGuiTextures.ROW_SELECTED, row.x() + 1, row.y(),
                        row.width() - 2, row.height() - 1);
            } else if (hovered) {
                AttachmentGuiRenderer.row(graphics, AttachmentGuiTextures.ROW_HOVER, row.x() + 1, row.y(),
                        row.width() - 2, row.height() - 1);
            } else {
                AttachmentGuiRenderer.row(graphics, AttachmentGuiTextures.ROW_NORMAL, row.x() + 1, row.y(),
                        row.width() - 2, row.height() - 1);
            }
            int colour = entry.installed() ? TEXT_INSTALLED : (selected ? TEXT : TEXT_DIM);
            // The attachment's own icon (its display document's 'slot' texture) when it is shipped, otherwise its category icon.
            AttachmentGuiRenderer.icon(graphics,
                    AttachmentIconCache.identifier(AttachmentIconCache.iconPath(entry.definition())), row.x() + 3,
                    row.y() + 1, 10);
            String zoom = entry.zoomLabel();
            int zoomWidth = zoom.isEmpty() ? 0 : font.width(zoom) + 4;
            graphics.text(font, fit(entry.name(), row.width() - 22 - zoomWidth), row.x() + 16, row.y() + 2, colour);
            if (!zoom.isEmpty()) {
                graphics.text(font, zoom, row.right() - 4 - font.width(zoom), row.y() + 2, TEXT_ACCENT);
            }
        }
        if (candidates.size() > capacity) {
            String scroll = (listScroll + 1) + "-" + Math.min(candidates.size(), listScroll + capacity)
                    + " / " + candidates.size();
            graphics.text(font, scroll, area.right() - 3 - font.width(scroll), area.bottom() - 9, TEXT_DIM);
        }
    }

    private void drawInfo(GuiGraphicsExtractor graphics) {
        Rect area = layout.info();
        int x = area.x() + 4;
        int y = area.y() + 4;
        String breadcrumb = AttachmentSlotEntry.breadcrumbOf(selectedSlot);
        String heading = breadcrumb.isEmpty() ? "SELECTED ATTACHMENT INFORMATION"
                : breadcrumb.toUpperCase(java.util.Locale.ROOT);
        graphics.text(font, fit(heading, area.width() - 8), x, y, breadcrumb.isEmpty() ? TEXT_DIM : TEXT_ACCENT);
        y += 11;

        AttachmentListEntry candidate = selectedCandidateEntry();
        AttachmentSlotEntry slot = selectedSlotEntry();
        if (candidate != null) {
            // One row per idea: what it is, what kind it is, whether it is fitted, how strong it is, then what it does.
            int textWidth = Math.max(40, area.width() - AttachmentPreviewLayout.SIZE - 16);
            graphics.text(font, fit(candidate.name(), textWidth), x, y, TEXT);
            String status = candidate.installed() ? "INSTALLED" : "AVAILABLE";
            graphics.text(font, status, x + area.width() / 2, y + 1, candidate.installed() ? TEXT_INSTALLED : TEXT_DIM);
            graphics.text(font, candidate.category().toUpperCase(java.util.Locale.ROOT), x, y + 11, TEXT_ACCENT);
            String zoom = candidate.zoomLabel();
            if (!zoom.isEmpty()) {
                graphics.text(font, "MAGNIFICATION " + zoom, x, y + 21, TEXT_DIM);
            }
            String description = candidate.definition().description();
            if (description != null) {
                graphics.text(font, fit(description, textWidth), x, y + 32, TEXT_DIM);
            }
        } else if (slot != null) {
            graphics.text(font, slot.label() + (slot.isOccupied() ? "  ·  " + slot.value() : "  ·  empty"),
                    x, y, TEXT);
            graphics.text(font, "No compatible attachment is offered for this connector", x, y + 10, TEXT_DIM);
        } else {
            graphics.text(font, "Hold a weapon and select a slot", x, y, TEXT_DIM);
        }

        String message = AttachmentScreenSession.lastMessage();
        if (!message.isEmpty()) {
            graphics.text(font, fit("refused: " + message, area.width() - 8), x, layout.presets().y() - 10,
                    TEXT_WARNING);
        }
    }

    /**
     * Draws the preset strip: the last line of the information panel.
     *
     * <p>Compact by design - one chip per stored preset, the selected one highlighted, the one that matches the current
     * configuration in the installed colour. No panels, no dialog, no scrolling.</p>
     *
     * @param graphics the graphics of the frame
     * @param mouseX   the pointer
     * @param mouseY   the pointer
     */
    /**
     * Draws the selected attachment's model in a small square on the right of the information panel.
     *
     * <p>The model is submitted as a picture-in-picture state, exactly like the display editor's preview: vanilla renders it into
     * its own texture and composites it here, so the preview is isolated from the weapon renderer and cannot disturb an installed
     * attachment's world transform. A candidate with no resolvable model or texture draws nothing and the square stays empty - the
     * list already explains why.</p>
     *
     * @param graphics the graphics of the frame
     */
    private void drawPreview(GuiGraphicsExtractor graphics) {
        AttachmentListEntry candidate = selectedCandidateEntry();
        if (candidate == null || layout == null) {
            return;
        }
        Rect info = layout.info();
        int x = AttachmentPreviewLayout.rectX(info.x(), info.width());
        int y = AttachmentPreviewLayout.rectY(info.y(), info.height());
        int size = AttachmentPreviewLayout.SIZE;
        graphics.fill(x, y, x + size, y + size, PREVIEW_BACKGROUND);
        graphics.outline(x, y, size, size, PREVIEW_BORDER);

        AttachmentRegistry registry = AttachmentRepository.registry();
        ContentPack pack = registry.packOf(candidate.definition().id());
        WeaponModel model = ConnectorCatalog.instance().model(pack, candidate.definition().model());
        Identifier texture = AttachmentTextures.model(registry, candidate.definition().id());
        if (model == null || texture == null) {
            graphics.centeredText(font, "no preview", x + size / 2, y + size / 2 - 3, TEXT_DIM);
            return;
        }
        AttachmentPreviewLayout.Framing framing = AttachmentPreviewLayout.framing(
                AttachmentPreviewLayout.bounds(model), size, size);
        if (!framing.drawable()) {
            graphics.centeredText(font, "no preview", x + size / 2, y + size / 2 - 3, TEXT_DIM);
            return;
        }
        ((com.arg_studios.arg_weaponry.client.display.editor.preview.GuiGraphicsExtractorAccess) graphics)
                .argWeaponry$guiRenderState()
                .addPicturesInPictureState(new AttachmentPreviewState(x, x + size, y, y + size, model, texture,
                        framing, null));
    }

    private void drawPresets(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        Rect strip = layout.presets();
        graphics.fill(strip.x(), strip.y(), strip.right(), strip.y() + 1, PANEL_SEPARATOR);
        List<String> names = presetList().names();
        if (names.isEmpty()) {
            graphics.text(font, "No presets  " + controlLabel(AttachmentKeys.PRESET_SAVE, "save"),
                    strip.x() + 4, strip.y() + 2, TEXT_DIM);
            return;
        }
        AttachmentPreset matching = presetList().matching(AttachmentStorage.tree(heldStack()).installs());
        List<Rect> rects = presetRects();
        for (int index = 0; index < rects.size(); index++) {
            String name = names.get(index);
            Rect chip = rects.get(index);
            boolean selected = name.equalsIgnoreCase(selectedPreset);
            boolean isMatching = matching != null && matching.named(name);
            boolean hovered = chip.contains(mouseX, mouseY);
            if (selected) {
                AttachmentGuiRenderer.row(graphics, AttachmentGuiTextures.CHIP_SELECTED, chip.x(), chip.y(),
                        chip.width(), chip.height());
            } else if (hovered) {
                AttachmentGuiRenderer.row(graphics, AttachmentGuiTextures.CHIP, chip.x(), chip.y(), chip.width(),
                        chip.height());
            } else {
                AttachmentGuiRenderer.row(graphics, AttachmentGuiTextures.CHIP, chip.x(), chip.y(), chip.width(),
                        chip.height());
            }
            int colour = selected ? TEXT : (isMatching ? TEXT_INSTALLED : TEXT_DIM);
            graphics.text(font, name, chip.x() + 3, chip.y() + 1, colour);
        }
        String status = AttachmentScreenSession.lastStatus();
        if (!status.isEmpty()) {
            String text = fit(status, Math.max(0, strip.width() / 2));
            graphics.text(font, text, strip.right() - 4 - font.width(text), strip.y() + 2, TEXT_DIM);
        }
    }

    private void drawFooter(GuiGraphicsExtractor graphics) {
        Rect footer = layout.footer();
        String controls = controlLabel(AttachmentKeys.APPLY, "Apply")
                + "   " + controlLabel(AttachmentKeys.REMOVE, "Remove")
                + "   " + controlLabel(AttachmentKeys.PREVIEW, "Preview")
                + "   " + controlLabel(AttachmentKeys.BACK, "Back")
                + "   " + controlLabel(AttachmentKeys.PRESET_SAVE, "Save")
                + "   " + controlLabel(AttachmentKeys.PRESET_LOAD, "Load")
                + "   " + controlLabel(AttachmentKeys.PRESET_DELETE, "Delete")
                + "   " + controlLabel(AttachmentKeys.CLOSE, "Close");
        graphics.text(font, fit(controls, footer.width() - 6), footer.x() + 3, footer.y() + 3, TEXT_DIM);
    }

    private String controlLabel(net.minecraft.client.KeyMapping mapping, String action) {
        String key = mapping.getTranslatedKeyMessage().getString();
        return key + " " + action;
    }

    /**
     * @param text  the text to show
     * @param width the available width
     * @return the text, truncated with an ellipsis when it does not fit
     */
    private String fit(String text, int width) {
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
        return text.substring(0, end) + ellipsis;
    }

    // --- input ----------------------------------------------------------------------------------------------

    @Override
    public boolean keyPressed(KeyEvent event) {
        // Movement keeps working while the interface is open: the movement bindings are mirrored here because a screen
        // swallows the key event and vanilla never marks them down. Only movement is mirrored - a key meant for the
        // interface, or for firing, reloading or inspecting, is not touched.
        if (AttachmentMovement.handle(event, true)) {
            return true;
        }
        // The arrow keys walk the connector list through the same selectSlot() the mouse uses, so both input paths always agree
        // on one selected slot.
        if (event.key() == InputConstants.KEY_UP || event.key() == InputConstants.KEY_DOWN) {
            int step = event.key() == InputConstants.KEY_UP ? -1 : 1;
            List<AttachmentSlotEntry> slots = model.slots();
            if (!slots.isEmpty()) {
                int current = 0;
                for (int index = 0; index < slots.size(); index++) {
                    if (slots.get(index).path().equals(selectedSlot)) {
                        current = index;
                        break;
                    }
                }
                selectSlot(Math.max(0, Math.min(slots.size() - 1, current + step)));
            }
            return true;
        }
        if (AttachmentKeys.CLOSE.matches(event)) {
            onClose();
            return true;
        }
        if (AttachmentKeys.APPLY.matches(event)) {
            applySelected();
            return true;
        }
        if (AttachmentKeys.REMOVE.matches(event)) {
            removeSelected();
            return true;
        }
        if (AttachmentKeys.PREVIEW.matches(event)) {
            previewSelected();
            return true;
        }
        if (AttachmentKeys.BACK.matches(event)) {
            selectParent();
            return true;
        }
        if (AttachmentKeys.PRESET_SAVE.matches(event)) {
            savePreset();
            return true;
        }
        if (AttachmentKeys.PRESET_LOAD.matches(event)) {
            loadPreset();
            return true;
        }
        if (AttachmentKeys.PRESET_DELETE.matches(event)) {
            deletePreset();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        if (AttachmentMovement.handle(event, false)) {
            return true;
        }
        return super.keyReleased(event);
    }

    @Override
    public void removed() {
        // Closing, being replaced by another screen and being removed all end the forwarded movement. Without this a key held
        // while the screen disappeared would stay pressed.
        AttachmentMovement.releaseAll();
        AttachmentUiSounds.reset();
        AttachmentPreview.clear();
        super.removed();
    }

    private void applySelected() {
        AttachmentListEntry candidate = selectedCandidateEntry();
        if (candidate == null || selectedSlot.isEmpty()) {
            return;
        }
        // The intent is now the server's; a ghost of the same candidate would only be a second copy once it lands.
        AttachmentPreview.clear();
        AttachmentScreenSession.requestInstall(selectedSlot, candidate.definition().idString());
    }

    private void removeSelected() {
        AttachmentSlotEntry slot = selectedSlotEntry();
        if (slot == null || !slot.isOccupied()) {
            return;
        }
        // A preview ghost of this slot would keep drawing the very model the player is removing, until the server's
        // answer arrived and cleared it. Dropping it with the request makes the removal visible immediately.
        AttachmentPreview.clear();
        AttachmentScreenSession.requestRemove(slot.path());
    }

    /**
     * Shows the highlighted attachment on the weapon without installing it.
     *
     * <p>Client-only and non-destructive: nothing is sent and nothing is stored. Pressing the control again clears the
     * ghost, and it is dropped automatically when the screen closes or the held weapon changes.</p>
     */
    private void previewSelected() {
        AttachmentListEntry candidate = selectedCandidateEntry();
        if (candidate == null || selectedSlot.isEmpty() || weapon == null) {
            AttachmentPreview.clear();
            return;
        }
        AttachmentInstall ghost = AttachmentInstall.of(candidate.definition().id(), selectedSlot);
        if (candidate.installed()) {
            // Already there: a ghost would be indistinguishable, so the control clears instead.
            AttachmentPreview.clear();
            return;
        }
        AttachmentPreview.show(AttachmentRenderer.weaponKey(weapon), ghost);
    }

    /**
     * Walks the selection one level up the hierarchy.
     *
     * <p>A weapon-level connector has no parent, so the control does nothing there instead of selecting a slot path that
     * does not exist.</p>
     */
    private void selectParent() {
        if (selectedSlot.isEmpty() || selectedSlot.indexOf(AttachmentInstall.SEPARATOR) < 0) {
            return;
        }
        String parent = AttachmentScreenModel.hostPathOf(selectedSlot);
        if (model.slot(parent).isEmpty()) {
            return;
        }
        selectedSlot = parent;
        selectedCandidate = 0;
        listScroll = 0;
        AttachmentPreview.clear();
        AttachmentUiSounds.play(AttachmentUiSoundCues.Action.BACK);
    }

    private void savePreset() {
        String name = presetNameForSave();
        selectedPreset = name;
        AttachmentScreenSession.requestSavePreset(name);
    }

    private void loadPreset() {
        if (selectedPreset.isEmpty()) {
            return;
        }
        AttachmentScreenSession.requestLoadPreset(selectedPreset);
    }

    private void deletePreset() {
        if (selectedPreset.isEmpty()) {
            return;
        }
        AttachmentScreenSession.requestDeletePreset(selectedPreset);
        selectedPreset = "";
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (!AttachmentMouseInput.isPrimary(event.button()) || layout == null) {
            return super.mouseClicked(event, doubleClick);
        }
        List<Rect> presetRects = presetRects();
        for (int index = 0; index < presetRects.size(); index++) {
            if (presetRects.get(index).contains(event.x(), event.y())) {
                List<String> names = presetList().names();
                if (index < names.size()) {
                    selectedPreset = names.get(index);
                }
                return true;
            }
        }
        int slotRow = rowAt(layout.slots(), 11, slotScroll, event.x(), event.y());
        if (slotRow >= 0) {
            selectSlot(slotRow);
            return true;
        }
        int candidateRow = rowAt(layout.list(), 11, listScroll, event.x(), event.y());
        if (candidateRow >= 0) {
            List<AttachmentListEntry> candidates = model.candidatesFor(selectedSlot);
            if (candidateRow < candidates.size() && candidateRow != selectedCandidate) {
                selectedCandidate = candidateRow;
                AttachmentUiSounds.play(AttachmentUiSoundCues.Action.SELECT);
            }
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    private void selectSlot(int index) {
        List<AttachmentSlotEntry> slots = model.slots();
        if (index < 0 || index >= slots.size()) {
            return;
        }
        AttachmentSlotEntry entry = slots.get(index);
        if (entry.path().equals(selectedSlot)) {
            return;
        }
        selectedSlot = entry.path();
        selectedCandidate = 0;
        listScroll = 0;
        AttachmentPreview.clear();
        AttachmentUiSounds.play(AttachmentUiSoundCues.Action.SELECT);
        // One line per selection: enough to prove from a log that the connector really changed and which candidates it offers.
        Constants.LOG.info("[ARG] Attachment screen selected '{}' ({} candidate(s))", selectedSlot,
                model.candidatesFor(selectedSlot).size());
        if (weapon != null) {
            AttachmentScreenVisuals.playSlotPose(weapon, entry.slot());
        }
    }

    /**
     * @param area     the panel the rows are drawn in
     * @param header   the height the panel's title takes
     * @param scroll   the current scroll offset
     * @param mouseX   the mouse x
     * @param mouseY   the mouse y
     * @return the index of the row under the cursor, or {@code -1}
     */
    private int rowAt(Rect area, int header, int scroll, double mouseX, double mouseY) {
        return AttachmentRowHitTest.indexAt(area.x(), area.y() + header, area.width(),
                Math.max(0, area.height() - header), ROW_HEIGHT, scroll, mouseX, mouseY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (layout == null) {
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }
        int step = scrollY > 0 ? -1 : (scrollY < 0 ? 1 : 0);
        if (step == 0) {
            return false;
        }
        if (layout.slots().contains(mouseX, mouseY)) {
            slotScroll = clampScroll(slotScroll + step, model.slots().size(),
                    layout.slots().rowCapacity(ROW_HEIGHT) - 1);
            return true;
        }
        if (layout.list().contains(mouseX, mouseY)) {
            listScroll = clampScroll(listScroll + step, model.candidatesFor(selectedSlot).size(),
                    layout.list().rowCapacity(ROW_HEIGHT) - 1);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }
}
