package com.arg_studios.arg_weaponry.client.hud.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;

import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfigParser;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.google.gson.JsonObject;

/**
 * The editor round trip for rotation: the same values reach the JSON, survive a parse, and disappear when Reset is used.
 */
class WeaponHudRotationDocumentTest {

    @Test
    void globalAndIndividualRotationsRoundTripAndReset() {
        WeaponHudDocument document = WeaponHudDocument.createNew("Rotation Round Trip", "test_pack");
        document.setGlobalRotation(new WeaponHudConfig.Rotation(
                WeaponHudConfig.RotationType.TWO_POINT_FIVE_D, 2.0, 5.0, 4.0, Set.of("reloading_text")));
        document.setTargetRotation(WeaponHudDocument.Target.AMMO_COUNTER,
                new WeaponHudConfig.Rotation(WeaponHudConfig.RotationType.TWO_D, 0.0, 0.0, 45.0, Set.of()));
        document.setTargetRotation(WeaponHudDocument.Target.RELOADING,
                new WeaponHudConfig.Rotation(WeaponHudConfig.RotationType.THREE_D, 10.0, 20.0, 30.0, Set.of()));

        JsonObject json = document.toJson();
        assertTrue(json.has("rotation"));
        assertEquals("2.5D", json.getAsJsonObject("rotation").get("type").getAsString());
        assertEquals(5.0, json.getAsJsonObject("rotation").get("y_axis").getAsDouble());
        assertTrue(json.getAsJsonObject("rotation").getAsJsonArray("exclude_elements").toString()
                .contains("reloading_text"));

        JsonObject ammo = json.getAsJsonObject("elements").getAsJsonObject("ammo_counter");
        assertEquals("2D", ammo.getAsJsonObject("rotation").get("type").getAsString());
        assertEquals(45.0, ammo.getAsJsonObject("rotation").get("z_axis").getAsDouble());

        WeaponHudConfig parsed = WeaponHudConfigParser.parse(json, "test_pack", "hud_ui/rotation.json",
                new ResourceId("test_pack", "rotation"), new ValidationReport());
        assertNotNull(parsed.rotation());
        assertEquals(WeaponHudConfig.RotationType.TWO_POINT_FIVE_D, parsed.rotation().type());
        assertTrue(parsed.rotation().excludes("reloading_text"));
        assertEquals(45.0, parsed.ammoCounter().rotation().zAxis());
        assertEquals(WeaponHudConfig.RotationType.THREE_D, parsed.reloading().rotation().type());

        document.setGlobalRotation(null);
        document.setTargetRotation(WeaponHudDocument.Target.AMMO_COUNTER, null);
        document.setTargetRotation(WeaponHudDocument.Target.RELOADING, null);
        JsonObject reset = document.toJson();
        assertFalse(reset.has("rotation"));
        assertFalse(reset.getAsJsonObject("elements").getAsJsonObject("ammo_counter").has("rotation"));
        assertFalse(reset.getAsJsonObject("reloading_text").has("rotation"));
        assertNull(document.config().rotation());
        assertNull(document.config().ammoCounter().rotation());
    }
}
