package com.arg_studios.arg_weaponry.client.crosshair;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudDebug;
import com.arg_studios.arg_weaponry.client.render.WeaponCrosshair;
import com.arg_studios.arg_weaponry.item.WeaponItem;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.arg_studios.arg_weaponry.weapon.dynamiccrosshair.DynamicCrosshairAtlas;
import com.arg_studios.arg_weaponry.weapon.dynamiccrosshair.DynamicCrosshairCameraInertia;
import com.arg_studios.arg_weaponry.weapon.dynamiccrosshair.DynamicCrosshairConfig;
import com.arg_studios.arg_weaponry.weapon.dynamiccrosshair.DynamicCrosshairDefaults;
import com.arg_studios.arg_weaponry.weapon.dynamiccrosshair.DynamicCrosshairDrift;
import com.arg_studios.arg_weaponry.weapon.dynamiccrosshair.DynamicCrosshairLayout;
import com.arg_studios.arg_weaponry.weapon.dynamiccrosshair.DynamicCrosshairSpread;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Draws the crosshair a weapon configures, independently of every other overlay.
 *
 * <h2>Two modes</h2>
 * <p>{@code static_image} draws one texture at the screen centre, exactly as the first version did; its
 * {@code static_crosshair_inertia} can only be a sub-pixel positional lag of that whole image, which
 * {@link DynamicCrosshairDrift} computes. {@code dynamic} draws the four arms of the texture atlas as four independently placed
 * rectangles around a centre dot that never moves: the arms open with movement, sprinting, being airborne and firing, and close
 * again when those stop, by the amounts the weapon authors and at the speed its {@code dynamic_crosshair_inertia} asks for. See
 * {@link DynamicCrosshairSpread} for the animation and {@link DynamicCrosshairLayout} for the geometry.</p>
 *
 * <p>Independently of that, {@code camera_inertia} translates the whole dynamic crosshair - dot and arms together - opposite to
 * the camera's rotation and eases it back when the turning stops, which {@link DynamicCrosshairCameraInertia} computes. It is
 * off by default and touches neither the expansion nor the static mode.</p>
 *
 * <h2>Independence</h2>
 * <p>Nothing here reads the weapon HUD document, the bullet trails or the fluid impacts: the crosshair is a pure function of the
 * held weapon's {@code dynamic_crosshair} configuration, the shipped textures and the player's own movement state. It is drawn
 * from its own HUD injection, so turning it off (or a broken texture) leaves the weapon HUD and the vanilla crosshair
 * untouched.</p>
 *
 * <h2>When the vanilla crosshair is replaced</h2>
 * <p>Only when an ARG weapon is held and its configuration is enabled with a texture that exists. In every other case this
 * renderer draws nothing and returns {@code false}, so vanilla keeps its own crosshair - including when no weapon is held and
 * when the existing rule in {@link WeaponCrosshair} hides the crosshair for an inspection, a reload or an aim.</p>
 *
 * <h2>Scaling</h2>
 * <p>Every rectangle is computed in {@code guiWidth()}/{@code guiHeight()} units, which are Minecraft's GUI-scaled dimensions,
 * so the player's GUI Scale and the resolution are already applied and must never be applied again here. The dot and the arms
 * are placed from the same centre, so the crosshair stays centred at every resolution and aspect ratio.</p>
 *
 * <h2>Failure policy</h2>
 * <p>A missing texture falls back to the shipped one, a malformed identifier never reaches this class, and any exception is
 * reported once and swallowed: an exception while extracting the HUD would break the whole overlay pass.</p>
 */
public final class DynamicCrosshairRenderer {

    /** Errors already reported, so a broken installation does not flood the log every frame. */
    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    /** The one animation state the overlay shares; there is only ever one crosshair on screen. */
    private static final DynamicCrosshairSpread SPREAD = new DynamicCrosshairSpread();

    /** The positional lag of the {@code static_image} mode, which is the only inertia one whole picture can show. */
    private static final DynamicCrosshairDrift DRIFT = new DynamicCrosshairDrift();

