package com.arg_studios.arg_weaponry.weapon.grip;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.definition.feature.FeatureContext;
import com.arg_studios.arg_weaponry.attachment.definition.feature.GripPoseFeature;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.arg_studios.arg_weaponry.weapon.WeaponType;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

/** The {@code grip_pose} feature, the weapon overrides and the blend ramp. */
class GripPoseTest {

    @Test
    void theAttachmentsFeatureParsesWithItsDefaults() {
        GripPoseFeature parsed = GripPoseFeature.parse(json("""
                {"feature_type": "grip_pose", "mode": "ik", "hand_target_bone": "hand_grip",
                 "blend_in": 0.3, "blend_out": 0.15}
                """), context(), new ValidationReport());
        assertNotNull(parsed);
        assertEquals("hand_grip", parsed.handTargetBone());
        assertEquals(0.3, parsed.blendInSeconds(), 1.0E-9);
        assertEquals(0.15, parsed.blendOutSeconds(), 1.0E-9);

        GripPoseFeature bare = GripPoseFeature.parse(json("{\"feature_type\": \"grip_pose\"}"), context(),
                new ValidationReport());
        assertEquals(GripPoseFeature.DEFAULT_BONE, bare.handTargetBone(), "the documented locator");
        assertEquals(GripPoseFeature.DEFAULT_BLEND, bare.blendInSeconds(), 1.0E-9);
        assertNull(GripPoseFeature.parse(json("{\"feature_type\": \"grip_pose\", \"mode\": \"magic\"}"), context(),
                new ValidationReport()), "an unknown mode places no hand instead of guessing");
    }

    @Test
    void theWeaponOverridesAreMatchedAgainstInstalledGroups() {
        GripPoseOverrides overrides = GripPoseOverrides.of(weapon("""
                "grip_pose_overrides": [
                  {"attachment_tag_groups": ["arg_grip_default"], "animation": "anim.model.grip_special",
                   "blend_in": 0.4, "blend_out": 0.1}
                ]
                """));
        GripPoseOverrides.Override match = overrides.match(Set.of("arg_grip_default"));
        assertNotNull(match);
        assertEquals("anim.model.grip_special", match.animation());
        assertEquals(0.4, match.blendInSeconds(), 1.0E-9);
        assertNull(overrides.match(Set.of("arg_muzzle_default")), "only installed groups are evaluated");
        assertNull(overrides.match(Set.of()));
    }

    @Test
    void theBlendRampsInAndOutInsteadOfSnapping() {
        GripPoseBlend blend = new GripPoseBlend();
        assertEquals(0.5F, blend.advance(0.1, true, 0.2, 0.2), 1.0E-6F);
        assertEquals(1.0F, blend.advance(0.1, true, 0.2, 0.2), 1.0E-6F);
        assertEquals(1.0F, blend.advance(1.0, true, 0.2, 0.2), 1.0E-6F, "never overshoots");
        assertEquals(0.5F, blend.advance(0.1, false, 0.2, 0.2), 1.0E-6F, "the same ramp out");
        assertEquals(0.0F, blend.advance(0.2, false, 0.2, 0.2), 1.0E-6F);
        assertEquals(1.0F, blend.advance(0.5, true, 0.0, 0.2), 1.0E-6F, "a zero duration snaps");
        assertTrue(blend.isFull());
    }

    private static FeatureContext context() {
        return new FeatureContext("arg_pack", "attachment.json", "$");
    }

    private static JsonObject json(String text) {
        try {
            return JsoncReader.parse(text).getAsJsonObject();
        } catch (JsoncReader.JsoncException e) {
            throw new AssertionError(e.getMessage(), e);
        }
    }

    private static WeaponDefinition weapon(String extra) {
        String body = extra.isEmpty() ? "" : ", " + extra;
        JsonObject document = json("{\"weapon_name\": \"test_rifle\", \"display\": \"arg_pack:weapons/test_rifle\","
                + " \"damage\": 25" + body + "}");
        return new WeaponDefinition(new ResourceId("arg_pack", "weapons/test"),
                new ResourceId("arg_pack", "weapons/test"), "arg_pack:test_rifle", "test_rifle", WeaponType.GUN,
                new ResourceId("arg_pack", "weapons/test_rifle"), List.of(), 25.0, null, List.of(), 1, false, 0.1,
                600, null, null, null, null, null, List.of(), List.of(), null, java.util.Map.of(),
                java.util.Map.of(), null, null, List.of(), List.of(), List.of(), List.of(), List.of(), List.of(),
                null, null, document);
    }
}
