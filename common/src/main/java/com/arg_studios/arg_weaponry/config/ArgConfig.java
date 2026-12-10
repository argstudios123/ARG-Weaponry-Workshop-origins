package com.arg_studios.arg_weaponry.config;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.platform.Services;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;


public final class ArgConfig {

    /** The directory below the game directory that holds configuration files. */
    public static final String CONFIG_DIRECTORY = "config";

    /** The file name of the global configuration. */
    public static final String FILE_NAME = "arg_weaponry.json";

    /** The documented default of {@code toggle_aiming}. */
    public static final boolean DEFAULT_TOGGLE_AIMING = true;

    /**
     * The documented default of {@code hud_enabled}.
     *
     * <p>The weapon HUD is on by default: it is the only place the player sees how much ammunition is loaded, and a weapon
     * that silently shows nothing would look broken. Turning it off affects nothing else - firing, reloading, aiming and the
     * animation system are untouched.</p>
     */
    public static final boolean DEFAULT_HUD_ENABLED = true;

    /**
     * The documented default of {@code bullet_holes_enabled}.
     *
     * <p>Bullet holes are a presentation feature that content packs already describe in detail, so the global switch is on
     * by default. It is checked before any packet is sent and again before any decal, particle or sound is created, and a
     * weapon JSON can never override it.</p>
     */
    public static final boolean DEFAULT_BULLET_HOLES_ENABLED = true;

    /**
     * The documented default of {@code block_destruction_enabled}.
     *
     * <p>Block Destruction is an opt-in weapon feature described by content packs, so the global switch is on by default:
     * a weapon that declares a valid {@code block_destruction} entry keeps working after this option is introduced. The
     * switch is checked on the server before any counter is read or updated; a weapon JSON can never override it.</p>
     */
    public static final boolean DEFAULT_BLOCK_DESTRUCTION_ENABLED = true;

    /**
     * The documented default of {@code impact_effects.enabled}.
     *
     * <p>The environmental impact effects (block debris, material impacts, water and lava splashes) are a presentation
     * feature, so the global switch is on by default. It is checked on the server <em>before</em> any impact is resolved
     * or broadcast, so a disabled switch produces no packets and no particles at all. No content-pack JSON can override
     * it, and it never affects damage, cadence, movement, hitscan, Bullet Holes or Block Destruction.</p>
     */
    public static final boolean DEFAULT_IMPACT_EFFECTS_ENABLED = true;

    private static final String TOGGLE_AIMING_KEY = "toggle_aiming";

    private static final String HUD_ENABLED_KEY = "hud_enabled";

    private static final String BULLET_HOLES_ENABLED_KEY = "bullet_holes_enabled";

    private static final String BLOCK_DESTRUCTION_ENABLED_KEY = "block_destruction_enabled";

    /**
     * The logical property path {@code impact_effects.enabled}.
     *
     * <p>The rest of this file uses flat boolean keys, so the value is <em>written</em> as the flat
     * {@code impact_effects_enabled} key, exactly like the other switches. Both spellings are <em>read</em>: the nested
     * object is honoured when a player (or the documentation) uses the logical path, and the flat key is honoured
     * otherwise. When both are present the nested object wins, so the logical path is never silently ignored.</p>
     */
    private static final String IMPACT_EFFECTS_KEY = "impact_effects";

    private static final String IMPACT_EFFECTS_ENABLED_KEY = "impact_effects_enabled";

    private static final String IMPACT_EFFECTS_ENABLED_NESTED_KEY = "enabled";

    /**
     * The documented default of {@code attachments_ui.scale}.
     *
     * <p>The screen lays itself out once on a fixed design canvas and draws that canvas at this factor, so the value is a
     * true zoom - every panel, icon, border, gap and glyph grows or shrinks together. The screen clamps the factor to what
     * the window can hold, so a value larger than the screen allows simply draws at the largest size that fits. The shipped
     * display profile uses {@code 0.62}.</p>
     */
    public static final double DEFAULT_ATTACHMENTS_UI_SCALE = 0.62D;

    /** The smallest accepted {@code attachments_ui.scale}: a compact interface, still legible. */
    public static final double MIN_ATTACHMENTS_UI_SCALE = 0.5D;

    /** The largest accepted {@code attachments_ui.scale}; the window decides how much of it is usable. */
    public static final double MAX_ATTACHMENTS_UI_SCALE = 2.5D;

    /**
     * The documented default of {@code attachments_ui.element_scale}.
     *
     * <p>Unlike the global scale, this value is applied inside the layout: cards, bars, paddings, icons and text sizes are
     * computed from it, so the components grow or shrink within the composition instead of magnifying the finished picture.
     * The shipped display profile uses {@code 1.05}.</p>
     */
    public static final double DEFAULT_ATTACHMENTS_ELEMENT_SCALE = 1.05D;

    /** The smallest accepted {@code attachments_ui.element_scale}: compact components, still readable. */
    public static final double MIN_ATTACHMENTS_ELEMENT_SCALE = 0.75D;

    /** The largest accepted {@code attachments_ui.element_scale}: roomy components, still inside the composition. */
    public static final double MAX_ATTACHMENTS_ELEMENT_SCALE = 1.25D;

    /**
     * The documented default of {@code attachments_ui.texture_opacity}.
     *
     * <p>The share of the backdrop texture that reaches the screen. The shipped display profile uses eighty percent, which
     * is also the top of the slider.</p>
     */
    public static final double DEFAULT_ATTACHMENTS_TEXTURE_OPACITY = 0.80D;

    /** The logical property path of the attachment interface settings. */
    private static final String ATTACHMENTS_UI_KEY = "attachments_ui";

    private static final String ATTACHMENTS_UI_SCALE_KEY = "scale";

    private static final String ATTACHMENTS_UI_TEXTURE_OPACITY_KEY = "texture_opacity";

    private static final String ATTACHMENTS_UI_ELEMENT_SCALE_KEY = "element_scale";

    /**
     * The documented default of {@code attachments_ui.background_opacity}.
     *
     * <p>Unlike the texture opacity, which fades only the material drawn behind the panels, this is the opacity of the
     * panels, the header, the footer and the cards themselves - the dark surfaces the content sits on. The shipped display
     * profile uses {@code 0.56}.</p>
     */
    public static final double DEFAULT_ATTACHMENTS_BACKGROUND_OPACITY = 0.56D;

    /** The font mode that draws the interface with the game's own font. */
    public static final String ATTACHMENTS_FONT_MINECRAFT = "minecraft";

