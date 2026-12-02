package com.arg_studios.arg_weaponry.client.hud;

import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.google.gson.JsonObject;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * One content-pack weapon HUD, as declared by a {@code hud_ui/<name>.json} document.
 *
 * <h2>What this class is</h2>
 * <p>The HUD is pure configuration: a rectangle, an anchor, up to two textures, three text elements and two contextual
 * notifications. Nothing here touches the weapon animation system, and nothing here draws - {@link WeaponHudRenderer} does that
 * on the client and {@link WeaponHudLayout} owns the geometry, so the future in-game HUD Creator can read and write exactly the
 * same document and get exactly the same result.</p>
 *
 * <h2>Optional properties</h2>
 * <p>Every property is optional. A missing property takes the documented default; a property of the wrong type is reported once
 * and the default is used; a property this build does not know is reported so a creator can see that it has no effect. Nothing
 * is ever written back to the pack.</p>
 *
 * <h2>A document only draws what it describes</h2>
 * <p>An element or notification whose object is <em>absent</em> is not drawn at all - the parser still fills in the
 * documented defaults for its text, position, size and colours, but leaves it disabled, so a minimal document that names
 * only {@code ammo_counter} renders exactly that. An object that <em>is</em> present is drawn unless it says
 * {@code "enabled": false}, which is why {@code { "x": 8 }} is enough to show an element.</p>
 *
 * <h2>Coordinates</h2>
 * <p>{@code hud_size} is the HUD rectangle in GUI pixels (the same units the vanilla HUD uses, i.e. already scaled by the GUI
 * scale). {@code padding} is the distance from the screen edge the {@code hud_location} names. An element's {@code x}/{@code y}
 * are offsets inside that rectangle, measured from its top-left corner, and {@code size} multiplies the font scale.</p>
 *
 * <p>A <em>notification</em> ({@code reloading_text}, {@code low_ammo_text_on_crosshair}) is the exception: its {@code location}
 * names a point on the whole GUI - {@code left}, {@code center} or {@code right}, at the screen's vertical centre - and its
 * {@code x}/{@code y} are offsets from that point, so a centred notification with {@code x: 0, y: 0} is centred on the screen
 * rather than on the HUD art.</p>
 *
 * <h2>Colours</h2>
 * <p>{@code #RGB}, {@code #RRGGBB} and {@code #AARRGGBB} are accepted, the leading {@code #} is optional, and the eight digit
 * form is ARGB - the same order as a Java colour int. An unusable value keeps the documented default and is reported.</p>
 *
 * @param enabled        {@code enabled_hud}; a disabled HUD never draws
 * @param name           {@code hud_name}, used in diagnostics only
 * @param id             the HUD's resource identifier, {@code hud_id}
 * @param width          {@code hud_size.size_by_width}
 * @param height         {@code hud_size.size_by_height}
 * @param paddingX       {@code padding.X_axis}
 * @param paddingY       {@code padding.y_axis}
 * @param inertia        {@code inertia}: the movement-effect strength. While the player turns the camera the whole HUD is
 *                       displaced a few GUI pixels away from the turn and eases back when the camera stops ({@code 0} disables
 *                       the effect, {@code 0.3} is the subtle default, {@code 1.0} is strong); the same value is also the
 *                       delay used when the HUD's own anchor moves, so a document shows one consistent kind of motion
 * @param location       {@code hud_location}
 * @param background     {@code background_texture}, may be {@code null}
 * @param alphaLayer     the effective alpha-layer texture: {@code alpha_layer_texture}, or the
 *                       {@code alpha_overlay.overlay_texture} when the document uses the overlay object, may be {@code null}
 * @param alphaOverlay   the {@code alpha_overlay} block - texture plus its own position and size - or {@code null} when the
 *                       document only declares the older flat {@code alpha_layer_texture} property
 * @param reloading      {@code reloading_text}, never {@code null}
 * @param lowAmmo        {@code low_ammo_text_on_crosshair}, never {@code null}
 * @param ammoCounter    {@code elements.ammo_counter}, never {@code null}
 * @param reserveAmmo    {@code elements.reserve_ammo}, never {@code null}
 * @param fireMode       {@code elements.fireModeText}, never {@code null}
 * @param fireModeLabels {@code fire_mode_labels}: fire-mode name to displayed label, never {@code null}
 * @param sourceName     the document this configuration was read from, for diagnostics
 * @param source         the parsed document, kept so a future editor can round-trip unknown data
 * @param rotation       the optional global {@code rotation} block, or {@code null} for no rotation
 */
public record WeaponHudConfig(
        boolean enabled,
        String name,
        ResourceId id,
        int width,
        int height,
        int paddingX,
        int paddingY,
        double inertia,
        Location location,
        Texture background,
        Texture alphaLayer,
        AlphaOverlay alphaOverlay,
        TextBlock reloading,
        LowAmmo lowAmmo,
        Element ammoCounter,
        Element reserveAmmo,
        Element fireMode,
        Map<String, String> fireModeLabels,
        String sourceName,
        JsonObject source,
        Rotation rotation) {

    /**
     * The form used before {@code rotation} existed: no rotation. Kept so every existing constructor call and
     * content pack keeps compiling and behaving exactly as before.
     */
    public WeaponHudConfig(boolean enabled, String name, ResourceId id, int width, int height, int paddingX,
                           int paddingY, double inertia, Location location, Texture background, Texture alphaLayer,
                           AlphaOverlay alphaOverlay, TextBlock reloading, LowAmmo lowAmmo, Element ammoCounter,
                           Element reserveAmmo, Element fireMode, Map<String, String> fireModeLabels,
                           String sourceName, JsonObject source) {
        this(enabled, name, id, width, height, paddingX, paddingY, inertia, location, background, alphaLayer,
                alphaOverlay, reloading, lowAmmo, ammoCounter, reserveAmmo, fireMode, fireModeLabels, sourceName,
                source, null);
    }

    /** The HUD size a document that omits {@code hud_size} gets, in GUI pixels. */
    public static final int DEFAULT_WIDTH = 123;

    /** The HUD height a document that omits {@code hud_size} gets, in GUI pixels. */
    public static final int DEFAULT_HEIGHT = 50;

    /** The distance from the screen edge a document that omits {@code padding} gets. */
    public static final int DEFAULT_PADDING = 4;

    /** Smallest accepted HUD dimension, so a typo cannot collapse the HUD to nothing. */
    public static final int MIN_DIMENSION = 1;

    /** Largest accepted HUD dimension; a HUD larger than any screen is a mistake, not a layout. */
    public static final int MAX_DIMENSION = 2048;

    /** The label used for a single-shot mode unless the pack renames it. */
    public static final String DEFAULT_SINGLE_LABEL = "SEMI";

    /** The label used for burst fire unless the pack renames it. */
    public static final String DEFAULT_BURST_LABEL = "BURST";

    /** The label used for automatic fire unless the pack renames it. */
    public static final String DEFAULT_AUTO_LABEL = "AUTO";

    /** The reload text a document that omits {@code reloading_text} shows. */
    public static final String DEFAULT_RELOADING_TEXT = "RELOADING...";

    /** The warning a document that omits {@code low_ammo_text_on_crosshair} shows. */
    public static final String DEFAULT_LOW_AMMO_TEXT = "LOW ON AMMO";

    /** The condition a document that omits {@code condition} gets: at or below a quarter of the magazine. */
    public static final double DEFAULT_LOW_AMMO_THRESHOLD = AmmoCondition.CapacityThreshold.DEFAULT_FRACTION;

    /** The white colour every element starts with. */
    public static final int DEFAULT_COLOR = 0xFFFFFFFF;

    /** The colour a document that declares no empty colour uses. */
    public static final int DEFAULT_EMPTY_COLOR = 0xFFFF8A8A;

    /** The {@code transparency} a document that omits it gets: fully opaque. */
    public static final int DEFAULT_TRANSPARENCY = 100;

    /** The most transparent a text element may be drawn: invisible. */
    public static final int MIN_TRANSPARENCY = 0;

    /** The least transparent a text element may be drawn: fully opaque. */
    public static final int MAX_TRANSPARENCY = 100;

    public WeaponHudConfig {
        fireModeLabels = fireModeLabels == null || fireModeLabels.isEmpty()
                ? defaultFireModeLabels() : Map.copyOf(fireModeLabels);
    }

    /** @return the labels every HUD starts with: {@code SEMI}, {@code BURST} and {@code AUTO}. */
    public static Map<String, String> defaultFireModeLabels() {
        return Map.of("single", DEFAULT_SINGLE_LABEL, "burst", DEFAULT_BURST_LABEL, "auto", DEFAULT_AUTO_LABEL);
    }

    /**
     * The transformation modes a HUD or one element may use.
     *
     * <p>The keys are the exact strings written in JSON. {@link #from(String)} returns {@code null} for an unknown
     * value, which lets the parser ignore that rotation instead of silently treating a typo as a different mode.</p>
     */
    public enum RotationType {

        /** Flat screen-space rotation. Only {@code z_axis} is used; X/Y never introduce perspective. */
        TWO_D("2D"),

        /** X/Y tilt with perspective and a Z rotation. The perspective is deliberately gentle. */
        TWO_POINT_FIVE_D("2.5D"),

        /** Full three-axis rotation with perspective. */
        THREE_D("3D");

        private final String key;

        RotationType(String key) {
            this.key = key;
        }

        /** @return the exact JSON value for this mode. */
        public String key() {
            return key;
        }

        /** @return every accepted value, for diagnostics. */
        public static String accepted() {
            return "\"2D\", \"2.5D\" or \"3D\"";
        }

        /** @return the mode after this one, wrapping around; used by the editor's cycle control. */
        public RotationType next() {
            RotationType[] values = values();
            return values[(ordinal() + 1) % values.length];
        }

        /**
         * @param raw the value a document declares, may be {@code null}
         * @return the matching mode, or {@code null} when the value is absent or unknown
         */
        public static RotationType from(String raw) {
            if (raw != null) {
                for (RotationType type : values()) {
                    if (type.key.equals(raw)) {
                        return type;
                    }
                }
            }
            return null;
        }
    }

    /**
     * One rotation block.
     *
     * <p>Angles are in degrees. A missing block is represented by {@code null}, so "no rotation" is distinct from a block
     * that happens to contain zeros. {@code exclude_elements} is only meaningful on the global block; the parser never
     * copies it to an element. Every axis defaults to zero, which is why an old document without this block renders exactly
     * as it did before.</p>
     *
     * @param type            the transformation mode
     * @param xAxis           rotation about X, in degrees
     * @param yAxis           rotation about Y, in degrees
     * @param zAxis           rotation about Z, in degrees
     * @param excludeElements global-only element keys that bypass the global rotation
     */
    public record Rotation(RotationType type, double xAxis, double yAxis, double zAxis,
                           Set<String> excludeElements) {

        /** Largest authored angle accepted; beyond this the serialized number is almost certainly a typo. */
        public static final double MAX_ANGLE = 3600.0;

        public Rotation {
            type = type == null ? RotationType.TWO_D : type;
            xAxis = angle(xAxis);
            yAxis = angle(yAxis);
            zAxis = angle(zAxis);
            excludeElements = excludeElements == null ? Set.of()
                    : Collections.unmodifiableSet(new LinkedHashSet<>(excludeElements));
        }

        private static double angle(double value) {
            return Double.isFinite(value) ? Math.max(-MAX_ANGLE, Math.min(MAX_ANGLE, value)) : 0.0;
        }

        /** @return a 2D zero rotation, used by the editor's reset action. */
        public static Rotation none() {
            return new Rotation(RotationType.TWO_D, 0.0, 0.0, 0.0, Set.of());
        }

        /** @return whether this block cannot change any geometry. */
        public boolean isIdentity() {
            if (type == RotationType.TWO_D) {
                return Math.abs(zAxis) < 1.0E-6;
            }
            return Math.abs(xAxis) < 1.0E-6 && Math.abs(yAxis) < 1.0E-6 && Math.abs(zAxis) < 1.0E-6;
        }

        /** @return whether this block has perspective (2.5D or 3D). */
        public boolean hasPerspective() {
            return type != RotationType.TWO_D;
        }

        /**
         * @param key the JSON key of an element or notification
         * @return whether the key bypasses the global rotation
         */
        public boolean excludes(String key) {
            return key != null && excludeElements.contains(key);
        }

        public Rotation withType(RotationType value) {
            return new Rotation(value, xAxis, yAxis, zAxis, excludeElements);
        }

        public Rotation withXAxis(double value) {
            return new Rotation(type, value, yAxis, zAxis, excludeElements);
        }

        public Rotation withYAxis(double value) {
            return new Rotation(type, xAxis, value, zAxis, excludeElements);
        }

        public Rotation withZAxis(double value) {
            return new Rotation(type, xAxis, yAxis, value, excludeElements);
        }

        public Rotation withExcludeElements(Set<String> value) {
            return new Rotation(type, xAxis, yAxis, zAxis, value);
        }
    }

    /**
     * Applies a document's {@code transparency} to a colour.
     *
     * <p>{@code 100} is fully opaque and leaves the colour untouched - including the alpha the creator already wrote - so a
     * pack that never mentions transparency is drawn exactly as before. Anything below that <em>multiplies</em> the colour's
     * own alpha instead of replacing it: {@code #EDBFFFBF} at {@code 50} keeps its pale green and becomes half as strong. Only
     * the text colours pass through here; the background and alpha-layer textures are drawn separately and are never touched.
     *</p>
     *
     * @param color        the ARGB colour to draw
     * @param transparency the configured {@code transparency}, clamped to {@code 0..100}
     * @return the colour to draw with
     */
    public static int applyTransparency(int color, int transparency) {
        int percent = Math.min(MAX_TRANSPARENCY, Math.max(MIN_TRANSPARENCY, transparency));
        return percent == MAX_TRANSPARENCY ? color : withAlpha(color, alphaOf(color) * percent / 100.0);
    }

    /**
     * Multiplies a colour's alpha by a factor, which is how an animation frame and a document's {@code transparency} stack.
     *
     * @param color   the ARGB colour to draw
     * @param opacity the factor in {@code 0..1}; out-of-range and non-finite values are clamped
     * @return the colour to draw with
     */
    public static int applyOpacity(int color, double opacity) {
        if (!Double.isFinite(opacity)) {
            return color;
        }
        return withAlpha(color, alphaOf(color) * Math.min(1.0, Math.max(0.0, opacity)));
    }

    /**
     * @param color the ARGB colour
     * @return the same colour with its alpha replaced, leaving red, green and blue alone
     */
    public static int withAlpha(int color, double alpha) {
        int value = (int) Math.round(Math.min(255.0, Math.max(0.0, alpha)));
        return (color & 0x00FFFFFF) | value << 24;
    }

    /** @return a colour's alpha channel, {@code 0..255}. */
    public static int alphaOf(int color) {
        return color >>> 24 & 0xFF;
    }

    /**
     * The HUD a weapon uses when neither the weapon nor {@link WeaponHudConfigs} provides one.
     *
     * <p>Deliberately self-contained: it needs no pack file, no texture and no font, so a weapon definition that names no HUD -
     * or names one that cannot be read - still shows the player their ammunition instead of nothing.</p>
     *
     * @return the built-in default configuration, never {@code null}
     */
    public static WeaponHudConfig defaults() {
        return new WeaponHudConfig(true, "default_pack_ui", null, DEFAULT_WIDTH, DEFAULT_HEIGHT, DEFAULT_PADDING,
                DEFAULT_PADDING, 0.0, Location.BOTTOM_RIGHT, null, null, null,
                new TextBlock(DEFAULT_RELOADING_TEXT, Anchor.CENTER, 0.0, 0.0, TextStyle.DEFAULT, true),
                new LowAmmo(new TextBlock(DEFAULT_LOW_AMMO_TEXT, Anchor.CENTER, 0.0, 0.0, TextStyle.DEFAULT, true),
                        AmmoCondition.parse(null, DEFAULT_LOW_AMMO_THRESHOLD).condition(), null),
                Element.ammoCounter(), Element.reserveAmmo(), Element.fireMode(),
                defaultFireModeLabels(), "built-in defaults", new JsonObject());
    }

    /** @return whether this HUD may draw; the global switch is applied separately by the renderer. */
    public boolean visible() {
        return enabled;
    }

    /** Where the HUD rectangle sits on the screen. */
    public enum Location {

        /** Bottom right corner: {@code padding.X_axis} from the right, {@code padding.y_axis} up from the bottom. */
        BOTTOM_RIGHT("bottom_right"),

        /** Bottom left corner: {@code padding.X_axis} from the left, {@code padding.y_axis} up from the bottom. */
        BOTTOM_LEFT("bottom_left"),

        /** Top right corner: {@code padding.X_axis} from the right, {@code padding.y_axis} down from the top. */
        TOP_RIGHT("top_right"),

        /** Top left corner: {@code padding.X_axis} from the left, {@code padding.y_axis} down from the top. */
        TOP_LEFT("top_left");

        private final String key;

        Location(String key) {
            this.key = key;
        }

        /** @return the value a HUD document writes for this location. */
        public String key() {
            return key;
        }

        /**
         * @param raw      the value a document declares, may be {@code null}
         * @param fallback the location to use when the value is unknown
         * @return the matching location, or {@code fallback}
         */
        public static Location from(String raw, Location fallback) {
            if (raw != null) {
                for (Location location : values()) {
                    if (location.key.equals(raw)) {
                        return location;
                    }
                }
            }
            return fallback;
        }

        /** @return every accepted value, in declaration order, for diagnostics. */
        public static String accepted() {
            StringBuilder builder = new StringBuilder();
            for (Location location : values()) {
                if (!builder.isEmpty()) {
                    builder.append(", ");
                }
                builder.append(location.key);
            }
            return builder.toString();
        }
    }

    /** How a text block is aligned at its {@code x} inside the HUD. */
    public enum Anchor {

        /** {@code x} is the left edge of the text. */
        LEFT("left"),

        /** {@code x} is the centre of the text. */
        CENTER("center"),

        /** {@code x} is the right edge of the text. */
        RIGHT("right");

        private final String key;

        Anchor(String key) {
            this.key = key;
        }

        /** @return the value a HUD document writes for this anchor. */
        public String key() {
            return key;
        }

        /**
         * @param raw      the value a document declares, may be {@code null}
         * @param fallback the anchor to use when the value is unknown
         * @return the matching anchor, or {@code fallback}
         */
        public static Anchor from(String raw, Anchor fallback) {
            if (raw != null) {
                for (Anchor anchor : values()) {
                    if (anchor.key.equals(raw)) {
                        return anchor;
                    }
                }
            }
            return fallback;
        }

        /** @return every accepted value, in declaration order, for diagnostics. */
        public static String accepted() {
            StringBuilder builder = new StringBuilder();
            for (Anchor anchor : values()) {
                if (!builder.isEmpty()) {
                    builder.append(", ");
                }
                builder.append(anchor.key);
            }
            return builder.toString();
        }
    }

    /** What aiming down sights does to a notification. */
    public enum AdsMode {

        /** Aiming has no effect: the notification keeps the opacity the document gives it. */
        SHOW("show"),

        /** While aiming the notification fades out until it is completely invisible. */
        HIDE("hide"),

        /** While aiming the notification fades down to its own {@code transparency}. */
        FADE("fade");

        private final String key;

        AdsMode(String key) {
            this.key = key;
        }

        /** @return the value a HUD document writes for this mode. */
        public String key() {
            return key;
        }

        /**
         * @param raw      the value a document declares, may be {@code null}
         * @param fallback the mode to use when the value is unknown
         * @return the matching mode, or {@code fallback}
         */
        public static AdsMode from(String raw, AdsMode fallback) {
            if (raw != null) {
                for (AdsMode mode : values()) {
                    if (mode.key.equals(raw)) {
                        return mode;
                    }
                }
            }
            return fallback;
        }

        /** @return every accepted value, in declaration order, for diagnostics. */
        public static String accepted() {
            StringBuilder builder = new StringBuilder();
            for (AdsMode mode : values()) {
                if (!builder.isEmpty()) {
                    builder.append(", ");
                }
                builder.append(mode.key);
            }
            return builder.toString();
        }
    }

    /**
     * A notification's {@code ads_visibility}: what aiming down sights does to its opacity, and how fast.
     *
     * <p>Optional, like every other property: a document that declares no {@code ads_visibility} gets {@link #SHOW}, which is
     * exactly the behaviour a HUD had before the property existed - aiming never touches a notification unless a pack asks for
     * it. The three modes read as: {@code show} ignores aiming, {@code hide} fades the notification to nothing while aiming, and
     * {@code fade} fades it down to {@code transparency} (25 meaning a quarter opacity).</p>
     *
     * <p>{@code transition_speed} is a <em>duration</em> in seconds - {@code 0.15} means a full transition takes 150 ms in each
     * direction - matching this HUD's other time values; it is not a multiplier and not a frame count.</p>
     *
     * @param mode            what aiming does to the notification
     * @param transparency    the opacity a {@code fade} notification keeps while aiming, {@code 0..100}
     * @param transitionSpeed the seconds a full transition takes, in either direction
     */
    public record AdsVisibility(AdsMode mode, int transparency, double transitionSpeed) {

        /** The opacity a {@code fade} notification keeps while aiming when the document omits {@code transparency}. */
        public static final int DEFAULT_TRANSPARENCY = 25;

        /** The duration a full transition takes when the document omits {@code transition_speed}, in seconds. */
        public static final double DEFAULT_TRANSITION_SECONDS = 0.15;

        /** Shortest accepted transition: shorter than this the change would be a visible jump. */
        public static final double MIN_TRANSITION_SECONDS = 0.01;

        /** Longest accepted transition: beyond this a notification would stay half faded for many seconds. */
        public static final double MAX_TRANSITION_SECONDS = 10.0;

        /** What a document without {@code ads_visibility} gets: aiming changes nothing. */
        public static final AdsVisibility SHOW = new AdsVisibility(AdsMode.SHOW, DEFAULT_TRANSPARENCY,
                DEFAULT_TRANSITION_SECONDS);

        public AdsVisibility {
            mode = mode == null ? AdsMode.SHOW : mode;
            transparency = Math.min(MAX_TRANSPARENCY, Math.max(MIN_TRANSPARENCY, transparency));
            transitionSpeed = Double.isFinite(transitionSpeed)
                    ? Math.min(MAX_TRANSITION_SECONDS, Math.max(MIN_TRANSITION_SECONDS, transitionSpeed))
                    : DEFAULT_TRANSITION_SECONDS;
        }

        /** @return whether aiming changes this notification's opacity at all. */
        public boolean affectsAiming() {
            return mode != AdsMode.SHOW;
        }
    }

    /** The optional animation a notification may play while it is on screen. */
    public enum AnimationType {

        /** No animation: the notification is drawn exactly as configured. */
        NONE("none"),

        /** The notification alternates between {@code maximum_alpha} and {@code minimum_alpha}. */
        BLINKING("blinking"),

        /** Trailing dots are appended and removed while the text itself keeps its opacity. */
        DOTS("dots"),

        /** A smooth fade between the two alphas. */
        PULSE("pulse"),

        /** The notification slides into place once, fading in as it arrives. */
        SLIDE("slide");

        private final String key;

        AnimationType(String key) {
            this.key = key;
        }

        /** @return the value a HUD document writes for this animation. */
        public String key() {
            return key;
        }

        /**
         * @param raw      the value a document declares, may be {@code null}
         * @param fallback the animation to use when the value is unknown
         * @return the matching animation, or {@code fallback}
         */
        public static AnimationType from(String raw, AnimationType fallback) {
            if (raw != null) {
                for (AnimationType type : values()) {
                    if (type.key.equals(raw)) {
                        return type;
                    }
                }
            }
            return fallback;
        }

        /** @return every accepted value, in declaration order, for diagnostics. */
        public static String accepted() {
            StringBuilder builder = new StringBuilder();
            for (AnimationType type : values()) {
                if (!builder.isEmpty()) {
                    builder.append(", ");
                }
                builder.append(type.key);
            }
            return builder.toString();
        }
    }

    /**
     * A notification's optional animation: whether it plays, which one, how fast, and the opacity it may use.
     *
     * <p>Deliberately self-contained: it describes an effect on one notification and reads nothing else, so the two
     * notifications can animate independently and an omitted {@code animation} object means "draw me statically". The
     * arithmetic lives in {@link WeaponHudAnimation}, which is pure and takes elapsed seconds - never a weapon animation's
     * playback position, so the HUD animates whether or not the weapon is doing anything.</p>
     *
     * @param enabled      whether the animation plays at all
     * @param type         which animation to play
     * @param speed        the rate multiplier; {@code 1.0} is the documented pace
     * @param minimumAlpha the lowest opacity the animation may reach, {@code 0..1}
     * @param maximumAlpha the highest opacity the animation may reach, {@code 0..1}
     */
    public record Animation(boolean enabled, AnimationType type, double speed, double minimumAlpha,
                            double maximumAlpha) {

        /** Smallest accepted speed multiplier; below this the effect would be indistinguishable from an animation. */
        public static final double MIN_SPEED = 0.05;

        /** Largest accepted speed multiplier; above this the effect is a flicker, not an animation. */
        public static final double MAX_SPEED = 20.0;

        /** The speed a document that omits {@code speed} gets. */
        public static final double DEFAULT_SPEED = 1.0;

        /** The lowest opacity a document that omits {@code minimum_alpha} gets. */
        public static final double DEFAULT_MINIMUM_ALPHA = 0.25;

        /** The highest opacity a document that omits {@code maximum_alpha} gets. */
        public static final double DEFAULT_MAXIMUM_ALPHA = 1.0;

        /** What a notification with no {@code animation} object, or with {@code enabled: false}, does: nothing. */
        public static final Animation DISABLED = new Animation(false, AnimationType.NONE, DEFAULT_SPEED,
                DEFAULT_MINIMUM_ALPHA, DEFAULT_MAXIMUM_ALPHA);

        public Animation {
            type = type == null ? AnimationType.NONE : type;
            speed = Double.isFinite(speed)
                    ? Math.min(MAX_SPEED, Math.max(MIN_SPEED, speed)) : DEFAULT_SPEED;
            minimumAlpha = alpha(minimumAlpha, DEFAULT_MINIMUM_ALPHA);
            maximumAlpha = alpha(maximumAlpha, DEFAULT_MAXIMUM_ALPHA);
            if (maximumAlpha < minimumAlpha) {
                double swap = maximumAlpha;
                maximumAlpha = minimumAlpha;
                minimumAlpha = swap;
            }
        }

        private static double alpha(double value, double fallback) {
            return Double.isFinite(value) ? Math.min(1.0, Math.max(0.0, value)) : fallback;
        }

        /** @return whether the notification is drawn exactly as configured, with no animation at all. */
        public boolean isStatic() {
            return !enabled || type == AnimationType.NONE;
        }
    }

    /** A texture the HUD draws, kept with the spelling the pack used so diagnostics quote the creator's value. */
    public record Texture(ResourceId id, String authored) {
    }

    /**
     * The {@code alpha_overlay} block: an overlay texture with its own offset and size, independent of the background.
     *
     * <p>The block keeps the creator-facing structure verbatim -
     * <code>{ "overlay_texture", "x", "y", "overlay_size": { "size_by_width", "size_by_height" } }</code> - and is only
     * present when a document actually declares it. A document that uses the older flat {@code alpha_layer_texture}
     * property keeps drawing exactly as before, with the background rectangle as the overlay rectangle.</p>
     *
     * @param texture the {@code overlay_texture}, never {@code null} inside an overlay block
     * @param x       {@code x}: horizontal offset from the HUD rectangle's left edge, in GUI pixels
     * @param y       {@code y}: vertical offset from the HUD rectangle's top edge, in GUI pixels
     * @param width   {@code overlay_size.size_by_width}, in GUI pixels
     * @param height  {@code overlay_size.size_by_height}, in GUI pixels
     */
    public record AlphaOverlay(Texture texture, int x, int y, int width, int height) {

        /** The largest accepted overlay offset; a larger value is a typo, not a layout. */
        public static final int MAX_OFFSET = 4096;

        public AlphaOverlay {
            x = Math.max(-MAX_OFFSET, Math.min(MAX_OFFSET, x));
            y = Math.max(-MAX_OFFSET, Math.min(MAX_OFFSET, y));
            width = Math.max(MIN_DIMENSION, Math.min(MAX_DIMENSION, width));
            height = Math.max(MIN_DIMENSION, Math.min(MAX_DIMENSION, height));
        }
    }

    /**
     * How a custom font's glyph textures are sampled by the HUD renderer.
     *
     * <p>Only a custom font is affected: the game's own font is drawn through Minecraft's native text pipeline and keeps that
     * pipeline's sampling. {@code nearest} keeps pixel art crisp, while {@code linear} smooths a rasterised font when it is drawn
     * larger than its atlas.</p>
     */
    public enum FontFiltering {

        /** Point sampling: every texel keeps a hard edge. */
        NEAREST("nearest"),

        /** Bilinear sampling: glyph texels blend into their neighbours. */
        LINEAR("linear");

        private final String key;

        FontFiltering(String key) {
            this.key = key;
        }

        /** @return the value a HUD document writes for this mode. */
        public String key() {
            return key;
        }

        /** @return every accepted value, for diagnostics. */
        public static String accepted() {
            return "\"" + NEAREST.key + "\" or \"" + LINEAR.key + "\"";
        }

        /**
         * @param raw      the value a document declares, may be {@code null}
         * @param fallback the mode to use when the value is unknown
         * @return the matching mode, or {@code fallback}
         */
        public static FontFiltering from(String raw, FontFiltering fallback) {
            if (raw != null) {
                for (FontFiltering filtering : values()) {
                    if (filtering.key.equals(raw)) {
                        return filtering;
                    }
                }
            }
            return fallback;
        }
    }

    /**
     * The styling a notification shares with the elements: font, weight, border, shadow and the two colours.
     *
     * <p>{@code text_color} is the colour the notification normally draws in; {@code low_ammo_color} is used instead while the
     * HUD's low-ammunition condition holds, which is why the low-ammunition notification - which only appears when that
     * condition holds - draws in it. An omitted {@code low_ammo_color} falls back to {@code text_color}, so a document that
     * only sets one colour behaves exactly as expected.</p>
     *
     * @param font         the font identifier, {@code default} for the game's own font
     * @param border       whether a one-pixel outline is drawn around the text bounds
     * @param dropShadow   whether the text is drawn with its shadow
     * @param italic       whether the text is italic
     * @param bold         whether the text is bold
     * @param boltItalic   whether the auxiliary "bolt" run (today: the {@code \u221E} of an unlimited magazine) is italic;
     *                     reserved for the chamber indicator a later build can add, and documented as having no effect on
     *                     text that has no auxiliary run
     * @param textColor    the normal colour
     * @param lowAmmoColor the colour used while the HUD's low-ammunition condition holds
     * @param filtering    how a custom font's glyph textures are sampled; ignored by the game's own font
     * @param resolutionScale the custom font rasterization multiplier, {@value HudFontRasterization#DEFAULT_RESOLUTION} when omitted
     */
    public record TextStyle(String font, boolean border, boolean dropShadow, boolean italic, boolean bold,
                            boolean boltItalic, int textColor, int lowAmmoColor, FontFiltering filtering,
                            double resolutionScale) {

        /** The font identifier that means "the game's own font". */
        public static final String DEFAULT_FONT = "default";

        /** The filtering a document that names no mode gets. */
        public static final FontFiltering DEFAULT_FILTERING = FontFiltering.NEAREST;

        /** The styling a document that declares none gets: the game font, plain, white, no colours of its own. */
        public static final TextStyle DEFAULT = new TextStyle(DEFAULT_FONT, false, false, false, false, false,
                DEFAULT_COLOR, DEFAULT_COLOR, DEFAULT_FILTERING, HudFontRasterization.DEFAULT_RESOLUTION);

        public TextStyle {
            font = font == null || font.isEmpty() ? DEFAULT_FONT : font;
            filtering = filtering == null ? DEFAULT_FILTERING : filtering;
            resolutionScale = HudFontRasterization.normalizeResolution(resolutionScale);
        }

        /**
         * The form every style used before {@code resolution_scale} existed: the documented default resolution.
         */
        public TextStyle(String font, boolean border, boolean dropShadow, boolean italic, boolean bold,
                         boolean boltItalic, int textColor, int lowAmmoColor, FontFiltering filtering) {
            this(font, border, dropShadow, italic, bold, boltItalic, textColor, lowAmmoColor, filtering,
                    HudFontRasterization.DEFAULT_RESOLUTION);
        }

        /**
         * The form every style used before {@code custom_font.filtering} existed: nearest sampling.
         */
        public TextStyle(String font, boolean border, boolean dropShadow, boolean italic, boolean bold,
                         boolean boltItalic, int textColor, int lowAmmoColor) {
            this(font, border, dropShadow, italic, bold, boltItalic, textColor, lowAmmoColor, DEFAULT_FILTERING);
        }

        /** @return whether this style names a custom font rather than the game's own. */
        public boolean usesCustomFont() {
            return font != null && !font.isEmpty() && !DEFAULT_FONT.equals(font);
        }

        public TextStyle withFont(String value) {
            return new TextStyle(value, border, dropShadow, italic, bold, boltItalic, textColor, lowAmmoColor,
                    filtering, resolutionScale);
        }

        /** @param value the sampling applied to a custom font's glyph textures */
        public TextStyle withFiltering(FontFiltering value) {
            return new TextStyle(font, border, dropShadow, italic, bold, boltItalic, textColor, lowAmmoColor, value,
                    resolutionScale);
        }

        /** @param value the custom font rasterization multiplier */
        public TextStyle withResolutionScale(double value) {
            return new TextStyle(font, border, dropShadow, italic, bold, boltItalic, textColor, lowAmmoColor,
                    filtering, value);
        }

        public TextStyle withBorder(boolean value) {
            return new TextStyle(font, value, dropShadow, italic, bold, boltItalic, textColor, lowAmmoColor,
                    filtering, resolutionScale);
        }

        public TextStyle withDropShadow(boolean value) {
            return new TextStyle(font, border, value, italic, bold, boltItalic, textColor, lowAmmoColor, filtering,
                    resolutionScale);
        }

        public TextStyle withItalic(boolean value) {
            return new TextStyle(font, border, dropShadow, value, bold, boltItalic, textColor, lowAmmoColor,
                    filtering, resolutionScale);
        }

        public TextStyle withBold(boolean value) {
            return new TextStyle(font, border, dropShadow, italic, value, boltItalic, textColor, lowAmmoColor,
                    filtering, resolutionScale);
        }

        public TextStyle withBoltItalic(boolean value) {
            return new TextStyle(font, border, dropShadow, italic, bold, value, textColor, lowAmmoColor, filtering,
                    resolutionScale);
        }

        public TextStyle withTextColor(int value) {
            return new TextStyle(font, border, dropShadow, italic, bold, boltItalic, value, lowAmmoColor, filtering,
                    resolutionScale);
        }

        public TextStyle withLowAmmoColor(int value) {
            return new TextStyle(font, border, dropShadow, italic, bold, boltItalic, textColor, value, filtering,
                    resolutionScale);
        }

        /**
         * @param lowAmmo whether the HUD's low-ammunition condition holds right now
         * @return the colour to draw the text in
         */
        public int color(boolean lowAmmo) {
            return lowAmmo ? lowAmmoColor : textColor;
        }
    }

    /**
     * One line of text with its own anchor, offsets, size, opacity and styling.
     *
     * <p>{@code size} and {@code transparency} belong to the block rather than to its {@link TextStyle} because they are how
     * <em>this</em> notification is presented, exactly as an element carries its own {@code size} and {@code transparency}:
     * two notifications - or two elements - may therefore differ in size and opacity without either affecting the other.</p>
     *
     * @param text         the text to draw
     * @param anchor       the point on the screen {@code x} is measured from: its left edge, its horizontal centre or its right
     *                     edge, all at the screen's vertical centre
     * @param x            the horizontal offset from that screen anchor; positive is right
     * @param y            the vertical offset from the screen's vertical centre; positive is down
     * @param size         the font scale multiplier, {@code 1.0} meaning the font's own size
     * @param transparency {@code 100} for fully opaque, {@code 0} for invisible
     * @param style        the styling to draw it with
     * @param animation    the optional animation, {@link Animation#DISABLED} for a static notification
     * @param adsVisibility what aiming down sights does to the notification, {@link AdsVisibility#SHOW} for no effect
     * @param enabled      whether this block may draw at all
     */
    /** Where a glyph outline sits relative to the glyph it surrounds. */
    public enum StrokePosition {

        /** The stroke grows outwards from the glyph edge. */
        OUTER("outer"),

        /** The stroke grows inwards from the glyph edge. */
        INNER("inner"),

        /** The stroke straddles the glyph edge. */
        CENTERED("centered");

        private final String key;

        StrokePosition(String key) {
            this.key = key;
        }

        /** @return the value a HUD document writes for this position. */
        public String key() {
            return key;
        }

        /**
         * @param raw      the value a document declares, may be {@code null}
         * @param fallback the position to use when the value is unknown
         * @return the matching position, or {@code fallback}
         */
        public static StrokePosition from(String raw, StrokePosition fallback) {
            if (raw != null) {
                for (StrokePosition position : values()) {
                    if (position.key.equals(raw)) {
                        return position;
                    }
                }
            }
            return fallback;
        }

        /** @return the accepted values, for diagnostics. */
        public static String accepted() {
            return "outer, inner, centered";
        }
    }

    /** How the outline's edge is sampled. */
    public enum StrokeQuality {

        /** Integer offsets only: the outline keeps hard, pixel-art edges. */
        CRISP("crisp_edges"),

        /** Half-pixel offsets blended in: the outline edge is softened. */
        SMOOTH("smooth_edges");

        private final String key;

        StrokeQuality(String key) {
            this.key = key;
        }

        /** @return the value a HUD document writes for this quality. */
        public String key() {
            return key;
        }

        /**
         * @param raw      the value a document declares, may be {@code null}
         * @param fallback the quality to use when the value is unknown
         * @return the matching quality, or {@code fallback}
         */
        public static StrokeQuality from(String raw, StrokeQuality fallback) {
            if (raw != null) {
                for (StrokeQuality quality : values()) {
                    if (quality.key.equals(raw)) {
                        return quality;
                    }
                }
            }
            return fallback;
        }

        /** @return the accepted values, for diagnostics. */
        public static String accepted() {
            return "crisp_edges, smooth_edges";
        }
    }

    /**
     * A real glyph outline for one text run, read from {@code text_outline_stroke}.
     *
     * <p>The outline is drawn from the glyphs themselves: the text is rendered in the stroke colour at a ring of
     * sub-pixel offsets and the fill is drawn last, so the stroke follows the letter shapes and never becomes a
     * rectangle around the element. Existing documents that do not declare the block load as {@link #DISABLED}.</p>
     *
     * @param enabled   whether the outline is drawn
     * @param thickness outline thickness in HUD units; it is drawn under the element's scale, so it grows with the text
     * @param opacity   {@code 0..100}
     * @param color     the ARGB colour the outline is drawn in
     * @param position  where the outline sits relative to the glyph edge
     * @param quality   whether the edge keeps hard pixels or is softened
     */
    public record TextOutlineStroke(boolean enabled, double thickness, int opacity, int color,
                                    StrokePosition position, StrokeQuality quality) {

        /** The outline a document that declares none gets: off, and harmless if it were ever drawn. */
        public static final TextOutlineStroke DISABLED = new TextOutlineStroke(false, 2.0, 100, DEFAULT_COLOR,
                StrokePosition.OUTER, StrokeQuality.CRISP);

        /** Thinnest accepted outline; zero means the stroke collapses to nothing. */
        public static final double MIN_THICKNESS = 0.0;

        /** Thickest accepted outline; beyond this the ring stops reading as an outline. */
        public static final double MAX_THICKNESS = 8.0;

        public TextOutlineStroke {
            thickness = Double.isFinite(thickness)
                    ? Math.min(MAX_THICKNESS, Math.max(MIN_THICKNESS, thickness)) : 2.0;
            opacity = Math.min(MAX_TRANSPARENCY, Math.max(MIN_TRANSPARENCY, opacity));
            position = position == null ? StrokePosition.OUTER : position;
            quality = quality == null ? StrokeQuality.CRISP : quality;
        }

        /** @return whether this outline would draw anything at all. */
        public boolean draws() {
            return enabled && thickness > 0.0 && opacity > 0;
        }

        public TextOutlineStroke withEnabled(boolean value) {
            return new TextOutlineStroke(value, thickness, opacity, color, position, quality);
        }

        public TextOutlineStroke withThickness(double value) {
            return new TextOutlineStroke(enabled, value, opacity, color, position, quality);
        }

        public TextOutlineStroke withOpacity(int value) {
            return new TextOutlineStroke(enabled, thickness, value, color, position, quality);
        }

        public TextOutlineStroke withColor(int value) {
            return new TextOutlineStroke(enabled, thickness, opacity, value, position, quality);
        }

        public TextOutlineStroke withPosition(StrokePosition value) {
            return new TextOutlineStroke(enabled, thickness, opacity, color, value, quality);
        }

        public TextOutlineStroke withQuality(StrokeQuality value) {
            return new TextOutlineStroke(enabled, thickness, opacity, color, position, value);
        }
    }


    public record TextBlock(String text, Anchor anchor, double x, double y, double size, int transparency,
                            TextStyle style, Animation animation, AdsVisibility adsVisibility, boolean enabled,
                            TextOutlineStroke outlineStroke, Rotation rotation) {

        /** The form used before {@code rotation} existed: no rotation. */
        public TextBlock(String text, Anchor anchor, double x, double y, double size, int transparency,
                         TextStyle style, Animation animation, AdsVisibility adsVisibility, boolean enabled,
                         TextOutlineStroke outlineStroke) {
            this(text, anchor, x, y, size, transparency, style, animation, adsVisibility, enabled, outlineStroke,
                    null);
        }

        /** The size a block that omits {@code size} is drawn at: the font's own size. */
        public static final double DEFAULT_SIZE = 1.0;

        public TextBlock {
            text = text == null ? "" : text;
            anchor = anchor == null ? Anchor.CENTER : anchor;
            style = style == null ? TextStyle.DEFAULT : style;
            animation = animation == null ? Animation.DISABLED : animation;
            adsVisibility = adsVisibility == null ? AdsVisibility.SHOW : adsVisibility;
            size = Double.isFinite(size) ? Math.min(Element.MAX_SIZE, Math.max(Element.MIN_SIZE, size)) : DEFAULT_SIZE;
            transparency = Math.min(MAX_TRANSPARENCY, Math.max(MIN_TRANSPARENCY, transparency));
            outlineStroke = outlineStroke == null ? TextOutlineStroke.DISABLED : outlineStroke;
        }

        /**
         * The form documents and code used before {@code text_outline_stroke} existed: no outline.
         */
        public TextBlock(String text, Anchor anchor, double x, double y, double size, int transparency,
                         TextStyle style, Animation animation, AdsVisibility adsVisibility, boolean enabled) {
            this(text, anchor, x, y, size, transparency, style, animation, adsVisibility, enabled,
                    TextOutlineStroke.DISABLED);
        }

        /**
         * @param value the new glyph outline
         * @return the same block with a different outline, every other property untouched
         */
        public TextBlock withOutlineStroke(TextOutlineStroke value) {
            return new TextBlock(text, anchor, x, y, size, transparency, style, animation, adsVisibility, enabled,
                    value, rotation);
        }

        /**
         * @param text the new text to draw
         * @return the same block showing different text, every other property untouched
         */
        public TextBlock withText(String text) {
            return new TextBlock(text, anchor, x, y, size, transparency, style, animation, adsVisibility, enabled,
                    outlineStroke, rotation);
        }

        /**
         * @param x the new horizontal offset from the screen anchor
         * @param y the new vertical offset from the screen anchor
         * @return the same block at a new position, every other property untouched
         */
        public TextBlock withPosition(double x, double y) {
            return new TextBlock(text, anchor, x, y, size, transparency, style, animation, adsVisibility, enabled,
                    outlineStroke, rotation);
        }

        /**
         * @param size the new font scale multiplier
         * @return the same block at a new size, every other property untouched
         */
        public TextBlock withSize(double size) {
            return new TextBlock(text, anchor, x, y, size, transparency, style, animation, adsVisibility, enabled,
                    outlineStroke, rotation);
        }

        /**
         * @param enabled whether this block may draw
         * @return the same block with its enable switch replaced, every other property untouched
         */
        public TextBlock withEnabled(boolean enabled) {
            return new TextBlock(text, anchor, x, y, size, transparency, style, animation, adsVisibility, enabled,
                    outlineStroke, rotation);
        }

        /**
         * @param value the new individual rotation, may be {@code null}
         * @return the same block with its rotation replaced, every other property untouched
         */
        public TextBlock withRotation(Rotation value) {
            return new TextBlock(text, anchor, x, y, size, transparency, style, animation, adsVisibility, enabled,
                    outlineStroke, value);
        }

        /**
         * The form used by documents and code that set neither a size, an opacity, an animation nor an ADS behaviour: full
         * size, fully opaque, static, and unaffected by aiming.
         */
        public TextBlock(String text, Anchor anchor, double x, double y, TextStyle style, boolean enabled) {
            this(text, anchor, x, y, DEFAULT_SIZE, DEFAULT_TRANSPARENCY, style, Animation.DISABLED,
                    AdsVisibility.SHOW, enabled);
        }
    }

    /**
     * The low-ammunition warning: its text block plus the condition that shows it.
     *
     * @param text            the notification
     * @param condition       the compiled condition, never {@code null}
     * @param conditionSource the value the document wrote, or {@code null} when it declared none; kept so a diagnostic can
     *                        quote it and a future editor can round-trip it
     */
    public record LowAmmo(TextBlock text, AmmoCondition condition, String conditionSource) {

        /** @return whether the document's condition was usable; an unusable one was reported when the HUD loaded. */
        public boolean conditionIsUsable() {
            return condition != null && condition.isUsable();
        }
    }

    /**
     * One text element.
     *
     * <p>{@code color} is the normal colour, {@code empty_color} is used when the element's count is zero (the ammo counter's
     * empty magazine, the reserve counter's empty pool) and {@code low_ammo_color} when the HUD's low-ammunition condition
     * holds. Empty wins over low: an empty magazine is unambiguous.</p>
     *
     * <p>{@code digitalStyle} draws the value as seven-segment digits ({@link WeaponHudDigitalFont}); a value the style cannot
     * draw - a fire-mode label, for example - falls back to the element's font for the whole run, never half-drawn.</p>
     *
     * @param enabled          whether the element draws at all
     * @param x                horizontal offset inside the HUD rectangle
     * @param y                vertical offset inside the HUD rectangle
     * @param size             font scale multiplier
     * @param transparency     {@code 100} for fully opaque, {@code 0} for invisible
     * @param color            the normal text colour
     * @param emptyColor       the colour used when the element's count is zero
     * @param lowAmmoColor     the colour used while the HUD's low-ammunition condition holds
     * @param font             the font identifier, {@code default} for the game's own font
     * @param border           whether a one-pixel outline is drawn around the text bounds
     * @param dropShadow       whether the text is drawn with its shadow
     * @param italic           whether the text is italic
     * @param bold             whether the text is bold
     * @param boltItalic       whether the auxiliary "bolt" run is italic; see {@link TextStyle#boltItalic()}
     * @param hideOnReloadText whether the element is hidden while the reload notification is visible
     * @param digitalStyle     whether the value is drawn as seven-segment digits
     * @param outlineStroke    the optional glyph outline
     * @param filtering        how a custom font's glyph textures are sampled; ignored by the game's own font
     * @param resolutionScale  the custom font rasterization multiplier, {@value HudFontRasterization#DEFAULT_RESOLUTION} when omitted
     */
    public record Element(boolean enabled, double x, double y, double size, int transparency, int color,
                          int emptyColor, int lowAmmoColor, String font, boolean border, boolean dropShadow,
                          boolean italic, boolean bold, boolean boltItalic, boolean hideOnReloadText,
                          boolean digitalStyle, TextOutlineStroke outlineStroke, FontFiltering filtering,
                          double resolutionScale, Rotation rotation) {

        /** The form used before individual element rotation existed: no rotation. */
        public Element(boolean enabled, double x, double y, double size, int transparency, int color,
                       int emptyColor, int lowAmmoColor, String font, boolean border, boolean dropShadow,
                       boolean italic, boolean bold, boolean boltItalic, boolean hideOnReloadText,
                       boolean digitalStyle, TextOutlineStroke outlineStroke, FontFiltering filtering,
                       double resolutionScale) {
            this(enabled, x, y, size, transparency, color, emptyColor, lowAmmoColor, font, border, dropShadow,
                    italic, bold, boltItalic, hideOnReloadText, digitalStyle, outlineStroke, filtering,
                    resolutionScale, null);
        }

        public Element {
            size = Double.isFinite(size) ? Math.min(MAX_SIZE, Math.max(MIN_SIZE, size)) : 1.0;
            transparency = Math.min(MAX_TRANSPARENCY, Math.max(MIN_TRANSPARENCY, transparency));
            font = font == null || font.isEmpty() ? DEFAULT_FONT : font;
            outlineStroke = outlineStroke == null ? TextOutlineStroke.DISABLED : outlineStroke;
            filtering = filtering == null ? TextStyle.DEFAULT_FILTERING : filtering;
            resolutionScale = HudFontRasterization.normalizeResolution(resolutionScale);
        }

        /**
         * The form every element used before {@code resolution_scale} existed: the documented default resolution.
         */
        public Element(boolean enabled, double x, double y, double size, int transparency, int color, int emptyColor,
                       int lowAmmoColor, String font, boolean border, boolean dropShadow, boolean italic, boolean bold,
                       boolean boltItalic, boolean hideOnReloadText, boolean digitalStyle, TextOutlineStroke outlineStroke,
                       FontFiltering filtering) {
            this(enabled, x, y, size, transparency, color, emptyColor, lowAmmoColor, font, border, dropShadow, italic,
                    bold, boltItalic, hideOnReloadText, digitalStyle, outlineStroke, filtering,
                    HudFontRasterization.DEFAULT_RESOLUTION);
        }

        /**
         * The form every element used before {@code custom_font.filtering} existed: nearest sampling.
         */
        public Element(boolean enabled, double x, double y, double size, int transparency, int color, int emptyColor,
                       int lowAmmoColor, String font, boolean border, boolean dropShadow, boolean italic, boolean bold,
                       boolean boltItalic, boolean hideOnReloadText, boolean digitalStyle, TextOutlineStroke outlineStroke) {
            this(enabled, x, y, size, transparency, color, emptyColor, lowAmmoColor, font, border, dropShadow, italic,
                    bold, boltItalic, hideOnReloadText, digitalStyle, outlineStroke, TextStyle.DEFAULT_FILTERING);
        }

        /**
         * The form every element used before {@code text_outline_stroke} existed: no outline.
         */
        public Element(boolean enabled, double x, double y, double size, int transparency, int color, int emptyColor,
                       int lowAmmoColor, String font, boolean border, boolean dropShadow, boolean italic, boolean bold,
                       boolean boltItalic, boolean hideOnReloadText, boolean digitalStyle) {
            this(enabled, x, y, size, transparency, color, emptyColor, lowAmmoColor, font, border, dropShadow, italic,
                    bold, boltItalic, hideOnReloadText, digitalStyle, TextOutlineStroke.DISABLED);
        }

        /**
         * @param value the new glyph outline
         * @return the same element with a different outline, every other property untouched
         */
        public Element withOutlineStroke(TextOutlineStroke value) {
            return new Element(enabled, x, y, size, transparency, color, emptyColor, lowAmmoColor, font, border,
                    dropShadow, italic, bold, boltItalic, hideOnReloadText, digitalStyle, value, filtering,
                    resolutionScale, rotation);
        }

        /**
         * The form every element had before {@code transparency} existed: fully opaque.
         */
        public Element(boolean enabled, double x, double y, double size, int color, int emptyColor, int lowAmmoColor,
                       String font, boolean border, boolean dropShadow, boolean italic, boolean bold,
                       boolean boltItalic, boolean hideOnReloadText, boolean digitalStyle) {
            this(enabled, x, y, size, DEFAULT_TRANSPARENCY, color, emptyColor, lowAmmoColor, font, border, dropShadow,
                    italic, bold, boltItalic, hideOnReloadText, digitalStyle);
        }

        /** The font identifier that means "the game's own font". */
        public static final String DEFAULT_FONT = TextStyle.DEFAULT_FONT;

        /** Smallest accepted element scale; anything smaller is unreadable, not stylish. */
        public static final double MIN_SIZE = 0.25;

        /** Largest accepted element scale. */
        public static final double MAX_SIZE = 8.0;

        /** @return the ammo counter element a document that omits it gets: digital, bold, white at the HUD's top left. */
        public static Element ammoCounter() {
            return new Element(true, 8.0, 8.0, 1.75, DEFAULT_COLOR, DEFAULT_EMPTY_COLOR, DEFAULT_EMPTY_COLOR,
                    DEFAULT_FONT, false, false, false, true, false, false, true);
        }

        /** @return the reserve element a document that omits it gets. */
        public static Element reserveAmmo() {
            return new Element(true, 64.0, 12.0, 1.0, 0xEDBFFFBF, DEFAULT_EMPTY_COLOR, DEFAULT_EMPTY_COLOR,
                    DEFAULT_FONT, false, false, false, false, false, false, true);
        }

        /** @return the fire-mode element a document that omits it gets (disabled, like the shipped example). */
        public static Element fireMode() {
            return new Element(false, 64.0, 28.0, 1.0, DEFAULT_COLOR, DEFAULT_EMPTY_COLOR, DEFAULT_EMPTY_COLOR,
                    DEFAULT_FONT, false, false, false, false, false, true, false);
        }

        /** @return whether the element uses a custom font rather than the game's own. */
        public boolean usesCustomFont() {
            return font != null && !font.isEmpty() && !DEFAULT_FONT.equals(font);
        }

        /**
         * @param x the new horizontal offset inside the HUD rectangle
         * @param y the new vertical offset inside the HUD rectangle
         * @return the same element at a new position, every other property untouched
         */
        public Element withPosition(double x, double y) {
            return new Element(enabled, x, y, size, transparency, color, emptyColor, lowAmmoColor, font, border,
                    dropShadow, italic, bold, boltItalic, hideOnReloadText, digitalStyle, outlineStroke, filtering,
                    resolutionScale, rotation);
        }

        /**
         * @param size the new font scale multiplier
         @return the same element at a new size, every other property untouched
         */
        public Element withSize(double size) {
            return new Element(enabled, x, y, size, transparency, color, emptyColor, lowAmmoColor, font, border,
                    dropShadow, italic, bold, boltItalic, hideOnReloadText, digitalStyle, outlineStroke, filtering,
                    resolutionScale, rotation);
        }

        /**
         * @param enabled whether this element may draw
         * @return the same element with its enable switch replaced, every other property untouched
         */
        public Element withEnabled(boolean enabled) {
            return new Element(enabled, x, y, size, transparency, color, emptyColor, lowAmmoColor, font, border,
                    dropShadow, italic, bold, boltItalic, hideOnReloadText, digitalStyle, outlineStroke, filtering,
                    resolutionScale, rotation);
        }

        /** @param value whether the element hides while the reload notification is visible */
        public Element withHideOnReloadText(boolean value) {
            return new Element(enabled, x, y, size, transparency, color, emptyColor, lowAmmoColor, font, border,
                    dropShadow, italic, bold, boltItalic, value, digitalStyle, outlineStroke, filtering,
                    resolutionScale, rotation);
        }

        /** @param value whether the value is drawn as seven-segment digits */
        public Element withDigitalStyle(boolean value) {
            return new Element(enabled, x, y, size, transparency, color, emptyColor, lowAmmoColor, font, border,
                    dropShadow, italic, bold, boltItalic, hideOnReloadText, value, outlineStroke, filtering,
                    resolutionScale, rotation);
        }

        /** @param value the colour used when the element's count is zero */
        public Element withEmptyColor(int value) {
            return new Element(enabled, x, y, size, transparency, color, value, lowAmmoColor, font, border,
                    dropShadow, italic, bold, boltItalic, hideOnReloadText, digitalStyle, outlineStroke, filtering,
                    resolutionScale, rotation);
        }

        /** @param value the colour used while the low-ammunition condition holds */
        public Element withLowAmmoColor(int value) {
            return new Element(enabled, x, y, size, transparency, color, emptyColor, value, font, border,
                    dropShadow, italic, bold, boltItalic, hideOnReloadText, digitalStyle, outlineStroke, filtering,
                    resolutionScale, rotation);
        }

        /** @param value the normal text colour */
        public Element withTextColor(int value) {
            return new Element(enabled, x, y, size, transparency, value, emptyColor, lowAmmoColor, font, border,
                    dropShadow, italic, bold, boltItalic, hideOnReloadText, digitalStyle, outlineStroke, filtering,
                    resolutionScale, rotation);
        }

        /** @param value the {@code 0..100} opacity */
        public Element withTransparency(int value) {
            return new Element(enabled, x, y, size, value, color, emptyColor, lowAmmoColor, font, border,
                    dropShadow, italic, bold, boltItalic, hideOnReloadText, digitalStyle, outlineStroke, filtering,
                    resolutionScale, rotation);
        }

        /** @param value the font identifier, {@code default} for the game's own font */
        public Element withFont(String value) {
            return new Element(enabled, x, y, size, transparency, color, emptyColor, lowAmmoColor, value, border,
                    dropShadow, italic, bold, boltItalic, hideOnReloadText, digitalStyle, outlineStroke, filtering,
                    resolutionScale, rotation);
        }

        /** @param value the sampling applied to a custom font's glyph textures */
        public Element withFiltering(FontFiltering value) {
            return new Element(enabled, x, y, size, transparency, color, emptyColor, lowAmmoColor, font, border,
                    dropShadow, italic, bold, boltItalic, hideOnReloadText, digitalStyle, outlineStroke, value,
                    resolutionScale, rotation);
        }

        /** @param value the custom font rasterization multiplier */
        public Element withResolutionScale(double value) {
            return new Element(enabled, x, y, size, transparency, color, emptyColor, lowAmmoColor, font, border,
                    dropShadow, italic, bold, boltItalic, hideOnReloadText, digitalStyle, outlineStroke, filtering,
                    value, rotation);
        }

        /**
         * @param value the new individual rotation, may be {@code null}
         * @return the same element with its rotation replaced, every other property untouched
         */
        public Element withRotation(Rotation value) {
            return new Element(enabled, x, y, size, transparency, color, emptyColor, lowAmmoColor, font, border,
                    dropShadow, italic, bold, boltItalic, hideOnReloadText, digitalStyle, outlineStroke, filtering,
                    resolutionScale, value);
        }

        /**
         * @param empty   whether the element's count is zero
         * @param lowAmmo whether the HUD's low-ammunition condition holds
         * @return the colour this element draws in right now
         */
        public int colorFor(boolean empty, boolean lowAmmo) {
            if (empty) {
                return emptyColor;
            }
            return lowAmmo ? lowAmmoColor : color;
        }
    }
}
