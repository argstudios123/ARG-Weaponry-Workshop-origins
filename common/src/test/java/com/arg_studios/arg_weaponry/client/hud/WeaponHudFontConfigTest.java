package com.arg_studios.arg_weaponry.client.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig.Element;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig.FontFiltering;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig.TextStyle;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig.TextOutlineStroke;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.google.gson.JsonObject;

/**
 * The two mutually exclusive font configurations: {@code "font": "default"} and
 * {@code "custom_font": { "font": ..., "filtering": ... }}.
 *
 * <p>Read through the real parser, so what is asserted is exactly what the game and the editor see: the game's own font keeps
 * the native pipeline, a custom font keeps its resource and sampling mode, the legacy single-{@code font} form still loads, and
 * every unusable value falls back safely with one diagnostic against the exact JSON pointer.</p>
 */
class WeaponHudFontConfigTest {

    @Test
    void theDefaultFontConfigurationUsesTheGameFontAndNearestSampling() throws Exception {
        WeaponHudConfig config = parse("""
                {
                  "reloading_text": { "font": "default" },
                  "elements": { "ammo_counter": { "font": "default" } }
                }
                """, new ValidationReport());

        assertEquals(TextStyle.DEFAULT_FONT, config.reloading().style().font());
        assertFalse(config.reloading().style().usesCustomFont(), "the game font is not a custom font");
        assertEquals(FontFiltering.NEAREST, config.reloading().style().filtering());

        assertEquals(Element.DEFAULT_FONT, config.ammoCounter().font());
        assertFalse(config.ammoCounter().usesCustomFont());
        assertEquals(FontFiltering.NEAREST, config.ammoCounter().filtering());
    }

    @Test
    void aCustomFontConfigurationKeepsItsFontAndFiltering() throws Exception {
        WeaponHudConfig config = parse("""
                {
                  "reloading_text": {
                    "custom_font": { "font": "arg_pack:hud/compact", "filtering": "nearest" }
                  },
                  "low_ammo_text_on_crosshair": {
                    "custom_font": { "font": "arg_pack:editor/dejavu", "filtering": "linear" }
                  },
                  "elements": {
                    "ammo_counter": {
                      "custom_font": { "font": "arg_pack:hud/compact", "filtering": "linear" }
                    }
                  }
                }
                """, new ValidationReport());

        assertEquals("arg_pack:hud/compact", config.reloading().style().font());
        assertTrue(config.reloading().style().usesCustomFont());
        assertEquals(FontFiltering.NEAREST, config.reloading().style().filtering());

        assertEquals("arg_pack:editor/dejavu", config.lowAmmo().text().style().font());
        assertEquals(FontFiltering.LINEAR, config.lowAmmo().text().style().filtering());

        assertEquals("arg_pack:hud/compact", config.ammoCounter().font());
        assertEquals(FontFiltering.LINEAR, config.ammoCounter().filtering());
    }

    @Test
    void filteringDefaultsToNearestWhenOmitted() throws Exception {
        WeaponHudConfig config = parse("""
                {
                  "reloading_text": { "custom_font": { "font": "arg_pack:hud/compact" } },
                  "elements": { "reserve_ammo": { "custom_font": { "font": "arg_pack:hud/compact" } } }
                }
                """, new ValidationReport());

        assertEquals(FontFiltering.NEAREST, config.reloading().style().filtering());
        assertEquals(FontFiltering.NEAREST, config.reserveAmmo().filtering());
    }

    @Test
    void anUnknownFilteringValueFallsBackToNearestAndIsReported() throws Exception {
        ValidationReport report = new ValidationReport();
        WeaponHudConfig config = parse("""
                {
                  "reloading_text": {
                    "custom_font": { "font": "arg_pack:hud/compact", "filtering": "cubic" }
                  }
                }
                """, report);

        assertEquals(FontFiltering.NEAREST, config.reloading().style().filtering());
        assertTrue(report.diagnostics().toString().contains("$.reloading_text.custom_font.filtering"),
                report.diagnostics().toString());
    }