    /** The font mode that draws the interface with the bundled ARG sans-serif face. */
    public static final String ATTACHMENTS_FONT_ARG_CUSTOM = "arg_custom";

    /** The documented default of {@code attachments_ui.font}, which is the behaviour that existed before the setting. */
    public static final String DEFAULT_ATTACHMENTS_FONT = ATTACHMENTS_FONT_MINECRAFT;

    /**
     * The documented default of {@code attachments_ui.sound_volume}: a share of the screen's authored cue volume.
     *
     * <p>Deliberately not {@code 1.0}: the cues are already authored quiet, and a default that lets a player raise them
     * only if they want to is friendlier than one that is already at the ceiling.</p>
     */
    public static final double DEFAULT_ATTACHMENTS_SOUND_VOLUME = 0.7D;

    /**
     * The documented default of {@code attachments_ui.element_opacity}.
     *
     * <p>This is the opacity of the cards, the keycaps, the icons, the selection highlights and the decorative rules - the
     * controls themselves - and it is independent of both opacities around it: {@code texture_opacity} fades the material
     * behind the panels and {@code background_opacity} fades the panels. Text is never faded by it, so a player can make the
     * frame quiet and still read every label. The shipped display profile uses {@code 0.58}.</p>
     */
    public static final double DEFAULT_ATTACHMENTS_ELEMENT_OPACITY = 0.58D;

    private static final String ATTACHMENTS_UI_BACKGROUND_OPACITY_KEY = "background_opacity";

    private static final String ATTACHMENTS_UI_ELEMENT_OPACITY_KEY = "element_opacity";

    private static final String ATTACHMENTS_UI_FONT_KEY = "font";

    private static final String ATTACHMENTS_UI_SOUND_VOLUME_KEY = "sound_volume";

    /** The font modes {@code attachments_ui.font} accepts. */
    private static final java.util.List<String> ATTACHMENTS_UI_FONTS =
            java.util.List.of(ATTACHMENTS_FONT_MINECRAFT, ATTACHMENTS_FONT_ARG_CUSTOM);

    private static final Gson WRITER = new GsonBuilder().setPrettyPrinting().create();

    private static volatile ArgConfig current =
            new ArgConfig(DEFAULT_TOGGLE_AIMING, DEFAULT_HUD_ENABLED, DEFAULT_BULLET_HOLES_ENABLED,
                    DEFAULT_BLOCK_DESTRUCTION_ENABLED, DEFAULT_IMPACT_EFFECTS_ENABLED);

    /** The file the live instance was loaded from, or {@code null} until {@link #load()} ran. */
    private static Path loadedFile;

    private final boolean toggleAiming;
    private final boolean hudEnabled;
    private final boolean bulletHolesEnabled;
    private final boolean blockDestructionEnabled;
    private final boolean impactEffectsEnabled;
    private final double attachmentsUiScale;
    private final double attachmentsElementScale;
    private final double attachmentsTextureOpacity;
    private final double attachmentsBackgroundOpacity;
    private final double attachmentsElementOpacity;
    private final String attachmentsFont;
    private final double attachmentsSoundVolume;

    /**
     * @param toggleAiming whether one right-click toggles aiming ({@code true}) or aiming is held ({@code false})
     */
    public ArgConfig(boolean toggleAiming) {
        this(toggleAiming, DEFAULT_HUD_ENABLED, DEFAULT_BULLET_HOLES_ENABLED, DEFAULT_BLOCK_DESTRUCTION_ENABLED,
                DEFAULT_IMPACT_EFFECTS_ENABLED);
    }

    /**
     * @param toggleAiming whether one right-click toggles aiming ({@code true}) or aiming is held ({@code false})
     * @param hudEnabled   whether the weapon HUD may draw
     */
    public ArgConfig(boolean toggleAiming, boolean hudEnabled) {
        this(toggleAiming, hudEnabled, DEFAULT_BULLET_HOLES_ENABLED, DEFAULT_BLOCK_DESTRUCTION_ENABLED,
                DEFAULT_IMPACT_EFFECTS_ENABLED);
    }

    /**
     * @param toggleAiming       whether one right-click toggles aiming ({@code true}) or aiming is held ({@code false})
     * @param hudEnabled         whether the weapon HUD may draw
     * @param bulletHolesEnabled whether the Bullet Holes system may create decals, particles and sounds
     */
    public ArgConfig(boolean toggleAiming, boolean hudEnabled, boolean bulletHolesEnabled) {
        this(toggleAiming, hudEnabled, bulletHolesEnabled, DEFAULT_BLOCK_DESTRUCTION_ENABLED,
                DEFAULT_IMPACT_EFFECTS_ENABLED);
    }

    /**
     * @param toggleAiming            whether one right-click toggles aiming ({@code true}) or aiming is held ({@code false})
     * @param hudEnabled              whether the weapon HUD may draw
     * @param bulletHolesEnabled      whether the Bullet Holes system may create decals, particles and sounds
     * @param blockDestructionEnabled whether Block Destruction may count impacts or remove blocks
     */
    public ArgConfig(boolean toggleAiming, boolean hudEnabled, boolean bulletHolesEnabled,
                     boolean blockDestructionEnabled) {
        this(toggleAiming, hudEnabled, bulletHolesEnabled, blockDestructionEnabled, DEFAULT_IMPACT_EFFECTS_ENABLED);
    }

    /**
     * @param toggleAiming            whether one right-click toggles aiming ({@code true}) or aiming is held ({@code false})
     * @param hudEnabled              whether the weapon HUD may draw
     * @param bulletHolesEnabled      whether the Bullet Holes system may create decals, particles and sounds
     * @param blockDestructionEnabled whether Block Destruction may count impacts or remove blocks
     * @param impactEffectsEnabled    whether the environmental impact effects may spawn any particle
     */
    public ArgConfig(boolean toggleAiming, boolean hudEnabled, boolean bulletHolesEnabled,
                     boolean blockDestructionEnabled, boolean impactEffectsEnabled) {
        this(toggleAiming, hudEnabled, bulletHolesEnabled, blockDestructionEnabled, impactEffectsEnabled,
                DEFAULT_ATTACHMENTS_UI_SCALE, DEFAULT_ATTACHMENTS_TEXTURE_OPACITY);
    }

