package com.arg_studios.arg_weaponry.attachment.client.gui;

import com.arg_studios.arg_weaponry.config.ArgConfig;
import com.arg_studios.arg_weaponry.config.AttachmentsUiProfile;

/**
 * The attachment screen's display settings, read from and written to the mod's existing configuration.
 *
 * <p>Slider drags and the font toggle update the live values immediately so the interface previews them, but they are
 * not written until {@link #save()}. {@link #reset()} restores the last saved file values, {@link #applyDefaults()}
 * applies the shipped profile, and {@link #exportProfile()} writes the live values as that shipped profile.</p>
 */
public final class AttachmentGuiPreferences {

    /** The smallest scale the slider offers. */
    public static final float MIN_SCALE = (float) ArgConfig.MIN_ATTACHMENTS_UI_SCALE;

    /** The largest scale the slider offers. */
    public static final float MAX_SCALE = (float) ArgConfig.MAX_ATTACHMENTS_UI_SCALE;

    /** The granularity of the scale slider, so a persisted value is a readable number. */
    public static final float SCALE_STEP = 0.05F;

    /** The opacity at which the backdrop is invisible. */
    public static final float MIN_TEXTURE_OPACITY = 0.0F;

    /**
     * The largest opacity the slider offers.
     *
     * <p>The configuration accepts up to full opacity, but a hand-set value that high would drown the interface, so the
     * control stops well before it.</p>
     */
    public static final float MAX_TEXTURE_OPACITY = 0.80F;

    /** The granularity of the opacity slider. */
    public static final float TEXTURE_OPACITY_STEP = 0.02F;

    /**
     * The smallest element opacity the slider offers: one percent.
     *
     * <p>Element opacity is the one opacity setting that spans its whole range. The two material opacities stop at eighty
     * percent because past that the panels or the material stop reading as translucent, which is their whole purpose; the
     * elements have no such floor - a player may want the furniture almost gone and the labels floating - so the control runs
     * from one percent to one hundred.</p>
     */
    public static final float MIN_ELEMENT_OPACITY = 0.01F;

    /** The largest element opacity the slider offers: one hundred percent, the authored artwork. */
    public static final float MAX_ELEMENT_OPACITY = 1.0F;

    /** The element-opacity slider's step: one percent. */
    public static final float ELEMENT_OPACITY_STEP = 0.01F;

    /** The smallest component scale the element slider offers. */
    public static final float MIN_ELEMENT_SCALE = (float) ArgConfig.MIN_ATTACHMENTS_ELEMENT_SCALE;

    /** The largest component scale the element slider offers. */
    public static final float MAX_ELEMENT_SCALE = (float) ArgConfig.MAX_ATTACHMENTS_ELEMENT_SCALE;

    /** The granularity of the element-scale slider. */
    public static final float ELEMENT_SCALE_STEP = 0.05F;

    /** The last values written to {@code config/arg_weaponry.json} (or loaded from it). */
    private static AttachmentsUiProfile.Values saved = AttachmentsUiProfile.Values.fallback();

    /** Whether the live values differ from {@link #saved} and have not been written yet. */
    private static boolean unsaved;

    private AttachmentGuiPreferences() {
    }

    /**
     * Captures the file-backed values as the Reset target. Called when the attachment screen opens.
     */
    public static void beginSession() {
        saved = ArgConfig.attachmentsUiValues();
        unsaved = false;
    }

    /**
     * Drops unsaved slider/font edits, restoring the last saved profile. Called when the attachment screen closes.
     */
    public static void discardUnsaved() {
        if (unsaved) {
            apply(saved, false);
            unsaved = false;
        }
    }

    /** @return whether the live values have not been written since they last changed. */
    public static boolean unsaved() {
        return unsaved;
    }

    /** @return the live interface scale, always inside {@link #MIN_SCALE}-{@link #MAX_SCALE}. */
    public static float scale() {
        return (float) ArgConfig.attachmentsUiScale();
    }

    /** @return the live backdrop opacity, always inside {@code 0}-{@code 1}. */
    public static float textureOpacity() {
        return (float) ArgConfig.attachmentsTextureOpacity();
    }

    /**
     * @return the live opacity of the interface's own surfaces - the panel, the header, the footer and the cards - always
     *         inside {@code 0}-{@code 1}. Independent of {@link #textureOpacity()}, which fades the material behind them.
     */
    public static float backgroundOpacity() {
        return (float) ArgConfig.attachmentsBackgroundOpacity();
    }

    /**
     * @return the live opacity of the interface's own elements - slot and option cards, keycaps, icons, badges, selection
     *         highlights and decorative rules - always inside {@code 0}-{@code 1}
     */
    public static float elementOpacity() {
        return (float) ArgConfig.attachmentsElementOpacity();
    }

    /** @return the live share of the interface cues' authored volume, always inside {@code 0}-{@code 1}. */
    public static float soundVolume() {
        return (float) ArgConfig.attachmentsSoundVolume();
    }

    /** @return the live font mode. */
    public static com.arg_studios.arg_weaponry.attachment.client.gui.font.AttachmentFontMode fontMode() {
        return com.arg_studios.arg_weaponry.attachment.client.gui.font.AttachmentFontMode.current();
    }

    /**
     * @return the live component scale: how large the interface's cards, bars, paddings, icons and text are relative to
     *         the design canvas, always inside {@link #MIN_ELEMENT_SCALE}-{@link #MAX_ELEMENT_SCALE}
     */
    public static float elementScale() {
        return (float) ArgConfig.attachmentsElementScale();
    }