    @Test
    void neitherConfigurationFallsBackToTheDefaultFont() throws Exception {
        ValidationReport report = new ValidationReport();
        WeaponHudConfig config = parse("""
                {
                  "reloading_text": {},
                  "elements": { "ammo_counter": {} }
                }
                """, report);

        assertEquals(TextStyle.DEFAULT_FONT, config.reloading().style().font());
        assertEquals(FontFiltering.NEAREST, config.reloading().style().filtering());
        assertEquals(Element.DEFAULT_FONT, config.ammoCounter().font());
        assertEquals(FontFiltering.NEAREST, config.ammoCounter().filtering());
        assertTrue(report.diagnostics().isEmpty(), report.diagnostics().toString());
    }

    @Test
    void theLegacyFontPropertyStillLoadsAsACustomFontWithNearestSampling() throws Exception {
        ValidationReport report = new ValidationReport();
        WeaponHudConfig config = parse("""
                {
                  "reloading_text": { "font": "arg_pack:hud/compact" },
                  "elements": { "ammo_counter": { "custom_font": null, "font": "arg_pack:hud/compact" } }
                }
                """, report);

        assertEquals("arg_pack:hud/compact", config.reloading().style().font());
        assertTrue(config.reloading().style().usesCustomFont());
        assertEquals(FontFiltering.NEAREST, config.reloading().style().filtering(),
                "the pre-custom_font form has no filtering, so it keeps the documented nearest sampling");
        assertEquals("arg_pack:hud/compact", config.ammoCounter().font());
        assertEquals(FontFiltering.NEAREST, config.ammoCounter().filtering());
    }

    @Test
    void theTwoFormsAreMutuallyExclusiveAndCustomFontWins() throws Exception {
        ValidationReport report = new ValidationReport();
        WeaponHudConfig config = parse("""
                {
                  "reloading_text": {
                    "font": "arg_pack:hud/compact",
                    "custom_font": { "font": "arg_pack:editor/dejavu", "filtering": "linear" }
                  }
                }
                """, report);

        assertEquals("arg_pack:editor/dejavu", config.reloading().style().font());
        assertEquals(FontFiltering.LINEAR, config.reloading().style().filtering());
        assertTrue(report.diagnostics().toString().contains("mutually exclusive"),
                report.diagnostics().toString());
    }

    @Test
    void anInvalidCustomFontBlockFallsBackToTheGameFont() throws Exception {
        ValidationReport report = new ValidationReport();
        WeaponHudConfig config = parse("""
                {
                  "reloading_text": { "custom_font": "not an object" }
                }
                """, report);

        assertEquals(TextStyle.DEFAULT_FONT, config.reloading().style().font());
        assertFalse(config.reloading().style().usesCustomFont());
        assertTrue(report.diagnostics().toString().contains("$.reloading_text.custom_font"),
                report.diagnostics().toString());
    }

    @Test
    void aBlankOrDefaultCustomFontNameFallsBackToTheGameFont() throws Exception {
        ValidationReport report = new ValidationReport();
        WeaponHudConfig config = parse("""
                {
                  "reloading_text": { "custom_font": { "font": "  ", "filtering": "linear" } },
                  "elements": { "ammo_counter": { "custom_font": { "font": "default", "filtering": "linear" } } }
                }
                """, report);

        assertEquals(TextStyle.DEFAULT_FONT, config.reloading().style().font());
        assertEquals(TextStyle.DEFAULT_FONT, config.ammoCounter().font());
        assertTrue(report.diagnostics().toString().contains("$.reloading_text.custom_font.font"),
                report.diagnostics().toString());
        assertTrue(report.diagnostics().toString().contains("$.elements.ammo_counter.custom_font.font"),
                report.diagnostics().toString());
    }