    /**
     * @param toggleAiming             whether one right-click toggles aiming ({@code true}) or aiming is held ({@code false})
     * @param hudEnabled               whether the weapon HUD may draw
     * @param bulletHolesEnabled       whether the Bullet Holes system may create decals, particles and sounds
     * @param blockDestructionEnabled  whether Block Destruction may count impacts or remove blocks
     * @param impactEffectsEnabled     whether the environmental impact effects may spawn any particle
     * @param attachmentsUiScale       the scale of the attachment interface, clamped into the documented bounds
     * @param attachmentsTextureOpacity the opacity of the attachment interface's backdrop texture, clamped to 0-1
     */
    public ArgConfig(boolean toggleAiming, boolean hudEnabled, boolean bulletHolesEnabled,
                     boolean blockDestructionEnabled, boolean impactEffectsEnabled, double attachmentsUiScale,
                     double attachmentsTextureOpacity) {
        this(toggleAiming, hudEnabled, bulletHolesEnabled, blockDestructionEnabled, impactEffectsEnabled,
                attachmentsUiScale, DEFAULT_ATTACHMENTS_ELEMENT_SCALE, attachmentsTextureOpacity);
    }

    /**
     * @param toggleAiming              whether one right-click toggles aiming ({@code true}) or aiming is held ({@code false})
     * @param hudEnabled                whether the weapon HUD may draw
     * @param bulletHolesEnabled        whether the Bullet Holes system may create decals, particles and sounds
     * @param blockDestructionEnabled   whether Block Destruction may count impacts or remove blocks
     * @param impactEffectsEnabled      whether the environmental impact effects may spawn any particle
     * @param attachmentsUiScale        the global zoom of the interface, clamped into the documented bounds
     * @param attachmentsElementScale   the size of the interface's components relative to the design canvas
     * @param attachmentsTextureOpacity the opacity of the interface's backdrop texture, clamped to 0-1
     */
    public ArgConfig(boolean toggleAiming, boolean hudEnabled, boolean bulletHolesEnabled,
                     boolean blockDestructionEnabled, boolean impactEffectsEnabled, double attachmentsUiScale,
                     double attachmentsElementScale, double attachmentsTextureOpacity) {
        this(toggleAiming, hudEnabled, bulletHolesEnabled, blockDestructionEnabled, impactEffectsEnabled,
                attachmentsUiScale, attachmentsElementScale, attachmentsTextureOpacity,
                DEFAULT_ATTACHMENTS_BACKGROUND_OPACITY, DEFAULT_ATTACHMENTS_ELEMENT_OPACITY,
                DEFAULT_ATTACHMENTS_FONT, DEFAULT_ATTACHMENTS_SOUND_VOLUME);
    }

    /**
     * The full configuration: the five global switches plus every attachment-interface setting.
     *
     * <p>Every value is clamped or validated here, so no caller - and no hand-edited file - can put the interface into a
     * state it cannot draw.</p>
     *
     * @param toggleAiming                 whether one right-click toggles aiming ({@code true}) or aiming is held
     * @param hudEnabled                   whether the weapon HUD may draw
     * @param bulletHolesEnabled           whether the Bullet Holes system may create decals, particles and sounds
     * @param blockDestructionEnabled       whether Block Destruction may count impacts or remove blocks
     * @param impactEffectsEnabled          whether the environmental impact effects may spawn any particle
     * @param attachmentsUiScale            the global zoom of the interface, clamped into the documented bounds
     * @param attachmentsElementScale       the size of the interface's components relative to the design canvas
     * @param attachmentsTextureOpacity     the opacity of the backdrop texture, clamped to 0-1
     * @param attachmentsBackgroundOpacity  the opacity of the interface's surfaces, clamped to 0-1
     * @param attachmentsFont               the interface's font mode: {@value #ATTACHMENTS_FONT_MINECRAFT} or
     *                                      {@value #ATTACHMENTS_FONT_ARG_CUSTOM}
     * @param attachmentsSoundVolume        the share of the interface cues' authored volume, clamped to 0-1
     */
    public ArgConfig(boolean toggleAiming, boolean hudEnabled, boolean bulletHolesEnabled,
                     boolean blockDestructionEnabled, boolean impactEffectsEnabled, double attachmentsUiScale,
                     double attachmentsElementScale, double attachmentsTextureOpacity,
                     double attachmentsBackgroundOpacity, double attachmentsElementOpacity,
                     String attachmentsFont, double attachmentsSoundVolume) {
        this.toggleAiming = toggleAiming;
        this.hudEnabled = hudEnabled;
        this.bulletHolesEnabled = bulletHolesEnabled;
        this.blockDestructionEnabled = blockDestructionEnabled;
        this.impactEffectsEnabled = impactEffectsEnabled;
        this.attachmentsUiScale = clampScale(attachmentsUiScale);
        this.attachmentsElementScale = clampElementScale(attachmentsElementScale);
        this.attachmentsTextureOpacity = clampOpacity(attachmentsTextureOpacity);
        this.attachmentsBackgroundOpacity = clampBackgroundOpacity(attachmentsBackgroundOpacity);
        this.attachmentsElementOpacity = clampElementOpacity(attachmentsElementOpacity);
        this.attachmentsFont = clampFont(attachmentsFont);
        this.attachmentsSoundVolume = clampSoundVolume(attachmentsSoundVolume);
    }

    /** @return the defaults, i.e. the configuration used before a file was loaded. */
    public static ArgConfig defaults() {
        AttachmentsUiProfile.Values profile = AttachmentsUiProfile.shipped();
        return new ArgConfig(DEFAULT_TOGGLE_AIMING, DEFAULT_HUD_ENABLED, DEFAULT_BULLET_HOLES_ENABLED,
                DEFAULT_BLOCK_DESTRUCTION_ENABLED, DEFAULT_IMPACT_EFFECTS_ENABLED, profile.scale(),
                profile.elementScale(), profile.textureOpacity(), profile.backgroundOpacity(),
                profile.elementOpacity(), profile.font(), profile.soundVolume());
    }

    /** @return the live configuration, never {@code null}. */
    public static ArgConfig current() {
        return current;
    }

    /** @return whether right-click toggles aiming instead of being held. */
    public static boolean toggleAiming() {
        return current.toggleAiming;
    }

    /** @return the value of this instance's {@code toggle_aiming}. */
    public boolean toggleAimingValue() {
        return toggleAiming;
    }

    /** @return whether the weapon HUD may draw; read every frame, so a change applies immediately. */
    public static boolean hudEnabled() {
        return current.hudEnabled;
    }

    /** @return the value of this instance's {@code hud_enabled}. */
    public boolean hudEnabledValue() {
        return hudEnabled;
    }

    /** @return whether the Bullet Holes system may create decals, particles and sounds. */
    public static boolean bulletHolesEnabled() {
        return current.bulletHolesEnabled;
    }

