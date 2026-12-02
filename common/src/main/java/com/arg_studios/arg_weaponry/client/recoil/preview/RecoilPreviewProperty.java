package com.arg_studios.arg_weaponry.client.recoil.preview;

import com.arg_studios.arg_weaponry.client.recoil.RecoilProfile;

import java.util.Locale;
import java.util.function.ToDoubleFunction;

/**
 * The six authored {@code sustained_firing_recoil} properties, as the previewer edits them.
 *
 * <p>The property names are the JSON keys of the existing schema, including the snake_case multipliers. Every write goes
 * through {@link RecoilProfile.Sustained}'s canonical constructor, so this enum cannot invent a range, a default or a
 * clamping rule: it only names the value and its practical slider bounds. The schema constants remain the authority, and
 * a value typed outside a slider's bounds is still accepted up to the record's own limit.</p>
 */
public enum RecoilPreviewProperty {

    /** {@code sustained_recoil_global_strength}: the per-weapon base strength, in {@code [0, 1]}. */
    GLOBAL_STRENGTH("sustained_recoil_global_strength", "Global strength", 0.0, 1.0, 0.01,
            RecoilProfile.Sustained::sustainedRecoilGlobalStrength,
            (config, value) -> new RecoilProfile.Sustained(config.positionZIncrement(), config.positionZCap(),
                    config.positionYIncrement(), config.pitchIncrement(), config.aimingModifier(), value)),

    /** {@code positionZCap}: the ceiling of the backward displacement, in blocks. */
    POSITION_Z_CAP("positionZCap", "Backward cap (blk)", 0.0, 1.0, 0.001,
            RecoilProfile.Sustained::positionZCap,
            (config, value) -> new RecoilProfile.Sustained(config.positionZIncrement(), value,
                    config.positionYIncrement(), config.pitchIncrement(), config.aimingModifier(),
                    config.sustainedRecoilGlobalStrength())),

    /** {@code positionZIncrement}: backward displacement per accepted shot, in blocks. */
    POSITION_Z_INCREMENT("positionZIncrement", "Backward/shot (blk)", 0.0, 1.0, 0.001,
            RecoilProfile.Sustained::positionZIncrement,
            (config, value) -> new RecoilProfile.Sustained(value, config.positionZCap(),
                    config.positionYIncrement(), config.pitchIncrement(), config.aimingModifier(),
                    config.sustainedRecoilGlobalStrength())),

    /** {@code pitchIncrement}: the signed quaternion X component per accepted shot. */
    PITCH_INCREMENT("pitchIncrement", "Pitch/shot (quat)", -1.0, 1.0, 0.001,
            RecoilProfile.Sustained::pitchIncrement,
            (config, value) -> new RecoilProfile.Sustained(config.positionZIncrement(), config.positionZCap(),
                    config.positionYIncrement(), value, config.aimingModifier(),
                    config.sustainedRecoilGlobalStrength())),

    /** {@code positionYIncrement}: vertical displacement per accepted shot, in model units. */
    POSITION_Y_INCREMENT("positionYIncrement", "Vertical/shot (u)", -16.0, 16.0, 0.01,
            RecoilProfile.Sustained::positionYIncrement,
            (config, value) -> new RecoilProfile.Sustained(config.positionZIncrement(), config.positionZCap(),
                    value, config.pitchIncrement(), config.aimingModifier(),
                    config.sustainedRecoilGlobalStrength())),

    /** {@code aiming_modifier}: the multiplier applied at full ADS, in {@code [0, 1]}. */
    AIMING_MODIFIER("aiming_modifier", "ADS modifier", 0.0, 1.0, 0.01,
            RecoilProfile.Sustained::aimingModifier,
            (config, value) -> new RecoilProfile.Sustained(config.positionZIncrement(), config.positionZCap(),
                    config.positionYIncrement(), config.pitchIncrement(), value,
                    config.sustainedRecoilGlobalStrength()));

    private final String jsonName;
    private final String label;
    private final double minimum;
    private final double maximum;
    private final double sliderStep;
    private final ToDoubleFunction<RecoilProfile.Sustained> reader;
    private final Writer writer;

    /** Copies a sustained block with exactly one channel replaced. */
    @FunctionalInterface
    private interface Writer {
        RecoilProfile.Sustained apply(RecoilProfile.Sustained config, double value);
    }

    RecoilPreviewProperty(String jsonName, String label, double minimum, double maximum, double sliderStep,
                          ToDoubleFunction<RecoilProfile.Sustained> reader, Writer writer) {
        this.jsonName = jsonName;
        this.label = label;
        this.minimum = minimum;
        this.maximum = maximum;
        this.sliderStep = sliderStep;
        this.reader = reader;
        this.writer = writer;
    }

    /** @return the exact schema key, used by the export document. */
    public String jsonName() {
        return jsonName;
    }

    /** @return the short label shown in the previewer. */
    public String label() {
        return label;
    }

    /** @return the lowest value the slider offers. */
    public double minimum() {
        return minimum;
    }

    /** @return the highest value the slider offers. */
    public double maximum() {
        return maximum;
    }

    /** @return the smallest change one slider pixel column represents. */
    public double sliderStep() {
        return sliderStep;
    }

    /**
     * Reads this property from a resolved sustained block.
     *
     * @param config the block to read
     * @return the authored value
     */
    public double read(RecoilProfile.Sustained config) {
        return reader.applyAsDouble(config == null ? RecoilProfile.Sustained.NONE : config);
    }

    /**
     * Writes this property into a copy of the block.
     *
     * <p>The copy is built through {@link RecoilProfile.Sustained}'s canonical constructor, which clamps every channel
     * with the same rules gameplay uses. The other five values are preserved exactly.</p>
     *
     * @param config the block to copy
     * @param value  the requested value
     * @return the sanitised block
     */
    public RecoilProfile.Sustained write(RecoilProfile.Sustained config, double value) {
        return writer.apply(config == null ? RecoilProfile.Sustained.NONE : config, value);
    }

    /**
     * @param value a requested value
     * @return the value clamped to this slider's bounds, used only for positioning the handle
     */
    public double clampToSlider(double value) {
        double finite = Double.isFinite(value) ? value : minimum;
        return Math.max(minimum, Math.min(maximum, finite));
    }

    /**
     * @param value a requested value
     * @return the value quantised to this slider's step, still inside the slider bounds
     */
    public double quantise(double value) {
        double clamped = clampToSlider(value);
        double steps = Math.rint((clamped - minimum) / sliderStep);
        double quantised = minimum + steps * sliderStep;
        return Math.max(minimum, Math.min(maximum, quantised));
    }

    /**
     * @param value a value
     * @return a stable, locale-independent representation with four decimals
     */
    public String format(double value) {
        return String.format(Locale.ROOT, "%.4f", Double.isFinite(value) ? value : 0.0);
    }
}
