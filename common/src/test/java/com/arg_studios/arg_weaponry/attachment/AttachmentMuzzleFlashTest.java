package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.render.AttachmentMuzzleFlash;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinitionParser;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.BedrockGeometryParser;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

/**
 * Which bone carries a shot's muzzle flash once a muzzle device claims one.
 *
 * <p>The rule under test is an <em>override</em>: an installed device that names a bone its own model contains owns the
 * flash, and every other configuration - no device, no name, a name the model lacks, a removed device - leaves the weapon's
 * own {@code muzzle_flash} configuration in charge. Nothing here duplicates the weapon's multi-bone logic: the filtering and
 * the random choice are {@code MuzzleFlashAttachment}'s.</p>
 */
class AttachmentMuzzleFlashTest {

    /** The bones the attachment model below really contains. */
    private static final WeaponModel DEVICE_MODEL = model("""
            {
              "format_version": "1.12.0",
              "minecraft:geometry": [
                {
                  "description": {"identifier": "geometry.unknown", "texture_width": 32, "texture_height": 32},
                  "bones": [
                    {"name": "ac_muzzle", "pivot": [0, 0, 0]},
                    {"name": "muzzle_flash", "parent": "ac_muzzle", "pivot": [0, 0, -8]},
                    {"name": "muzzle_flash_2", "parent": "ac_muzzle", "pivot": [0, 0, -9]},
                    {"name": "muzzle_flash_3", "parent": "ac_muzzle", "pivot": [0, 0, -10]},
                    {"name": "body", "parent": "ac_muzzle", "pivot": [0, 0, 0],
                     "cubes": [{"origin": [-0.5, -0.5, 0], "size": [1, 1, 1], "uv": [0, 0]}]}
                  ]
                }
              ]
            }
            """);

    /** A model that lacks every name the definitions below claim, but still has drawable geometry. */
    private static final WeaponModel EMPTY_MODEL = model("""
            {
              "format_version": "1.12.0",
              "minecraft:geometry": [
                {"description": {"identifier": "geometry.unknown", "texture_width": 32, "texture_height": 32},
                 "bones": [{"name": "ac_muzzle", "pivot": [0, 0, 0],
                            "cubes": [{"origin": [-0.5, -0.5, 0], "size": [1, 1, 1], "uv": [0, 0]}]}]}
              ]
            }
            """);

    @Test
    void anInstalledDeviceClaimsTheFlashForItsOwnBone() {
        AttachmentRegistry registry = AttachmentRegistryTest.registry(device("""
                "use_muzzle_flash_bone": "muzzle_flash" """));
        AttachmentTree tree = AttachmentTree.EMPTY.with(AttachmentInstall.of(deviceId(), "muzzle"));

        AttachmentMuzzleFlash.Plan plan =
                AttachmentMuzzleFlash.resolve(tree, registry, definition -> DEVICE_MODEL, new Random(7));

        assertTrue(plan.isAttachment(), "the device owns the flash while it is fitted");
        assertEquals("muzzle", plan.path(), "and the attachment walk is the one that draws it");
        assertEquals("muzzle_flash", plan.bone());
    }

    @Test
    void everyDeclaredBoneIsUsableAndEachShotPicksOne() {
        AttachmentRegistry registry = AttachmentRegistryTest.registry(device("""
                "bones": ["muzzle_flash", "muzzle_flash_2", "muzzle_flash_3"] """));
        AttachmentTree tree = AttachmentTree.EMPTY.with(AttachmentInstall.of(deviceId(), "muzzle"));
        Set<String> seen = new HashSet<>();

        for (int shot = 0; shot < 200; shot++) {
            AttachmentMuzzleFlash.Plan plan =
                    AttachmentMuzzleFlash.resolve(tree, registry, definition -> DEVICE_MODEL, new Random(shot));
            assertTrue(plan.isAttachment());
            seen.add(plan.bone());
        }

        assertEquals(Set.of("muzzle_flash", "muzzle_flash_2", "muzzle_flash_3"), seen,
                "the weapon's own rule applies to the attachment's list: one of the declared bones per shot");
    }