    /** @return the value of this instance's {@code bullet_holes_enabled}. */
    public boolean bulletHolesEnabledValue() {
        return bulletHolesEnabled;
    }

    /**
     * @return whether Block Destruction is globally enabled. The server checks this before reading or updating a
     *         counter, so a disabled switch produces no destruction processing at all.
     */
    public static boolean blockDestructionEnabled() {
        return current.blockDestructionEnabled;
    }

    /** @return the value of this instance's {@code block_destruction_enabled}. */
    public boolean blockDestructionEnabledValue() {
        return blockDestructionEnabled;
    }

    /**
     * @return whether the environmental impact effects are globally enabled. The server checks this before it resolves a
     *         surface, resolves an override or broadcasts an impact, so a disabled switch produces no packets and no
     *         particles at all. Damage, cadence, movement, hitscan, Bullet Holes and Block Destruction are unaffected.
     */
    public static boolean impactEffectsEnabled() {
        return current.impactEffectsEnabled;
    }

    /** @return the value of this instance's logical {@code impact_effects.enabled}. */
    public boolean impactEffectsEnabledValue() {
        return impactEffectsEnabled;
    }

    /**
     * @return the scale multiplier of the attachment interface, always inside
     *         {@link #MIN_ATTACHMENTS_UI_SCALE}-{@link #MAX_ATTACHMENTS_UI_SCALE}
     */
    public static double attachmentsUiScale() {
        return current.attachmentsUiScale;
    }

    /** @return the value of this instance's {@code attachments_ui.scale}. */
    public double attachmentsUiScaleValue() {
        return attachmentsUiScale;
    }

    /**
     * @return the size of the interface's components relative to the design canvas, always inside
     *         {@link #MIN_ATTACHMENTS_ELEMENT_SCALE}-{@link #MAX_ATTACHMENTS_ELEMENT_SCALE}
     */
    public static double attachmentsElementScale() {
        return current.attachmentsElementScale;
    }

    /** @return the value of this instance's {@code attachments_ui.element_scale}. */
    public double attachmentsElementScaleValue() {
        return attachmentsElementScale;
    }

    /**
     * @return how much of the attachment interface's backdrop texture reaches the screen, always inside {@code 0}-{@code 1}
     */
    public static double attachmentsTextureOpacity() {
        return current.attachmentsTextureOpacity;
    }

    /** @return the value of this instance's {@code attachments_ui.texture_opacity}. */
    public double attachmentsTextureOpacityValue() {
        return attachmentsTextureOpacity;
    }

    /**
     * @return the live opacity of the interface's own surfaces (panels, header, footer, cards), {@code 0}-{@code 1}
     */
    public static double attachmentsBackgroundOpacity() {
        return current.attachmentsBackgroundOpacity;
    }

    /** @return the value of this instance's {@code attachments_ui.background_opacity}. */
    public double attachmentsBackgroundOpacityValue() {
        return attachmentsBackgroundOpacity;
    }

    /**
     * @return the live opacity of the interface's own elements - cards, keycaps, icons, highlights and rules - inside
     *         {@code 0}-{@code 1}
     */
    public static double attachmentsElementOpacity() {
        return current.attachmentsElementOpacity;
    }

    /** @return the value of this instance's {@code attachments_ui.element_opacity}. */
    public double attachmentsElementOpacityValue() {
        return attachmentsElementOpacity;
    }

    /**
     * @return the live font mode: {@value #ATTACHMENTS_FONT_MINECRAFT} or {@value #ATTACHMENTS_FONT_ARG_CUSTOM}
     */
    public static String attachmentsFont() {
        return current.attachmentsFont;
    }

    /** @return the value of this instance's {@code attachments_ui.font}. */
    public String attachmentsFontValue() {
        return attachmentsFont;
    }

    /**
     * @return the live share of the interface cues' authored volume, {@code 0}-{@code 1}
     */
    public static double attachmentsSoundVolume() {
        return current.attachmentsSoundVolume;
    }

    /** @return the value of this instance's {@code attachments_ui.sound_volume}. */
    public double attachmentsSoundVolumeValue() {
        return attachmentsSoundVolume;
    }

    /**
     * Changes the attachment interface's scale and texture opacity and persists them immediately.
     *
     * <p>The screen reads both values every frame, so a slider drag is visible on the next frame without a restart. The
     * other settings are preserved; nothing outside the attachment interface reads either value.</p>
     *
     * @param scale          the new scale multiplier, clamped into the documented bounds
     * @param textureOpacity the new backdrop opacity, clamped to {@code 0}-{@code 1}
     */
    public static synchronized void setAttachmentsUi(double scale, double textureOpacity) {
        setAttachmentsUi(scale, current.attachmentsElementScale, textureOpacity);
    }

    /**
     * Changes the interface's global scale, its element scale and its backdrop opacity, and persists them immediately.
     *
     * <p>The three values are independent: each is clamped on its own and none of them rewrites another.</p>
     *
     * @param scale          the new global zoom, clamped into the documented bounds
     * @param elementScale   the new component scale, clamped into the documented bounds
     * @param textureOpacity the new backdrop opacity, clamped to {@code 0}-{@code 1}
     */
    public static synchronized void setAttachmentsUi(double scale, double elementScale, double textureOpacity) {
        putAttachments(scale, elementScale, textureOpacity, current.attachmentsBackgroundOpacity,
                current.attachmentsElementOpacity, current.attachmentsFont, current.attachmentsSoundVolume, true);
    }

    /**
     * Changes the opacity of the interface's own surfaces and persists it immediately.
     *
     * <p>The screen reads the value on every frame and attaches it to the surface blits alone, so the panels, the header,
     * the footer and the cards fade while every label, icon, border and selection highlight stays fully opaque - and the
     * world behind them shows through. Independent of {@code texture_opacity}, which fades the material drawn behind the
     * panels.</p>
     *
     * @param backgroundOpacity the new share, clamped to {@code 0}-{@code 1}
     */
    public static synchronized void setAttachmentsBackgroundOpacity(double backgroundOpacity) {
        putAttachments(current.attachmentsUiScale, current.attachmentsElementScale,
                current.attachmentsTextureOpacity, backgroundOpacity, current.attachmentsElementOpacity,
                current.attachmentsFont, current.attachmentsSoundVolume, true);
    }