    /** The displacement caused by the camera's own rotation, i.e. {@code camera_inertia}. */
    private static final DynamicCrosshairCameraInertia CAMERA = new DynamicCrosshairCameraInertia();

    private DynamicCrosshairRenderer() {
    }

    /** Records one accepted shot, which the next frame turns into an outward impulse. */
    public static void onAcceptedShot() {
        SPREAD.onShot();
    }

    /**
     * Draws the held weapon's crosshair.
     *
     * @param graphics the GUI extractor
     * @param delta    the frame delta, used to advance the animation; may be {@code null}
     * @return whether this renderer drew a crosshair, in which case vanilla must not draw its own
     */
    /**
     * @param minecraft the client
     * @return whether the camera is in a first-person mode right now
     */
    private static boolean isFirstPersonCamera(Minecraft minecraft) {
        return minecraft != null && minecraft.options != null && minecraft.options.getCameraType() != null
                && minecraft.options.getCameraType().isFirstPerson();
    }

    public static boolean render(GuiGraphicsExtractor graphics, DeltaTracker delta) {
        if (graphics == null) {
            return false;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.player == null) {
            return false;
        }
        if (!CrosshairVisibility.allowsCustomCrosshair(isFirstPersonCamera(minecraft),
                com.arg_studios.arg_weaponry.attachment.client.AttachmentScreenGuard.isScreenOpen(minecraft))) {
            // Third person has no aiming aid to show - the camera is not at the player's eye - and the attachment screen owns
            // the interface instead. Both are decided from the camera and the current screen, never from a player setting.
            SPREAD.reset();
            DRIFT.reset();
            CAMERA.reset();
            return false;
        }
        if (WeaponHudDebug.hiddenByDebugScreen() || WeaponCrosshair.isHidden()) {
            // The debug screen would only be noise, and the project's existing rule already hides the crosshair for an
            // inspection, a reload, an aim and the recoil preview.
            SPREAD.reset();
            DRIFT.reset();
            CAMERA.reset();
            return false;
        }
        try {
            WeaponDefinition definition = heldDefinition(minecraft);
            if (definition == null) {
                // No ARG weapon in hand: the vanilla crosshair is the correct one.
                SPREAD.reset();
                DRIFT.reset();
                CAMERA.reset();
                return false;
            }
            DynamicCrosshairConfig config = definition.dynamicCrosshair() == null
                    ? DynamicCrosshairConfig.defaults()
                    : definition.dynamicCrosshair();
            if (!config.enabled()) {
                SPREAD.reset();
                DRIFT.reset();
                CAMERA.reset();
                return false;
            }
            Identifier texture = DynamicCrosshairTextures.resolve(config.selectedTexture(), config.defaultTexture());
            if (texture == null) {
                SPREAD.reset();
                DRIFT.reset();
                CAMERA.reset();
                return false;
            }
            int centreX = graphics.guiWidth() / 2;
            int centreY = graphics.guiHeight() / 2;
            if (config.isStaticImage()) {
                // The static mode is one image at one size: it never expands, so its inertia is the positional lag of that
                // whole image, and the arms' state is parked so a later dynamic weapon starts from rest.
                SPREAD.reset();
                CAMERA.reset();
                advanceDrift(minecraft.player, delta, config);
                drawSingle(graphics, texture, centreX, centreY, config.drawnSize(), (float) DRIFT.offsetX(),
                        (float) DRIFT.offsetY());
                return true;
            }
            DRIFT.reset();
            double expansion = advance(minecraft.player, delta, definition, config);
            advanceCamera(minecraft.player, delta, config);
            drawArms(graphics, texture, centreX, centreY, expansion, (float) CAMERA.offsetX(),
                    (float) CAMERA.offsetY());
            return true;
        } catch (RuntimeException exception) {
            if (REPORTED.add("crosshair")) {
                Constants.LOG.warn("[ARG] The dynamic crosshair could not be drawn: {}", exception.toString());
            }
            return false;
        }
    }