    @Test
    void aBoneTheAttachmentModelDoesNotContainFallsBackToTheWeapon() {
        AttachmentRegistry registry = AttachmentRegistryTest.registry(device("""
                "use_muzzle_flash_bone": "muzzle_flash" """));
        AttachmentTree tree = AttachmentTree.EMPTY.with(AttachmentInstall.of(deviceId(), "muzzle"));

        AttachmentMuzzleFlash.Plan plan =
                AttachmentMuzzleFlash.resolve(tree, registry, definition -> EMPTY_MODEL, new Random(1));

        assertEquals(AttachmentMuzzleFlash.Plan.NONE, plan,
                "a name the model lacks must not move the flash, or the weapon would lose it entirely");
    }

    @Test
    void aDeviceThatClaimsNoBoneLeavesTheWeaponConfigurationAlone() {
        AttachmentRegistry registry = AttachmentRegistryTest.registry(device("""
                "suppressor": true """));
        AttachmentTree tree = AttachmentTree.EMPTY.with(AttachmentInstall.of(deviceId(), "muzzle"));

        assertEquals(AttachmentMuzzleFlash.Plan.NONE,
                AttachmentMuzzleFlash.resolve(tree, registry, definition -> DEVICE_MODEL, new Random(1)));
    }

    @Test
    void removingTheDeviceRestoresTheWeaponBones() {
        AttachmentRegistry registry = AttachmentRegistryTest.registry(device("""
                "use_muzzle_flash_bone": "muzzle_flash" """));
        AttachmentTree fitted = AttachmentTree.EMPTY.with(AttachmentInstall.of(deviceId(), "muzzle"));

        assertTrue(AttachmentMuzzleFlash.resolve(fitted, registry, definition -> DEVICE_MODEL, new Random(1))
                .isAttachment());
        assertEquals(AttachmentMuzzleFlash.Plan.NONE,
                AttachmentMuzzleFlash.resolve(fitted.without("muzzle"), registry, definition -> DEVICE_MODEL,
                        new Random(1)),
                "nothing is stored, so the weapon's own list applies again on the next shot");
        assertEquals(AttachmentMuzzleFlash.Plan.NONE,
                AttachmentMuzzleFlash.resolve(AttachmentTree.EMPTY, registry, definition -> DEVICE_MODEL,
                        new Random(1)));
    }

    private static ResourceId deviceId() {
        return new ResourceId("arg_pack", "arg_suppressor");
    }

    /**
     * @param extra the extra {@code muzzles} properties, without a trailing comma
     */
    private static AttachmentDefinition device(String extra) {
        String json = """
                {"attachment_name": "arg_suppressor", "attachment_id": "arg_pack:arg_suppressor",
                 "attachment_category": "muzzle",
                 "advanced_features": [{"feature_type": "muzzles", %s}]}
                """.formatted(extra);
        return new AttachmentDefinitionParser("arg_pack", "attachments/muzzles/skeleton_grip_tooltip.json",
                new ResourceId("arg_pack", "attachments/muzzles/arg_suppressor"),
                new ValidationReport()).parse(parse(json));
    }

    private static WeaponModel model(String json) {
        ValidationReport report = new ValidationReport();
        WeaponModel model = BedrockGeometryParser.parse("arg_pack", new ResourceId("arg_pack", "attachments/x"),
                "attachments/x.json", parse(json), report);
        assertNotNull(model, "the fixture model parses: " + report.diagnostics());
        assertFalse(model.roots().isEmpty());
        return model;
    }

    private static JsonObject parse(String json) {
        try {
            return JsoncReader.parse(json).getAsJsonObject();
        } catch (JsoncReader.JsoncException e) {
            throw new AssertionError("the test document is not valid JSON: " + e.getMessage(), e);
        }
    }
}
