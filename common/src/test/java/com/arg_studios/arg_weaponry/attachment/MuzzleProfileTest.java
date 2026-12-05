package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.definition.feature.MuzzleFeature;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.muzzle.MuzzleProfile;
import com.arg_studios.arg_weaponry.attachment.muzzle.MuzzleProfiles;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

/**
 * The effective muzzle profile: how installed features fold, and what a fitted (or removed) device does to a weapon.
 *
 * <p>The point of these cases is that the weapon definition is never touched: a profile is a value computed from the
 * installed tree, so the next shot after a removal reads the neutral profile again.</p>
 */
class MuzzleProfileTest {

    private static final JsonObject SUPPRESSOR = parse("""
            {"feature_type": "muzzles", "suppressor": true, "show_muzzle_flash": false,
             "use_suppressor_sound": true, "tracers": {"visible": false},
             "modifiers": {"damage_multiplier": 0.92, "recoil_multiplier": 0.9,
                           "spread_multiplier": 1.2, "range_multiplier": 0.95}}
            """);

    @Test
    void nothingFittedLeavesEveryValueAlone() {
        MuzzleProfile profile = MuzzleProfile.of(List.of());

        assertEquals(MuzzleProfile.NONE, profile);
        assertTrue(profile.isNeutral());
        assertEquals(25.0, profile.damage(25.0), 0.0);
        assertTrue(profile.showMuzzleFlash());
        assertTrue(profile.tracersVisible());
        assertFalse(profile.suppressesFlash());
        assertFalse(profile.hidesTracers());
        assertFalse(profile.prefersSuppressedSound());
    }

    @Test
    void aSuppressorAppliesEachValueExactlyOnce() {
        MuzzleProfile profile = MuzzleProfile.of(feature(SUPPRESSOR));

        assertTrue(profile.silenced());
        assertTrue(profile.prefersSuppressedSound());
        assertTrue(profile.suppressesFlash());
        assertTrue(profile.hidesTracers());
        assertEquals(23.0, profile.damage(25.0), 1.0E-9, "25 x 0.92");
        assertEquals(0.9, profile.recoil(1.0), 1.0E-9);
        assertEquals(1.2, profile.spread(1.0), 1.0E-9);
        assertEquals(0.95, profile.range(1.0), 1.0E-9);
        assertFalse(profile.isNeutral());
    }

    @Test
    void twoDevicesMultiplyAndCombineTheirFlags() {
        MuzzleProfile first = MuzzleProfile.of(feature(SUPPRESSOR));
        MuzzleProfile both = first.combinedWith(feature(parse("""
                {"feature_type": "muzzles", "show_muzzle_flash": true, "tracers": {"visible": true},
                 "modifiers": {"damage_multiplier": 0.5}}
                """)));

        assertEquals(0.92 * 0.5, both.damageMultiplier(), 1.0E-9, "each device contributes once");
        assertTrue(both.suppressesFlash(), "one device hiding the flash is enough");
        assertTrue(both.hidesTracers(), "one device hiding tracers is enough");
    }

    @Test
    void aDeviceThatClaimsFlashBonesOwnsThemOnTheProfile() {
        MuzzleProfile profile = MuzzleProfile.of(feature(parse("""
                {"feature_type": "muzzles", "use_muzzle_flash_bone": "muzzle_flash",
                 "bones": ["muzzle_flash_2"]}
                """)));

        assertTrue(profile.overridesFlashBones());
        assertEquals(List.of("muzzle_flash", "muzzle_flash_2"), profile.muzzleFlashBones());
        assertFalse(MuzzleProfile.NONE.overridesFlashBones(), "a weapon with no device keeps its own bones");
    }

    @Test
    void theSuppressedSoundPreferenceIsPairedPerDevice() {
        // A silencer that does not ask for a silenced sound, plus a brake that does: still no silenced sound, because no
        // single device is both. Folding the two flags separately used to make this configuration "suppressed".
        MuzzleProfile mixed = MuzzleProfile.of(feature(parse("""
                {"feature_type": "muzzles", "suppressor": true, "use_suppressor_sound": false}
                """))).combinedWith(feature(parse("""
                {"feature_type": "muzzles", "suppressor": false, "use_suppressor_sound": true}
                """)));

        assertTrue(mixed.silenced(), "the silencer still silences");
        assertFalse(mixed.prefersSuppressedSound(), "but no device asked for a silenced sound of its own");

        MuzzleProfile real = MuzzleProfile.of(feature(parse("""
                {"feature_type": "muzzles", "suppressor": true, "use_suppressor_sound": true}
                """)));
        assertTrue(real.prefersSuppressedSound(), "one device that is both is enough");
    }

    private static MuzzleFeature feature(JsonObject json) {
        return MuzzleFeature.parse(json, new com.arg_studios.arg_weaponry.attachment.definition.feature.FeatureContext(
                "arg_pack", "attachment.json", "$"), new ValidationReport());
    }

    private static JsonObject parse(String json) {
        try {
            return JsoncReader.parse(json).getAsJsonObject();
        } catch (JsoncReader.JsoncException e) {
            throw new AssertionError("the test document is not valid JSON: " + e.getMessage(), e);
        }
    }
}