    /**
     * Changes the interface's font mode and persists it immediately.
     *
     * <p>The screen resolves its font from this value, so the change is visible the next time the screen is opened (or on
     * the next frame while it is open). No other screen, HUD element or tooltip reads it, and the game's global font is
     * never touched.</p>
     *
     * @param font {@value #ATTACHMENTS_FONT_MINECRAFT} or {@value #ATTACHMENTS_FONT_ARG_CUSTOM}; anything else is treated
     *             as the default
     */
    /**
     * Changes the opacity of the interface's own elements and persists it immediately.
     *
     * <p>The screen reads it on every frame and applies it to the elements alone - cards, keycaps, icons, the equipped badge,
     * the selection highlights and the decorative rules - so text stays fully opaque while the furniture around it fades.
     * Independent of {@code background_opacity} (the panels) and {@code texture_opacity} (the material behind them).</p>
     *
     * @param elementOpacity the new share, clamped to {@code 0}-{@code 1}
     */
    public static synchronized void setAttachmentsElementOpacity(double elementOpacity) {
        putAttachments(current.attachmentsUiScale, current.attachmentsElementScale,
                current.attachmentsTextureOpacity, current.attachmentsBackgroundOpacity, elementOpacity,
                current.attachmentsFont, current.attachmentsSoundVolume, true);
    }

    public static synchronized void setAttachmentsFont(String font) {
        putAttachments(current.attachmentsUiScale, current.attachmentsElementScale,
                current.attachmentsTextureOpacity, current.attachmentsBackgroundOpacity,
                current.attachmentsElementOpacity, font, current.attachmentsSoundVolume, true);
    }

    /**
     * Changes the share of the interface cues' authored volume and persists it immediately.
     *
     * <p>It multiplies this screen's own cues only. Minecraft's global sound volume is never modified, and no other sound
     * in the game is affected.</p>
     *
     * @param soundVolume the new share, clamped to {@code 0}-{@code 1}
     */
    public static synchronized void setAttachmentsSoundVolume(double soundVolume) {
        putAttachments(current.attachmentsUiScale, current.attachmentsElementScale,
                current.attachmentsTextureOpacity, current.attachmentsBackgroundOpacity,
                current.attachmentsElementOpacity, current.attachmentsFont, soundVolume, true);
    }

    /**
     * Replaces every attachment-interface setting in memory without writing the file.
     *
     * <p>The Display Settings sliders use this so a drag is visible immediately while Save is what actually persists. Reset
     * and Default also go through here: they change what the screen shows, and only Save writes {@code arg_weaponry.json}.</p>
     *
     * @param scale             the global zoom
     * @param elementScale      the component scale
     * @param textureOpacity    the backdrop opacity
     * @param backgroundOpacity the surface opacity
     * @param elementOpacity    the furniture opacity
     * @param font              the font mode
     * @param soundVolume       the cue volume share
     */
    public static synchronized void applyAttachmentsUi(double scale, double elementScale, double textureOpacity,
                                                       double backgroundOpacity, double elementOpacity, String font,
                                                       double soundVolume) {
        putAttachments(scale, elementScale, textureOpacity, backgroundOpacity, elementOpacity, font, soundVolume,
                false);
    }

    /** Writes the live configuration to the file it was loaded from, if any. */
    public static synchronized void persistCurrent() {
        if (loadedFile != null) {
            write(loadedFile, current);
        }
    }

    /** @return the live attachment-interface settings as a profile snapshot. */
    public static synchronized AttachmentsUiProfile.Values attachmentsUiValues() {
        return new AttachmentsUiProfile.Values(current.attachmentsUiScale, current.attachmentsElementScale,
                current.attachmentsTextureOpacity, current.attachmentsBackgroundOpacity,
                current.attachmentsElementOpacity, current.attachmentsFont, current.attachmentsSoundVolume);
    }

    private static void putAttachments(double scale, double elementScale, double textureOpacity,
                                       double backgroundOpacity, double elementOpacity, String font,
                                       double soundVolume, boolean persist) {
        current = new ArgConfig(current.toggleAiming, current.hudEnabled, current.bulletHolesEnabled,
                current.blockDestructionEnabled, current.impactEffectsEnabled, scale, elementScale, textureOpacity,
                backgroundOpacity, elementOpacity, font, soundVolume);
        if (persist && loadedFile != null) {
            write(loadedFile, current);
        }
    }

    /**
     * @param scale an authored scale
     * @return the value clamped into the documented bounds, with a non-finite value replaced by the default
     */
    public static double clampScale(double scale) {
        if (!Double.isFinite(scale)) {
            return DEFAULT_ATTACHMENTS_UI_SCALE;
        }
        return Math.max(MIN_ATTACHMENTS_UI_SCALE, Math.min(MAX_ATTACHMENTS_UI_SCALE, scale));
    }

    /**
     * @param opacity an authored opacity
     * @return the value clamped to {@code 0}-{@code 1}, with a non-finite value replaced by the default
     */
    /**
     * @param scale an authored element scale
     * @return the value clamped into the documented bounds, with a non-finite value replaced by the default
     */
    public static double clampElementScale(double scale) {
        if (!Double.isFinite(scale)) {
            return DEFAULT_ATTACHMENTS_ELEMENT_SCALE;
        }
        return Math.max(MIN_ATTACHMENTS_ELEMENT_SCALE, Math.min(MAX_ATTACHMENTS_ELEMENT_SCALE, scale));
    }

    /**
     * @param opacity an authored opacity
     * @return the value clamped to {@code 0}-{@code 1}, with a non-finite value replaced by the default
     */
    public static double clampOpacity(double opacity) {
        if (!Double.isFinite(opacity)) {
            return DEFAULT_ATTACHMENTS_TEXTURE_OPACITY;
        }
        return Math.max(0.0D, Math.min(1.0D, opacity));
    }

    /**
     * @param opacity an authored surface opacity
     * @return the value clamped to {@code 0}-{@code 1}, with a non-finite value replaced by the default
     */
    public static double clampBackgroundOpacity(double opacity) {
        if (!Double.isFinite(opacity)) {
            return DEFAULT_ATTACHMENTS_BACKGROUND_OPACITY;
        }
        return Math.max(0.0D, Math.min(1.0D, opacity));
    }

    /**
     * @param volume an authored cue-volume share
     * @return the value clamped to {@code 0}-{@code 1}, with a non-finite value replaced by the default
     */
    /**
     * @param opacity an authored element opacity
     * @return the value clamped to {@code 0}-{@code 1}, with a non-finite value replaced by the default
     */
    public static double clampElementOpacity(double opacity) {
        if (!Double.isFinite(opacity)) {
            return DEFAULT_ATTACHMENTS_ELEMENT_OPACITY;
        }
        return Math.max(0.0D, Math.min(1.0D, opacity));
    }

