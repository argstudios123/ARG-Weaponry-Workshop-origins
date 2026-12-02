package com.arg_studios.arg_weaponry.client.hud.editor;

import com.arg_studios.arg_weaponry.ArgWeaponry;
import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.client.hud.HudFontRasterization;
import com.arg_studios.arg_weaponry.client.hud.HudRotationGeometry;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfigs;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudData;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudDigitalFont;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudFontFilters;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudHdFonts;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudLayout;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudRenderer;
import com.arg_studios.arg_weaponry.client.hud.editor.WeaponHudDocument.Target;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.platform.Services;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * The in-game Ammo HUD Editor.
 *
 * <h2>What it is</h2>
 * <p>A focused editor for the weapon ammo HUD documents the game already draws. It edits the existing JSON schema only:
 * {@link WeaponHudDocument} patches the loaded source, so unknown properties, weapon-level {@code alpha_layer_texture}
 * overrides and the reserve-only rule are never touched. No heat UI, weapon animation, recoil or gameplay code is involved.</p>
 *
 * <h2>Preview</h2>
 * <p>The preview is a dedicated 2D simulated Minecraft screen, following the reference PB Extra Features editor: a dark
 * canvas, alignment grid, centre guides and a nine-slot hotbar, with the HUD laid out by {@link WeaponHudLayout}. No world
 * frame, terrain, sky, player hand, weapon model or entity is captured or rendered. Zoom only changes the preview transform;
 * it never changes a saved coordinate.</p>
 *
 * <h2>Interaction</h2>
 * <p>Every clickable control is a real {@link WeaponHudEditorButton} widget (a subclass of {@code AbstractWidget}), and the
 * tab strip, preview and scroll lane use the same {@link WeaponHudEditorLayout} rectangles the widgets are placed with. A
 * visible control therefore cannot have a stale hitbox. Text fields are vanilla {@link EditBox}es, hidden when their row is
 * scrolled out of view. The properties list scrolls independently of the fixed canvas, tabs and footer.</p>
 *
 * <h2>Direct manipulation</h2>
 * <p>Elements are selected by clicking them in the preview and moved by dragging, by the arrow keys, or by scrolling over
 * their numeric rows. The wheel zooms around the cursor, the rebindable pan binding (middle mouse by default) moves the
 * canvas, and Ctrl or Shift turns the wheel into opacity and size steps. The inspector carries its own UI scale, stored in
 * {@code config/arg_weaponry_hud_editor.json}, which never affects the preview canvas or its zoom.</p>
 */
public final class WeaponHudEditorScreen extends Screen {

    /** The two top-level tabs of the properties panel. */
    private enum Tab {
        AMMO("Ammo UI"),
        HEAT("Heat UI");

        private final String title;

        Tab(String title) {
            this.title = title;
        }
    }

    /** The modal currently on screen, if any. */
    private enum Dialog {
        NONE, CREATE, OPEN, EXPORT, EXPORT_PACK, OVERWRITE, DISCARD, COLOR, FONT, TEXTURE, EXCLUSIONS
    }

    /** Where an export is going. */
    private enum ExportKind {
        PACK, CUSTOM
    }

    /** The kinds of rows the property list can contain. */
    private enum RowKind {
        HEADER, INFO, TEXT, NUMBER, COLOR, SLIDER, STEPPER, TOGGLE, CYCLE, ACTION, COMPACT_ACTION, LIST
    }


    private record SliderSpec(double minimum, double maximum, double step) {
    }

    private record Row(String label, String help, RowKind kind, Supplier<String> value, Consumer<String> setter,
                       Runnable toggle, Runnable cycle, Runnable action, BooleanSupplier selected,
                       double step, IntSupplier color, SliderSpec slider) {

        static Row header(String label) {
            return new Row(label, "", RowKind.HEADER, () -> "", null, null, null, null, () -> false, 0.0, null, null);
        }

        static Row info(String label, Supplier<String> value) {
            return new Row(label, "", RowKind.INFO, value, null, null, null, null, () -> false, 0.0, null, null);
        }

        static Row info(String label, String value) {
            return new Row(label, "", RowKind.INFO, () -> value, null, null, null, null, () -> false, 0.0, null, null);
        }

        static Row info(String label, String help, Supplier<String> value) {
            return new Row(label, help, RowKind.INFO, value, null, null, null, null, () -> false, 0.0, null, null);
        }

        static Row text(String label, Supplier<String> value, Consumer<String> setter) {
            return new Row(label, "", RowKind.TEXT, value, setter, null, null, null, () -> false, 0.0, null, null);
        }

        static Row number(String label, Supplier<String> value, Consumer<String> setter) {
            return new Row(label, "", RowKind.NUMBER, value, setter, null, null, null, () -> false, 1.0, null, null);
        }

        static Row number(String label, Supplier<String> value, Consumer<String> setter, double step) {
            return new Row(label, "", RowKind.NUMBER, value, setter, null, null, null, () -> false, step, null, null);
        }

        static Row color(String label, Supplier<String> value, IntSupplier color, Consumer<String> setter) {
            return new Row(label, "", RowKind.COLOR, value, setter, null, null, null, () -> false, 0.0, color, null);
        }

        static Row slider(String label, Supplier<String> value, Consumer<String> setter, double minimum,
                          double maximum, double step) {
            return new Row(label, "", RowKind.SLIDER, value, setter, null, null, null, () -> false, 0.0, null,
                    new SliderSpec(minimum, maximum, step));
        }

        /**
         * A numeric row edited with a pair of arrow buttons.
         *
         * <p>The arrows are separate increase and decrease controls, the value is drawn between them, and the wheel keeps
         * working over the row because the bounds live in the same {@link SliderSpec} the sliders use.</p>
         */
        static Row stepper(String label, Supplier<String> value, Consumer<String> setter, double minimum,
                           double maximum, double step) {
            return new Row(label, "", RowKind.STEPPER, value, setter, null, null, null, () -> false, step, null,
                    new SliderSpec(minimum, maximum, step));
        }

        static Row toggle(String label, Supplier<String> value, Runnable toggle) {
            return new Row(label, "", RowKind.TOGGLE, value, null, toggle, null, null, () -> false, 0.0, null, null);
        }

        static Row cycle(String label, Supplier<String> value, Runnable cycle) {
            return new Row(label, "", RowKind.CYCLE, value, null, null, cycle, null, () -> false, 0.0, null, null);
        }

        static Row action(String label, String help, Supplier<String> value, Runnable action) {
            return new Row(label, help, RowKind.ACTION, value, null, null, null, action, () -> false, 0.0, null, null);
        }

        /**
         * A row whose only control is a compact action button with a short status value drawn beside it.
         *
         * <p>Used for the global exclusion selector: the label stays on the left, the summary remains visible next to
         * the Edit button, and the rest of the row is not consumed by a full-width button.</p>
         */
        static Row compactAction(String label, String summary, Runnable action) {
            return new Row(label, summary, RowKind.COMPACT_ACTION, () -> "Edit", null, null, null, action,
                    () -> false, 0.0, null, null);
        }

        static Row list(String label, String help, Runnable action, BooleanSupplier selected) {
            return new Row(label, help, RowKind.LIST, () -> "", null, null, null, action, selected, 0.0, null, null);
        }
    }

    private static final int ROW_HEIGHT = 20;
    private static final int HEADER_HEIGHT = 18;
    private static final int ROW_GAP = 1;

    private final Target[] targets = Target.values();
    private WeaponHudDocument document;
    private WeaponHudEditorLayout layout;

    private Tab tab = Tab.AMMO;
    private Target selected = Target.AMMO_COUNTER;
    private Dialog dialog = Dialog.NONE;
    private ExportKind exportKind = ExportKind.CUSTOM;

    private List<WeaponHudCatalog.Entry> openEntries = List.of();
    private List<ContentPack> packs = List.of();
    private final List<Row> rows = new ArrayList<>();
    private final List<WeaponHudEditorField> rowBoxes = new ArrayList<>();
    private final List<WeaponHudEditorButton> rowButtons = new ArrayList<>();
    private final List<WeaponHudEditorSlider> rowSliders = new ArrayList<>();
    private final List<WeaponHudEditorButton> dialogButtons = new ArrayList<>();
    private final List<WeaponHudEditorButton> dialogRows = new ArrayList<>();
    private final List<WeaponHudEditorField> dialogFields = new ArrayList<>();

    private WeaponHudEditorButton[] tabButtons = new WeaponHudEditorButton[0];
    private WeaponHudEditorButton saveButton;
    private WeaponHudEditorButton resetButton;
    private WeaponHudEditorButton cancelButton;
    private WeaponHudEditorButton zoomOutButton;
    private WeaponHudEditorButton zoomInButton;
    private WeaponHudEditorButton zoomResetButton;
    private WeaponHudEditorButton gridButton;
    private WeaponHudEditorField promptBox;
    private WeaponHudEditorField exportNameBox;

    private double zoom = WeaponHudEditorGeometry.DEFAULT_ZOOM;
    private double scroll;
    private double dialogScroll;

    /** The working set of the exclusion selector, and the snapshot Cancel restores. */
    private final Set<String> exclusionDraft = new LinkedHashSet<>();
    private Set<String> exclusionOriginal = Set.of();
    private boolean showGrid = true;
    private boolean previewReloading;
    private boolean previewLowAmmo = true;
    private boolean previewAmmoEmpty;
    private boolean previewAiming;
    private String status = "Choose a HUD to edit, or create a new one";
    private boolean statusError;
    private String lastExport = "";
    private int exportPackIndex = -1;
    private String pendingFileName = "";
    private Path pendingOverwrite;
    private Runnable pendingAction;
    private Runnable overwriteAction;
    private Runnable renameAction;
    private boolean settingFields;
    private boolean dragging;
    private boolean draggingScroll;
    private double dragX;
    private double dragY;
    /** The document position of the element, and the cursor, when its drag started. */
    private double dragDocumentX;
    private double dragDocumentY;
    private double dragMouseX;
    private double dragMouseY;
    private double scrollGrabOffset;

    /** The inspector's independent UI scale. It never changes the preview canvas or its zoom. */
    private double uiScale = WeaponHudEditorSettings.DEFAULT_UI_SCALE;

    /** The compact inspector-scale slider the toolbar's UI button opens. */
    private boolean uiScaleOpen;
    private boolean uiScaleDragging;

    /** Whether the preview is in alpha-overlay editing mode: everything else is dimmed and the overlay is manipulated. */
    private boolean overlayEditing;
    private boolean overlayDragging;
    private double overlayDragStartX;
    private double overlayDragStartY;
    private double overlayDragMouseX;
    private double overlayDragMouseY;

    /** The edge handle currently being dragged, if any. */
    private WeaponHudEditorHandles.Drag handleDrag;

    /** The rotation gizmo drag in progress, if any. */
    private RotationGizmoDrag rotationDrag;

    /** One gizmo drag: which block, which axis, and the rotation it started from. */
    private record RotationGizmoDrag(boolean global, int axis, double startMouseX, double startMouseY,
                                     WeaponHudConfig.Rotation start) {
    }

    /** The overlay edge/corner resize in progress, if any. */
    private WeaponHudEditorHandles.OverlayResizeDrag overlayResizeDrag;

    /** Which texture the browser dialog is editing. */
    private enum TextureTarget {
        BACKGROUND, OVERLAY
    }

    /** The texture browser: the texture it edits, the listed entries and the drop-folder candidates. */
    private TextureTarget textureTarget = TextureTarget.BACKGROUND;
    private List<WeaponHudTextureCatalog.Entry> textureEntries = List.of();
    private List<Path> textureFiles = List.of();
    private String textureSelected = "";

    /** Preview panning offset in screen pixels, applied on top of the centred canvas. */
    private double panX;
    private double panY;
    private boolean panning;

    /** The pack namespace the Create dialog uses for the generated {@code hud_id}. */
    private String pendingNamespace = Constants.MOD_ID;

    /** The namespace field of the Create dialog. */
    private WeaponHudEditorField namespaceBox;

    /** Cycles the inspector's independent UI scale. */
    private WeaponHudEditorButton uiScaleButton;

    /** Colour picker state: HSV plus alpha, and the row whose colour is being edited. */
    private double pickerHue;
    private double pickerSaturation = 1.0;
    private double pickerValue = 1.0;
    private int pickerAlpha = 255;
    private Consumer<Integer> colorApplier;
    private String colorLabel = "";
    private WeaponHudEditorField colorHexBox;
    private boolean updatingColorField;
    private int colorDrag;
    /** The fonts the font dialog currently lists. */
    private List<WeaponHudFontCatalog.Entry> fonts = List.of();

    /** The importable font files and the one the creator selected. */
    private List<WeaponHudFontCatalog.Candidate> fontCandidates = List.of();
    private Path selectedFontFile;

    /** The font dialog's search field. */
    private WeaponHudEditorField fontSearchBox;

    /** The font being previewed (never written to the document until Apply), and its advanced panel. */
    private String fontPreviewId = "";
    private boolean fontAdvancedOpen;
    private WeaponHudFontCatalog.Rasterization fontRasterization = WeaponHudFontCatalog.Rasterization.DEFAULTS;
    private Path fontSettingFile;
    /** The custom font the Font row re-applies when switching back from the game's own font. */
    private String lastCustomFontId = "";
    private WeaponHudEditorField fontSizeBox;
    private WeaponHudEditorField fontOversampleBox;
    private WeaponHudEditorField fontShiftXBox;
    private WeaponHudEditorField fontShiftYBox;

    /** The cached import destination, so the dialog's preview never touches the disk per frame. */
    private String fontDestination = "no writable content pack";
    private String fontNamespace = "";
    private String selectedFontIdentifier = "";
    private int colorRowIndex = -1;
    private int pickerOriginal;

    /** @param document the document to edit, or {@code null} to show the create/open start state */
    public WeaponHudEditorScreen(WeaponHudDocument document) {
        super(Component.literal("Ammo HUD Editor"));
        this.document = document;
        if (document != null) {
            this.status = document.unsaved()
                    ? "New HUD - export when ready"
                    : "Editing " + document.file().getFileName();
        }
    }

    // --- setup -----------------------------------------------------------------------------------------------------

    @Override
    protected void init() {
        clearWidgets();
        rowBoxes.clear();
        rowButtons.clear();
        dialogButtons.clear();
        dialogRows.clear();
        dialogFields.clear();
        uiScale = WeaponHudEditorSettings.loadUiScale(gameDirectory());
        layout = new WeaponHudEditorLayout(width, height, uiScale);
        packs = ArgWeaponry.contentPacks();

        tabButtons = new WeaponHudEditorButton[Tab.values().length];
        for (Tab value : Tab.values()) {
            Tab target = value;
            tabButtons[value.ordinal()] = addRenderableWidget(new WeaponHudEditorButton(font, 0, 0, 40,
                    WeaponHudEditorLayout.TAB_HEIGHT, () -> target.title, () -> selectTab(target),
                    WeaponHudEditorButton.Style.SECONDARY, false, () -> tab == target, () -> true));
        }

        saveButton = addRenderableWidget(button("Save", this::save,
                WeaponHudEditorButton.Style.PRIMARY, () -> document != null && tab == Tab.AMMO,
                () -> false));
        resetButton = addRenderableWidget(button("Reset", this::reset,
                WeaponHudEditorButton.Style.SECONDARY, () -> document != null && tab == Tab.AMMO,
                () -> false));
        cancelButton = addRenderableWidget(button("Cancel", this::requestCancel,
                WeaponHudEditorButton.Style.GHOST, () -> true, () -> false));

        zoomOutButton = addRenderableWidget(button("-", () -> setZoom(zoom / 1.15),
                WeaponHudEditorButton.Style.GHOST, () -> true, () -> false));
        zoomInButton = addRenderableWidget(button("+", () -> setZoom(zoom * 1.15),
                WeaponHudEditorButton.Style.GHOST, () -> true, () -> false));
        zoomResetButton = addRenderableWidget(button("Fit", this::fitPreview,
                WeaponHudEditorButton.Style.GHOST, () -> true, () -> false));
        gridButton = addRenderableWidget(button("Grid", () -> {
            showGrid = !showGrid;
            status(showGrid ? "Alignment grid shown" : "Alignment grid hidden", false);
        }, WeaponHudEditorButton.Style.GHOST, () -> true, () -> showGrid));
        uiScaleButton = addRenderableWidget(new WeaponHudEditorButton(font, 0, 0, 40, 16,
                () -> String.format(Locale.ROOT, "UI %d%%", Math.round(uiScale * 100.0)), this::toggleUiScaleSlider,
                WeaponHudEditorButton.Style.GHOST, false, () -> uiScaleOpen, () -> true));
        rebuildRows();
        if (dialog != Dialog.NONE) {
            buildDialogWidgets();
        }
        positionWidgets();
    }

    private WeaponHudEditorButton button(String label, Runnable action, WeaponHudEditorButton.Style style,
                                         BooleanSupplier enabled, BooleanSupplier selected) {
        return new WeaponHudEditorButton(font, 0, 0, 40, 18, () -> label, action, style, false, selected, enabled);
    }

    private void selectTab(Tab value) {
        if (tab == value) {
            return;
        }
        tab = value;
        scroll = 0.0;
        rebuildRows();
        positionWidgets();
        if (value == Tab.HEAT) {
            status("Heat UI configuration is not available in ARG Weaponry Workshop Origins yet", false);
        } else {
            status("Ammo UI properties", false);
        }
    }

    private void setZoom(double value) {
        if (layout == null) {
            zoom = WeaponHudEditorGeometry.clampZoom(value);
            return;
        }
        WeaponHudEditorLayout.Rect viewport = layout.previewViewport();
        zoomAt(value, viewport.x() + viewport.width() / 2.0, viewport.y() + viewport.height() / 2.0);
    }

    /**
     * Zooms while keeping the document point under the cursor fixed, and records the pan that achieves it.
     *
     * @param requested the requested zoom
     * @param mouseX    the cursor x in screen pixels
     * @param mouseY    the cursor y in screen pixels
     */
    private void zoomAt(double requested, double mouseX, double mouseY) {
        double target = WeaponHudEditorGeometry.clampZoom(requested);
        if (layout == null) {
            zoom = target;
            return;
        }
        if (Math.abs(target - zoom) < 1.0E-9) {
            return;
        }
        PreviewTransform before = previewTransform();
        double documentX = (mouseX - before.originX()) / before.scale();
        double documentY = (mouseY - before.originY()) / before.scale();
        PreviewTransform after = baseTransform(target);
        panX = mouseX - documentX * after.scale() - after.originX();
        panY = mouseY - documentY * after.scale() - after.originY();
        zoom = target;
        clampPan();
        status(String.format(Locale.ROOT, "Preview zoom %.0f%%", zoom * 100.0), false);
    }

    /** Returns the preview to the fitted, unzoomed, unpanned view. */
    private void fitPreview() {
        zoom = WeaponHudEditorGeometry.DEFAULT_ZOOM;
        panX = 0.0;
        panY = 0.0;
        status("Preview fitted", false);
    }

    /** Keeps at least a strip of the canvas inside the viewport however far the creator pans. */
    private void clampPan() {
        if (layout == null) {
            panX = 0.0;
            panY = 0.0;
            return;
        }
        WeaponHudEditorLayout.Rect viewport = layout.previewViewport();
        PreviewTransform base = baseTransform();
        double contentWidth = base.virtualWidth() * base.scale();
        double contentHeight = base.virtualHeight() * base.scale();
        double keep = 40.0;
        double minX = viewport.x() + keep - (base.originX() + contentWidth);
        double maxX = viewport.right() - keep - base.originX();
        double minY = viewport.y() + keep - (base.originY() + contentHeight);
        double maxY = viewport.bottom() - keep - base.originY();
        panX = maxX < minX ? 0.0 : Math.max(minX, Math.min(maxX, panX));
        panY = maxY < minY ? 0.0 : Math.max(minY, Math.min(maxY, panY));
    }

    /** Opens or closes the compact inspector-scale slider. */
    private void toggleUiScaleSlider() {
        uiScaleOpen = !uiScaleOpen;
        uiScaleDragging = false;
    }

    /**
     * Changes the inspector's own scale and persists it. The preview canvas, its fit and its zoom are untouched.
     *
     * @param value the requested scale, clamped to the supported range
     */
    private void setUiScale(double value) {
        setUiScale(value, true);
    }

    /**
     * @param value   the requested scale, clamped to the supported range
     * @param persist whether to write the settings file; a slider drag persists once, on release
     */
    private void setUiScale(double value, boolean persist) {
        double clamped = Math.max(WeaponHudEditorLayout.MIN_PANEL_SCALE,
                Math.min(WeaponHudEditorLayout.MAX_PANEL_SCALE, value));
        if (persist) {
            WeaponHudEditorSettings.saveUiScale(gameDirectory(), clamped);
        }
        if (Math.abs(clamped - uiScale) < 1.0E-6) {
            return;
        }
        uiScale = clamped;
        layout = new WeaponHudEditorLayout(width, height, uiScale);
        clampPan();
        positionWidgets();
        if (persist) {
            status(String.format(Locale.ROOT, "Panel UI scale %.0f%%", uiScale * 100.0), false);
        }
    }

    /** @return the compact inspector-scale popup, kept inside the preview column */
    private WeaponHudEditorLayout.Rect scalePopup() {
        WeaponHudEditorLayout.Rect controls = layout.zoomControls();
        int width = Math.min(184, Math.max(120, layout.previewPanel().width() - WeaponHudEditorLayout.MARGIN * 2));
        int height = 50;
        int x = Math.max(WeaponHudEditorLayout.MARGIN, controls.right() - width);
        int y = controls.y() + 20;
        if (y + height > layout.previewPanel().bottom() - WeaponHudEditorLayout.MARGIN) {
            y = Math.max(WeaponHudEditorLayout.MARGIN,
                    layout.previewPanel().bottom() - height - WeaponHudEditorLayout.MARGIN);
        }
        return new WeaponHudEditorLayout.Rect(x, y, width, height);
    }

    private WeaponHudEditorLayout.Rect scaleSliderTrack() {
        WeaponHudEditorLayout.Rect popup = scalePopup();
        return new WeaponHudEditorLayout.Rect(popup.x() + 12, popup.y() + 27, Math.max(24, popup.width() - 24), 6);
    }

    private WeaponHudEditorLayout.Rect scaleSliderHandle() {
        WeaponHudEditorLayout.Rect track = scaleSliderTrack();
        double t = (uiScale - WeaponHudEditorLayout.MIN_PANEL_SCALE)
                / (WeaponHudEditorLayout.MAX_PANEL_SCALE - WeaponHudEditorLayout.MIN_PANEL_SCALE);
        int x = track.x() + (int) Math.round(t * track.width());
        return new WeaponHudEditorLayout.Rect(x - 3, track.y() - 4, 6, track.height() + 8);
    }

    /** @param mouseX the cursor x; converts the slider position into a continuous scale */
    private void applyScaleFromMouse(double mouseX) {
        WeaponHudEditorLayout.Rect track = scaleSliderTrack();
        double t = (mouseX - track.x()) / Math.max(1.0, track.width());
        t = Math.max(0.0, Math.min(1.0, t));
        setUiScale(WeaponHudEditorLayout.MIN_PANEL_SCALE
                + t * (WeaponHudEditorLayout.MAX_PANEL_SCALE - WeaponHudEditorLayout.MIN_PANEL_SCALE), false);
    }

    /** Draws the compact scale slider: label, live percentage, track and handle. */
    private void drawUiScaleSlider(GuiGraphicsExtractor graphics) {
        WeaponHudEditorLayout.Rect popup = scalePopup();
        WeaponHudEditorTheme.subPanel(graphics, popup.x(), popup.y(), popup.width(), popup.height());
        graphics.text(font, "Panel UI scale", popup.x() + 12, popup.y() + 7,
                WeaponHudEditorTheme.TEXT_MUTED, false);
        String percent = String.format(Locale.ROOT, "%.0f%%", uiScale * 100.0);
        graphics.text(font, percent, popup.right() - 12 - font.width(percent), popup.y() + 7,
                WeaponHudEditorTheme.ACCENT_LIGHT, true);
        WeaponHudEditorLayout.Rect track = scaleSliderTrack();
        graphics.fill(track.x(), track.y(), track.right(), track.bottom(), 0x88231233);
        graphics.outline(track.x() - 1, track.y() - 1, track.width() + 2, track.height() + 2,
                WeaponHudEditorTheme.BORDER);
        WeaponHudEditorLayout.Rect handle = scaleSliderHandle();
        graphics.fill(track.x(), track.y() + 2, handle.x(), track.bottom() - 2, WeaponHudEditorTheme.ACCENT);
        graphics.fill(handle.x(), handle.y(), handle.right(), handle.bottom(), WeaponHudEditorTheme.ACCENT_LIGHT);
        graphics.text(font, "Preview zoom stays separate", popup.x() + 12, popup.y() + 38,
                WeaponHudEditorTheme.TEXT_FAINT, false);
    }

    /** @param value a default-scale measurement @return the same measurement at the inspector's own UI scale */
    private int scaled(int value) {
        return layout == null ? value : layout.scale(value);
    }

    /** @return the scale the inspector's own text is drawn at */
    private float panelScale() {
        return (float) uiScale;
    }

    /** @return one line of inspector text, at the inspector's UI scale */
    private int panelLineHeight() {
        return Math.max(8, Math.round(8.0F * panelScale()));
    }

    /** Draws inspector text scaled around its own anchor, so labels, values and status lines grow with the panel. */
    private void panelText(GuiGraphicsExtractor graphics, String value, int x, int y, int color, boolean shadow) {
        float scale = panelScale();
        if (Math.abs(scale - 1.0F) < 1.0E-4F) {
            graphics.text(font, value, x, y, color, shadow);
            return;
        }
        graphics.pose().pushMatrix();
        graphics.pose().translate((float) x, (float) y);
        graphics.pose().scale(scale, scale);
        graphics.text(font, value, 0, 0, color, shadow);
        graphics.pose().popMatrix();
    }

    /** @return the value trimmed to a screen-space width, measured in the scaled glyph space */
    private String panelTrim(String value, int width) {
        return WeaponHudEditorTheme.trim(font, value, Math.max(4, Math.round(width / panelScale())));
    }

    // --- property rows ---------------------------------------------------------------------------------------------

    private void rebuildRows() {
        // Row fields are about to be replaced, so a stale focus would keep sending keystrokes to a dead widget.
        if (getFocused() instanceof WeaponHudEditorField) {
            setFocused(null);
        }
        // Overlay editing only makes sense while the open document has an overlay; opening another HUD leaves the mode off.
        if (document == null || document.config().alphaOverlay() == null) {
            overlayEditing = false;
            overlayDragging = false;
        }
        for (WeaponHudEditorButton button : rowButtons) {
            removeWidget(button);
        }
        for (EditBox box : rowBoxes) {
            removeWidget(box);
        }
        for (WeaponHudEditorSlider slider : rowSliders) {
            removeWidget(slider);
        }
        rowButtons.clear();
        rowBoxes.clear();
        rowSliders.clear();
        rows.clear();

        if (tab == Tab.HEAT) {
            rows.add(Row.header("HEAT UI"));
            rows.add(Row.info("Status", "Not available yet"));
            rows.add(Row.info("Reason", "ARG needs its own Heat UI schema before this tab can edit anything."));
            createRowWidgets();
            return;
        }

        if (document == null) {
            rows.add(Row.header("CONFIGURATION"));
            rows.add(Row.action("New HUD", "Start from the documented defaults; no weapon is needed.",
                    () -> "Create", this::openCreateDialog));
            rows.add(Row.action("Open HUD", "Every HUD in the content packs and the custom folder.",
                    () -> "Open HUD", this::openOpenDialog));
            rows.add(Row.info("Export", "Custom / pack"));
            createRowWidgets();
            return;
        }

        buildConfigRows();
        buildLayoutRows();
        buildElementRows();
        buildPreviewRows();
        createRowWidgets();
    }

    private void buildPreviewRows() {
        rows.add(Row.header("PREVIEW"));
        rows.add(Row.toggle("Reloading notice", () -> previewReloading ? "ON" : "OFF", () -> {
            previewReloading = !previewReloading;
            rebuildRows();
            positionWidgets();
        }));
        rows.add(Row.toggle("Low ammo notice", () -> previewLowAmmo ? "ON" : "OFF", () -> {
            previewLowAmmo = !previewLowAmmo;
            rebuildRows();
            positionWidgets();
        }));
        rows.add(Row.toggle("Empty magazine", () -> previewAmmoEmpty ? "ON" : "OFF", () -> {
            previewAmmoEmpty = !previewAmmoEmpty;
            rebuildRows();
            positionWidgets();
        }));
        rows.add(Row.toggle("Aiming preview", () -> previewAiming ? "ON" : "OFF", () -> {
            previewAiming = !previewAiming;
            rebuildRows();
            positionWidgets();
        }));
        rows.add(Row.action("Zoom", "Wheel over the canvas zooms too; saved coordinates are unaffected.",
                () -> String.format(Locale.ROOT, "%.0f%%", zoom * 100.0), () -> setZoom(1.0)));
    }

