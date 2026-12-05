package com.arg_studios.arg_weaponry.weapon.effects;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.pack.ContentPack;

import java.util.List;

/**
 * The live environmental-effects configuration.
 *
 * <p>Loaded once during {@code ArgWeaponry.init()} from the discovered content packs, and replaced by {@code reload} when
 * the client resource reload path runs. The field is {@code volatile} so the server thread can read the current instance
 * without locking while a reload installs a new one.</p>
 *
 * <p>This holder only owns data. It never decides whether an effect is allowed: the global master switch lives in
 * {@code ArgConfig} and is checked by the service before this configuration is even consulted.</p>
 */
public final class EnvironmentalEffects {

    private static volatile EnvironmentalEffectsData current = EnvironmentalEffectsData.defaults();

    private EnvironmentalEffects() {
    }

    /**
     * Loads the configuration from the content packs and installs it.
     *
     * @param packs  the discovered packs
     * @param report the report to collect diagnostics in
     */
    public static void load(List<ContentPack> packs, ValidationReport report) {
        current = EnvironmentalEffectLoader.load(packs, report);
        EnvironmentalEffectsData data = current;
        ImpactEffectSet block = data.blockEffects().effects();
        Constants.LOG.info("[ARG] Environmental effects: block={} (debris='{}', impact='{}', surface={}, block={}, "
                        + "tag={}), water={} (splash='{}', bubble='{}'), lava={} (splash='{}')",
                data.blockEffects().enabled(),
                block.blockDebris().particle(), block.defaultImpact().particle(),
                block.surfaceOverrides().size(), block.blockOverrides().size(), block.tagOverrides().size(),
                data.water().enabled(), data.water().surfaceImpact().splash().particle(),
                data.water().underwaterTrail().bubble().particle(),
                data.lava().enabled(), data.lava().surfaceImpact().splash().particle());
    }

    /** @return the live configuration, never {@code null}. */
    public static EnvironmentalEffectsData current() {
        return current;
    }

    /**
     * Replaces the live configuration; used by the reload path and by tests.
     *
     * @param data the new configuration; {@code null} restores the documented defaults
     */
    public static void set(EnvironmentalEffectsData data) {
        current = data == null ? EnvironmentalEffectsData.defaults() : data;
    }
}