    public static double clampSoundVolume(double volume) {
        if (!Double.isFinite(volume)) {
            return DEFAULT_ATTACHMENTS_SOUND_VOLUME;
        }
        return Math.max(0.0D, Math.min(1.0D, volume));
    }

    /**
     * @param font an authored font mode
     * @return the mode when this build supports it, otherwise the documented default
     */
    public static String clampFont(String font) {
        if (font == null) {
            return DEFAULT_ATTACHMENTS_FONT;
        }
        String normalised = font.trim().toLowerCase(java.util.Locale.ROOT);
        return ATTACHMENTS_UI_FONTS.contains(normalised) ? normalised : DEFAULT_ATTACHMENTS_FONT;
    }

    /**
     * Changes the live value and persists it immediately.
     *
     * <p>The new value is visible to {@link #toggleAiming()} on the next call, which is what lets the aiming input
     * handler switch behaviour without a game restart.</p>
     *
     * @param toggleAiming the new value
     */
    public static synchronized void setToggleAiming(boolean toggleAiming) {
        current = new ArgConfig(toggleAiming, current.hudEnabled, current.bulletHolesEnabled,
                current.blockDestructionEnabled, current.impactEffectsEnabled, current.attachmentsUiScale,
                current.attachmentsElementScale, current.attachmentsTextureOpacity,
                current.attachmentsBackgroundOpacity, current.attachmentsElementOpacity,
                current.attachmentsFont, current.attachmentsSoundVolume);
        if (loadedFile != null) {
            write(loadedFile, current);
        }
    }

    /**
     * Changes whether the weapon HUD draws and persists it immediately.
     *
     * <p>The renderer reads {@link #hudEnabled()} every frame, so the change is visible on the next frame without a restart.
     * The other setting is preserved.</p>
     *
     * @param hudEnabled the new value
     */
    public static synchronized void setHudEnabled(boolean hudEnabled) {
        current = new ArgConfig(current.toggleAiming, hudEnabled, current.bulletHolesEnabled,
                current.blockDestructionEnabled, current.impactEffectsEnabled, current.attachmentsUiScale,
                current.attachmentsElementScale, current.attachmentsTextureOpacity,
                current.attachmentsBackgroundOpacity, current.attachmentsElementOpacity,
                current.attachmentsFont, current.attachmentsSoundVolume);
        if (loadedFile != null) {
            write(loadedFile, current);
        }
    }

    /**
     * Changes whether Bullet Holes are enabled and persists it immediately.
     *
     * <p>The next impact packet and the next rendered frame both read {@link #bulletHolesEnabled()}, so turning the switch
     * off removes every existing decal on the next client tick. No weapon JSON can override this value.</p>
     *
     * @param bulletHolesEnabled the new value
     */
    public static synchronized void setBulletHolesEnabled(boolean bulletHolesEnabled) {
        current = new ArgConfig(current.toggleAiming, current.hudEnabled, bulletHolesEnabled,
                current.blockDestructionEnabled, current.impactEffectsEnabled, current.attachmentsUiScale,
                current.attachmentsElementScale, current.attachmentsTextureOpacity,
                current.attachmentsBackgroundOpacity, current.attachmentsElementOpacity,
                current.attachmentsFont, current.attachmentsSoundVolume);
        if (loadedFile != null) {
            write(loadedFile, current);
        }
    }

    /**
     * Changes the global Block Destruction switch and persists it immediately.
     *
     * <p>The server reads {@link #blockDestructionEnabled()} before it resolves a weapon's threshold or touches a
     * counter. Turning it off therefore stops every destruction path on the next shot, including counters; turning it
     * back on resumes the normal per-weapon configuration. No weapon JSON can override this value.</p>
     *
     * @param blockDestructionEnabled the new value
     */
    public static synchronized void setBlockDestructionEnabled(boolean blockDestructionEnabled) {
        current = new ArgConfig(current.toggleAiming, current.hudEnabled, current.bulletHolesEnabled,
                blockDestructionEnabled, current.impactEffectsEnabled, current.attachmentsUiScale,
                current.attachmentsElementScale, current.attachmentsTextureOpacity,
                current.attachmentsBackgroundOpacity, current.attachmentsElementOpacity,
                current.attachmentsFont, current.attachmentsSoundVolume);
        if (loadedFile != null) {
            write(loadedFile, current);
        }
    }

    /**
     * Changes the global impact-effects switch and persists it immediately.
     *
     * <p>The server reads {@link #impactEffectsEnabled()} before it resolves a block surface or a fluid impact, so
     * turning it off stops every particle this feature would spawn on the next shot. The other settings are preserved,
     * and nothing outside this feature is touched.</p>
     *
     * @param impactEffectsEnabled the new value
     */
    public static synchronized void setImpactEffectsEnabled(boolean impactEffectsEnabled) {
        current = new ArgConfig(current.toggleAiming, current.hudEnabled, current.bulletHolesEnabled,
                current.blockDestructionEnabled, impactEffectsEnabled, current.attachmentsUiScale,
                current.attachmentsElementScale, current.attachmentsTextureOpacity,
                current.attachmentsBackgroundOpacity, current.attachmentsElementOpacity,
                current.attachmentsFont, current.attachmentsSoundVolume);
        if (loadedFile != null) {
            write(loadedFile, current);
        }
    }

    /**
     * Loads the configuration from the game directory.
     *
     * <p>Called once by the shared bootstrap during mod initialisation, before any client tick can read the value.
     * Safe to call again: the file is re-read and the live instance replaced.</p>
     */
    public static synchronized void load() {
        Path file = configFile();
        loadedFile = file;
        current = read(file);
        Constants.LOG.info("[ARG] Global configuration: toggle_aiming={}, hud_enabled={}, bullet_holes_enabled={}, "
                        + "block_destruction_enabled={}, impact_effects.enabled={}, attachments_ui.scale={}, "
                        + "attachments_ui.element_scale={}, attachments_ui.texture_opacity={}, "
                        + "attachments_ui.background_opacity={}, attachments_ui.element_opacity={}, "
                        + "attachments_ui.font={}, "
                        + "attachments_ui.sound_volume={} ({})",
                current.toggleAiming, current.hudEnabled, current.bulletHolesEnabled,
                current.blockDestructionEnabled, current.impactEffectsEnabled, current.attachmentsUiScale,
                current.attachmentsElementScale, current.attachmentsTextureOpacity,
                current.attachmentsBackgroundOpacity, current.attachmentsElementOpacity, current.attachmentsFont,
                current.attachmentsSoundVolume, file);
    }

