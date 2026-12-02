package com.arg_studios.arg_weaponry.client.recoil.preview;

import com.arg_studios.arg_weaponry.client.recoil.SustainedRecoilController;
import com.arg_studios.arg_weaponry.platform.Services;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

/**
 * The polished, movable and resizable in-game sustained-recoil previewer.
 *
 * <p>The window is a native {@link Screen} overlay: vanilla buttons, sliders, editable fields and a scrolling
 * {@link ObjectSelectionList} provide Minecraft's own hover, focus and click feedback. The first-person weapon itself is
 * still drawn by {@link RecoilPreviewRenderer} behind this window through the real gameplay renderer, so the live motion is
 * never approximated inside the panel.</p>
 *
 * <p>Only the window rectangle is persisted, under {@code config/}. The recoil session, weapon selection and export remain
 * exactly the existing client-side preview implementation; access to the screen is gated by the server protocol before it
 * is ever constructed.</p>
 */
public final class RecoilPreviewScreen extends Screen {

    private static final int PADDING = 8;
    private static final int GAP = 4;
    private static final int TITLE_BUTTON_HEIGHT = 18;
    private static final int CONTROL_HEIGHT = 18;
    private static final int PROPERTY_ROW_HEIGHT = 16;
    private static final int COMPACT_PROPERTY_ROW_HEIGHT = 14;
    private static final int WEAPON_ENTRY_HEIGHT = 12;
    private static final int FOOTER_BUTTON_GAP = 3;
    private static final int COLUMN_GAP = 8;

    private static final int TEXT = 0xFFE8E8E8;
    private static final int TEXT_DIM = 0xFF9A9A9A;
    private static final int TEXT_GOOD = 0xFF66D96B;
    private static final int TEXT_WARN = 0xFFFFAA55;
    private static final int PANEL_BACKGROUND = 0xF0101010;
    private static final int TITLE_BACKGROUND_TOP = 0xFF3A3A3A;
    private static final int TITLE_BACKGROUND_BOTTOM = 0xFF202020;
    private static final int PANEL_BORDER = 0xFF707070;
    private static final int PANEL_SHADOW = 0x70000000;
    private static final int ROW_LABEL = 0xFFC8C8C8;
    private static final int SEPARATOR = 0xFF3A3A3A;

    private final Map<RecoilPreviewProperty, PropertyRow> rows = new EnumMap<>(RecoilPreviewProperty.class);

    private WeaponList weaponList;
    private Button followButton;
    private Button manualButton;
    private Button hipButton;
    private Button adsButton;
    private Button fireButton;
    private Button singleShotButton;
    private Button resetButton;
    private Button exportButton;
    private Button hideButton;
    private Button closeButton;
    private Button minimizeButton;
    private Button layoutResetButton;

    private RecoilPreviewWindowLayout.Bounds window;
    private RecoilPreviewWindowLayout.Bounds normalWindow;
    private boolean layoutLoaded;
    private boolean minimized;
    private boolean panelVisible = true;
    private boolean initialising;

    private boolean dragging;
    private boolean resizing;
    private RecoilPreviewWindowLayout.ResizeEdge resizeEdge = RecoilPreviewWindowLayout.ResizeEdge.NONE;
    private RecoilPreviewWindowLayout.Bounds gestureStart;
    private int gestureMouseX;
    private int gestureMouseY;

    private int contentLeft;
    private int contentTop;
    private int contentWidth;
    private int contentHeight;
    private int footerTop;
    private int statusY;
    private int listLabelY;
    private int configLabelY;
    private int listHeight;
    private int modeY;
    private int hipY;
    private int leftWidth;
    private int configRowsY;
    private boolean twoColumn;
    private boolean compactLayout;
    private boolean compactFooter;
    private int propertyRowHeight = PROPERTY_ROW_HEIGHT;

    private String statusMessage = "";
    private int statusColor = TEXT_DIM;
    private long statusExpiryNanos;
    private long lastTickNanos;
    private int displayedSelection = Integer.MIN_VALUE;

    public RecoilPreviewScreen() {
        super(Component.literal("ARG Sustained Recoil Previewer"));
    }

