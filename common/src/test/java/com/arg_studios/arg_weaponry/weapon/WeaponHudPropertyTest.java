package com.arg_studios.arg_weaponry.weapon;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * {@code hud_id} is a documented weapon property.
 *
 * <p>This lives in the weapon package because it asks the parser's own property table - the set that decides whether a pack
 * gets an "unknown property" finding. A weapon definition cannot be built headlessly (its fire modes need DataFixerUpper),
 * so the table is the part of the parser a unit test can hold on to; the HUD side of the association is covered by
 * {@code WeaponHudConfigsTest} and {@code WeaponHudAssociationTest}.</p>
 */
class WeaponHudPropertyTest {

    @Test
    void hudIdIsRecognisedAndTheOlderSpellingIsKept() {
        assertTrue(WeaponDefinitionParser.knownProperties().contains("hud_id"),
                "a pack that writes 'hud_id' must not be reported as using an unknown property");
        assertTrue(WeaponDefinitionParser.knownProperties().contains("custom_hud_ui"),
                "the spelling every existing pack uses stays accepted");
    }

    @Test
    void theWeaponOverlayTextureIsRecognised() {
        assertTrue(WeaponDefinitionParser.knownProperties().contains("alpha_layer_texture"),
                "the AK74M declares it, so a definition that writes it must load without an unknown-property finding");
    }
}