    /**
     * Advances the animation with the player's own movement state, the weapon's authored spread and its configuration.
     *
     * @param player     the local player
     * @param delta      the frame delta, may be {@code null}
     * @param definition the held weapon's definition
     * @param config     the held weapon's resolved crosshair configuration
     * @return the current expansion, in GUI pixels
     */
    private static double advance(Player player, DeltaTracker delta, WeaponDefinition definition,
                                  DynamicCrosshairConfig config) {
        Vec3 movement = player.getDeltaMovement();
        double horizontalSpeed = Math.sqrt(movement.x * movement.x + movement.z * movement.z);
        SPREAD.update(seconds(delta), player.isSprinting(), !player.onGround(), horizontalSpeed,
                spreadScale(definition), config);
        return SPREAD.expansion();
    }

    /**
     * Advances the positional lag of the {@code static_image} mode.
     *
     * <p>The player's velocity is projected onto their own view axes, so the drift is expressed in screen space without any
     * extra camera maths: {@code right} is the axis towards the player's right hand, {@code forward} the way they look. The
     * image then lags behind that motion, which is the whole point of the setting.</p>
     *
     * @param player the local player
     * @param delta  the frame delta, may be {@code null}
     * @param config the held weapon's resolved crosshair configuration
     */
    private static void advanceDrift(Player player, DeltaTracker delta, DynamicCrosshairConfig config) {
        Vec3 movement = player.getDeltaMovement();
        double yaw = Math.toRadians(player.getYRot());
        double sin = Math.sin(yaw);
        double cos = Math.cos(yaw);
        // Facing +Z (yaw 0) the player's right hand points towards -X, so the right axis is the negated projection.
        double rightSpeed = -(movement.x * cos + movement.z * sin);
        double forwardSpeed = movement.z * cos - movement.x * sin;
        DRIFT.update(seconds(delta), rightSpeed, forwardSpeed, config.staticInertia());
    }

    /**
     * Advances the camera-relative displacement from the camera's own rotation.
     *
     * <p>The yaw and pitch are the rendered camera angles, which is exactly what the effect reacts to; the same frame time the
     * expansion uses is handed over, so a stall cannot turn into a spike.</p>
     *
     * @param player the local player, whose rotation is the camera's in every perspective mode
     * @param delta  the frame delta, may be {@code null}
     * @param config the held weapon's resolved crosshair configuration
     */
    private static void advanceCamera(Player player, DeltaTracker delta, DynamicCrosshairConfig config) {
        CAMERA.update(seconds(delta), player.getYRot(), player.getXRot(), config.cameraInertia());
    }

    /**
     * @param delta the frame delta, may be {@code null}
     * @return the frame time in seconds, clamped so a stall never jumps the crosshair
     */
    private static double seconds(DeltaTracker delta) {
        float ticks = delta == null ? 0.0F : delta.getRealtimeDeltaTicks();
        return Math.max(0.0D, Math.min(DynamicCrosshairDefaults.MAX_FRAME_SECONDS, ticks / 20.0D));
    }

    /**
     * Derives the animation's spread multiplier from the weapon's own authored accuracy.
     *
     * <p>{@code accuracy.walking} is the framework's existing spread value, so the crosshair scales with it instead of
     * inventing a second notion of accuracy: a weapon authored as more accurate opens less, a looser one opens more. A weapon
     * that authors no accuracy uses {@code 1.0}, which is the reference value.</p>
     *
     * @param definition the held weapon's definition
     * @return the scale, clamped to the documented bounds
     */
    static double spreadScale(WeaponDefinition definition) {
        WeaponDefinition.Accuracy accuracy = definition == null ? null : definition.accuracy();
        Double walking = accuracy == null ? null : accuracy.walking();
        if (walking == null || !Double.isFinite(walking) || walking <= 0.0D) {
            return 1.0D;
        }
        double scale = walking / DynamicCrosshairDefaults.SPREAD_REFERENCE;
        return Math.max(DynamicCrosshairDefaults.MIN_SPREAD_SCALE,
                Math.min(DynamicCrosshairDefaults.MAX_SPREAD_SCALE, scale));
    }