    @Override
    protected void init() {
        initialising = true;
        rows.clear();
        if (!layoutLoaded) {
            window = RecoilPreviewWindowLayout.clamp(RecoilPreviewWindowStore.load(gameDirectory()), width, height);
            normalWindow = window;
            layoutLoaded = true;
        } else {
            window = RecoilPreviewWindowLayout.clamp(minimized ? normalWindow : window, width, height);
            if (!minimized) {
                normalWindow = window;
            }
        }
        if (minimized) {
            window = RecoilPreviewWindowLayout.minimized(normalWindow);
        }

        minimizeButton = addRenderableWidget(Button.builder(minimizeLabel(), button -> toggleMinimized())
                .bounds(0, 0, 18, TITLE_BUTTON_HEIGHT).build());
        layoutResetButton = addRenderableWidget(Button.builder(Component.literal("DEF"),
                button -> resetLayout()).bounds(0, 0, 30, TITLE_BUTTON_HEIGHT).build());

        weaponList = new WeaponList(minecraft, 100, 60);
        addRenderableWidget(weaponList);
        populateWeaponList();

        followButton = addRenderableWidget(Button.builder(Component.literal("Follow held"),
                button -> setFollowMode(true)).bounds(0, 0, 80, CONTROL_HEIGHT).build());
        manualButton = addRenderableWidget(Button.builder(Component.literal("Manual"),
                button -> setFollowMode(false)).bounds(0, 0, 80, CONTROL_HEIGHT).build());
        hipButton = addRenderableWidget(Button.builder(Component.literal("Hip fire"),
                button -> setAdsMode(false)).bounds(0, 0, 80, CONTROL_HEIGHT).build());
        adsButton = addRenderableWidget(Button.builder(Component.literal("ADS"),
                button -> setAdsMode(true)).bounds(0, 0, 80, CONTROL_HEIGHT).build());

        for (RecoilPreviewProperty property : RecoilPreviewProperty.values()) {
            rows.put(property, new PropertyRow(property));
        }

        fireButton = addRenderableWidget(Button.builder(Component.literal("Test fire"),
                button -> toggleTestFire()).bounds(0, 0, 80, CONTROL_HEIGHT).build());
        singleShotButton = addRenderableWidget(Button.builder(Component.literal("Single shot"),
                button -> singleShot()).bounds(0, 0, 80, CONTROL_HEIGHT).build());
        resetButton = addRenderableWidget(Button.builder(Component.literal("Reset"),
                button -> resetSelected()).bounds(0, 0, 80, CONTROL_HEIGHT).build());
        exportButton = addRenderableWidget(Button.builder(Component.literal("Export JSON"),
                button -> exportSelected()).bounds(0, 0, 80, CONTROL_HEIGHT).build());
        hideButton = addRenderableWidget(Button.builder(Component.literal("Hide UI"),
                button -> togglePanel()).bounds(0, 0, 80, CONTROL_HEIGHT).build());
        closeButton = addRenderableWidget(Button.builder(Component.literal("Close"),
                button -> onClose()).bounds(0, 0, 80, CONTROL_HEIGHT).build());

        initialising = false;
        relayout();
        refreshRows();
        updateButtons();
        syncListSelection();
        saveWindow();
        if (panelVisible && !minimized) {
            setInitialFocus(weaponList);
        }
    }

    private void populateWeaponList() {
        if (weaponList != null) {
            weaponList.populate();
        }
    }

    private java.nio.file.Path gameDirectory() {
        return Services.GAME_DIRECTORY.getGameDirectory();
    }


