package com.arg_studios.arg_weaponry.attachment.client.gui.screen;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.attachment.client.AttachmentPreview;
import com.arg_studios.arg_weaponry.attachment.client.animation.AttachmentScreenVisuals;
import com.arg_studios.arg_weaponry.attachment.client.audio.AttachmentUiSoundCues;
import com.arg_studios.arg_weaponry.attachment.client.audio.AttachmentUiSounds;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentGuiAssets;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentGuiCanvas;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentGuiPreferences;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentGuiRenderer;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentGuiSlider;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentGuiTextures;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentDisplayNames;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentTextKeys;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentScreenAnimation;
import com.arg_studios.arg_weaponry.attachment.client.gui.font.AttachmentFontMode;
import com.arg_studios.arg_weaponry.attachment.client.gui.font.AttachmentFonts;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentIconCache;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentMouseInput;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentRowHitTest;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentScreenModel;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentScreenSession;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentScreenTheme;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentStatLines;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentToast;
import com.arg_studios.arg_weaponry.attachment.client.gui.component.AttachmentListEntry;
import com.arg_studios.arg_weaponry.attachment.client.gui.component.AttachmentSlotEntry;
import com.arg_studios.arg_weaponry.attachment.category.AttachmentCategoryCatalog;
import com.arg_studios.arg_weaponry.attachment.client.gui.layout.AttachmentDetailsLayout;
import com.arg_studios.arg_weaponry.attachment.client.gui.layout.AttachmentFooterBar;
import com.arg_studios.arg_weaponry.attachment.client.gui.layout.AttachmentPanelLayout;
import com.arg_studios.arg_weaponry.attachment.client.gui.layout.AttachmentPreviewFit;
import com.arg_studios.arg_weaponry.attachment.client.gui.layout.AttachmentStatRows;
import com.arg_studios.arg_weaponry.attachment.client.gui.layout.Rect;
import com.arg_studios.arg_weaponry.attachment.inventory.AttachmentInventoryCounts;
import com.arg_studios.arg_weaponry.attachment.inventory.AttachmentItemTransfer;
import com.arg_studios.arg_weaponry.attachment.client.input.AttachmentKeys;
import com.arg_studios.arg_weaponry.attachment.client.input.AttachmentMovement;
import com.arg_studios.arg_weaponry.attachment.client.render.AttachmentRenderer;
import com.arg_studios.arg_weaponry.attachment.connector.ConnectorCatalog;
import com.arg_studios.arg_weaponry.attachment.connector.ConnectorResolver;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentLimits;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.networking.AttachmentHosts;
import com.arg_studios.arg_weaponry.attachment.networking.AttachmentRequestPayload;
import com.arg_studios.arg_weaponry.attachment.persistence.AttachmentStorage;
import com.arg_studios.arg_weaponry.attachment.preset.AttachmentPreset;
import com.arg_studios.arg_weaponry.attachment.preset.AttachmentPresetStorage;
import com.arg_studios.arg_weaponry.attachment.preset.AttachmentPresets;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRepository;
import com.arg_studios.arg_weaponry.features.tooltip.AttachmentTooltip;
import com.arg_studios.arg_weaponry.item.WeaponItem;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;


/**
 * The attachment customization screen.
 *
 * <h2>What it is</h2>
 * <p>A connected interface over the live world: the attachment-slot column on the left, the compatible attachments beside
 * it with the selected attachment's detail underneath, a compact preset strip and the control bar at the bottom. The right
 * of the screen is left completely alone - no background, no blur, no darkening - so the world and the first-person weapon
 * stay visible while the weapon plays its authored customization pose.</p>
 *
 * <h2>What it is not</h2>
 * <p>It is not the authority. Installing and removing are requests; the server decides and the approved tree arrives on the
 * item stack. The screen only ever shows what the stack says, plus the last verdict, so it can never display an
 * installation the server refused. Every value it draws - the slots, the candidates, the installed state, the stat lines -
 * is read from the existing attachment model, which this redesign does not touch.</p>
 */
public final class AttachmentScreen extends Screen {

    /** The room the heading leaves for the settings button at the right of the slot column. */
    private static final int ATTACHMENT_SLOTS_HEADING_RESERVE = 30;

    /** The slider the pointer is dragging: the global zoom. */
    private static final int DRAG_SCALE = 0;

    /** The slider the pointer is dragging: the component scale. */
    private static final int DRAG_ELEMENT = 1;

    /** The slider the pointer is dragging: the backdrop opacity. */
    private static final int DRAG_OPACITY = 2;

    /** The slider the pointer is dragging: the opacity of the interface's own surfaces. */
    private static final int DRAG_BACKGROUND = 3;

    /** The slider the pointer is dragging: this screen's own cue volume. */
    private static final int DRAG_SOUND = 4;

    /** The slider the pointer is dragging: the opacity of the interface's elements. */
    private static final int DRAG_ELEMENT_OPACITY = 5;

    /**
     * The scale of the interface's body text relative to the vanilla font.
     *
     * <p>The reference sets its labels distinctly larger than a chat line, and every secondary label - a slot's
     * installed attachment, a count, a statistic, a control's name - is drawn at this size. Keeping it in one
     * constant is what makes the hierarchy consistent: names use {@link #NAME_TEXT_SCALE}, headings scale on top
     * of this one, and all of them multiply the element scale.</p>
     */
    private static final float BODY_TEXT_SCALE = 1.35F;

    /** The scale of a row's name and of the details title: one step above the body text. */
    private static final float NAME_TEXT_SCALE = 1.55F;

    /** The status line of an empty slot, used when the language file has no entry for it. */
    private static final String NO_ATTACHMENT_FALLBACK = "No attachment";


    /**
     * The game font's line height.
     *
     * <p>Used where a vertical rhythm has to stay the same in every font mode - the settings popover - rather than following
     * the live font's metrics.</p>
     */
    private static final int VANILLA_LINE_HEIGHT = 9;

    private final WeaponItem weapon;
    private AttachmentPanelLayout layout;
    private AttachmentScreenModel model = AttachmentScreenModel.empty();
    private String selectedSlot = "";
    private int selectedCandidate;
    private int slotScroll;
    private int listScroll;
    /** The first modifier row the details panel shows; the wheel moves it when the rows do not all fit. */
    private int statScroll;
    /** The details panel's stat-row plan of the last frame, so the wheel hit-tests what was actually drawn. */
    private AttachmentStatRows statPlan;
    /** The attachment the last frame's stat plan described, so a new selection starts at its first row. */
    private String statPlanKey = "";
    private String selectedPreset = "";
    /** The answer count the screen has already reacted to. */
    private int answeredCues = AttachmentScreenSession.answered();

    /** The last placed footer hints, so a click hits the same rectangles that were drawn. */
    private List<AttachmentFooterBar.Hint> footerHints = List.of();

    /** The footer action the mouse is holding down, or {@code null}. */
    private AttachmentFooterBar.Action footerPressed;

    /** The confirmation/refusal toast currently fading, or {@code null}. */
    private AttachmentToast toast;

    /**
     * The factor the finished composition is drawn with this frame.
     *
     * <p>The layout is computed once, in design units, on {@link #canvas}; this factor is the only thing that changes when
     * the player zooms, and it is applied as a single pose transform around the composition's origin. Every panel, border,
     * icon, glyph, gap and keycap therefore grows or shrinks together - nothing in the screen is sized independently of it -
     * and the factor is clamped by the canvas so the composition can never leave the window.</p>
     */
    private float uiScale = 1.0F;

    /**
     * The design canvas the layout is computed for, and the factor it is drawn with.
     *
     * <p>The canvas depends on the window's shape only, never on the scale: that is what makes the slider a true zoom of
     * one composition instead of a re-layout at a different size.</p>
     */
    private AttachmentGuiCanvas canvas = AttachmentGuiCanvas.of(960, 540);

    /** Whether the compact scale/texture control under the slot card's title is open. */
    private boolean settingsOpen;

    /**
     * The font this screen draws with: the game's own, or the bundled ARG face.
     *
     * <p>{@link Screen#font} is final, so the mode cannot swap it. Every label in this screen is drawn through this field
     * instead, and it is re-resolved on every frame from {@code attachments_ui.font} - which is what makes the setting live
     * without a restart. Nothing outside this screen reads it, and the game's global font is never written to.</p>
     */
    private Font uiFont;

    /** The opening and closing transition; it owns every timing the screen uses for them. */
    private AttachmentScreenAnimation animation = AttachmentScreenAnimation.opening();

    /** Whether this screen instance has already played its opening cue, so a resize cannot replay it. */
    private boolean openCuePlayed;

    /** Whether the display-settings session has been opened, so a resize cannot recapture "saved" from unsaved edits. */
    private boolean settingsSessionStarted;

    /** The last frame's timestamp, for the animation's per-frame step. */
    private long lastFrameNanos;

    /**
     * The size of the interface's components relative to the design canvas, in force this frame.
     *
     * <p>Unlike {@link #uiScale} this value is not a pose multiplier: it is fed to the layout, so cards, bars, padding,
     * titles, icons and text sizes are computed from it and the components grow or shrink <em>inside</em> the composition.
     * The global zoom then magnifies the result.</p>
     */
    private float elementScale = 1.0F;

    /** Which slider is being dragged, and the pointer/value it started from. */
    private boolean draggingScale;
    private boolean draggingElement;
    private boolean draggingOpacity;
    private boolean draggingBackground;
    private boolean draggingSound;
    private boolean draggingElementOpacity;
    private AttachmentGuiSlider dragSlider;
    private float pendingScale = 1.0F;
    private float pendingElement = 1.0F;
    private float pendingOpacity;
    private float pendingBackground = 1.0F;
    private float pendingSound;
    private float pendingElementOpacity = 1.0F;
    private double dragStartX;
    private float dragStartValue;
    /** Screen pixels per unit of the dragged slider; captured once so a live rescale cannot feed back into the drag. */
    private float dragPixelsPerUnit = 1.0F;

    /**
     * @param weapon the weapon being customized
     */
    public AttachmentScreen(WeaponItem weapon) {
        super(Component.literal("ARG Attachments"));
        this.weapon = weapon;
    }

    @Override
    protected void init() {
        // The base class has just installed the game's font; keep a reference so the ARG face can be swapped in and out
        // without asking the game for it again (and without ever writing to the game's own font).
        if (uiFont == null) {
            uiFont = font;
        }
        if (!settingsSessionStarted) {
            AttachmentGuiPreferences.beginSession();
            settingsSessionStarted = true;
        }
        recomputeLayout();
        // A fresh screen starts silent: the hover gate is cleared so the first element the pointer touches is audible, and no
        // cue from a previous opening can be replayed.
        AttachmentUiSounds.reset();
        answeredCues = AttachmentScreenSession.answered();
        rebuild();
        // The opening cue belongs to the transition, not to a frame: it plays once, the first time this screen is set up.
        if (!openCuePlayed) {
            openCuePlayed = true;
            lastFrameNanos = System.nanoTime();
            AttachmentUiSounds.play(AttachmentUiSoundCues.Action.OPEN);
        }
    }

    /**
     * Recomputes the virtual canvas and the layout for the current scale.
     *
     * <p>Called every frame: the scale can change while the slider is dragged, and a layout that lagged one frame behind
     * the pose would tear the interface apart.</p>
     */
    private void recomputeLayout() {
        elementScale = activeElementScale();
        canvas = AttachmentGuiCanvas.of(width, height);
        // One layout, in design units, for a canvas that does not depend on either setting. The element scale is an input
        // of the layout itself (so the components resize), the global scale is the factor the finished design is drawn
        // with (so the whole interface zooms).
        layout = AttachmentPanelLayout.of(canvas.designWidth(), canvas.designHeight(), elementScale);
        uiScale = canvas.renderScale(width, height, activeScale());
        // Re-resolved every frame from the game's own font - never from `uiFont` itself. Resolving from the current value made
        // the switch one-way: in ARG mode it returned the bundled face (correct), and in Minecraft mode it returned its own
        // argument, which was already the bundled face, so switching back never took effect.
        //
        // The font mode is a live setting, and the screen is the only thing that ever sees the result; in the default mode
        // this is the game's font, untouched.
        uiFont = AttachmentFonts.resolve(font);
    }

    /**
     * @return the scale the player asked for: the dragged value while the scale slider is held, the stored value otherwise.
     *         The canvas clamps it to what the window can hold; nothing else in the screen does arithmetic on it.
     */
    private float activeScale() {
        return draggingScale ? pendingScale : AttachmentGuiPreferences.scale();
    }

    /** @return the component scale in force this frame: the dragged value while dragging, else the stored one. */
    private float activeElementScale() {
        return draggingElement ? pendingElement : AttachmentGuiPreferences.elementScale();
    }

    /** @return the backdrop opacity in force this frame. */
    private float activeTextureOpacity() {
        return draggingOpacity ? pendingOpacity : AttachmentGuiPreferences.textureOpacity();
    }

    /** @return the surface opacity in force this frame: the dragged value while dragging, else the stored one. */
    private float activeBackgroundOpacity() {
        return draggingBackground ? pendingBackground : AttachmentGuiPreferences.backgroundOpacity();
    }

    /** @return the cue volume in force this frame: the dragged value while dragging, else the stored one. */
    private float activeSoundVolume() {
        return draggingSound ? pendingSound : AttachmentGuiPreferences.soundVolume();
    }

    /** @return the element opacity in force this frame: the dragged value while dragging, else the stored one. */
    private float activeElementOpacity() {
        return draggingElementOpacity ? pendingElementOpacity : AttachmentGuiPreferences.elementOpacity();
    }

    /**
     * @param base the scale a piece of text is authored at
     * @return that scale multiplied by the element scale, so typography grows with the components
     */
    private float text(float base) {
        return base * elementScale;
    }

    /**
     * @param base a length in design units at the reference component size
     * @return that length at the current element scale, never below one pixel
     */
    private int px(int base) {
        return Math.max(1, Math.round(base * elementScale));
    }

    /** @return the line height one line of body text occupies at the current element scale. */
    private int bodyLineHeight() {
        return AttachmentScreenTheme.scaledLineHeight(uiFont, text(BODY_TEXT_SCALE));
    }

    /**
     * Draws one line of body text at the current element scale.
     *
     * @param graphics the graphics of the frame
     * @param value    the text
     * @param x        the left edge
     * @param y        the top edge
     * @param colour   the ARGB colour
     */
    private void body(GuiGraphicsExtractor graphics, String value, int x, int y, int colour) {
        AttachmentScreenTheme.scaledText(graphics, uiFont, value, x, y, text(BODY_TEXT_SCALE), colour);
    }

    /**
     * Draws one line of body text centred in a box.
     *
     * @param graphics the graphics of the frame
     * @param value    the text
     * @param left     the left edge of the box
     * @param top      the top edge of the box
     * @param width    the box width
     * @param height   the box height
     * @param colour   the ARGB colour
     */
    private void bodyCentered(GuiGraphicsExtractor graphics, String value, int left, int top, int width, int height,
                              int colour) {
        AttachmentScreenTheme.scaledTextCentered(graphics, uiFont, value, left, top, width, height,
                text(BODY_TEXT_SCALE), colour);
    }

    /**
     * @param value the text
     * @param width the available width in design units
     * @return the text trimmed to that width at the current element scale
     */
    private String bodyFit(String value, int width) {
        return AttachmentScreenTheme.scaledFit(uiFont, value, width, text(BODY_TEXT_SCALE));
    }