    private void buildConfigRows() {
        WeaponHudConfig config = document.config();
        rows.add(Row.header("CONFIGURATION"));
        rows.add(Row.text("HUD name", () -> config.name() == null ? "" : config.name(),
                value -> document.setName(value)));
        rows.add(Row.text("HUD ID", () -> config.id() == null ? "" : config.id().toString(), this::setIdText));
        rows.add(Row.action("New HUD", "Start from the documented defaults; the current document stays on disk.",
                () -> "Create", this::openCreateDialog));
        rows.add(Row.action("Open HUD", "Every HUD in the content packs and the custom folder.",
                () -> "Open", this::openOpenDialog));
        rows.add(Row.action("Export HUD", "Custom folder or an existing content pack.",
                () -> "Export", this::openExportDialog));
        rows.add(Row.toggle("Enabled", () -> config.enabled() ? "ON" : "OFF", () -> {
            document.setEnabled(!document.config().enabled());
            rebuildRows();
            positionWidgets();
        }));
        rows.add(Row.info("Source", () -> document.unsaved() ? "Not exported yet"
                : document.custom() ? "Custom folder" : document.packId()));
        rows.add(Row.info("File", () -> document.file() == null ? "No file yet" : document.file().getFileName().toString()));
        rows.add(Row.info("Changes", () -> document.dirty() ? "Unsaved" : "Saved"));
        if (!document.unsaved()) {
            rows.add(Row.action("Reload file", "Discard edits and re-read the document from disk.",
                    () -> "Reload", this::reloadFile));
        }
    }

    private void buildLayoutRows() {
        WeaponHudConfig config = document.config();
        rows.add(Row.header("LAYOUT"));
        rows.add(Row.cycle("HUD location", () -> config.location().key(), this::cycleLocation));
        rows.add(Row.number("Width", () -> Integer.toString(config.width()),
                value -> parseInt(value, 1, WeaponHudConfig.MAX_DIMENSION,
                        number -> document.setSize(number, document.config().height()))));
        rows.add(Row.number("Height", () -> Integer.toString(config.height()),
                value -> parseInt(value, 1, WeaponHudConfig.MAX_DIMENSION,
                        number -> document.setSize(document.config().width(), number))));
        rows.add(Row.stepper("Padding X", () -> Integer.toString(document.config().paddingX()),
                value -> parseInt(value, 0, 4096, number -> document.setPadding(number, document.config().paddingY())),
                0.0, 4096.0, 1.0));
        rows.add(Row.stepper("Padding Y", () -> Integer.toString(document.config().paddingY()),
                value -> parseInt(value, 0, 4096, number -> document.setPadding(document.config().paddingX(), number)),
                0.0, 4096.0, 1.0));
        rows.add(Row.slider("Inertia", () -> trimNumber(document.config().inertia()),
                value -> parseDouble(value, 0.0, 10.0, document::setInertia), 0.0, 10.0, 0.05));
        rotationRows(true);
        rows.add(Row.action("Background", "Browse, drop or import a PNG; it draws behind every element.",
                () -> config.background() == null ? "None" : config.background().authored(),
                () -> openTextureDialog(TextureTarget.BACKGROUND)));
        rows.add(Row.action("Clear background", "Draw the HUD without a background texture.",
                () -> "Clear", () -> {
                    document.setBackground(null);
                    rebuildRows();
                    positionScrolledWidgets();
                }));
        rows.add(Row.header("ALPHA OVERLAY"));
        rows.add(Row.action("Overlay texture", "Browse, drop or import a PNG; it draws over the background.",
                () -> document.config().alphaLayer() == null ? "None"
                        : document.config().alphaLayer().authored(),
                () -> openTextureDialog(TextureTarget.OVERLAY)));
        if (document.config().alphaOverlay() == null) {
            rows.add(Row.action("Enable overlay block", "Creates alpha_overlay from the current texture and the HUD's "
                    + "size. Nothing is written until the document is saved.", () -> "Add", this::enableAlphaOverlay));
        } else {
            rows.add(Row.number("Overlay X", () -> Integer.toString(document.config().alphaOverlay().x()),
                    value -> parseInt(value, -WeaponHudConfig.AlphaOverlay.MAX_OFFSET,
                            WeaponHudConfig.AlphaOverlay.MAX_OFFSET, number -> document.setAlphaOverlayGeometry(number,
                                    document.config().alphaOverlay().y(), document.config().alphaOverlay().width(),
                                    document.config().alphaOverlay().height()))));
            rows.add(Row.number("Overlay Y", () -> Integer.toString(document.config().alphaOverlay().y()),
                    value -> parseInt(value, -WeaponHudConfig.AlphaOverlay.MAX_OFFSET,
                            WeaponHudConfig.AlphaOverlay.MAX_OFFSET, number -> document.setAlphaOverlayGeometry(
                                    document.config().alphaOverlay().x(), number,
                                    document.config().alphaOverlay().width(),
                                    document.config().alphaOverlay().height()))));
            rows.add(Row.number("Overlay width", () -> Integer.toString(document.config().alphaOverlay().width()),
                    value -> parseInt(value, WeaponHudConfig.MIN_DIMENSION, WeaponHudConfig.MAX_DIMENSION,
                            number -> document.setAlphaOverlayGeometry(document.config().alphaOverlay().x(),
                                    document.config().alphaOverlay().y(), number,
                                    document.config().alphaOverlay().height()))));
            rows.add(Row.number("Overlay height", () -> Integer.toString(document.config().alphaOverlay().height()),
                    value -> parseInt(value, WeaponHudConfig.MIN_DIMENSION, WeaponHudConfig.MAX_DIMENSION,
                            number -> document.setAlphaOverlayGeometry(document.config().alphaOverlay().x(),
                                    document.config().alphaOverlay().y(),
                                    document.config().alphaOverlay().width(), number))));
        }
        if (document.config().alphaOverlay() != null) {
            rows.add(Row.toggle("Overlay editing", () -> overlayEditing ? "ON" : "OFF", () -> {
                overlayEditing = !overlayEditing;
                overlayDragging = false;
                rebuildRows();
                positionWidgets();
                status(overlayEditing ? "Alpha overlay editing - drag it, or use its arrows"
                        : "Alpha overlay editing off", false);
            }));
        }
        rows.add(Row.action("Clear alpha overlay", "A weapon-level alpha_layer_texture override still wins at runtime.",
                () -> "Clear", () -> {
                    overlayEditing = false;
                    document.setAlphaLayer(null);
                    rebuildRows();
                    positionScrolledWidgets();
                }));
    }

    private void buildElementRows() {
        rows.add(Row.header("ELEMENTS"));
        for (Target target : targets) {
            String state = targetEnabled(target) ? "ON" : "OFF";
            rows.add(Row.list(target.label() + "   [" + state + "]", target.isNotification()
                            ? "Notification" : "Counter", () -> {
                selected = target;
                rebuildRows();
                positionWidgets();
                status("Selected " + target.label(), false);
            }, () -> selected == target));
        }

        rows.add(Row.header("SELECTED ELEMENT"));
        rows.add(Row.info("Name", selected.label()));
        rows.add(Row.toggle("Visible", () -> targetEnabled(selected) ? "ON" : "OFF", () -> {
            if (selected.isNotification()) {
                WeaponHudConfig.TextBlock block = document.block(selected);
                document.setTarget(selected, block.withEnabled(!block.enabled()));
            } else {
                WeaponHudConfig.Element element = document.element(selected);
                document.setTarget(selected, element.withEnabled(!element.enabled()));
            }
            rebuildRows();
            positionWidgets();
        }));

        if (selected.isNotification()) {
            buildNotificationRows();
        } else {
            buildCounterRows();
        }
    }

    private void buildNotificationRows() {
        WeaponHudConfig.TextBlock block = document.block(selected);
        rows.add(Row.text("Text", block::text, value -> document.setTarget(selected, block.withText(value))));
        rows.add(Row.cycle("Anchor", () -> block.anchor().key(), () -> {
            WeaponHudConfig.Anchor[] values = WeaponHudConfig.Anchor.values();
            document.setTargetAnchor(selected, values[(block.anchor().ordinal() + 1) % values.length]);
            rebuildRows();
            positionWidgets();
        }));
        rows.add(Row.number("X", () -> trimNumber(block.x()), value -> parseDouble(value, -4096.0, 4096.0,
                number -> document.setTarget(selected, document.block(selected)
                        .withPosition(number, document.block(selected).y())))));
        rows.add(Row.number("Y", () -> trimNumber(block.y()), value -> parseDouble(value, -4096.0, 4096.0,
                number -> document.setTarget(selected, document.block(selected)
                        .withPosition(document.block(selected).x(), number)))));
        rows.add(Row.number("Size", () -> trimNumber(block.size()), value -> parseDouble(value,
                WeaponHudConfig.Element.MIN_SIZE, WeaponHudConfig.Element.MAX_SIZE,
                number -> document.setTarget(selected, document.block(selected).withSize(number))), 0.05));
        rows.add(Row.slider("Opacity %", () -> Integer.toString(document.block(selected).transparency()),
                value -> parseInt(value, 0, 100, number -> document.setTargetTransparency(selected, number)),
                0.0, 100.0, 1.0));
        rotationRows(false);
        styleRows(true);
        animationRows(block);
        adsRows(block);
        if (selected == Target.LOW_AMMO) {
            rows.add(Row.header("CONDITION"));
            rows.add(Row.text("Low ammo", () -> document.config().lowAmmo().conditionSource() == null ? ""
                            : document.config().lowAmmo().conditionSource(), value -> {
                document.setLowAmmoCondition(value);
                boolean usable = document.config().lowAmmo().conditionIsUsable();
                status(usable ? "Low ammo condition updated" : "Condition must be ammoCount < 5 or low_ammo",
                        !usable);
            }));
            rows.add(Row.info("Grammar", "One comparison of ammoCount, e.g. ammoCount < 5, or low_ammo.",
                    () -> "ammoCount < 5"));
        }
    }

    private void buildCounterRows() {
        WeaponHudConfig.Element element = document.element(selected);
        rows.add(Row.number("X", () -> trimNumber(element.x()), value -> parseDouble(value, -4096.0, 4096.0,
                number -> document.setTarget(selected, document.element(selected)
                        .withPosition(number, document.element(selected).y())))));
        rows.add(Row.number("Y", () -> trimNumber(element.y()), value -> parseDouble(value, -4096.0, 4096.0,
                number -> document.setTarget(selected, document.element(selected)
                        .withPosition(document.element(selected).x(), number)))));
        rows.add(Row.number("Size", () -> trimNumber(element.size()), value -> parseDouble(value,
                WeaponHudConfig.Element.MIN_SIZE, WeaponHudConfig.Element.MAX_SIZE,
                number -> document.setTarget(selected, document.element(selected).withSize(number))), 0.05));
        rows.add(Row.slider("Opacity %", () -> Integer.toString(document.element(selected).transparency()),
                value -> parseInt(value, 0, 100, number -> document.setTargetTransparency(selected, number)),
                0.0, 100.0, 1.0));
        rotationRows(false);
        styleRows(false);
        rows.add(Row.toggle("Hide on reload", () -> element.hideOnReloadText() ? "Hidden" : "Shown", () -> {
            document.setTarget(selected, document.element(selected)
                    .withHideOnReloadText(!document.element(selected).hideOnReloadText()));
            rebuildRows();
            positionWidgets();
        }));
        rows.add(Row.toggle("Digital digits", () -> element.digitalStyle() ? "Seven-segment" : "Font", () -> {
            document.setTarget(selected, document.element(selected)
                    .withDigitalStyle(!document.element(selected).digitalStyle()));
            rebuildRows();
            positionWidgets();
        }));
        if (selected == Target.RESERVE_AMMO) {
            rows.add(Row.info("Reserve rule", "The reserve counter always shows only the reserve count - never the "
                    + "magazine capacity and never a slash.", () -> "Count only"));
        }
        if (selected == Target.FIRE_MODE) {
            rows.add(Row.header("FIRE MODE LABELS"));
            rows.add(Row.text("Single", () -> document.config().fireModeLabels().getOrDefault("single", "SEMI"),
                    value -> document.setFireModeLabel("single", value)));
            rows.add(Row.text("Burst", () -> document.config().fireModeLabels().getOrDefault("burst", "BURST"),
                    value -> document.setFireModeLabel("burst", value)));
            rows.add(Row.text("Auto", () -> document.config().fireModeLabels().getOrDefault("auto", "AUTO"),
                    value -> document.setFireModeLabel("auto", value)));
        }
    }

    /**
     * Adds the rotation controls for the global HUD or the selected element.
     *
     * <p>The numeric rows are the precise path; the preview gizmo is the direct-manipulation path. Both write through
     * {@link WeaponHudDocument}, so validation, dirty tracking and JSON patching stay in one place. A missing rotation shows an
     * Enable action instead of inventing a zero block, which keeps old documents byte-for-byte compatible until the creator
     * actually asks for rotation.</p>
     */
    private void rotationRows(boolean global) {
        WeaponHudConfig.Rotation rotation = currentRotation(global);
        rows.add(Row.header(global ? "HUD ROTATION" : "ROTATION"));
        if (rotation == null) {
            rows.add(Row.action("Enable rotation", "Adds a rotation block with every axis at zero.", () -> "Add",
                    () -> {
                        applyRotation(global, WeaponHudConfig.Rotation.none());
                        rebuildRows();
                        positionWidgets();
                    }));
            return;
        }
        rows.add(Row.cycle("Type", () -> rotation.type().key(), () -> {
            WeaponHudConfig.Rotation current = currentRotation(global);
            if (current != null) {
                applyRotation(global, current.withType(current.type().next()));
                rebuildRows();
                positionWidgets();
            }
        }));
        if (rotation.type() == WeaponHudConfig.RotationType.TWO_D) {
            rows.add(Row.info("2D uses Z", "X and Y are ignored in 2D; use 2.5D or 3D for tilt.", () -> "Flat"));
        } else {
            rows.add(Row.number("X axis", () -> trimNumber(currentRotation(global) == null ? 0.0
                            : currentRotation(global).xAxis()),
                    value -> parseDouble(value, -WeaponHudConfig.Rotation.MAX_ANGLE,
                            WeaponHudConfig.Rotation.MAX_ANGLE, number -> updateRotation(global,
                                    current -> current.withXAxis(number)))));
            rows.add(Row.number("Y axis", () -> trimNumber(currentRotation(global) == null ? 0.0
                            : currentRotation(global).yAxis()),
                    value -> parseDouble(value, -WeaponHudConfig.Rotation.MAX_ANGLE,
                            WeaponHudConfig.Rotation.MAX_ANGLE, number -> updateRotation(global,
                                    current -> current.withYAxis(number)))));
        }
        rows.add(Row.number("Z axis", () -> trimNumber(currentRotation(global) == null ? 0.0
                        : currentRotation(global).zAxis()),
                value -> parseDouble(value, -WeaponHudConfig.Rotation.MAX_ANGLE,
                        WeaponHudConfig.Rotation.MAX_ANGLE, number -> updateRotation(global,
                                current -> current.withZAxis(number)))));
        rows.add(Row.action("Reset rotation", "Removes the rotation block; the HUD returns to its unrotated layout.",
                () -> "Reset", () -> {
                    applyRotation(global, null);
                    rebuildRows();
                    positionWidgets();
                }));
        if (global) {
            rows.add(Row.compactAction("Excluded", exclusionSummary(), this::openExclusionsDialog));
        }
    }

    /** @return the compact count shown beside the global Excluded row's Edit button. */
    private String exclusionSummary() {
        WeaponHudConfig.Rotation rotation = currentRotation(true);
        return WeaponHudExclusionModel.summary(rotation == null ? Set.of() : rotation.excludeElements());
    }

    /** Opens the compact selector with the current exclusions as its working draft. */
    private void openExclusionsDialog() {
        if (document == null) {
            return;
        }
        WeaponHudConfig.Rotation rotation = currentRotation(true);
        if (rotation == null) {
            return;
        }
        exclusionDraft.clear();
        exclusionDraft.addAll(WeaponHudExclusionModel.copy(rotation.excludeElements()));
        exclusionOriginal = Set.copyOf(rotation.excludeElements());
        openDialog(Dialog.EXCLUSIONS);
    }

    /** Applies the draft to the document and closes the selector. */
    private void applyExclusionSelection() {
        applyExclusionSet(exclusionDraft);
        dialog = Dialog.NONE;
        clearDialogWidgets();
        rebuildRows();
        positionWidgets();
        status("Exclusions updated", false);
    }

    /**
     * Clears every exclusion immediately and keeps the window open for review. Cancel restores the snapshot taken when the
     * selector opened, so the destructive Clear action remains reversible until Apply.
     */
    private void clearExclusionSelection() {
        exclusionDraft.clear();
        applyExclusionSet(Set.of());
        status("All exclusions cleared", false);
    }

    private void applyExclusionSet(Set<String> keys) {
        WeaponHudConfig.Rotation current = currentRotation(true);
        if (current == null) {
            return;
        }
        updateRotation(true, ignored -> current.withExcludeElements(new LinkedHashSet<>(keys)));
    }

    private WeaponHudConfig.Rotation currentRotation(boolean global) {
        if (document == null) {
            return null;
        }
        if (global) {
            return document.config().rotation();
        }
        return targetRotation(selected);
    }

    private WeaponHudConfig.Rotation targetRotation(Target target) {
        if (document == null || target == null) {
            return null;
        }
        WeaponHudConfig.Element element = document.element(target);
        if (element != null) {
            return element.rotation();
        }
        WeaponHudConfig.TextBlock block = document.block(target);
        return block == null ? null : block.rotation();
    }

    private void applyRotation(boolean global, WeaponHudConfig.Rotation rotation) {
        if (document == null) {
            return;
        }
        if (global) {
            document.setGlobalRotation(rotation);
        } else {
            document.setTargetRotation(selected, rotation);
        }
    }

    private void updateRotation(boolean global,
                                java.util.function.UnaryOperator<WeaponHudConfig.Rotation> update) {
        WeaponHudConfig.Rotation current = currentRotation(global);
        if (current != null && update != null) {
            applyRotation(global, update.apply(current));
        }
    }

    /** @return the font id the selected element currently uses, never blank */
    private String currentFontId() {
        String font = currentStyle().font();
        return font == null || font.isBlank() ? WeaponHudConfig.TextStyle.DEFAULT_FONT : font;
    }

    /** Opens the font dialog on the current packs. */
    private void openFontDialog() {
        if (document == null) {
            return;
        }
        // The drop folder only exists once something is imported, so create it up front for the creator to fill in.
        Path drop = WeaponHudFontCatalog.dropDirectory(gameDirectory());
        if (drop != null) {
            try {
                Files.createDirectories(drop);
            } catch (IOException | RuntimeException exception) {
                Constants.LOG.warn("[ARG] The HUD editor font folder '{}' could not be created: {}", drop,
                        exception.getMessage());
            }
        }
        fonts = loadFontEntries();
        fontCandidates = WeaponHudFontCatalog.candidates(gameDirectory());
        selectedFontFile = null;
        fontPreviewId = currentFontId();
        fontAdvancedOpen = false;
        refreshFontDestination();
        dialogScroll = 0.0;
        openDialog(Dialog.FONT);
    }

    /**
     * Applies a font to the selected element's text style.
     *
     * @param id the font id, {@code default} for the game's font
     */
    private void chooseFont(String id) {
        if (document == null) {
            return;
        }
        String font = id == null || id.isBlank() ? WeaponHudConfig.TextStyle.DEFAULT_FONT : id;
        if (!WeaponHudConfig.TextStyle.DEFAULT_FONT.equals(font)) {
            lastCustomFontId = font;
        }
        document.setTargetStyle(selected, currentStyle().withFont(font));
        rebuildRows();
        positionWidgets();
        status("Font: " + font, false);
    }

    /** @return the custom font the Font row switches to, or blank when no custom font is available */
    private String preferredCustomFontId() {
        String font = currentStyle().font();
        if (font != null && !font.isBlank() && !WeaponHudConfig.TextStyle.DEFAULT_FONT.equals(font)) {
            return font;
        }
        if (lastCustomFontId != null && !lastCustomFontId.isBlank()
                && !WeaponHudConfig.TextStyle.DEFAULT_FONT.equals(lastCustomFontId)) {
            return lastCustomFontId;
        }
        for (WeaponHudFontCatalog.Entry entry : loadFontEntries()) {
            if (!WeaponHudFontCatalog.DEFAULT_ID.equals(entry.id())) {
                return entry.id();
            }
        }
        return "";
    }

    /**
     * Switches the selected target between the two mutually exclusive font configurations.
     *
     * <p>Default removes every custom setting from the target, so the saved document writes only {@code "font": "default"}. Custom
     * re-applies the last custom font this screen used, or the first installed font when there is no such memory; if the pack
     * ships none the font dialog opens so the creator can pick or import one.</p>
     */
    private void toggleFontFamily() {
        if (document == null) {
            return;
        }
        WeaponHudConfig.TextStyle style = currentStyle();
        if (style.usesCustomFont()) {
            lastCustomFontId = style.font();
            document.setTargetStyle(selected, style.withFont(WeaponHudConfig.TextStyle.DEFAULT_FONT));
            rebuildRows();
            positionWidgets();
            status("Font: Default Minecraft Font", false);
            return;
        }
        String font = preferredCustomFontId();
        if (font.isBlank()) {
            status("No custom font is available; pick or import one first", true);
            openFontDialog();
            return;
        }
        document.setTargetStyle(selected, style.withFont(font));
        rebuildRows();
        positionWidgets();
        status("Font: Custom Font (" + font + ")", false);
    }

    /** Cycles the selected target between nearest and linear custom font sampling. */
    private void cycleFontFiltering() {
        WeaponHudConfig.FontFiltering[] values = WeaponHudConfig.FontFiltering.values();
        WeaponHudConfig.FontFiltering next = values[(currentStyle().filtering().ordinal() + 1) % values.length];
        document.setTargetStyle(selected, currentStyle().withFiltering(next));
        rebuildRows();
        positionWidgets();
        status("Font filtering: " + next.key(), false);
    }

    /** Applies the slider's or numeric input's resolution, snapped to the documented half-step. */
    private void applyFontResolution(double value) {
        document.setTargetStyle(selected,
                currentStyle().withResolutionScale(HudFontRasterization.snapResolution(value)));
    }

    /** Rebuilds only the dialog's list rows, so the search field keeps focus while it filters. */
    private void refreshFontRows() {
        for (WeaponHudEditorButton row : dialogRows) {
            removeWidget(row);
        }
        dialogRows.clear();
        populateFontRows();
        positionWidgets();
    }

