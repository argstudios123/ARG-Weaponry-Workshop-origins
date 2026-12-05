package com.arg_studios.arg_weaponry.attachment.muzzle;

import com.arg_studios.arg_weaponry.attachment.definition.feature.MuzzleFeature;

import java.util.List;

/**
 * The <em>effective</em> muzzle behaviour of one weapon: what its weapon definition says, modified by whatever muzzle
 * device is fitted to it.
 *
 * <h2>Why a separate value</h2>
 * <p>The weapon definition is content and is never touched: a suppressor multiplies a shot, it does not rewrite the gun.
 * This record is computed once per shot from the installed attachments (see {@link MuzzleProfiles}) and read once by each
 * consumer - the firing service for damage, range, spread and tracers, the client for recoil, the muzzle flash and the
 * sound. Every multiplier is therefore applied exactly once per shot, and removing the attachment makes the next shot read
 * {@link #NONE} again, with nothing to undo and no state to clean up.</p>
 *
 * <h2>Folding</h2>
 * <p>{@link #of(List)} folds every installed {@code muzzles} feature: the boolean flags combine defensively - a device that
 * silences silences, a device that hides the flash hides it, a device that hides tracers hides them - and the multipliers
 * multiply, so two devices each apply their own value once. In practice there is one muzzle slot and therefore one
 * feature.</p>
 *
 * <h2>One flag is deliberately not an OR of two ORs</h2>
 * <p>{@code use_suppressor_sound} only means anything <em>on a device that is itself a suppressor</em>. Folding "any device
 * silences" and "any device asks for a suppressed sound" separately would let a device that is not a suppressor inherit the
 * request of a different device - the exact defect that made a weapon play its suppressed shot with a plain muzzle brake
 * fitted. The preference is therefore folded per device, as {@code suppressor && use_suppressor_sound}, into one
 * {@link #prefersSuppressedSound()} value.</p>
 *
 * <p>Pure: no Minecraft type, so the folding and the limits are asserted headlessly.</p>
 *
 * @param suppressor           whether the weapon is silenced
 * @param showMuzzleFlash      whether the weapon's own muzzle flash is still drawn
 * @param prefersSuppressedSound whether a suppressed firing sound should be preferred, i.e. a fitted device that is both a
 *                             suppressor and asks for it
 * @param tracersVisible       whether tracers are still spawned
 * @param damageMultiplier     the factor applied to the weapon's damage
 * @param recoilMultiplier     the factor applied to the weapon's recoil
 * @param spreadMultiplier     the factor applied to the weapon's spread
 * @param rangeMultiplier      the factor applied to the weapon's range
 * @param muzzleFlashBones     the attachment bones that carry the flash instead of the weapon's own, in declared order; empty
 *                             when no fitted device claims one
 */