    /** Positions every widget from the current window rectangle without recreating it. */
    private void relayout() {
        if (window == null || weaponList == null) {
            return;
        }
        int x = window.x();
        int y = window.y();
        int width = window.width();
        int height = window.height();
        int right = x + width;

        if (minimizeButton != null) {
            minimizeButton.setRectangle(18, TITLE_BUTTON_HEIGHT, right - 24, y + 4);
        }
        if (layoutResetButton != null) {
            layoutResetButton.setRectangle(30, TITLE_BUTTON_HEIGHT, right - 58, y + 4);
        }
        if (minimized || !panelVisible) {
            applyPanelVisibility();
            return;
        }

        contentLeft = x + PADDING;
        contentWidth = Math.max(1, width - 2 * PADDING);
        contentTop = y + RecoilPreviewWindowLayout.TITLE_HEIGHT + PADDING;
        compactFooter = contentWidth < 470;
        int statusHeight = compactFooter ? 20 : 30;
        int footerRows = compactFooter ? 1 : 2;
        int footerButtonsHeight = footerRows * CONTROL_HEIGHT + (footerRows - 1) * GAP;
        footerTop = y + height - PADDING - statusHeight - footerButtonsHeight;
        contentHeight = Math.max(1, footerTop - GAP - contentTop);
        compactLayout = contentHeight < 200;
        twoColumn = !compactLayout && contentWidth >= 400;
        propertyRowHeight = compactLayout ? COMPACT_PROPERTY_ROW_HEIGHT : PROPERTY_ROW_HEIGHT;
        int propertyRows = RecoilPreviewProperty.values().length;

        if (twoColumn) {
            leftWidth = Math.max(130, Math.min(170, Math.round(contentWidth * 0.32F)));
            int rightX = contentLeft + leftWidth + COLUMN_GAP;
            int rightWidth = Math.max(1, contentWidth - leftWidth - COLUMN_GAP);
            listLabelY = contentTop;
            listHeight = Math.max(24, contentHeight - (12 + GAP + CONTROL_HEIGHT + GAP + CONTROL_HEIGHT));
            weaponList.updateSizeAndPosition(leftWidth, listHeight, contentLeft, contentTop + 12);
            modeY = contentTop + 12 + listHeight + GAP;
            hipY = modeY + CONTROL_HEIGHT + GAP;
            configLabelY = contentTop;
            configRowsY = contentTop + 12;
            layoutRows(rightX, configRowsY, rightWidth, propertyRowHeight);
        } else if (compactLayout) {
            listLabelY = -1;
            listHeight = Math.max(24, contentHeight - (CONTROL_HEIGHT + GAP + propertyRows * propertyRowHeight + GAP));
            weaponList.updateSizeAndPosition(contentWidth, listHeight, contentLeft, contentTop);
            modeY = contentTop + listHeight + GAP;
            hipY = modeY;
            configLabelY = -1;
            configRowsY = modeY + CONTROL_HEIGHT + GAP;
            layoutRows(contentLeft, configRowsY, contentWidth, propertyRowHeight);
        } else {
            listLabelY = contentTop;
            int nonList = 12 + GAP + CONTROL_HEIGHT + GAP + CONTROL_HEIGHT + GAP + 4 + 12
                    + propertyRows * propertyRowHeight;
            listHeight = Math.max(30, contentHeight - nonList);
            weaponList.updateSizeAndPosition(contentWidth, listHeight, contentLeft, contentTop + 12);
            modeY = contentTop + 12 + listHeight + GAP;
            hipY = modeY + CONTROL_HEIGHT + GAP;
            configLabelY = hipY + CONTROL_HEIGHT + GAP + 4;
            configRowsY = configLabelY + 12;
            layoutRows(contentLeft, configRowsY, contentWidth, propertyRowHeight);
        }

        if (compactLayout) {
            int quarter = Math.max(20, (contentWidth - 3 * GAP) / 4);
            place(followButton, contentLeft, modeY, quarter, CONTROL_HEIGHT);
            place(manualButton, contentLeft + quarter + GAP, modeY, quarter, CONTROL_HEIGHT);
            place(hipButton, contentLeft + 2 * (quarter + GAP), modeY, quarter, CONTROL_HEIGHT);
            place(adsButton, contentLeft + 3 * (quarter + GAP), modeY,
                    contentWidth - 3 * (quarter + GAP), CONTROL_HEIGHT);
        } else {
            int half = Math.max(1, (leftWidthOrContent() - GAP) / 2);
            place(followButton, contentLeft, modeY, half, CONTROL_HEIGHT);
            place(manualButton, contentLeft + half + GAP, modeY, half, CONTROL_HEIGHT);
            place(hipButton, contentLeft, hipY, half, CONTROL_HEIGHT);
            place(adsButton, contentLeft + half + GAP, hipY, half, CONTROL_HEIGHT);
        }

        statusY = footerTop;
        int buttonY = footerTop + (compactFooter ? 20 : 30);
        if (compactFooter) {
            int buttonWidth = Math.max(24, (contentWidth - 5 * FOOTER_BUTTON_GAP) / 6);
            place(fireButton, contentLeft, buttonY, buttonWidth, CONTROL_HEIGHT);
            place(singleShotButton, contentLeft + (buttonWidth + FOOTER_BUTTON_GAP), buttonY, buttonWidth,
                    CONTROL_HEIGHT);
            place(resetButton, contentLeft + 2 * (buttonWidth + FOOTER_BUTTON_GAP), buttonY, buttonWidth,
                    CONTROL_HEIGHT);
            place(exportButton, contentLeft + 3 * (buttonWidth + FOOTER_BUTTON_GAP), buttonY, buttonWidth,
                    CONTROL_HEIGHT);
            place(hideButton, contentLeft + 4 * (buttonWidth + FOOTER_BUTTON_GAP), buttonY, buttonWidth,
                    CONTROL_HEIGHT);
            place(closeButton, contentLeft + 5 * (buttonWidth + FOOTER_BUTTON_GAP), buttonY,
                    contentWidth - 5 * (buttonWidth + FOOTER_BUTTON_GAP), CONTROL_HEIGHT);
        } else {
            int buttonWidth = Math.max(40, (contentWidth - 2 * GAP) / 3);
            place(fireButton, contentLeft, buttonY, buttonWidth, CONTROL_HEIGHT);
            place(singleShotButton, contentLeft + buttonWidth + GAP, buttonY, buttonWidth, CONTROL_HEIGHT);
            place(resetButton, contentLeft + 2 * (buttonWidth + GAP), buttonY,
                    contentWidth - 2 * (buttonWidth + GAP), CONTROL_HEIGHT);
            int secondY = buttonY + CONTROL_HEIGHT + GAP;
            place(exportButton, contentLeft, secondY, buttonWidth, CONTROL_HEIGHT);
            place(hideButton, contentLeft + buttonWidth + GAP, secondY, buttonWidth, CONTROL_HEIGHT);
            place(closeButton, contentLeft + 2 * (buttonWidth + GAP), secondY,
                    contentWidth - 2 * (buttonWidth + GAP), CONTROL_HEIGHT);
        }
        applyPanelVisibility();
    }

    private int leftWidthOrContent() {
        return twoColumn ? leftWidth : contentWidth;
    }

    private void layoutRows(int x, int y, int width, int rowHeight) {
        int labelWidth = 90;
        int editWidth = 54;
        int sliderWidth = Math.max(50, width - labelWidth - editWidth - 2 * GAP);
        int row = 0;
        for (PropertyRow propertyRow : rows.values()) {
            propertyRow.applyLayout(x, y + row * rowHeight, labelWidth, sliderWidth, editWidth, rowHeight);
            row++;
        }
    }

    private static void place(AbstractWidget widget, int x, int y, int width, int height) {
        if (widget != null) {
            widget.setRectangle(Math.max(1, width), Math.max(1, height), x, y);
        }
    }


    private void syncListSelection() {
        if (weaponList == null) {
            return;
        }
        int index = RecoilPreview.instance().selectedIndex();
        initialising = true;
        if (index >= 0 && index < weaponList.children().size()) {
            weaponList.setSelected(weaponList.children().get(index));
        } else {
            weaponList.setSelected(null);
        }
        initialising = false;
    }

    private void selectWeapon(int index) {
        RecoilPreview.instance().selectWeaponManually(index);
        refreshRows();
        updateButtons();
        syncListSelection();
        setStatus("Selected " + labelOf(index), TEXT_DIM);
    }

