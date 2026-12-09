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
 * <p>The window is a native {@link Screen} overlay: themed buttons, sliders, editable fields and a scrolling
 * {@link ObjectSelectionList} provide Minecraft's own hover, focus and click feedback, drawn in the same flat purple
 * chrome as the Display Editor. The first-person weapon itself is still drawn by {@link RecoilPreviewRenderer} behind
 * this window through the real gameplay renderer, so the live motion is never approximated inside the panel.</p>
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
    private static final int SETTINGS_SIZE = 16;
    private static final int SECTION_HEADER = 18;
    private static final long SETTINGS_SAVE_DEBOUNCE_NANOS = 400_000_000L;

    /** A cursor position that is inside no widget, used to suppress hover feedback behind the open dropdown. */
    private static final int HIDDEN_MOUSE = -10000;

    private static final int TEXT = RecoilPreviewTheme.TEXT;
    private static final int TEXT_DIM = RecoilPreviewTheme.TEXT_MUTED;
    private static final int TEXT_GOOD = RecoilPreviewTheme.SUCCESS;
    private static final int TEXT_WARN = RecoilPreviewTheme.WARNING;
    private static final int ROW_LABEL = RecoilPreviewTheme.TEXT_MUTED;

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
    private RecoilPreviewButton settingsButton;
    private RecoilPreviewSettingsMenu settingsMenu;
    private RecoilPreviewSettings.Values settings = RecoilPreviewSettings.Values.fallback();
    private boolean settingsLoaded;
    private long settingsDirtyAtNanos;
    private String displayedHeldId;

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
    private String tooltip = "";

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

        minimizeButton = addRenderableWidget(new RecoilPreviewButton(0, 0, 18, TITLE_BUTTON_HEIGHT,
                minimizeLabel(), button -> toggleMinimized()));
        layoutResetButton = addRenderableWidget(new RecoilPreviewButton(0, 0, 30, TITLE_BUTTON_HEIGHT,
                Component.literal("DEF"), button -> resetLayout()));
        if (!settingsLoaded) {
            settings = RecoilPreviewSettings.load(gameDirectory());
            settingsLoaded = true;
        }
        RecoilPreviewTheme.setOpacities(settings.backgroundAlpha(), settings.elementAlpha(), settings.textAlpha());
        settingsButton = addRenderableWidget(new RecoilPreviewButton(0, 0, SETTINGS_SIZE, SETTINGS_SIZE,
                Component.literal("Settings"), button -> toggleSettings())
                .icon(RecoilPreviewTextures.MENU, RecoilPreviewTextures.MENU_HOVER)
                .selected(() -> settingsMenu != null && settingsMenu.isOpen()));
        RecoilPreviewField[] opacityBoxes = new RecoilPreviewField[4];
        for (int index = 0; index < opacityBoxes.length; index++) {
            opacityBoxes[index] = addWidget(new RecoilPreviewField(getFont(),
                    Component.literal("opacity-" + index)));
        }
        RecoilPreviewButton saveSettings = addWidget(new RecoilPreviewButton(0, 0, 80, CONTROL_HEIGHT,
                Component.literal("Save"), button -> saveSettingsNow()));
        RecoilPreviewButton resetSettings = addWidget(new RecoilPreviewButton(0, 0, 80, CONTROL_HEIGHT,
                Component.literal("Reset to default"), button -> resetSettingsToShipped()));
        RecoilPreviewButton exportSettings = addWidget(new RecoilPreviewButton(0, 0, 80, CONTROL_HEIGHT,
                Component.literal("Save as shipped default"), button -> exportShippedSettings()));
        settingsMenu = new RecoilPreviewSettingsMenu(getFont(), opacityBoxes, saveSettings, resetSettings,
                exportSettings, this::onSettingsLive, this::setFocused);
        settingsMenu.setShowExport(Services.PLATFORM.isDevelopmentEnvironment());
        settingsMenu.setValues(settings);
        settingsMenu.setOpen(false);

        weaponList = new WeaponList(minecraft, 100, 60);
        addRenderableWidget(weaponList);
        populateWeaponList();

        followButton = addRenderableWidget(new RecoilPreviewButton(0, 0, 80, CONTROL_HEIGHT,
                Component.literal("Follow held"), button -> setFollowMode(true))
                .selected(() -> RecoilPreview.instance().followHeldWeapon()));
        manualButton = addRenderableWidget(new RecoilPreviewButton(0, 0, 80, CONTROL_HEIGHT,
                Component.literal("Manual"), button -> setFollowMode(false))
                .selected(() -> !RecoilPreview.instance().followHeldWeapon()));
        hipButton = addRenderableWidget(new RecoilPreviewButton(0, 0, 80, CONTROL_HEIGHT,
                Component.literal("Hip fire"), button -> setAdsMode(false))
                .selected(() -> {
                    RecoilPreviewSession session = RecoilPreview.instance().session();
                    return session != null && !session.adsMode();
                }));
        adsButton = addRenderableWidget(new RecoilPreviewButton(0, 0, 80, CONTROL_HEIGHT,
                Component.literal("ADS"), button -> setAdsMode(true))
                .selected(() -> {
                    RecoilPreviewSession session = RecoilPreview.instance().session();
                    return session != null && session.adsMode();
                }));

        for (RecoilPreviewProperty property : RecoilPreviewProperty.values()) {
            rows.put(property, new PropertyRow(property));
        }

        fireButton = addRenderableWidget(new RecoilPreviewButton(0, 0, 80, CONTROL_HEIGHT,
                Component.literal("Test fire"), button -> toggleTestFire()));
        singleShotButton = addRenderableWidget(new RecoilPreviewButton(0, 0, 80, CONTROL_HEIGHT,
                Component.literal("Single shot"), button -> singleShot()));
        resetButton = addRenderableWidget(new RecoilPreviewButton(0, 0, 80, CONTROL_HEIGHT,
                Component.literal("Reset"), button -> resetSelected()));
        exportButton = addRenderableWidget(new RecoilPreviewButton(0, 0, 80, CONTROL_HEIGHT,
                Component.literal("Export JSON"), button -> exportSelected()));
        hideButton = addRenderableWidget(new RecoilPreviewButton(0, 0, 80, CONTROL_HEIGHT,
                Component.literal("Hide UI"), button -> togglePanel()));
        closeButton = addRenderableWidget(new RecoilPreviewButton(0, 0, 80, CONTROL_HEIGHT,
                Component.literal("Close"), button -> onClose()));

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
            if (settingsMenu != null) {
                settingsMenu.setOpen(false);
            }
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
            listHeight = Math.max(24, contentHeight - (SECTION_HEADER + GAP + CONTROL_HEIGHT + GAP + CONTROL_HEIGHT));
            weaponList.updateSizeAndPosition(leftWidth, listHeight, contentLeft, contentTop + SECTION_HEADER);
            modeY = contentTop + SECTION_HEADER + listHeight + GAP;
            hipY = modeY + CONTROL_HEIGHT + GAP;
            configLabelY = contentTop;
            configRowsY = contentTop + SECTION_HEADER;
            layoutRows(rightX, configRowsY, rightWidth, propertyRowHeight);
        } else if (compactLayout) {
            // No captions in a short window, so the hamburger gets its own strip above the list.
            int headerStrip = SETTINGS_SIZE + GAP;
            listLabelY = -1;
            listHeight = Math.max(24, contentHeight
                    - (headerStrip + CONTROL_HEIGHT + GAP + propertyRows * propertyRowHeight + GAP));
            weaponList.updateSizeAndPosition(contentWidth, listHeight, contentLeft, contentTop + headerStrip);
            modeY = contentTop + headerStrip + listHeight + GAP;
            hipY = modeY;
            configLabelY = -1;
            configRowsY = modeY + CONTROL_HEIGHT + GAP;
            layoutRows(contentLeft, configRowsY, contentWidth, propertyRowHeight);
        } else {
            listLabelY = contentTop;
            int nonList = SECTION_HEADER + GAP + CONTROL_HEIGHT + GAP + CONTROL_HEIGHT + GAP + 4 + SECTION_HEADER
                    + propertyRows * propertyRowHeight;
            listHeight = Math.max(30, contentHeight - nonList);
            weaponList.updateSizeAndPosition(contentWidth, listHeight, contentLeft, contentTop + SECTION_HEADER);
            modeY = contentTop + SECTION_HEADER + listHeight + GAP;
            hipY = modeY + CONTROL_HEIGHT + GAP;
            configLabelY = hipY + CONTROL_HEIGHT + GAP + 4;
            configRowsY = configLabelY + SECTION_HEADER;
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
        if (settingsButton != null) {
            // The hamburger sits at the far right of the caption row, against the panel's inner right edge.
            int headerRowY = listLabelY >= 0 ? listLabelY : contentTop;
            settingsButton.setRectangle(SETTINGS_SIZE, SETTINGS_SIZE, right - PADDING - SETTINGS_SIZE, headerRowY);
        }
        if (settingsMenu != null && settingsButton != null) {
            // Right-aligned with the button, so the dropdown opens towards the panel and never leaves the screen.
            settingsMenu.layout(settingsButton.getX() + settingsButton.getWidth(),
                    settingsButton.getY() + settingsButton.getHeight(), settingsButton.getY(), this.width, this.height);
        }
        applyPanelVisibility();
    }

    private int leftWidthOrContent() {
        return twoColumn ? leftWidth : contentWidth;
    }

    private void layoutRows(int x, int y, int width, int rowHeight) {
        int editWidth = 54;
        int labelWidth = propertyLabelWidth(width, editWidth);
        int sliderWidth = Math.max(50, width - labelWidth - editWidth - 2 * GAP);
        int row = 0;
        for (PropertyRow propertyRow : rows.values()) {
            propertyRow.applyLayout(x, y + row * rowHeight, labelWidth, sliderWidth, editWidth, rowHeight);
            row++;
        }
    }

    /** Widens the label column until the authored names fit, without shrinking the slider below 50px. */
    private int propertyLabelWidth(int rowWidth, int editWidth) {
        Font font = getFont();
        int needed = 90;
        if (font != null) {
            for (RecoilPreviewProperty property : RecoilPreviewProperty.values()) {
                needed = Math.max(needed, font.width(property.label()) + 2);
            }
        }
        int maxLabel = Math.max(70, rowWidth - editWidth - 50 - 2 * GAP);
        return Math.max(70, Math.min(needed, maxLabel));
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
        initialising = true;
        RecoilPreview.Weapon held = RecoilPreview.instance().heldWeapon();
        RecoilPreview.Weapon selected = RecoilPreview.instance().selectedWeapon();
        if (held != null && selected != null && held.itemId().equals(selected.itemId())
                && !weaponList.children().isEmpty()) {
            weaponList.setSelected(weaponList.children().get(0));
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
        return index < 0 || index >= weapons.size() ? "" : weapons.get(index).displayName();
    }

    private void toggleSettings() {
        if (settingsMenu == null || !panelVisible || minimized) {
            return;
        }
        settingsMenu.toggle();
        if (settingsMenu.isOpen() && settingsButton != null) {
            settingsMenu.layout(settingsButton.getX() + settingsButton.getWidth(),
                    settingsButton.getY() + settingsButton.getHeight(), settingsButton.getY(), width, height);
        }
    }

    private void onSettingsLive(RecoilPreviewSettings.Values values) {
        settings = values;
        RecoilPreviewTheme.setOpacities(settings.backgroundAlpha(), settings.elementAlpha(), settings.textAlpha());
        settingsDirtyAtNanos = System.nanoTime();
    }

    private void saveSettingsNow() {
        RecoilPreviewSettings.save(gameDirectory(), settings);
        settingsDirtyAtNanos = 0L;
        setStatus("Previewer settings saved", TEXT_GOOD);
    }

    private void resetSettingsToShipped() {
        settings = RecoilPreviewSettings.shipped();
        if (settingsMenu != null) {
            settingsMenu.setValues(settings);
        }
        RecoilPreviewTheme.setOpacities(settings.backgroundAlpha(), settings.elementAlpha(), settings.textAlpha());
        RecoilPreviewSettings.save(gameDirectory(), settings);
        settingsDirtyAtNanos = 0L;
        setStatus("Previewer settings restored to shipped defaults", TEXT_GOOD);
    }

    private void exportShippedSettings() {
        java.nio.file.Path written = RecoilPreviewSettings.exportShipped(gameDirectory(), settings);
        RecoilPreviewSettings.save(gameDirectory(), settings);
        settingsDirtyAtNanos = 0L;
        setStatus(written == null ? "Could not write shipped previewer defaults"
                : "Shipped previewer defaults written to " + written.getFileName(), TEXT_GOOD);
    }

    private void flushSettings() {
        if (settingsDirtyAtNanos != 0L) {
            RecoilPreviewSettings.save(gameDirectory(), settings);
            settingsDirtyAtNanos = 0L;
        }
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
            followButton.setMessage(Component.literal(compactLayout ? "Follow" : "Follow held"));
            followButton.active = available;
        }
        if (manualButton != null) {
            manualButton.setMessage(Component.literal("Manual"));
            manualButton.active = available;
        }
        if (hipButton != null) {
            hipButton.setMessage(Component.literal(compactLayout ? "Hip" : "Hip fire"));
            hipButton.active = available;
        }
        if (adsButton != null) {
            adsButton.setMessage(Component.literal("ADS"));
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
        RecoilPreview.Weapon held = RecoilPreview.instance().heldWeapon();
        String heldId = held == null ? "" : held.itemId();
        if (!heldId.equals(displayedHeldId)) {
            displayedHeldId = heldId;
            populateWeaponList();
            syncListSelection();
        }
        if (settingsDirtyAtNanos != 0L && now - settingsDirtyAtNanos >= SETTINGS_SAVE_DEBOUNCE_NANOS) {
            RecoilPreviewSettings.save(gameDirectory(), settings);
            settingsDirtyAtNanos = 0L;
        }
        updateButtons();
    }


    private void applyPanelVisibility() {
        boolean content = panelVisible && !minimized;
        setVisible(minimizeButton, panelVisible);
        setVisible(layoutResetButton, panelVisible);
        setVisible(settingsButton, content);
        if (!content && settingsMenu != null) {
            settingsMenu.setOpen(false);
        }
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
        // The dropdown is drawn on top of the window, so while it is open it sees every press first. A press on the
        // panel can never reach the weapon list, the mode toggles or a recoil slider underneath it, and a press outside
        // it closes the panel instead of activating whatever sits behind.
        if (settingsMenu != null && settingsMenu.isOpen()) {
            RecoilPreviewSettingsPanel.Bounds panel = settingsMenu.bounds();
            if (RecoilPreviewSettingsPanel.ownsPress(panel, true, event.x(), event.y())) {
                settingsMenu.mouseClicked(event, doubleClick);
                return true;
            }
            if (RecoilPreviewSettingsPanel.closesOn(panel, true, event.x(), event.y())) {
                settingsMenu.setOpen(false);
            }
            return true;
        }
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT || !panelVisible || window == null) {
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
        if (settingsMenu != null && settingsMenu.mouseDragged(event)) {
            return true;
        }
        if (settingsMenu != null && settingsMenu.isOpen()) {
            // The open dropdown owns every drag, so a slider pull can never move or resize the window behind it.
            return true;
        }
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
        if (settingsMenu != null && settingsMenu.mouseReleased()) {
            return true;
        }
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
        if (settingsMenu != null && settingsMenu.mouseScrolled()) {
            // The dropdown has no scrollable content, but an open dropdown must never scroll the weapon list.
            return true;
        }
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
        tooltip = "";
        // The theme alphas are refreshed every frame, so dragging a slider recolours the panel immediately.
        RecoilPreviewTheme.setOpacities(settings.backgroundAlpha(), settings.elementAlpha(), settings.textAlpha());
        boolean dropdownOpen = settingsMenu != null && settingsMenu.isOpen();
        // While the dropdown covers the window its widgets are drawn by the dropdown itself, so the widgets underneath
        // must not react to the cursor: they are rendered with a position that is inside none of them.
        int widgetMouseX = dropdownOpen ? HIDDEN_MOUSE : mouseX;
        int widgetMouseY = dropdownOpen ? HIDDEN_MOUSE : mouseY;
        if (!panelVisible) {
            drawHiddenHint(graphics);
            return;
        }
        if (window != null) {
            drawFrame(graphics);
        }
        super.extractRenderState(graphics, widgetMouseX, widgetMouseY, partialTick);
        if (window != null) {
            drawWindowText(graphics, widgetMouseX, widgetMouseY, partialTick);
        }
        // Drawn last, so the dropdown sits above every widget it covers.
        if (settingsMenu != null) {
            settingsMenu.extract(graphics, mouseX, mouseY, partialTick);
        }
        if (!tooltip.isBlank() && !dropdownOpen) {
            graphics.text(getFont(), tooltip, mouseX + 8, mouseY - 10, RecoilPreviewTheme.text(RecoilPreviewTheme.TEXT),
                    true);
        }
    }

    private void drawFrame(GuiGraphicsExtractor graphics) {
        RecoilPreviewTheme.panel(graphics, window.x(), window.y(), window.width(), window.height());
        RecoilPreviewTheme.separator(graphics, window.x() + 2, window.y() + RecoilPreviewWindowLayout.TITLE_HEIGHT - 1,
                Math.max(0, window.width() - 2));
    }

    private void drawWindowText(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        tooltip = "";
        Font font = getFont();
        int x = window.x();
        int y = window.y();
        int titleWidth = Math.max(40, window.width() - 72);
        RecoilPreviewTheme.leftMiddle(graphics, font, getTitle().getString(), x + 8, y,
                titleWidth, RecoilPreviewWindowLayout.TITLE_HEIGHT, TEXT);

        if (minimized) {
            return;
        }

        if (listLabelY >= 0) {
            // In a two-column layout the hamburger lives at the far right of the right column's caption row, so only
            // the single-column caption has to make room for it.
            int captionWidth = leftWidthOrContent() - (twoColumn ? 0 : SETTINGS_SIZE + GAP);
            RecoilPreviewTheme.header(graphics, font, "WEAPON / LIVE PREVIEW", contentLeft, listLabelY,
                    Math.max(1, captionWidth));
        }
        int rightColumnX = contentLeft + leftWidth + COLUMN_GAP;
        if (twoColumn) {
            RecoilPreviewTheme.header(graphics, font, "SUSTAINED RECOIL", rightColumnX, configLabelY,
                    Math.max(1, contentWidth - leftWidth - COLUMN_GAP - SETTINGS_SIZE - GAP));
            RecoilPreviewTheme.fillBackground(graphics, contentLeft + leftWidth + COLUMN_GAP / 2, contentTop, 1,
                    Math.max(0, footerTop - GAP - contentTop), RecoilPreviewTheme.DIVIDER);
        } else if (configLabelY >= 0) {
            RecoilPreviewTheme.header(graphics, font, "SUSTAINED RECOIL", contentLeft, configLabelY, contentWidth);
        }

        for (PropertyRow row : rows.values()) {
            String label = RecoilPreviewTheme.trim(font, row.property.label(), Math.max(20, row.labelWidth));
            RecoilPreviewTheme.leftMiddle(graphics, font, row.property.label(), row.labelX, row.labelY,
                    Math.max(20, row.labelWidth), Math.max(8, propertyRowHeight - 2), ROW_LABEL);
            if (!label.equals(row.property.label())
                    && mouseX >= row.labelX && mouseX < row.labelX + row.labelWidth
                    && mouseY >= row.labelY && mouseY < row.labelY + propertyRowHeight) {
                tooltip = row.property.label();
            }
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
        int accent = RecoilPreviewTheme.element(RecoilPreviewTheme.ACCENT_LIGHT);
        if (edge.left()) {
            graphics.fill(x, y + 2, x + thickness, bottom - 2, accent);
        }
        if (edge.right()) {
            graphics.fill(right - thickness, y + 2, right, bottom - 2, accent);
        }
        if (edge.top()) {
            graphics.fill(x + (edge.left() ? length : 2), y, right - (edge.right() ? length : 2),
                    y + thickness, accent);
        }
        if (edge.bottom()) {
            graphics.fill(x + (edge.left() ? length : 2), bottom - thickness,
                    right - (edge.right() ? length : 2), bottom, accent);
        }
    }


    private void drawStatus(GuiGraphicsExtractor graphics, Font font, float partialTick) {
        RecoilPreviewSession session = RecoilPreview.instance().session();
        int x = contentLeft;
        int width = contentWidth;
        if (session == null) {
            graphics.text(font, "No preview selected", x, statusY, RecoilPreviewTheme.text(TEXT_WARN));
            return;
        }
        SustainedRecoilController.Offsets raw = session.rawSample(partialTick);
        SustainedRecoilController.Offsets scaled = session.sample(partialTick);
        String state = session.isFiring() ? "FIRING" : session.isRecovering() ? "RECOVERING" : "SETTLED";
        int stateColor = session.isFiring() ? TEXT_GOOD : session.isRecovering() ? TEXT_WARN : TEXT_DIM;
        graphics.text(font, fit(font, String.format(Locale.ROOT,
                        "Shots %d   state %s   aim %.0f%%   strength %.3f", session.shotsFired(), state,
                        session.easedAimProgress(partialTick) * 100.0, session.effectiveStrength(partialTick)), width),
                x, statusY, RecoilPreviewTheme.text(stateColor));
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
            graphics.text(font, fit(font, line, width), x, statusY + 10, RecoilPreviewTheme.text(color));
            return;
        }
        graphics.text(font, fit(font, rawLine, width), x, statusY + 10, RecoilPreviewTheme.text(TEXT_DIM));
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
        graphics.text(font, fit(font, thirdLine, width), x, statusY + 20, RecoilPreviewTheme.text(thirdColor));
    }

    private void drawResizeHandle(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (window == null) {
            return;
        }
        int right = window.right();
        int bottom = window.bottom();
        int color = RecoilPreviewTheme.element(RecoilPreviewWindowLayout.isInResizeHandle(window, mouseX, mouseY)
                ? RecoilPreviewTheme.ACCENT_LIGHT : RecoilPreviewTheme.ACCENT_DARK);
        for (int index = 0; index < 3; index++) {
            int offset = 3 + index * 3;
            graphics.horizontalLine(right - offset - 4, right - 2, bottom - offset, color);
        }
    }

    private void drawHiddenHint(GuiGraphicsExtractor graphics) {
        Font font = getFont();
        String line = "Sustained Recoil Previewer  |  H: show panel  |  Space: test fire  |  Esc: close";
        int width = Math.min(this.width - 12, font.width(line) + 8);
        RecoilPreviewTheme.panel(graphics, 4, 4, width, 22);
        graphics.text(font, RecoilPreviewTheme.trim(font, line, width - 8), 8, 8, RecoilPreviewTheme.text(TEXT), false);
        RecoilPreviewSession session = RecoilPreview.instance().session();
        if (session != null) {
            graphics.text(font, RecoilPreviewTheme.trim(font, String.format(Locale.ROOT, "%d shots   %s",
                    session.shotsFired(),
                    session.isFiring() ? "FIRING" : session.isRecovering() ? "RECOVERING" : "SETTLED"),
                    width - 8), 8, 18, RecoilPreviewTheme.text(TEXT_DIM), false);
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        // Escape closes the dropdown first; only a second Escape closes the screen.
        if (settingsMenu != null && settingsMenu.isOpen() && event.isEscape()) {
            settingsMenu.setOpen(false);
            clearFocus();
            return true;
        }
        boolean editingText = getFocused() instanceof EditBox
                || (settingsMenu != null && settingsMenu.editingText());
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
        flushSettings();
        RecoilPreview.instance().deactivate();
        super.removed();
    }

    @Override
    public void onClose() {
        cancelWindowGesture();
        saveWindow();
        flushSettings();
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
        private final RecoilPreviewField box;
        private int labelX;
        private int labelY;
        private int labelWidth;
        private boolean syncing;

        private PropertyRow(RecoilPreviewProperty property) {
            this.property = property;
            slider = addRenderableWidget(new ValueSlider(property, this));
            box = addRenderableWidget(new RecoilPreviewField(getFont(), Component.literal(property.jsonName())));
            box.setResponder(this::onTextChanged);
        }

        private void applyLayout(int x, int y, int labelWidth, int sliderWidth, int editWidth, int rowHeight) {
            this.labelX = x;
            this.labelY = y;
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
            setMessage(Component.empty());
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

        @Override
        public void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
            int railH = 3;
            int railY = getY() + Math.max(0, (height - railH) / 2);
            RecoilPreviewTextures.stretch(graphics, RecoilPreviewTextures.SLIDER_TRACK,
                    getX(), railY, getWidth(), railH, RecoilPreviewTheme.elementTint());
            int thumb = getX() + (int) (value * Math.max(0, width - 8));
            if (thumb > getX()) {
                graphics.fill(getX(), railY, thumb + 4, railY + railH, RecoilPreviewTheme.element(RecoilPreviewTheme.ACCENT));
            }
            int thumbSize = Math.min(8, Math.max(6, height));
            RecoilPreviewTextures.stretch(graphics, RecoilPreviewTextures.SLIDER_THUMB,
                    thumb, getY() + Math.max(0, (height - thumbSize) / 2), 8, thumbSize,
                    RecoilPreviewTheme.elementTint());
            handleCursor(graphics);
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
            RecoilPreview.Weapon held = RecoilPreview.instance().heldWeapon();
            if (held == null) {
                addEntry(new WeaponEntry(null, -1));
                return;
            }
            addEntry(new WeaponEntry(held, RecoilPreview.instance().weapons().indexOf(held)));
        }

        @Override
        public void setSelected(WeaponEntry entry) {
            if (entry != null && entry.weapon == null) {
                super.setSelected(null);
                return;
            }
            super.setSelected(entry);
            if (!initialising && entry != null) {
                selectWeapon(entry.index);
            }
        }

        @Override
        public int getRowWidth() {
            return Math.max(60, this.width - 10);
        }

        @Override
        protected void extractListBackground(GuiGraphicsExtractor graphics) {
            RecoilPreviewTheme.fillBackground(graphics, getX(), getY(), getWidth(), getHeight(),
                    RecoilPreviewTheme.PANEL_DEEP);
        }

        @Override
        protected void extractListSeparators(GuiGraphicsExtractor graphics) {
        }

        @Override
        protected void extractSelection(GuiGraphicsExtractor graphics, WeaponEntry entry, int outlineColor) {
            RecoilPreviewTextures.stretch(graphics, RecoilPreviewTextures.LIST_HIGHLIGHT,
                    entry.getX(), entry.getY(), entry.getWidth(), entry.getHeight(),
                    RecoilPreviewTheme.elementTint());
        }

        @Override
        protected void extractScrollbar(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
            if (!scrollable()) {
                return;
            }
            int laneX = scrollBarX() + Math.max(0, scrollbarWidth() - 2);
            RecoilPreviewTheme.fillElement(graphics, laneX, getY(), 2, getHeight(), RecoilPreviewTheme.SCROLL_LANE);
            RecoilPreviewTheme.fillElement(graphics, laneX, scrollBarY(), 2, scrollerHeight(),
                    isOverScrollbar(mouseX, mouseY) ? RecoilPreviewTheme.ACCENT : RecoilPreviewTheme.ACCENT_DARK);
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
            boolean empty = weapon == null;
            boolean chosen = !empty && weaponList.getSelected() == this;
            if (hovering && !chosen && !empty) {
                RecoilPreviewTheme.fillElement(graphics, getContentX(), getContentY(), getContentWidth(), getHeight(),
                        RecoilPreviewTheme.BUTTON_HOVER);
            }
            String name = empty ? "No weapon held" : weapon.displayName();
            RecoilPreviewTheme.leftMiddle(graphics, getFont(), name, getContentX() + 4, getContentY(),
                    Math.max(8, getContentWidth() - 8), getHeight(),
                    empty ? RecoilPreviewTheme.TEXT_FAINT
                            : hovering || chosen ? RecoilPreviewTheme.TEXT : RecoilPreviewTheme.TEXT_MUTED);
        }

        @Override
        public Component getNarration() {
            return Component.literal(weapon == null ? "No weapon held" : weapon.displayName());
        }

        @Override
        public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            if (event.button() == 0 && weapon != null) {
                weaponList.setSelected(this);
                return true;
            }
            return false;
        }
    }
}

