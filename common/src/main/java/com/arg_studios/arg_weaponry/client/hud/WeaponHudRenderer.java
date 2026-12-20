package com.arg_studios.arg_weaponry.client.hud;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.ArgWeaponry;
import com.arg_studios.arg_weaponry.client.aiming.WeaponAiming;
import com.arg_studios.arg_weaponry.client.input.WeaponReloadInput;
import com.arg_studios.arg_weaponry.config.ArgConfig;
import com.arg_studios.arg_weaponry.item.WeaponItem;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.pack.ContentPackResources;
import com.arg_studios.arg_weaponry.weapon.AmmoCapacity;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.arg_studios.arg_weaponry.weapon.ammo.AmmunitionRegistry;
import com.arg_studios.arg_weaponry.weapon.ammo.ReserveAmmunition;
import com.arg_studios.arg_weaponry.weapon.state.WeaponState;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Draws the weapon HUD of the held weapon.
 *
 * <h2>Independence</h2>
 * <p>Nothing here reads {@code WeaponViewController}, a pose, a transition or a cross-fade: the HUD is a pure overlay built
 * from the item's synchronized state ({@link WeaponState}), the player's inventory and the client's reload tracker. A weapon
 * therefore shows the same HUD whether its animation system is idle, drawing, reloading or inspecting.</p>
 *
 * <h2>Sources</h2>
 * <ul>
 *   <li>ammunition and fire mode - {@code WeaponState} on the held stack, which vanilla synchronizes;</li>
 *   <li>magazine capacity - the weapon definition, so an unlimited weapon shows {@code \u221E};</li>
 *   <li>reserve - the same pure rules the reload uses ({@link AmmunitionRegistry} + {@link ReserveAmmunition}), so the HUD
 *   can never promise ammunition a reload would refuse;</li>
 *   <li>reloading - {@link WeaponReloadInput#isReloading(InteractionHand)}, the client's record of the server's answers;</li>
 *   <li>alpha layer - the held weapon's own {@code alpha_layer_texture} when it declares one, otherwise the HUD document's;
 *   the background texture always comes from the HUD document;
 *   <li>HUD - {@code hud_id} (or {@code custom_hud_ui}) of the weapon, loaded through {@link WeaponHudConfigs}, falling back
 *   to {@link WeaponHudConfig#defaults()} when the pack provides none.</li>
 * </ul>
 *
 * <h2>Global switch</h2>
 * <p>{@link ArgConfig#hudEnabled()} turns every weapon HUD off, and the document's own {@code enabled_hud} turns one off.
 * Both must allow drawing. Turning the HUD off changes nothing else: the weapon keeps firing, reloading, aiming and animating
 * exactly as before.</p>
 *
 * <h2>Failure policy</h2>
 * <p>A texture that cannot be loaded is reported once and skipped - the elements are still drawn, and the other texture is
 * still drawn. A font that cannot be resolved falls back to the game's own font with a warning. Nothing in this class may
 * throw: an exception while extracting the HUD would break the whole overlay pass.</p>
 */
public final class WeaponHudRenderer {

    /** The textures and fonts already reported as missing, so a broken pack does not flood the log every frame. */
    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    /** Resolved texture identifiers, keyed by the creator's spelling; identifiers are immutable, so this never goes stale. */
    private static final Map<String, Optional<Identifier>> TEXTURES = new ConcurrentHashMap<>();

    /** HUD documents that have reported their textures and rectangle once, so the log is not repeated every frame. */
    private static final Set<String> DRAWN = ConcurrentHashMap.newKeySet();

    /** The smoothed origin; see {@link WeaponHudOrigin} for when it eases and when it snaps. */
    private static final WeaponHudOrigin ORIGIN = new WeaponHudOrigin();

    /** The camera-driven {@code inertia} displacement; see {@link WeaponHudInertia}. */
    private static final WeaponHudInertia INERTIA = new WeaponHudInertia();

    /**
     * Per-notification state that has to survive between frames, keyed by HUD document and notification name: the
     * animation clock and the ADS visibility transition. Two notifications therefore never share either.
     */
    private static final Map<String, NotificationState> NOTIFICATIONS = new ConcurrentHashMap<>();

    /** The notification keys drawn this frame, so a notification that disappears restarts its animation next time. */
    private static final Set<String> SHOWN_NOTIFICATIONS = ConcurrentHashMap.newKeySet();

    /**
     * Where one element is transformed: the global block it is allowed to use, the HUD pivot/extent and the clip rectangle.
     */
    private record RotationSpace(WeaponHudConfig.Rotation global, float centerX, float centerY, float extent,
                                 ScreenRectangle clip) {
    }

    /** The cross-frame state of one notification. */
    private static final class NotificationState {

        private final WeaponHudAds ads = new WeaponHudAds();
        private double seconds;
    }

    /**
     * What one notification needs to draw this frame.
     *
     * @param animation  the animation frame
     * @param adsOpacity the ADS visibility factor, {@code 0..1}
     */
    private record NotificationFrame(WeaponHudAnimation.Frame animation, double adsOpacity) {
    }

    private WeaponHudRenderer() {
    }

    /**
     * Draws the HUD of the held weapon, if there is one and the configuration allows it.
     *
     * @param graphics the GUI extractor
     * @param delta    the frame delta, used for the inertia smoothing
     */
    public static void render(GuiGraphicsExtractor graphics, DeltaTracker delta) {
        if (graphics == null || !ArgConfig.hudEnabled()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.player == null) {
            return;
        }
        try {
            Held held = heldWeapon(minecraft);
            if (held == null) {
                resetInertia();
                return;
            }
            WeaponHudConfig config = WeaponHudConfigs.instance().get(held.pack(), held.definition().customHudUi());
            if (!config.visible()) {
                return;
            }
            WeaponHudData data = data(minecraft, held);
            double frameSeconds = elapsedSeconds(delta);
            // guiWidth()/guiHeight() are Minecraft's GUI-scaled dimensions: the layout is computed in exactly the units the
            // extractor draws in, so the player's GUI Scale is already applied and must never be applied again here.
            WeaponHudLayout layout = WeaponHudLayout.of(config, graphics.guiWidth(), graphics.guiHeight());
            WeaponHudLayout placed = ORIGIN.place(config, layout, frameSeconds);
            // The inertia displaces the whole rectangle - background, alpha layer, elements and notifications - on top of the
            // anchor the document asks for, and is clamped so the shift can never push the HUD off the screen.
            WeaponHudInertia.Offset sway = INERTIA.update(minecraft.player.getYRot(), minecraft.player.getXRot(),
                    config.inertia(), frameSeconds);
            placed = placed.shifted(sway.x(), sway.y()).clamped();
            ScreenRectangle clip = new ScreenRectangle(0, 0, graphics.guiWidth(), graphics.guiHeight());
            drawBackground(graphics, config, placed, held.pack(), held.definition(), clip);
            // The accepted aiming state of the weapon - the same state the pose, the zoom and the sprint guard use. It is
            // false while aiming is refused (a reload, an inspection, no weapon) and while nothing is held, so a
            // notification never fades because of a raw right-click that the weapon itself ignored.
            boolean aiming = WeaponAiming.isAiming();
            drawElements(graphics, config, placed, data, held.pack(), frameSeconds, aiming, clip);
            forgetHiddenNotifications();
        } catch (RuntimeException e) {
            Constants.LOG.warn("[ARG] The weapon HUD could not be drawn: {}", e.toString());
        }
    }

    /** A held weapon, with the pack it came from and the hand it is in. */
    private record Held(WeaponItem item, WeaponDefinition definition, ContentPack pack, ItemStack stack,
                        InteractionHand hand) {
    }

    private static Held heldWeapon(Minecraft minecraft) {
        for (InteractionHand hand : new InteractionHand[]{InteractionHand.MAIN_HAND, InteractionHand.OFF_HAND}) {
            ItemStack stack = minecraft.player.getItemInHand(hand);
            if (stack.getItem() instanceof WeaponItem weapon) {
                return new Held(weapon, weapon.definition(), weapon.pack(), stack, hand);
            }
        }
        return null;
    }

    private static WeaponHudData data(Minecraft minecraft, Held held) {
        WeaponState state = held.item().state(held.stack());
        int ammo = state == null ? 0 : state.ammo();
        // The capacity of this stack, not of the definition: a fitted magazine may replace the gun's own size, so the
        // HUD has to show the same number the reload and the firing rules use.
        AmmoCapacity effective = held.item().ammoCapacity(held.stack());
        int capacity = effective != null && effective.isFinite() ? effective.rounds() : 0;
        int reserve = 0;
        try {
            var ids = AmmunitionRegistry.compatibleItemIds(held.definition());
            if (!ids.isEmpty()) {
                reserve = ReserveAmmunition.count(ids, ReserveAmmunition.slotsOf(minecraft.player.getInventory()));
            }
        } catch (RuntimeException e) {
            Constants.LOG.debug("[ARG] The weapon HUD could not count the reserve ammunition: {}", e.toString());
        }
        boolean reloading = WeaponReloadInput.isReloading(held.hand());
        String fireMode = state == null || state.fireMode() == null ? null : state.fireMode().serializedName();
        return WeaponHudData.of(ammo, capacity, reserve, fireMode, reloading);
    }

    /**
     * @param delta the frame delta the game reports, may be {@code null}
     * @return the frame time in seconds, clamped to a sane range
     */
    private static double elapsedSeconds(DeltaTracker delta) {
        float ticks = delta == null ? 0.0F : delta.getRealtimeDeltaTicks();
        return Math.max(0.0, Math.min(0.25, ticks / 20.0));
    }

    private static void resetInertia() {
        ORIGIN.reset();
        INERTIA.reset();
        NOTIFICATIONS.clear();
        SHOWN_NOTIFICATIONS.clear();
    }

    /**
     * Drops the state of every notification that was not drawn this frame, so its animation and its ADS transition start
     * over when it returns instead of resuming half-way.
     */
    private static void forgetHiddenNotifications() {
        NOTIFICATIONS.keySet().retainAll(SHOWN_NOTIFICATIONS);
        SHOWN_NOTIFICATIONS.clear();
    }

    /** Forgets the smoothed origin and the resolved textures; called by the client resource-reload hook. */
    public static void invalidate() {
        resetInertia();
        TEXTURES.clear();
        DRAWN.clear();
        REPORTED.clear();
        WeaponHudConfigs.instance().clear();
    }

    // ---------------------------------------------------------------- drawing

    private static void drawBackground(GuiGraphicsExtractor graphics, WeaponHudConfig config, WeaponHudLayout layout,
                                       ContentPack pack, WeaponDefinition definition, ScreenRectangle clip) {
        Identifier background = texture(config.background(), "background_texture", pack);
        Identifier alpha = texture(alphaLayer(config, definition), "alpha_layer_texture", pack);
        if (DRAWN.add(config.sourceName() + "|" + layout.screenWidth() + "x" + layout.screenHeight())) {
            // One line per HUD per GUI area, so a creator can tell from a log whether the textures were actually submitted,
            // exactly where, and which GUI area (and GUI scale) that rectangle belongs to. No screenshot is needed to answer
            // "is the background drawing, and does the HUD follow the GUI scale?".
            int[] edges = WeaponHudLayout.textureEdges(layout);
            Minecraft minecraft = Minecraft.getInstance();
            Constants.LOG.info("[ARG] Weapon HUD '{}' over GUI {}x{} (scale {}) draws background {} and alpha layer {} at "
                            + "({},{})-({},{})", config.sourceName(), layout.screenWidth(), layout.screenHeight(),
                    minecraft == null || minecraft.getWindow() == null ? 0 : minecraft.getWindow().getGuiScale(),
                    background == null ? "none" : background, alpha == null ? "none" : alpha, edges[0], edges[1],
                    edges[2], edges[3]);
            // The parsed presentation, on its own line: size, transparency and animation are properties a creator cannot see
            // in a log otherwise, and a wrong value is much easier to find here than in a screenshot.
            Constants.LOG.info("[ARG] Weapon HUD '{}' styling: sizes reloading={} low_ammo={} ammo={} reserve={} fireMode={}; "
                            + "transparency reloading={} low_ammo={} ammo={} reserve={} fireMode={}; animations "
                            + "reloading={} low_ammo={}; ads reloading={} low_ammo={}; notification anchors (screen {}x{}) "
                            + "reloading={},{} low_ammo={},{}",
                    config.sourceName(), config.reloading().size(),
                    config.lowAmmo().text().size(), config.ammoCounter().size(), config.reserveAmmo().size(),
                    config.fireMode().size(), config.reloading().transparency(), config.lowAmmo().text().transparency(),
                    config.ammoCounter().transparency(), config.reserveAmmo().transparency(),
                    config.fireMode().transparency(), describe(config.reloading().animation()),
                    describe(config.lowAmmo().text().animation()), describe(config.reloading().adsVisibility()),
                    describe(config.lowAmmo().text().adsVisibility()), layout.screenWidth(), layout.screenHeight(),
                    layout.notificationAnchorX(config.reloading()), layout.notificationAnchorY(config.reloading()),
                    layout.notificationAnchorX(config.lowAmmo().text()),
                    layout.notificationAnchorY(config.lowAmmo().text()));
        }
        if (background != null) {
            blit(graphics, background, layout, config.rotation(), clip);
        }
        // The alpha layer is decorative: it is drawn after the background and before every element, and a missing one simply
        // leaves the background alone. A document that declares the alpha_overlay block places that layer at its own
        // offset and size, independently of the background rectangle; the older flat alpha_layer_texture covers the HUD.
        if (alpha != null) {
            WeaponHudConfig.AlphaOverlay overlay = config.alphaOverlay();
            if (overlay == null) {
                blit(graphics, alpha, layout, config.rotation(), clip);
            } else {
                blitOverlay(graphics, alpha, layout, overlay, config.rotation(), clip);
            }
        }
    }

    /**
     * Draws the alpha overlay at the rectangle its own {@code alpha_overlay} block describes.
     *
     * <p>The rectangle is the HUD rectangle moved by the block's {@code x}/{@code y} and sized by
     * {@code overlay_size.size_by_width}/{@code size_by_height}. A degenerate rectangle is reported once and skipped,
     * exactly like the background, so a bad overlay can never draw nothing without a diagnostic.</p>
     */
    private static void blitOverlay(GuiGraphicsExtractor graphics, Identifier texture, WeaponHudLayout layout,
                                    WeaponHudConfig.AlphaOverlay overlay, WeaponHudConfig.Rotation rotation,
                                    ScreenRectangle clip) {
        int[] edges = WeaponHudLayout.textureEdges(layout);
        int x0 = edges[0] + overlay.x();
        int y0 = edges[1] + overlay.y();
        int x1 = x0 + overlay.width();
        int y1 = y0 + overlay.height();
        if (x1 <= x0 || y1 <= y0) {
            report("degenerate-overlay|" + texture, "[ARG] The weapon HUD alpha overlay '" + texture
                    + "' was placed in an empty rectangle (" + x0 + "," + y0 + " to " + x1 + "," + y1
                    + "); it is not drawn");
            return;
        }
        blitRect(graphics, texture, layout, x0, y0, x1, y1, rotation, clip);
    }

    /**
     * Draws one HUD document into the current GUI, exactly as the world overlay draws it.
     *
     * <p>This is the editor's preview entry point: it takes the document, the placed rectangle and the numbers to draw,
     * and reuses the same background, element and notification code the game runs every frame. It never looks at the held
     * weapon, so a creator can lay out a HUD without equipping anything, and the preview data only ever reaches this call.
     * The weapon-level overlay override is deliberately not consulted: the editor edits the HUD document, so the document's
     * own alpha layer is what it must show.</p>
     *
     * @param graphics the extractor
     * @param config   the document to draw
     * @param layout   where the rectangle sits, in the coordinate space the caller has established
     * @param data     the values to draw, normally controlled preview values
     * @param pack     the pack the textures belong to, may be {@code null}
     */
    public static void drawDocument(GuiGraphicsExtractor graphics, WeaponHudConfig config, WeaponHudLayout layout,
                                    WeaponHudData data, ContentPack pack) {
        drawDocument(graphics, config, layout, data, pack, 1.0 / 60.0, false);
    }

    /**
     * Draws one HUD document with an explicit frame time and aim state.
     *
     * <p>The editor uses this overload so notification animations and ADS visibility transitions advance exactly as they do
     * in play, while the simple overload keeps the previous behaviour for other callers.</p>
     *
     * @param graphics     the extractor
     * @param config       the document to draw
     * @param layout       where the rectangle sits
     * @param data         the values to draw
     * @param pack         the pack the textures belong to, may be {@code null}
     * @param frameSeconds the frame time used by the notification animation clock
     * @param aiming       whether the player is aiming, used by {@code ads_visibility}
     */
    public static void drawDocument(GuiGraphicsExtractor graphics, WeaponHudConfig config, WeaponHudLayout layout,
                                    WeaponHudData data, ContentPack pack, double frameSeconds, boolean aiming) {
        drawDocument(graphics, config, layout, data, pack, frameSeconds, aiming, fullScreen(graphics));
    }

    /**
     * Draws one HUD document clipped to {@code clip}.
     *
     * <p>The clip is carried explicitly because projected render states are added directly to Minecraft's GUI render state;
     * they do not inherit the extractor's scissor stack. The editor passes its preview viewport, while the world overlay passes
     * the whole GUI area.</p>
     */
    public static void drawDocument(GuiGraphicsExtractor graphics, WeaponHudConfig config, WeaponHudLayout layout,
                                    WeaponHudData data, ContentPack pack, double frameSeconds, boolean aiming,
                                    ScreenRectangle clip) {
        if (graphics == null || config == null || layout == null || data == null) {
            return;
        }
        ScreenRectangle effectiveClip = clip == null ? fullScreen(graphics) : clip;
        drawBackground(graphics, config, layout, pack, null, effectiveClip);
        drawElements(graphics, config, layout, data, pack, frameSeconds, aiming, effectiveClip);
    }

    /**
     * Draws only the HUD's alpha overlay, at its own rectangle, on top of whatever is already in the GUI.
     *
     * <p>The editor's overlay-editing mode dims the rest of the preview and uses this to keep the overlay itself at full
     * brightness. It resolves and draws exactly what the runtime draws, so the preview cannot diverge from the game.</p>
     *
     * @param graphics the extractor
     * @param config   the document
     * @param layout   where the HUD rectangle sits, in the coordinate space the caller has established
     * @param pack     the pack the texture belongs to, may be {@code null}
     */
    public static void drawAlphaOverlay(GuiGraphicsExtractor graphics, WeaponHudConfig config, WeaponHudLayout layout,
                                        ContentPack pack) {
        drawAlphaOverlay(graphics, config, layout, pack, fullScreen(graphics));
    }

    /**
     * Draws only the alpha overlay clipped to {@code clip}, with the document's global rotation.
     */
    public static void drawAlphaOverlay(GuiGraphicsExtractor graphics, WeaponHudConfig config, WeaponHudLayout layout,
                                        ContentPack pack, ScreenRectangle clip) {
        if (graphics == null || config == null || layout == null) {
            return;
        }
        Identifier alpha = texture(alphaLayer(config, null), "alpha_layer_texture", pack);
        if (alpha == null) {
            return;
        }
        ScreenRectangle effectiveClip = clip == null ? fullScreen(graphics) : clip;
        WeaponHudConfig.AlphaOverlay overlay = config.alphaOverlay();
        if (overlay == null) {
            blit(graphics, alpha, layout, config.rotation(), effectiveClip);
        } else {
            blitOverlay(graphics, alpha, layout, overlay, config.rotation(), effectiveClip);
        }
    }

    /**
     * The alpha layer the HUD draws: the weapon's own {@code alpha_layer_texture} when it has a usable one,
     * otherwise the HUD document's, otherwise none. See {@link WeaponHudOverlay} for the rule itself; this is only
     * the renderer's reporting seam for a value that cannot be used.
     */
    private static WeaponHudConfig.Texture alphaLayer(WeaponHudConfig config, WeaponDefinition definition) {
        return WeaponHudOverlay.alphaLayer(config, definition,
                message -> report("hud-alpha|" + message, message));
    }

    /**
     * Draws one texture across the HUD rectangle.
     *
     * <p>{@code GuiGraphicsExtractor.blit(Identifier, int, int, int, int, float, float, float, float)} takes the rectangle as
     * <strong>edges</strong> - {@code (x0, y0, x1, y1)} - and its UVs in {@code (u0, u1, v0, v1)} order, not as a width and a
     * height. Passing an origin and a size there produces an inverted rectangle (right of the left edge, below the top edge)
     * and a degenerate UV range, which draws nothing at all: that was exactly why the background and the overlay were missing
     * while every text element worked.</p>
     */
    private static void blit(GuiGraphicsExtractor graphics, Identifier texture, WeaponHudLayout layout,
                             WeaponHudConfig.Rotation rotation, ScreenRectangle clip) {
        int[] edges = WeaponHudLayout.textureEdges(layout);
        if (edges[2] <= edges[0] || edges[3] <= edges[1]) {
            // Never silently invisible again: an empty rectangle is always a bug in the caller, not in the pack.
            report("degenerate|" + texture, "[ARG] The weapon HUD texture '" + texture + "' was placed in an empty "
                    + "rectangle (" + edges[0] + "," + edges[1] + " to " + edges[2] + "," + edges[3] + "); it is not drawn");
            return;
        }
        blitRect(graphics, texture, layout, edges[0], edges[1], edges[2], edges[3], rotation, clip);
    }

    /**
     * Draws one texture rectangle under the global HUD rotation.
     *
     * <p>2D is an ordinary pose rotation, which keeps Minecraft's blit path and its sampling. 2.5D/3D submits projected,
     * tessellated geometry with the same {@code GUI_TEXTURED} pipeline. Both paths use the HUD rectangle's centre and largest
     * dimension as the global pivot and perspective extent, so the background and alpha overlay can never drift apart.</p>
     */
    private static void blitRect(GuiGraphicsExtractor graphics, Identifier texture, WeaponHudLayout layout,
                                 int x0, int y0, int x1, int y1, WeaponHudConfig.Rotation rotation,
                                 ScreenRectangle clip) {
        if (HudRotationGeometry.identity(rotation)) {
            graphics.blit(texture, x0, y0, x1, y1, 0.0F, 1.0F, 0.0F, 1.0F);
            return;
        }
        float centerX = layout.x() + layout.width() / 2.0F;
        float centerY = layout.y() + layout.height() / 2.0F;
        float extent = Math.max(layout.width(), layout.height());
        if (HudRotationGeometry.affine2d(rotation, null)) {
            pushRotation2D(graphics, rotation, centerX, centerY);
            try {
                graphics.blit(texture, x0, y0, x1, y1, 0.0F, 1.0F, 0.0F, 1.0F);
            } finally {
                graphics.pose().popMatrix();
            }
            return;
        }
        Matrix4f matrix = HudRotationGeometry.pose4(graphics.pose())
                .mul(HudRotationGeometry.projectedModel(rotation, centerX, centerY, extent));
        HudProjectedBlitState.submit(graphics, matrix, texture, x0, y0, x1, y1, 0.0F, 1.0F, 0.0F, 1.0F,
                0xFFFFFFFF, true, clip);
    }

    private static void drawElements(GuiGraphicsExtractor graphics, WeaponHudConfig config, WeaponHudLayout layout,
                                     WeaponHudData data, ContentPack pack, double frameSeconds, boolean aiming,
                                     ScreenRectangle clip) {
        Minecraft minecraft = Minecraft.getInstance();
        Font font = minecraft.font;
        // The HUD's own condition is evaluated once per frame and reused by the notification and by the element colours.
        boolean lowAmmo = config.lowAmmo() != null && config.lowAmmo().condition().matches(data);
        boolean reloadTextVisible = config.reloading().enabled() && data.reloading();
        float centerX = layout.x() + layout.width() / 2.0F;
        float centerY = layout.y() + layout.height() / 2.0F;
        float extent = Math.max(layout.width(), layout.height());

        WeaponHudConfig.Element ammo = config.ammoCounter();
        if (ammo.enabled()) {
            drawElement(graphics, font, layout.elementX(ammo), layout.elementY(ammo), ammo, data.ammoText(),
                    elementColor(ammo, data.magazineEmpty(), lowAmmo), pack,
                    space(config.rotation(), "ammo_counter", centerX, centerY, extent, clip));
        }

        WeaponHudConfig.Element reserve = config.reserveAmmo();
        if (reserve.enabled() && !(reserve.hideOnReloadText() && reloadTextVisible)) {
            drawElement(graphics, font, layout.elementX(reserve), layout.elementY(reserve), reserve,
                    data.reserveText(), elementColor(reserve, data.reserveEmpty(), lowAmmo), pack,
                    space(config.rotation(), "reserve_ammo", centerX, centerY, extent, clip));
        }

        WeaponHudConfig.Element fireMode = config.fireMode();
        if (fireMode.enabled() && !(fireMode.hideOnReloadText() && reloadTextVisible)) {
            String label = data.fireModeLabel(config.fireModeLabels());
            if (!label.isEmpty()) {
                drawElement(graphics, font, layout.elementX(fireMode), layout.elementY(fireMode), fireMode, label,
                        elementColor(fireMode, false, lowAmmo), pack,
                        space(config.rotation(), "fireModeText", centerX, centerY, extent, clip));
            }
        }

        if (reloadTextVisible) {
            drawNotification(graphics, font, config.reloading(), layout, lowAmmo, pack,
                    notificationState(config, "reloading", config.reloading(), frameSeconds, aiming),
                    space(config.rotation(), "reloading_text", centerX, centerY, extent, clip));
        }
        WeaponHudConfig.LowAmmo warning = config.lowAmmo();
        if (lowAmmo && warning.text().enabled()) {
            // The warning is deliberately not hidden by the reload notification: a reload that is running is exactly when a
            // player wants to see it.
            drawNotification(graphics, font, warning.text(), layout, true, pack,
                    notificationState(config, "low_ammo", warning.text(), frameSeconds, aiming),
                    space(config.rotation(), "low_ammo_text_on_crosshair", centerX, centerY, extent, clip));
        }
    }

    /**
     * The global rotation one element is allowed to use. Excluded keys receive a scope with no global block, so they bypass
     * only the global transform while their own rotation remains available.
     */
    private static RotationSpace space(WeaponHudConfig.Rotation global, String key, float centerX, float centerY,
                                       float extent, ScreenRectangle clip) {
        return new RotationSpace(global != null && global.excludes(key) ? null : global, centerX, centerY, extent,
                clip);
    }

    /**
     * @param element  the element about to be drawn
     * @param empty    whether its count is zero
     * @param lowAmmo whether the HUD's low-ammunition condition holds
     * @return the colour to draw it in, with the element's own {@code transparency} already applied
     */
    private static int elementColor(WeaponHudConfig.Element element, boolean empty, boolean lowAmmo) {
        return WeaponHudConfig.applyTransparency(element.colorFor(empty, lowAmmo), element.transparency());
    }

    /**
     * Advances one notification's clocks and returns what it needs to draw this frame.
     *
     * <p>Two clocks live here, and both are dropped the moment the notification disappears (see
     * {@link #forgetHiddenNotifications()}), so neither restarts every frame nor resumes half-way when the notification
     * returns: the animation clock, which accumulates the frame time, and the ADS visibility transition, which walks
     * towards the accepted aim state at the document's {@code transition_speed}.</p>
     */
    private static NotificationFrame notificationState(WeaponHudConfig config, String name,
                                                      WeaponHudConfig.TextBlock block, double frameSeconds,
                                                      boolean aiming) {
        String key = config.sourceName() + "|" + name;
        SHOWN_NOTIFICATIONS.add(key);
        NotificationState state = NOTIFICATIONS.computeIfAbsent(key, ignored -> new NotificationState());
        double frame = Math.max(0.0, frameSeconds);
        state.seconds += frame;
        double adsAmount = state.ads.advance(aiming, block.adsVisibility().transitionSpeed(), frame);
        return new NotificationFrame(WeaponHudAnimation.frame(block.animation(), block.text(), state.seconds),
                WeaponHudAds.opacityFactor(block.adsVisibility(), adsAmount));
    }

    /**
     * Draws one contextual notification at its own anchor on the screen, at its own size and opacity.
     *
     * <p>{@code location} names a point on the whole GUI - the left edge, the horizontal centre or the right edge, at the
     * screen's vertical centre - and the document's {@code x}/{@code y} are added to it; the HUD rectangle plays no part. The
     * width the anchor is applied to is measured with the block's own style, so a custom font centres correctly, and it is
     * measured on the <em>animated</em> text, so a {@code dots} notification stays centred while its dots change. A
     * {@code slide} frame displaces the anchor by a shrinking offset, which is why the text arrives exactly at the anchor.</p>
     *
     * <p>{@code ads_visibility} only ever scales the colour's alpha here; it never changes the anchor, the font, the size or the
     * text, so a notification that fades out for aiming sits exactly where it sat before.</p>
     *
     * <p>Because the anchor is the screen and not the HUD rectangle, the {@code inertia} displacement - which moves the panel -
     * does not move a notification: a notification stays exactly where the document puts it on the screen, however the HUD
     * itself is swaying.</p>
     */
    private static void drawNotification(GuiGraphicsExtractor graphics, Font base, WeaponHudConfig.TextBlock block,
                                         WeaponHudLayout layout, boolean lowAmmo, ContentPack pack,
                                         NotificationFrame frame, RotationSpace space) {
        if (block == null || frame == null || frame.animation() == null || frame.animation().text().isEmpty()) {
            return;
        }
        WeaponHudAnimation.Frame animation = frame.animation();
        double size = block.size();
        int anchorX = layout.notificationAnchorX(block) + animation.offsetX();
        int y = layout.notificationAnchorY(block);
        Component component = Component.literal(animation.text()).withStyle(styleOf(block.style(), pack));
        int width = base.width(component);
        int left = WeaponHudLayout.anchorLeft(anchorX, width, size, block.anchor());
        // Three sources of opacity, multiplied and never replaced: the document's transparency (100% by default), the ADS
        // visibility (1.0 unless the pack asked for hide/fade), and the animation frame (1.0 when it is static). A 100%
        // notification at 25% while aiming and 50% through a blink is therefore drawn at 12.5%, and the colour's own ARGB
        // alpha is still respected underneath all three.
        int color = WeaponHudConfig.applyTransparency(block.style().color(lowAmmo), block.transparency());
        color = WeaponHudConfig.applyOpacity(color, animation.alpha());
        color = WeaponHudConfig.applyOpacity(color, frame.adsOpacity());
        float scaledWidth = (float) (width * size);
        float scaledHeight = base.lineHeight * (float) size;
        float centerX = left + scaledWidth / 2.0F;
        float centerY = y + scaledHeight / 2.0F;
        Matrix4f projection = projection(graphics, space, block.rotation(), centerX, centerY,
                Math.max(scaledWidth, scaledHeight));
        if (projection != null) {
            drawStyledText(graphics, base, left, y, animation.text(), block.style(), color, size, pack,
                    block.outlineStroke(), projection, space.clip());
            return;
        }
        boolean globalPushed = pushRotation2D(graphics, space.global(), space.centerX(), space.centerY());
        boolean individualPushed = pushRotation2D(graphics, block.rotation(), centerX, centerY);
        try {
            drawStyledText(graphics, base, left, y, animation.text(), block.style(), color, size, pack,
                    block.outlineStroke(), null, space.clip());
        } finally {
            if (individualPushed) {
                graphics.pose().popMatrix();
            }
            if (globalPushed) {
                graphics.pose().popMatrix();
            }
        }
    }

    /**
     * Draws one element: an optional border, then the value, scaled around the element's anchor point.
     *
     * @param graphics the extractor
     * @param base     the game's font; a custom font is selected through the text's style, not by loading anything here
     * @param anchorX  the element's anchor x
     * @param anchorY  the element's anchor y, i.e. the top of the text line
     * @param element  the element's properties
     * @param text     the text to draw
     * @param color    the colour to draw it in
     * @param pack     the pack the element's font belongs to, may be {@code null}
     */
    private static void drawElement(GuiGraphicsExtractor graphics, Font base, int anchorX, int anchorY,
                                    WeaponHudConfig.Element element, String text, int color, ContentPack pack,
                                    RotationSpace space) {
        if (text == null || text.isEmpty()) {
            return;
        }
        WeaponHudConfig.TextStyle style = new WeaponHudConfig.TextStyle(element.font(), element.border(),
                element.dropShadow(), element.italic(), element.bold(), element.boltItalic(), element.color(),
                element.lowAmmoColor(), element.filtering(), element.resolutionScale());
        boolean digital = element.digitalStyle() && WeaponHudDigitalFont.supports(text);
        float width = digital ? WeaponHudDigitalFont.width(text, element.size())
                : (float) (base.width(Component.literal(text).withStyle(styleOf(style, pack))) * element.size());
        float height = base.lineHeight * (float) element.size();
        float centerX = anchorX + width / 2.0F;
        float centerY = anchorY + height / 2.0F;
        Matrix4f projection = projection(graphics, space, element.rotation(), centerX, centerY,
                Math.max(width, height));
        if (projection != null) {
            if (digital) {
                drawDigital(graphics, base, anchorX, anchorY, element, text, color, element.outlineStroke(),
                        projection, space.clip());
            } else {
                drawStyledText(graphics, base, anchorX, anchorY, text, style, color, element.size(), pack,
                        element.outlineStroke(), projection, space.clip());
            }
            return;
        }
        boolean globalPushed = pushRotation2D(graphics, space.global(), space.centerX(), space.centerY());
        boolean individualPushed = pushRotation2D(graphics, element.rotation(), centerX, centerY);
        try {
            if (digital) {
                drawDigital(graphics, base, anchorX, anchorY, element, text, color, element.outlineStroke(),
                        null, space.clip());
            } else {
                drawStyledText(graphics, base, anchorX, anchorY, text, style, color, element.size(), pack,
                        element.outlineStroke(), null, space.clip());
            }
        } finally {
            if (individualPushed) {
                graphics.pose().popMatrix();
            }
            if (globalPushed) {
                graphics.pose().popMatrix();
            }
        }
    }

    /**
     * Draws a {@code digitalStyle} run as filled seven-segment rectangles.
     *
     * <p>The rectangles come from {@link WeaponHudDigitalFont#segments(String, double, int)}, which is pure, so the presentation
     * of a digit is a tested value rather than an assumption. The border, the colour and the drop shadow behave like the text
     * path: the border is drawn around the digit box and the shadow is one offset copy underneath.</p>
     */
    private static void drawDigital(GuiGraphicsExtractor graphics, Font base, int anchorX, int anchorY,
                                    WeaponHudConfig.Element element, String text, int color,
                                    WeaponHudConfig.TextOutlineStroke stroke, Matrix4f projection,
                                    ScreenRectangle clip) {
        List<WeaponHudDigitalFont.Segment> segments = WeaponHudDigitalFont.segments(text, element.size(),
                base.lineHeight);
        if (segments.isEmpty()) {
            return;
        }
        int width = WeaponHudDigitalFont.width(text, element.size());
        // Same order as the text path: the shadow first, so the outline can never paint over it.
        if (element.dropShadow()) {
            int shadow = WeaponHudTextStroke.shadowColor(color);
            for (WeaponHudDigitalFont.Segment segment : segments) {
                fill(graphics, projection, anchorX + segment.x() + 1, anchorY + segment.y() + 1,
                        anchorX + segment.x() + segment.width() + 1,
                        anchorY + segment.y() + segment.height() + 1, shadow, clip);
            }
        }
        drawSegmentStroke(graphics, anchorX, anchorY, segments, color, stroke, element.size(), projection, clip);
        if (element.border()) {
            outline(graphics, projection, anchorX - 1, anchorY - 2, width + 2, base.lineHeight + 2, color, clip);
        }
        for (WeaponHudDigitalFont.Segment segment : segments) {
            fill(graphics, projection, anchorX + segment.x(), anchorY + segment.y(),
                    anchorX + segment.x() + segment.width(), anchorY + segment.y() + segment.height(), color, clip);
        }
    }

    /** @return the colour a drop shadow uses: the same hue at half brightness, with its alpha kept. */
    private static int darken(int color) {
        int alpha = color & 0xFF000000;
        int red = (color >> 16 & 0xFF) / 2;
        int green = (color >> 8 & 0xFF) / 2;
        int blue = (color & 0xFF) / 2;
        return alpha | red << 16 | green << 8 | blue;
    }

    /**
     * The single text path both the elements and the notifications use: font, weight, italic, border, shadow, colour and scale.
     *
     * <p>Scaling happens around the anchor point, so a larger {@code size} grows the text without moving it, and the border is
     * drawn in the same unscaled coordinate space as the text it surrounds.</p>
     *
     * @param graphics the extractor
     * @param base     the game's font; a custom font is selected through the style, nothing is loaded here
     * @param anchorX  the left edge of the text
     * @param anchorY  the top of the text line
     * @param text     the text to draw
     * @param style    the styling to draw it with
     * @param color    the colour to draw it in
     * @param scale    the scale multiplier
     * @param pack     the pack the style's font belongs to, may be {@code null}
     */
    private static void drawStyledText(GuiGraphicsExtractor graphics, Font base, int anchorX, int anchorY,
                                       String text, WeaponHudConfig.TextStyle style, int color, double scale,
                                       ContentPack pack, WeaponHudConfig.TextOutlineStroke stroke,
                                       Matrix4f projection, ScreenRectangle clip) {
        if (text == null || text.isEmpty()) {
            return;
        }
        Component component = Component.literal(text).withStyle(styleOf(style, pack));
        if (projection != null) {
            Matrix4f scaled = HudRotationGeometry.scaleAround(new Matrix4f(projection), anchorX, anchorY,
                    (float) scale);
            if (style.border()) {
                int width = base.width(component);
                outlineProjected(graphics, scaled, anchorX - 1, anchorY - 1, width + 2, base.lineHeight + 2, color,
                        clip);
            }
            for (WeaponHudTextStroke.Pass pass : WeaponHudTextStroke.passes(style.dropShadow(), stroke)) {
                switch (pass) {
                    case SHADOW -> HudProjectedTextState.submit(graphics, base, component, anchorX + 1, anchorY + 1,
                            WeaponHudTextStroke.shadowColor(color), scaled, clip);
                    case STROKE_BEHIND -> drawTextStroke(graphics, base, component, anchorX, anchorY, color, stroke,
                            false, scaled, clip);
                    case FILL -> HudProjectedTextState.submit(graphics, base, component, anchorX, anchorY, color,
                            scaled, clip);
                    case STROKE_OVER -> drawTextStroke(graphics, base, component, anchorX, anchorY, color, stroke,
                            true, scaled, clip);
                }
            }
            return;
        }
        pushScale(graphics, anchorX, anchorY, (float) scale);
        try {
            if (style.border()) {
                int width = base.width(component);
                graphics.outline(anchorX - 1, anchorY - 1, width + 2, base.lineHeight + 2, color);
            }
            // Shadow, then the part of the outline behind the glyphs, then the fill, then the overlapping part of a
            // centered/inner outline. Drawing the fill without its own shadow is what keeps the shadow out of the stroke.
            for (WeaponHudTextStroke.Pass pass : WeaponHudTextStroke.passes(style.dropShadow(), stroke)) {
                switch (pass) {
                    case SHADOW -> graphics.text(base, component, anchorX + 1, anchorY + 1,
                            WeaponHudTextStroke.shadowColor(color), false);
                    case STROKE_BEHIND -> drawTextStroke(graphics, base, component, anchorX, anchorY, color, stroke,
                            false, null, clip);
                    case FILL -> graphics.text(base, component, anchorX, anchorY, color, false);
                    case STROKE_OVER -> drawTextStroke(graphics, base, component, anchorX, anchorY, color, stroke,
                            true, null, clip);
                }
            }
        } finally {
            graphics.pose().popMatrix();
        }
    }

    /**
     * Draws one half of a glyph outline.
     *
     * @param graphics  the extractor
     * @param base      the game's font; the custom font travels in the component's style
     * @param component the text, with its font, weight and italic already applied
     * @param x         the anchor x
     * @param y         the anchor y
     * @param textColor the fill colour, whose alpha carries the element's opacity, animation and ADS fading
     * @param stroke    the outline, may be {@code null}
     * @param over      {@code true} for the pass drawn after the fill, {@code false} for the pass behind it
     */
    private static void drawTextStroke(GuiGraphicsExtractor graphics, Font base, Component component, int x, int y,
                                       int textColor, WeaponHudConfig.TextOutlineStroke stroke, boolean over,
                                       Matrix4f projection, ScreenRectangle clip) {
        if (stroke == null || !stroke.draws()) {
            return;
        }
        List<WeaponHudTextStroke.Offset> offsets = over ? WeaponHudTextStroke.over(stroke)
                : WeaponHudTextStroke.behind(stroke);
        if (offsets.isEmpty()) {
            return;
        }
        int strokeColor = WeaponHudTextStroke.color(stroke, textColor);
        if ((strokeColor >>> 24) == 0) {
            return;
        }
        for (WeaponHudTextStroke.Offset offset : offsets) {
            int offsetX = x + (int) Math.round(offset.x());
            int offsetY = y + (int) Math.round(offset.y());
            int colour = WeaponHudTextStroke.withCoverage(strokeColor, offset.coverage());
            if (projection != null) {
                HudProjectedTextState.submit(graphics, base, component, offsetX, offsetY, colour, projection, clip);
            } else {
                graphics.text(base, component, offsetX, offsetY, colour, false);
            }
        }
    }

    /** The same outline ring for solid seven-segment shapes, which have no interior to stroke. */
    private static void drawSegmentStroke(GuiGraphicsExtractor graphics, int anchorX, int anchorY,
                                          List<WeaponHudDigitalFont.Segment> segments, int textColor,
                                          WeaponHudConfig.TextOutlineStroke stroke, double scale,
                                          Matrix4f projection, ScreenRectangle clip) {
        if (stroke == null || !stroke.draws()) {
            return;
        }
        List<WeaponHudTextStroke.Offset> offsets = WeaponHudTextStroke.ring(stroke);
        if (offsets.isEmpty()) {
            return;
        }
        int strokeColor = WeaponHudTextStroke.color(stroke, textColor);
        if ((strokeColor >>> 24) == 0) {
            return;
        }
        for (WeaponHudTextStroke.Offset offset : offsets) {
            int colour = WeaponHudTextStroke.withCoverage(strokeColor, offset.coverage());
            // Seven-segment geometry is already multiplied by the element's size, so the ring must be too.
            int dx = (int) Math.round(offset.x() * scale);
            int dy = (int) Math.round(offset.y() * scale);
            for (WeaponHudDigitalFont.Segment segment : segments) {
                fill(graphics, projection, anchorX + segment.x() + dx, anchorY + segment.y() + dy,
                        anchorX + segment.x() + segment.width() + dx,
                        anchorY + segment.y() + segment.height() + dy, colour, clip);
            }
        }
    }

    /**
     * @param style the styling to translate
     * @param pack  the pack the style's font belongs to, may be {@code null}
     * @return the chat style to draw with, including the custom font when the style names one
     */
    private static Style styleOf(WeaponHudConfig.TextStyle style, ContentPack pack) {
        Identifier font = font(style.font(), pack);
        Identifier rendered = font;
        if (font != null) {
            // Filtering and HD are applied through a private variant id. The shared font id is never registered or modified,
            // so menus, tooltips and other mods using the same font keep vanilla rendering and sampling.
            rendered = WeaponHudHdFonts.renderFont(font, style.resolutionScale(), style.filtering());
            if (WeaponHudHdFonts.isVariant(rendered)) {
                WeaponHudFontFilters.remember(rendered, style.filtering());
            }
        }
        Style result = Style.EMPTY;
        // The default font keeps vanilla bold/italic. Custom fonts get their single-pass styling only through a private
        // variant; if no variant is available the text falls back to the base font without the faux-bold double draw.
        if (font == null || WeaponHudHdFonts.isVariant(rendered)) {
            if (style.bold()) {
                result = result.withBold(true);
            }
            if (style.italic()) {
                result = result.withItalic(true);
            }
        }
        if (font != null) {
            result = result.withFont(new FontDescription.Resource(rendered));
        }
        return result;
    }

    /**
     * Resolves a configured texture to the identifier {@code TextureManager} loads.
     *
     * <p>Minecraft 26.3 loads a GUI texture from the identifier it is given - {@code ns:textures/gui/x.png}, not
     * {@code ns:gui/x} - so the creator's spelling is normalised into that form. The pack is asked whether the file exists,
     * because the texture manager would otherwise only log a missing-texture error every time the HUD is drawn; a missing
     * texture is reported once and the HUD keeps drawing without it.</p>
     *
     * @param texture the configured texture, may be {@code null}
     * @param key     the property it came from, for diagnostics
     * @param pack    the pack the texture belongs to, may be {@code null}
     * @return the identifier to blit, or {@code null} when there is nothing to draw
     */
    private static Identifier texture(WeaponHudConfig.Texture texture, String key, ContentPack pack) {
        if (texture == null || texture.id() == null) {
            return null;
        }
        String authored = texture.authored();
        String cacheKey = authored + "|" + (pack == null ? "none" : pack.id());
        return TEXTURES.computeIfAbsent(cacheKey, ignored -> resolveTexture(texture, key, pack)).orElse(null);
    }

    private static Optional<Identifier> resolveTexture(WeaponHudConfig.Texture texture, String key, ContentPack pack) {
        String path = texture.id().path();
        if (path.startsWith("textures/")) {
            path = path.substring("textures/".length());
        }
        if (path.endsWith(".png")) {
            path = path.substring(0, path.length() - ".png".length());
        }
        if (path.isEmpty()) {
            report("texture|" + texture.authored(), "[ARG] The weapon HUD texture '" + texture.authored()
                    + "' (" + key + ") is not a usable texture path; the HUD draws without it");
            return Optional.empty();
        }
        // A custom-folder HUD belongs to no pack, so its textures are resolved through whichever discovered pack provides
        // the namespace. A pack HUD still prefers its own pack, exactly as before. A mod/vanilla texture namespace is always
        // allowed through: the texture manager may know it even though no content pack owns it.
        ContentPack owner = textureOwner(texture.id(), pack);
        boolean builtIn = "minecraft".equals(texture.id().namespace())
                || Constants.MOD_ID.equals(texture.id().namespace());
        if (!builtIn && owner != null && ContentPackResources.findTexture(owner,
                new ResourceId(texture.id().namespace(), path), "textures").isEmpty()) {
            report("texture|" + owner.id() + "|" + texture.authored(), "[ARG] The weapon HUD texture '"
                    + texture.authored() + "' (" + key + ") was not found in content pack '" + owner.id()
                    + "' (tried assets/" + texture.id().namespace() + "/textures/" + path
                    + ".png); the HUD draws without it");
            return Optional.empty();
        }
        return Optional.of(Identifier.fromNamespaceAndPath(texture.id().namespace(),
                "textures/" + path + ".png"));
    }

    /**
     * Finds the pack a texture belongs to.
     *
     * @param id        the texture identifier
     * @param preferred the pack the HUD was loaded from, may be {@code null}
     * @return the preferred pack when it provides the texture, otherwise the first discovered pack that does, otherwise
     *         {@code preferred}
     */
    private static ContentPack textureOwner(ResourceId id, ContentPack preferred) {
        if (preferred != null && preferred.providesNamespace(id.namespace())
                && ContentPackResources.findTexture(preferred, id, "textures").isPresent()) {
            return preferred;
        }
        for (ContentPack candidate : ArgWeaponry.contentPacks()) {
            if (candidate.providesNamespace(id.namespace())
                    && ContentPackResources.findTexture(candidate, id, "textures").isPresent()) {
                return candidate;
            }
        }
        return preferred;
    }

    /**
     * Resolves a configured font identifier.
     *
     * <p>{@code default} (or an empty value) means the game's own font. Anything else is a Minecraft font identifier, which
     * the vanilla font manager loads from {@code assets/<namespace>/font/<path>.json} - a document that may use any vanilla
     * provider ({@code bitmap}, {@code ttf}, {@code reference}, ...). The pack is asked whether that document exists so a
     * missing font is reported once instead of silently rendering every glyph as the missing-glyph box.</p>
     *
     * @param authored the configured font, may be {@code null}
     * @param pack     the pack the font belongs to, may be {@code null}
     * @return the font identifier, or {@code null} for the game's own font
     */
    private static Identifier font(String authored, ContentPack pack) {
        if (authored == null || authored.isEmpty() || WeaponHudConfig.Element.DEFAULT_FONT.equals(authored)) {
            return null;
        }
        String value = authored;
        String namespace = null;
        int separator = value.indexOf(':');
        if (separator > 0) {
            namespace = value.substring(0, separator);
            value = value.substring(separator + 1);
        } else if (pack != null && !pack.resourceNamespaces().isEmpty()) {
            namespace = pack.resourceNamespaces().get(0);
        }
        if (namespace == null || value.isEmpty()) {
            report("font|" + authored, "[ARG] The weapon HUD font '" + authored + "' has no namespace and the pack "
                    + "provides none; the game's own font is used");
            return null;
        }
        if (value.endsWith(".json")) {
            value = value.substring(0, value.length() - ".json".length());
        }
        ContentPack owner = null;
        if (pack != null && pack.providesNamespace(namespace)
                && ContentPackResources.find(pack, new ResourceId(namespace, value), "font",
                ContentPackResources.JSON_SUFFIXES).isPresent()) {
            owner = pack;
        }
        if (owner == null) {
            for (ContentPack candidate : ArgWeaponry.contentPacks()) {
                if (candidate.providesNamespace(namespace)
                        && ContentPackResources.find(candidate, new ResourceId(namespace, value), "font",
                        ContentPackResources.JSON_SUFFIXES).isPresent()) {
                    owner = candidate;
                    break;
                }
            }
        }
        if (owner == null && pack != null && pack.providesNamespace(namespace)) {
            owner = pack;
        }
        if (owner != null && ContentPackResources.find(owner, new ResourceId(namespace, value), "font",
                ContentPackResources.JSON_SUFFIXES).isEmpty()) {
            report("font|" + owner.id() + "|" + authored, "[ARG] The weapon HUD font '" + authored + "' was not found "
                    + "in content pack '" + owner.id() + "' (tried assets/" + namespace + "/font/" + value
                    + ".json); the game's own font is used");
            return null;
        }
        return Identifier.fromNamespaceAndPath(namespace, value);
    }

    /**
     * @param animation a notification's animation
     * @return a one-token description of it, for the once-per-area diagnostic line
     */
    private static String describe(WeaponHudConfig.Animation animation) {
        if (animation == null || animation.isStatic()) {
            return "static";
        }
        return animation.type().key() + " x" + animation.speed() + " alpha " + animation.minimumAlpha() + "-"
                + animation.maximumAlpha();
    }

    /**
     * @param ads a notification's ADS visibility
     * @return a one-token description of it, for the once-per-area diagnostic line
     */
    private static String describe(WeaponHudConfig.AdsVisibility ads) {
        if (ads == null || !ads.affectsAiming()) {
            return "show";
        }
        return ads.mode().key() + " to " + ads.transparency() + "% in " + ads.transitionSpeed() + "s";
    }

    private static void report(String key, String message) {
        if (REPORTED.add(key)) {
            Constants.LOG.warn(message);
        }
    }

    /** Scales about the anchor point, so growing an element never moves it. */
    private static void pushScale(GuiGraphicsExtractor graphics, int anchorX, int anchorY, float scale) {
        graphics.pose().pushMatrix();
        if (scale != 1.0F) {
            graphics.pose().translate(anchorX, anchorY);
            graphics.pose().scale(scale, scale);
            graphics.pose().translate(-anchorX, -anchorY);
        }
    }

    /**
     * Composes one element's global+individual transform, or returns {@code null} when it is affine 2D and belongs on the
     * normal pose stack.
     */
    private static Matrix4f projection(GuiGraphicsExtractor graphics, RotationSpace space,
                                       WeaponHudConfig.Rotation individual, float pivotX, float pivotY,
                                       float extent) {
        if (space == null || HudRotationGeometry.affine2d(space.global(), individual)) {
            return null;
        }
        Matrix4f model = HudRotationGeometry.compose(space.global(), space.centerX(), space.centerY(),
                space.extent(), individual, pivotX, pivotY, extent);
        return HudRotationGeometry.pose4(graphics.pose()).mul(model);
    }

    /**
     * Pushes an affine 2D rotation around {@code pivot}, exactly matching {@link HudRotationGeometry#model}.
     *
     * @return whether a matrix was pushed; the caller must pop it in a {@code finally}
     */
    private static boolean pushRotation2D(GuiGraphicsExtractor graphics, WeaponHudConfig.Rotation rotation,
                                          float pivotX, float pivotY) {
        if (HudRotationGeometry.identity(rotation) || rotation.hasPerspective()) {
            return false;
        }
        graphics.pose().pushMatrix();
        graphics.pose().translate(pivotX, pivotY);
        graphics.pose().rotate((float) Math.toRadians(rotation.zAxis()));
        graphics.pose().translate(-pivotX, -pivotY);
        return true;
    }

    /** Fills one rectangle, through the projection when 2.5D/3D is active. */
    private static void fill(GuiGraphicsExtractor graphics, Matrix4f projection, float x0, float y0, float x1,
                             float y1, int color, ScreenRectangle clip) {
        if (projection == null) {
            graphics.fill((int) Math.round(x0), (int) Math.round(y0), (int) Math.round(x1),
                    (int) Math.round(y1), color);
        } else {
            HudProjectedFillState.submit(graphics, projection, x0, y0, x1, y1, color, clip);
        }
    }

    /** Draws a one-pixel outline, through the projection when 2.5D/3D is active. */
    private static void outline(GuiGraphicsExtractor graphics, Matrix4f projection, float x, float y, float width,
                                float height, int color, ScreenRectangle clip) {
        if (projection == null) {
            graphics.outline((int) Math.round(x), (int) Math.round(y), (int) Math.round(width),
                    (int) Math.round(height), color);
            return;
        }
        outlineProjected(graphics, projection, x, y, width, height, color, clip);
    }

    private static void outlineProjected(GuiGraphicsExtractor graphics, Matrix4f projection, float x, float y,
                                         float width, float height, int color, ScreenRectangle clip) {
        HudProjectedFillState.submit(graphics, projection, x, y, x + width, y + 1.0F, color, clip);
        HudProjectedFillState.submit(graphics, projection, x, y + height - 1.0F, x + width, y + height, color, clip);
        HudProjectedFillState.submit(graphics, projection, x, y + 1.0F, x + 1.0F, y + height - 1.0F, color, clip);
        HudProjectedFillState.submit(graphics, projection, x + width - 1.0F, y + 1.0F, x + width,
                y + height - 1.0F, color, clip);
    }

    private static ScreenRectangle fullScreen(GuiGraphicsExtractor graphics) {
        return graphics == null ? null : new ScreenRectangle(0, 0, graphics.guiWidth(), graphics.guiHeight());
    }
}