    /** Re-reads the file the live instance came from; does nothing before {@link #load()} ran. */
    public static synchronized void reload() {
        if (loadedFile == null) {
            return;
        }
        current = read(loadedFile);
    }

    /** @return {@code <game directory>/config/arg_weaponry.json}; never {@code null}. */
    public static Path configFile() {
        return Services.GAME_DIRECTORY.getGameDirectory().resolve(CONFIG_DIRECTORY).resolve(FILE_NAME);
    }

    /**
     * Reads a configuration file, creating it with the defaults when it does not exist.
     *
     * @param file the file to read
     * @return the parsed configuration, or {@link #defaults()} when the file is missing or unusable
     */
    public static ArgConfig read(Path file) {
        if (file == null) {
            return defaults();
        }
        if (!Files.isRegularFile(file)) {
            ArgConfig created = defaults();
            write(file, created);
            return created;
        }
        try {
            return parse(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException exception) {
            Constants.LOG.warn("[ARG] The global configuration '{}' could not be read: {}; the defaults are used "
                    + "and the file is left untouched", file, exception.getMessage());
            return defaults();
        }
    }

    /**
     * Parses a configuration document.
     *
     * @param text the file content
     * @return the parsed configuration, or {@link #defaults()} when the document is not usable
     */
    public static ArgConfig parse(String text) {
        JsonElement parsed;
        try {
            parsed = JsoncReader.parse(text);
        } catch (JsoncReader.JsoncException exception) {
            Constants.LOG.warn("[ARG] The global configuration is not valid JSON: {}; the defaults are used",
                    exception.describe());
            return defaults();
        }
        if (!parsed.isJsonObject()) {
            Constants.LOG.warn("[ARG] The global configuration must be a JSON object; the defaults are used");
            return defaults();
        }
        JsonObject root = parsed.getAsJsonObject();
        // Each key is read on its own, so a file written by an older build - or by hand with only some of the keys -
        // keeps the other values' documented defaults instead of resetting the whole document.
        return new ArgConfig(flag(root, TOGGLE_AIMING_KEY, DEFAULT_TOGGLE_AIMING),
                flag(root, HUD_ENABLED_KEY, DEFAULT_HUD_ENABLED),
                flag(root, BULLET_HOLES_ENABLED_KEY, DEFAULT_BULLET_HOLES_ENABLED),
                flag(root, BLOCK_DESTRUCTION_ENABLED_KEY, DEFAULT_BLOCK_DESTRUCTION_ENABLED),
                impactEffectsFlag(root),
                attachmentsUiNumber(root, ATTACHMENTS_UI_SCALE_KEY, DEFAULT_ATTACHMENTS_UI_SCALE),
                attachmentsUiNumber(root, ATTACHMENTS_UI_ELEMENT_SCALE_KEY,
                        DEFAULT_ATTACHMENTS_ELEMENT_SCALE),
                attachmentsUiNumber(root, ATTACHMENTS_UI_TEXTURE_OPACITY_KEY,
                        DEFAULT_ATTACHMENTS_TEXTURE_OPACITY),
                attachmentsUiNumber(root, ATTACHMENTS_UI_BACKGROUND_OPACITY_KEY,
                        DEFAULT_ATTACHMENTS_BACKGROUND_OPACITY),
                attachmentsUiNumber(root, ATTACHMENTS_UI_ELEMENT_OPACITY_KEY,
                        DEFAULT_ATTACHMENTS_ELEMENT_OPACITY),
                attachmentsUiText(root, ATTACHMENTS_UI_FONT_KEY, DEFAULT_ATTACHMENTS_FONT),
                attachmentsUiNumber(root, ATTACHMENTS_UI_SOUND_VOLUME_KEY,
                        DEFAULT_ATTACHMENTS_SOUND_VOLUME));
    }

    /**
     * Reads one {@code attachments_ui} number.
     *
     * <p>A missing object, a missing property or a wrongly typed value keeps the documented default and warns once, so a
     * hand-edited file can never make the attachment screen unreadable. The constructor clamps the result.</p>
     *
     * @param root     the document
     * @param key      the property inside {@code attachments_ui}
     * @param fallback the documented default
     * @return the value as written, or {@code fallback}
     */
    private static double attachmentsUiNumber(JsonObject root, String key, double fallback) {
        JsonElement section = root.get(ATTACHMENTS_UI_KEY);
        if (section == null || section.isJsonNull()) {
            return fallback;
        }
        if (!section.isJsonObject()) {
            Constants.LOG.warn("[ARG] '{}' must be an object with '{}' and '{}' properties; the defaults are used",
                    ATTACHMENTS_UI_KEY, ATTACHMENTS_UI_SCALE_KEY, ATTACHMENTS_UI_TEXTURE_OPACITY_KEY);
            return fallback;
        }
        JsonElement value = section.getAsJsonObject().get(key);
        if (value == null || value.isJsonNull()) {
            return fallback;
        }
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            Constants.LOG.warn("[ARG] '{}.{}' must be a number, but the configuration declares {}; the default ({}) "
                    + "is used", ATTACHMENTS_UI_KEY, key, value, fallback);
            return fallback;
        }
        return value.getAsDouble();
    }

