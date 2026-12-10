package com.arg_studios.arg_weaponry.weapon.aiming;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.arg_studios.arg_weaponry.weapon.animation.BedrockAnimation;
import com.arg_studios.arg_weaponry.weapon.animation.GlobalAdsOffsetLayer;
import com.arg_studios.arg_weaponry.weapon.animation.LoopMode;
import com.arg_studios.arg_weaponry.weapon.animation.SampledBone;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The global ADS offset layer: resolution by name, weight, and the reference-relative composition with local keyframes.
 */
class GlobalAdsOffsetLayerTest {

    private static final String GLOBAL = "anim.model.all_ads_offset";

    private static WeaponDefinition.AdsConstraint config(double modifier) {
        return new WeaponDefinition.AdsConstraint(true, true, 0.5, modifier);
    }

    @Test
    void theClipIsDetectedBySuffixAndTheMissingModifierDefaultsToOne() {
        Map<String, BedrockAnimation> clips = new LinkedHashMap<>();
        clips.put(GLOBAL, new BedrockAnimation(GLOBAL, 1.0, LoopMode.LOOP, Map.of()));
        assertNotNull(GlobalAdsOffsetLayer.resolve(
                new com.arg_studios.arg_weaponry.weapon.animation.AnimationFile(
                        new com.arg_studios.arg_weaponry.weapon.ResourceId("arg_pack", "test"), "1.8.0", clips)));
        assertEquals(1.0, config(WeaponDefinition.AdsConstraint.DEFAULT_ALL_ADS_OFFSET_MODIFIER)
                .allAdsOffsetModifier(), 1.0E-9, "the default contribution is the authored offset in full");
    }

    @Test
    void theModifierScalesOnlyTheGlobalContribution() {
        assertEquals(0.0F, GlobalAdsOffsetLayer.weight(config(0.5), 0.0), 1.0E-9F);
        assertEquals(0.5F, GlobalAdsOffsetLayer.weight(config(0.5), 1.0), 1.0E-6F);
        assertEquals(1.0F, GlobalAdsOffsetLayer.weight(config(1.0), 1.0), 1.0E-6F);
        assertEquals(1.5F, GlobalAdsOffsetLayer.weight(config(1.5), 1.0), 1.0E-6F, "above one is supported");
        assertEquals(0.25F, GlobalAdsOffsetLayer.weight(config(0.5), 0.5), 1.0E-6F, "the eased ADS progress applies");
    }

    @Test
    void aPoseWithNoAdsOffsetBoneAndNoClipIsReturnedUntouched() {
        WeaponPose pose = new WeaponPose("anim.model.idle", 0.0,
                Map.of("base", new SampledBone("base", new Vec3(1.0F, 2.0F, 3.0F), null, null)), List.of());
        GlobalAdsOffsetLayer.reset();
        assertSame(pose, GlobalAdsOffsetLayer.apply(pose, config(1.0), 1.0, 0.0F),
                "without a bound clip nothing is composed");
        assertNull(GlobalAdsOffsetLayer.clip());
        assertTrue(GlobalAdsOffsetLayer.resolve(null) == null, "no document means no clip");
    }
}