    private void setFollowMode(boolean follow) {
        RecoilPreview.instance().setFollowHeldWeapon(follow);
        refreshRows();
        updateButtons();
        syncListSelection();
        setStatus(follow ? "Following held weapon: " + RecoilPreview.instance().heldWeaponDescription()
                : "Manual weapon selection", TEXT_DIM);
    }

    private String labelOf(int index) {
        var weapons = RecoilPreview.instance().weapons();
        return index < 0 || index >= weapons.size() ? "" : weapons.get(index).label();
    }

    // --- actions ---

    private void setAdsMode(boolean ads) {
        RecoilPreview.instance().setAdsMode(ads);
        updateButtons();
        setStatus(ads ? "ADS preview: easing in" : "Hip-fire preview: easing out", TEXT_DIM);
    }

    private void toggleTestFire() {
        RecoilPreviewSession session = RecoilPreview.instance().session();
        if (session == null) {
            return;
        }
        session.toggleFiring();
        setStatus(session.isFiring() ? "Sustained burst running" : "Burst stopped: recovery", TEXT_DIM);
        updateButtons();
    }

    private void singleShot() {
        RecoilPreviewSession session = RecoilPreview.instance().session();
        if (session != null) {
            session.fireSingleShot();
            setStatus("Single simulated shot", TEXT_DIM);
        }
    }

    private void resetSelected() {
        RecoilPreview.instance().resetSelectedConfig();
        refreshRows();
        updateButtons();
        setStatus("Restored the selected weapon's original values", TEXT_GOOD);
    }

    private void exportSelected() {
        RecoilPreviewExporter.Result result = RecoilPreview.instance().exportSelected();
        setStatus(result.message(), result.success() ? TEXT_GOOD : TEXT_WARN);
        if (minecraft != null && minecraft.player != null) {
            minecraft.player.sendSystemMessage(Component.literal("[ARG] " + result.message()));
        }
    }

    private void refreshRows() {
        for (PropertyRow row : rows.values()) {
            row.syncFromSession();
        }
    }

    private void updateButtons() {
        RecoilPreviewSession session = RecoilPreview.instance().session();
        boolean available = session != null;
        boolean following = RecoilPreview.instance().followHeldWeapon();
        if (followButton != null) {
            followButton.setMessage(Component.literal(compactLayout
                    ? (following ? ">Follow<" : "Follow")
                    : (following ? "> Follow held <" : "Follow held")));
            followButton.active = available;
        }
        if (manualButton != null) {
            manualButton.setMessage(Component.literal(compactLayout
                    ? (following ? "Manual" : ">Manual<")
                    : (following ? "Manual" : "> Manual <")));
            manualButton.active = available;
        }
        if (hipButton != null) {
            hipButton.setMessage(Component.literal(compactLayout
                    ? (session != null && !session.adsMode() ? ">Hip<" : "Hip")
                    : (session != null && !session.adsMode() ? "> Hip fire <" : "Hip fire")));
            hipButton.active = available;
        }
        if (adsButton != null) {
            adsButton.setMessage(Component.literal(compactLayout
                    ? (session != null && session.adsMode() ? ">ADS<" : "ADS")
                    : (session != null && session.adsMode() ? "> ADS <" : "ADS")));
            adsButton.active = available;
        }
        if (fireButton != null) {
            fireButton.setMessage(Component.literal(compactFooter
                    ? (session != null && session.isFiring() ? "Stop" : "Fire")
                    : (session != null && session.isFiring() ? "Stop fire" : "Test fire")));
            fireButton.active = available;
        }
        if (singleShotButton != null) {
            singleShotButton.setMessage(Component.literal(compactFooter ? "Shot" : "Single shot"));
            singleShotButton.active = available;
        }
        if (resetButton != null) {
            resetButton.setMessage(Component.literal("Reset"));
            resetButton.active = available;
        }
        if (exportButton != null) {
            exportButton.setMessage(Component.literal(compactFooter ? "Export" : "Export JSON"));
            exportButton.active = available;
        }
        if (hideButton != null) {
            hideButton.setMessage(Component.literal(compactFooter ? "Hide" : "Hide UI"));
            hideButton.active = available;
        }
        if (closeButton != null) {
            closeButton.setMessage(Component.literal("Close"));
        }
        if (minimizeButton != null) {
            minimizeButton.setMessage(minimizeLabel());
        }
    }

    private Component minimizeLabel() {
        return Component.literal(minimized ? "+" : "-");
    }


    private void togglePanel() {
        panelVisible = !panelVisible;
        cancelWindowGesture();
        if (panelVisible) {
            window = minimized ? RecoilPreviewWindowLayout.minimized(normalWindow)
                    : RecoilPreviewWindowLayout.clamp(window, width, height);
            relayout();
            if (!minimized) {
                setInitialFocus(weaponList);
            }
        } else {
            clearFocus();
            applyPanelVisibility();
        }
        setStatus(panelVisible ? "Panel shown" : "Panel hidden", TEXT_DIM);
    }