    /**
     * @param value the text
     * @return its width at the current element scale
     */
    private int bodyWidth(String value) {
        return AttachmentScreenTheme.scaledWidth(uiFont, value, text(BODY_TEXT_SCALE));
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
                limits, inventoryCounts());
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
        slotScroll = clampScroll(slotScroll, model.slots().size(), slotCapacity());
        listScroll = clampScroll(listScroll, candidates.size(), entryCapacity());
    }

    /**
     * @return the player's owned attachment counts
     */
    private AttachmentInventoryCounts inventoryCounts() {
        if (minecraft == null || minecraft.player == null) {
            return AttachmentInventoryCounts.EMPTY;
        }
        return AttachmentItemTransfer.countsOf(minecraft.player);
    }

    /** @return how many slot rows the sidebar shows at once. */
    private int slotCapacity() {
        return layout == null ? 0 : layout.slotRows().rowCapacity(layout.slotRowHeight());
    }

    /** @return how many attachment rows the list shows at once. */
    private int entryCapacity() {
        return layout == null ? 0 : optionRowsArea().rowCapacity(layout.optionRowHeight());
    }

    /**
     * @return whether the configuration column shows a breadcrumb above its heading: only a nested slot has a parent
     *         to return to, so only then does the reference spend a second band on it
     */
    private boolean showsBreadcrumb() {
        return canGoBack();
    }

    /** @return the band the configuration column's heading is drawn in. */
    private Rect headingBand() {
        return showsBreadcrumb() ? layout.options() : layout.nav();
    }

    /**
     * The list area of the configuration column.
     *
     * <p>The reference spends one band on the heading when a weapon connector is selected, and two when a nested
     * attachment is being configured - a breadcrumb line, then the section heading. The rows therefore start after one
     * band or after two, from the same layout, which is why this is computed here instead of being fixed in the layout:
     * the reclaimed band is exactly what makes the reference's option list start as high as it does.</p>
     *
     * @return the rows area of the option section
     */
    private Rect optionRowsArea() {
        if (layout == null) {
            return new Rect(0, 0, 0, 0);
        }
        Rect rows = layout.optionRows();
        if (showsBreadcrumb()) {
            return rows;
        }
        int top = Math.max(0, layout.nav().y() + layout.titleHeight());
        return new Rect(rows.x(), top, rows.width(), Math.max(0, layout.options().bottom() - top));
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

    // --- the frame -------------------------------------------------------------------------------------------

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        // Deliberately empty: the world and the first-person weapon must stay visible behind the interface. Vanilla would
        // otherwise darken and blur them, which is exactly what this screen must not do.
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /**
     * Starts the closing transition.
     *
     * <p>The screen is not dismissed here: the interface fades out first, and {@link #finishClose()} closes it when the
     * fade ends. Input stops being accepted the moment this is called, so a second key press during the transition cannot
     * act on a screen the player has already dismissed.</p>
     */
    @Override
    public void onClose() {
        AttachmentMovement.releaseAll();
        if (animation.finished()) {
            finishClose();
            return;
        }
        if (animation.close()) {
            AttachmentUiSounds.play(AttachmentUiSoundCues.Action.CLOSE);
        }
    }

    /**
     * Dismisses the screen once the closing transition has finished.
     *
     * <p>Also the path taken when the screen is removed by something else (a death, a world change, another screen): the
     * transition cannot run there, so the same cleanup happens immediately and exactly once.</p>
     */
    private void finishClose() {
        AttachmentGuiPreferences.discardUnsaved();
        AttachmentPreview.clear();
        AttachmentScreenVisuals.close();
        AttachmentUiSounds.reset();
        super.onClose();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        advanceAnimation();
        recomputeLayout();
        int pointerX = toVirtual(mouseX);
        int pointerY = toVirtual(mouseY);
        // The whole composition is drawn at the transition's opacity, and displaced by the transition's settle. Both are
        // compositor values: no panel, glyph or icon is animated individually, so the layout, the global scale and the
        // element scale are identical on every frame of the fade.
        float fade = animation.alpha();
        AttachmentGuiRenderer.setFade(fade);
        AttachmentScreenTheme.setFade(fade);
        AttachmentScreenTheme.setCanvasScale(uiScale);
        // The elements' own opacity is a separate axis from the transition: the transition fades everything, this fades the
        // furniture (cards, keycaps, icons, highlights) and leaves every label fully legible.
        AttachmentGuiRenderer.setElementFade(activeElementOpacity());
        // The interface is laid out in virtual pixels and drawn through one pose scale, so every surface, border, icon,
        // glyph and gap grows or shrinks together and the world on the right is never touched.
        graphics.pose().pushMatrix();
        graphics.pose().scale(uiScale, uiScale);
        graphics.pose().translate(0.0F, animation.offsetY());
        drawScrim(graphics);
        drawSurfaces(graphics);
        drawBackdrop(graphics);
        drawHeader(graphics);
        drawWeaponSelector(graphics);
        drawSlotColumn(graphics, pointerX, pointerY);
        drawNav(graphics, pointerX, pointerY);
        drawOptions(graphics, pointerX, pointerY);
        drawDetails(graphics);
        drawPreview(graphics);
        drawPresetRow(graphics, pointerX, pointerY);
        drawControls(graphics, pointerX, pointerY);
        drawSettings(graphics, pointerX, pointerY);
        drawToast(graphics);
        graphics.pose().popMatrix();
        // The fade is a per-frame compositor value: leaving it set would fade whatever the base class draws afterwards.
        AttachmentGuiRenderer.setFade(1.0F);
        AttachmentGuiRenderer.setElementFade(1.0F);
        AttachmentScreenTheme.setFade(1.0F);
        AttachmentScreenTheme.setCanvasScale(1.0F);
        // Audio feedback: a hover tick only when the pointer enters a different element, and one confirmation per answer the
        // server sent - a refused action is silent instead of sounding like a success.
        if (animation.acceptsInput()) {
            AttachmentUiSounds.hover(hoverKeyAt(pointerX, pointerY));
        }
        handleServerAnswer();
        super.extractRenderState(graphics, mouseX, mouseY, a);
        if (animation.finished()) {
            finishClose();
        }
    }

    /**
     * Steps the opening or closing transition by this frame's length.
     *
     * <p>The step is measured from {@link System#nanoTime()} rather than from the tick, because the fade has to finish even
     * if the game is ticking slowly, and it is clamped so a stalled frame cannot skip the whole transition.</p>
     */
    private void advanceAnimation() {
        long now = System.nanoTime();
        double delta = lastFrameNanos == 0L ? 0.0D : Math.min(0.05D, (now - lastFrameNanos) / 1.0E9D);
        lastFrameNanos = now;
        animation.advance(delta);
    }

    /**
     * @param screenCoordinate a coordinate of the pointer, in window GUI pixels
     * @return the matching coordinate inside the interface's virtual canvas
     */
    private int toVirtual(double screenCoordinate) {
        return canvas.toDesign(screenCoordinate, uiScale);
    }

    /**
     * Darkens the world on the interface's side of the screen, the way the reference frames its composition.
     *
     * <p>It is one stretched gradient strip drawn under everything else - widest at the left edge and gone before
     * the first-person weapon - so the interface reads as a lit surface over a dimmed world while the weapon stays
     * untouched. The strip carries its own alpha, so nothing else on the screen is affected.</p>
     *
     * @param graphics the graphics of the frame
     */
    private void drawScrim(GuiGraphicsExtractor graphics) {
        int width = Math.round(canvas.designWidth() * 0.68F);
        if (width > 0 && canvas.designHeight() > 0) {
            AttachmentGuiRenderer.stretch(graphics, AttachmentGuiTextures.SCRIM, 0, 0, width,
                    canvas.designHeight());
        }
    }

    /**
     * Repeats the technical tile across the whole interface, under every row, label and icon.
     *
     * <p>The opacity comes from the stored preference (or from the slider while it is being dragged), so the material can
     * be tuned down to nothing without touching the artwork or the code.</p>
     *
     * @param graphics the graphics of the frame
     */
    private void drawBackdrop(GuiGraphicsExtractor graphics) {
        // One material over the whole interface: the block (header and body) and the control bar below it, drawn on a single
        // grid so the pattern reads as continuous across the gap between them instead of restarting at each rectangle.
        Rect panel = layout.panel();
        Rect controls = layout.controls();
        float opacity = activeTextureOpacity();
        int tile = AttachmentGuiAssets.BACKDROP_TILE;
        AttachmentGuiRenderer.tiled(graphics, AttachmentGuiTextures.BACKDROP, panel.x(), panel.y(), panel.width(),
                panel.height(), tile, uiScale, opacity, panel.x(), panel.y());
        if (controls.width() > 0 && controls.height() > 0) {
            AttachmentGuiRenderer.tiled(graphics, AttachmentGuiTextures.BACKDROP, controls.x(), controls.y(),
                    controls.width(), controls.height(), tile, uiScale, opacity, panel.x(), panel.y());
        }
    }

    /**
     * Draws the surfaces: the connected panel, the branding bar, the column divider, the control bar and the details box.
     *
     * @param graphics the graphics of the frame
     */
    private void drawSurfaces(GuiGraphicsExtractor graphics) {
        // The surfaces take attachments_ui.background_opacity; the backdrop material behind them (drawBackdrop) takes
        // attachments_ui.texture_opacity. The two are deliberately separate: one makes the interface see-through, the other
        // makes the pattern on it stronger.
        //
        // Every visible boundary in this method is drawn exactly once, by the surface it belongs to:
        //   the panel owns the outer frame of the whole block;
        //   the header owns only the divider under itself (its other three edges are the panel's);
        //   the configuration column owns only the separator between it and the sidebar;
        //   the details box owns only the hairline above itself;
        //   the footer is a separate bar and owns its own frame.
        float opacity = AttachmentGuiPreferences.backgroundOpacity();
        Rect panel = layout.panel();
        AttachmentGuiRenderer.sliced(graphics, AttachmentGuiTextures.PANEL, AttachmentGuiTextures.PANEL_SLICE,
                panel.x(), panel.y(), panel.width(), panel.height(), opacity);
        Rect header = layout.header();
        AttachmentGuiRenderer.sliced(graphics, AttachmentGuiTextures.HEADER, AttachmentGuiTextures.HEADER_SLICE,
                header.x(), header.y(), header.width(), header.height(), opacity,
                AttachmentGuiRenderer.Edge.of(AttachmentGuiRenderer.Edge.BOTTOM));
        // The configuration column is one card: its navigation line, its option rows and the details box all sit on that
        // single surface. It is an inner surface, so it draws one separator - the edge it shares with the sidebar - and no
        // frame of its own; a frame here would sit a few units inside the panel's and read as a doubled border.
        Rect configCard = layout.configCard();
        if (configCard.width() > 0 && configCard.height() > 0) {
            AttachmentGuiRenderer.sliced(graphics, AttachmentGuiTextures.CARD,
                    AttachmentGuiTextures.CARD_SLICE, configCard.x(), configCard.y(), configCard.width(),
                    configCard.height(), opacity,
                    AttachmentGuiRenderer.Edge.of(AttachmentGuiRenderer.Edge.LEFT));
        }
        Rect controls = layout.controls();
        AttachmentGuiRenderer.sliced(graphics, AttachmentGuiTextures.FOOTER, AttachmentGuiTextures.FOOTER_SLICE,
                controls.x(), controls.y(), controls.width(), controls.height(), opacity);
        // The details box is a well cut into the configuration card. It keeps its fill and one hairline above it - the
        // separator from the option list - and nothing else: a four-sided box here would compete with the card's own left
        // separator and with the panel's frame.
        Rect details = layout.details();
        if (details.width() > 0 && details.height() > 0) {
            // The same well the box has always been, with the four-line box replaced by its top edge only.
            fill(graphics, details.x(), details.y(), details.right(), details.bottom(), 0x400A0810);
            AttachmentGuiRenderer.divider(graphics, details.x(), details.y(), details.width());
        }
    }

    /**
     * Fills a rectangle with the interface's current fade applied.
     *
     * <p>The extractor's {@code fill} takes its own ARGB colour and knows nothing about the transition, so every raw fill
     * this screen issues goes through here; without it the details frame and the slider rails would stay bright while the
     * rest of the interface faded out.</p>
     *
     * @param graphics the graphics of the frame
     * @param x0       left edge
     * @param y0       top edge
     * @param x1       right edge
     * @param y1       bottom edge
     * @param colour   the ARGB colour
     */
    private static void fill(GuiGraphicsExtractor graphics, int x0, int y0, int x1, int y1, int colour) {
        graphics.fill(x0, y0, x1, y1, AttachmentScreenTheme.faded(colour));
    }

    /**
     * @param value   the value to clamp
     * @param minimum the smallest it may be
     * @param maximum the largest it may be
     * @return the value inside those bounds
     */
    private static int clamp(int value, int minimum, int maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    /**
     * Draws the branding bar: the ARG wordmark, the two-line brand, the slash decoration and the centred title with its
     * violet underline - the reference's header, in the same order and proportions.
     *
     * @param graphics the graphics of the frame
     */
    private void drawHeader(GuiGraphicsExtractor graphics) {
        Rect header = layout.header();
        if (header.width() <= 0 || header.height() <= 0) {
            return;
        }
        int padding = Math.max(5, layout.padding() + 1);
        int logoHeight = clamp((int) Math.round(header.height() * 0.74D), 12, 40);
        int logoWidth = Math.round(logoHeight * AttachmentGuiTextures.LOGO_ASPECT);
        int cursor = header.x() + padding;
        AttachmentGuiRenderer.stretch(graphics, AttachmentGuiTextures.LOGO, cursor,
                header.y() + (header.height() - logoHeight) / 2, logoWidth, logoHeight);
        cursor += logoWidth + px(7);

        float brandScale = text(1.2F);
        int brandWidth = AttachmentScreenTheme.scaledWidth(uiFont, "WORKSHOP ORIGINS", brandScale);
        if (header.width() >= logoWidth + brandWidth + 150) {
            int brandTop = header.y() + (header.height() - 2 * AttachmentScreenTheme.scaledLineHeight(uiFont,
                    brandScale)) / 2;
            AttachmentScreenTheme.scaledText(graphics, uiFont, "WEAPONRY", cursor, brandTop,
                    brandScale, AttachmentScreenTheme.TEXT_SECONDARY);
            AttachmentScreenTheme.scaledText(graphics, uiFont, "WORKSHOP ORIGINS", cursor,
                    brandTop + AttachmentScreenTheme.scaledLineHeight(uiFont, brandScale),
                    brandScale, AttachmentScreenTheme.TEXT_SECONDARY);
            cursor += brandWidth + px(9);
            int slashSize = clamp((int) Math.round(header.height() * 0.52D), 8, 28);
            AttachmentGuiRenderer.stretch(graphics, AttachmentGuiTextures.SLASHES, cursor,
                    header.y() + (header.height() - slashSize) / 2, slashSize, slashSize);
            cursor += slashSize + px(6);
        }

        String title = "ATTACHMENTS";
        float titleScale = text(1.95F);
        int tracking = Math.max(1, px(2));
        int titleWidth = AttachmentScreenTheme.scaledHeadingWidth(uiFont, title, titleScale, tracking);
        int available = header.right() - padding - cursor - 10;
        if (available < titleWidth) {
            int withoutBrand = header.right() - padding - (header.x() + padding + logoWidth + 8) - 10;
            if (withoutBrand < titleWidth) {
                return;
            }
            cursor = header.x() + padding + logoWidth + 8;
            available = withoutBrand;
        }
        // The reference centres the title over the configuration column, not over the whole panel: the branding
        // keeps the left of the bar and the title sits over the cards it belongs to.
        Rect config = layout.configCard();
        int centre = config.width() > 0 ? config.centreX() : header.centreX();
        int titleX = Math.max(cursor + 10, Math.min(centre - titleWidth / 2, header.right() - padding - titleWidth));
        int titleY = header.y() + (header.height() - AttachmentScreenTheme.scaledLineHeight(uiFont, titleScale)) / 2 - 1;
        AttachmentScreenTheme.scaledHeading(graphics, uiFont, title, titleX, titleY, titleScale,
                AttachmentScreenTheme.TEXT, tracking);
        AttachmentGuiRenderer.accent(graphics, titleX - px(10), header.bottom() - px(7), titleWidth + px(20),
                Math.max(2, px(4)));
    }

    /**
     * Draws the weapon selector in the top-right corner: previous arrow, identifier, position and next arrow.
     *
     * <p>The arrows are decoration: this screen has no weapon-switching feature, and the task is explicit that a control
     * must not pretend to do something the mod cannot do. The identifier and the count are live.</p>
     *
     * @param graphics the graphics of the frame
     */
    /**
     * The held weapon's player-facing name.
     *
     * <p>It is the item's own translated name - the same string the inventory, a tooltip and the hotbar show - so the
     * selector never prints a registry identifier. A language file that has no entry for the weapon leaves
     * {@code getHoverName()} returning the translation key itself; that is detected and replaced by the readable form of
     * the definition's name, which is the same fallback the attachment labels use.</p>
     *
     * @return the name to draw, never empty (a dash when no weapon is being customized)
     */
    private String weaponName() {
        if (weapon == null) {
            return "-";
        }
        ItemStack stack = heldStack();
        if (!stack.isEmpty() && stack.getItem() == weapon) {
            String translated = stack.getHoverName().getString();
            if (translated != null && !translated.isBlank() && !translated.equals(weapon.getDescriptionId())) {
                return translated;
            }
        }
        String fallback = AttachmentTextKeys.pretty(weapon.definition().name());
        return fallback.isBlank() ? AttachmentTextKeys.pretty(weapon.definition().authoritativeId().path()) : fallback;
    }

    private void drawWeaponSelector(GuiGraphicsExtractor graphics) {
        Rect selector = layout.weaponSelector();
        if (selector.width() < 48 || selector.height() <= 0) {
            return;
        }
        AttachmentGuiRenderer.keyChip(graphics, selector.x(), selector.y(), selector.width(), selector.height());
        int textY = selector.y() + (selector.height() - bodyLineHeight()) / 2;
        int arrow = clamp(selector.height() - 8, 6, 12);
        AttachmentGuiRenderer.mirroredIcon(graphics, AttachmentGuiTextures.CHEVRON, selector.x() + 5,
                selector.y() + (selector.height() - arrow) / 2, arrow);
        AttachmentGuiRenderer.icon(graphics, AttachmentGuiTextures.CHEVRON,
                selector.right() - 5 - arrow, selector.y() + (selector.height() - arrow) / 2, arrow);
        String name = weaponName();
        String counter = (model.installedCount()) + " / " + model.limits().maxTotal();
        int innerLeft = selector.x() + px(7) + arrow;
        int innerRight = selector.right() - px(7) - arrow;
        // The counter is measured at the size it is drawn at, then the name gets whatever is left: the two can never
        // overlap and neither can leave the chip.
        String shownCounter = bodyFit(counter, Math.max(0, innerRight - innerLeft - px(12)));
        int counterWidth = bodyWidth(shownCounter);
        String shownName = bodyFit(name, innerRight - innerLeft - counterWidth - px(8));
        body(graphics, shownName, innerLeft, textY, AttachmentScreenTheme.TEXT);
        body(graphics, shownCounter, innerRight - counterWidth, textY,
                AttachmentScreenTheme.TEXT_SECONDARY);
    }

    // --- the slot column -------------------------------------------------------------------------------------

    /**
     * Draws the slot column: the ATTACHMENT SLOTS heading, the tool's settings button at its right, one card per
     * connector, and - only when the weapon has stored presets - a compact preset row at the foot of the column.
     *
     * @param graphics the graphics of the frame
     * @param mouseX   the pointer, in virtual pixels
     * @param mouseY   the pointer, in virtual pixels
     */
    private void drawSlotColumn(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        Rect column = layout.slots();
        Rect rows = layout.slotRows();
        if (column.width() <= 0 || column.height() <= 0) {
            return;
        }
        int inset = layout.rowInset();
        int headingWidth = Math.max(0, column.width() - 2 * inset - ATTACHMENT_SLOTS_HEADING_RESERVE);
        float headingScale = AttachmentScreenTheme.fittedScale(uiFont, "ATTACHMENT SLOTS", headingWidth, text(2.05F));
        AttachmentScreenTheme.scaledText(graphics, uiFont, "ATTACHMENT SLOTS", column.x() + inset,
                column.y() + Math.max(1, (layout.titleHeight() - AttachmentScreenTheme.scaledLineHeight(uiFont,
                        headingScale)) / 2), headingScale, AttachmentScreenTheme.TEXT);
        drawSettings(graphics, mouseX, mouseY);

        List<AttachmentSlotEntry> slots = model.slots();
        if (slots.isEmpty()) {
            // A weapon whose model declares no connector gets one statement and nothing under it. Why the list is empty
            // is diagnostics - it names bones, ids and the pack that was loaded - so it belongs in the log, where
            // AttachmentHosts already reports it, and never in the interface.
            drawWrapped(graphics, translated("gui.arg_weaponry.attachments.no_attachments", "No attachments"),
                    rows.x(), rows.y(), rows.width(), AttachmentScreenTheme.WARNING);
            return;
        }
        int rowHeight = layout.slotRowHeight();
        int capacity = rows.rowCapacity(rowHeight);
        for (int index = 0; index < capacity; index++) {
            int slotIndex = index + slotScroll;
            if (slotIndex >= slots.size()) {
                break;
            }
            drawSlotRow(graphics, slots.get(slotIndex), rows.row(rowHeight, index), rowHeight, mouseX, mouseY);
        }
        if (slots.size() > capacity) {
            String scroll = (slotScroll + 1) + "-" + Math.min(slots.size(), slotScroll + capacity) + " / "
                    + slots.size();
            String shown = bodyFit(scroll, rows.width());
            body(graphics, shown, rows.right() - bodyWidth(shown),
                    rows.bottom() - bodyLineHeight(), AttachmentScreenTheme.TEXT_MUTED);
        }
    }

    /**
     * Draws one slot card: the slot's icon, its name and one status line, vertically centred as a block.
     *
     * <p>It shows exactly two pieces of text. The name comes from the connector, the status from the installed attachment's
     * translation - or the fixed "No attachment" when the slot is empty. Internal ids never reach this card, and an
     * attachment whose definition could not be resolved is treated as empty rather than rendered as its identifier.</p>
     *
     * @param graphics  the graphics of the frame
     * @param entry     the slot
     * @param row       the card's rectangle
     * @param rowHeight the card's height
     * @param mouseX    the pointer
     * @param mouseY    the pointer
     */
    private void drawSlotRow(GuiGraphicsExtractor graphics, AttachmentSlotEntry entry, Rect row, int rowHeight,
                             int mouseX, int mouseY) {
        boolean selected = entry.path().equals(selectedSlot);
        boolean hovered = row.contains(mouseX, mouseY);
        AttachmentGuiRenderer.row(graphics,
                selected ? AttachmentGuiTextures.SLOT_SELECTED
                        : hovered ? AttachmentGuiTextures.SLOT_HOVER : AttachmentGuiTextures.SLOT_NORMAL,
                row.x(), row.y() + 1, row.width(), Math.max(0, rowHeight - 1));

        int nested = nestedSlotCount(entry);
        int chevron = entry.isOccupied() ? clamp((int) Math.round(rowHeight * 0.2D), 6, 14) : 0;
        // One shared left inset and one shared gap: the icon and the text of every card line up with every other card,
        // whatever it holds, because they are computed from the card's own height rather than from its content.
        int iconSize = clamp((int) Math.round(rowHeight * 0.5D), 8, 34);
        int inset = Math.round(rowHeight * 0.34F);
        int indent = Math.min(8, Math.max(0, entry.depth()) * 5);
        int iconX = row.x() + inset + indent;
        int textX = iconX + iconSize + Math.round(rowHeight * 0.2F);
        int textRight = row.right() - Math.round(rowHeight * 0.16F) - (chevron > 0 ? chevron + px(4) : 0);
        int textWidth = Math.max(0, textRight - textX);

        AttachmentCategoryCatalog catalog = AttachmentRepository.registry().categoryCatalog();
        String categoryId = categoryOf(entry);
        Identifier icon = AttachmentIconCache.categoryIcon(catalog, categoryId);
        if (icon != null) {
            AttachmentGuiRenderer.icon(graphics, icon, iconX, row.y() + (rowHeight - iconSize) / 2, iconSize);
        }

        // Two lines, always both present: the slot's name and its state. The name is the category label the pack
        // declared (raw id when it declared none), or the connector's own name when no category describes it. The state
        // is the attachment's translated name or the fixed "No attachment" - never an internal id.
        String name = slotLabel(entry, catalog);
        String state = slotState(entry);
        int stateColour = entry.isOccupied() ? AttachmentScreenTheme.TEXT_SECONDARY
                : AttachmentScreenTheme.TEXT_MUTED;
        float nameScale = text(NAME_TEXT_SCALE);
        float stateScale = text(BODY_TEXT_SCALE);
        int nameLine = AttachmentScreenTheme.scaledLineHeight(uiFont, nameScale);
        int stateLine = AttachmentScreenTheme.scaledLineHeight(uiFont, stateScale);
        // An attachment that exposes child slots keeps its "Configure (n)" affordance as a third line, because that is how the
        // screen has always said "this row can be entered further".
        int lines = nested > 0 ? 3 : 2;
        // Vertically centred as a block: the lines are placed by their own measured height, so a card with a long name and one
        // with a short name sit on exactly the same axis - and so does a card with a third line.
        int blockHeight = nameLine + (lines - 1) * stateLine;
        int blockTop = row.y() + Math.max(0, (rowHeight - blockHeight) / 2);
        String shownName = AttachmentScreenTheme.scaledFit(uiFont, name, textWidth, nameScale);
        AttachmentScreenTheme.scaledText(graphics, uiFont, shownName, textX, blockTop, nameScale,
                AttachmentScreenTheme.TEXT);
        String shownState = bodyFit(state, textWidth);
        body(graphics, shownState, textX, blockTop + nameLine - px(1), stateColour);
        if (nested > 0) {
            String indicator = bodyFit("-> Configure (" + nested + ")", textWidth);
            body(graphics, indicator, textX, blockTop + nameLine + stateLine - px(2),
                    AttachmentScreenTheme.TEXT_ACCENT);
        }

        if (chevron > 0) {
            AttachmentGuiRenderer.icon(graphics, AttachmentGuiTextures.CHEVRON,
                    row.right() - Math.round(rowHeight * 0.12F) - chevron,
                    row.y() + (rowHeight - chevron) / 2, chevron);
        }
    }

    /**
     * @param entry a slot
     * @return the category a slot shows: the installed attachment's category when it holds one, otherwise the connector's
     *         own name, which is what makes an empty and an occupied card of the same slot share a category
     */
    private String categoryOf(AttachmentSlotEntry entry) {
        if (entry.isOccupied() && entry.installed().category() != null) {
            return entry.installed().category().id();
        }
        return entry.slot();
    }

    /**
     * The name of a slot row.
     *
     * <p>When the packs describe the slot's category, its declared name is used - translated, or exactly as written when
     * the language has no entry, or the raw category id when no definition declared one. A connector no category
     * describes (an accessory rail a pack never named, for example) keeps its own humanised label rather than showing an
     * identifier the pack never wrote.</p>
     *
     * @param entry   a slot
     * @param catalog what the packs declared about their categories, may be {@code null}
     * @return the label shown in the sidebar
     */
    private String slotLabel(AttachmentSlotEntry entry, AttachmentCategoryCatalog catalog) {
        String category = categoryOf(entry);
        if (catalog != null && catalog.find(category) != null) {
            return catalog.label(category, key -> translated(key, null));
        }
        return entry.label();
    }

    /**
     * The second line of a slot card.
     *
     * <p>An occupied slot shows the installed attachment's translated name; an empty one shows the fixed
     * {@code No attachment}. Nothing else is possible: an attachment whose definition could not be resolved is treated as
     * empty rather than rendered as its identifier.</p>
     *
     * @param entry a slot
     * @return the status line
     */
    private String slotState(AttachmentSlotEntry entry) {
        if (!entry.isOccupied()) {
            return noAttachmentLabel();
        }
        String name = AttachmentDisplayNames.name(entry.installed());
        return name.isBlank() ? noAttachmentLabel() : name;
    }

    /** @return the localized "No attachment" label used by every empty slot and attachment list. */
    private static String noAttachmentLabel() {
        String translated = AttachmentDisplayNames.firstTranslated(
                java.util.List.of("gui.arg_weaponry.attachments.no_attachment"));
        return translated == null ? NO_ATTACHMENT_FALLBACK : translated;
    }

    /**
     * @param entry a slot
     * @return how many child slots the attachment installed there exposes
     */
    private int nestedSlotCount(AttachmentSlotEntry entry) {
        if (!entry.isOccupied()) {
            return 0;
        }
        int count = 0;
        for (AttachmentSlotEntry other : model.slots()) {
            if (other.depth() > entry.depth() && other.path().startsWith(entry.path() + "/")) {
                count++;
            }
        }
        return count;
    }

    // --- the configuration column ----------------------------------------------------------------------------

    /**
     * Draws the navigation line above the option section: the selected category's icon, the breadcrumb of the current
     * attachment, and - when there is a parent level to return to - the "Back to Weapon" button.
     *
     * @param graphics the graphics of the frame
     * @param mouseX   the pointer, in virtual pixels
     * @param mouseY   the pointer, in virtual pixels
     */
    private void drawNav(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        Rect nav = layout.nav();
        if (nav.width() <= 0 || nav.height() <= 0) {
            return;
        }
        if (!showsBreadcrumb()) {
            // A weapon-level connector has no parent level, so the reference spends this band on the section heading
            // instead of a breadcrumb - see headingBand().
            return;
        }
        AttachmentSlotEntry slot = selectedSlotEntry();
        float scale = text(1.6F);
        int lineHeight = AttachmentScreenTheme.scaledLineHeight(uiFont, scale);
        int textY = nav.y() + (nav.height() - lineHeight) / 2;
        int iconSize = clamp(nav.height() - 8, 8, 20);
        AttachmentCategoryCatalog catalog = AttachmentRepository.registry().categoryCatalog();
        String category = slot == null ? "WEAPON" : slotLabel(slot, catalog).toUpperCase(Locale.ROOT);
        Identifier icon = slot == null ? null : AttachmentIconCache.categoryIcon(catalog, categoryOf(slot));
        int iconX = nav.x() + layout.rowInset();
        if (icon != null) {
            AttachmentGuiRenderer.icon(graphics, icon, iconX, nav.y() + (nav.height() - iconSize) / 2, iconSize);
        }
        int cursor = iconX + (icon != null ? iconSize + 6 : 0);
        int backWidth = backButtonWidth();
        int rightLimit = nav.right() - (backWidth > 0 ? backWidth + 8 : 0);
        AttachmentScreenTheme.scaledText(graphics, uiFont,
                AttachmentScreenTheme.scaledFit(uiFont, category, Math.max(0, rightLimit - cursor), scale),
                cursor, textY, scale, AttachmentScreenTheme.TEXT_ACCENT);
        cursor += AttachmentScreenTheme.scaledWidth(uiFont, category, scale) + 5;
        AttachmentScreenTheme.scaledText(graphics, uiFont, ">", cursor, textY, scale,
                AttachmentScreenTheme.TEXT_MUTED);
        cursor += AttachmentScreenTheme.scaledWidth(uiFont, ">", scale) + 5;
        String current = slot != null && slot.isOccupied()
                ? AttachmentDisplayNames.name(slot.installed()) : noAttachmentLabel();
        AttachmentScreenTheme.scaledText(graphics, uiFont,
                AttachmentScreenTheme.scaledFit(uiFont, current, Math.max(0, rightLimit - cursor), scale), cursor,
                textY, scale, AttachmentScreenTheme.TEXT);
        if (backWidth > 0) {
            Rect back = backButtonRect();
            boolean hovered = back.contains(mouseX, mouseY);
            AttachmentGuiRenderer.row(graphics,
                    hovered ? AttachmentGuiTextures.SLOT_HOVER : AttachmentGuiTextures.SLOT_NORMAL,
                    back.x(), back.y(), back.width(), back.height());
            int chevron = clamp(back.height() - 8, 5, 10);
            AttachmentGuiRenderer.mirroredIcon(graphics, AttachmentGuiTextures.CHEVRON, back.x() + 5,
                    back.y() + (back.height() - chevron) / 2, chevron);
            String label = bodyFit("Back to Weapon", back.width() - chevron - px(14));
            int labelLeft = back.x() + 6 + chevron;
            bodyCentered(graphics, label, labelLeft, back.y(), Math.max(0, back.right() - labelLeft - px(4)),
                    back.height(), AttachmentScreenTheme.TEXT_ACCENT);
        }
    }

    /** @return whether a parent level exists, i.e. whether the back button means anything right now. */
    private boolean canGoBack() {
        return !selectedSlot.isEmpty() && selectedSlot.indexOf(AttachmentInstall.SEPARATOR) >= 0
                && model.slot(AttachmentScreenModel.hostPathOf(selectedSlot)).isPresent();
    }

    /** @return the width of the back button, or {@code 0} when there is nowhere to go back to. */
    private int backButtonWidth() {
        if (!canGoBack()) {
            return 0;
        }
        Rect nav = layout.nav();
        return Math.min(Math.max(64, bodyWidth("Back to Weapon") + px(24)), Math.max(0, nav.width() / 2));
    }

    /** @return the back button's rectangle; empty when there is nowhere to go back to. */
    private Rect backButtonRect() {
        int width = backButtonWidth();
        Rect nav = layout.nav();
        if (width <= 0) {
            return new Rect(nav.right(), nav.y(), 0, 0);
        }
        int height = Math.min(nav.height() - 2, Math.max(12, nav.height() - 4));
        return new Rect(nav.right() - width, nav.y() + (nav.height() - height) / 2, width, Math.max(0, height));
    }

    /**
     * Draws the option section: its heading, the slot count, and one large card per compatible attachment.
     *
     * @param graphics the graphics of the frame
     * @param mouseX   the pointer
     * @param mouseY   the pointer
     */
    private void drawOptions(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        Rect section = headingBand();
        Rect rows = optionRowsArea();
        if (section.width() <= 0 || section.height() <= 0) {
            return;
        }
        int inset = layout.rowInset();
        List<AttachmentSlotEntry> slots = model.slots();
        AttachmentSlotEntry slot = selectedSlotEntry();
        AttachmentCategoryCatalog catalog = AttachmentRepository.registry().categoryCatalog();
        List<AttachmentListEntry> candidates = model.candidatesFor(selectedSlot);
        int nested = slot == null ? 0 : nestedSlotCount(slot);
        String heading;
        String suffix;
        String count;
        if (slot != null && slot.isOccupied() && nested > 0) {
            // An occupied slot whose attachment exposes child connectors: the column lists what can be mounted
            // on that attachment, exactly as the reference does for an optic with an accessory mount.
            heading = "ATTACHMENT SLOTS";
            suffix = " (" + AttachmentDisplayNames.name(slot.installed()).toUpperCase(Locale.ROOT) + ")";
            count = nested + (nested == 1 ? " SLOT" : " SLOTS");
        } else if (slot != null && slot.depth() == 0) {
            // A weapon-level connector: the column lists the attachments that fit it, and the count reads as
            // "installed / offered" like the reference's "1 / 1".
            heading = slotLabel(slot, catalog).toUpperCase(Locale.ROOT) + " ATTACHMENTS";
            suffix = "";
            count = (slot.isOccupied() ? 1 : 0) + " / " + candidates.size();
        } else {
            heading = "ATTACHMENT SLOTS";
            suffix = slot == null ? "" : " (" + slotLabel(slot, catalog).toUpperCase(Locale.ROOT) + ")";
            count = candidates.size() + (candidates.size() == 1 ? " SLOT" : " SLOTS");
        }
        String shownCount = bodyFit(count, Math.max(px(12), rows.width() / 3));
        int countWidth = bodyWidth(shownCount);
        int headingBox = Math.max(0, section.width() - 2 * inset - countWidth - px(10));
        float scale = AttachmentScreenTheme.fittedScale(uiFont, heading + suffix, headingBox, text(1.9F));
        int headingY = section.y() + Math.max(1, (layout.titleHeight() - AttachmentScreenTheme.scaledLineHeight(uiFont,
                scale)) / 2);
        int headingX = section.x() + inset;
        AttachmentScreenTheme.scaledText(graphics, uiFont, heading, headingX, headingY, scale,
                AttachmentScreenTheme.TEXT);
        if (!suffix.isEmpty()) {
            AttachmentScreenTheme.scaledText(graphics, uiFont, suffix,
                    headingX + AttachmentScreenTheme.scaledWidth(uiFont, heading, scale), headingY, scale,
                    AttachmentScreenTheme.TEXT_MUTED);
        }
        body(graphics, shownCount, section.right() - inset - countWidth,
                headingY + AttachmentScreenTheme.scaledLineHeight(uiFont, scale) - bodyLineHeight() - 1,
                AttachmentScreenTheme.TEXT_MUTED);

        if (candidates.isEmpty()) {
            // One line, and only one: the player-facing statement of the empty state. The rejection reason behind it is
            // diagnostics (it names tags, groups and limits), so it belongs in the log - where it already is - and never in
            // the interface. A weapon that offers no connector at all has nothing to select, so the prompt is not drawn:
            // the slot column already says so.
            if (!slots.isEmpty()) {
                String hint = selectedSlot.isEmpty() ? "Select a slot" : "No compatible attachment";
                body(graphics, bodyFit(hint, rows.width()), rows.x(), rows.y() + 2, AttachmentScreenTheme.WARNING);
            }
            return;
        }
        int rowHeight = layout.optionRowHeight();
        int capacity = rows.rowCapacity(rowHeight);
        for (int index = 0; index < capacity; index++) {
            int candidateIndex = index + listScroll;
            if (candidateIndex >= candidates.size()) {
                break;
            }
            drawOptionRow(graphics, candidates.get(candidateIndex), rows.row(rowHeight, index), rowHeight,
                    candidateIndex == selectedCandidate, mouseX, mouseY);
        }
        String message = AttachmentScreenSession.lastMessage();
        if (!message.isEmpty()) {
            String text = bodyFit("Refused: " + message, rows.width());
            body(graphics, text, rows.right() - bodyWidth(text),
                    rows.bottom() - bodyLineHeight(), AttachmentScreenTheme.WARNING);
        } else if (candidates.size() > capacity) {
            String scroll = (listScroll + 1) + "-" + Math.min(candidates.size(), listScroll + capacity) + " / "
                    + candidates.size();
            String shown = bodyFit(scroll, rows.width());
            body(graphics, shown, rows.right() - bodyWidth(shown),
                    rows.bottom() - bodyLineHeight(), AttachmentScreenTheme.TEXT_MUTED);
        }
    }

    /**
     * Draws one option card: the attachment's icon and picture, its name, its kind, and the right-facing chevron that
     * says the row can be entered.
     *
     * @param graphics  the graphics of the frame
     * @param entry     the attachment
     * @param row       the card's rectangle
     * @param rowHeight the card's height
     * @param selected  whether this card is the highlighted one
     * @param mouseX    the pointer
     * @param mouseY    the pointer
     */
    private void drawOptionRow(GuiGraphicsExtractor graphics, AttachmentListEntry entry, Rect row, int rowHeight,
                               boolean selected, int mouseX, int mouseY) {
        boolean locked = entry.locked();
        boolean hovered = !selected && !locked && row.contains(mouseX, mouseY);
        AttachmentGuiRenderer.row(graphics,
                selected ? AttachmentGuiTextures.SLOT_SELECTED
                        : hovered ? AttachmentGuiTextures.SLOT_HOVER : AttachmentGuiTextures.SLOT_NORMAL,
                row.x(), row.y() + 1, row.width(), Math.max(0, rowHeight - 2));
        int iconSize = clamp((int) Math.round(rowHeight * 0.46D), 8, 32);
        int contentX = row.x() + Math.round(rowHeight * 0.2F);
        AttachmentCategoryCatalog catalog = AttachmentRepository.registry().categoryCatalog();
        Identifier icon = AttachmentIconCache.icon(entry.definition(), catalog);
        if (icon != null) {
            AttachmentGuiRenderer.icon(graphics, icon, contentX, row.y() + (rowHeight - iconSize) / 2, iconSize,
                    locked ? 0.38F : 1.0F);
        }

        float nameScale = text(NAME_TEXT_SCALE);
        int nameX = contentX + iconSize + Math.round(rowHeight * 0.18F);
        int chevron = clamp((int) Math.round(rowHeight * 0.18D), 6, 14);
        int lock = clamp((int) Math.round(rowHeight * 0.28D), 8, 16);
        boolean equipped = entry.installed() && !hasChildSlots(entry);
        int rightReserve;
        if (locked) {
            rightReserve = lock + Math.round(rowHeight * 0.16F) + 6;
        } else if (equipped) {
            rightReserve = equippedBadgeWidth(rowHeight) + Math.round(rowHeight * 0.14F);
        } else {
            rightReserve = chevron + Math.round(rowHeight * 0.16F) + 6;
        }
        int textWidth = Math.max(0, row.right() - rightReserve - nameX);
        float stateScale = text(BODY_TEXT_SCALE);
        int nameLine = AttachmentScreenTheme.scaledLineHeight(uiFont, nameScale);
        int stateLine = AttachmentScreenTheme.scaledLineHeight(uiFont, stateScale);
        int blockHeight = nameLine + stateLine - px(2);
        int blockTop = row.y() + Math.max(0, (rowHeight - blockHeight) / 2);
        String name = AttachmentDisplayNames.name(entry.definition());
        if (!locked && entry.ownedCount() > 1) {
            name = name + "  x" + entry.ownedCount();
        }
        String shownName = AttachmentScreenTheme.scaledFit(uiFont, name, textWidth, nameScale);
        AttachmentScreenTheme.scaledText(graphics, uiFont, shownName, nameX, blockTop, nameScale,
                locked ? AttachmentScreenTheme.TEXT_MUTED : AttachmentScreenTheme.TEXT);
        String subtitle;
        int subtitleColour;
        if (locked) {
            subtitle = translated("gui.arg_weaponry.attachments.not_in_inventory", "Not in inventory");
            subtitleColour = AttachmentScreenTheme.TEXT_MUTED;
        } else {
            subtitle = AttachmentDisplayNames.category(entry.definition(), catalog);
            String zoom = entry.zoomLabel();
            if (!zoom.isEmpty()) {
                subtitle = subtitle.isEmpty() ? "Magnifier (" + zoom + ")" : subtitle + "  -  " + zoom;
            }
            subtitleColour = AttachmentScreenTheme.TEXT_SECONDARY;
        }
        body(graphics, bodyFit(subtitle, textWidth), nameX, blockTop + nameLine - px(2), subtitleColour);
        if (locked) {
            AttachmentGuiRenderer.icon(graphics, AttachmentGuiTextures.LOCK,
                    row.right() - Math.round(rowHeight * 0.16F) - lock,
                    row.y() + (rowHeight - lock) / 2, lock, 0.85F);
        } else if (equipped) {
            drawEquippedBadge(graphics, row, rowHeight);
        } else {
            AttachmentGuiRenderer.icon(graphics, AttachmentGuiTextures.CHEVRON,
                    row.right() - Math.round(rowHeight * 0.16F) - chevron,
                    row.y() + (rowHeight - chevron) / 2, chevron);
        }
    }

    /**
     * Draws the "EQUIPPED" pill on the right of an option card: the badge sheet, the tick icon and the label.
     *
     * @param graphics  the graphics of the frame
     * @param row       the card
     * @param rowHeight the card's height
     */
    private void drawEquippedBadge(GuiGraphicsExtractor graphics, Rect row, int rowHeight) {
        String label = "EQUIPPED";
        int height = clamp(Math.round(rowHeight * 0.42F), 10, 26);
        int tick = Math.max(4, height - px(6));
        int width = bodyWidth(label) + tick + px(14);
        int x = row.right() - Math.round(rowHeight * 0.14F) - width;
        int y = row.y() + (rowHeight - height) / 2;
        if (width <= 0 || x < row.x()) {
            return;
        }
        AttachmentGuiRenderer.badge(graphics, x, y, width, height);
        AttachmentGuiRenderer.icon(graphics, AttachmentGuiTextures.CHECK, x + px(5),
                y + (height - tick) / 2, tick);
        body(graphics, label, x + px(5) + tick + px(4), y + (height - bodyLineHeight()) / 2,
                AttachmentScreenTheme.TEXT);
    }

    /**
     * @param rowHeight the option card's height
     * @return how wide the EQUIPPED pill is, so the name can truncate before it instead of running into it
     */
    private int equippedBadgeWidth(int rowHeight) {
        int height = clamp(Math.round(rowHeight * 0.42F), 10, 26);
        int tick = Math.max(4, height - px(6));
        return bodyWidth("EQUIPPED") + tick + px(14);
    }

    /**
     * @param entry an attachment
     * @return whether the attachment's model exposes child connectors, i.e. whether its row can be entered
     */
    private boolean hasChildSlots(AttachmentListEntry entry) {
        AttachmentRegistry registry = AttachmentRepository.registry();
        ContentPack pack = registry.packOf(entry.definition().id());
        WeaponModel model = ConnectorCatalog.instance().model(pack, entry.definition().model());
        return model != null && !ConnectorResolver.slotNames(model).isEmpty();
    }

    // --- the details box -------------------------------------------------------------------------------------

    /**
     * Draws the selected attachment's box: the framed preview on the left, and its name, description and real statistics
     * on the right.
     *
     * @param graphics the graphics of the frame
     */
    private void drawDetails(GuiGraphicsExtractor graphics) {
        statPlan = null;
        Rect details = layout.details();
        if (details.width() <= 0 || details.height() <= 0) {
            return;
        }
        AttachmentDetailsLayout box = detailsLayout(details);
        AttachmentListEntry candidate = selectedCandidateEntry();
        int textX = box.textX();
        int textRight = textX + box.textWidth();
        int textWidth = box.textWidth();
        int inset = layout.rowInset() + px(2);
        if (candidate == null || textWidth < 16) {
            statPlanKey = "";
            statScroll = 0;
            String hint = selectedSlot.isEmpty() ? "Select a slot to browse its attachments"
                    : "Select an attachment to read its details";
            drawWrapped(graphics, hint, details.x() + inset, details.y() + inset,
                    Math.max(0, details.width() - 2 * inset), AttachmentScreenTheme.TEXT_MUTED);
            return;
        }
        float nameScale = text(1.8F);
        int y = box.textY();
        int bottom = box.textBottom();
        String shownName = AttachmentScreenTheme.scaledFit(uiFont, AttachmentDisplayNames.name(candidate.definition()),
                textWidth, nameScale);
        AttachmentScreenTheme.scaledText(graphics, uiFont, shownName, textX, y, nameScale,
                AttachmentScreenTheme.TEXT);
        y += AttachmentScreenTheme.scaledLineHeight(uiFont, nameScale) + px(3);
        // The description is the attachment's own tooltip description, so this panel and the item tooltip can never
        // disagree; an attachment whose tooltip declares none simply shows no line here instead of invented copy.
        String description = tooltipDescription(candidate.definition());
        for (String line : AttachmentScreenTheme.scaledWrap(uiFont, description, textWidth,
                text(BODY_TEXT_SCALE), 3)) {
            if (y + bodyLineHeight() > bottom) {
                break;
            }
            body(graphics, line, textX, y, AttachmentScreenTheme.TEXT_SECONDARY);
            y += bodyLineHeight();
        }
        y += px(6);
        if (y + px(2) < bottom) {
            fill(graphics, textX, y, textRight, y + Math.max(1, px(1)), 0x33C08CF8);
            y += px(5);
        }
        List<AttachmentStatLines.Line> stats = AttachmentStatLines.of(candidate.definition(),
                key -> translated(key, null));
        int statLineHeight = bodyLineHeight() + px(6);
        // The stat area is whatever the name and the description left, and the plan turns it into a page of whole rows.
        // There is no row cap: every row the attachment declared is in the plan, and the wheel reaches the ones that do
        // not fit instead of the panel silently drawing only the first few.
        Rect statArea = new Rect(textX, y, textWidth, Math.max(0, bottom - y));
        String planKey = selectedSlot + "|" + selectedCandidate + "|" + candidate.definition().idString();
        if (!planKey.equals(statPlanKey)) {
            statPlanKey = planKey;
            statScroll = 0;
        }
        statPlan = AttachmentStatRows.of(statArea, statLineHeight, stats.size(), statScroll);
        statScroll = statPlan.firstRow();
        if (stats.isEmpty()) {
            if (statPlan.viewport().height() >= bodyLineHeight()) {
                body(graphics, "No stat changes", textX, y, AttachmentScreenTheme.TEXT_MUTED);
            }
            return;
        }
        int valueColumn = 0;
        for (AttachmentStatLines.Line line : stats) {
            if (line.numeric()) {
                int extra = line.signed() ? px(9) : 0;
                valueColumn = Math.max(valueColumn, bodyWidth(line.value()) + extra);
            }
        }
        for (int index = statPlan.firstRow(); index < statPlan.lastRow(); index++) {
            drawStatRow(graphics, stats.get(index), textX, statPlan.yOf(index), textWidth, valueColumn,
                    statLineHeight);
        }
    }

    /**
     * The description the details box shows: the {@code text} of the {@code description} entry of the attachment's
     * tooltip, resolved from its tooltip document (inline or a separate file) by {@link AttachmentTooltip}.
     *
     * <p>The entry's text is a language key, translated when the language has an entry for it and shown exactly as
     * written when it does not. {@code hold_shift_for_description} is ignored here: this panel has no hidden state, so a
     * description is always drawn. An attachment whose tooltip declares no description entry, or declares it
     * {@code false}, shows nothing rather than falling back to any other copy.</p>
     *
     * @param definition the selected attachment, may be {@code null}
     * @return the description text, or an empty string when the tooltip declares none
     */
    private String tooltipDescription(AttachmentDefinition definition) {
        AttachmentTooltip tooltip = definition == null ? null : AttachmentTooltip.parse(definition.source());
        if (tooltip == null) {
            return "";
        }
        for (AttachmentTooltip.Entry entry : tooltip.entries()) {
            if (entry.type() == AttachmentTooltip.Type.DESCRIPTION && entry.text() != null && !entry.text().isBlank()) {
                return translated(entry.text(), entry.text());
            }
        }
        return "";
    }

    /**
     * Draws one statistic as a shared-edge row: label on the left, value on the right, same baseline.
     *
     * @param graphics    the graphics of the frame
     * @param line        the statistic
     * @param x           the shared left edge
     * @param y           the top of the row
     * @param width       the shared row width
     * @param valueColumn how wide the right-hand value column is
     * @param rowHeight   the row's height
     */
    private void drawStatRow(GuiGraphicsExtractor graphics, AttachmentStatLines.Line line, int x, int y, int width,
                             int valueColumn, int rowHeight) {
        int toneColour = line.tone().argb();
        int colour = toneColour == 0 ? AttachmentScreenTheme.TEXT : toneColour;
        int textY = y + Math.max(0, (rowHeight - bodyLineHeight() - px(3)) / 2);
        int labelWidth = Math.max(0, width - valueColumn - px(8));
        body(graphics, bodyFit(line.label(), labelWidth), x, textY, AttachmentScreenTheme.TEXT_SECONDARY);
        if (line.numeric()) {
            String shown = bodyFit(line.value(), Math.max(px(10), valueColumn));
            int valueX = x + width - bodyWidth(shown);
            if (line.signed()) {
                int arrow = Math.max(3, px(5));
                AttachmentScreenTheme.arrow(graphics, valueX - arrow - px(3), textY + px(2), arrow, line.increases(),
                        colour);
            }
            body(graphics, shown, valueX, textY, colour);
        }
        float bar = line.barShare();
        if (bar > 0.0F) {
            int barHeight = Math.max(1, px(2));
            int barY = y + rowHeight - barHeight - px(1);
            int barWidth = Math.max(1, Math.round(width * bar * 0.5F));
            int barColour = (0x66 << 24) | (colour & 0x00FFFFFF);
            fill(graphics, x, barY, x + barWidth, barY + barHeight, barColour);
        }
    }

    /**
     * @param details the details box
     * @return the square that holds the preview frame
     */
    private Rect previewRect(Rect details) {
        return detailsLayout(details).preview();
    }

    /**
     * @param details the details box
     * @return the shared preview/text geometry at the current element scale
     */
    private AttachmentDetailsLayout detailsLayout(Rect details) {
        return AttachmentDetailsLayout.of(details, layout.rowInset() + px(2), px(4));
    }

    /**
     * Draws the highlighted attachment's model inside the framed preview square.
     *
     * @param graphics the graphics of the frame
     */
    private void drawPreview(GuiGraphicsExtractor graphics) {
        Rect details = layout.details();
        AttachmentListEntry candidate = selectedCandidateEntry();
        if (candidate == null || details.width() <= 0 || details.height() <= 0) {
            return;
        }
        Rect frame = previewRect(details);
        if (frame.width() < 12) {
            return;
        }
        AttachmentDetailsLayout box = detailsLayout(details);
        AttachmentGuiRenderer.previewFrame(graphics, frame.x(), frame.y(), frame.width());
        Identifier icon = AttachmentIconCache.previewIcon(candidate.definition(),
                AttachmentRepository.registry().categoryCatalog());
        if (icon == null) {
            return;
        }
        int source = AttachmentIconCache.size(icon);
        Rect iconRect = AttachmentPreviewFit.iconInside(frame, box.iconPad(), source, source);
        if (iconRect.width() > 0) {
            AttachmentGuiRenderer.icon(graphics, icon, iconRect.x(), iconRect.y(), iconRect.width());
        }
    }

    // --- the preset row and the control bar ------------------------------------------------------------------

    /**
     * Draws the compact preset row at the foot of the slot column.
     *
     * <p>The reference has no preset strip, so nothing is drawn while the weapon has no stored presets - the column then
     * looks exactly like the reference. As soon as a preset exists the row appears, because a preset can only be loaded or
     * deleted after selecting it, and removing the chips would silently remove that ability.</p>
     *
     * @param graphics the graphics of the frame
     * @param mouseX   the pointer
     * @param mouseY   the pointer
     */
    private void drawPresetRow(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (presetList().names().isEmpty()) {
            return;
        }
        Rect strip = presetRowRect();
        if (strip.width() <= 0 || strip.height() <= 0) {
            return;
        }
        AttachmentGuiRenderer.divider(graphics, strip.x(), strip.y() - 3, strip.width());
        AttachmentScreenTheme.scaledText(graphics, uiFont, "PRESETS", strip.x(), strip.y(), text(1.2F),
                AttachmentScreenTheme.TEXT_MUTED);
        List<String> names = presetList().names();
        AttachmentPreset matching = presetList().matching(AttachmentStorage.tree(heldStack()).installs());
        List<Rect> rects = presetRects();
        for (int index = 0; index < rects.size(); index++) {
            String name = names.get(index);
            Rect chip = rects.get(index);
            boolean selected = name.equalsIgnoreCase(selectedPreset);
            boolean isMatching = matching != null && matching.named(name);
            boolean hovered = chip.contains(mouseX, mouseY);
            AttachmentGuiRenderer.row(graphics,
                    selected ? AttachmentGuiTextures.SLOT_SELECTED
                            : hovered ? AttachmentGuiTextures.SLOT_HOVER : AttachmentGuiTextures.SLOT_NORMAL,
                    chip.x(), chip.y(), chip.width(), chip.height());
            int colour = selected ? AttachmentScreenTheme.TEXT
                    : isMatching ? AttachmentScreenTheme.POSITIVE : AttachmentScreenTheme.TEXT_SECONDARY;
            String shown = bodyFit(name, Math.max(0, chip.width() - px(8)));
            bodyCentered(graphics, shown, chip.x(), chip.y(), chip.width(), chip.height(), colour);
        }
    }

    /** @return the preset row's rectangle at the foot of the slot column. */
    private Rect presetRowRect() {
        Rect rows = layout.slotRows();
        int height = bodyLineHeight() + px(6);
        return new Rect(rows.x(), rows.bottom() - height, rows.width(), Math.max(0, height));
    }

    /**
     * The clickable rectangles of the preset chips, in save order.
     *
     * @return one rectangle per preset that fits on the row
     */
    private List<Rect> presetRects() {
        if (layout == null || presetList().names().isEmpty()) {
            return List.of();
        }
        Rect strip = presetRowRect();
        List<Rect> rects = new ArrayList<>();
        int x = strip.x() + bodyWidth("PRESETS") + px(8);
        int limit = strip.right();
        for (String name : presetList().names()) {
            int width = bodyWidth(name) + px(8);
            if (x + width > limit) {
                break;
            }
            rects.add(new Rect(x, strip.y() - 2, width, strip.height()));
            x += width + 2;
        }
        return rects;
    }

    /**
     * Draws the full-width control bar: five keycap and label pairs, spaced evenly across a darker footer.
     *
     * @param graphics the graphics of the frame
     * @param mouseX   the pointer, in virtual pixels
     * @param mouseY   the pointer, in virtual pixels
     */
    private void drawControls(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        Rect bar = layout.controls();
        if (bar.width() <= 0 || bar.height() <= 0) {
            footerHints = List.of();
            return;
        }
        fill(graphics, bar.x(), bar.y(), bar.right(), bar.bottom(), 0x99080A12);
        fill(graphics, bar.x(), bar.y(), bar.right(), bar.y() + Math.max(1, px(1)), 0x88C08CF8);
        int chipHeight = clamp((int) Math.round(bar.height() * 0.52D), px(12), px(24));
        footerHints = AttachmentFooterBar.place(bar, footerSpecs(chipHeight), chipHeight, px(6), px(8), px(10),
                px(4));
        for (AttachmentFooterBar.Hint hint : footerHints) {
            boolean hovered = hint.enabled() && hint.rect().contains(mouseX, mouseY);
            boolean pressed = hint.enabled() && (footerPressed == hint.action() || footerKeyDown(hint.action()));
            drawControl(graphics, hint, hovered, pressed);
        }
    }

    /**
     * @param chipHeight the shared keycap height
     * @return the footer specs in draw order
     */
    private List<AttachmentFooterBar.Spec> footerSpecs(int chipHeight) {
        AttachmentListEntry candidate = selectedCandidateEntry();
        AttachmentSlotEntry slot = selectedSlotEntry();
        boolean hasCandidate = candidate != null;
        boolean locked = candidate != null && candidate.locked();
        boolean installed = candidate != null && candidate.installed();
        boolean occupied = slot != null && slot.isOccupied();
        return List.of(
                spec(AttachmentFooterBar.Action.APPLY, controlLabel(AttachmentKeys.APPLY),
                        translated("gui.arg_weaponry.attachments.footer.apply", "Apply"), chipHeight,
                        AttachmentFooterBar.applyEnabled(hasCandidate, locked, installed)),
                spec(AttachmentFooterBar.Action.REMOVE, controlLabel(AttachmentKeys.REMOVE),
                        translated("gui.arg_weaponry.attachments.footer.remove", "Remove"), chipHeight,
                        AttachmentFooterBar.removeEnabled(occupied)),
                spec(AttachmentFooterBar.Action.PREVIEW, controlLabel(AttachmentKeys.PREVIEW),
                        translated("gui.arg_weaponry.attachments.footer.preview", "Preview"), chipHeight,
                        AttachmentFooterBar.previewEnabled(hasCandidate)),
                spec(AttachmentFooterBar.Action.PRESETS, controlLabel(AttachmentKeys.PRESET_SAVE),
                        translated("gui.arg_weaponry.attachments.footer.presets", "Presets"), chipHeight, true),
                spec(AttachmentFooterBar.Action.BACK, "Esc",
                        translated("gui.arg_weaponry.attachments.footer.back", "Back"), chipHeight, true));
    }

    private AttachmentFooterBar.Spec spec(AttachmentFooterBar.Action action, String key, String label, int height,
                                          boolean enabled) {
        return new AttachmentFooterBar.Spec(action, key, label, keycapWidth(key, height), bodyWidth(label), enabled);
    }

    /**
     * Draws one modern keycap with its action's name immediately beside it.
     *
     * @param graphics the graphics of the frame
     * @param hint     the placed hint
     * @param hovered  whether the pointer is on this hint
     * @param pressed  whether the bound key or the mouse is held
     */
    private void drawControl(GuiGraphicsExtractor graphics, AttachmentFooterBar.Hint hint, boolean hovered,
                             boolean pressed) {
        Rect rect = hint.rect();
        int keyWidth = keycapWidth(hint.key(), rect.height());
        AttachmentGuiRenderer.footerKeycap(graphics, rect.x(), rect.y(), keyWidth, rect.height(), hovered, pressed,
                hint.enabled());
        int textY = rect.y() + (rect.height() - bodyLineHeight()) / 2;
        int keyColour;
        int labelColour;
        if (!hint.enabled()) {
            keyColour = AttachmentScreenTheme.TEXT_MUTED;
            labelColour = AttachmentScreenTheme.TEXT_MUTED;
        } else if (hovered || pressed) {
            keyColour = AttachmentScreenTheme.TEXT;
            labelColour = AttachmentScreenTheme.TEXT;
        } else {
            keyColour = AttachmentScreenTheme.TEXT_ACCENT;
            labelColour = AttachmentScreenTheme.TEXT;
        }
        body(graphics, hint.key(), rect.x() + Math.max(px(2), (keyWidth - bodyWidth(hint.key())) / 2), textY,
                keyColour);
        body(graphics, hint.label(), rect.x() + keyWidth + px(6), textY, labelColour);
    }

    private boolean footerKeyDown(AttachmentFooterBar.Action action) {
        return switch (action) {
            case APPLY -> AttachmentKeys.APPLY.isDown();
            case REMOVE -> AttachmentKeys.REMOVE.isDown();
            case PREVIEW -> AttachmentKeys.PREVIEW.isDown();
            case PRESETS -> AttachmentKeys.PRESET_SAVE.isDown();
            case BACK -> InputConstants.isKeyDown(InputConstants.KEY_ESCAPE);
        };
    }

    /**
     * Runs the action a footer hint (or its key) is bound to.
     *
     * @param action the action
     */
    private void runFooterAction(AttachmentFooterBar.Action action) {
        switch (action) {
            case APPLY -> applySelected();
            case REMOVE -> removeSelected();
            case PREVIEW -> previewSelected();
            case PRESETS -> savePreset();
            case BACK -> onClose();
        }
    }

    /**
     * @param key      a translation key
     * @param fallback the English used when the language file has no entry
     * @return the translated string
     */
    private String translated(String key, String fallback) {
        String value = Component.translatable(key).getString();
        return value == null || value.isEmpty() || value.equals(key) ? fallback : value;
    }

    /**
     * @param key    the key legend
     * @param height the shared keycap height
     * @return a square keycap for a single letter, or a wider one for legends such as {@code Esc}
     */
    private int keycapWidth(String key, int height) {
        return Math.max(height, bodyWidth(key) + px(10));
    }

    private String controlLabel(KeyMapping mapping) {
        return mapping.getTranslatedKeyMessage().getString();
    }

    // --- the compact scale / texture control -----------------------------------------------------------------

    /**
     * The rectangle of the scale/settings button.
     *
     * <p>It lives inside the slot card's title band, which was already there, so the control costs no permanent interface
     * space: it adds one small glyph at the end of an existing line.</p>
     *
     * @return the button's rectangle, in virtual pixels
     */
    private Rect settingsButtonRect() {
        Rect card = layout.slots();
        int inset = layout.rowInset();
        // Sized against the ATTACHMENT SLOTS heading it sits beside: a square control that fills most of the title band, so it
        // reads as a button of the same weight as the text rather than as a pinprick beside it. Its right edge and the band it
        // is centred in are unchanged.
        int size = clamp(layout.titleHeight() - px(6), px(14), px(30));
        return new Rect(card.right() - inset - size, card.y() + Math.max(1, (layout.titleHeight() - size) / 2), size,
                size);
    }

    /** @return the heading band of the settings popover, in design units. */
    /**
     * The line height the settings popover lays its rows out with.
     *
     * <p>Deliberately <em>not</em> {@link #bodyLineHeight()}: that is the live font's line height, and the two faces have
     * different ones, so a popover laid out from it would change height the moment the font was switched - which moved every
     * row, including the font control the player had just clicked, out from under the pointer. The popover therefore uses the
     * vanilla line height (nine pixels, scaled by the element scale) for its rhythm and centres the text of each row inside
     * that rhythm with the live metrics.</p>
     *
     * @return the row rhythm, in design units
     */
    private int settingsLineHeight() {
        return Math.max(px(7), Math.round(VANILLA_LINE_HEIGHT * elementScale));
    }

    /**
     * The band a settings row's caption sits in.
     *
     * <p>Sized from the vanilla line height rather than the live font's, because the popover's height must not change when
     * the font does - a popover that grew when the face changed would move every control, including the one the player had
     * just clicked. The glyphs are centred in the band with their own metrics, so a taller face stays legible inside a rhythm
     * that does not move.</p>
     *
     * @return the band's height, in design units
     */
    private int settingsLabelBand() {
        return settingsLineHeight() + px(8);
    }

    /** @return the inner padding of the settings popover, in design units. */
    private int settingsPad() {
        return px(8);
    }

    /** @return the height of a slider's rail, in design units: thin, one or two pixels. */
    private int settingsRailHeight() {
        return Math.max(px(2), 2);
    }

    /**
     * The height of the font control, in design units.
     *
     * <p>Tall enough that the mode's name has real padding above and below it in either face - the game font's line is shorter
     * than the bundled one's, and the control has to look deliberate with both - and, like the rest of the popover's rhythm, it
     * is derived from the vanilla metric so it does not resize when the face changes.</p>
     *
     * @return the control's height
     */
    private int settingsFontControlHeight() {
        return Math.min(px(34), Math.max(px(20), settingsLabelBand() + px(10)));
    }

    /** @return the vertical space one slider block needs: its caption band, a gap and the rail. */
    private int settingsSliderBlockHeight() {
        return settingsLabelBand() + px(3) + settingsRailHeight();
    }

    /** @return the vertical space the font section needs: its caption band, a gap and the control. */
    private int settingsFontBlockHeight() {
        return settingsLabelBand() + px(4) + settingsFontControlHeight();
    }

    /** @return the gap between two settings blocks that the panel asks for. */
    private int settingsBaseGap() {
        return px(10);
    }

    /** @return the short gap between the popover's caption and its first block. */
    private int settingsHeadingGap() {
        return px(7);
    }

    /** @return how much room the slots card leaves below its title band, in design units. */
    private int settingsAvailableHeight() {
        Rect card = layout.slots();
        return Math.max(0, card.height() - layout.titleHeight() - px(2));
    }

    /** @return the height of one Save/Default/Reset/Profile button. */
    private int settingsActionHeight() {
        return Math.min(px(18), Math.max(px(12), settingsLabelBand() - px(2)));
    }

    /** @return the gap between the two action-button rows. */
    private int settingsActionGap() {
        return px(4);
    }

    /** @return the height of the two-by-two action grid, including the gap between its rows. */
    private int settingsActionsHeight() {
        return 2 * settingsActionHeight() + settingsActionGap();
    }

    /** @return the height the popover's contents need with no gap at all, in design units. */
    private int settingsContentHeight() {
        return 2 * settingsPad() + settingsLabelBand() + settingsHeadingGap()
                + 6 * settingsSliderBlockHeight() + settingsFontBlockHeight()
                + settingsActionGap() + settingsActionsHeight();
    }

    /**
     * @return the popover's height: its contents plus the generous spacing it asks for, never more than the card can hold
     */
    private int settingsPanelHeight() {
        int content = settingsContentHeight();
        int natural = content + 6 * settingsBaseGap();
        return Math.min(natural, Math.max(content, settingsAvailableHeight()));
    }

    /**
     * The gap actually used between blocks.
     *
     * <p>The base gap while there is room, then whatever is left divided among the seven gaps, so the panel is always exactly
     * as tall as the space it has and a small window compresses the spacing instead of pushing the last block out of the
     * card. Seven gaps separate eight blocks: five between the sliders, one before the font section, and one before the
     * action buttons.</p>
     *
     * @return the gap, in design units
     */
    private int settingsGap() {
        int content = settingsContentHeight();
        int slack = Math.max(0, settingsAvailableHeight() - content);
        return Math.max(px(2), Math.min(settingsBaseGap(), slack / 7));
    }

    /**
     * @param index the block, {@code 0}-{@code 5} for the sliders and {@code 6} for the font section
     * @return the top of that block, in design units
     */
    private int settingsBlockTop(int index) {
        Rect panel = settingsPanelRect();
        int first = panel.y() + settingsPad() + settingsLabelBand() + settingsHeadingGap();
        return first + index * (settingsSliderBlockHeight() + settingsGap());
    }

    /** @return the popover's inner width, in design units. */
    private int settingsInnerWidth() {
        return Math.max(px(40), settingsPanelRect().width() - 2 * settingsPad());
    }

    /** @return the line height of a settings caption, which is drawn one element scale large. */
    private int capLineHeight() {
        return AttachmentScreenTheme.scaledLineHeight(uiFont, text(1.0F));
    }

    /**
     * Scales a colour's alpha by the element opacity in force.
     *
     * <p>Anything drawn with {@code fill} bypasses the renderer's tint, so an element drawn that way - the font control's border
     * - has to fold the element opacity in by hand or it would be the one control that ignored the setting.</p>
     *
     * @param argb the colour
     * @return the same colour with its alpha scaled
     */
    private int elementColour(int argb) {
        int alpha = Math.round(((argb >>> 24) & 0xFF) * AttachmentGuiRenderer.elementFade());
        return (Math.max(0, Math.min(255, alpha)) << 24) | (argb & 0x00FFFFFF);
    }

    /**
     * @param value a caption
     * @return its width at caption size
     */
    private int capWidth(String value) {
        return AttachmentScreenTheme.scaledWidth(uiFont, value, text(1.0F));
    }

    /**
     * @param value a caption
     * @param width the width it may occupy
     * @return the caption, trimmed to that width
     */
    private String capFit(String value, int width) {
        return AttachmentScreenTheme.scaledFit(uiFont, value, width, text(1.0F));
    }

    /**
     * @param value    a caption
     * @param x        left edge
     * @param y        top edge
     * @param colour   its colour
     */
    private void capText(GuiGraphicsExtractor graphics, String value, int x, int y, int colour) {
        AttachmentScreenTheme.scaledText(graphics, uiFont, value, x, y, text(1.0F), colour);
    }

    /**
     * @return the popover holding the display settings - global scale, element scale and backdrop opacity - anchored under
     *         the button and inside the slot card
     */
    private Rect settingsPanelRect() {
        Rect card = layout.slots();
        int inset = layout.rowInset();
        // As wide as the slot column allows, less the column's own inset: enough for the longest caption and its value on one
        // line with the padding doing the rest, and never wider than the card it hangs in - a popover that spilled over the
        // sidebar's edge would read as a mistake rather than as an overlay.
        int width = Math.min(px(178), Math.max(px(96), card.width() - 2 * inset));
        int x = card.right() - inset - width;
        return new Rect(x, card.y() + layout.titleHeight(), width, settingsPanelHeight());
    }

    /**
     * @return the largest scale the slider offers: the stored maximum, or the factor at which the canvas exactly fills the
     *         window when that is smaller. The slider's right-hand end therefore means "as large as fits", never "clip".
     */
    private float maxSliderScale() {
        float fit = canvas.fit(width, height);
        return Math.max(AttachmentGuiPreferences.MIN_SCALE + AttachmentGuiPreferences.SCALE_STEP,
                Math.min(AttachmentGuiPreferences.MAX_SCALE, fit));
    }

    /** @return the scale slider, with the scale currently in force. */
    private AttachmentGuiSlider scaleSlider() {
        return sliderIn(0, AttachmentGuiPreferences.MIN_SCALE, maxSliderScale(),
                AttachmentGuiPreferences.SCALE_STEP, activeScale());
    }

    /** @return the element-scale slider, with the component scale currently in force. */
    private AttachmentGuiSlider elementSlider() {
        return sliderIn(1, AttachmentGuiPreferences.MIN_ELEMENT_SCALE,
                AttachmentGuiPreferences.MAX_ELEMENT_SCALE, AttachmentGuiPreferences.ELEMENT_SCALE_STEP,
                activeElementScale());
    }

    /** @return the backdrop-opacity slider, with the opacity currently in force. */
    private AttachmentGuiSlider textureSlider() {
        return sliderIn(2, AttachmentGuiPreferences.MIN_TEXTURE_OPACITY,
                AttachmentGuiPreferences.MAX_TEXTURE_OPACITY, AttachmentGuiPreferences.TEXTURE_OPACITY_STEP,
                activeTextureOpacity());
    }

    /** @return the surface-opacity slider, with the opacity currently in force. */
    private AttachmentGuiSlider backgroundSlider() {
        return sliderIn(3, AttachmentGuiPreferences.MIN_TEXTURE_OPACITY,
                AttachmentGuiPreferences.MAX_TEXTURE_OPACITY, AttachmentGuiPreferences.TEXTURE_OPACITY_STEP,
                activeBackgroundOpacity());
    }

    /** @return the cue-volume slider, with the volume currently in force. */
    private AttachmentGuiSlider soundSlider() {
        return sliderIn(4, AttachmentGuiPreferences.MIN_TEXTURE_OPACITY,
                AttachmentGuiPreferences.MAX_TEXTURE_OPACITY, AttachmentGuiPreferences.TEXTURE_OPACITY_STEP,
                activeSoundVolume());
    }

    /** @return the element-opacity slider, with the opacity currently in force. */
    private AttachmentGuiSlider elementOpacitySlider() {
        return sliderIn(5, AttachmentGuiPreferences.MIN_ELEMENT_OPACITY, AttachmentGuiPreferences.MAX_ELEMENT_OPACITY,
                AttachmentGuiPreferences.ELEMENT_OPACITY_STEP, activeElementOpacity());
    }

    /**
     * @return the clickable row that switches the interface's font mode
     */
    /**
     * @return the font control: the last block of the popover, directly under its own caption
     */
    private Rect fontRowRect() {
        Rect panel = settingsPanelRect();
        int top = settingsBlockTop(6) + settingsLabelBand() + px(4);
        int reserved = settingsPad() + settingsActionGap() + settingsActionsHeight();
        int height = Math.min(settingsFontControlHeight(), Math.max(0, panel.bottom() - reserved - top));
        return new Rect(panel.x() + settingsPad(), top, settingsInnerWidth(), Math.max(0, height));
    }

    /**
     * @param index {@code 0} Save, {@code 1} Default, {@code 2} Reset, {@code 3} Profile
     * @return that button's rectangle inside the popover
     */
    private Rect settingsActionRect(int index) {
        Rect panel = settingsPanelRect();
        int gap = settingsActionGap();
        int inner = settingsInnerWidth();
        int columnWidth = Math.max(1, (inner - gap) / 2);
        int row = index / 2;
        int column = index % 2;
        int top = fontRowRect().bottom() + settingsActionGap();
        int height = settingsActionHeight();
        int maxBottom = panel.bottom() - settingsPad();
        if (top + height > maxBottom) {
            height = Math.max(0, maxBottom - top);
        }
        return new Rect(panel.x() + settingsPad() + column * (columnWidth + gap), top + row * (settingsActionHeight()
                + gap), columnWidth, Math.max(0, height));
    }

    /**
     * @param row   the row inside the popover: {@code 0} global scale, {@code 1} element scale, {@code 2} backdrop opacity,
     *              {@code 3} surface opacity, {@code 4} cue volume
     * @param min   the smallest value
     * @param max   the largest value
     * @param step  the granularity
     * @param value the current value
     * @return a slider laid out on that row
     */
    /**
     * Builds one slider of the popover.
     *
     * <p>The slider's rectangle is the whole block - the caption line above and the rail below - so the pointer can grab it
     * anywhere along the row instead of having to find a two-pixel rail. The value mapping only reads the x, so a taller
     * strip changes nothing about how the value moves.</p>
     *
     * @param row   the block, {@code 0} at the top
     * @param min   the smallest value
     * @param max   the largest value
     * @param step  the granularity
     * @param value the current value
     * @return the slider
     */
    private AttachmentGuiSlider sliderIn(int row, float min, float max, float step, float value) {
        Rect strip = new Rect(settingsPanelRect().x() + settingsPad(), settingsBlockTop(row), settingsInnerWidth(),
                settingsSliderBlockHeight());
        return AttachmentGuiSlider.of(strip, min, max, step, value);
    }

    /**
     * Draws the settings button and, while it is open, the three sliders of the display settings.
     *
     * @param graphics the graphics of the frame
     * @param mouseX   the pointer, in virtual pixels
     * @param mouseY   the pointer, in virtual pixels
     */
    private void drawSettings(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        Rect button = settingsButtonRect();
        boolean hovered = button.contains(mouseX, mouseY);
        AttachmentGuiRenderer.row(graphics,
                settingsOpen ? AttachmentGuiTextures.SLOT_SELECTED
                        : hovered ? AttachmentGuiTextures.SLOT_HOVER : AttachmentGuiTextures.SLOT_NORMAL,
                button.x(), button.y(), button.width(), button.height());
        int glyph = Math.max(5, button.width() - px(6));
        AttachmentGuiRenderer.icon(graphics, AttachmentGuiTextures.SETTINGS,
                button.x() + (button.width() - glyph) / 2, button.y() + (button.height() - glyph) / 2, glyph);
        if (!settingsOpen) {
            return;
        }
        Rect panel = settingsPanelRect();
        if (panel.width() <= 0 || panel.height() <= 0) {
            return;
        }
        // The popover covers slot rows, so it gets an opaque backing first: a translucent card alone would let the rows
        // underneath read through the captions and the rails. One surface, one frame - the card's own - and nothing drawn on
        // top of it but content.
        fill(graphics, panel.x(), panel.y(), panel.right(), panel.bottom(), 0xFA0A0810);
        AttachmentGuiRenderer.sliced(graphics, AttachmentGuiTextures.CARD, AttachmentGuiTextures.CARD_SLICE,
                panel.x(), panel.y(), panel.width(), panel.height());

        int pad = settingsPad();
        int inner = settingsInnerWidth();
        // Caption, on the same left axis as every label below it.
        String caption = capFit("DISPLAY SETTINGS", inner);
        capText(graphics, caption, AttachmentScreenTheme.centeredX(uiFont, caption, panel.x() + pad, inner,
                text(1.0F)), panel.y() + pad + Math.max(0, (settingsLabelBand() - capLineHeight()) / 2),
                AttachmentScreenTheme.TEXT_MUTED);

        drawSliderRow(graphics, "GLOBAL SCALE", scaleSlider(), false);
        drawSliderRow(graphics, "ELEMENT SCALE", elementSlider(), false);
        drawSliderRow(graphics, "TEXTURE OPACITY", textureSlider(), true);
        drawSliderRow(graphics, "BACKGROUND OPACITY", backgroundSlider(), true);
        drawSliderRow(graphics, "SOUND VOLUME", soundSlider(), true);
        drawSliderRow(graphics, "ELEMENT OPACITY", elementOpacitySlider(), true);

        // The font selector is a section of its own: a full gap above it, its own caption, and its own framed control. It is
        // separated by space rather than by a rule - the panel already has one frame, and a second line inside it would be the
        // kind of decoration this pass is removing.
        drawFontRow(graphics, mouseX, mouseY);
        drawSettingsActions(graphics, mouseX, mouseY);
    }

    /**
     * Draws the Save, Default, Reset and Profile buttons in a two-by-two grid under the font control.
     *
     * @param graphics the extractor of the frame
     * @param mouseX   the pointer's x
     * @param mouseY   the pointer's y
     */
    private void drawSettingsActions(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        String[] labels = {"SAVE", "DEFAULT", "RESET", "PROFILE"};
        for (int index = 0; index < labels.length; index++) {
            Rect rect = settingsActionRect(index);
            if (rect.width() < px(12) || rect.height() < px(8)) {
                continue;
            }
            boolean hovered = rect.contains(mouseX, mouseY);
            AttachmentGuiRenderer.row(graphics, hovered ? AttachmentGuiTextures.SLOT_HOVER
                    : AttachmentGuiTextures.SLOT_NORMAL, rect.x(), rect.y(), rect.width(), rect.height());
            int border = Math.max(1, px(1));
            int edge = elementColour(0xE6C08CF8);
            fill(graphics, rect.x(), rect.y(), rect.right(), rect.y() + border, edge);
            fill(graphics, rect.x(), rect.bottom() - border, rect.right(), rect.bottom(), edge);
            fill(graphics, rect.x(), rect.y() + border, rect.x() + border, rect.bottom() - border, edge);
            fill(graphics, rect.right() - border, rect.y() + border, rect.right(), rect.bottom() - border, edge);
            String shown = capFit(labels[index], Math.max(0, rect.width() - px(6)));
            capText(graphics, shown, AttachmentScreenTheme.centeredX(uiFont, shown, rect.x(), rect.width(),
                    text(1.0F)), AttachmentScreenTheme.centeredY(uiFont, rect.y(), rect.height(), text(1.0F)),
                    AttachmentScreenTheme.TEXT_ACCENT);
        }
    }

    /**
     * Draws one settings block: its name on the left, its value on the right, and the rail directly beneath them.
     *
     * <p>Both strings share a baseline and are drawn at caption size, so the six blocks line up as one column of names and one
     * column of values instead of two text sizes at two heights. The rail is a thin track with a short violet thumb riding on
     * it: no groove, no glow, no second line, which is what keeps six of them from reading as noise.</p>
     *
     * @param graphics the extractor of the frame
     * @param label    the setting's name
     * @param slider   the slider, whose rectangle is the whole block
     * @param percent  whether the value is a share of the range rather than a factor
     */
    private void drawSliderRow(GuiGraphicsExtractor graphics, String label, AttachmentGuiSlider slider,
                               boolean percent) {
        Rect block = slider.track();
        int railHeight = settingsRailHeight();
        int railY = block.bottom() - railHeight - px(1);
        int lineY = block.y() + Math.max(0, (settingsLabelBand() - capLineHeight()) / 2);

        String value = percent ? Math.round(slider.value() * 100.0F) + "%" : slider.label(false);
        String shownValue = capFit(value, Math.max(px(14), block.width() / 3));
        int valueWidth = capWidth(shownValue);
        int labelWidth = Math.max(px(10), block.width() - valueWidth - px(6));
        String shownLabel = capFit(label, labelWidth);
        capText(graphics, shownLabel, AttachmentScreenTheme.centeredX(uiFont, shownLabel, block.x(), labelWidth,
                text(1.0F)), lineY, AttachmentScreenTheme.TEXT_SECONDARY);
        capText(graphics, shownValue, block.right() - valueWidth, lineY, AttachmentScreenTheme.TEXT_ACCENT);

        // The rail: one quiet line for the whole range, the violet part for how much of it is in use.
        int knob = slider.knobX();
        fill(graphics, block.x(), railY, block.right(), railY + railHeight, 0x33FFFFFF);
        if (knob > block.x()) {
            fill(graphics, block.x(), railY, knob, railY + railHeight, AttachmentScreenTheme.ACCENT);
        }
        // The thumb: compact, centred on the rail, and the same size on all six sliders.
        int thumbWidth = Math.max(px(2), 2);
        int half = thumbWidth / 2;
        fill(graphics, knob - half, railY - px(2), knob - half + thumbWidth, railY + railHeight + px(2),
                0xFFE6CBFF);
    }

    /**
     * Draws the font section: its caption, and one control carrying the selected face's name.
     *
     * <p>The control fills the popover's inner width and is centred in it both ways, so the longest mode name still has the
     * whole panel to sit in and is trimmed rather than allowed to leave the frame. It shares the keycap frame with every other
     * button in the interface, which is what makes it read as a control and not as a label that happens to be enclosed.</p>
     *
     * @param graphics the extractor of the frame
     * @param mouseX   the pointer's x
     * @param mouseY   the pointer's y
     */
    private void drawFontRow(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        Rect panel = settingsPanelRect();
        Rect rect = fontRowRect();
        int lineY = settingsBlockTop(6) + Math.max(0, (settingsLabelBand() - capLineHeight()) / 2);
        String fontCaption = capFit("FONT", settingsInnerWidth());
        capText(graphics, fontCaption, AttachmentScreenTheme.centeredX(uiFont, fontCaption, panel.x() + settingsPad(),
                settingsInnerWidth(), text(1.0F)), lineY, AttachmentScreenTheme.TEXT_SECONDARY);
        if (rect.width() < px(20) || rect.height() < px(6)) {
            return;
        }
        boolean hovered = rect.contains(mouseX, mouseY);
        AttachmentGuiRenderer.row(graphics, hovered ? AttachmentGuiTextures.SLOT_HOVER
                : AttachmentGuiTextures.SLOT_NORMAL, rect.x(), rect.y(), rect.width(), rect.height());
        // One border, drawn as four hairlines instead of through a nine-slice: at this width the keycap sheet's rounded corners
        // land on the same pixel as its stroke and read as a doubled edge, while a hairline is exactly one pixel at every scale.
        int border = Math.max(1, px(1));
        int edge = elementColour(0xE6C08CF8);
        fill(graphics, rect.x(), rect.y(), rect.right(), rect.y() + border, edge);
        fill(graphics, rect.x(), rect.bottom() - border, rect.right(), rect.bottom(), edge);
        fill(graphics, rect.x(), rect.y() + border, rect.x() + border, rect.bottom() - border, edge);
        fill(graphics, rect.right() - border, rect.y() + border, rect.right(), rect.bottom() - border, edge);
        float scale = text(BODY_TEXT_SCALE);
        String shown = AttachmentScreenTheme.scaledFit(uiFont, AttachmentFontMode.current().label(),
                rect.width() - px(12), scale);
        int textX = rect.centreX() - AttachmentScreenTheme.scaledWidth(uiFont, shown, scale) / 2;
        int textY = rect.y() + (rect.height() - AttachmentScreenTheme.scaledLineHeight(uiFont, scale)) / 2;
        AttachmentScreenTheme.scaledText(graphics, uiFont, shown, textX, textY, scale,
                AttachmentScreenTheme.TEXT_ACCENT);
    }

    /**
     * Starts dragging one of the sliders.
     *
     * <p>The pointer travel is captured in <em>window</em> pixels: while the scale slider moves the interface, the slider
     * itself grows with it, so an absolute mapping would feed the drag back into itself. Mapping the pointer's travel
     * instead keeps "drag right" an increase at every scale.</p>
     *
     * @param slider  the slider under the pointer
     * @param mouseX  the pointer x, in virtual pixels
     * @param mouseY  the pointer y, in virtual pixels
     * @param screenX the pointer x, in window pixels
     * @param which   which slider this is: {@link #DRAG_SCALE}, {@link #DRAG_ELEMENT} or {@link #DRAG_OPACITY}
     * @return whether the drag started
     */
    private boolean beginSliderDrag(AttachmentGuiSlider slider, int mouseX, int mouseY, double screenX,
                                    int which) {
        if (!slider.contains(mouseX, mouseY)) {
            return false;
        }
        float scaleAtStart = Math.max(0.01F, uiScale);
        float spanVirtual = Math.max(1, slider.track().width() - 2 * slider.knobRadius());
        dragPixelsPerUnit = spanVirtual * scaleAtStart / Math.max(0.0001F, slider.max() - slider.min());
        dragSlider = slider;
        dragStartX = screenX;
        dragStartValue = slider.valueAt(mouseX);
        switch (which) {
            case DRAG_SCALE -> {
                draggingScale = true;
                pendingScale = dragStartValue;
            }
            case DRAG_ELEMENT -> {
                draggingElement = true;
                pendingElement = dragStartValue;
            }
            case DRAG_BACKGROUND -> {
                draggingBackground = true;
                pendingBackground = dragStartValue;
            }
            case DRAG_SOUND -> {
                draggingSound = true;
                pendingSound = dragStartValue;
            }
            case DRAG_ELEMENT_OPACITY -> {
                draggingElementOpacity = true;
                pendingElementOpacity = dragStartValue;
            }
            default -> {
                draggingOpacity = true;
                pendingOpacity = dragStartValue;
            }
        }
        AttachmentUiSounds.play(AttachmentUiSoundCues.Action.SELECT);
        return true;
    }

    // --- input ----------------------------------------------------------------------------------------------

    @Override
    public boolean keyPressed(KeyEvent event) {
        // The close key always works, even during the opening frames: a player who changes their mind should not have to wait
        // for the interface to finish arriving.
        if (AttachmentKeys.CLOSE.matches(event)) {
            onClose();
            return true;
        }
        // Every other key is swallowed while the interface fades in or out. While it fades out the player has already
        // dismissed the screen, so acting on one more press would apply or remove an attachment after they left.
        if (!animation.acceptsInput()) {
            return true;
        }
        // Movement keeps working while the interface is open: the movement bindings are mirrored here because a screen
        // swallows the key event and vanilla never marks them down. Only movement is mirrored - a key meant for the
        // interface, or for firing, reloading or inspecting, is not touched.
        if (AttachmentMovement.handle(event, true)) {
            return true;
        }
        // The arrow keys walk the connector list through the same selectSlot() the mouse uses, so both input paths always
        // agree on one selected slot.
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
        // while the screen disappeared would stay pressed. The transition is finished off here too, so a screen that is
        // replaced (or removed by a world change) while it is still fading cannot leave the preview or the pose behind.
        AttachmentMovement.releaseAll();
        AttachmentUiSounds.reset();
        AttachmentPreview.clear();
        AttachmentScreenVisuals.close();
        super.removed();
    }

    private void applySelected() {
        AttachmentListEntry candidate = selectedCandidateEntry();
        if (candidate == null || selectedSlot.isEmpty() || candidate.locked() || candidate.installed()) {
            return;
        }
        AttachmentSlotEntry slot = selectedSlotEntry();
        String oldName = slot != null && slot.installed() != null
                ? AttachmentDisplayNames.name(slot.installed()) : "";
        AttachmentPreview.clear();
        AttachmentScreenSession.requestInstall(selectedSlot, candidate.definition().idString(),
                AttachmentDisplayNames.name(candidate.definition()), oldName);
    }

    private void removeSelected() {
        AttachmentSlotEntry slot = selectedSlotEntry();
        if (slot == null || !slot.isOccupied()) {
            return;
        }
        AttachmentPreview.clear();
        String oldName = slot.installed() == null ? "" : AttachmentDisplayNames.name(slot.installed());
        AttachmentScreenSession.requestRemove(slot.path(), oldName);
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
        if (!animation.acceptsInput()) {
            return true;
        }
        if (!AttachmentMouseInput.isPrimary(event.button()) || layout == null) {
            return super.mouseClicked(event, doubleClick);
        }
        int mouseX = toVirtual(event.x());
        int mouseY = toVirtual(event.y());
        // The settings control is handled first: its popover overlays the slot rows, so a click inside it must never select
        // a slot that happens to be underneath.
        if (settingsButtonRect().contains(mouseX, mouseY)) {
            settingsOpen = !settingsOpen;
            if (!settingsOpen) {
                endSliderDrags();
            }
            AttachmentUiSounds.play(AttachmentUiSoundCues.Action.SELECT);
            return true;
        }
        if (settingsOpen) {
            if (clickSettingsAction(mouseX, mouseY)) {
                return true;
            }
            if (fontRowRect().contains(mouseX, mouseY)) {
                // Switching the face is a one-frame change: the next frame resolves the other font.
                AttachmentGuiPreferences.setFontMode(AttachmentFontMode.current().toggled());
                AttachmentUiSounds.play(AttachmentUiSoundCues.Action.SELECT);
                return true;
            }
            if (beginSliderDrag(scaleSlider(), mouseX, mouseY, event.x(), DRAG_SCALE)
                    || beginSliderDrag(elementSlider(), mouseX, mouseY, event.x(), DRAG_ELEMENT)
                    || beginSliderDrag(textureSlider(), mouseX, mouseY, event.x(), DRAG_OPACITY)
                    || beginSliderDrag(backgroundSlider(), mouseX, mouseY, event.x(), DRAG_BACKGROUND)
                    || beginSliderDrag(soundSlider(), mouseX, mouseY, event.x(), DRAG_SOUND)
                    || beginSliderDrag(elementOpacitySlider(), mouseX, mouseY, event.x(), DRAG_ELEMENT_OPACITY)) {
                return true;
            }
            if (settingsPanelRect().contains(mouseX, mouseY)) {
                return true;
            }
            settingsOpen = false;
        }
        AttachmentFooterBar.Hint footer = AttachmentFooterBar.hit(footerHints, mouseX, mouseY);
        if (footer != null) {
            if (footer.enabled()) {
                footerPressed = footer.action();
                runFooterAction(footer.action());
            }
            return true;
        }
        List<Rect> presetRects = presetRects();
        for (int index = 0; index < presetRects.size(); index++) {
            if (presetRects.get(index).contains(mouseX, mouseY)) {
                List<String> names = presetList().names();
                if (index < names.size()) {
                    selectedPreset = names.get(index);
                }
                return true;
            }
        }
        int slotRow = rowAt(layout.slotRows(), layout.slotRowHeight(), slotScroll, mouseX, mouseY);
        if (slotRow >= 0) {
            selectSlot(slotRow);
            return true;
        }
        int candidateRow = rowAt(optionRowsArea(), layout.optionRowHeight(), listScroll, mouseX, mouseY);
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

    /**
     * Handles a click on Save, Default, Reset or Profile.
     *
     * @param mouseX the pointer, in virtual pixels
     * @param mouseY the pointer, in virtual pixels
     * @return whether one of the four buttons consumed the click
     */
    private boolean clickSettingsAction(int mouseX, int mouseY) {
        if (settingsActionRect(0).contains(mouseX, mouseY)) {
            AttachmentGuiPreferences.save();
            AttachmentUiSounds.play(AttachmentUiSoundCues.Action.SELECT);
            return true;
        }
        if (settingsActionRect(1).contains(mouseX, mouseY)) {
            AttachmentGuiPreferences.applyDefaults();
            AttachmentUiSounds.play(AttachmentUiSoundCues.Action.SELECT);
            return true;
        }
        if (settingsActionRect(2).contains(mouseX, mouseY)) {
            AttachmentGuiPreferences.reset();
            AttachmentUiSounds.play(AttachmentUiSoundCues.Action.SELECT);
            return true;
        }
        if (settingsActionRect(3).contains(mouseX, mouseY)) {
            AttachmentGuiPreferences.exportProfile();
            AttachmentUiSounds.play(AttachmentUiSoundCues.Action.SELECT);
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (dragSlider == null || !anyDragActive()) {
            return super.mouseDragged(event, dragX, dragY);
        }
        // Pointer travel, not pointer position: the interface rescales under the slider while it is dragged.
        float delta = (float) ((event.x() - dragStartX) / Math.max(0.001F, dragPixelsPerUnit));
        AttachmentGuiSlider moved = dragSlider.withValue(dragStartValue + delta);
        if (draggingScale) {
            pendingScale = moved.value();
        } else if (draggingElement) {
            pendingElement = moved.value();
        } else if (draggingBackground) {
            pendingBackground = moved.value();
        } else if (draggingSound) {
            pendingSound = moved.value();
        } else if (draggingElementOpacity) {
            pendingElementOpacity = moved.value();
        } else {
            pendingOpacity = moved.value();
        }
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        footerPressed = null;
        if (anyDragActive()) {
            // One write per drag: the configuration is persisted when the player lets go, while the interface follows the
            // slider live during the drag.
            if (draggingScale) {
                AttachmentGuiPreferences.setScale(pendingScale);
            }
            if (draggingElement) {
                AttachmentGuiPreferences.setElementScale(pendingElement);
            }
            if (draggingOpacity) {
                AttachmentGuiPreferences.setTextureOpacity(pendingOpacity);
            }
            if (draggingBackground) {
                AttachmentGuiPreferences.setBackgroundOpacity(pendingBackground);
            }
            if (draggingSound) {
                AttachmentGuiPreferences.setSoundVolume(pendingSound);
            }
            if (draggingElementOpacity) {
                AttachmentGuiPreferences.setElementOpacity(pendingElementOpacity);
            }
            endSliderDrags();
            AttachmentUiSounds.play(AttachmentUiSoundCues.Action.SELECT);
            return true;
        }
        return super.mouseReleased(event);
    }

    /** @return whether any of the popover's sliders is being dragged. */
    private boolean anyDragActive() {
        return draggingScale || draggingElement || draggingOpacity || draggingBackground || draggingSound
                || draggingElementOpacity;
    }

    /** Ends every slider drag, whatever was being dragged, and forgets the slider. */
    private void endSliderDrags() {
        draggingScale = false;
        draggingElement = false;
        draggingOpacity = false;
        draggingBackground = false;
        draggingSound = false;
        draggingElementOpacity = false;
        dragSlider = null;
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
        int previousDepth = selectedSlotEntry() == null ? 0 : selectedSlotEntry().depth();
        selectedSlot = entry.path();
        selectedCandidate = 0;
        listScroll = 0;
        AttachmentPreview.clear();
        // A depth change is navigation through the attachment hierarchy, so it gets the navigation cue; a move between two
        // connectors on the same level stays the lighter selection tick.
        AttachmentUiSounds.play(entry.depth() == previousDepth
                ? AttachmentUiSoundCues.Action.SELECT : AttachmentUiSoundCues.Action.BACK);
        // One line per selection: enough to prove from a log that the connector really changed and which candidates it offers.
        Constants.LOG.info("[ARG] Attachment screen selected '{}' ({} candidate(s))", selectedSlot,
                model.candidatesFor(selectedSlot).size());
        if (weapon != null) {
            AttachmentScreenVisuals.playSlotPose(weapon, entry.slot());
        }
    }

    /**
     * @param area     the rows area of a card
     * @param rowHeight the height of one row
     * @param scroll   the current scroll offset
     * @param mouseX   the mouse x
     * @param mouseY   the mouse y
     * @return the index of the row under the cursor, or {@code -1}
     */
    private int rowAt(Rect area, int rowHeight, int scroll, double mouseX, double mouseY) {
        return AttachmentRowHitTest.indexAt(area.x(), area.y(), area.width(), area.height(), rowHeight, scroll,
                mouseX, mouseY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (!animation.acceptsInput()) {
            return true;
        }
        if (layout == null) {
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }
        int step = scrollY > 0 ? -1 : (scrollY < 0 ? 1 : 0);
        if (step == 0) {
            return false;
        }
        // The layout lives in virtual pixels, so the pointer is converted before anything is hit-tested.
        int pointerX = toVirtual(mouseX);
        int pointerY = toVirtual(mouseY);
        if (layout.slots().contains(pointerX, pointerY)) {
            slotScroll = clampScroll(slotScroll + step, model.slots().size(), Math.max(1, slotCapacity() - 1));
            return true;
        }
        // The details panel scrolls its own rows: the wheel only takes over when the pointer is inside it and the
        // attachment really has more rows than fit, so it never steals a scroll from the slot or option lists.
        if (statPlan != null && statPlan.scrollable() && statPlan.visibleRows() > 0
                && layout.details().contains(pointerX, pointerY)) {
            statScroll = clampScroll(statScroll + step, statPlan.rowCount(), statPlan.visibleRows());
            return true;
        }
        if (layout.options().contains(pointerX, pointerY)) {
            listScroll = clampScroll(listScroll + step, model.candidatesFor(selectedSlot).size(),
                    Math.max(1, entryCapacity() - 1));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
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
        // The settings control is its own interactive element: hovering it must not tick a slot row underneath it.
        if (settingsButtonRect().contains(mouseX, mouseY)
                || (settingsOpen && settingsPanelRect().contains(mouseX, mouseY))) {
            return "settings";
        }
        AttachmentFooterBar.Hint footer = AttachmentFooterBar.hit(footerHints, mouseX, mouseY);
        if (footer != null) {
            return "footer:" + footer.action().name();
        }
        List<Rect> presetRects = presetRects();
        for (int index = 0; index < presetRects.size(); index++) {
            if (presetRects.get(index).contains(mouseX, mouseY)) {
                return "preset:" + index;
            }
        }
        int slotRow = rowAt(layout.slotRows(), layout.slotRowHeight(), slotScroll, mouseX, mouseY);
        if (slotRow >= 0 && slotRow < model.slots().size()) {
            return "slot:" + model.slots().get(slotRow).path();
        }
        int candidateRow = rowAt(optionRowsArea(), layout.optionRowHeight(), listScroll, mouseX, mouseY);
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
        showToastForAnswer();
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

    /**
     * Starts a short confirmation or refusal toast from the last server answer.
     */
    private void showToastForAnswer() {
        AttachmentRequestPayload.Action action = AttachmentScreenSession.lastAction();
        if (action == null || action.isPreset()) {
            return;
        }
        boolean success = AttachmentScreenSession.lastAccepted();
        String message;
        if (success) {
            String neu = AttachmentScreenSession.lastNewName();
            String old = AttachmentScreenSession.lastOldName();
            if (action == AttachmentRequestPayload.Action.INSTALL && !old.isEmpty() && !neu.isEmpty()
                    && !old.equals(neu)) {
                message = Component.translatable("gui.arg_weaponry.attachments.swapped", old, neu).getString();
            } else if (action == AttachmentRequestPayload.Action.REMOVE) {
                message = Component.translatable("gui.arg_weaponry.attachments.removed",
                        old.isEmpty() ? "Attachment" : old).getString();
            } else {
                message = Component.translatable("gui.arg_weaponry.attachments.installed",
                        neu.isEmpty() ? "Attachment" : neu).getString();
            }
        } else {
            message = refusalToast(AttachmentScreenSession.lastMessage());
        }
        if (message == null || message.isBlank()) {
            return;
        }
        toast = new AttachmentToast(message, success, System.nanoTime());
    }

    /**
     * @param reason the server's refusal description
     * @return a short red toast
     */
    private String refusalToast(String reason) {
        if (reason == null || reason.isBlank()) {
            return translated("gui.arg_weaponry.attachments.not_supported", "Not supported");
        }
        String lower = reason.toLowerCase(Locale.ROOT);
        if (lower.contains("not in the inventory") || lower.contains("not in inventory")) {
            return translated("gui.arg_weaponry.attachments.not_in_inventory", "Not in inventory");
        }
        if (lower.contains("does not support") || lower.contains("does not match")
                || lower.contains("not supported")) {
            return translated("gui.arg_weaponry.attachments.not_supported", "Not supported");
        }
        return reason;
    }

    /**
     * Draws the fading confirmation over the control bar.
     *
     * @param graphics the graphics of the frame
     */
    private void drawToast(GuiGraphicsExtractor graphics) {
        if (toast == null) {
            return;
        }
        long now = System.nanoTime();
        float alpha = toast.alpha(now);
        if (alpha <= 0.01F) {
            if (toast.expired(now)) {
                toast = null;
            }
            return;
        }
        Rect bar = layout.controls();
        if (bar.width() <= 0) {
            return;
        }
        String message = toast.message();
        int pad = px(10);
        int width = Math.min(bar.width() - px(16), bodyWidth(message) + pad * 2);
        int height = bodyLineHeight() + px(8);
        int x = bar.x() + Math.max(0, (bar.width() - width) / 2);
        int y = bar.y() - height - px(6);
        if (y < layout.header().bottom()) {
            y = bar.y() + Math.max(0, (bar.height() - height) / 2);
        }
        int fill = toast.success() ? 0xE6241838 : 0xE6381820;
        int border = toast.success() ? AttachmentScreenTheme.ACCENT : AttachmentScreenTheme.NEGATIVE;
        int a = Math.round(alpha * 255.0F);
        fill(graphics, x, y, x + width, y + height, (a << 24) | (fill & 0x00FFFFFF));
        fill(graphics, x, y, x + width, y + 1, (a << 24) | (border & 0x00FFFFFF));
        int textColour = toast.success() ? AttachmentScreenTheme.TEXT : AttachmentScreenTheme.NEGATIVE;
        int fadedText = (Math.round(((textColour >>> 24) & 0xFF) * alpha) << 24) | (textColour & 0x00FFFFFF);
        body(graphics, bodyFit(message, width - pad * 2), x + pad,
                y + Math.max(0, (height - bodyLineHeight()) / 2), fadedText);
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
    private int drawWrapped(GuiGraphicsExtractor graphics, String paragraph, int x, int y, int width, int colour) {
        return drawWrapped(graphics, paragraph, x, y, width, colour, false);
    }

    /**
     * Draws a wrapped block of text, optionally centred in {@code width}.
     *
     * @param graphics the graphics of the frame
     * @param paragraph the text
     * @param x        the left edge
     * @param y        the top edge
     * @param width    the available width
     * @param colour   the text colour
     * @param centered whether each line is centred in {@code width}
     * @return the height the text used
     */
    private int drawWrapped(GuiGraphicsExtractor graphics, String paragraph, int x, int y, int width, int colour,
                            boolean centered) {
        if (paragraph == null || paragraph.isBlank() || width <= 0) {
            return 0;
        }
        // The paragraph is drawn at the same scale as the screen's body text, so it must be measured at it too - otherwise
        // the wrapping and the glyph size disagree and a hint runs past the panel.
        float scale = text(BODY_TEXT_SCALE);
        int measured = Math.max(1, Math.round(width / Math.max(0.01F, scale)));
        // Split through the font so the lines break on real glyph widths, then draw each prepared line as itself: a
        // FormattedCharSequence has no readable toString(), and stringifying one is exactly what printed
        // "FormattedCharSequence$Lambda..." into this box.
        List<net.minecraft.util.FormattedCharSequence> lines = uiFont.split(Component.literal(paragraph), measured);
        int lineHeight = bodyLineHeight();
        int limit = Math.min(lines.size(), 6);
        for (int index = 0; index < limit; index++) {
            net.minecraft.util.FormattedCharSequence line = lines.get(index);
            int lineX = x;
            if (centered) {
                int lineWidth = Math.round(uiFont.width(line) * scale);
                lineX = x + Math.max(0, (width - lineWidth) / 2);
            }
            AttachmentScreenTheme.scaledText(graphics, uiFont, line, lineX, y + index * lineHeight, scale, colour);
        }
        return limit * lineHeight;
    }
}