public record MuzzleProfile(boolean suppressor, boolean showMuzzleFlash, boolean prefersSuppressedSound,
                            boolean tracersVisible, double damageMultiplier, double recoilMultiplier,
                            double spreadMultiplier, double rangeMultiplier, List<String> muzzleFlashBones) {

    /** The profile of a weapon with no muzzle device: every value is the weapon's own. */
    public static final MuzzleProfile NONE = new MuzzleProfile(false, true, false, true,
            MuzzleFeature.DEFAULT_MULTIPLIER, MuzzleFeature.DEFAULT_MULTIPLIER, MuzzleFeature.DEFAULT_MULTIPLIER,
            MuzzleFeature.DEFAULT_MULTIPLIER, List.of());

    public MuzzleProfile {
        damageMultiplier = factor(damageMultiplier);
        recoilMultiplier = factor(recoilMultiplier);
        spreadMultiplier = factor(spreadMultiplier);
        rangeMultiplier = factor(rangeMultiplier);
        muzzleFlashBones = muzzleFlashBones == null ? List.of() : List.copyOf(muzzleFlashBones);
    }

    /**
     * Folds every installed muzzle feature into one effective profile.
     *
     * @param features the {@code muzzles} features of the installed attachments, may be {@code null} or empty
     * @return the profile; {@link #NONE} when nothing is fitted
     */
    public static MuzzleProfile of(List<MuzzleFeature> features) {
        if (features == null || features.isEmpty()) {
            return NONE;
        }
        MuzzleProfile profile = NONE;
        for (MuzzleFeature feature : features) {
            profile = profile.combinedWith(feature);
        }
        return profile;
    }

    /**
     * @param feature the muzzle feature of an installed attachment, may be {@code null}
     * @return the profile of that single device; {@link #NONE} for a missing feature
     */
    public static MuzzleProfile of(MuzzleFeature feature) {
        return feature == null ? NONE : NONE.combinedWith(feature);
    }

    /**
     * @param feature one more device
     * @return this profile with that device applied once
     */
    public MuzzleProfile combinedWith(MuzzleFeature feature) {
        if (feature == null) {
            return this;
        }
        return new MuzzleProfile(
                suppressor || feature.suppressor(),
                showMuzzleFlash && feature.showMuzzleFlash(),
                // Per device, never across devices: a brake asking for a silenced sound is not a suppressor.
                prefersSuppressedSound || (feature.suppressor() && feature.useSuppressorSound()),
                tracersVisible && feature.tracersVisible(),
                damageMultiplier * feature.damageMultiplier(),
                recoilMultiplier * feature.recoilMultiplier(),
                spreadMultiplier * feature.spreadMultiplier(),
                rangeMultiplier * feature.rangeMultiplier(),
                // An override is a claim on the weapon's flash, so the first device that claims one owns it.
                muzzleFlashBones.isEmpty() ? feature.muzzleFlashBones() : muzzleFlashBones);
    }

    /** @return whether the weapon is silenced. */
    public boolean silenced() {
        return suppressor;
    }

    /** @return whether the muzzle flash must be skipped for this shot. */
    public boolean suppressesFlash() {
        return !showMuzzleFlash;
    }

    /** @return whether tracers must be skipped for this shot. */
    public boolean hidesTracers() {
        return !tracersVisible;
    }

    /** @return whether a fitted attachment bone carries this weapon's muzzle flash instead of the weapon's own. */
    public boolean overridesFlashBones() {
        return !muzzleFlashBones.isEmpty();
    }

    /** @return whether no statistic is modified. */
    public boolean isNeutral() {
        return damageMultiplier == MuzzleFeature.DEFAULT_MULTIPLIER
                && recoilMultiplier == MuzzleFeature.DEFAULT_MULTIPLIER
                && spreadMultiplier == MuzzleFeature.DEFAULT_MULTIPLIER
                && rangeMultiplier == MuzzleFeature.DEFAULT_MULTIPLIER;
    }

    /**
     * @param damage the weapon's own damage
     * @return the damage of one shot with this profile applied
     */
    public double damage(double damage) {
        return scale(damage, damageMultiplier);
    }

    /**
     * @param range the weapon's own range in blocks
     * @return the range of one shot with this profile applied
     */
    public double range(double range) {
        return scale(range, rangeMultiplier);
    }

    /**
     * @param spread the weapon's own spread in degrees
     * @return the spread of one shot with this profile applied
     */
    public double spread(double spread) {
        return scale(spread, spreadMultiplier);
    }

    /**
     * @param recoil the weapon's own recoil
     * @return the recoil of one shot with this profile applied
     */
    public double recoil(double recoil) {
        return scale(recoil, recoilMultiplier);
    }

    private static double scale(double value, double multiplier) {
        return Double.isFinite(value) ? value * multiplier : value;
    }

    private static double factor(double value) {
        if (!Double.isFinite(value) || value <= 0.0) {
            return MuzzleFeature.DEFAULT_MULTIPLIER;
        }
        return Math.max(MuzzleFeature.MIN_MULTIPLIER, Math.min(MuzzleFeature.MAX_MULTIPLIER, value));
    }
}