    /**
     * Draws one whole texture centred on the screen, which is the {@code static_image} mode.
     *
     * <p>The image stays one blit at one size; {@code shiftX}/{@code shiftY} are the sub-pixel drift the static inertia asks
     * for, so the picture lags behind the player instead of splitting into parts.</p>
     *
     * @param graphics the GUI extractor
     * @param texture  the resolved texture
     * @param centreX  the screen centre, in GUI pixels
     * @param centreY  the screen centre, in GUI pixels
     * @param size     the drawn size, in GUI pixels
     * @param shiftX   the horizontal drift, in GUI pixels; positive moves right
     * @param shiftY   the vertical drift, in GUI pixels; positive moves down
     */
    private static void drawSingle(GuiGraphicsExtractor graphics, Identifier texture, int centreX, int centreY,
                                   float size, float shiftX, float shiftY) {
        int pixels = Math.max(1, Math.round(size));
        int half = pixels / 2;
        blitShifted(graphics, texture,
                new DynamicCrosshairLayout.Rect(centreX - half, centreY - half, centreX - half + pixels,
                        centreY - half + pixels),
                new DynamicCrosshairAtlas.Cell(0, 0, DynamicCrosshairAtlas.SIZE, DynamicCrosshairAtlas.SIZE),
                shiftX, shiftY);
    }

    /**
     * Draws the animated crosshair: the fixed centre dot and the four arms at their own distances from it.
     *
     * <p>The dot and the four arms are one group: the camera-relative displacement is a single translation of the whole pose, so
     * the crosshair moves together and never loses its shape. Everything inside is unchanged - the dot stays centred on the
     * screen, the arms keep their animated gap and their sub-pixel remainder.</p>
     *
     * @param graphics  the GUI extractor
     * @param texture   the resolved texture atlas
     * @param centreX   the screen centre, in GUI pixels
     * @param centreY   the screen centre, in GUI pixels
     * @param expansion the current expansion, in GUI pixels
     * @param shiftX    the camera-relative displacement, in GUI pixels; positive moves right
     * @param shiftY    the camera-relative displacement, in GUI pixels; positive moves down
     */
    private static void drawArms(GuiGraphicsExtractor graphics, Identifier texture, int centreX, int centreY,
                                 double expansion, float shiftX, float shiftY) {
        boolean translated = Math.abs(shiftX) > 1.0E-4F || Math.abs(shiftY) > 1.0E-4F;
        if (translated) {
            graphics.pose().pushMatrix();
            graphics.pose().translate(shiftX, shiftY);
        }
        try {
            blit(graphics, texture, DynamicCrosshairLayout.dot(centreX, centreY),
                    DynamicCrosshairAtlas.cell(DynamicCrosshairAtlas.Region.DOT));

            // The arms are blitted on whole GUI pixels, but the animation is continuous, so the fractional part of the gap is
            // applied as a pose translation: the arms then glide instead of stepping a whole pixel at a time.
            int gap = DynamicCrosshairLayout.gap(expansion);
            float fraction = (float) (DynamicCrosshairLayout.gapExact(expansion) - gap);
            blitArm(graphics, texture, DynamicCrosshairAtlas.Region.TOP, centreX, centreY, gap, 0.0F, -fraction);
            blitArm(graphics, texture, DynamicCrosshairAtlas.Region.BOTTOM, centreX, centreY, gap, 0.0F, fraction);
            blitArm(graphics, texture, DynamicCrosshairAtlas.Region.LEFT, centreX, centreY, gap, -fraction, 0.0F);
            blitArm(graphics, texture, DynamicCrosshairAtlas.Region.RIGHT, centreX, centreY, gap, fraction, 0.0F);
        } finally {
            if (translated) {
                graphics.pose().popMatrix();
            }
        }
    }