    /** Reads Minecraft's font definitions from the loaded resource stack, so resource packs and gunpacks appear. */
    private List<WeaponHudFontCatalog.Entry> loadFontEntries() {
        Map<String, String> definitions = new LinkedHashMap<>();
        Map<String, String> sources = new LinkedHashMap<>();
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft != null && minecraft.getResourceManager() != null) {
            minecraft.getResourceManager().listResources("font", id -> id.getPath().endsWith(".json"))
                    .forEach((id, resource) -> {
                        String path = id.getPath();
                        String fontId = id.getNamespace() + ":" + path.substring("font/".length(),
                                path.length() - ".json".length());
                        try {
                            definitions.put(fontId, resource.readAllAsString());
                            sources.put(fontId, resource.sourcePackId());
                        } catch (IOException exception) {
                            Constants.LOG.warn("[ARG] The font definition '{}' could not be read: {}", fontId,
                                    exception.getMessage());
                        }
                    });
        }
        return WeaponHudFontCatalog.entries(packs, definitions, sources);
    }

    /** @param id the font the dialog previews; the document is untouched until Apply */
    private void selectFontPreview(String id) {
        fontPreviewId = id;
        fontAdvancedOpen = false;
        status("Previewing " + id + " - press Apply to use it", false);
    }

    /** Applies the previewed font to the selected HUD element. */
    private void applyFontPreview() {
        if (fontPreviewId == null || fontPreviewId.isBlank()) {
            status("Select a font first", true);
            return;
        }
        chooseFont(fontPreviewId);
        status("Applied " + fontPreviewId, false);
    }

    /** Opens the TrueType rasterization panel for the previewed editor import. */
    private void openFontSettings() {
        Path file = WeaponHudFontCatalog.definitionFile(packs, fontPreviewId).orElse(null);
        if (file == null || WeaponHudFontCatalog.readRasterization(file).isEmpty()) {
            status("Rasterization settings are only editable for imported TrueType fonts", true);
            return;
        }
        fontSettingFile = file;
        fontAdvancedOpen = true;
        buildDialogWidgets();
        positionWidgets();
    }

    /** Writes the edited rasterization settings and reloads resources so the preview updates. */
    private void saveFontSettings() {
        if (fontSettingFile == null) {
            status("No imported font definition is selected", true);
            return;
        }
        if (!WeaponHudFontCatalog.writeRasterization(fontSettingFile, fontRasterization)) {
            status("The font definition could not be updated", true);
            return;
        }
        reloadResources();
        status("Saved size " + trimNumber(fontRasterization.size()) + ", oversample "
                + trimNumber(fontRasterization.oversample()) + ", shift " + fontRasterization.shiftX() + ","
                + fontRasterization.shiftY(), false);
    }

    private WeaponHudEditorField fontSettingField(String value, java.util.function.Consumer<String> responder) {
        WeaponHudEditorField box = dialogField(value, responder);
        box.setMaxLength(8);
        dialogFields.add(box);
        return box;
    }

    /** Fills the font list with the matching fonts and importable files. */
    private void populateFontRows() {
        String query = fontQuery();
        for (WeaponHudFontCatalog.Entry entry : fonts) {
            String label = entry.source().label() + ": " + entry.id() + (entry.loaded() ? "" : " (unavailable)");
            if (matches(query, entry.id()) || matches(query, label)) {
                dialogRows.add(dialogButton(label, () -> selectFontPreview(entry.id()),
                        WeaponHudEditorButton.Style.ROW, () -> fontPreviewId.equals(entry.id())));
            }
        }
        int candidateRows = 0;
        for (WeaponHudFontCatalog.Candidate candidate : fontCandidates) {
            String label = (candidate.system() ? "System: " : "File: ") + candidate.label();
            if (!matches(query, label)) {
                continue;
            }
            if (++candidateRows > 80) {
                // The list stays responsive even when the system ships hundreds of fonts; the search narrows it.
                break;
            }
            dialogRows.add(dialogButton(label, () -> selectFontCandidate(candidate.file()),
                    WeaponHudEditorButton.Style.ROW, () -> candidate.file().equals(selectedFontFile)));
        }
    }

    private String fontQuery() {
        return fontSearchBox == null ? "" : fontSearchBox.getValue().trim().toLowerCase(Locale.ROOT);
    }

    private static boolean matches(String query, String value) {
        return query.isEmpty() || (value != null && value.toLowerCase(Locale.ROOT).contains(query));
    }

    private void selectFontCandidate(Path file) {
        selectedFontFile = file;
        selectedFontIdentifier = file == null || fontNamespace.isEmpty() ? ""
                : fontNamespace + ":" + WeaponHudFontCatalog.IMPORT_FOLDER + "/" + importBase(file);
        status(file == null ? "No font file selected"
                : "Selected " + file.getFileName() + " -> " + selectedFontIdentifier, false);
    }

    private static String importBase(Path file) {
        String name = file.getFileName().toString();
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".ttf") || lower.endsWith(".otf")) {
            name = name.substring(0, name.length() - 4);
        }
        String slug = WeaponHudCatalog.slug(name);
        return slug.isEmpty() ? "custom_font" : slug;
    }

    /** Imports the selected TrueType file into the destination pack and generates its font definition. */
    private void importSelectedFont() {
        if (selectedFontFile == null) {
            status("Select a .ttf file in the list first", true);
            return;
        }
        WeaponHudFontCatalog.ImportResult result = WeaponHudFontCatalog.importTrueType(packs, selectedFontFile,
                selectedFontFile.getFileName().toString());
        status(result.message(), !result.ok());
        if (!result.ok()) {
            return;
        }
        chooseFont(result.identifier());
        reloadResources();
        fonts = WeaponHudFontCatalog.entries(packs);
        fontCandidates = WeaponHudFontCatalog.candidates(gameDirectory());
        refreshFontDestination();
        selectedFontFile = null;
        refreshFontRows();
    }

    private void styleRows(boolean notification) {
        rows.add(Row.header("TEXT STYLE"));
        rows.add(Row.toggle("Font", () -> currentStyle().usesCustomFont() ? "Custom" : "Default",
                this::toggleFontFamily));
        if (currentStyle().usesCustomFont()) {
            rows.add(Row.action("Custom font", "Pick a font, or import one from the font folder.",
                    this::currentFontId, this::openFontDialog));
            rows.add(Row.cycle("Filtering", () -> currentStyle().filtering().key(), this::cycleFontFiltering));
            rows.add(Row.number("Resolution", () -> trimNumber(currentStyle().resolutionScale()),
                    value -> parseDouble(value, HudFontRasterization.MIN_RESOLUTION,
                            HudFontRasterization.MAX_RESOLUTION, this::applyFontResolution),
                    HudFontRasterization.RESOLUTION_STEP));
            rows.add(Row.slider("Resolution slider", () -> trimNumber(currentStyle().resolutionScale()),
                    value -> applyFontResolution(Double.parseDouble(value)),
                    HudFontRasterization.MIN_RESOLUTION, HudFontRasterization.MAX_RESOLUTION,
                    HudFontRasterization.RESOLUTION_STEP));
        }
        rows.add(Row.color("Color", () -> colorText(currentStyle().textColor()),
                () -> currentStyle().textColor(),
                value -> parseColor(value, color -> document.setTargetStyle(selected,
                        currentStyle().withTextColor(color)))));
        rows.add(Row.color(notification ? "Low ammo color" : "Empty color",
                () -> colorText(notification ? currentStyle().lowAmmoColor() : emptyColor()),
                () -> notification ? currentStyle().lowAmmoColor() : emptyColor(),
                value -> parseColor(value, color -> {
                    if (notification) {
                        document.setTargetStyle(selected, currentStyle().withLowAmmoColor(color));
                    } else {
                        document.setTarget(selected, document.element(selected).withEmptyColor(color));
                    }
                })));
        if (!notification) {
            rows.add(Row.color("Low ammo color", () -> colorText(currentStyle().lowAmmoColor()),
                    () -> currentStyle().lowAmmoColor(),
                    value -> parseColor(value, color -> document.setTarget(selected,
                            document.element(selected).withLowAmmoColor(color)))));
        }
        rows.add(Row.toggle("Border", () -> currentStyle().border() ? "ON" : "OFF",
                () -> toggleStyle(style -> style.withBorder(!style.border()))));
        rows.add(Row.toggle("Shadow", () -> currentStyle().dropShadow() ? "ON" : "OFF",
                () -> toggleStyle(style -> style.withDropShadow(!style.dropShadow()))));
        rows.add(Row.toggle("Bold", () -> currentStyle().bold() ? "ON" : "OFF",
                () -> toggleStyle(style -> style.withBold(!style.bold()))));
        rows.add(Row.toggle("Italic", () -> currentStyle().italic() ? "ON" : "OFF",
                () -> toggleStyle(style -> style.withItalic(!style.italic()))));
        rows.add(Row.toggle("Bolt italic", () -> currentStyle().boltItalic() ? "ON" : "OFF",
                () -> toggleStyle(style -> style.withBoltItalic(!style.boltItalic()))));
        strokeRows();
    }

    /**
     * The glyph-outline section. Every element and notification draws through the same text pipeline, so every one of
     * them supports an outline; the rows edit the selected target's own block and update the preview as they change.
     */
    private void strokeRows() {
        rows.add(Row.header("TEXT OUTLINE / STROKE"));
        rows.add(Row.toggle("Stroke", () -> currentStroke().enabled() ? "ON" : "OFF", () -> {
            applyStroke(currentStroke().withEnabled(!currentStroke().enabled()));
            rebuildRows();
            positionWidgets();
        }));
        rows.add(Row.slider("Thickness", () -> trimNumber(currentStroke().thickness()),
                value -> applyStroke(currentStroke().withThickness(strokeNumber(value, 2.0))), 0.25,
                WeaponHudConfig.TextOutlineStroke.MAX_THICKNESS, 0.25));
        rows.add(Row.slider("Stroke opacity", () -> Integer.toString(currentStroke().opacity()),
                value -> applyStroke(currentStroke().withOpacity((int) Math.round(strokeNumber(value, 100.0)))),
                0.0, 100.0, 1.0));
        rows.add(Row.color("Stroke color", () -> colorText(currentStroke().color()),
                () -> currentStroke().color(),
                value -> parseColor(value, colour -> applyStroke(currentStroke().withColor(colour)))));
        rows.add(Row.cycle("Position", () -> strokePositionLabel(currentStroke().position()),
                this::cycleStrokePosition));
        rows.add(Row.cycle("Quality", () -> strokeQualityLabel(currentStroke().quality()),
                this::cycleStrokeQuality));
        rows.add(Row.info("Stroke state", () -> currentStroke().draws() ? "Drawn around the glyphs"
                : currentStroke().enabled() ? "No visible stroke at these settings" : "Off"));
    }

    /** @return the selected element's or notification's glyph outline */
    private WeaponHudConfig.TextOutlineStroke currentStroke() {
        if (document == null) {
            return WeaponHudConfig.TextOutlineStroke.DISABLED;
        }
        return selected.isNotification() ? document.block(selected).outlineStroke()
                : document.element(selected).outlineStroke();
    }

    /** Writes a stroke change without rebuilding the rows, so a slider drag is never interrupted. */
    private void applyStroke(WeaponHudConfig.TextOutlineStroke stroke) {
        if (document != null) {
            document.setTargetOutlineStroke(selected, stroke);
        }
    }

    private void cycleStrokePosition() {
        WeaponHudConfig.StrokePosition[] values = WeaponHudConfig.StrokePosition.values();
        applyStroke(currentStroke().withPosition(values[(currentStroke().position().ordinal() + 1) % values.length]));
        rebuildRows();
        positionWidgets();
    }

    private void cycleStrokeQuality() {
        WeaponHudConfig.StrokeQuality[] values = WeaponHudConfig.StrokeQuality.values();
        applyStroke(currentStroke().withQuality(values[(currentStroke().quality().ordinal() + 1) % values.length]));
        rebuildRows();
        positionWidgets();
    }

    /** @return whether any properties slider is being dragged right now */
    private boolean isSliderDragging() {
        for (WeaponHudEditorSlider slider : rowSliders) {
            if (slider.isDraggingThumb()) {
                return true;
            }
        }
        return false;
    }

    /** Drops every slider's drag state; used when a dialog opens or the editor closes. */
    private void cancelSliderDrags() {
        for (WeaponHudEditorSlider slider : rowSliders) {
            slider.cancelDrag();
        }
        overlayDragging = false;
        handleDrag = null;
        overlayResizeDrag = null;
        setDragging(false);
    }

    private static String strokePositionLabel(WeaponHudConfig.StrokePosition position) {
        return switch (position) {
            case OUTER -> "Outer";
            case INNER -> "Inner";
            case CENTERED -> "Centered";
        };
    }

    private static String strokeQualityLabel(WeaponHudConfig.StrokeQuality quality) {
        return quality == WeaponHudConfig.StrokeQuality.CRISP ? "Crisp Edges" : "Smooth Edges";
    }

    private static double strokeNumber(String value, double fallback) {
        try {
            double parsed = Double.parseDouble(value == null ? "" : value.trim());
            return Double.isFinite(parsed) ? parsed : fallback;
        } catch (NumberFormatException exception) {
            return fallback;
        }
    }

    private void animationRows(WeaponHudConfig.TextBlock block) {
        rows.add(Row.header("ANIMATION"));
        rows.add(Row.toggle("Animation", () -> block.animation().enabled() ? "ON" : "OFF",
                () -> {
            WeaponHudConfig.Animation animation = block.animation();
            document.setTargetAnimation(selected, new WeaponHudConfig.Animation(!animation.enabled(),
                    animation.type(), animation.speed(), animation.minimumAlpha(), animation.maximumAlpha()));
            rebuildRows();
            positionWidgets();
        }));
        rows.add(Row.cycle("Type", () -> block.animation().type().key(), () -> {
            WeaponHudConfig.AnimationType[] values = WeaponHudConfig.AnimationType.values();
            WeaponHudConfig.Animation animation = block.animation();
            document.setTargetAnimation(selected, new WeaponHudConfig.Animation(true,
                    values[(animation.type().ordinal() + 1) % values.length], animation.speed(),
                    animation.minimumAlpha(), animation.maximumAlpha()));
            rebuildRows();
            positionWidgets();
        }));
        rows.add(Row.number("Speed", () -> trimNumber(block.animation().speed()), value -> parseDouble(value,
                WeaponHudConfig.Animation.MIN_SPEED, WeaponHudConfig.Animation.MAX_SPEED, number -> {
                    WeaponHudConfig.Animation animation = document.block(selected).animation();
                    document.setTargetAnimation(selected, new WeaponHudConfig.Animation(animation.enabled(),
                            animation.type(), number, animation.minimumAlpha(), animation.maximumAlpha()));
                })));
        rows.add(Row.number("Min alpha", () -> trimNumber(block.animation().minimumAlpha()), value -> parseDouble(value,
                0.0, 1.0, number -> {
                    WeaponHudConfig.Animation animation = document.block(selected).animation();
                    document.setTargetAnimation(selected, new WeaponHudConfig.Animation(animation.enabled(),
                            animation.type(), animation.speed(), number, animation.maximumAlpha()));
                })));
        rows.add(Row.number("Max alpha", () -> trimNumber(block.animation().maximumAlpha()), value -> parseDouble(value,
                0.0, 1.0, number -> {
                    WeaponHudConfig.Animation animation = document.block(selected).animation();
                    document.setTargetAnimation(selected, new WeaponHudConfig.Animation(animation.enabled(),
                            animation.type(), animation.speed(), animation.minimumAlpha(), number));
                })));
    }

    private void adsRows(WeaponHudConfig.TextBlock block) {
        rows.add(Row.header("ADS VISIBILITY"));
        rows.add(Row.cycle("While aiming", () -> block.adsVisibility().mode().key(), () -> {
            WeaponHudConfig.AdsMode[] values = WeaponHudConfig.AdsMode.values();
            WeaponHudConfig.AdsVisibility ads = block.adsVisibility();
            document.setTargetAdsVisibility(selected, new WeaponHudConfig.AdsVisibility(
                    values[(ads.mode().ordinal() + 1) % values.length], ads.transparency(), ads.transitionSpeed()));
            rebuildRows();
            positionWidgets();
        }));
        rows.add(Row.number("Opacity", () -> Integer.toString(block.adsVisibility().transparency()),
                value -> parseInt(value, 0, 100, number -> {
                    WeaponHudConfig.AdsVisibility ads = document.block(selected).adsVisibility();
                    document.setTargetAdsVisibility(selected, new WeaponHudConfig.AdsVisibility(ads.mode(), number,
                            ads.transitionSpeed()));
                })));
        rows.add(Row.number("Transition", () -> trimNumber(block.adsVisibility().transitionSpeed()), value ->
                parseDouble(value, WeaponHudConfig.AdsVisibility.MIN_TRANSITION_SECONDS,
                        WeaponHudConfig.AdsVisibility.MAX_TRANSITION_SECONDS, number -> {
                            WeaponHudConfig.AdsVisibility ads = document.block(selected).adsVisibility();
                            document.setTargetAdsVisibility(selected, new WeaponHudConfig.AdsVisibility(ads.mode(),
                                    ads.transparency(), number));
                        })));
    }

    private WeaponHudConfig.TextStyle currentStyle() {
        return selected.isNotification()
                ? document.block(selected).style() : WeaponHudDocument.elementStyle(document.element(selected));
    }

    private int emptyColor() {
        return document.element(selected).emptyColor();
    }

    private boolean targetEnabled(Target target) {
        return target.isNotification() ? document.block(target).enabled() : document.element(target).enabled();
    }

    private void toggleStyle(java.util.function.UnaryOperator<WeaponHudConfig.TextStyle> change) {
        document.setTargetStyle(selected, change.apply(currentStyle()));
        rebuildRows();
        positionWidgets();
    }

    // --- colour picker ---------------------------------------------------------------------------------------------

    /**
     * Opens the picker on one colour row. The row's own setter is reused, so editing through the swatch and typing a hex
     * value take exactly the same path into the document.
     *
     * @param row the colour row whose swatch was pressed
     */
    private void openColorPicker(Row row) {
        if (row == null || row.color() == null || row.setter() == null) {
            return;
        }
        int colour = row.color().getAsInt();
        WeaponHudEditorColor.Hsv hsv = WeaponHudEditorColor.fromArgb(colour);
        pickerHue = hsv.hue();
        pickerSaturation = hsv.saturation();
        pickerValue = hsv.value();
        pickerAlpha = WeaponHudEditorColor.alpha(colour);
        colorLabel = row.label();
        colorRowIndex = rows.indexOf(row);
        pickerOriginal = colour;
        colorApplier = value -> {
            row.setter().accept(colorText(value));
            syncColorField(colorRowIndex, value);
        };
        openDialog(Dialog.COLOR);
    }

    /** @return the colour the picker currently describes */
    private int pickedColor() {
        return WeaponHudEditorColor.toArgb(
                new WeaponHudEditorColor.Hsv(pickerHue, pickerSaturation, pickerValue), pickerAlpha);
    }

    /** Applies the picker's colour to the document and keeps the swatch, the preview and the hex field in step. */
    private void applyPickedColor() {
        int colour = pickedColor();
        if (colorApplier != null) {
            colorApplier.accept(colour);
        }
        if (!updatingColorField && colorHexBox != null) {
            updatingColorField = true;
            colorHexBox.setValue(colorText(colour));
            updatingColorField = false;
        }
    }

    /**
     * @param rowIndex the row index
     * @return the index of that row's edit box in {@link #rowBoxes}, or {@code -1} when the row has no field
     */
    private int boxIndexForRow(int rowIndex) {
        if (rowIndex < 0 || rowIndex >= rows.size()) {
            return -1;
        }
        int count = 0;
        for (int index = 0; index < rowIndex; index++) {
            RowKind kind = rows.get(index).kind();
            if (kind == RowKind.TEXT || kind == RowKind.NUMBER || kind == RowKind.COLOR) {
                count++;
            }
        }
        return count;
    }

    /** Updates one colour row's hex field without re-entering its setter. */
    private void syncColorField(int rowIndex, int colour) {
        int boxIndex = boxIndexForRow(rowIndex);
        if (boxIndex < 0 || boxIndex >= rowBoxes.size()) {
            return;
        }
        settingFields = true;
        rowBoxes.get(boxIndex).setValue(colorText(colour));
        settingFields = false;
    }

    /** Leaves the picker, refreshing the rows so swatches and hex fields show the committed colour. */
    private void closeColorPicker() {
        colorApplier = null;
        colorRowIndex = -1;
        rebuildRows();
        positionWidgets();
    }

    /**
     * Adopts a colour typed into the hex field: the field is authoritative, so the square, the strips and the document
     * all follow it.
     *
     * @param hsv   the parsed colour's HSV
     * @param alpha the parsed colour's alpha
     */
    private void applyPickerColor(WeaponHudEditorColor.Hsv hsv, int alpha) {
        pickerHue = hsv.hue();
        pickerSaturation = hsv.saturation();
        pickerValue = hsv.value();
        pickerAlpha = alpha;
        applyPickedColor();
    }

    /** Commits the picker and returns to the panel. */
    private void finishColorPicker() {
        dialog = Dialog.NONE;
        clearDialogWidgets();
        status(colorLabel + " updated", false);
        closeColorPicker();
    }

    // --- colour picker geometry and input --------------------------------------------------------------------------

    private WeaponHudEditorLayout.Rect pickerSquare() {
        WeaponHudEditorLayout.Rect panel = dialogBounds();
        return new WeaponHudEditorLayout.Rect(panel.x() + 16, panel.y() + 60, 150, 90);
    }

    private WeaponHudEditorLayout.Rect pickerHueStrip() {
        WeaponHudEditorLayout.Rect square = pickerSquare();
        return new WeaponHudEditorLayout.Rect(square.right() + 10, square.y(), 12, square.height());
    }

    private WeaponHudEditorLayout.Rect pickerAlphaStrip() {
        WeaponHudEditorLayout.Rect square = pickerSquare();
        return new WeaponHudEditorLayout.Rect(square.x(), square.bottom() + 10, square.width() + 22, 12);
    }

    /** The hex field shared by the picker's drawing and by its edit box placement. */
    private WeaponHudEditorLayout.Rect pickerHexField() {
        WeaponHudEditorLayout.Rect panel = dialogBounds();
        WeaponHudEditorLayout.Rect alpha = pickerAlphaStrip();
        return new WeaponHudEditorLayout.Rect(panel.x() + 54, alpha.bottom() + 8, panel.width() - 70, 18);
    }

    /**
     * Starts a picker drag if the press landed on one of the picker's own controls.
     *
     * @param mouseX the cursor x
     * @param mouseY the cursor y
     * @return whether the press was consumed
     */
    private boolean colorMousePressed(double mouseX, double mouseY) {
        WeaponHudEditorLayout.Rect square = pickerSquare();
        if (square.contains(mouseX, mouseY)) {
            colorDrag = 1;
            updatePickerFromMouse(mouseX, mouseY);
            return true;
        }
        if (pickerHueStrip().contains(mouseX, mouseY)) {
            colorDrag = 2;
            updatePickerFromMouse(mouseX, mouseY);
            return true;
        }
        if (pickerAlphaStrip().contains(mouseX, mouseY)) {
            colorDrag = 3;
            updatePickerFromMouse(mouseX, mouseY);
            return true;
        }
        return false;
    }

    private boolean colorMouseDragged(double mouseX, double mouseY) {
        if (colorDrag == 0) {
            return false;
        }
        updatePickerFromMouse(mouseX, mouseY);
        return true;
    }

    /** Maps the cursor onto whichever picker control is being dragged. */
    private void updatePickerFromMouse(double mouseX, double mouseY) {
        WeaponHudEditorLayout.Rect square = pickerSquare();
        WeaponHudEditorLayout.Rect hueStrip = pickerHueStrip();
        WeaponHudEditorLayout.Rect alphaStrip = pickerAlphaStrip();
        if (colorDrag == 1) {
            pickerSaturation = WeaponHudEditorColor.clamp01((mouseX - square.x()) / Math.max(1.0, square.width() - 1.0));
            pickerValue = 1.0 - WeaponHudEditorColor.clamp01(
                    (mouseY - square.y()) / Math.max(1.0, square.height() - 1.0));
        } else if (colorDrag == 2) {
            pickerHue = WeaponHudEditorColor.wrapHue(360.0 * WeaponHudEditorColor.clamp01(
                    (mouseY - hueStrip.y()) / Math.max(1.0, hueStrip.height() - 1.0)));
        } else if (colorDrag == 3) {
            pickerAlpha = (int) Math.round(255.0 * WeaponHudEditorColor.clamp01(
                    (mouseX - alphaStrip.x()) / Math.max(1.0, alphaStrip.width() - 1.0)));
        } else {
            return;
        }
        applyPickedColor();
    }

    // --- row widgets and scrolling ---------------------------------------------------------------------------------

    private void createRowWidgets() {
        settingFields = true;
        for (Row row : rows) {
            switch (row.kind()) {
                case TEXT, NUMBER, COLOR -> {
                    WeaponHudEditorField box = new WeaponHudEditorField(font, Component.empty());
                    box.setTextScale((float) uiScale);
                    box.setMaxLength(row.kind() == RowKind.NUMBER ? 12 : 160);
                    box.setValue(row.value() == null ? "" : row.value().get());
                    box.resetSelection();
                    box.setResponder(value -> {
                        if (!settingFields && row.setter() != null) {
                            row.setter().accept(value);
                        }
                    });
                    rowBoxes.add(addRenderableWidget(box));
                    if (row.kind() == RowKind.COLOR) {
                        // The swatch opens the picker; the hex field beside it stays fully usable on its own.
                        rowButtons.add(addRenderableWidget(new WeaponHudEditorButton(font, 0, 0, 18, 16, () -> "",
                                () -> openColorPicker(row), WeaponHudEditorButton.Style.SWATCH, false, () -> false,
                                () -> true, () -> row.color() == null ? 0 : row.color().getAsInt())));
                    }
                }
                case SLIDER -> {
                    SliderSpec spec = row.slider() == null ? new SliderSpec(0.0, 1.0, 0.1) : row.slider();
                    Row sliderRow = row;
                    WeaponHudEditorSlider slider = new WeaponHudEditorSlider(font, spec.minimum(), spec.maximum(),
                            spec.step(), () -> sliderRow.value() == null ? "" : sliderRow.value().get(),
                            value -> {
                                if (sliderRow.setter() != null) {
                                    sliderRow.setter().accept(trimNumber(value));
                                }
                            });
                    slider.setTextScale(panelScale());
                    rowSliders.add(addRenderableWidget(slider));
                }
                case STEPPER -> {
                    Row stepperRow = row;
                    rowButtons.add(addRenderableWidget(new WeaponHudEditorButton(font, 0, 0, 16, 16, () -> "-",
                            () -> stepRow(stepperRow, -1), WeaponHudEditorButton.Style.SECONDARY, false,
                            () -> false, () -> true)));
                    rowButtons.add(addRenderableWidget(new WeaponHudEditorButton(font, 0, 0, 16, 16, () -> "+",
                            () -> stepRow(stepperRow, 1), WeaponHudEditorButton.Style.SECONDARY, false,
                            () -> false, () -> true)));
                }
                case TOGGLE, CYCLE, ACTION, COMPACT_ACTION, LIST -> {
                    boolean list = row.kind() == RowKind.LIST;
                    WeaponHudEditorButton button = new WeaponHudEditorButton(font, 0, 0, 60, 17,
                            () -> list ? row.label() : row.value() == null ? row.label() : row.value().get(),
                            () -> {
                                if (row.toggle() != null) {
                                    row.toggle().run();
                                } else if (row.cycle() != null) {
                                    row.cycle().run();
                                } else if (row.action() != null) {
                                    row.action().run();
                                }
                            },
                            list ? WeaponHudEditorButton.Style.ROW : WeaponHudEditorButton.Style.SECONDARY,
                            list, row.selected(), () -> true);
                    rowButtons.add(addRenderableWidget(button));
                }
                default -> {
                }
            }
        }
        settingFields = false;
    }

    private int rowHeight(Row row) {
        return row.kind() == RowKind.HEADER ? scaled(HEADER_HEIGHT) : scaled(ROW_HEIGHT);
    }

    /** @return the padding above the first row and below the last one, at the inspector's UI scale */
    private int contentPadding() {
        return scaled(6);
    }

    /** @return the full height of the property list, padding included */
    private int contentHeight() {
        int total = contentPadding() * 2;
        for (Row row : rows) {
            total += rowHeight(row) + ROW_GAP;
        }
        return total;
    }

    private int maxScroll() {
        return Math.max(0, contentHeight() - layout.content().height());
    }

    private void scrollBy(double amount) {
        scroll = Math.max(0.0, Math.min(maxScroll(), scroll + amount));
        positionScrolledWidgets();
    }

    private WeaponHudEditorLayout.Rect rowBounds(int index) {
        WeaponHudEditorLayout.Rect content = layout.content();
        int y = content.y() + contentPadding() - (int) Math.round(scroll);
        for (int current = 0; current < index; current++) {
            y += rowHeight(rows.get(current)) + ROW_GAP;
        }
        return new WeaponHudEditorLayout.Rect(content.x(), y, content.width() - 8, rowHeight(rows.get(index)));
    }

    private void positionWidgets() {
        if (layout == null) {
            layout = new WeaponHudEditorLayout(width, height, uiScale);
        }
        scroll = Math.max(0.0, Math.min(maxScroll(), scroll));
        positionFixedWidgets();
        positionScrolledWidgets();
        positionDialogWidgets();
    }

    private void positionFixedWidgets() {
        for (int index = 0; index < tabButtons.length; index++) {
            WeaponHudEditorLayout.Rect bounds = layout.tab(index);
            tabButtons[index].setRectangle(bounds.width(), bounds.height(), bounds.x(), bounds.y());
            tabButtons[index].setTextScale(panelScale());
        }

        WeaponHudEditorLayout.Rect footer = layout.footer();
        int footerGap = 4;
        int third = Math.max(30, (footer.width() - footerGap * 2) / 3);
        int footerHeight = scaled(16);
        int footerY = footer.bottom() - footerHeight - scaled(2);
        saveButton.setRectangle(third, footerHeight, footer.x(), footerY);
        resetButton.setRectangle(third, footerHeight, footer.x() + third + footerGap, footerY);
        cancelButton.setRectangle(Math.max(30, footer.right() - (footer.x() + (third + footerGap) * 2)), footerHeight,
                footer.x() + (third + footerGap) * 2, footerY);
        saveButton.setTextScale(panelScale());
        resetButton.setTextScale(panelScale());
        cancelButton.setTextScale(panelScale());

        WeaponHudEditorLayout.Rect controls = layout.zoomControls();
        boolean narrowPreview = layout.previewPanel().width() < 240;
        int controlGap = 3;
        int x = controls.x();
        zoomOutButton.setRectangle(18, 16, x, controls.y());
        x += 18 + controlGap;
        zoomInButton.setRectangle(18, 16, x, controls.y());
        x += 18 + controlGap;
        zoomResetButton.setRectangle(26, 16, x, controls.y());
        x += 26 + controlGap;
        gridButton.setRectangle(gridLabelWidth(), 16, x, controls.y());
        x += gridLabelWidth() + controlGap;
        uiScaleButton.setRectangle(52, 16, x, controls.y());

        boolean blocked = dialog != Dialog.NONE;
        for (WeaponHudEditorButton button : new WeaponHudEditorButton[]{saveButton, resetButton, cancelButton,
                zoomOutButton, zoomInButton, zoomResetButton, gridButton, uiScaleButton}) {
            button.visible = !blocked && (!narrowPreview || button == saveButton || button == resetButton
                    || button == cancelButton);
        }
        for (WeaponHudEditorButton button : tabButtons) {
            button.visible = !blocked;
        }
    }

    /**
     * @return the width the Grid button needs for its full label at the current inspector scale
     *
     * <p>The toolbar used to give the button a fixed 28 pixels, which truncated the label to "Gr..." once the inspector
     * UI scale grew. Measuring the label keeps the whole word visible without widening every other control.</p>
     */
    private int gridLabelWidth() {
        int text = (int) Math.ceil(font.width("Grid") * panelScale());
        return Math.max(30, text + scaled(16));
    }

    private void positionScrolledWidgets() {
        if (layout == null) {
            return;
        }
        WeaponHudEditorLayout.Rect content = layout.content();
        int boxIndex = 0;
        int buttonIndex = 0;
        int sliderIndex = 0;
        boolean blocked = dialog != Dialog.NONE;
        for (int index = 0; index < rows.size(); index++) {
            Row row = rows.get(index);
            WeaponHudEditorLayout.Rect bounds = rowBounds(index);
            boolean visible = !blocked && bounds.intersects(content) && bounds.y() >= content.y()
                    && bounds.bottom() <= content.bottom();
            switch (row.kind()) {
                case TEXT, NUMBER, COLOR -> {
                    int fieldHeight = scaled(16);
                    int rowPadding = Math.max(1, (bounds.height() - fieldHeight) / 2);
                    if (boxIndex < rowBoxes.size()) {
                        WeaponHudEditorField box = rowBoxes.get(boxIndex++);
                        int labelWidth = rowLabelWidth(content);
                        int fieldX = content.x() + labelWidth;
                        int fieldRight = content.right() - scaled(8);
                        if (row.kind() == RowKind.COLOR) {
                            fieldRight -= scaled(20);
                        }
                        int fieldWidth = Math.max(24, fieldRight - fieldX);
                        // The field itself centres the text, keeps four pixels of horizontal padding and scales its
                        // glyphs with the inspector; the frame is drawn at the same rectangle.
                        box.setTextScale((float) uiScale);
                        box.setFieldBounds(fieldX + 4, bounds.y() + rowPadding,
                                Math.max(16, fieldWidth - 8), fieldHeight);
                        box.setVisible(visible);
                        if (!visible && box.isFocused()) {
                            box.setFocused(false);
                        }
                    }
                    if (row.kind() == RowKind.COLOR && buttonIndex < rowButtons.size()) {
                        WeaponHudEditorButton swatch = rowButtons.get(buttonIndex++);
                        int swatchWidth = scaled(18);
                        swatch.setRectangle(swatchWidth, fieldHeight, content.right() - scaled(8) - swatchWidth,
                                bounds.y() + rowPadding);
                        swatch.visible = visible;
                    }
                }
                case SLIDER -> {
                    if (sliderIndex < rowSliders.size()) {
                        WeaponHudEditorSlider slider = rowSliders.get(sliderIndex++);
                        int labelWidth = rowLabelWidth(content);
                        int fieldX = content.x() + labelWidth;
                        int fieldHeight = scaled(16);
                        slider.setTextScale(panelScale());
                        slider.setRectangle(Math.max(40, content.right() - scaled(8) - fieldX), fieldHeight, fieldX,
                                bounds.y() + Math.max(1, (bounds.height() - fieldHeight) / 2));
                        slider.visible = visible;
                    }
                }
                case STEPPER -> {
                    if (buttonIndex + 1 < rowButtons.size()) {
                        int labelWidth = rowLabelWidth(content);
                        int buttonWidth = Math.max(16, scaled(18));
                        int fieldHeight = scaled(16);
                        int rowTop = bounds.y() + Math.max(1, (bounds.height() - fieldHeight) / 2);
                        int leftX = content.x() + labelWidth;
                        int rightX = content.right() - scaled(8) - buttonWidth;
                        WeaponHudEditorButton minus = rowButtons.get(buttonIndex++);
                        minus.setTextScale(panelScale());
                        minus.setRectangle(buttonWidth, fieldHeight, leftX, rowTop);
                        minus.visible = visible;
                        WeaponHudEditorButton plus = rowButtons.get(buttonIndex++);
                        plus.setTextScale(panelScale());
                        plus.setRectangle(buttonWidth, fieldHeight, rightX, rowTop);
                        plus.visible = visible;
                    }
                }
                case COMPACT_ACTION -> {
                    if (buttonIndex < rowButtons.size()) {
                        WeaponHudEditorButton button = rowButtons.get(buttonIndex++);
                        button.setTextScale(panelScale());
                        int buttonWidth = Math.max(36, scaled(44));
                        int buttonHeight = Math.min(bounds.height(), scaled(18));
                        button.setRectangle(buttonWidth, buttonHeight, content.right() - scaled(8) - buttonWidth,
                                bounds.y() + Math.max(1, (bounds.height() - buttonHeight) / 2));
                        button.visible = visible;
                    }
                }
                case TOGGLE, CYCLE, ACTION, LIST -> {
                    if (buttonIndex < rowButtons.size()) {
                        WeaponHudEditorButton button = rowButtons.get(buttonIndex++);
                        button.setTextScale(panelScale());
                        if (row.kind() == RowKind.LIST) {
                            button.setRectangle(content.width() - scaled(8), bounds.height(), content.x(), bounds.y());
                        } else {
                            int labelWidth = rowLabelWidth(content);
                            int buttonX = content.x() + labelWidth;
                            int buttonHeight = Math.min(bounds.height(), scaled(18));
                            button.setRectangle(Math.max(30, content.right() - scaled(8) - buttonX), buttonHeight,
                                    buttonX, bounds.y() + Math.max(1, (bounds.height() - buttonHeight) / 2));
                        }
                        button.visible = visible;
                    }
                }
                default -> {
                }
            }
        }
        for (; boxIndex < rowBoxes.size(); boxIndex++) {
            rowBoxes.get(boxIndex).visible = false;
        }
        for (; buttonIndex < rowButtons.size(); buttonIndex++) {
            rowButtons.get(buttonIndex).visible = false;
        }
        for (; sliderIndex < rowSliders.size(); sliderIndex++) {
            rowSliders.get(sliderIndex).visible = false;
        }
    }

    // --- rendering -------------------------------------------------------------------------------------------------

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        // The editor owns its background; the live world appears inside the preview viewport only.
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        layout = new WeaponHudEditorLayout(width, height, uiScale);
        WeaponHudEditorTheme.backdrop(graphics, width, height);
        drawPreview(graphics, mouseX, mouseY);
        drawInspector(graphics);
        if (dialog != Dialog.NONE) {
            drawDialog(graphics);
        }
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }

    private void drawPreview(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        WeaponHudEditorLayout.Rect panel = layout.previewPanel();
        String title = "AMMO HUD EDITOR";
        int titleRight = layout.previewPanel().width() < 220 ? layout.previewPanel().right() - 4
                : layout.zoomControls().x();
        int titleWidth = Math.max(40, titleRight - WeaponHudEditorLayout.MARGIN - 12);
        graphics.text(font, WeaponHudEditorTheme.trim(font, title, titleWidth), WeaponHudEditorLayout.MARGIN + 4, 6,
                WeaponHudEditorTheme.ACCENT_LIGHT, true);
        String anchor = document == null ? "Create or open a HUD to begin"
                : displayName() + "  |  " + width + "x" + height + "  |  "
                + document.config().location().key();
        graphics.text(font, WeaponHudEditorTheme.trim(font, anchor, panel.width() - 12), WeaponHudEditorLayout.MARGIN + 4, 16,
                WeaponHudEditorTheme.TEXT_FAINT, false);

        WeaponHudEditorLayout.Rect viewport = layout.previewViewport();
        WeaponHudEditorTheme.viewport(graphics, viewport.x(), viewport.y(), viewport.width(), viewport.height());
        if (document == null || tab == Tab.HEAT) {
            drawEmptyPreview(graphics, viewport);
        } else {
            drawPreviewContents(graphics, viewport, mouseX, mouseY);
        }
        if (uiScaleOpen) {
            drawUiScaleSlider(graphics);
        }
        String hint = "Wheel: zoom at cursor  |  " + panKeyName() + ": pan  |  Drag: move  |  Arrows: nudge"
                + "  |  Ctrl/Shift + Wheel: opacity/size  |  Alt+Arrows: HUD size";
        int hintY = viewport.bottom() - 11;
        graphics.fill(viewport.x() + 1, hintY - 1, viewport.right() - 1, hintY + 9, 0xA00D0814);
        graphics.text(font, WeaponHudEditorTheme.trim(font, hint, viewport.width() - 6), viewport.x() + 3, hintY,
                WeaponHudEditorTheme.TEXT_FAINT, false);
    }

    private String displayName() {
        return document == null ? "" : (document.dirty() ? "* " : "") + document.displayName();
    }

    // --- preview selection handles ------------------------------------------------------------------------------------

    private boolean leftAnchored() {
        WeaponHudConfig.Location location = document.config().location();
        return location == WeaponHudConfig.Location.TOP_LEFT || location == WeaponHudConfig.Location.BOTTOM_LEFT;
    }

    private boolean topAnchored() {
        WeaponHudConfig.Location location = document.config().location();
        return location == WeaponHudConfig.Location.TOP_LEFT || location == WeaponHudConfig.Location.TOP_RIGHT;
    }

    /** @return the edge handle's side length in screen pixels; it grows a little with the preview zoom */
    private int handleSize() {
        return Math.max(12, (int) Math.round(12 * Math.max(0.6, previewTransform().scale())));
    }

    /** @return the visible gap between the rectangle and its handles, in screen pixels */
    private int handleGap() {
        return Math.max(4, (int) Math.round(4 * Math.max(0.6, previewTransform().scale())));
    }

    /**
     * Places one handle on a projected rectangle.
     *
     * <p>The handle's anchor is found by bilinear interpolation inside the projected quad, then pushed outwards along the
     * projected normal by the same gap as the unrotated editor. This is what keeps the resize handles on the visible edge at
     * every zoom and every rotation instead of floating around an axis-aligned box.</p>
     */
    private WeaponHudEditorLayout.Rect handleScreenBounds(ScreenQuad quad, WeaponHudEditorHandles.Handle handle) {
        double[] uv = handleUv(handle);
        HudRotationGeometry.Point[] points = quad.points();
        HudRotationGeometry.Point top = lerp(points[0], points[1], uv[0]);
        HudRotationGeometry.Point bottom = lerp(points[3], points[2], uv[0]);
        HudRotationGeometry.Point anchor = lerp(top, bottom, uv[1]);
        double centerX = (points[0].x() + points[1].x() + points[2].x() + points[3].x()) / 4.0;
        double centerY = (points[0].y() + points[1].y() + points[2].y() + points[3].y()) / 4.0;
        double dx = anchor.x() - centerX;
        double dy = anchor.y() - centerY;
        double length = Math.hypot(dx, dy);
        if (length < 1.0E-6) {
            dx = 0.0;
            dy = -1.0;
            length = 1.0;
        }
        int size = handleSize();
        double distance = handleGap() + size / 2.0;
        int x = (int) Math.round(anchor.x() + dx / length * distance - size / 2.0);
        int y = (int) Math.round(anchor.y() + dy / length * distance - size / 2.0);
        WeaponHudEditorLayout.Rect viewport = layout.previewViewport();
        x = Math.max(viewport.x() + 1, Math.min(viewport.right() - 1 - size, x));
        y = Math.max(viewport.y() + 1, Math.min(viewport.bottom() - 1 - size, y));
        return new WeaponHudEditorLayout.Rect(x, y, size, size);
    }

    private static HudRotationGeometry.Point lerp(HudRotationGeometry.Point from, HudRotationGeometry.Point to,
                                                  double amount) {
        return new HudRotationGeometry.Point((float) (from.x() + (to.x() - from.x()) * amount),
                (float) (from.y() + (to.y() - from.y()) * amount), 0.0F);
    }

    private static double[] handleUv(WeaponHudEditorHandles.Handle handle) {
        return switch (handle) {
            case HUD_HEIGHT, OVERLAY_TOP -> new double[]{0.5, 0.0};
            case HUD_WIDTH, OVERLAY_LEFT -> new double[]{0.0, 0.5};
            case PADDING_X, OVERLAY_RIGHT -> new double[]{1.0, 0.5};
            case PADDING_Y, OVERLAY_BOTTOM -> new double[]{0.5, 1.0};
            case OVERLAY_TOP_LEFT -> new double[]{0.0, 0.0};
            case OVERLAY_TOP_RIGHT -> new double[]{1.0, 0.0};
            case OVERLAY_BOTTOM_LEFT -> new double[]{0.0, 1.0};
            case OVERLAY_BOTTOM_RIGHT -> new double[]{1.0, 1.0};
        };
    }

    /** @return the handle under the cursor on a projected rectangle, or {@code null} */
    private WeaponHudEditorHandles.Handle handleAt(ScreenQuad quad,
                                                   List<WeaponHudEditorHandles.Handle> handles,
                                                   double mouseX, double mouseY) {
        for (WeaponHudEditorHandles.Handle handle : handles) {
            if (handleScreenBounds(quad, handle).contains(mouseX, mouseY)) {
                return handle;
            }
        }
        return null;
    }

    /** @return the property value the handle edits right now */
    private double handleValue(WeaponHudEditorHandles.Handle handle) {
        WeaponHudConfig config = document.config();
        return switch (handle) {
            case HUD_HEIGHT -> config.height();
            case HUD_WIDTH -> config.width();
            case PADDING_X -> config.paddingX();
            case PADDING_Y -> config.paddingY();
            default -> 0.0;
        };
    }

    /**
     * Writes one dragged value through the property's own setter, so its limits and clamping are the same the inspector
     * uses. Only the single property the handle owns is written.
     */
    private void applyHandleValue(WeaponHudEditorHandles.Handle handle, double value) {
        if (document == null) {
            return;
        }
        switch (handle) {
            case HUD_HEIGHT -> document.setSize(document.config().width(), clampDimension(value));
            case HUD_WIDTH -> document.setSize(clampDimension(value), document.config().height());
            case PADDING_X -> document.setPadding(clampPadding(value), document.config().paddingY());
            case PADDING_Y -> document.setPadding(document.config().paddingX(), clampPadding(value));

            default -> {
            }
        }
        syncHandleFields(handle);
    }

    /** Keeps the inspector in step with a handle drag. Stepper rows already draw their live value. */
    private void syncHandleFields(WeaponHudEditorHandles.Handle handle) {
        switch (handle) {
            case HUD_WIDTH -> {
                syncLabeledField("Width", Integer.toString(document.config().width()));
                status("HUD width " + document.config().width(), false);
            }
            case HUD_HEIGHT -> {
                syncLabeledField("Height", Integer.toString(document.config().height()));
                status("HUD height " + document.config().height(), false);
            }
            case PADDING_X -> status("Padding X " + document.config().paddingX(), false);
            case PADDING_Y -> status("Padding Y " + document.config().paddingY(), false);

            default -> {
            }
        }
    }

    /** @return {@code value} clamped to the padding range, rounded to whole pixels */
    private static int clampPadding(double value) {
        if (!Double.isFinite(value)) {
            return 0;
        }
        return Math.max(0, Math.min(4096, (int) Math.round(value)));
    }

    /** Starts a click-and-hold drag of one handle. */
    private void startHandleDrag(WeaponHudEditorHandles.Handle handle, MouseButtonEvent event) {
        float[] local = localPoint(event.x(), event.y(), null);
        double startMouse = WeaponHudEditorHandles.vertical(handle) ? local[1] : local[0];
        handleDrag = new WeaponHudEditorHandles.Drag(handle, handleValue(handle), startMouse);
        status(handleName(handle) + " - drag to resize", false);
    }

    /** Applies the active handle drag for one cursor coordinate in the untransformed HUD plane. */
    private void applyHandleDrag(double mouse) {
        if (handleDrag == null) {
            return;
        }
        double value = handleDrag.value(mouse, 1.0, leftAnchored(), topAnchored());
        applyHandleValue(handleDrag.handle(), value);
    }

    /** Starts a click-and-hold resize of the overlay from one of its edges or corners. */
    private void startOverlayResize(WeaponHudEditorHandles.Handle handle, MouseButtonEvent event) {
        WeaponHudConfig.AlphaOverlay overlay = document.config().alphaOverlay();
        if (overlay == null) {
            return;
        }
        float[] local = localPoint(event.x(), event.y(), null);
        overlayResizeDrag = new WeaponHudEditorHandles.OverlayResizeDrag(handle, overlay.x(), overlay.y(),
                overlay.width(), overlay.height(), local[0], local[1]);
        status(handleName(handle) + " - drag to resize", false);
    }

    /** Applies the active overlay resize for one cursor position; the opposite edge never moves. */
    private void applyOverlayResize(double mouseX, double mouseY) {
        if (overlayResizeDrag == null || document == null) {
            return;
        }
        float[] local = localPoint(mouseX, mouseY, null);
        int[] geometry = overlayResizeDrag.geometry(local[0], local[1], 1.0);
        document.setAlphaOverlayGeometry(geometry[0], geometry[1], geometry[2], geometry[3]);
        WeaponHudConfig.AlphaOverlay overlay = document.config().alphaOverlay();
        syncLabeledField("Overlay X", Integer.toString(overlay.x()));
        syncLabeledField("Overlay Y", Integer.toString(overlay.y()));
        syncLabeledField("Overlay width", Integer.toString(overlay.width()));
        syncLabeledField("Overlay height", Integer.toString(overlay.height()));
        status("Overlay " + overlay.x() + "," + overlay.y() + "  " + overlay.width() + " x " + overlay.height(), false);
    }

    /** @return the label used in the status line while a handle is dragged */
    private static String handleName(WeaponHudEditorHandles.Handle handle) {
        return switch (handle) {
            case HUD_HEIGHT -> "HUD height";
            case HUD_WIDTH -> "HUD width";
            case PADDING_X -> "Padding X";
            case PADDING_Y -> "Padding Y";
            default -> "Overlay";
        };
    }

    /**
     * Draws the selection outline and the draggable edge handles for whichever rectangle is being edited.
     *
     * <p>Main HUD mode shows the four documented handles; overlay mode shows only the two overlay handles. Both modes share
     * the same outline and handle artwork, in the editor's light purple.</p>
     */
    private void drawPreviewSelection(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (document == null) {
            return;
        }
        PreviewTransform transform = previewTransform();
        WeaponHudConfig config = document.config();
        WeaponHudLayout hud = WeaponHudLayout.of(config, transform.virtualWidth(), transform.virtualHeight());
        int outline = WeaponHudEditorTheme.ACCENT_LIGHT;
        ScreenQuad overlay = overlayEditing ? overlayScreenQuad(config, hud, transform) : null;
        if (overlay != null) {
            drawQuadOutline(graphics, overlay, WeaponHudEditorTheme.ACCENT_DARK, 3);
            drawQuadOutline(graphics, overlay, outline, 2);
            for (WeaponHudEditorHandles.Handle handle : WeaponHudEditorHandles.overlayHandles()) {
                WeaponHudEditorLayout.Rect bounds = handleScreenBounds(overlay, handle);
                drawEdgeHandle(graphics, bounds, handle, bounds.contains(mouseX, mouseY));
            }
            String label = "ALPHA OVERLAY";
            int tagWidth = font.width(label) + 8;
            int tagX = Math.max(1, overlay.bounds().x() - 1);
            int tagY = Math.max(1, overlay.bounds().y() - 15);
            WeaponHudEditorTheme.rounded(graphics, tagX, tagY, tagWidth, 12, WeaponHudEditorTheme.ACCENT_DEEP, outline);
            graphics.text(font, label, tagX + 4, tagY + 2, outline, false);
            return;
        }
        ScreenQuad rect = hudScreenQuad(config, hud, transform);
        drawQuadOutline(graphics, rect, WeaponHudEditorTheme.ACCENT_DARK, 2);
        drawQuadOutline(graphics, rect, outline, 1);
        for (WeaponHudEditorHandles.Handle handle : WeaponHudEditorHandles.hudHandles()) {
            WeaponHudEditorLayout.Rect bounds = handleScreenBounds(rect, handle);
            drawEdgeHandle(graphics, bounds, handle, bounds.contains(mouseX, mouseY));
        }
    }

    /**
     * Draws one edge or corner handle from the editor's own built-in artwork.
     *
     * <p>The textures live in {@code arg_weaponry:textures/gui/hud_editor/}, never in a content pack, and every operation has
     * its own directional icon: a vertical double arrow for the height handle, a horizontal one for the width handle, the
     * same arrows with a padding mark for the two padding handles, and a dedicated corner mark per overlay corner. The edge
     * and padding handles have a brighter hover variant; each corner has a single sheet that is drawn upright, so its artwork
     * already points away from the corner it resizes.</p>
     */
    private void drawEdgeHandle(GuiGraphicsExtractor graphics, WeaponHudEditorLayout.Rect bounds,
                                WeaponHudEditorHandles.Handle handle, boolean hovered) {
        Identifier texture = handleTexture(handle, hovered);
        WeaponHudEditorTextures.stretch(graphics, texture, bounds.x(), bounds.y(), bounds.width(), bounds.height());
    }

    /** @return the built-in artwork for one handle and state; a corner always keeps its own sheet */
    private static Identifier handleTexture(WeaponHudEditorHandles.Handle handle, boolean hovered) {
        return switch (handle) {
            case HUD_HEIGHT, OVERLAY_TOP, OVERLAY_BOTTOM -> hovered
                    ? WeaponHudEditorTextures.HANDLE_HEIGHT_HOVER : WeaponHudEditorTextures.HANDLE_HEIGHT;
            case HUD_WIDTH, OVERLAY_LEFT, OVERLAY_RIGHT -> hovered
                    ? WeaponHudEditorTextures.HANDLE_WIDTH_HOVER : WeaponHudEditorTextures.HANDLE_WIDTH;
            case OVERLAY_TOP_LEFT -> WeaponHudEditorTextures.HANDLE_TOP_LEFT_CORNER;
            case OVERLAY_TOP_RIGHT -> WeaponHudEditorTextures.HANDLE_TOP_RIGHT_CORNER;
            case OVERLAY_BOTTOM_LEFT -> WeaponHudEditorTextures.HANDLE_BOTTOM_LEFT_CORNER;
            case OVERLAY_BOTTOM_RIGHT -> WeaponHudEditorTextures.HANDLE_BOTTOM_RIGHT_CORNER;
            case PADDING_X -> hovered ? WeaponHudEditorTextures.HANDLE_PADDING_X_HOVER
                    : WeaponHudEditorTextures.HANDLE_PADDING_X;
            case PADDING_Y -> hovered ? WeaponHudEditorTextures.HANDLE_PADDING_Y_HOVER
                    : WeaponHudEditorTextures.HANDLE_PADDING_Y;
        };
    }

    /** @return the pan binding's display name, so the preview hint always shows the current key or button */
    private static String panKeyName() {
        try {
            String name = WeaponHudEditorKey.PAN_KEY.getTranslatedKeyMessage().getString();
            return name == null || name.isBlank() ? "Middle mouse" : name;
        } catch (RuntimeException exception) {
            return "Middle mouse";
        }
    }

    private void drawEmptyPreview(GuiGraphicsExtractor graphics, WeaponHudEditorLayout.Rect viewport) {
        int virtualWidth = Math.max(160, width);
        int virtualHeight = Math.max(90, height);
        double scale = WeaponHudEditorGeometry.previewScale(viewport.width(), viewport.height(), virtualWidth,
                virtualHeight, 1.0);
        int contentWidth = Math.max(8, (int) Math.round(virtualWidth * scale));
        int contentHeight = Math.max(8, (int) Math.round(virtualHeight * scale));
        int originX = viewport.x() + (viewport.width() - contentWidth) / 2;
        int originY = viewport.y() + (viewport.height() - contentHeight) / 2;
        drawSimulatedCanvas(graphics, originX, originY, contentWidth, contentHeight, scale, virtualWidth, virtualHeight);
        String title = tab == Tab.HEAT ? "Heat UI is not available yet" : "No HUD document open";
        String detail = tab == Tab.HEAT
                ? "Ammo UI remains editable on the other tab."
                : "Create or open a HUD.";
        int centerY = viewport.y() + viewport.height() / 2 - 12;
        graphics.centeredText(font, title, viewport.x() + viewport.width() / 2, centerY,
                WeaponHudEditorTheme.ACCENT_LIGHT);
        graphics.centeredText(font, WeaponHudEditorTheme.trim(font, detail, viewport.width() - 20),
                viewport.x() + viewport.width() / 2, centerY + 14, WeaponHudEditorTheme.TEXT_MUTED);
    }

    private void drawPreviewContents(GuiGraphicsExtractor graphics, WeaponHudEditorLayout.Rect viewport,
                                    int mouseX, int mouseY) {
        PreviewTransform transform = previewTransform();
        int virtualWidth = transform.virtualWidth();
        int virtualHeight = transform.virtualHeight();
        double scale = transform.scale();
        int originX = transform.originX();
        int originY = transform.originY();
        int contentWidth = Math.max(8, (int) Math.round(virtualWidth * scale));
        int contentHeight = Math.max(8, (int) Math.round(virtualHeight * scale));

        graphics.enableScissor(viewport.x(), viewport.y(), viewport.right(), viewport.bottom());
        drawSimulatedCanvas(graphics, originX, originY, contentWidth, contentHeight, scale, virtualWidth, virtualHeight);

        WeaponHudData data = previewData();
        WeaponHudConfig config = document.config();
        if (!config.enabled()) {
            graphics.centeredText(font, "HUD disabled", viewport.x() + viewport.width() / 2,
                    viewport.y() + viewport.height() / 2, WeaponHudEditorTheme.WARNING);
            graphics.disableScissor();
            return;
        }
        WeaponHudLayout hud = WeaponHudLayout.of(config, virtualWidth, virtualHeight);
        ScreenRectangle clip = new ScreenRectangle(viewport.x(), viewport.y(), viewport.width(), viewport.height());
        graphics.pose().pushMatrix();
        graphics.pose().translate(originX, originY);
        graphics.pose().scale((float) scale, (float) scale);
        try {
            WeaponHudRenderer.drawDocument(graphics, config, hud, data, document.pack(), 1.0 / 60.0, previewAiming,
                    clip);
        } catch (RuntimeException exception) {
            status("Preview failed: " + exception.getMessage(), true);
        } finally {
            graphics.pose().popMatrix();
        }
        if (overlayEditing && config.alphaOverlay() != null) {
            // Overlay editing dims everything else, then redraws the overlay at full brightness on top: the preview only,
            // never the document's transparency values.
            graphics.fill(viewport.x(), viewport.y(), viewport.right(), viewport.bottom(),
                    WeaponHudEditorPreviewMode.scrim(overlayEditing, true));
            graphics.pose().pushMatrix();
            graphics.pose().translate(originX, originY);
            graphics.pose().scale((float) scale, (float) scale);
            try {
                WeaponHudRenderer.drawAlphaOverlay(graphics, config, hud, document.pack(), clip);
            } catch (RuntimeException exception) {
                status("Overlay preview failed: " + exception.getMessage(), true);
            } finally {
                graphics.pose().popMatrix();
            }
        } else {
            drawSelectionHints(graphics, config, hud, data, originX, originY, scale);
            drawRotationGizmos(graphics, config, hud, data, mouseX, mouseY);
        }
        drawPreviewSelection(graphics, mouseX, mouseY);
        graphics.disableScissor();
    }

    private WeaponHudData previewData() {
        int ammo = previewAmmoEmpty || selected == Target.LOW_AMMO ? 0 : previewLowAmmo ? 2 : 24;
        boolean reloading = previewReloading || selected == Target.RELOADING;
        return new WeaponHudData(ammo, 30, previewAmmoEmpty ? 0 : 120, "auto", reloading, false);
    }

    /**
     * The reference editor's simulated Minecraft screen: a dark 2D canvas, grid, centre guides and a vanilla-style
     * nine-slot hotbar. No world frame, terrain, sky, entities or first-person geometry is involved.
     */
    private void drawSimulatedCanvas(GuiGraphicsExtractor graphics, int x, int y, int width, int height, double scale,
                                     int virtualWidth, int virtualHeight) {
        graphics.fill(x, y, x + width, y + height, 0xF01A1624);
        if (showGrid) {
            drawGrid(graphics, x, y, width, height, scale);
        }
        int centerX = x + width / 2;
        int centerY = y + height / 2;
        graphics.fill(centerX, y, centerX + 1, y + height, 0x557A4EAA);
        graphics.fill(x, centerY, x + width, centerY + 1, 0x557A4EAA);

        int hotbarWidth = Math.max(36, (int) Math.round(182 * scale));
        int hotbarHeight = Math.max(6, (int) Math.round(22 * scale));
        int hotbarLeft = centerX - hotbarWidth / 2;
        int hotbarTop = y + height - Math.max(4, (int) Math.round(6 * scale)) - hotbarHeight;
        graphics.fill(hotbarLeft, hotbarTop, hotbarLeft + hotbarWidth, hotbarTop + hotbarHeight, 0xB30B0812);
        graphics.outline(hotbarLeft, hotbarTop, hotbarWidth, hotbarHeight, 0xFF693E86);
        for (int slot = 0; slot < 9; slot++) {
            int slotSize = Math.max(3, (int) Math.round(16 * scale));
            int slotGap = Math.max(1, (int) Math.round(2 * scale));
            int slotLeft = hotbarLeft + Math.max(1, (int) Math.round(3 * scale)) + slot * (slotSize + slotGap);
            int slotTop = hotbarTop + Math.max(1, (int) Math.round(3 * scale));
            graphics.fill(slotLeft, slotTop, slotLeft + slotSize, slotTop + slotSize, 0x334E3170);
            graphics.outline(slotLeft, slotTop, slotSize, slotSize, slot == 0 ? 0xFFE0C4FF : 0x776C4A8E);
        }

        int arm = Math.max(1, (int) Math.round(4 * scale));
        int gap = Math.max(1, (int) Math.round(2 * scale));
        int white = 0xCCF3ECFF;
        graphics.fill(centerX - arm - gap, centerY, centerX - gap, centerY + 1, white);
        graphics.fill(centerX + gap, centerY, centerX + arm + gap, centerY + 1, white);
        graphics.fill(centerX, centerY - arm - gap, centerX + 1, centerY - gap, white);
        graphics.fill(centerX, centerY + gap, centerX + 1, centerY + arm + gap, white);
    }

    private void drawGrid(GuiGraphicsExtractor graphics, int x, int y, int width, int height, double scale) {
        int step = Math.max(8, (int) Math.round(32 * scale));
        for (int px = x + step; px < x + width; px += step) {
            graphics.fill(px, y, px + 1, y + height, 0x244E3170);
        }
        for (int py = y + step; py < y + height; py += step) {
            graphics.fill(x, py, x + width, py + 1, 0x244E3170);
        }
    }

    private void drawSelectionHints(GuiGraphicsExtractor graphics, WeaponHudConfig config, WeaponHudLayout hud,
                                    WeaponHudData data, int originX, int originY, double scale) {
        PreviewTransform transform = new PreviewTransform(originX, originY, scale,
                Math.max(160, width), Math.max(90, height));
        for (Target target : targets) {
            ScreenQuad quad = targetScreenQuad(target, config, hud, data, transform);
            WeaponHudEditorLayout.Rect bounds = quad.bounds();
            boolean chosen = target == selected;
            boolean enabled = targetEnabled(target);
            if (!chosen) {
                if (enabled) {
                    drawQuadOutline(graphics, quad, 0x554E3170, 1);
                }
                continue;
            }
            if (!enabled) {
                // A hidden element keeps its configuration but loses every handle, so it can never be dragged by accident.
                continue;
            }
            int color = WeaponHudEditorTheme.ACCENT_LIGHT;
            if (HudRotationGeometry.identity(config.rotation()) && HudRotationGeometry.identity(targetRotation(target))) {
                graphics.fill(bounds.x(), bounds.y(), bounds.right(), bounds.bottom(), 0x33B66CFF);
            }
            drawQuadOutline(graphics, quad, 0x66000000, 3);
            drawQuadOutline(graphics, quad, color, 2);
            for (HudRotationGeometry.Point point : quad.points()) {
                drawHandle(graphics, (int) Math.round(point.x()) - 2, (int) Math.round(point.y()) - 2, color);
            }
            int tagWidth = font.width(target.label()) + 8;
            int tagX = Math.min(bounds.right() - tagWidth, Math.max(bounds.x() - 2, bounds.x()));
            int tagY = Math.max(originY + 1, bounds.y() - 16);
            WeaponHudEditorTheme.rounded(graphics, tagX, tagY, tagWidth, 12, WeaponHudEditorTheme.ACCENT_DEEP,
                    WeaponHudEditorTheme.ACCENT);
            graphics.text(font, target.label(), tagX + 4, tagY + 2, color, false);
        }
    }

    /** Draws a projected selection quad as screen-space line segments, so rotated outlines follow the geometry. */
    private void drawQuadOutline(GuiGraphicsExtractor graphics, ScreenQuad quad, int color, int thickness) {
        HudRotationGeometry.Point[] points = quad.points();
        for (int index = 0; index < points.length; index++) {
            HudRotationGeometry.Point from = points[index];
            HudRotationGeometry.Point to = points[(index + 1) % points.length];
            drawLine(graphics, from.x(), from.y(), to.x(), to.y(), color, thickness);
        }
    }

    private void drawLine(GuiGraphicsExtractor graphics, double x0, double y0, double x1, double y1, int color,
                          int thickness) {
        int steps = Math.max(1, (int) Math.ceil(Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0))));
        int size = Math.max(1, thickness);
        for (int step = 0; step <= steps; step++) {
            double t = (double) step / steps;
            int x = (int) Math.round(x0 + (x1 - x0) * t);
            int y = (int) Math.round(y0 + (y1 - y0) * t);
            graphics.fill(x - size / 2, y - size / 2, x - size / 2 + size, y - size / 2 + size, color);
        }
    }

    private void drawRotationGizmos(GuiGraphicsExtractor graphics, WeaponHudConfig config, WeaponHudLayout hud,
                                    WeaponHudData data, int mouseX, int mouseY) {
        PreviewTransform transform = previewTransform();
        if (config.rotation() != null) {
            Matrix4f model = globalModel(config, hud);
            float virtualX = hud.x() + hud.width() / 2.0F;
            float virtualY = hud.y() + hud.height() / 2.0F;
            HudRotationGeometry.Point pivot = projectedPoint(model, virtualX, virtualY, transform);
            drawGizmo(graphics, config.rotation(), model, virtualX, virtualY, pivot.x(), pivot.y(), true, mouseX,
                    mouseY);
        }
        if (selected != null && targetEnabled(selected)) {
            WeaponHudConfig.Rotation rotation = targetRotation(selected);
            if (rotation != null) {
                VirtualBounds bounds = targetVirtualBounds(selected, config, hud, data);
                Matrix4f model = targetModel(selected, config, hud, data);
                float virtualX = (float) bounds.centerX();
                float virtualY = (float) bounds.centerY();
                HudRotationGeometry.Point pivot = projectedPoint(model, virtualX, virtualY, transform);
                drawGizmo(graphics, rotation, model, virtualX, virtualY, pivot.x(), pivot.y(), false, mouseX, mouseY);
            }
        }
    }

    private void drawGizmo(GuiGraphicsExtractor graphics, WeaponHudConfig.Rotation rotation, Matrix4f model,
                           float virtualX, float virtualY, double pivotX, double pivotY, boolean global, int mouseX,
                           int mouseY) {
        PreviewTransform transform = previewTransform();
        int radius = Math.max(18, Math.min(38, (int) Math.round(24 * transform.scale())));
        int xColor = 0xFFFF6B6B;
        int yColor = 0xFF7CFF9B;
        int zColor = global ? 0xFFE0C4FF : 0xFF6BB5FF;
        boolean flat = rotation.type() == WeaponHudConfig.RotationType.TWO_D;
        double xEndX = pivotX;
        double xEndY = pivotY;
        double yEndX = pivotX;
        double yEndY = pivotY;
        if (!flat) {
            float extent = radius / (float) Math.max(0.01, transform.scale());
            HudRotationGeometry.Point xEnd = projectedPoint(model, virtualX + extent, virtualY, transform);
            HudRotationGeometry.Point yEnd = projectedPoint(model, virtualX, virtualY + extent, transform);
            xEndX = xEnd.x();
            xEndY = xEnd.y();
            yEndX = yEnd.x();
            yEndY = yEnd.y();
            drawLine(graphics, pivotX, pivotY, xEndX, xEndY, xColor, 1);
            drawLine(graphics, pivotX, pivotY, yEndX, yEndY, yColor, 1);
            drawLine(graphics, pivotX, pivotY, pivotX + radius * 0.72, pivotY + radius * 0.72, zColor, 1);
            drawGizmoHandle(graphics, xEndX, xEndY, xColor, mouseX, mouseY);
            drawGizmoHandle(graphics, yEndX, yEndY, yColor, mouseX, mouseY);
        } else {
            drawCircle(graphics, pivotX, pivotY, radius * 0.75, zColor);
        }
        double zX = flat ? pivotX + radius * 0.75 : pivotX + radius * 0.72;
        double zY = flat ? pivotY : pivotY + radius * 0.72;
        drawGizmoHandle(graphics, zX, zY, zColor, mouseX, mouseY);
        graphics.fill((int) Math.round(pivotX) - 1, (int) Math.round(pivotY) - 1,
                (int) Math.round(pivotX) + 2, (int) Math.round(pivotY) + 2, 0xFF0D0814);
    }

    private void drawGizmoHandle(GuiGraphicsExtractor graphics, double x, double y, int color, int mouseX,
                                 int mouseY) {
        int roundedX = (int) Math.round(x);
        int roundedY = (int) Math.round(y);
        boolean hovered = Math.hypot(mouseX - x, mouseY - y) <= 8.0;
        drawHandle(graphics, roundedX - 2, roundedY - 2, hovered ? 0xFFFFFFFF : color);
    }

    private void drawCircle(GuiGraphicsExtractor graphics, double centerX, double centerY, double radius, int color) {
        int segments = 32;
        double previousX = centerX + radius;
        double previousY = centerY;
        for (int index = 1; index <= segments; index++) {
            double angle = Math.PI * 2.0 * index / segments;
            double nextX = centerX + Math.cos(angle) * radius;
            double nextY = centerY + Math.sin(angle) * radius;
            drawLine(graphics, previousX, previousY, nextX, nextY, color, 1);
            previousX = nextX;
            previousY = nextY;
        }
    }

    /**
     * @return the gizmo control under the cursor, or {@code null}. Individual controls win over the global ring when they
     * overlap, because the creator selected an element deliberately before reaching for it.
     */
    private RotationGizmoDrag gizmoAt(double mouseX, double mouseY) {
        if (document == null || overlayEditing) {
            return null;
        }
        PreviewTransform transform = previewTransform();
        WeaponHudConfig config = document.config();
        WeaponHudLayout hud = WeaponHudLayout.of(config, transform.virtualWidth(), transform.virtualHeight());
        WeaponHudData data = previewData();
        if (selected != null && targetEnabled(selected)) {
            WeaponHudConfig.Rotation rotation = targetRotation(selected);
            if (rotation != null) {
                VirtualBounds bounds = targetVirtualBounds(selected, config, hud, data);
                Matrix4f model = targetModel(selected, config, hud, data);
                float virtualX = (float) bounds.centerX();
                float virtualY = (float) bounds.centerY();
                HudRotationGeometry.Point pivot = projectedPoint(model, virtualX, virtualY, transform);
                RotationGizmoDrag drag = gizmoAt(rotation, model, virtualX, virtualY, pivot.x(), pivot.y(), false,
                        mouseX, mouseY);
                if (drag != null) {
                    return drag;
                }
            }
        }
        if (config.rotation() != null) {
            Matrix4f model = globalModel(config, hud);
            float virtualX = hud.x() + hud.width() / 2.0F;
            float virtualY = hud.y() + hud.height() / 2.0F;
            HudRotationGeometry.Point pivot = projectedPoint(model, virtualX, virtualY, transform);
            return gizmoAt(config.rotation(), model, virtualX, virtualY, pivot.x(), pivot.y(), true, mouseX, mouseY);
        }
        return null;
    }

    private RotationGizmoDrag gizmoAt(WeaponHudConfig.Rotation rotation, Matrix4f model, float virtualX,
                                      float virtualY, double pivotX, double pivotY, boolean global,
                                      double mouseX, double mouseY) {
        PreviewTransform transform = previewTransform();
        int radius = Math.max(18, Math.min(38, (int) Math.round(24 * transform.scale())));
        boolean flat = rotation.type() == WeaponHudConfig.RotationType.TWO_D;
        if (!flat) {
            float extent = radius / (float) Math.max(0.01, transform.scale());
            HudRotationGeometry.Point xEnd = projectedPoint(model, virtualX + extent, virtualY, transform);
            HudRotationGeometry.Point yEnd = projectedPoint(model, virtualX, virtualY + extent, transform);
            if (Math.hypot(mouseX - xEnd.x(), mouseY - xEnd.y()) <= 9.0) {
                return new RotationGizmoDrag(global, 0, mouseX, mouseY, rotation);
            }
            if (Math.hypot(mouseX - yEnd.x(), mouseY - yEnd.y()) <= 9.0) {
                return new RotationGizmoDrag(global, 1, mouseX, mouseY, rotation);
            }
        }
        double zX = flat ? pivotX + radius * 0.75 : pivotX + radius * 0.72;
        double zY = flat ? pivotY : pivotY + radius * 0.72;
        if (Math.hypot(mouseX - zX, mouseY - zY) <= 9.0) {
            return new RotationGizmoDrag(global, 2, mouseX, mouseY, rotation);
        }
        return null;
    }

    private void applyRotationDrag(double mouseX, double mouseY) {
        if (rotationDrag == null) {
            return;
        }
        double deltaX = mouseX - rotationDrag.startMouseX();
        double deltaY = mouseY - rotationDrag.startMouseY();
        double delta = switch (rotationDrag.axis()) {
            case 0 -> -deltaY;
            case 1 -> deltaX;
            default -> deltaX - deltaY;
        };
        WeaponHudConfig.Rotation start = rotationDrag.start();
        double value = switch (rotationDrag.axis()) {
            case 0 -> start.xAxis();
            case 1 -> start.yAxis();
            default -> start.zAxis();
        } + delta * 0.5;
        value = Math.max(-WeaponHudConfig.Rotation.MAX_ANGLE, Math.min(WeaponHudConfig.Rotation.MAX_ANGLE, value));
        WeaponHudConfig.Rotation updated = switch (rotationDrag.axis()) {
            case 0 -> start.withXAxis(value);
            case 1 -> start.withYAxis(value);
            default -> start.withZAxis(value);
        };
        applyRotation(rotationDrag.global(), updated);
        syncRotationFields();
        status((rotationDrag.global() ? "HUD " : selected.label() + " ")
                + (rotationDrag.axis() == 0 ? "X" : rotationDrag.axis() == 1 ? "Y" : "Z") + " " + trimNumber(value)
                + " degrees", false);
    }

    /**
     * Refreshes the numeric axis fields while the gizmo is dragged. The global rows are built before the selected-element
     * rows, so the first matching set belongs to whichever rotation exists first; using each block's own value avoids a
     * stale closure and keeps the fields and the preview in lockstep.
     */
    private void syncRotationFields() {
        WeaponHudConfig.Rotation global = document == null ? null : document.config().rotation();
        WeaponHudConfig.Rotation target = targetRotation(selected);
        boolean globalSeen = false;
        for (int index = 0; index < rows.size(); index++) {
            Row row = rows.get(index);
            String label = row.label();
            if (!"X axis".equals(label) && !"Y axis".equals(label) && !"Z axis".equals(label)) {
                continue;
            }
            WeaponHudConfig.Rotation rotation;
            if (global != null && !globalSeen) {
                rotation = global;
                if ("Z axis".equals(label)) {
                    globalSeen = true;
                }
            } else {
                rotation = target;
            }
            if (rotation == null) {
                continue;
            }
            int boxIndex = boxIndexForRow(index);
            if (boxIndex < 0 || boxIndex >= rowBoxes.size()) {
                continue;
            }
            double value = "X axis".equals(label) ? rotation.xAxis()
                    : "Y axis".equals(label) ? rotation.yAxis() : rotation.zAxis();
            settingFields = true;
            rowBoxes.get(boxIndex).setValue(trimNumber(value));
            settingFields = false;
        }
    }

    private void drawHandle(GuiGraphicsExtractor graphics, int x, int y, int color) {
        graphics.fill(x - 1, y - 1, x + 6, y + 6, 0xFF0D0814);
        graphics.fill(x, y, x + 5, y + 5, color);
    }

    /** One projected quad in preview-screen pixels, with the axis-aligned bounds used by labels and legacy hit tests. */
    private record ScreenQuad(HudRotationGeometry.Point[] points, WeaponHudEditorLayout.Rect bounds) {

        boolean contains(double x, double y) {
            return HudRotationGeometry.contains(new HudRotationGeometry.Quad(points[0], points[1], points[2],
                    points[3]), x, y);
        }
    }

    /** The untransformed rectangle of one target, in HUD/preview coordinates. */
    private record VirtualBounds(double x, double y, double width, double height) {

        double centerX() {
            return x + width / 2.0;
        }

        double centerY() {
            return y + height / 2.0;
        }

        double extent() {
            return Math.max(1.0, Math.max(width, height));
        }
    }

    private VirtualBounds targetVirtualBounds(Target target, WeaponHudConfig config, WeaponHudLayout hud,
                                              WeaponHudData data) {
        if (target.isNotification()) {
            WeaponHudConfig.TextBlock block = document.block(target);
            int width = Math.max(4, font.width(block.text()));
            int anchorX = hud.notificationAnchorX(block);
            int left = WeaponHudLayout.anchorLeft(anchorX, width, block.size(), block.anchor());
            return new VirtualBounds(left, hud.notificationAnchorY(block),
                    Math.max(4, width * block.size()), Math.max(8, 9 * block.size()));
        }
        WeaponHudConfig.Element element = document.element(target);
        String text = elementText(target, config, data);
        double width = element.digitalStyle() && WeaponHudDigitalFont.supports(text)
                ? WeaponHudDigitalFont.width(text, element.size())
                : font.width(text) * element.size();
        return new VirtualBounds(hud.elementX(element), hud.elementY(element), Math.max(4, width),
                Math.max(8, font.lineHeight * element.size()));
    }

    private static String targetKey(Target target) {
        return switch (target) {
            case AMMO_COUNTER -> "ammo_counter";
            case RESERVE_AMMO -> "reserve_ammo";
            case FIRE_MODE -> "fireModeText";
            case RELOADING -> "reloading_text";
            case LOW_AMMO -> "low_ammo_text_on_crosshair";
        };
    }

    private Matrix4f globalModel(WeaponHudConfig config, WeaponHudLayout hud) {
        WeaponHudConfig.Rotation rotation = config.rotation();
        if (HudRotationGeometry.identity(rotation)) {
            return new Matrix4f();
        }
        return HudRotationGeometry.projectedModel(rotation, hud.x() + hud.width() / 2.0F,
                hud.y() + hud.height() / 2.0F, Math.max(hud.width(), hud.height()));
    }

    private Matrix4f targetModel(Target target, WeaponHudConfig config, WeaponHudLayout hud, WeaponHudData data) {
        VirtualBounds bounds = targetVirtualBounds(target, config, hud, data);
        WeaponHudConfig.Rotation global = config.rotation();
        if (global != null && global.excludes(targetKey(target))) {
            global = null;
        }
        return HudRotationGeometry.compose(global, hud.x() + hud.width() / 2.0F,
                hud.y() + hud.height() / 2.0F, Math.max(hud.width(), hud.height()), targetRotation(target),
                (float) bounds.centerX(), (float) bounds.centerY(), (float) bounds.extent());
    }

    private ScreenQuad targetScreenQuad(Target target, WeaponHudConfig config, WeaponHudLayout hud,
                                        WeaponHudData data, PreviewTransform transform) {
        VirtualBounds bounds = targetVirtualBounds(target, config, hud, data);
        HudRotationGeometry.Quad quad = HudRotationGeometry.quad(targetModel(target, config, hud, data),
                (float) bounds.x(), (float) bounds.y(), (float) bounds.width(), (float) bounds.height());
        return screenQuad(quad, transform);
    }

    private ScreenQuad hudScreenQuad(WeaponHudConfig config, WeaponHudLayout hud, PreviewTransform transform) {
        HudRotationGeometry.Quad quad = HudRotationGeometry.quad(globalModel(config, hud), hud.x(), hud.y(),
                hud.width(), hud.height());
        return screenQuad(quad, transform);
    }

    private ScreenQuad overlayScreenQuad(WeaponHudConfig config, WeaponHudLayout hud, PreviewTransform transform) {
        WeaponHudConfig.AlphaOverlay overlay = config.alphaOverlay();
        if (overlay == null) {
            return null;
        }
        HudRotationGeometry.Quad quad = HudRotationGeometry.quad(globalModel(config, hud), hud.x() + overlay.x(),
                hud.y() + overlay.y(), overlay.width(), overlay.height());
        return screenQuad(quad, transform);
    }

    private HudRotationGeometry.Point projectedPoint(Matrix4f model, float x, float y, PreviewTransform transform) {
        HudRotationGeometry.Point point = HudRotationGeometry.project(model, x, y);
        return new HudRotationGeometry.Point((float) (transform.originX() + point.x() * transform.scale()),
                (float) (transform.originY() + point.y() * transform.scale()), point.z());
    }

    private ScreenQuad screenQuad(HudRotationGeometry.Quad quad, PreviewTransform transform) {
        HudRotationGeometry.Point[] screen = new HudRotationGeometry.Point[4];
        for (int index = 0; index < 4; index++) {
            HudRotationGeometry.Point point = quad.points()[index];
            screen[index] = new HudRotationGeometry.Point(
                    (float) (transform.originX() + point.x() * transform.scale()),
                    (float) (transform.originY() + point.y() * transform.scale()),
                    point.z());
        }
        double minX = Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        for (HudRotationGeometry.Point point : screen) {
            minX = Math.min(minX, point.x());
            minY = Math.min(minY, point.y());
            maxX = Math.max(maxX, point.x());
            maxY = Math.max(maxY, point.y());
        }
        WeaponHudEditorLayout.Rect bounds = new WeaponHudEditorLayout.Rect(
                (int) Math.floor(minX), (int) Math.floor(minY),
                Math.max(1, (int) Math.ceil(maxX - minX)), Math.max(1, (int) Math.ceil(maxY - minY)));
        return new ScreenQuad(screen, bounds);
    }

    private String elementText(Target target, WeaponHudConfig config, WeaponHudData data) {
        return switch (target) {
            case AMMO_COUNTER -> data.ammoText();
            case RESERVE_AMMO -> data.reserveText();
            case FIRE_MODE -> data.fireModeLabel(config.fireModeLabels());
            default -> "";
        };
    }

    private void drawInspector(GuiGraphicsExtractor graphics) {
        WeaponHudEditorLayout.Rect panel = layout.inspector();
        WeaponHudEditorTheme.panel(graphics, panel.x(), panel.y(), panel.width(), panel.height());
        // A single accent hairline, not a second frame around the column.
        graphics.fill(panel.x(), panel.y(), panel.x() + 1, panel.bottom(), WeaponHudEditorTheme.ACCENT_DARK);

        WeaponHudEditorLayout.Rect content = layout.content();
        graphics.fill(content.x(), content.y(), content.right(), content.bottom(), 0xF00E0916);
        graphics.enableScissor(content.x(), content.y(), content.right(), content.bottom());
        for (int index = 0; index < rows.size(); index++) {
            WeaponHudEditorLayout.Rect bounds = rowBounds(index);
            if (!bounds.intersects(content) || bounds.y() < content.y() || bounds.bottom() > content.bottom()) {
                continue;
            }
            drawRow(graphics, rows.get(index), bounds, content);
        }
        graphics.disableScissor();
        drawScrollbar(graphics, content);
        drawFooter(graphics);
    }

    private void positionDialogWidgets() {
        boolean blocked = dialog != Dialog.NONE;
        for (WeaponHudEditorButton button : dialogButtons) {
            button.visible = blocked;
        }
        for (WeaponHudEditorButton button : dialogRows) {
            button.visible = dialog == Dialog.OPEN || dialog == Dialog.EXPORT_PACK || dialog == Dialog.FONT
                    || dialog == Dialog.TEXTURE || dialog == Dialog.EXCLUSIONS;
        }
        for (WeaponHudEditorField box : dialogFields) {
            box.visible = blocked;
        }
        if (!blocked) {
            return;
        }
        WeaponHudEditorLayout.Rect panel = dialogBounds();
        int footerY = panel.bottom() - 26;
        switch (dialog) {
            case CREATE -> {
                if (namespaceBox != null) {
                    namespaceBox.setFieldBounds(panel.x() + 20, panel.y() + 63, panel.width() - 40, 18);
                }
                if (promptBox != null) {
                    promptBox.setFieldBounds(panel.x() + 20, panel.y() + 108, panel.width() - 40, 18);
                }
                if (dialogButtons.size() >= 2) {
                    int buttonWidth = (panel.width() - 36) / 2;
                    dialogButtons.get(0).setRectangle(buttonWidth, 20, panel.x() + 16, footerY);
                    dialogButtons.get(1).setRectangle(buttonWidth, 20, panel.x() + panel.width() - 16 - buttonWidth,
                            footerY);
                }
            }
            case OPEN -> {
                int listTop = panel.y() + 50;
                int listBottom = panel.bottom() - 36;
                int rowHeight = 22;
                for (int index = 0; index < dialogRows.size(); index++) {
                    WeaponHudEditorButton row = dialogRows.get(index);
                    int y = listTop + index * rowHeight - (int) Math.round(dialogScroll);
                    row.setRectangle(panel.width() - 32, 20, panel.x() + 16, y);
                    row.visible = y >= listTop && y + 20 <= listBottom;
                }
                if (!dialogButtons.isEmpty()) {
                    dialogButtons.getFirst().setRectangle(panel.width() - 32, 20, panel.x() + 16, footerY);
                }
            }
            case TEXTURE -> {
                int listTop = panel.y() + 50;
                int listBottom = panel.bottom() - 100;
                int rowHeight = 22;
                for (int index = 0; index < dialogRows.size(); index++) {
                    WeaponHudEditorButton row = dialogRows.get(index);
                    int y = listTop + index * rowHeight - (int) Math.round(dialogScroll);
                    row.setRectangle(panel.width() - 32, 20, panel.x() + 16, y);
                    row.visible = y >= listTop && y + 20 <= listBottom;
                }
                if (dialogButtons.size() >= 2) {
                    int buttonWidth = (panel.width() - 36) / 2;
                    dialogButtons.get(0).setRectangle(buttonWidth, 20, panel.x() + 16, footerY);
                    dialogButtons.get(1).setRectangle(buttonWidth, 20, panel.x() + panel.width() - 16 - buttonWidth,
                            footerY);
                }
            }
            case EXPORT -> {
                int half = (panel.width() - 44) / 2;
                if (dialogButtons.size() >= 3) {
                    dialogButtons.get(0).setRectangle(half, 24, panel.x() + 16, panel.y() + 64);
                    dialogButtons.get(1).setRectangle(half, 24, panel.x() + 28 + half, panel.y() + 64);
                    dialogButtons.get(2).setRectangle(panel.width() - 32, 20, panel.x() + 16, footerY);
                }
                if (exportNameBox != null) {
                    exportNameBox.setFieldBounds(panel.x() + 80, panel.y() + 102, panel.width() - 100, 18);
                }
            }
            case EXPORT_PACK -> {
                int listTop = panel.y() + 50;
                int listBottom = panel.y() + panel.height() - 72;
                int rowHeight = 22;
                for (int index = 0; index < dialogRows.size(); index++) {
                    WeaponHudEditorButton row = dialogRows.get(index);
                    int y = listTop + index * rowHeight - (int) Math.round(dialogScroll);
                    row.setRectangle(panel.width() - 32, 20, panel.x() + 16, y);
                    row.visible = y >= listTop && y + 20 <= listBottom;
                }
                if (exportNameBox != null) {
                    exportNameBox.setFieldBounds(panel.x() + 80, panel.y() + panel.height() - 62,
                            panel.width() - 100, 18);
                }
                if (dialogButtons.size() >= 2) {
                    int buttonWidth = (panel.width() - 36) / 2;
                    dialogButtons.get(0).setRectangle(buttonWidth, 20, panel.x() + 16, footerY);
                    dialogButtons.get(1).setRectangle(buttonWidth, 20, panel.x() + panel.width() - 16 - buttonWidth,
                            footerY);
                }
            }
            case OVERWRITE -> {
                if (dialogButtons.size() >= 3) {
                    int buttonWidth = (panel.width() - 48) / 3;
                    dialogButtons.get(0).setRectangle(buttonWidth, 20, panel.x() + 16, footerY);
                    dialogButtons.get(1).setRectangle(buttonWidth, 20, panel.x() + 20 + buttonWidth, footerY);
                    dialogButtons.get(2).setRectangle(buttonWidth, 20, panel.x() + 24 + buttonWidth * 2, footerY);
                }
            }
            case DISCARD -> {
                if (dialogButtons.size() >= 2) {
                    int buttonWidth = (panel.width() - 36) / 2;
                    dialogButtons.get(0).setRectangle(buttonWidth, 20, panel.x() + 16, footerY);
                    dialogButtons.get(1).setRectangle(buttonWidth, 20, panel.x() + panel.width() - 16 - buttonWidth,
                            footerY);
                }
            }
            case FONT -> {
                if (fontAdvancedOpen) {
                    int fieldX = panel.x() + 130;
                    int fieldWidth = panel.width() - 146;
                    int top = panel.y() + 52;
                    for (int index = 0; index < 4; index++) {
                        WeaponHudEditorField field = switch (index) {
                            case 0 -> fontSizeBox;
                            case 1 -> fontOversampleBox;
                            case 2 -> fontShiftXBox;
                            default -> fontShiftYBox;
                        };
                        if (field != null) {
                            field.setFieldBounds(fieldX, top + index * 24, Math.max(40, fieldWidth), 16);
                        }
                    }
                    int count = Math.max(1, dialogButtons.size());
                    int gap = 6;
                    int buttonWidth = Math.max(40, (panel.width() - 32 - gap * (count - 1)) / count);
                    for (int index = 0; index < dialogButtons.size(); index++) {
                        dialogButtons.get(index).setRectangle(buttonWidth, 20,
                                panel.x() + 16 + index * (buttonWidth + gap), footerY);
                    }
                    return;
                }
                if (fontSearchBox != null) {
                    fontSearchBox.setFieldBounds(panel.x() + 20, panel.y() + 45, panel.width() - 40, 16);
                }
                int listTop = panel.y() + 68;
                int listBottom = panel.bottom() - 92;
                int rowHeight = 22;
                for (int index = 0; index < dialogRows.size(); index++) {
                    WeaponHudEditorButton row = dialogRows.get(index);
                    int y = listTop + index * rowHeight - (int) Math.round(dialogScroll);
                    row.setRectangle(panel.width() - 32, 20, panel.x() + 16, y);
                    row.visible = y >= listTop && y + 20 <= listBottom;
                }
                int count = Math.max(1, dialogButtons.size());
                int gap = 4;
                int buttonWidth = Math.max(30, (panel.width() - 32 - gap * (count - 1)) / count);
                for (int index = 0; index < dialogButtons.size(); index++) {
                    dialogButtons.get(index).setRectangle(buttonWidth, 20,
                            panel.x() + 16 + index * (buttonWidth + gap), footerY);
                }
            }
            case EXCLUSIONS -> {
                int listTop = panel.y() + 64;
                int listBottom = footerY - 22;
                int rowHeight = 20;
                for (int index = 0; index < dialogRows.size(); index++) {
                    WeaponHudEditorButton row = dialogRows.get(index);
                    int y = listTop + index * rowHeight - (int) Math.round(dialogScroll);
                    row.setRectangle(panel.width() - 32, 18, panel.x() + 16, y);
                    row.visible = y >= listTop && y + 18 <= listBottom;
                }
                if (dialogButtons.size() >= 3) {
                    int gap = 4;
                    int buttonWidth = Math.max(34, (panel.width() - 32 - gap * 2) / 3);
                    for (int index = 0; index < 3; index++) {
                        dialogButtons.get(index).setRectangle(buttonWidth, 20,
                                panel.x() + 16 + index * (buttonWidth + gap), footerY);
                    }
                }
            }
            case COLOR -> {
                WeaponHudEditorLayout.Rect field = pickerHexField();
                if (colorHexBox != null) {
                    colorHexBox.setFieldBounds(field.x() + 4, field.y(), Math.max(24, field.width() - 8), 18);
                }
                if (dialogButtons.size() >= 2) {
                    int buttonWidth = (panel.width() - 36) / 2;
                    dialogButtons.get(0).setRectangle(buttonWidth, 20, panel.x() + 16, footerY);
                    dialogButtons.get(1).setRectangle(buttonWidth, 20, panel.x() + panel.width() - 16 - buttonWidth,
                            footerY);
                }
            }
            default -> {
            }
        }
    }


    // --- dialogs: widgets and actions ------------------------------------------------------------------------------

    private void clearDialogWidgets() {
        for (WeaponHudEditorButton button : dialogButtons) {
            removeWidget(button);
        }
        for (WeaponHudEditorButton button : dialogRows) {
            removeWidget(button);
        }
        for (EditBox box : dialogFields) {
            removeWidget(box);
        }
        dialogButtons.clear();
        dialogRows.clear();
        dialogFields.clear();
        promptBox = null;
        namespaceBox = null;
        exportNameBox = null;
        colorHexBox = null;
        fontSearchBox = null;
        fontSizeBox = null;
        fontOversampleBox = null;
        fontShiftXBox = null;
        fontShiftYBox = null;
    }

    private void buildDialogWidgets() {
        clearDialogWidgets();
        switch (dialog) {
            case EXCLUSIONS -> {
                for (WeaponHudExclusionModel.Choice choice : WeaponHudExclusionModel.choices(document.config())) {
                    dialogRows.add(dialogButton(
                            () -> (exclusionDraft.contains(choice.id()) ? "[x] " : "[ ] ") + choice.label()
                                    + "    " + choice.id(),
                            () -> {
                                Set<String> toggled = WeaponHudExclusionModel.toggle(exclusionDraft, choice.id());
                                exclusionDraft.clear();
                                exclusionDraft.addAll(toggled);
                            },
                            WeaponHudEditorButton.Style.ROW,
                            () -> exclusionDraft.contains(choice.id())));
                }
                dialogButtons.add(dialogButton("Apply", this::applyExclusionSelection,
                        WeaponHudEditorButton.Style.PRIMARY));
                dialogButtons.add(dialogButton("Cancel", this::cancelDialog, WeaponHudEditorButton.Style.GHOST));
                dialogButtons.add(dialogButton("Clear", this::clearExclusionSelection,
                        WeaponHudEditorButton.Style.DANGER));
            }
            case CREATE -> {
                namespaceBox = dialogField(pendingNamespace.isEmpty() ? Constants.MOD_ID : pendingNamespace,
                        value -> { });
                dialogFields.add(namespaceBox);
                promptBox = dialogField(pendingFileName.isEmpty() ? "new_hud" : pendingFileName, value -> { });
                dialogFields.add(promptBox);
                dialogButtons.add(dialogButton("Create", this::createDocument, WeaponHudEditorButton.Style.PRIMARY));
                dialogButtons.add(dialogButton("Cancel", this::cancelDialog, WeaponHudEditorButton.Style.GHOST));
            }
            case OPEN -> {
                for (WeaponHudCatalog.Entry entry : openEntries) {
                    dialogRows.add(dialogButton(entry.displayName() + "   |   " + entry.detail(),
                            () -> openEntry(entry), WeaponHudEditorButton.Style.ROW));
                }
                dialogButtons.add(dialogButton("Cancel", this::cancelDialog, WeaponHudEditorButton.Style.GHOST));
            }
            case TEXTURE -> {
                String lastSource = null;
                for (WeaponHudTextureCatalog.Entry entry : textureEntries) {
                    if (!entry.source().name().equals(lastSource)) {
                        lastSource = entry.source().name();
                        dialogRows.add(dialogButton(entry.source().name().equals("BUILT_IN")
                                ? "TEMPLATES" : "CONTENT PACKS", () -> { }, WeaponHudEditorButton.Style.ROW));
                    }
                    dialogRows.add(dialogButton(entry.label() + "   |   " + entry.identifier(),
                            () -> selectTexture(entry.identifier()), WeaponHudEditorButton.Style.ROW,
                            () -> entry.identifier().equals(textureSelected)));
                }
                for (Path file : textureFiles) {
                    dialogRows.add(dialogButton("Import   |   " + file.getFileName(),
                            () -> importTextureFile(file), WeaponHudEditorButton.Style.ROW));
                }
                dialogButtons.add(dialogButton("Select", this::selectTextureAndClose,
                        WeaponHudEditorButton.Style.PRIMARY));
                dialogButtons.add(dialogButton("Close", this::cancelDialog, WeaponHudEditorButton.Style.GHOST));
            }
            case EXPORT -> {
                dialogButtons.add(dialogButton("Custom Folder", this::exportToCustom,
                        WeaponHudEditorButton.Style.PRIMARY));
                dialogButtons.add(dialogButton("Content Pack", this::openPackExportDialog,
                        WeaponHudEditorButton.Style.SECONDARY));
                dialogButtons.add(dialogButton("Cancel", this::cancelDialog, WeaponHudEditorButton.Style.GHOST));
                exportNameBox = dialogField(pendingFileName.isEmpty() ? defaultExportName() : pendingFileName,
                        value -> { });
                dialogFields.add(exportNameBox);
            }
            case EXPORT_PACK -> {
                for (ContentPack pack : packs) {
                    dialogRows.add(dialogButton(pack.id() + "   |   " + String.join(", ", pack.resourceNamespaces()),
                            () -> {
                                exportPackIndex = packs.indexOf(pack);
                                status("Destination: " + pack.id(), false);
                            }, WeaponHudEditorButton.Style.ROW,
                            () -> exportPackIndex == packs.indexOf(pack)));
                }
                exportNameBox = dialogField(pendingFileName.isEmpty() ? defaultExportName() : pendingFileName,
                        value -> { });
                dialogFields.add(exportNameBox);
                dialogButtons.add(dialogButton("Export", this::exportToPack, WeaponHudEditorButton.Style.PRIMARY));
                dialogButtons.add(dialogButton("Cancel", this::cancelDialog, WeaponHudEditorButton.Style.GHOST));
            }
            case OVERWRITE -> {
                dialogButtons.add(dialogButton("Overwrite", this::runOverwrite, WeaponHudEditorButton.Style.DANGER));
                dialogButtons.add(dialogButton("Unique name", this::useUniqueName,
                        WeaponHudEditorButton.Style.SECONDARY));
                dialogButtons.add(dialogButton("Cancel", this::cancelDialog, WeaponHudEditorButton.Style.GHOST));
            }
            case DISCARD -> {
                dialogButtons.add(dialogButton("Discard", this::discardNow, WeaponHudEditorButton.Style.DANGER));
                dialogButtons.add(dialogButton("Keep editing", this::cancelDialog,
                        WeaponHudEditorButton.Style.SECONDARY));
            }
            case FONT -> {
                if (fontAdvancedOpen) {
                    WeaponHudFontCatalog.Rasterization settings =
                            WeaponHudFontCatalog.readRasterization(fontSettingFile)
                                    .orElse(WeaponHudFontCatalog.Rasterization.DEFAULTS);
                    fontRasterization = settings;
                    fontSizeBox = fontSettingField(trimNumber(settings.size()),
                            value -> fontRasterization = fontRasterization.withSize(strokeNumber(value,
                                    settings.size())));
                    fontOversampleBox = fontSettingField(trimNumber(settings.oversample()),
                            value -> fontRasterization = fontRasterization.withOversample(strokeNumber(value,
                                    settings.oversample())));
                    fontShiftXBox = fontSettingField(Integer.toString(settings.shiftX()),
                            value -> fontRasterization = fontRasterization.withShift(
                                    (int) Math.round(strokeNumber(value, settings.shiftX())),
                                    fontRasterization.shiftY()));
                    fontShiftYBox = fontSettingField(Integer.toString(settings.shiftY()),
                            value -> fontRasterization = fontRasterization.withShift(fontRasterization.shiftX(),
                                    (int) Math.round(strokeNumber(value, settings.shiftY()))));
                    dialogButtons.add(dialogButton("Save & Preview", this::saveFontSettings,
                            WeaponHudEditorButton.Style.PRIMARY));
                    dialogButtons.add(dialogButton("Back", () -> {
                        fontAdvancedOpen = false;
                        buildDialogWidgets();
                        positionWidgets();
                    }, WeaponHudEditorButton.Style.GHOST));
                    break;
                }
                fontSearchBox = dialogField("", value -> refreshFontRows());
                fontSearchBox.setMaxLength(48);
                dialogFields.add(fontSearchBox);
                populateFontRows();
                dialogButtons.add(dialogButton("Apply", this::applyFontPreview,
                        WeaponHudEditorButton.Style.PRIMARY));
                dialogButtons.add(dialogButton("Import", this::importSelectedFont,
                        WeaponHudEditorButton.Style.SECONDARY));
                dialogButtons.add(dialogButton("Remove", this::removeSelectedFont,
                        WeaponHudEditorButton.Style.DANGER));
                dialogButtons.add(dialogButton("Settings", this::openFontSettings,
                        WeaponHudEditorButton.Style.SECONDARY));
                dialogButtons.add(dialogButton("Reload", this::reloadFonts,
                        WeaponHudEditorButton.Style.SECONDARY));
                dialogButtons.add(dialogButton("Close", this::cancelDialog, WeaponHudEditorButton.Style.GHOST));
            }
            case COLOR -> {
                colorHexBox = dialogField(colorText(pickedColor()), value -> {
                    if (updatingColorField) {
                        return;
                    }
                    // Partial input is normal while typing, so only complete hex values are parsed here.
                    String hex = value == null ? "" : value.trim();
                    if (hex.startsWith("#")) {
                        hex = hex.substring(1);
                    }
                    if (hex.length() != 3 && hex.length() != 6 && hex.length() != 8) {
                        return;
                    }
                    parseColor(value, colour -> applyPickerColor(WeaponHudEditorColor.fromArgb(colour),
                            WeaponHudEditorColor.alpha(colour)));
                });
                colorHexBox.setMaxLength(9);
                dialogFields.add(colorHexBox);
                dialogButtons.add(dialogButton("Done", this::finishColorPicker, WeaponHudEditorButton.Style.PRIMARY));
                dialogButtons.add(dialogButton("Cancel", this::cancelDialog, WeaponHudEditorButton.Style.GHOST));
            }
            default -> {
            }
        }
    }

    private WeaponHudEditorButton dialogButton(String label, Runnable action, WeaponHudEditorButton.Style style) {
        return dialogButton(label, action, style, () -> false);
    }

    private WeaponHudEditorButton dialogButton(String label, Runnable action, WeaponHudEditorButton.Style style,
                                               BooleanSupplier selected) {
        return addRenderableWidget(new WeaponHudEditorButton(font, 0, 0, 60, 20, () -> label, action, style, false,
                selected, () -> true));
    }

    private WeaponHudEditorButton dialogButton(Supplier<String> label, Runnable action,
                                               WeaponHudEditorButton.Style style, BooleanSupplier selected) {
        return addRenderableWidget(new WeaponHudEditorButton(font, 0, 0, 60, 20, label, action, style, false,
                selected, () -> true));
    }

    private WeaponHudEditorField dialogField(String value, Consumer<String> responder) {
        WeaponHudEditorField box = new WeaponHudEditorField(font, Component.empty());
        box.setMaxLength(120);
        box.setValue(value == null ? "" : value);
        box.setCursorPosition(0);
        box.setResponder(responder);
        return addRenderableWidget(box);
    }

    private int rowLabelWidth(WeaponHudEditorLayout.Rect content) {
        return Math.max(52, Math.min(136, content.width() / 2));
    }

    private void openDialog(Dialog value) {
        dialog = value;
        uiScaleOpen = false;
        uiScaleDragging = false;
        cancelSliderDrags();
        dialogScroll = 0.0;
        statusError = false;
        status = switch (value) {
            case CREATE -> "Name the HUD and choose its namespace";
            case COLOR -> "Pick a colour, or type its hex value";
            case FONT -> "Choose the font the selected element draws with";
            case OPEN -> "Choose a HUD document to edit";
            case EXPORT -> "Choose a destination";
            case EXPORT_PACK -> "Choose a content pack and file name";
            case OVERWRITE -> "Confirm the overwrite or choose a unique name";
            case DISCARD -> "Unsaved changes will be lost";
            case EXCLUSIONS -> "Choose HUD elements that bypass the global rotation";
            default -> status;
        };
        buildDialogWidgets();
        positionWidgets();
    }

    private void cancelDialog() {
        if (dialog == Dialog.EXCLUSIONS) {
            applyExclusionSet(exclusionOriginal);
            dialog = Dialog.NONE;
            clearDialogWidgets();
            rebuildRows();
            positionWidgets();
            status("Exclusions unchanged", false);
            return;
        }
        if (dialog == Dialog.COLOR) {
            // The picker applies live; cancelling puts the colour that was there when it opened back.
            if (colorApplier != null) {
                colorApplier.accept(pickerOriginal);
            }
            dialog = Dialog.NONE;
            clearDialogWidgets();
            closeColorPicker();
            status("Colour unchanged", false);
            return;
        }
        dialog = Dialog.NONE;
        pendingAction = null;
        overwriteAction = null;
        renameAction = null;
        pendingOverwrite = null;
        clearDialogWidgets();
        positionWidgets();
        status("Cancelled", false);
    }

    private void discardNow() {
        Runnable action = pendingAction;
        dialog = Dialog.NONE;
        pendingAction = null;
        clearDialogWidgets();
        positionWidgets();
        if (action != null) {
            action.run();
        }
    }

    private void requestAction(Runnable action) {
        if (document != null && document.dirty()) {
            pendingAction = action;
            openDialog(Dialog.DISCARD);
            return;
        }
        action.run();
    }

    private void openCreateDialog() {
        requestAction(() -> {
            pendingFileName = "";
            pendingNamespace = Constants.MOD_ID;
            openDialog(Dialog.CREATE);
            if (promptBox != null) {
                promptBox.setFocused(true);
            }
        });
    }

    private void openOpenDialog() {
        requestAction(() -> {
            openEntries = WeaponHudCatalog.entries(gameDirectory(), packs);
            dialogScroll = 0.0;
            openDialog(Dialog.OPEN);
        });
    }

    private void openExportDialog() {
        if (document == null) {
            status("Create or open a HUD first", true);
            return;
        }
        pendingFileName = defaultExportName();
        openDialog(Dialog.EXPORT);
    }

    /**
     * Opens the texture browser for the HUD background or the alpha overlay.
     *
     * <p>Both properties use the same window: the list of textures a pack or the mod already ships, the drop folder
     * {@code config/arg_weaponry_textures}, a drag-and-drop area and a field for an exact identifier. Importing copies the
     * PNG into the selected content pack, so the editor never writes into the mod's own resources.</p>
     *
     * @param target the property the chosen texture is applied to
     */
    private void openTextureDialog(TextureTarget target) {
        if (document == null) {
            status("Create or open a HUD first", true);
            return;
        }
        textureTarget = target;
        textureEntries = WeaponHudTextureCatalog.entries(packs);
        textureFiles = WeaponHudTextureCatalog.candidates(gameDirectory());
        dialogScroll = 0.0;
        openDialog(Dialog.TEXTURE);
        WeaponHudConfig config = document.config();
        textureSelected = target == TextureTarget.BACKGROUND
                ? config.background() == null ? "" : config.background().authored()
                : config.alphaLayer() == null ? "" : config.alphaLayer().authored();
        status((target == TextureTarget.BACKGROUND ? "Choose a background texture"
                : "Choose an alpha overlay texture") + " - or import a PNG", false);
    }

    /**
     * Selects one listed texture: it is highlighted in the list and applied to the property at once, so the preview and the
     * namespaced identifier are current before the window is confirmed.
     *
     * @param raw the identifier, in {@code namespace:path} form, exactly as the JSON stores it
     */
    private void selectTexture(String raw) {
        if (document == null || raw == null || raw.isBlank()) {
            return;
        }
        ResourceId.Result parsed = ResourceId.tryParse(raw.trim());
        if (!parsed.isValid()) {
            status("Invalid texture identifier: " + parsed.error(), true);
            return;
        }
        WeaponHudConfig.Texture texture = new WeaponHudConfig.Texture(parsed.id(), raw.trim());
        if (textureTarget == TextureTarget.BACKGROUND) {
            document.setBackground(texture);
        } else {
            document.setAlphaLayer(texture);
        }
        textureSelected = texture.authored();
        rebuildRows();
        positionWidgets();
        status((textureTarget == TextureTarget.BACKGROUND ? "Background" : "Alpha overlay") + " = "
                + texture.authored(), false);
    }

    /** Applies the highlighted texture and closes the browser. */
    private void selectTextureAndClose() {
        if (document == null) {
            cancelDialog();
            return;
        }
        if (textureSelected.isBlank()) {
            status("Pick a texture from the list, or drop a PNG in", true);
            return;
        }
        selectTexture(textureSelected);
        dialog = Dialog.NONE;
        clearDialogWidgets();
        rebuildRows();
        positionWidgets();
    }

    /**
     * Creates the {@code alpha_overlay} block on request, using the texture the document already selects.
     *
     * <p>A document with no texture gets a status message and no change: the editor never invents or overwrites a texture
     * identifier just to make a block appear.</p>
     */
    private void enableAlphaOverlay() {
        if (document == null) {
            return;
        }
        if (document.config().alphaLayer() == null) {
            status("Choose an overlay texture first - the editor will not invent one", true);
            return;
        }
        if (!document.enableAlphaOverlay()) {
            status("This HUD already declares alpha_overlay", false);
            return;
        }
        overlayEditing = true;
        rebuildRows();
        positionWidgets();
        status("alpha_overlay added at 0,0 with the HUD's size; overlay editing is on", false);
    }

    /**
     * Imports one PNG into a content pack, then selects it.
     *
     * @param file the file to copy; the source is never modified
     */
    private void importTextureFile(Path file) {
        if (file == null) {
            return;
        }
        WeaponHudTextureCatalog.ImportResult result = WeaponHudTextureCatalog.importTexture(packs, file,
                file.getFileName().toString());
        if (!result.ok()) {
            status(result.message(), true);
            return;
        }
        reloadResources();
        textureEntries = WeaponHudTextureCatalog.entries(packs);
        textureFiles = WeaponHudTextureCatalog.candidates(gameDirectory());
        selectTexture(result.identifier());
        // The list is rebuilt so the imported file is listed under CONTENT PACKS immediately.
        buildDialogWidgets();
        positionWidgets();
        status(result.message() + " - select it, then press Select", false);
    }

    /** Imports the PNGs the creator dropped on the texture browser. */
    @Override
    public void onFilesDrop(List<Path> paths) {
        if (paths == null || paths.isEmpty()) {
            return;
        }
        if (dialog != Dialog.TEXTURE) {
            status("Open Background or Alpha overlay in the Layout section, then drop the PNG there", true);
            return;
        }
        Path first = null;
        for (Path path : paths) {
            if (path != null && path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".png")) {
                if (first == null) {
                    first = path;
                } else {
                    // Additional files are imported too, but only the first one becomes the selected texture.
                    WeaponHudTextureCatalog.ImportResult extra = WeaponHudTextureCatalog.importTexture(packs, path,
                            path.getFileName().toString());
                    if (!extra.ok()) {
                        status(extra.message(), true);
                    }
                }
            }
        }
        if (first == null) {
            status("Only PNG files can be imported", true);
            return;
        }
        importTextureFile(first);
    }

    private void createDocument() {
        String name = promptBox == null ? "" : promptBox.getValue().trim();
        if (name.isEmpty()) {
            status("Enter a HUD name first", true);
            return;
        }
        String namespace = namespaceBox == null ? Constants.MOD_ID : namespaceBox.getValue().trim();
        if (namespace.isEmpty()) {
            status("Enter a pack namespace first", true);
            return;
        }
        String file = WeaponHudCatalog.slug(name) + ".json";
        ResourceId.Result identifier = ResourceId.tryParse(namespace + ":" + WeaponHudCatalog.slug(name));
        if (!identifier.isValid()) {
            status("Invalid namespace: " + identifier.error(), true);
            return;
        }
        Path gameDirectory = gameDirectory();
        Path custom = gameDirectory == null ? null : WeaponHudCatalog.customDirectory(gameDirectory);
        if (WeaponHudCatalog.fileNameExists(packs, custom, file)) {
            status("A HUD named " + file + " already exists; choose another name", true);
            return;
        }
        WeaponHudDocument created = WeaponHudDocument.createNew(name, namespace);
        dialog = Dialog.NONE;
        pendingFileName = "";
        clearDialogWidgets();
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft != null) {
            minecraft.setScreenAndShow(new WeaponHudEditorScreen(created));
        }
    }

    private void openEntry(WeaponHudCatalog.Entry entry) {
        WeaponHudDocument.open(entry).ifPresentOrElse(opened -> {
            dialog = Dialog.NONE;
            clearDialogWidgets();
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft != null) {
                minecraft.setScreenAndShow(new WeaponHudEditorScreen(opened));
            }
        }, () -> status("Could not open " + entry.file().getFileName() + "; see the game log", true));
    }

    private void exportToCustom() {
        if (document == null) {
            status("There is no HUD to export", true);
            return;
        }
        exportKind = ExportKind.CUSTOM;
        String name = exportNameBox == null ? defaultExportName() : exportNameBox.getValue();
        Path gameDirectory = gameDirectory();
        if (gameDirectory == null) {
            status("The Minecraft game directory is not available", true);
            return;
        }
        Path directory = WeaponHudCatalog.customDirectory(gameDirectory);
        Path target = directory.resolve(WeaponHudCatalog.fileName(name));
        Path existing = WeaponHudExporter.existingCustomFile(directory, name);
        if (existing != null) {
            if (!existing.toAbsolutePath().normalize().equals(target.toAbsolutePath().normalize())) {
                status("A HUD named " + target.getFileName() + " already exists at " + displayPath(existing)
                        + "; choose another file name", true);
                return;
            }
            String finalName = name;
            requestOverwrite(target, () -> finishExport(document.exportToCustomFolder(gameDirectory(), finalName, true)),
                    () -> returnToExportDialog(WeaponHudCatalog.uniqueFileName(directory, finalName), Dialog.EXPORT));
            return;
        }
        finishExport(document.exportToCustomFolder(gameDirectory(), name, false));
    }

    private void exportToPack() {
        if (document == null) {
            status("There is no HUD to export", true);
            return;
        }
        exportKind = ExportKind.PACK;
        if (exportPackIndex < 0 || exportPackIndex >= packs.size()) {
            status("Choose a content pack first", true);
            return;
        }
        ContentPack pack = packs.get(exportPackIndex);
        String namespace = WeaponHudExporter.firstNamespace(pack);
        if (namespace == null) {
            status("Content pack '" + pack.id() + "' provides no resource namespace", true);
            return;
        }
        String name = exportNameBox == null ? defaultExportName() : exportNameBox.getValue();
        Path target = WeaponHudExporter.contentPackTarget(pack, namespace, name);
        Path existing = WeaponHudExporter.existingContentPackFile(pack, name);
        if (existing != null) {
            if (!existing.toAbsolutePath().normalize().equals(target.toAbsolutePath().normalize())) {
                status("A HUD named " + target.getFileName() + " already exists at " + displayPath(existing)
                        + "; choose another file name", true);
                return;
            }
            String finalName = name;
            requestOverwrite(target, () -> finishExport(document.exportToContentPack(pack, finalName, true)),
                    () -> returnToExportDialog(WeaponHudCatalog.uniqueFileName(target.getParent(), finalName),
                            Dialog.EXPORT_PACK));
            return;
        }
        finishExport(document.exportToContentPack(pack, name, false));
    }

    private void requestOverwrite(Path target, Runnable overwrite, Runnable rename) {
        pendingOverwrite = target;
        overwriteAction = overwrite;
        renameAction = rename;
        openDialog(Dialog.OVERWRITE);
    }

    private void runOverwrite() {
        Runnable action = overwriteAction;
        dialog = Dialog.NONE;
        pendingOverwrite = null;
        overwriteAction = null;
        renameAction = null;
        clearDialogWidgets();
        positionWidgets();
        if (action != null) {
            action.run();
        }
    }

    private void useUniqueName() {
        Runnable action = renameAction;
        dialog = Dialog.NONE;
        pendingOverwrite = null;
        overwriteAction = null;
        renameAction = null;
        clearDialogWidgets();
        if (action != null) {
            action.run();
        }
    }

    private void returnToExportDialog(String fileName, Dialog destination) {
        pendingFileName = fileName;
        exportNameBox = null;
        openDialog(destination);
        if (exportNameBox != null) {
            exportNameBox.setValue(fileName);
            exportNameBox.setFocused(true);
        }
    }

    // --- document actions -------------------------------------------------------------------------------------------

    private void save() {
        if (document == null) {
            status("Create or open a HUD first", true);
            return;
        }
        if (document.unsaved()) {
            openExportDialog();
            return;
        }
        WeaponHudDocument.Result result = document.save();
        status(result.message(), !result.ok());
        if (result.ok()) {
            WeaponHudConfigs.instance().clear();
            lastExport = document.file().toString();
        }
    }

    private void reset() {
        if (document == null) {
            return;
        }
        document.reset();
        rebuildRows();
        positionWidgets();
        status("Restored the last saved configuration", false);
    }

    private void requestCancel() {
        requestAction(() -> {
            if (document != null) {
                document.discard();
            }
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft != null) {
                minecraft.gui.setScreen(null);
            }
        });
    }

    private void reloadFile() {
        if (document == null || document.file() == null) {
            status("This document is not on disk yet", true);
            return;
        }
        WeaponHudDocument.loadFile(document.file(), document.pack())
                .ifPresentOrElse(reloaded -> {
                    Minecraft minecraft = Minecraft.getInstance();
                    if (minecraft != null) {
                        minecraft.setScreenAndShow(new WeaponHudEditorScreen(reloaded));
                    }
                }, () -> status("The document could not be reloaded", true));
    }

    private void status(String message, boolean error) {
        status = message == null ? "" : message;
        statusError = error;
    }

    private Path gameDirectory() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft != null && minecraft.gameDirectory != null) {
            return minecraft.gameDirectory.toPath();
        }
        try {
            return Services.GAME_DIRECTORY.getGameDirectory();
        } catch (RuntimeException | LinkageError exception) {
            return null;
        }
    }

    // --- parsing helpers --------------------------------------------------------------------------------------------

    private void setIdText(String value) {
        ResourceId.Result parsed =
                ResourceId.tryParse(value);
        if (parsed.isValid()) {
            document.setId(parsed.id());
            statusError = false;
        } else {
            status("Invalid hud_id: " + parsed.error(), true);
        }
    }

    private WeaponHudConfig.Texture texture(String value, WeaponHudConfig.Texture fallback) {
        if (value == null || value.isBlank()) {
            return null;
        }
        ResourceId.Result parsed = ResourceId.tryParse(value.trim());
        if (!parsed.isValid()) {
            status("Invalid texture identifier: " + parsed.error(), true);
            return fallback;
        }
        return new WeaponHudConfig.Texture(parsed.id(), value.trim());
    }

    private void cycleLocation() {
        WeaponHudConfig.Location[] values = WeaponHudConfig.Location.values();
        WeaponHudConfig.Location current = document.config().location();
        document.setLocation(values[(current.ordinal() + 1) % values.length]);
        rebuildRows();
        positionWidgets();
        status("HUD anchor: " + document.config().location().key(), false);
    }

    private void parseInt(String value, int minimum, int maximum, java.util.function.IntConsumer setter) {
        if (value == null || value.isBlank()) {
            return;
        }
        try {
            int parsed = Integer.parseInt(value.trim());
            setter.accept(Math.max(minimum, Math.min(maximum, parsed)));
            statusError = false;
        } catch (NumberFormatException exception) {
            status("Expected a whole number between " + minimum + " and " + maximum, true);
        }
    }

    private void parseDouble(String value, double minimum, double maximum,
                             java.util.function.DoubleConsumer setter) {
        if (value == null || value.isBlank()) {
            return;
        }
        try {
            double parsed = Double.parseDouble(value.trim());
            if (!Double.isFinite(parsed)) {
                throw new NumberFormatException();
            }
            setter.accept(Math.max(minimum, Math.min(maximum, parsed)));
            statusError = false;
        } catch (NumberFormatException exception) {
            status(String.format(Locale.ROOT, "Expected a number between %.2f and %.2f", minimum, maximum), true);
        }
    }

    private static String trimNumber(double value) {
        if (Math.abs(value - Math.rint(value)) < 1.0E-6) {
            return Long.toString(Math.round(value));
        }
        return String.format(Locale.ROOT, "%.2f", value);
    }

    private static String colorText(int color) {
        return String.format(Locale.ROOT, "#%08X", color);
    }

    private void parseColor(String value, java.util.function.IntConsumer setter) {
        String hex = value == null ? "" : value.trim();
        if (hex.isEmpty()) {
            return;
        }
        if (hex.startsWith("#")) {
            hex = hex.substring(1);
        }
        try {
            if (hex.length() == 3) {
                int red = Integer.parseInt(hex.substring(0, 1), 16);
                int green = Integer.parseInt(hex.substring(1, 2), 16);
                int blue = Integer.parseInt(hex.substring(2, 3), 16);
                setter.accept(0xFF000000 | red << 20 | green << 12 | blue << 4);
            } else if (hex.length() == 6) {
                setter.accept(0xFF000000 | Integer.parseInt(hex, 16));
            } else if (hex.length() == 8) {
                setter.accept((int) Long.parseLong(hex, 16));
            } else {
                throw new NumberFormatException();
            }
            statusError = false;
        } catch (NumberFormatException exception) {
            status("Expected a colour as #RGB, #RRGGBB or #AARRGGBB", true);
        }
    }

    // --- preview picking and input ----------------------------------------------------------------------------------

    private record PreviewTransform(int originX, int originY, double scale, int virtualWidth, int virtualHeight) {
    }

    private PreviewTransform baseTransform(double zoomValue) {
        WeaponHudEditorLayout.Rect viewport = layout.previewViewport();
        int virtualWidth = Math.max(160, width);
        int virtualHeight = Math.max(90, height);
        double scale = WeaponHudEditorGeometry.previewScale(viewport.width(), viewport.height(), virtualWidth,
                virtualHeight, zoomValue);
        int contentWidth = Math.max(8, (int) Math.round(virtualWidth * scale));
        int contentHeight = Math.max(8, (int) Math.round(virtualHeight * scale));
        return new PreviewTransform(viewport.x() + (viewport.width() - contentWidth) / 2,
                viewport.y() + (viewport.height() - contentHeight) / 2, scale, virtualWidth, virtualHeight);
    }

    private PreviewTransform baseTransform() {
        return baseTransform(zoom);
    }

    /** @return the transform the preview is actually drawn with: the fitted canvas plus the creator's pan */
    private PreviewTransform previewTransform() {
        PreviewTransform base = baseTransform();
        return new PreviewTransform(base.originX() + (int) Math.round(panX),
                base.originY() + (int) Math.round(panY), base.scale(), base.virtualWidth(), base.virtualHeight());
    }

    /**
     * Converts a preview-screen cursor position into the untransformed HUD plane used by document coordinates.
     *
     * <p>The conversion includes the global rotation only. An element's own rotation turns it around its anchor; it must not
     * turn the drag of that anchor, or moving a rotated element would curve away from the cursor. Excluded elements use the
     * identity global transform, exactly as the renderer does.</p>
     *
     * @param target the element being dragged, or {@code null} for the background/overlay
     */
    private float[] localPoint(double mouseX, double mouseY, Target target) {
        PreviewTransform transform = previewTransform();
        WeaponHudConfig config = document.config();
        WeaponHudLayout hud = WeaponHudLayout.of(config, transform.virtualWidth(), transform.virtualHeight());
        float pivotX = hud.x() + hud.width() / 2.0F;
        float pivotY = hud.y() + hud.height() / 2.0F;
        Matrix4f model = globalModel(config, hud);
        if (target != null && config.rotation() != null && config.rotation().excludes(targetKey(target))) {
            model = new Matrix4f();
        }
        double virtualX = (mouseX - transform.originX()) / transform.scale();
        double virtualY = (mouseY - transform.originY()) / transform.scale();
        float[] local = HudRotationGeometry.screenDeltaToLocal(model, pivotX, pivotY,
                virtualX - pivotX, virtualY - pivotY);
        return new float[]{pivotX + local[0], pivotY + local[1]};
    }

    private Target pick(double mouseX, double mouseY) {
        if (document == null) {
            return null;
        }
        PreviewTransform transform = previewTransform();
        WeaponHudConfig config = document.config();
        WeaponHudLayout hud = WeaponHudLayout.of(config, transform.virtualWidth(), transform.virtualHeight());
        WeaponHudData data = previewData();
        Target best = null;
        double bestArea = Double.MAX_VALUE;
        Target nearest = null;
        double nearestDistance = 12.0;
        for (Target target : targets) {
            if (!targetEnabled(target)) {
                continue;
            }
            ScreenQuad quad = targetScreenQuad(target, config, hud, data, transform);
            WeaponHudEditorLayout.Rect bounds = quad.bounds();
            // A click on the element, with a three pixel tolerance for thin text, selects it directly. Elements are
            // drawn as text, so their boxes can be only eight pixels tall and an exact hit is easy to miss. The
            // tolerance is applied to the projected bounds; the exact polygon test keeps rotated elements honest.
            WeaponHudEditorLayout.Rect reachable = new WeaponHudEditorLayout.Rect(bounds.x() - 3, bounds.y() - 3,
                    bounds.width() + 6, bounds.height() + 6);
            double area = (double) bounds.width() * bounds.height();
            if (quad.contains(mouseX, mouseY)
                    || (reachable.contains(mouseX, mouseY) && (bounds.width() <= 14 || bounds.height() <= 14))) {
                if (area < bestArea) {
                    bestArea = area;
                    best = target;
                }
                continue;
            }
            // A near miss still selects the closest small element, which keeps thin notification text draggable.
            double centerX = (bounds.x() + bounds.right()) / 2.0;
            double centerY = (bounds.y() + bounds.bottom()) / 2.0;
            double distance = Math.hypot(mouseX - centerX, mouseY - centerY);
            if (distance < nearestDistance) {
                nearestDistance = distance;
                nearest = target;
            }
        }
        return best != null ? best : nearest;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (dialog == Dialog.NONE && uiScaleOpen) {
            WeaponHudEditorLayout.Rect popup = scalePopup();
            if (popup.contains(event.x(), event.y())) {
                uiScaleDragging = true;
                applyScaleFromMouse(event.x());
                return true;
            }
            if (uiScaleButton.isMouseOver(event.x(), event.y())) {
                // Pressing the button again closes the slider; the button itself must not immediately reopen it.
                uiScaleOpen = false;
                return true;
            }
            uiScaleOpen = false;
        }
        if (dialog == Dialog.COLOR && colorMousePressed(event.x(), event.y())) {
            return true;
        }
        if (dialog == Dialog.NONE && event.button() != InputConstants.MOUSE_BUTTON_LEFT
                && WeaponHudEditorKey.isPanButton(event.button())
                && layout.previewViewport().contains(event.x(), event.y())) {
            // Panning never competes with left-click selection: it uses its own (rebindable) button.
            panning = true;
            dragX = event.x();
            dragY = event.y();
            return true;
        }
        if (dialog == Dialog.NONE && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            if (document != null && tab == Tab.AMMO && layout.previewViewport().contains(event.x(), event.y())) {
                RotationGizmoDrag gizmo = gizmoAt(event.x(), event.y());
                if (gizmo != null) {
                    rotationDrag = gizmo;
                    status((gizmo.global() ? "HUD rotation" : selected.label() + " rotation")
                            + " - drag to rotate", false);
                    return true;
                }
                PreviewTransform transform = previewTransform();
                WeaponHudConfig config = document.config();
                WeaponHudLayout hudLayout = WeaponHudLayout.of(config, transform.virtualWidth(),
                        transform.virtualHeight());
                if (overlayEditing && config.alphaOverlay() != null) {
                    // Overlay editing owns the preview: its two handles, the overlay's body, or nothing.
                    ScreenQuad overlay = overlayScreenQuad(config, hudLayout, transform);
                    WeaponHudEditorHandles.Handle handle = handleAt(overlay,
                            WeaponHudEditorHandles.overlayHandles(), event.x(), event.y());
                    if (handle != null) {
                        startOverlayResize(handle, event);
                        return true;
                    }
                    if (overlay != null && overlay.contains(event.x(), event.y())) {
                        overlayDragging = true;
                        overlayDragStartX = document.config().alphaOverlay().x();
                        overlayDragStartY = document.config().alphaOverlay().y();
                        overlayDragMouseX = event.x();
                        overlayDragMouseY = event.y();
                        status("Alpha overlay - drag to move", false);
                        return true;
                    }
                    return true;
                }
                ScreenQuad hudQuad = hudScreenQuad(config, hudLayout, transform);
                WeaponHudEditorHandles.Handle hudHandle = handleAt(hudQuad,
                        WeaponHudEditorHandles.hudHandles(), event.x(), event.y());
                if (hudHandle != null) {
                    startHandleDrag(hudHandle, event);
                    return true;
                }
            }
            WeaponHudEditorLayout.Rect lane = scrollbarLane();
            WeaponHudEditorLayout.Rect thumb = scrollThumb();
            if (maxScroll() > 0 && lane.contains(event.x(), event.y())) {
                draggingScroll = true;
                // Pressing the thumb keeps its grab point; pressing the lane centres the thumb on the cursor.
                scrollGrabOffset = thumb != null && thumb.contains(event.x(), event.y())
                        ? event.y() - thumb.y() : thumb == null ? 0.0 : thumb.height() / 2.0;
                updateScrollFromMouse(event.y());
                return true;
            }
            if (layout.previewViewport().contains(event.x(), event.y())) {
                Target picked = pick(event.x(), event.y());
                if (picked != null) {
                    selected = picked;
                    dragging = true;
                    dragDocumentX = targetX(picked);
                    dragDocumentY = targetY(picked);
                    dragMouseX = event.x();
                    dragMouseY = event.y();
                    rebuildRows();
                    positionWidgets();
                    status("Selected " + picked.label() + " - drag to move", false);
                }
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragDeltaX, double dragDeltaY) {
        if (rotationDrag != null) {
            applyRotationDrag(event.x(), event.y());
            return true;
        }
        if (overlayResizeDrag != null) {
            applyOverlayResize(event.x(), event.y());
            return true;
        }
        if (handleDrag != null) {
            float[] local = localPoint(event.x(), event.y(), null);
            applyHandleDrag(WeaponHudEditorHandles.vertical(handleDrag.handle()) ? local[1] : local[0]);
            return true;
        }
        if (overlayDragging) {
            applyOverlayDrag(event.x(), event.y());
            return true;
        }
        if (uiScaleDragging) {
            applyScaleFromMouse(event.x());
            return true;
        }
        if (dialog == Dialog.COLOR && colorMouseDragged(event.x(), event.y())) {
            return true;
        }
        if (panning) {
            panX += event.x() - dragX;
            panY += event.y() - dragY;
            dragX = event.x();
            dragY = event.y();
            clampPan();
            return true;
        }
        if (draggingScroll) {
            updateScrollFromMouse(event.y());
            return true;
        }
        if (!dragging) {
            return super.mouseDragged(event, dragDeltaX, dragDeltaY);
        }
        applyElementDrag(event.x(), event.y());
        return true;
    }

    /**
     * Moves the selected element with an absolute drag: the element keeps the offset it had when the button went down,
     * so the drag can never drift or jump even if a movement event is delivered twice.
     *
     * <p>It is applied from both {@code mouseMoved} and {@code mouseDragged}: release builds of the game route the two
     * differently, and the absolute math makes running both harmless.</p>
     *
     * @param mouseX the cursor x in screen pixels
     * @param mouseY the cursor y in screen pixels
     */
    private void applyElementDrag(double mouseX, double mouseY) {
        if (document == null || !targetEnabled(selected)) {
            return;
        }
        PreviewTransform transform = previewTransform();
        if (transform.scale() <= 0.0) {
            return;
        }
        float[] local = localPoint(mouseX, mouseY, selected);
        float[] start = localPoint(dragMouseX, dragMouseY, selected);
        double x = dragDocumentX + (local[0] - start[0]);
        double y = dragDocumentY + (local[1] - start[1]);
        moveTarget(x, y);
        syncPositionFields();
    }

    /** Writes the live X and Y back into their row fields while an element is being dragged. */
    private void syncPositionFields() {
        if (document == null) {
            return;
        }
        for (int index = 0; index < rows.size(); index++) {
            Row row = rows.get(index);
            boolean xRow = "X".equals(row.label());
            boolean yRow = "Y".equals(row.label());
            if (row.kind() != RowKind.NUMBER || (!xRow && !yRow)) {
                continue;
            }
            int boxIndex = boxIndexForRow(index);
            if (boxIndex < 0 || boxIndex >= rowBoxes.size()) {
                continue;
            }
            settingFields = true;
            rowBoxes.get(boxIndex).setValue(xRow ? trimNumber(targetX(selected)) : trimNumber(targetY(selected)));
            settingFields = false;
        }
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        if (rotationDrag != null) {
            applyRotationDrag(mouseX, mouseY);
        }
        if (dragging) {
            applyElementDrag(mouseX, mouseY);
        }
        super.mouseMoved(mouseX, mouseY);
    }

    /** @return the scrollbar lane, wide enough to grab with the mouse */
    private WeaponHudEditorLayout.Rect scrollbarLane() {
        WeaponHudEditorLayout.Rect content = layout.content();
        int width = scaled(4);
        return new WeaponHudEditorLayout.Rect(content.right() - width, content.y(), width, content.height());
    }

    /**
     * @return the scrollbar thumb, or {@code null} when the list fits and there is nothing to scroll
     */
    private WeaponHudEditorLayout.Rect scrollThumb() {
        int maximum = maxScroll();
        if (maximum <= 0) {
            return null;
        }
        WeaponHudEditorLayout.Rect content = layout.content();
        int thumbHeight = Math.max(scaled(20),
                (int) Math.round(content.height() * (double) content.height() / Math.max(content.height(),
                        contentHeight())));
        thumbHeight = Math.min(thumbHeight, content.height());
        int travel = Math.max(1, content.height() - thumbHeight);
        int thumbY = content.y() + (int) Math.round(travel * (scroll / maximum));
        return new WeaponHudEditorLayout.Rect(scrollbarLane().x(), thumbY, scrollbarLane().width(), thumbHeight);
    }

    /**
     * Moves the thumb so its grab point follows the cursor. The grab offset is taken when the press starts, so the
     * thumb never jumps to the cursor and never drifts.
     *
     * @param mouseY the cursor y
     */
    private void updateScrollFromMouse(double mouseY) {
        int maximum = maxScroll();
        if (maximum <= 0) {
            scroll = 0.0;
            positionScrolledWidgets();
            return;
        }
        WeaponHudEditorLayout.Rect content = layout.content();
        int thumbHeight = scrollThumb() == null ? content.height() : scrollThumb().height();
        double travel = Math.max(1, content.height() - thumbHeight);
        double relative = Math.max(0.0, Math.min(1.0, (mouseY - content.y() - scrollGrabOffset) / travel));
        scroll = relative * maximum;
        positionScrolledWidgets();
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (rotationDrag != null) {
            rotationDrag = null;
            rebuildRows();
            positionWidgets();
            status("Rotation updated", false);
            return true;
        }
        if (overlayResizeDrag != null) {
            overlayResizeDrag.end();
            overlayResizeDrag = null;
            rebuildRows();
            positionWidgets();
            status("Overlay resized", false);
            return true;
        }
        if (handleDrag != null) {
            handleDrag.end();
            handleDrag = null;
            positionWidgets();
            status("Resized", false);
            return true;
        }
        if (overlayDragging) {
            overlayDragging = false;
            rebuildRows();
            positionWidgets();
            return true;
        }
        if (uiScaleDragging) {
            uiScaleDragging = false;
            WeaponHudEditorSettings.saveUiScale(gameDirectory(), uiScale);
            status(String.format(Locale.ROOT, "Panel UI scale %.0f%%", uiScale * 100.0), false);
            return true;
        }
        if (dialog == Dialog.COLOR && colorDrag != 0) {
            colorDrag = 0;
            return true;
        }
        if (panning) {
            panning = false;
            return true;
        }
        if (dragging || draggingScroll) {
            boolean moved = dragging;
            dragging = false;
            draggingScroll = false;
            if (moved && document != null) {
                rebuildRows();
                positionWidgets();
                status("Moved " + selected.label() + " to " + trimNumber(targetX(selected)) + ", "
                        + trimNumber(targetY(selected)), false);
            }
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY == 0.0) {
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }
        if (isSliderDragging()) {
            // The track must not move under the cursor while the creator is dragging a slider.
            return true;
        }
        if (dialog != Dialog.NONE) {
            if (dialog == Dialog.OPEN || dialog == Dialog.EXPORT_PACK || dialog == Dialog.FONT
                    || dialog == Dialog.TEXTURE || dialog == Dialog.EXCLUSIONS) {
                dialogScroll = Math.max(0.0, Math.min(maxDialogScroll(), dialogScroll - scrollY * 24.0));
                positionDialogWidgets();
            }
            return true;
        }
        if (layout.inspector().contains(mouseX, mouseY)) {
            // Over a numeric control the wheel edits that value; over labels, tabs or empty space it scrolls the panel,
            // so scrolling never depends on hovering one particular field.
            Row row = layout.content().contains(mouseX, mouseY) ? rowAt(mouseY) : null;
            if (row != null && isWheelEditable(row) && overRowControl(mouseX)) {
                if (adjustRowByWheel(row, scrollY)) {
                    return true;
                }
            }
            scrollBy(-scrollY * scaled(26));
            return true;
        }
        if (layout.previewViewport().contains(mouseX, mouseY)) {
            if (controlDown()) {
                nudgeSelectedOpacity(scrollY > 0.0 ? 2 : -2);
                return true;
            }
            if (shiftDown()) {
                nudgeSelectedSize(scrollY > 0.0 ? 0.05 : -0.05);
                return true;
            }
            // Cursor-centred zoom: the document point under the pointer stays under the pointer.
            zoomAt(zoom * (scrollY > 0.0 ? 1.12 : 1.0 / 1.12), mouseX, mouseY);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private static boolean shiftDown() {
        return InputConstants.isKeyDown(InputConstants.KEY_LSHIFT) || InputConstants.isKeyDown(InputConstants.KEY_RSHIFT);
    }

    private static boolean altDown() {
        return InputConstants.isKeyDown(InputConstants.KEY_LALT) || InputConstants.isKeyDown(InputConstants.KEY_RALT);
    }

    /**
     * Moves the alpha overlay with an absolute drag: the overlay keeps the position it had when the button went down, so the
     * drag cannot drift. Only the overlay's x/y change; the HUD size and the overlay's size are untouched.
     *
     * @param mouseX the cursor x in screen pixels
     * @param mouseY the cursor y in screen pixels
     */
    private void applyOverlayDrag(double mouseX, double mouseY) {
        if (document == null || document.config().alphaOverlay() == null) {
            return;
        }
        PreviewTransform transform = previewTransform();
        if (transform.scale() <= 0.0) {
            return;
        }
        float[] current = localPoint(mouseX, mouseY, null);
        float[] start = localPoint(overlayDragMouseX, overlayDragMouseY, null);
        int deltaX = Math.round(current[0] - start[0]);
        int deltaY = Math.round(current[1] - start[1]);
        WeaponHudConfig.AlphaOverlay overlay = document.config().alphaOverlay();
        document.setAlphaOverlayGeometry((int) Math.round(overlayDragStartX) + deltaX,
                (int) Math.round(overlayDragStartY) + deltaY, overlay.width(), overlay.height());
        WeaponHudConfig.AlphaOverlay moved = document.config().alphaOverlay();
        syncLabeledField("Overlay X", Integer.toString(moved.x()));
        syncLabeledField("Overlay Y", Integer.toString(moved.y()));
        status("Alpha overlay at " + moved.x() + ", " + moved.y(), false);
    }

    /** Writes the live layout values back into the inspector fields while a handle is being dragged. */
    private void syncLayoutFields() {
        if (document == null) {
            return;
        }
        syncLabeledField("Width", Integer.toString(document.config().width()));
        syncLabeledField("Height", Integer.toString(document.config().height()));
        syncLabeledField("Padding X", Integer.toString(document.config().paddingX()));
        syncLabeledField("Padding Y", Integer.toString(document.config().paddingY()));
    }

    private void syncLabeledField(String label, String value) {
        for (int index = 0; index < rows.size(); index++) {
            Row row = rows.get(index);
            if (row.kind() != RowKind.NUMBER || !label.equals(row.label())) {
                continue;
            }
            int boxIndex = boxIndexForRow(index);
            if (boxIndex >= 0 && boxIndex < rowBoxes.size() && !rowBoxes.get(boxIndex).isFocused()) {
                settingFields = true;
                rowBoxes.get(boxIndex).setValue(value);
                settingFields = false;
            }
            return;
        }
    }

    private static int clampDimension(double value) {
        if (!Double.isFinite(value)) {
            return WeaponHudConfig.MIN_DIMENSION;
        }
        return Math.max(WeaponHudConfig.MIN_DIMENSION,
                Math.min(WeaponHudConfig.MAX_DIMENSION, (int) Math.round(value)));
    }

    private static boolean controlDown() {
        return InputConstants.isKeyDown(InputConstants.KEY_LCONTROL)
                || InputConstants.isKeyDown(InputConstants.KEY_RCONTROL);
    }

    /** @param mouseY the cursor y @return the property row under it, or {@code null} */
    private Row rowAt(double mouseY) {
        for (int index = 0; index < rows.size(); index++) {
            WeaponHudEditorLayout.Rect bounds = rowBounds(index);
            if (mouseY >= bounds.y() && mouseY < bounds.bottom()) {
                return rows.get(index);
            }
        }
        return null;
    }

    /**
     * Steps a numeric row by one wheel notch and writes the result through the row's own setter, so the same validation
     * and clamping the keyboard path uses also applies here.
     *
     * @param row   the numeric row
     * @param delta the change, already multiplied by the row's step and by Shift
     */
    /** @return whether the wheel may edit this row: a numeric field or a stroke-style slider */
    private static boolean isWheelEditable(Row row) {
        if (row.kind() == RowKind.SLIDER || row.kind() == RowKind.STEPPER) {
            return row.slider() != null;
        }
        return row.kind() == RowKind.NUMBER && row.step() > 0.0;
    }

    /**
     * Steps one stepper row by one increment, clamped to the row's own bounds.
     *
     * @param row       the stepper row
     * @param direction {@code 1} for the increase arrow, {@code -1} for the decrease arrow
     */
    private void stepRow(Row row, int direction) {
        if (document == null || row.setter() == null) {
            return;
        }
        double current;
        try {
            current = Double.parseDouble(row.value() == null ? "" : row.value().get().trim());
        } catch (NumberFormatException exception) {
            return;
        }
        double minimum = row.slider() == null ? -Double.MAX_VALUE : row.slider().minimum();
        double maximum = row.slider() == null ? Double.MAX_VALUE : row.slider().maximum();
        double increment = row.slider() == null ? Math.max(1.0, row.step()) : row.slider().step();
        double next = WeaponHudEditorSliderMath.step(current, increment, direction > 0, minimum, maximum);
        row.setter().accept(trimNumber(next));
        status(row.label() + " = " + (row.value() == null ? trimNumber(next) : row.value().get()), false);
    }

    /** @return the increment of one wheel notch for a row */
    private static double wheelStep(Row row) {
        if (row.slider() != null) {
            return Math.max(1.0E-6, row.slider().step());
        }
        return row.step() > 0.0 ? row.step() : 1.0;
    }

    /** @return whether the cursor is over the row's control column rather than its label */
    private boolean overRowControl(double mouseX) {
        WeaponHudEditorLayout.Rect content = layout.content();
        return mouseX >= content.x() + rowLabelWidth(content);
    }

    /**
     * Steps one numeric row by a wheel notch and writes the result through the row's own setter, so the property's own
     * clamping applies. The applied value is read back from the row, which keeps the field and the document identical
     * even when the setter refuses or clamps the request.
     *
     * @param row     the row under the cursor
     * @param scrollY the wheel direction, positive for up
     * @return whether the wheel was consumed
     */
    private boolean adjustRowByWheel(Row row, double scrollY) {
        if (document == null || row.setter() == null || scrollY == 0.0) {
            return false;
        }
        int rowIndex = rows.indexOf(row);
        int boxIndex = boxIndexForRow(rowIndex);
        boolean fieldFocused = boxIndex >= 0 && boxIndex < rowBoxes.size() && rowBoxes.get(boxIndex).isFocused();
        if (fieldFocused) {
            // A creator typing into a field must not have the wheel rewrite it under the caret.
            return true;
        }
        double current;
        try {
            current = Double.parseDouble(row.value() == null ? "" : row.value().get().trim());
        } catch (NumberFormatException exception) {
            return false;
        }
        double step = wheelStep(row) * (shiftDown() ? 10.0 : 1.0);
        double minimum = row.slider() == null ? -Double.MAX_VALUE : row.slider().minimum();
        double maximum = row.slider() == null ? Double.MAX_VALUE : row.slider().maximum();
        double next = WeaponHudEditorSliderMath.step(current, step, scrollY > 0.0, minimum, maximum);
        if (Math.abs(next - current) < 1.0E-9) {
            return true;
        }
        row.setter().accept(trimNumber(next));
        String applied = row.value() == null ? "" : row.value().get();
        if (boxIndex >= 0 && boxIndex < rowBoxes.size()) {
            settingFields = true;
            rowBoxes.get(boxIndex).setValue(applied);
            settingFields = false;
        }
        status(row.label() + " = " + applied, false);
        return true;
    }

    /** @param delta the opacity change in percent */
    private void nudgeSelectedOpacity(int delta) {
        if (document == null || !targetEnabled(selected)) {
            return;
        }
        int current = selected.isNotification() ? document.block(selected).transparency()
                : document.element(selected).transparency();
        int next = Math.max(0, Math.min(100, current + delta));
        document.setTargetTransparency(selected, next);
        rebuildRows();
        positionWidgets();
        status("Opacity " + next, false);
    }

    /** @param delta the size change in document units */
    private void nudgeSelectedSize(double delta) {
        if (document == null || !targetEnabled(selected)) {
            return;
        }
        if (selected.isNotification()) {
            WeaponHudConfig.TextBlock block = document.block(selected);
            double next = clampElementSize(block.size() + delta);
            document.setTarget(selected, block.withSize(next));
            status("Size " + trimNumber(next), false);
        } else {
            WeaponHudConfig.Element element = document.element(selected);
            double next = clampElementSize(element.size() + delta);
            document.setTarget(selected, element.withSize(next));
            status("Size " + trimNumber(next), false);
        }
        rebuildRows();
        positionWidgets();
    }

    private static double clampElementSize(double size) {
        return Math.max(WeaponHudConfig.Element.MIN_SIZE, Math.min(WeaponHudConfig.Element.MAX_SIZE, size));
    }

    private void moveTarget(double x, double y) {
        if (document == null || !targetEnabled(selected)) {
            return;
        }
        double snappedX = WeaponHudEditorGeometry.snap(x);
        double snappedY = WeaponHudEditorGeometry.snap(y);
        if (selected.isNotification()) {
            document.setTarget(selected, document.block(selected).withPosition(snappedX, snappedY));
        } else {
            document.setTarget(selected, document.element(selected).withPosition(snappedX, snappedY));
        }
    }

    private double targetX(Target target) {
        return target.isNotification() ? document.block(target).x() : document.element(target).x();
    }

    private double targetY(Target target) {
        return target.isNotification() ? document.block(target).y() : document.element(target).y();
    }

    // --- keyboard and lifecycle -------------------------------------------------------------------------------------

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (dialog != Dialog.NONE) {
            if (event.key() == InputConstants.KEY_ESCAPE) {
                cancelDialog();
                return true;
            }
            if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
                runDialogPrimary();
                return true;
            }
            return super.keyPressed(event);
        }
        if (event.key() == InputConstants.KEY_ESCAPE) {
            if (uiScaleOpen) {
                uiScaleOpen = false;
                return true;
            }
            requestCancel();
            return true;
        }
        if (!(getFocused() instanceof EditBox) && document != null && tab == Tab.AMMO && altDown()
                && !event.hasControlDown()) {
            double step = shiftDown() ? 10.0 : 1.0;
            double width = document.config().width();
            double height = document.config().height();
            boolean resized = true;
            if (event.key() == InputConstants.KEY_RIGHT) {
                width += step;
            } else if (event.key() == InputConstants.KEY_LEFT) {
                width -= step;
            } else if (event.key() == InputConstants.KEY_DOWN) {
                height += step;
            } else if (event.key() == InputConstants.KEY_UP) {
                height -= step;
            } else {
                resized = false;
            }
            if (resized) {
                document.setSize(clampDimension(width), clampDimension(height));
                syncLayoutFields();
                status("HUD size " + document.config().width() + " x " + document.config().height(), false);
                return true;
            }
        }
        if (!(getFocused() instanceof EditBox) && document != null && tab == Tab.AMMO) {
            // Arrow keys nudge the selected element; Shift makes each press ten pixels instead of one.
            double step = shiftDown() ? 10.0 : 1.0;
            double dx = 0.0;
            double dy = 0.0;
            if (event.key() == InputConstants.KEY_LEFT) {
                dx = -step;
            } else if (event.key() == InputConstants.KEY_RIGHT) {
                dx = step;
            } else if (event.key() == InputConstants.KEY_UP) {
                dy = -step;
            } else if (event.key() == InputConstants.KEY_DOWN) {
                dy = step;
            }
            if (dx != 0.0 || dy != 0.0) {
                moveTarget(targetX(selected) + dx, targetY(selected) + dy);
                rebuildRows();
                positionWidgets();
                status(selected.label() + " at " + trimNumber(targetX(selected)) + ", "
                        + trimNumber(targetY(selected)), false);
                return true;
            }
        }
        if (!(getFocused() instanceof EditBox) && event.hasControlDown()) {
            if (event.key() == InputConstants.KEY_N) {
                openCreateDialog();
                return true;
            }
            if (event.key() == InputConstants.KEY_O) {
                openOpenDialog();
                return true;
            }
            if (event.key() == InputConstants.KEY_E) {
                openExportDialog();
                return true;
            }
            if (event.key() == InputConstants.KEY_S) {
                save();
                return true;
            }
        }
        return super.keyPressed(event);
    }

    private void runDialogPrimary() {
        switch (dialog) {
            case CREATE -> createDocument();
            case COLOR -> finishColorPicker();
            case EXPORT_PACK -> exportToPack();
            case OVERWRITE -> runOverwrite();
            case DISCARD -> discardNow();
            case EXCLUSIONS -> applyExclusionSelection();
            default -> {
            }
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void removed() {
        cancelSliderDrags();
        super.removed();
    }

    @Override
    public void onClose() {
        cancelSliderDrags();
        if (dialog != Dialog.NONE) {
            cancelDialog();
            return;
        }
        if (document != null && document.dirty()) {
            pendingAction = () -> {
                document.discard();
                Minecraft minecraft = Minecraft.getInstance();
                if (minecraft != null) {
                    minecraft.gui.setScreen(null);
                }
            };
            openDialog(Dialog.DISCARD);
            return;
        }
        if (document != null) {
            document.discard();
        }
        super.onClose();
    }

    private void finishExport(WeaponHudExporter.Result result) {
        if (!result.ok()) {
            status(result.message(), true);
            if (dialog == Dialog.NONE) {
                openDialog(Dialog.EXPORT);
            }
            return;
        }
        lastExport = result.file() == null ? "" : displayPath(result.file());
        dialog = Dialog.NONE;
        pendingOverwrite = null;
        overwriteAction = null;
        renameAction = null;
        clearDialogWidgets();
        WeaponHudConfigs.instance().clear();
        if (result.file() != null) {
            ContentPack destination = exportKind == ExportKind.PACK && exportPackIndex >= 0
                    && exportPackIndex < packs.size() ? packs.get(exportPackIndex) : null;
            WeaponHudDocument.loadFile(result.file(), destination).ifPresent(reopened -> {
                document = reopened;
                rebuildRows();
            });
        }
        positionWidgets();
        status(result.file() == null ? result.message() : "Exported to " + lastExport, false);
    }

    /** @return a path relative to the game directory when possible, so the footer stays readable. */
    private String displayPath(Path file) {
        Path game = gameDirectory();
        try {
            if (game != null && file.toAbsolutePath().normalize().startsWith(game.toAbsolutePath().normalize())) {
                return game.toAbsolutePath().normalize().relativize(file.toAbsolutePath().normalize())
                        .toString().replace('\\', '/');
            }
        } catch (RuntimeException ignored) {
            // Different roots: show the absolute path.
        }
        return file.toString();
    }

    private void openPackExportDialog() {
        if (packs.isEmpty()) {
            status("No content packs were discovered", true);
            return;
        }
        exportPackIndex = Math.max(0, exportPackIndex);
        pendingFileName = exportNameBox == null || exportNameBox.getValue().isBlank()
                ? defaultExportName() : exportNameBox.getValue();
        openDialog(Dialog.EXPORT_PACK);
    }

    private String defaultExportName() {
        return WeaponHudCatalog.slug(document == null ? "new_hud" : document.displayName()) + ".json";
    }

    private void drawRow(GuiGraphicsExtractor graphics, Row row, WeaponHudEditorLayout.Rect bounds,
                         WeaponHudEditorLayout.Rect content) {
        int x = bounds.x();
        int y = bounds.y();
        int labelWidth = rowLabelWidth(content);
        int textY = y + Math.max(0, (bounds.height() - panelLineHeight()) / 2);
        int fieldHeight = scaled(16);
        int fieldTop = y + Math.max(1, (bounds.height() - fieldHeight) / 2);
        switch (row.kind()) {
            case HEADER -> {
                int line = panelLineHeight();
                int headerY = y + Math.max(0, (bounds.height() - line - scaled(4)) / 2);
                WeaponHudEditorTextures.stretch(graphics, WeaponHudEditorTextures.ACCENT, x, headerY + 1,
                        Math.max(2, scaled(2)), line);
                panelText(graphics, row.label().toUpperCase(Locale.ROOT), x + scaled(5), headerY,
                        WeaponHudEditorTheme.ACCENT_LIGHT, true);
                WeaponHudEditorTheme.separator(graphics, x, headerY + line + scaled(2), bounds.width());
            }
            case INFO -> {
                panelText(graphics, panelTrim(row.label(), labelWidth - 6), x, textY,
                        WeaponHudEditorTheme.TEXT_MUTED, false);
                String value = row.value() == null ? "" : row.value().get();
                int valueX = x + labelWidth;
                panelText(graphics, panelTrim(value, bounds.right() - valueX), valueX, textY,
                        WeaponHudEditorTheme.TEXT, false);
            }
            case TEXT, NUMBER, COLOR -> {
                panelText(graphics, panelTrim(row.label(), labelWidth - 6), x, textY,
                        WeaponHudEditorTheme.TEXT_MUTED, false);
                int fieldX = x + labelWidth;
                int fieldRight = bounds.right() - (row.kind() == RowKind.COLOR ? scaled(20) : 0);
                WeaponHudEditorTheme.field(graphics, fieldX, fieldTop, Math.max(16, fieldRight - fieldX), fieldHeight);
            }
            case COMPACT_ACTION -> {
                panelText(graphics, panelTrim(row.label(), labelWidth - 6), x, textY,
                        WeaponHudEditorTheme.TEXT_MUTED, false);
                int buttonWidth = Math.max(36, scaled(44));
                int summaryLeft = x + labelWidth;
                int summaryRight = bounds.right() - scaled(8) - buttonWidth - scaled(8);
                String summary = row.help() == null ? "" : row.help();
                panelText(graphics, panelTrim(summary, Math.max(20, summaryRight - summaryLeft)), summaryLeft, textY,
                        WeaponHudEditorTheme.ACCENT, false);
            }
            case TOGGLE, CYCLE, ACTION, SLIDER -> panelText(graphics, panelTrim(row.label(), labelWidth - 6), x,
                    textY, WeaponHudEditorTheme.TEXT_MUTED, false);
            case STEPPER -> {
                panelText(graphics, panelTrim(row.label(), labelWidth - 6), x, textY,
                        WeaponHudEditorTheme.TEXT_MUTED, false);
                int buttonWidth = Math.max(16, scaled(18));
                int valueLeft = x + labelWidth + buttonWidth + scaled(4);
                int valueRight = bounds.right() - scaled(8) - buttonWidth - scaled(4);
                String value = row.value() == null ? "" : row.value().get();
                int valueX = valueLeft + Math.max(0, (valueRight - valueLeft - font.width(value)) / 2);
                panelText(graphics, value, valueX, textY, WeaponHudEditorTheme.TEXT, false);
            }
            case LIST -> {
                // The full-width row button draws its own label and selected state.
            }
            default -> {
            }
        }
    }

    private void drawScrollbar(GuiGraphicsExtractor graphics, WeaponHudEditorLayout.Rect content) {
        WeaponHudEditorLayout.Rect thumb = scrollThumb();
        if (thumb == null) {
            return;
        }
        WeaponHudEditorLayout.Rect lane = scrollbarLane();
        graphics.fill(lane.x(), lane.y(), lane.right(), lane.bottom(), 0x4D2B1C3E);
        // A flat bar: the lane is already the shape, so the thumb carries no second outline.
        graphics.fill(thumb.x(), thumb.y(), thumb.right(), thumb.bottom(),
                draggingScroll ? WeaponHudEditorTheme.ACCENT : WeaponHudEditorTheme.ACCENT_DARK);
    }

    private void drawFooter(GuiGraphicsExtractor graphics) {
        WeaponHudEditorLayout.Rect footer = layout.footer();
        WeaponHudEditorTheme.separator(graphics, footer.x(), footer.y() - scaled(5), footer.width());
        int color = statusError ? WeaponHudEditorTheme.WARNING : WeaponHudEditorTheme.TEXT_FAINT;
        // The status wraps instead of running past the panel, so a long parser error stays readable.
        int maxLines = lastExport.isEmpty() ? 2 : 1;
        int y = footer.y();
        for (String line : WeaponHudEditorTheme.wrap(font, status,
                Math.max(8, Math.round(footer.width() / panelScale())), maxLines)) {
            panelText(graphics, line, footer.x(), y, color, false);
            y += panelLineHeight() + 1;
        }
        if (!lastExport.isEmpty()) {
            String shown = "Last export: " + lastExport;
            panelText(graphics, panelTrim(shown, footer.width()), footer.x(), y, WeaponHudEditorTheme.SUCCESS, false);
        }
    }

    // --- dialogs: drawing -------------------------------------------------------------------------------------------

    private int maxDialogScroll() {
        if (dialog != Dialog.OPEN && dialog != Dialog.EXPORT_PACK && dialog != Dialog.FONT
                && dialog != Dialog.TEXTURE && dialog != Dialog.EXCLUSIONS) {
            return 0;
        }
        int rowsHeight = dialogRows.size() * (dialog == Dialog.EXCLUSIONS ? 20 : 22);
        int reserved = dialog == Dialog.OPEN ? 86
                : dialog == Dialog.TEXTURE ? 122
                : dialog == Dialog.EXCLUSIONS ? 128
                : dialog == Dialog.FONT ? (fontAdvancedOpen ? 0 : 160) : 122;
        int viewHeight = Math.max(20, dialogBounds().height() - reserved);
        return Math.max(0, rowsHeight - viewHeight);
    }

    private WeaponHudEditorLayout.Rect dialogBounds() {
        int maxWidth = Math.max(180, width - 24);
        int maxHeight = Math.max(120, height - 24);
        int dialogWidth;
        int dialogHeight;
        switch (dialog) {
            case CREATE -> {
                dialogWidth = 320;
                dialogHeight = 196;
            }
            case COLOR -> {
                dialogWidth = 250;
                dialogHeight = 236;
            }
            case FONT -> {
                dialogWidth = 380;
                dialogHeight = Math.min(330, maxHeight);
            }
            case OPEN -> {
                dialogWidth = 380;
                dialogHeight = Math.min(320, maxHeight);
            }
            case TEXTURE -> {
                dialogWidth = 420;
                dialogHeight = Math.min(340, maxHeight);
            }
            case EXCLUSIONS -> {
                dialogWidth = 360;
                dialogHeight = Math.min(286, maxHeight);
            }
            case EXPORT -> {
                dialogWidth = 326;
                dialogHeight = 210;
            }
            case EXPORT_PACK -> {
                dialogWidth = 360;
                dialogHeight = Math.min(300, maxHeight);
            }
            case OVERWRITE -> {
                dialogWidth = 330;
                dialogHeight = 156;
            }
            case DISCARD -> {
                dialogWidth = 300;
                dialogHeight = 132;
            }
            default -> {
                dialogWidth = 280;
                dialogHeight = 120;
            }
        }
        dialogWidth = Math.min(dialogWidth, maxWidth);
        dialogHeight = Math.min(dialogHeight, maxHeight);
        return new WeaponHudEditorLayout.Rect((width - dialogWidth) / 2, (height - dialogHeight) / 2, dialogWidth,
                dialogHeight);
    }

    /** Draws the colour picker: saturation/value square, hue strip, alpha strip, preview and hex field. */
    private void drawPicker(GuiGraphicsExtractor graphics, WeaponHudEditorLayout.Rect panel) {
        WeaponHudEditorLayout.Rect square = pickerSquare();
        WeaponHudEditorLayout.Rect hueStrip = pickerHueStrip();
        WeaponHudEditorLayout.Rect alphaStrip = pickerAlphaStrip();
        WeaponHudEditorLayout.Rect field = pickerHexField();

        for (int x = 0; x < square.width(); x++) {
            double saturation = square.width() <= 1 ? 0.0 : x / (double) (square.width() - 1);
            int top = WeaponHudEditorColor.toArgb(new WeaponHudEditorColor.Hsv(pickerHue, saturation, 1.0), 255);
            graphics.fillGradient(square.x() + x, square.y(), square.x() + x + 1, square.bottom(), top, 0xFF000000);
        }
        graphics.outline(square.x() - 1, square.y() - 1, square.width() + 2, square.height() + 2,
                WeaponHudEditorTheme.BORDER_BRIGHT);
        int markerX = square.x() + (int) Math.round(pickerSaturation * Math.max(0, square.width() - 1));
        int markerY = square.bottom() - 1 - (int) Math.round(pickerValue * Math.max(0, square.height() - 1));
        graphics.outline(markerX - 3, markerY - 3, 7, 7, 0xFFFFFFFF);
        graphics.outline(markerX - 2, markerY - 2, 5, 5, 0xFF000000);

        for (int y = 0; y < hueStrip.height(); y++) {
            double hue = 360.0 * (y / (double) Math.max(1, hueStrip.height() - 1));
            graphics.fill(hueStrip.x(), hueStrip.y() + y, hueStrip.right(), hueStrip.y() + y + 1,
                    WeaponHudEditorColor.toArgb(new WeaponHudEditorColor.Hsv(hue, 1.0, 1.0), 255));
        }
        graphics.outline(hueStrip.x() - 1, hueStrip.y() - 1, hueStrip.width() + 2, hueStrip.height() + 2,
                WeaponHudEditorTheme.BORDER_BRIGHT);
        int hueY = hueStrip.y() + (int) Math.round(pickerHue / 360.0 * Math.max(0, hueStrip.height() - 1));
        graphics.fill(hueStrip.x() - 2, hueY, hueStrip.right() + 2, hueY + 2, 0xFFFFFFFF);

        // Alpha: a checkerboard under a transparency ramp, so "invisible" and "opaque" are both obvious.
        for (int x = 0; x < alphaStrip.width(); x += 6) {
            for (int y = 0; y < alphaStrip.height(); y += 6) {
                boolean light = ((x / 6) + (y / 6)) % 2 == 0;
                graphics.fill(alphaStrip.x() + x, alphaStrip.y() + y,
                        Math.min(alphaStrip.right(), alphaStrip.x() + x + 6),
                        Math.min(alphaStrip.bottom(), alphaStrip.y() + y + 6),
                        light ? 0xFF3A3346 : 0xFF1E1926);
            }
        }
        int opaque = WeaponHudEditorColor.toArgb(
                new WeaponHudEditorColor.Hsv(pickerHue, pickerSaturation, pickerValue), 255);
        for (int x = 0; x < alphaStrip.width(); x++) {
            int alpha = (int) Math.round(255.0 * x / Math.max(1, alphaStrip.width() - 1));
            graphics.fill(alphaStrip.x() + x, alphaStrip.y(), alphaStrip.x() + x + 1, alphaStrip.bottom(),
                    WeaponHudEditorColor.withAlpha(opaque, alpha));
        }
        graphics.outline(alphaStrip.x() - 1, alphaStrip.y() - 1, alphaStrip.width() + 2, alphaStrip.height() + 2,
                WeaponHudEditorTheme.BORDER_BRIGHT);
        int alphaX = alphaStrip.x() + (int) Math.round(pickerAlpha / 255.0 * Math.max(0, alphaStrip.width() - 1));
        graphics.fill(alphaX, alphaStrip.y() - 2, alphaX + 2, alphaStrip.bottom() + 2, 0xFFFFFFFF);

        graphics.fill(panel.x() + 16, field.y(), panel.x() + 50, field.bottom(), pickedColor());
        graphics.outline(panel.x() + 16, field.y(), 34, field.height(), WeaponHudEditorTheme.BORDER_BRIGHT);
        WeaponHudEditorTheme.field(graphics, field.x(), field.y(), field.width(), field.height());
        // The hint sits at the field's right end, where a typed #AARRGGBB value never reaches.
        graphics.text(font, "#AARRGGBB", field.right() - 58, field.y() + 5, WeaponHudEditorTheme.TEXT_FAINT, false);
    }

    /** Draws the sample line that previews the chosen font, plus where to drop new font definitions. */
    private void drawFontPreview(GuiGraphicsExtractor graphics, WeaponHudEditorLayout.Rect panel) {
        if (fontAdvancedOpen) {
            drawFontSettings(graphics, panel);
            return;
        }
        String fontId = fontPreviewId.isBlank() ? currentFontId() : fontPreviewId;
        WeaponHudFontCatalog.Entry entry = fonts.stream()
                .filter(candidate -> candidate.id().equals(fontId)).findFirst().orElse(null);
        boolean loadable = entry == null || entry.loaded();
        int top = panel.bottom() - 88;
        graphics.text(font, "Preview", panel.x() + 16, top - 10, WeaponHudEditorTheme.TEXT_FAINT, false);
        WeaponHudEditorTheme.field(graphics, panel.x() + 16, top, panel.width() - 32, 26);
        Style style = Style.EMPTY;
        Identifier id = loadable ? fontIdentifier(fontId) : null;
        if (id != null) {
            Identifier rendered = WeaponHudHdFonts.renderFont(id, currentStyle().resolutionScale(),
                    currentStyle().filtering());
            // Only the private variant is registered, never the shared base font.
            if (WeaponHudHdFonts.isVariant(rendered)) {
                WeaponHudFontFilters.remember(rendered, currentStyle().filtering());
            }
            style = style.withFont(new FontDescription.Resource(rendered));
        }
        Component sample = Component.literal("Ammo 42 / 120  -  RELOADING").withStyle(style);
        graphics.text(font, sample, panel.x() + 22, top + 9,
                loadable ? WeaponHudEditorTheme.TEXT : WeaponHudEditorTheme.TEXT_FAINT, true);
        if (!loadable) {
            // Never pretend the default font is the selected one: say why this definition cannot be previewed.
            String reason = entry == null ? "font definition not found" : entry.detail();
            graphics.text(font, WeaponHudEditorTheme.trim(font, "Not previewable: " + reason, panel.width() - 32),
                    panel.x() + 16, top + 30, WeaponHudEditorTheme.WARNING, false);
        }
        String note = selectedFontFile == null
                ? "Font: " + fontId + "   |   import to " + fontDestination
                : "Import as " + selectedFontIdentifier + "   |   only import fonts you may redistribute";
        graphics.text(font, WeaponHudEditorTheme.trim(font, note, panel.width() - 32), panel.x() + 16,
                panel.bottom() - 52, WeaponHudEditorTheme.TEXT_MUTED, false);
    }

    /** Deletes the currently chosen font when it is one the editor imported. */
    private void removeSelectedFont() {
        String id = currentFontId();
        if (!WeaponHudFontCatalog.isImported(id)) {
            status("Only fonts imported by this editor can be removed", true);
            return;
        }
        if (!WeaponHudFontCatalog.removeImported(packs, id)) {
            status("The imported font " + id + " could not be removed", true);
            return;
        }
        chooseFont(WeaponHudConfig.TextStyle.DEFAULT_FONT);
        reloadResources();
        fonts = WeaponHudFontCatalog.entries(packs);
        fontCandidates = WeaponHudFontCatalog.candidates(gameDirectory());
        refreshFontDestination();
        refreshFontRows();
        status("Removed " + id, false);
    }

    /** Re-scans every font source and asks the game to reload resources. */
    private void reloadFonts() {
        reloadResources();
        fonts = WeaponHudFontCatalog.entries(packs);
        fontCandidates = WeaponHudFontCatalog.candidates(gameDirectory());
        refreshFontDestination();
        refreshFontRows();
        status("Font list reloaded", false);
    }

    private void reloadResources() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft != null) {
            minecraft.reloadResourcePacks();
        }
    }

    /** Recomputes the cached import destination; run whenever the pack list may have changed. */
    private void refreshFontDestination() {
        List<ContentPack> writable = WeaponHudFontCatalog.writablePacks(packs);
        if (writable.isEmpty()) {
            fontDestination = "no writable content pack";
            fontNamespace = "";
            return;
        }
        ContentPack pack = writable.get(0);
        fontNamespace = pack.resourceNamespaces().get(0);
        fontDestination = pack.id() + " (assets/" + fontNamespace + "/font/editor/)";
    }

    /**
     * @param fontId the value stored in a text style
     * @return the resource the game's font manager loads, or {@code null} for the built-in font
     */
    private Identifier fontIdentifier(String fontId) {
        if (fontId == null || fontId.isBlank() || WeaponHudFontCatalog.DEFAULT_ID.equals(fontId)) {
            return null;
        }
        String value = fontId;
        String namespace = Constants.MOD_ID;
        int separator = value.indexOf(':');
        if (separator > 0) {
            namespace = value.substring(0, separator);
            value = value.substring(separator + 1);
        } else if (document != null && document.pack() != null && !document.pack().resourceNamespaces().isEmpty()) {
            namespace = document.pack().resourceNamespaces().get(0);
        }
        if (value.endsWith(".json")) {
            value = value.substring(0, value.length() - ".json".length());
        }
        if (value.isEmpty()) {
            return null;
        }
        try {
            return Identifier.fromNamespaceAndPath(namespace, value);
        } catch (RuntimeException exception) {
            return null;
        }
    }

    /** Draws the four rasterization labels and the live sample; the fields themselves are widgets. */
    private void drawFontSettings(GuiGraphicsExtractor graphics, WeaponHudEditorLayout.Rect panel) {
        String[] labels = {"Size", "Oversample", "Shift X", "Shift Y"};
        int top = panel.y() + 52;
        for (int index = 0; index < labels.length; index++) {
            graphics.text(font, labels[index], panel.x() + 16, top + index * 24 + 4,
                    WeaponHudEditorTheme.TEXT_MUTED, false);
            WeaponHudEditorTheme.field(graphics, panel.x() + 130, top + index * 24,
                    panel.width() - 146, 16);
        }
        graphics.text(font, WeaponHudEditorTheme.trim(font,
                "Higher oversampling smooths edges; lower keeps them pixelated.", panel.width() - 32),
                panel.x() + 16, top + 100, WeaponHudEditorTheme.TEXT_FAINT, false);
        String id = fontPreviewId;
        graphics.text(font, WeaponHudEditorTheme.trim(font, "Font: " + id, panel.width() - 32),
                panel.x() + 16, top + 112, WeaponHudEditorTheme.ACCENT_LIGHT, false);
    }

    /**
     * Draws the texture browser: the drop area and the category list. The rows and the Select/Close buttons are real
     * widgets drawn by the screen, exactly like every other dialog.
     */
    private void drawTextureBrowser(GuiGraphicsExtractor graphics, WeaponHudEditorLayout.Rect panel) {
        if (dialogRows.isEmpty()) {
            graphics.centeredText(font, "No textures were found - drop a PNG below to import one.",
                    panel.x() + panel.width() / 2, panel.y() + 58, WeaponHudEditorTheme.TEXT_MUTED);
        }
        // Drag-and-drop target. Minecraft reports dropped files screen-wide, so this rectangle is a visual prompt rather
        // than a hitbox: a drop anywhere on the open window imports, which is what a creator expects.
        WeaponHudEditorLayout.Rect drop = new WeaponHudEditorLayout.Rect(panel.x() + 16, panel.bottom() - 92,
                panel.width() - 32, 40);
        WeaponHudEditorTheme.subPanel(graphics, drop.x(), drop.y(), drop.width(), drop.height());
        graphics.outline(drop.x(), drop.y(), drop.width(), drop.height(), WeaponHudEditorTheme.ACCENT_DARK);
        graphics.centeredText(font, "Drop PNG files here to import", drop.x() + drop.width() / 2, drop.y() + 11,
                WeaponHudEditorTheme.ACCENT_LIGHT);
        graphics.centeredText(font, "Copied into the active content pack", drop.x() + drop.width() / 2,
                drop.y() + 25, WeaponHudEditorTheme.TEXT_FAINT);
    }

    private void drawDialog(GuiGraphicsExtractor graphics) {
        graphics.fill(0, 0, width, height, 0xB8050309);
        WeaponHudEditorLayout.Rect panel = dialogBounds();
        WeaponHudEditorTheme.rounded(graphics, panel.x(), panel.y(), panel.width(), panel.height(),
                WeaponHudEditorTheme.PANEL, WeaponHudEditorTheme.ACCENT_DARK);
        WeaponHudEditorTheme.accentBar(graphics, panel.x() + 1, panel.y() + 1, panel.width() - 2, 3);
        String title;
        String description;
        switch (dialog) {
            case CREATE -> {
                title = "Create New HUD";
                description = "Name the HUD and choose the namespace its identifier uses.";
            }
            case OPEN -> {
                title = "Open HUD";
                description = "Content packs and the custom folder. Heat UI documents are excluded.";
            }
            case EXPORT -> {
                title = "Export HUD";
                description = "Choose one of the two destinations. Nothing is overwritten without confirmation.";
            }
            case EXPORT_PACK -> {
                title = "Export to Content Pack";
                description = "The file goes to assets/<namespace>/hud_ui/ inside the selected pack.";
            }
            case OVERWRITE -> {
                title = "File Already Exists";
                description = "Choose Overwrite, a unique name, or cancel. Nothing has been written yet.";
            }
            case DISCARD -> {
                title = "Discard Changes?";
                description = "The current document has unsaved changes.";
            }
            case COLOR -> {
                title = "Pick " + (colorLabel.isEmpty() ? "Colour" : colorLabel);
                description = "Drag the square, then choose hue and transparency.";
            }
            case FONT -> {
                title = fontAdvancedOpen ? "Font settings" : "Fonts";
                description = fontAdvancedOpen
                        ? "TrueType rasterization for the selected import; saving reloads the font."
                        : "Minecraft, resource packs, gunpacks, imports and system files. Preview, then Apply.";
            }
            case TEXTURE -> {
                title = textureTarget == TextureTarget.BACKGROUND ? "Background Texture" : "Alpha Overlay Texture";
                description = "Pick a texture, drop a PNG below, or import a file. Imports copy into a content pack.";
            }
            case EXCLUSIONS -> {
                title = "Excluded Elements";
                description = "Selected elements bypass the global HUD rotation. Apply to save, or Cancel to restore.";
            }
            default -> {
                title = "";
                description = "";
            }
        }
        graphics.text(font, title, panel.x() + 16, panel.y() + 14, WeaponHudEditorTheme.ACCENT_LIGHT, true);
        graphics.text(font, WeaponHudEditorTheme.trim(font, description, panel.width() - 32), panel.x() + 16,
                panel.y() + 29, WeaponHudEditorTheme.TEXT_MUTED, false);
        WeaponHudEditorTheme.separator(graphics, panel.x() + 12, panel.y() + 42, panel.width() - 24);

        switch (dialog) {
            case CREATE -> {
                graphics.text(font, "Pack namespace", panel.x() + 16, panel.y() + 52, WeaponHudEditorTheme.TEXT_MUTED,
                        false);
                WeaponHudEditorTheme.field(graphics, panel.x() + 16, panel.y() + 63, panel.width() - 32, 18);
                String namespace = namespaceBox == null ? pendingNamespace : namespaceBox.getValue().trim();
                String slug = WeaponHudCatalog.slug(promptBox == null ? "" : promptBox.getValue());
                boolean usableNamespace = !namespace.isEmpty()
                        && ResourceId.tryParse(namespace + ":" + slug).isValid();
                String identifier = "hud_id: " + (namespace.isEmpty() ? "<namespace>" : namespace) + ":" + slug;
                graphics.text(font, WeaponHudEditorTheme.trim(font, identifier, panel.width() - 32), panel.x() + 16,
                        panel.y() + 84, usableNamespace ? WeaponHudEditorTheme.ACCENT : WeaponHudEditorTheme.WARNING,
                        false);
                graphics.text(font, "HUD name", panel.x() + 16, panel.y() + 97, WeaponHudEditorTheme.TEXT_MUTED,
                        false);
                WeaponHudEditorTheme.field(graphics, panel.x() + 16, panel.y() + 108, panel.width() - 32, 18);
                graphics.text(font, "File: " + slug + ".json", panel.x() + 16, panel.y() + 129,
                        WeaponHudEditorTheme.TEXT_FAINT, false);
                if (!usableNamespace) {
                    graphics.text(font, "Namespace allows a-z 0-9 _ . -", panel.x() + 16, panel.y() + 140,
                            WeaponHudEditorTheme.WARNING, false);
                }
            }
            case OPEN -> {
                if (openEntries.isEmpty()) {
                    graphics.centeredText(font, "No ammo HUD documents were found.",
                            panel.x() + panel.width() / 2, panel.y() + 66, WeaponHudEditorTheme.TEXT_MUTED);
                }
            }
            case EXPORT -> {
                int half = (panel.width() - 44) / 2;
                String customPath = WeaponHudEditorTheme.trim(font, "arg_weapon_data/hud_ui/weapon_hud/", half);
                String packPath = WeaponHudEditorTheme.trim(font, "assets/<namespace>/hud_ui/", half);
                graphics.centeredText(font, customPath, panel.x() + 16 + half / 2, panel.y() + 50,
                        WeaponHudEditorTheme.TEXT_FAINT);
                graphics.centeredText(font, packPath, panel.x() + 28 + half + half / 2, panel.y() + 50,
                        WeaponHudEditorTheme.TEXT_FAINT);
                graphics.text(font, "File name", panel.x() + 16, panel.y() + 106, WeaponHudEditorTheme.TEXT_MUTED,
                        false);
                WeaponHudEditorTheme.field(graphics, panel.x() + 76, panel.y() + 102,
                        panel.width() - 92, 18);
            }
            case EXPORT_PACK -> {
                if (packs.isEmpty()) {
                    graphics.centeredText(font, "No content packs were discovered.",
                            panel.x() + panel.width() / 2, panel.y() + 60, WeaponHudEditorTheme.TEXT_MUTED);
                }
                graphics.text(font, "File name", panel.x() + 16, panel.y() + panel.height() - 57,
                        WeaponHudEditorTheme.TEXT_MUTED, false);
                WeaponHudEditorTheme.field(graphics, panel.x() + 76, panel.y() + panel.height() - 62,
                        panel.width() - 92, 18);
            }
            case OVERWRITE -> {
                String file = pendingOverwrite == null ? "(unknown file)" : pendingOverwrite.getFileName().toString();
                graphics.text(font, WeaponHudEditorTheme.trim(font, file, panel.width() - 32), panel.x() + 16,
                        panel.y() + 54, WeaponHudEditorTheme.WARNING, false);
                String path = pendingOverwrite == null ? "" : pendingOverwrite.toString();
                graphics.text(font, WeaponHudEditorTheme.trim(font, path, panel.width() - 32), panel.x() + 16,
                        panel.y() + 66, WeaponHudEditorTheme.TEXT_FAINT, false);
            }
            case DISCARD -> graphics.text(font, "Discard them, or keep editing?", panel.x() + 16, panel.y() + 54,
                    WeaponHudEditorTheme.TEXT, false);
            case COLOR -> drawPicker(graphics, panel);
            case FONT -> drawFontPreview(graphics, panel);
            case TEXTURE -> drawTextureBrowser(graphics, panel);
            case EXCLUSIONS -> {
                String summary = exclusionDraft.isEmpty() ? "No elements excluded"
                        : exclusionDraft.size() + " selected";
                graphics.text(font, summary, panel.x() + 16, panel.y() + 48,
                        WeaponHudEditorTheme.TEXT_MUTED, false);
            }
            default -> {
            }
        }

        int color = statusError ? WeaponHudEditorTheme.WARNING : WeaponHudEditorTheme.TEXT_FAINT;
        graphics.text(font, WeaponHudEditorTheme.trim(font, status, panel.width() - 32), panel.x() + 16,
                panel.bottom() - 36, color, false);
    }
}