    @Test
    void everyStyleAndElementHelperKeepsTheFiltering() {
        TextStyle style = TextStyle.DEFAULT.withFont("arg_pack:editor/dejavu").withFiltering(FontFiltering.LINEAR)
                .withResolutionScale(3.5);
        assertEquals(FontFiltering.LINEAR, style.withBold(true).filtering());
        assertEquals(3.5, style.withBold(true).resolutionScale(), 1.0E-9);
        assertEquals(3.5, style.withFiltering(FontFiltering.NEAREST).resolutionScale(), 1.0E-9);
        assertEquals(FontFiltering.LINEAR, style.withItalic(true).filtering());
        assertEquals(FontFiltering.LINEAR, style.withBorder(true).filtering());
        assertEquals(FontFiltering.LINEAR, style.withDropShadow(true).filtering());
        assertEquals(FontFiltering.LINEAR, style.withTextColor(0xFF00FF00).filtering());
        assertEquals(FontFiltering.LINEAR, style.withLowAmmoColor(0xFFFF0000).filtering());
        assertEquals(FontFiltering.LINEAR, style.withFont("arg_pack:hud/compact").filtering(),
                "changing the font resource keeps the sampling choice");
        assertEquals(FontFiltering.NEAREST, style.withFiltering(FontFiltering.NEAREST).filtering());

        Element element = Element.ammoCounter().withFont("arg_pack:editor/dejavu")
                .withFiltering(FontFiltering.LINEAR).withResolutionScale(4.0);
        assertEquals(FontFiltering.LINEAR, element.withPosition(1, 2).filtering());
        assertEquals(4.0, element.withPosition(1, 2).resolutionScale(), 1.0E-9);
        assertEquals(4.0, element.withFiltering(FontFiltering.NEAREST).resolutionScale(), 1.0E-9);
        assertEquals(5.0, element.withResolutionScale(5.0).resolutionScale(), 1.0E-9);
        assertEquals(FontFiltering.LINEAR, element.withSize(2).filtering());
        assertEquals(FontFiltering.LINEAR, element.withEnabled(false).filtering());
        assertEquals(FontFiltering.LINEAR, element.withTransparency(50).filtering());
        assertEquals(FontFiltering.LINEAR, element.withEmptyColor(0xFF112233).filtering());
        assertEquals(FontFiltering.LINEAR, element.withLowAmmoColor(0xFF445566).filtering());
        assertEquals(FontFiltering.LINEAR, element.withTextColor(0xFF778899).filtering());
        assertEquals(FontFiltering.LINEAR, element.withDigitalStyle(false).filtering());
        assertEquals(FontFiltering.LINEAR, element.withHideOnReloadText(true).filtering());
        assertEquals(FontFiltering.LINEAR, element.withOutlineStroke(TextOutlineStroke.DISABLED).filtering());
        assertEquals(FontFiltering.LINEAR, element.withFont("arg_pack:hud/compact").filtering());
    }

    @Test
    void theFontFilteringCodecOnlyAcceptsTheDocumentedValues() {
        assertEquals(FontFiltering.NEAREST, FontFiltering.from("nearest", FontFiltering.LINEAR));
        assertEquals(FontFiltering.LINEAR, FontFiltering.from("linear", FontFiltering.NEAREST));
        assertEquals(FontFiltering.NEAREST, FontFiltering.from("NEAREST", FontFiltering.NEAREST),
                "values are case-sensitive, like every other enum in the schema");
        assertEquals(FontFiltering.NEAREST, FontFiltering.from(null, FontFiltering.NEAREST));
        assertEquals(FontFiltering.NEAREST, FontFiltering.from("", FontFiltering.NEAREST));
    }

    @Test
    void resolutionScaleDefaultsToTwoWhenOmitted() throws Exception {
        WeaponHudConfig config = parse("""
                {
                  "reloading_text": { "custom_font": { "font": "arg_pack:hud/compact", "filtering": "linear" } },
                  "elements": { "ammo_counter": { "custom_font": { "font": "arg_pack:hud/compact" } } }
                }
                """, new ValidationReport());

        assertEquals(HudFontRasterization.DEFAULT_RESOLUTION, config.reloading().style().resolutionScale(), 1.0E-9);
        assertEquals(HudFontRasterization.DEFAULT_RESOLUTION, config.ammoCounter().resolutionScale(), 1.0E-9);
    }