    private void toggleMinimized() {
        if (!minimized) {
            normalWindow = window;
            minimized = true;
            window = RecoilPreviewWindowLayout.minimized(window);
        } else {
            minimized = false;
            window = RecoilPreviewWindowLayout.clamp(normalWindow, width, height);
            normalWindow = window;
        }
        relayout();
        updateButtons();
        saveWindow();
        setStatus(minimized ? "Window minimized" : "Window restored", TEXT_DIM);
        if (!minimized) {
            setInitialFocus(weaponList);
        }
    }

    private void resetLayout() {
        minimized = false;
        window = RecoilPreviewWindowLayout.defaultBounds(width, height);
        normalWindow = window;
        relayout();
        saveWindow();
        setStatus("Window layout restored to the default", TEXT_GOOD);
    }

    private void saveWindow() {
        RecoilPreviewWindowLayout.Bounds saved = minimized ? normalWindow : window;
        if (saved != null) {
            RecoilPreviewWindowStore.save(gameDirectory(), saved);
        }
    }

    private void setStatus(String message, int color) {
        statusMessage = message == null ? "" : message;
        statusColor = color;
        statusExpiryNanos = System.nanoTime() + 6_000_000_000L;
    }

    // --- frame loop ---

    @Override
    public void tick() {
        super.tick();
        long now = System.nanoTime();
        double delta = lastTickNanos == 0L ? 0.05 : (now - lastTickNanos) / 1.0E9;
        lastTickNanos = now;
        if (!Double.isFinite(delta) || delta <= 0.0) {
            delta = 0.05;
        }
        int before = RecoilPreview.instance().selectedIndex();
        RecoilPreview.instance().tick(Math.min(delta, 0.25));
        int after = RecoilPreview.instance().selectedIndex();
        if (before != after || displayedSelection != after) {
            displayedSelection = after;
            refreshRows();
            updateButtons();
            syncListSelection();
            if (after >= 0) {
                setStatus("Previewing " + labelOf(after), TEXT_DIM);
            }
        }
        if (statusExpiryNanos != 0L && now > statusExpiryNanos) {
            statusMessage = "";
            statusExpiryNanos = 0L;
        }
        updateButtons();
    }


    private void applyPanelVisibility() {
        boolean content = panelVisible && !minimized;
        setVisible(minimizeButton, panelVisible);
        setVisible(layoutResetButton, panelVisible);
        setVisible(weaponList, content);
        setVisible(followButton, content);
        setVisible(manualButton, content);
        setVisible(hipButton, content);
        setVisible(adsButton, content);
        setVisible(fireButton, content);
        setVisible(singleShotButton, content);
        setVisible(resetButton, content);
        setVisible(exportButton, content);
        setVisible(hideButton, content);
        setVisible(closeButton, content);
        for (PropertyRow row : rows.values()) {
            row.setVisible(content);
        }
    }

    private static void setVisible(AbstractWidget widget, boolean visible) {
        if (widget != null) {
            widget.visible = visible;
        }
    }