    /**
     * Stores a new scale, keeping the current opacity.
     *
     * @param scale the new scale, clamped by the configuration
     */
    public static void setScale(float scale) {
        apply(new AttachmentsUiProfile.Values(scale, ArgConfig.attachmentsElementScale(),
                ArgConfig.attachmentsTextureOpacity(), ArgConfig.attachmentsBackgroundOpacity(),
                ArgConfig.attachmentsElementOpacity(), ArgConfig.attachmentsFont(),
                ArgConfig.attachmentsSoundVolume()), true);
    }

    /**
     * Stores a new component scale, keeping the global scale and the opacity.
     *
     * @param elementScale the new component scale, clamped by the configuration
     */
    public static void setElementScale(float elementScale) {
        apply(new AttachmentsUiProfile.Values(ArgConfig.attachmentsUiScale(), elementScale,
                ArgConfig.attachmentsTextureOpacity(), ArgConfig.attachmentsBackgroundOpacity(),
                ArgConfig.attachmentsElementOpacity(), ArgConfig.attachmentsFont(),
                ArgConfig.attachmentsSoundVolume()), true);
    }

    /**
     * Stores a new backdrop opacity, keeping the current scale.
     *
     * @param opacity the new opacity, clamped by the configuration
     */
    public static void setTextureOpacity(float opacity) {
        apply(new AttachmentsUiProfile.Values(ArgConfig.attachmentsUiScale(), ArgConfig.attachmentsElementScale(),
                opacity, ArgConfig.attachmentsBackgroundOpacity(), ArgConfig.attachmentsElementOpacity(),
                ArgConfig.attachmentsFont(), ArgConfig.attachmentsSoundVolume()), true);
    }

    /**
     * Stores a new surface opacity, leaving the backdrop texture and every other setting alone.
     *
     * @param opacity the new share, clamped by the configuration
     */
    public static void setBackgroundOpacity(float opacity) {
        apply(new AttachmentsUiProfile.Values(ArgConfig.attachmentsUiScale(), ArgConfig.attachmentsElementScale(),
                ArgConfig.attachmentsTextureOpacity(), opacity, ArgConfig.attachmentsElementOpacity(),
                ArgConfig.attachmentsFont(), ArgConfig.attachmentsSoundVolume()), true);
    }

    /**
     * Stores a new element opacity, leaving the panels, the material and the cue volume alone.
     *
     * @param opacity the new share, clamped by the configuration
     */
    public static void setElementOpacity(float opacity) {
        apply(new AttachmentsUiProfile.Values(ArgConfig.attachmentsUiScale(), ArgConfig.attachmentsElementScale(),
                ArgConfig.attachmentsTextureOpacity(), ArgConfig.attachmentsBackgroundOpacity(), opacity,
                ArgConfig.attachmentsFont(), ArgConfig.attachmentsSoundVolume()), true);
    }

    /**
     * Stores a new cue-volume share, leaving Minecraft's own sound volume untouched.
     *
     * @param volume the new share, clamped by the configuration
     */
    public static void setSoundVolume(float volume) {
        apply(new AttachmentsUiProfile.Values(ArgConfig.attachmentsUiScale(), ArgConfig.attachmentsElementScale(),
                ArgConfig.attachmentsTextureOpacity(), ArgConfig.attachmentsBackgroundOpacity(),
                ArgConfig.attachmentsElementOpacity(), ArgConfig.attachmentsFont(), volume), true);
    }

    /**
     * Stores a new font mode; the screen re-resolves its font on the next frame.
     *
     * @param mode the new mode
     */
    public static void setFontMode(com.arg_studios.arg_weaponry.attachment.client.gui.font.AttachmentFontMode mode) {
        apply(new AttachmentsUiProfile.Values(ArgConfig.attachmentsUiScale(), ArgConfig.attachmentsElementScale(),
                ArgConfig.attachmentsTextureOpacity(), ArgConfig.attachmentsBackgroundOpacity(),
                ArgConfig.attachmentsElementOpacity(),
                mode == null ? ArgConfig.DEFAULT_ATTACHMENTS_FONT : mode.id(),
                ArgConfig.attachmentsSoundVolume()), true);
    }

    /**
     * Writes the live values to {@code config/arg_weaponry.json} so they survive a restart.
     */
    public static void save() {
        ArgConfig.persistCurrent();
        saved = ArgConfig.attachmentsUiValues();
        unsaved = false;
    }

    /**
     * Restores the last saved values, dropping any slider or font edits that have not been saved.
     */
    public static void reset() {
        apply(saved, false);
        unsaved = false;
    }

    /**
     * Applies the shipped display profile. The change is live immediately and stays unsaved until {@link #save()}.
     */
    public static void applyDefaults() {
        apply(AttachmentsUiProfile.shipped(), true);
    }

    /**
     * Exports the live values as the mod's shipped default profile.
     *
     * @return the file that was written (the repository resource in a Gradle run, otherwise a config copy)
     */
    public static java.nio.file.Path exportProfile() {
        return AttachmentsUiProfile.export(ArgConfig.attachmentsUiValues());
    }

    private static void apply(AttachmentsUiProfile.Values values, boolean markUnsaved) {
        AttachmentsUiProfile.Values snapshot = values == null ? AttachmentsUiProfile.Values.fallback() : values;
        ArgConfig.applyAttachmentsUi(snapshot.scale(), snapshot.elementScale(), snapshot.textureOpacity(),
                snapshot.backgroundOpacity(), snapshot.elementOpacity(), snapshot.font(), snapshot.soundVolume());
        unsaved = markUnsaved;
    }
}