    @Test
    void resolutionScaleIsReadForNotificationsAndElements() throws Exception {
        WeaponHudConfig config = parse("""
                {
                  "reloading_text": {
                    "custom_font": { "font": "arg_pack:editor/dejavu", "filtering": "nearest", "resolution_scale": 3.5 }
                  },
                  "elements": {
                    "reserve_ammo": {
                      "custom_font": { "font": "arg_pack:editor/dejavu", "filtering": "linear", "resolution_scale": 10 }
                    }
                  }
                }
                """, new ValidationReport());

        assertEquals(3.5, config.reloading().style().resolutionScale(), 1.0E-9);
        assertEquals(10.0, config.reserveAmmo().resolutionScale(), 1.0E-9);
    }

    @Test
    void anOutOfRangeResolutionIsClampedAndReported() throws Exception {
        ValidationReport report = new ValidationReport();
        WeaponHudConfig config = parse("""
                {
                  "reloading_text": {
                    "custom_font": { "font": "arg_pack:hud/compact", "resolution_scale": 99 }
                  },
                  "elements": {
                    "ammo_counter": {
                      "custom_font": { "font": "arg_pack:hud/compact", "resolution_scale": 0.25 }
                    }
                  }
                }
                """, report);

        assertEquals(HudFontRasterization.MAX_RESOLUTION, config.reloading().style().resolutionScale(), 1.0E-9);
        assertEquals(HudFontRasterization.MIN_RESOLUTION, config.ammoCounter().resolutionScale(), 1.0E-9);
        assertTrue(report.diagnostics().toString().contains("$.reloading_text.custom_font.resolution_scale"),
                report.diagnostics().toString());
        assertTrue(report.diagnostics().toString().contains("$.elements.ammo_counter.custom_font.resolution_scale"),
                report.diagnostics().toString());
    }

    @Test
    void aNonNumericResolutionFallsBackToTheDefaultAndIsReported() throws Exception {
        ValidationReport report = new ValidationReport();
        WeaponHudConfig config = parse("""
                {
                  "reloading_text": {
                    "custom_font": { "font": "arg_pack:hud/compact", "resolution_scale": "high" }
                  }
                }
                """, report);

        assertEquals(HudFontRasterization.DEFAULT_RESOLUTION, config.reloading().style().resolutionScale(), 1.0E-9);
        assertTrue(report.diagnostics().toString().contains("$.reloading_text.custom_font.resolution_scale"),
                report.diagnostics().toString());
    }

    @Test
    void theLegacyFontAndDefaultFontKeepTheDefaultResolution() throws Exception {
        WeaponHudConfig config = parse("""
                {
                  "reloading_text": { "font": "arg_pack:hud/compact" },
                  "low_ammo_text_on_crosshair": { "font": "default" },
                  "elements": { "ammo_counter": {} }
                }
                """, new ValidationReport());

        assertEquals(HudFontRasterization.DEFAULT_RESOLUTION, config.reloading().style().resolutionScale(), 1.0E-9);
        assertEquals(HudFontRasterization.DEFAULT_RESOLUTION, config.lowAmmo().text().style().resolutionScale(),
                1.0E-9);
        assertEquals(HudFontRasterization.DEFAULT_RESOLUTION, config.ammoCounter().resolutionScale(), 1.0E-9);
    }

    private static WeaponHudConfig parse(String json, ValidationReport report) throws Exception {
        JsonObject root = JsoncReader.parse(json).getAsJsonObject();
        return WeaponHudConfigParser.parse(root, "test_pack", "hud_ui/test.json",
                new ResourceId("test_pack", "test"), report);
    }
}
