package com.arg_studios.arg_weaponry.client.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.arg_studios.arg_weaponry.weapon.WeaponType;
import com.google.gson.JsonObject;

/**
 * Where the HUD's alpha overlay comes from: the weapon's own {@code alpha_layer_texture}, or the HUD document's.
 *
 * <p>The priority is asserted on the renderer's own rule with hand-built definitions - the way every test in this module
 * builds one, because a full weapon document needs the game's registry codecs and the common test runtime does not have
 * them. That the parser recognises and stores the property is covered by {@code WeaponHudPropertyTest} and by the
 * shipped-file sweep in {@code ShippedWeaponDefinitionsTest}.</p>
 */
class WeaponHudAlphaLayerTest {

    private static final ResourceId DISPLAY = new ResourceId("arg_pack", "weapons/test/display");
    private static final String HUD_OVERLAY = "arg_pack:textures/gui/hud/custom_huds/default_pack_ui_overlay";
    private static final String AK74M_OVERLAY = "arg_pack:textures/gui/hud/custom_huds/ak74m_overlay";

    @Test
    void theWeaponOverrideWinsOverTheHudDefault() throws Exception {
        WeaponDefinition weapon = weapon(AK74M_OVERLAY);

        assertEquals(AK74M_OVERLAY, weapon.alphaLayerTexture(), "the definition carries its own overlay");

        WeaponHudConfig.Texture layer = alphaLayer(hud(HUD_OVERLAY), weapon);

        assertNotNull(layer);
        assertEquals(AK74M_OVERLAY, layer.authored(), "the weapon's overlay replaces the HUD's");
        assertEquals(AK74M_OVERLAY, layer.id().toString());
    }

    @Test
    void theHudDefaultIsUsedWhenTheWeaponDeclaresNone() throws Exception {
        WeaponDefinition weapon = weapon(null);

        assertNull(weapon.alphaLayerTexture(), "no override declared");

        WeaponHudConfig.Texture layer = alphaLayer(hud(HUD_OVERLAY), weapon);

        assertNotNull(layer);
        assertEquals(HUD_OVERLAY, layer.authored(), "so the HUD document's layer is drawn");
    }

    @Test
    void noOverlayIsDrawnWhenNeitherDeclaresOne() throws Exception {
        assertNull(alphaLayer(hud(null), weapon(null)));
    }

    @Test
    void aMissingWeaponOrHudIsHandledWithoutAnException() throws Exception {
        assertNull(alphaLayer(null, null));
        assertNull(alphaLayer(WeaponHudConfig.defaults(), null), "the built-in default HUD declares no overlay");
        assertEquals(HUD_OVERLAY, alphaLayer(hud(HUD_OVERLAY), null).authored(),
                "a null definition falls back to the HUD document");
    }

    @Test
    void anUnusableWeaponOverrideIsReportedAndFallsBackToTheHudLayer() throws Exception {
        List<String> messages = new ArrayList<>();

        WeaponHudConfig.Texture layer = WeaponHudOverlay.alphaLayer(hud(HUD_OVERLAY), weapon("Not A Valid Id"),
                messages::add);

        assertNotNull(layer, "a typo must not remove the overlay the HUD already had");
        assertEquals(HUD_OVERLAY, layer.authored());
        assertEquals(1, messages.size(), "and it is reported once: " + messages);
        assertTrue(messages.getFirst().contains("Not A Valid Id"), messages.getFirst());
    }

    @Test
    void aBlankWeaponOverrideIsIgnored() throws Exception {
        assertEquals(HUD_OVERLAY, alphaLayer(hud(HUD_OVERLAY), weapon("   ")).authored());
    }

    @Test
    void theOlderConstructorLeavesTheOverrideUnset() {
        // The delegating form every hand-built definition in this module uses: no override, so the HUD's own layer applies.
        WeaponDefinition weapon = new WeaponDefinition(new ResourceId("arg_pack", "weapons/test"),
                new ResourceId("arg_pack", "weapons/test"), "arg_pack:test", "test", WeaponType.GUN, DISPLAY,
                List.of(), 1.0, null, List.of(), 1, false, WeaponDefinition.DEFAULT_TIME_BETWEEN_BURSTS, 600, null, null,
                "default_pack_ui", null, List.of(), List.of(), null, Map.of(), Map.of(), null, null, List.of(),
                List.of(), List.of(), List.of(), List.of(), List.of(), null, null, new JsonObject());

        assertNull(weapon.alphaLayerTexture());
        assertEquals("default_pack_ui", weapon.customHudUi(), "everything else is untouched");
    }

    /** @return the layer the HUD draws, discarding any diagnostic. */
    private static WeaponHudConfig.Texture alphaLayer(WeaponHudConfig hud, WeaponDefinition weapon) {
        return WeaponHudOverlay.alphaLayer(hud, weapon, message -> { });
    }

    /** @param alphaLayer the weapon's own overlay, may be {@code null}. */
    private static WeaponDefinition weapon(String alphaLayer) {
        return new WeaponDefinition(new ResourceId("arg_pack", "weapons/test"),
                new ResourceId("arg_pack", "weapons/test"), "arg_pack:test", "test", WeaponType.GUN, DISPLAY,
                List.of(), 1.0, null, List.of(), 1, false, WeaponDefinition.DEFAULT_TIME_BETWEEN_BURSTS, 600, null, null,
                "default_pack_ui", alphaLayer, null, List.of(), List.of(), null, Map.of(), Map.of(), null, null,
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), null, null, new JsonObject());
    }

    /** @param overlay the HUD document's {@code alpha_layer_texture}, or {@code null} when it declares none. */
    private static WeaponHudConfig hud(String overlay) throws Exception {
        String json = overlay == null ? "{}" : "{\"alpha_layer_texture\": \"" + overlay + "\"}";
        return WeaponHudConfigParser.parse(JsoncReader.parse(json).getAsJsonObject(), "arg_pack",
                "hud_ui/weapons/default_pack_ui.json", new ResourceId("arg_pack", "default_pack_ui"),
                new ValidationReport());
    }
}