    // --- window mouse interaction ---

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event == null) {
            return false;
        }
        if (event.button() != 0 || !panelVisible || window == null) {
            return super.mouseClicked(event, doubleClick);
        }

        // Interactive controls always win. This is what keeps a click on DEF, minimize, a slider, a text field, a button
        // or a weapon row from turning into a window drag or resize, even when the control sits inside a border band.
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }

        RecoilPreviewWindowInteraction.Start start = RecoilPreviewWindowInteraction.start(
                window, event.x(), event.y(), false, minimized, panelVisible);
        if (start.gesture() == RecoilPreviewWindowInteraction.Gesture.RESIZE) {
            resizing = true;
            dragging = false;
            resizeEdge = start.edge();
            gestureStart = window;
            gestureMouseX = (int) Math.round(event.x());
            gestureMouseY = (int) Math.round(event.y());
            return true;
        }
        if (start.gesture() == RecoilPreviewWindowInteraction.Gesture.DRAG) {
            dragging = true;
            resizing = false;
            resizeEdge = RecoilPreviewWindowLayout.ResizeEdge.NONE;
            gestureStart = window;
            gestureMouseX = (int) Math.round(event.x());
            gestureMouseY = (int) Math.round(event.y());
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (event != null && (dragging || resizing) && gestureStart != null) {
            int dx = (int) Math.round(event.x()) - gestureMouseX;
            int dy = (int) Math.round(event.y()) - gestureMouseY;
            if (dragging) {
                window = RecoilPreviewWindowLayout.move(gestureStart, dx, dy, width, height);
            } else {
                window = RecoilPreviewWindowLayout.resize(gestureStart, resizeEdge, dx, dy, width, height);
            }
            if (minimized) {
                normalWindow = normalWindow.withPosition(window.x(), window.y());
            } else {
                normalWindow = window;
            }
            relayout();
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (dragging || resizing) {
            boolean wasResizing = resizing;
            cancelWindowGesture();
            saveWindow();
            if (wasResizing) {
                setStatus(minimized ? "Window moved" : String.format(Locale.ROOT, "Window resized to %d x %d",
                        window.width(), window.height()), TEXT_DIM);
            }
            return true;
        }
        return super.mouseReleased(event);
    }

    /** Drops a window gesture without touching the saved rectangle. */
    private void cancelWindowGesture() {
        dragging = false;
        resizing = false;
        resizeEdge = RecoilPreviewWindowLayout.ResizeEdge.NONE;
        gestureStart = null;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (panelVisible && !minimized && weaponList != null && weaponList.isMouseOver(mouseX, mouseY)) {
            return weaponList.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }


    // --- drawing ---

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        // No blurred world background: the live first-person weapon is behind this overlay and must stay readable.
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        if (!panelVisible) {
            drawHiddenHint(graphics);
            return;
        }
        if (window != null) {
            drawFrame(graphics);
        }
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        if (window != null) {
            drawWindowText(graphics, mouseX, mouseY, partialTick);
        }
    }

    private void drawFrame(GuiGraphicsExtractor graphics) {
        int x = window.x();
        int y = window.y();
        int right = window.right();
        int bottom = window.bottom();
        graphics.fill(x + 2, y + 2, right + 2, bottom + 2, PANEL_SHADOW);
        graphics.fill(x, y, right, bottom, PANEL_BACKGROUND);
        graphics.fillGradient(x, y, right, y + RecoilPreviewWindowLayout.TITLE_HEIGHT,
                TITLE_BACKGROUND_TOP, TITLE_BACKGROUND_BOTTOM);
        graphics.fill(x, y + RecoilPreviewWindowLayout.TITLE_HEIGHT - 1, right,
                y + RecoilPreviewWindowLayout.TITLE_HEIGHT, 0xFF111111);
        graphics.outline(x, y, window.width(), window.height(), PANEL_BORDER);
    }

    private void drawWindowText(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        Font font = getFont();
        int x = window.x();
        int y = window.y();
        RecoilPreview.Weapon selected = RecoilPreview.instance().selectedWeapon();
        String selectedLabel = selected == null ? "No weapon selected" : selected.label();

        graphics.text(font, fit(font, getTitle().getString(), Math.max(40, window.width() - 72)),
                x + 8, y + 4, TEXT);
        graphics.text(font, fit(font, selectedLabel, Math.max(40, window.width() - 72)),
                x + 8, y + 14, TEXT_DIM);

        if (minimized) {
            return;
        }

        if (listLabelY >= 0) {
            graphics.text(font, "WEAPON / LIVE PREVIEW", contentLeft, listLabelY, TEXT_DIM);
        }
        int rightColumnX = contentLeft + leftWidth + COLUMN_GAP;
        if (twoColumn) {
            graphics.text(font, "SUSTAINED RECOIL", rightColumnX, configLabelY, TEXT_DIM);
            graphics.fill(contentLeft + leftWidth + COLUMN_GAP / 2, contentTop,
                    contentLeft + leftWidth + COLUMN_GAP / 2 + 1, footerTop - GAP, SEPARATOR);
        } else if (configLabelY >= 0) {
            graphics.text(font, "SUSTAINED RECOIL", contentLeft, configLabelY, TEXT_DIM);
        }

        for (PropertyRow row : rows.values()) {
            graphics.text(font, fit(font, row.property.label(), Math.max(20, row.labelWidth)),
                    row.labelX, row.labelY, ROW_LABEL);
        }
        drawStatus(graphics, font, partialTick);
        drawResizeFeedback(graphics, mouseX, mouseY);
        drawResizeHandle(graphics, mouseX, mouseY);
    }

    /**
     * Draws the OS-style edge/corner hover feedback.
     *
     * <p>Minecraft does not expose a portable cursor-shape API in this version, so the gesture is shown on the window
     * itself: the grabbed border is highlighted in the same palette as the rest of the panel. Nothing is drawn unless the
     * cursor is actually in a resize zone, so the normal appearance is unchanged.</p>
     *
     * @param graphics the GUI extractor
     * @param mouseX   the cursor x
     * @param mouseY   the cursor y
     */
    private void drawResizeFeedback(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (minimized || !panelVisible || window == null) {
            return;
        }
        RecoilPreviewWindowLayout.ResizeEdge edge =
                RecoilPreviewWindowLayout.resizeEdgeAt(window, mouseX, mouseY);
        if (!edge.active()) {
            return;
        }
        int x = window.x();
        int y = window.y();
        int right = window.right();
        int bottom = window.bottom();
        int length = 8;
        int thickness = 2;
        if (edge.left()) {
            graphics.fill(x, y + 2, x + thickness, bottom - 2, TEXT);
        }
        if (edge.right()) {
            graphics.fill(right - thickness, y + 2, right, bottom - 2, TEXT);
        }
        if (edge.top()) {
            graphics.fill(x + (edge.left() ? length : 2), y, right - (edge.right() ? length : 2),
                    y + thickness, TEXT);
        }
        if (edge.bottom()) {
            graphics.fill(x + (edge.left() ? length : 2), bottom - thickness,
                    right - (edge.right() ? length : 2), bottom, TEXT);
        }
    }


    private void drawStatus(GuiGraphicsExtractor graphics, Font font, float partialTick) {
        RecoilPreviewSession session = RecoilPreview.instance().session();
        int x = contentLeft;
        int width = contentWidth;
        if (session == null) {
            graphics.text(font, "No preview selected", x, statusY, TEXT_WARN);
            return;
        }
        SustainedRecoilController.Offsets raw = session.rawSample(partialTick);
        SustainedRecoilController.Offsets scaled = session.sample(partialTick);
        String state = session.isFiring() ? "FIRING" : session.isRecovering() ? "RECOVERING" : "SETTLED";
        int stateColor = session.isFiring() ? TEXT_GOOD : session.isRecovering() ? TEXT_WARN : TEXT_DIM;
        graphics.text(font, fit(font, String.format(Locale.ROOT,
                        "Shots %d   state %s   aim %.0f%%   strength %.3f", session.shotsFired(), state,
                        session.easedAimProgress(partialTick) * 100.0, session.effectiveStrength(partialTick)), width),
                x, statusY, stateColor);
        String rawLine = String.format(Locale.ROOT,
                "Raw back %.4f / %.4f%s   up %.3f / %.3f%s   pitch %.2f / %.2f%s",
                raw.backwardBlocks(), session.config().positionZCap(), session.backwardAtCap() ? " CAP" : "",
                raw.verticalModelUnits(), session.config().positionYCap(),
                session.verticalAtCap() ? " CAP" : "",
                raw.pitchDegrees(), session.config().pitchCapDegrees(),
                session.pitchAtCap() ? " CAP" : "");
        boolean firstPerson = minecraft != null
                && minecraft.options.getCameraType() == net.minecraft.client.CameraType.FIRST_PERSON;
        if (compactFooter) {
            String line = !firstPerson ? "First-person view required: press F5"
                    : statusMessage != null && !statusMessage.isEmpty() ? statusMessage
                    : rawLine;
            int color = !firstPerson ? TEXT_WARN
                    : statusMessage != null && !statusMessage.isEmpty() ? statusColor : TEXT_DIM;
            graphics.text(font, fit(font, line, width), x, statusY + 10, color);
            return;
        }
        graphics.text(font, fit(font, rawLine, width), x, statusY + 10, TEXT_DIM);
        String thirdLine;
        if (!firstPerson) {
            thirdLine = "First-person view required for the weapon preview: press F5";
        } else if (statusMessage != null && !statusMessage.isEmpty()) {
            thirdLine = statusMessage;
        } else {
            thirdLine = String.format(Locale.ROOT, "Pose back %.4f  up %.4f  pitch %.2f  |  held: %s  |  %s",
                    scaled.backwardBlocks(), scaled.verticalModelUnits(), scaled.pitchDegrees(),
                    RecoilPreview.instance().heldWeaponDescription(),
                    RecoilPreview.instance().followHeldWeapon() ? "follow held" : "manual");
        }
        int thirdColor = !firstPerson ? TEXT_WARN
                : statusMessage != null && !statusMessage.isEmpty() ? statusColor : TEXT_DIM;
        graphics.text(font, fit(font, thirdLine, width), x, statusY + 20, thirdColor);
    }

    private void drawResizeHandle(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (window == null) {
            return;
        }
        int right = window.right();
        int bottom = window.bottom();
        int color = RecoilPreviewWindowLayout.isInResizeHandle(window, mouseX, mouseY) ? TEXT : TEXT_DIM;
        for (int index = 0; index < 3; index++) {
            int offset = 3 + index * 3;
            graphics.horizontalLine(right - offset - 4, right - 2, bottom - offset, color);
        }
    }

    private void drawHiddenHint(GuiGraphicsExtractor graphics) {
        Font font = getFont();
        String line = "Sustained Recoil Previewer  |  H: show panel  |  Space: test fire  |  Esc: close";
        int width = Math.min(this.width - 12, font.width(line) + 8);
        graphics.fill(4, 4, 4 + width, 26, PANEL_BACKGROUND);
        graphics.outline(4, 4, width, 22, PANEL_BORDER);
        graphics.text(font, fit(font, line, width - 8), 8, 8, TEXT);
        RecoilPreviewSession session = RecoilPreview.instance().session();
        if (session != null) {
            graphics.text(font, fit(font, String.format(Locale.ROOT, "%d shots   %s", session.shotsFired(),
                    session.isFiring() ? "FIRING" : session.isRecovering() ? "RECOVERING" : "SETTLED"),
                    width - 8), 8, 18, TEXT_DIM);
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        boolean editingText = getFocused() instanceof EditBox;
        if (!editingText && event.key() == InputConstants.KEY_H) {
            togglePanel();
            return true;
        }
        if (!editingText && event.key() == InputConstants.KEY_SPACE) {
            toggleTestFire();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void removed() {
        cancelWindowGesture();
        saveWindow();
        RecoilPreview.instance().deactivate();
        super.removed();
    }

    @Override
    public void onClose() {
        cancelWindowGesture();
        saveWindow();
        RecoilPreview.instance().deactivate();
        super.onClose();
    }

    private static String fit(Font font, String text, int maxWidth) {
        if (text == null || font.width(text) <= maxWidth) {
            return text == null ? "" : text;
        }
        String ellipsis = "...";
        int budget = Math.max(0, maxWidth - font.width(ellipsis));
        StringBuilder builder = new StringBuilder();
        for (int index = 0; index < text.length(); index++) {
            String candidate = builder.toString() + text.charAt(index);
            if (font.width(candidate) > budget) {
                break;
            }
            builder.append(text.charAt(index));
        }
        return builder + ellipsis;
    }

    private static double normalise(RecoilPreviewProperty property, double value) {
        double clamped = property.clampToSlider(value);
        double span = property.maximum() - property.minimum();
        return span <= 0.0 ? 0.0 : (clamped - property.minimum()) / span;
    }

    private static double denormalise(RecoilPreviewProperty property, double normalised) {
        double t = Double.isFinite(normalised) ? Math.max(0.0, Math.min(1.0, normalised)) : 0.0;
        return property.minimum() + t * (property.maximum() - property.minimum());
    }

    /** One label, slider and exact numeric field. */
    private final class PropertyRow {

        private final RecoilPreviewProperty property;
        private final ValueSlider slider;
        private final EditBox box;
        private int labelX;
        private int labelY;
        private int labelWidth;
        private boolean syncing;

        private PropertyRow(RecoilPreviewProperty property) {
            this.property = property;
            slider = addRenderableWidget(new ValueSlider(property, this));
            box = addRenderableWidget(new EditBox(getFont(), 0, 0, 54, PROPERTY_ROW_HEIGHT - 2,
                    Component.literal(property.jsonName())));
            box.setMaxLength(20);
            box.setResponder(this::onTextChanged);
        }

        private void applyLayout(int x, int y, int labelWidth, int sliderWidth, int editWidth, int rowHeight) {
            this.labelX = x;
            this.labelY = y + 2;
            this.labelWidth = labelWidth;
            slider.setRectangle(Math.max(20, sliderWidth), Math.max(10, rowHeight - 2),
                    x + labelWidth, y);
            box.setRectangle(Math.max(20, editWidth), Math.max(10, rowHeight - 2),
                    x + labelWidth + sliderWidth + GAP, y);
        }

        private void setVisible(boolean visible) {
            slider.visible = visible;
            box.visible = visible;
        }

        private void syncFromSession() {
            RecoilPreviewSession session = RecoilPreview.instance().session();
            if (session == null) {
                return;
            }
            double value = property.read(session.config());
            syncing = true;
            slider.setFromConfig(value);
            box.setValue(property.format(value));
            syncing = false;
        }

        private void onSliderChanged() {
            if (syncing) {
                return;
            }
            RecoilPreview.instance().set(property, slider.configuredValue());
            syncFromSession();
        }

        private void onTextChanged(String text) {
            if (syncing) {
                return;
            }
            String trimmed = text == null ? "" : text.trim();
            if (trimmed.isEmpty() || trimmed.equals("-") || trimmed.equals(".") || trimmed.equals("-.")) {
                return;
            }
            try {
                double requested = Double.parseDouble(trimmed);
                if (!Double.isFinite(requested)) {
                    return;
                }
                RecoilPreview.instance().set(property, requested);
                RecoilPreviewSession session = RecoilPreview.instance().session();
                if (session != null) {
                    syncing = true;
                    slider.setFromConfig(property.read(session.config()));
                    syncing = false;
                }
            } catch (NumberFormatException ignored) {
                // Partial input while typing is not an error; the last valid value remains active.
            }
        }
    }

    /** A native slider whose handle always represents a bounded, quantised property value. */
    private final class ValueSlider extends AbstractSliderButton {

        private final RecoilPreviewProperty property;
        private final PropertyRow row;
        private boolean syncing;

        private ValueSlider(RecoilPreviewProperty property, PropertyRow row) {
            super(0, 0, 80, PROPERTY_ROW_HEIGHT - 2, Component.literal(property.label()), 0.0);
            this.property = property;
            this.row = row;
            RecoilPreviewSession session = RecoilPreview.instance().session();
            setFromConfig(session == null ? property.minimum() : property.read(session.config()));
        }

        private double configuredValue() {
            return property.quantise(denormalise(property, value));
        }

        private void setFromConfig(double configured) {
            syncing = true;
            value = normalise(property, configured);
            updateMessage();
            syncing = false;
        }

        @Override
        protected void updateMessage() {
            if (property != null) {
                setMessage(Component.literal(property.format(configuredValue())));
            }
        }

        @Override
        protected void applyValue() {
            if (syncing) {
                return;
            }
            value = normalise(property, configuredValue());
            updateMessage();
            row.onSliderChanged();
        }
    }



    /** Selector list of every loaded weapon definition. */
    private final class WeaponList extends ObjectSelectionList<WeaponEntry> {

        private WeaponList(Minecraft minecraft, int width, int height) {
            super(minecraft, width, height, 0, WEAPON_ENTRY_HEIGHT);
            this.centerListVertically = false;
        }

        private void populate() {
            clearEntries();
            int index = 0;
            for (RecoilPreview.Weapon weapon : RecoilPreview.instance().weapons()) {
                addEntry(new WeaponEntry(weapon, index++));
            }
        }

        @Override
        public void setSelected(WeaponEntry entry) {
            super.setSelected(entry);
            if (!initialising && entry != null) {
                selectWeapon(entry.index);
            }
        }

        @Override
        public int getRowWidth() {
            return Math.max(60, this.width - 10);
        }
    }

    /** One clickable weapon row. */
    private final class WeaponEntry extends ObjectSelectionList.Entry<WeaponEntry> {

        private final RecoilPreview.Weapon weapon;
        private final int index;

        private WeaponEntry(RecoilPreview.Weapon weapon, int index) {
            this.weapon = weapon;
            this.index = index;
        }

        @Override
        public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovering,
                                   float partialTick) {
            graphics.text(getFont(), fit(getFont(), weapon.label(), getContentWidth() - 8),
                    getContentX() + 4, getContentY() + 2, hovering ? TEXT : ROW_LABEL);
        }

        @Override
        public Component getNarration() {
            return Component.literal(weapon.label());
        }

        @Override
        public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            if (event.button() == 0) {
                weaponList.setSelected(this);
                return true;
            }
            return false;
        }
    }
}