    /**
     * Reads one string from the {@code attachments_ui} section.
     *
     * <p>A wrong type is reported once and replaced by the default, exactly like a wrong number: the interface has to keep
     * drawing, and a hand-edited file should never be able to leave the screen without a font.</p>
     *
     * @param root     the configuration document
     * @param key      the property inside {@code attachments_ui}
     * @param fallback the value used when the property is missing, {@code null} or not a string
     * @return the value as written, or {@code fallback}
     */
    private static String attachmentsUiText(JsonObject root, String key, String fallback) {
        JsonElement section = root.get(ATTACHMENTS_UI_KEY);
        if (section == null || section.isJsonNull() || !section.isJsonObject()) {
            return fallback;
        }
        JsonElement value = section.getAsJsonObject().get(key);
        if (value == null || value.isJsonNull()) {
            return fallback;
        }
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            Constants.LOG.warn("[ARG] '{}.{}' must be a string, but the configuration declares {}; the default ({}) "
                    + "is used", ATTACHMENTS_UI_KEY, key, value, fallback);
            return fallback;
        }
        String text = value.getAsString();
        if (!ATTACHMENTS_UI_FONTS.contains(text.trim().toLowerCase(java.util.Locale.ROOT))) {
            Constants.LOG.warn("[ARG] '{}.{}' is '{}', which this build does not support; the default ({}) is used"
                    + " - expected one of {}", ATTACHMENTS_UI_KEY, key, text, fallback, ATTACHMENTS_UI_FONTS);
            return fallback;
        }
        return text;
    }

    /**
     * Reads the impact-effects master switch from either accepted spelling.
     *
     * <p>The logical property path is {@code impact_effects.enabled}, so the nested object is read first. A file that
     * only carries the flat {@code impact_effects_enabled} key (the form this class writes) is honoured as well, and a
     * file that carries neither keeps the documented default. When both are present the nested object wins, so the
     * documented path is never silently overridden by a stale flat key.</p>
     *
     * @param root the document
     * @return the value as written, or {@link #DEFAULT_IMPACT_EFFECTS_ENABLED}
     */
    private static boolean impactEffectsFlag(JsonObject root) {
        JsonElement nested = root.get(IMPACT_EFFECTS_KEY);
        if (nested != null && !nested.isJsonNull()) {
            if (nested.isJsonObject()) {
                return flag(nested.getAsJsonObject(), IMPACT_EFFECTS_ENABLED_NESTED_KEY,
                        DEFAULT_IMPACT_EFFECTS_ENABLED);
            }
            Constants.LOG.warn("[ARG] '{}' must be an object with an 'enabled' property, but the configuration "
                    + "declares {}; the default ({}) is used for the nested form", IMPACT_EFFECTS_KEY, nested,
                    DEFAULT_IMPACT_EFFECTS_ENABLED);
        }
        return flag(root, IMPACT_EFFECTS_ENABLED_KEY, DEFAULT_IMPACT_EFFECTS_ENABLED);
    }

    /**
     * Reads one boolean property.
     *
     * @param root     the document
     * @param key      the property name
     * @param fallback the documented default
     * @return the value as written, or {@code fallback} when it is absent or unusable
     */
    private static boolean flag(JsonObject root, String key, boolean fallback) {
        JsonElement value = root.get(key);
        if (value == null || value.isJsonNull()) {
            return fallback;
        }
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()) {
            Constants.LOG.warn("[ARG] '{}' must be true or false, but the configuration declares {}; the default "
                    + "({}) is used", key, value, fallback);
            return fallback;
        }
        return value.getAsBoolean();
    }

    /**
     * Writes a configuration file, creating the directory if needed.
     *
     * @param file   the target file
     * @param config the configuration to write
     */
    public static void write(Path file, ArgConfig config) {
        if (file == null) {
            return;
        }
        JsonObject root = new JsonObject();
        root.addProperty(TOGGLE_AIMING_KEY, config == null ? DEFAULT_TOGGLE_AIMING : config.toggleAiming);
        root.addProperty(HUD_ENABLED_KEY, config == null ? DEFAULT_HUD_ENABLED : config.hudEnabled);
        root.addProperty(BULLET_HOLES_ENABLED_KEY,
                config == null ? DEFAULT_BULLET_HOLES_ENABLED : config.bulletHolesEnabled);
        root.addProperty(BLOCK_DESTRUCTION_ENABLED_KEY,
                config == null ? DEFAULT_BLOCK_DESTRUCTION_ENABLED : config.blockDestructionEnabled);
        // Written in the file's established flat form. The documented logical path impact_effects.enabled is accepted
        // when reading, so both spellings keep working without changing the shape of this file.
        root.addProperty(IMPACT_EFFECTS_ENABLED_KEY,
                config == null ? DEFAULT_IMPACT_EFFECTS_ENABLED : config.impactEffectsEnabled);
        // The attachment interface settings are written as one nested object: they belong to one screen and an artist or
        // player editing the file sees them together.
        JsonObject attachments = new JsonObject();
        attachments.addProperty(ATTACHMENTS_UI_SCALE_KEY,
                config == null ? DEFAULT_ATTACHMENTS_UI_SCALE : config.attachmentsUiScale);
        attachments.addProperty(ATTACHMENTS_UI_ELEMENT_SCALE_KEY,
                config == null ? DEFAULT_ATTACHMENTS_ELEMENT_SCALE : config.attachmentsElementScale);
        attachments.addProperty(ATTACHMENTS_UI_TEXTURE_OPACITY_KEY,
                config == null ? DEFAULT_ATTACHMENTS_TEXTURE_OPACITY : config.attachmentsTextureOpacity);
        attachments.addProperty(ATTACHMENTS_UI_BACKGROUND_OPACITY_KEY,
                config == null ? DEFAULT_ATTACHMENTS_BACKGROUND_OPACITY : config.attachmentsBackgroundOpacity);
        attachments.addProperty(ATTACHMENTS_UI_ELEMENT_OPACITY_KEY,
                config == null ? DEFAULT_ATTACHMENTS_ELEMENT_OPACITY : config.attachmentsElementOpacity);
        attachments.addProperty(ATTACHMENTS_UI_FONT_KEY,
                config == null ? DEFAULT_ATTACHMENTS_FONT : config.attachmentsFont);
        attachments.addProperty(ATTACHMENTS_UI_SOUND_VOLUME_KEY,
                config == null ? DEFAULT_ATTACHMENTS_SOUND_VOLUME : config.attachmentsSoundVolume);
        root.add(ATTACHMENTS_UI_KEY, attachments);
        try {
            Path parent = file.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(file, WRITER.toJson(root) + System.lineSeparator(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            Constants.LOG.warn("[ARG] The global configuration '{}' could not be written: {}", file,
                    exception.getMessage());
        }
    }

    @Override
    public String toString() {
        return "ArgConfig{toggle_aiming=" + toggleAiming + ", hud_enabled=" + hudEnabled
                + ", bullet_holes_enabled=" + bulletHolesEnabled
                + ", block_destruction_enabled=" + blockDestructionEnabled
                + ", impact_effects.enabled=" + impactEffectsEnabled
                + ", attachments_ui.scale=" + attachmentsUiScale
                + ", attachments_ui.element_scale=" + attachmentsElementScale
                + ", attachments_ui.texture_opacity=" + attachmentsTextureOpacity
                + ", attachments_ui.background_opacity=" + attachmentsBackgroundOpacity
                + ", attachments_ui.element_opacity=" + attachmentsElementOpacity
                + ", attachments_ui.font=" + attachmentsFont
                + ", attachments_ui.sound_volume=" + attachmentsSoundVolume + "}";
    }
}