    /**
     * Blits one arm at the rounded gap, shifted by the sub-pixel remainder of that gap.
     *
     * @param graphics the GUI extractor
     * @param texture  the resolved texture atlas
     * @param region   which arm to draw
     * @param centreX  the screen centre, in GUI pixels
     * @param centreY  the screen centre, in GUI pixels
     * @param gap      the rounded distance from the dot, in GUI pixels
     * @param shiftX   the leftover fraction along the horizontal axis, away from the dot
     * @param shiftY   the leftover fraction along the vertical axis, away from the dot
     */
    private static void blitArm(GuiGraphicsExtractor graphics, Identifier texture, DynamicCrosshairAtlas.Region region,
                                int centreX, int centreY, int gap, float shiftX, float shiftY) {
        blitShifted(graphics, texture, DynamicCrosshairLayout.armAtGap(region, centreX, centreY, gap),
                DynamicCrosshairAtlas.cell(region), shiftX, shiftY);
    }

    /**
     * Blits one atlas cell into one screen rectangle, shifted by a sub-pixel offset.
     *
     * <p>The shift is a pose translation, which every blit already goes through, and the matrix is always popped, so a failed
     * draw cannot leave the HUD matrix dirty. A shift too small to matter skips the matrix entirely.</p>
     *
     * @param graphics the GUI extractor
     * @param texture  the resolved texture
     * @param rect     the destination rectangle, in GUI pixels
     * @param cell     the source cell, in texture pixels
     * @param shiftX   the horizontal offset, in GUI pixels
     * @param shiftY   the vertical offset, in GUI pixels
     */
    private static void blitShifted(GuiGraphicsExtractor graphics, Identifier texture, DynamicCrosshairLayout.Rect rect,
                                    DynamicCrosshairAtlas.Cell cell, float shiftX, float shiftY) {
        if (Math.abs(shiftX) < 1.0E-4F && Math.abs(shiftY) < 1.0E-4F) {
            blit(graphics, texture, rect, cell);
            return;
        }
        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate(shiftX, shiftY);
            blit(graphics, texture, rect, cell);
        } finally {
            graphics.pose().popMatrix();
        }
    }

    /**
     * Blits one atlas cell into one screen rectangle.
     *
     * <p>{@code GuiGraphicsExtractor.blit} takes the rectangle as edges and its texture coordinates in
     * {@code (u0, u1, v0, v1)} order, with the UVs in {@code 0..1}.</p>
     *
     * @param graphics the GUI extractor
     * @param texture  the resolved texture
     * @param rect     the destination rectangle, in GUI pixels
     * @param cell     the source cell, in texture pixels
     */
    private static void blit(GuiGraphicsExtractor graphics, Identifier texture, DynamicCrosshairLayout.Rect rect,
                             DynamicCrosshairAtlas.Cell cell) {
        if (rect.width() <= 0 || rect.height() <= 0) {
            return;
        }
        graphics.blit(texture, rect.x0(), rect.y0(), rect.x1(), rect.y1(), cell.u0(), cell.u1(), cell.v0(), cell.v1());
    }

    /**
     * @param minecraft the client
     * @return the held ARG weapon's definition, or {@code null} when neither hand holds one
     */
    private static WeaponDefinition heldDefinition(Minecraft minecraft) {
        for (InteractionHand hand : new InteractionHand[]{InteractionHand.MAIN_HAND, InteractionHand.OFF_HAND}) {
            ItemStack stack = minecraft.player.getItemInHand(hand);
            if (stack.getItem() instanceof WeaponItem weapon) {
                return weapon.definition();
            }
        }
        return null;
    }

    /** Forgets the reported errors, the resolved textures and the animation; called by the resource-reload hook. */
    public static void invalidate() {
        REPORTED.clear();
        SPREAD.reset();
        DRIFT.reset();
        CAMERA.reset();
        DynamicCrosshairTextures.clear();
    }
}

