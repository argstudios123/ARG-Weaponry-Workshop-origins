package com.arg_studios.arg_weaponry.client.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig.Anchor;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig.Element;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig.FontFiltering;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig.Location;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.google.gson.JsonObject;

/**
 * The HUD document, read through the real parser.
 *
 * <p>The shipped document is the authoritative schema, so it is asserted property by property and must load with no findings at
 * all. A document with missing properties takes the documented defaults; a document with unusable values keeps working with one
 * diagnostic per problem, against the exact JSON pointer, instead of failing.</p>
 */
class WeaponHudConfigTest {

    private static final String SHIPPED_PREFIX = "assets/arg_weaponry/weapon_packs/arg_default_pack/assets/arg_pack/";
    private static final String SHIPPED_HUD = SHIPPED_PREFIX + "hud_ui/weapons/default_pack_ui.json";
    private static final String SHIPPED_FONT_HUD = SHIPPED_PREFIX + "hud_ui/weapons/example_custom_font_ui.json";

    @Test
    void theShippedDocumentLoadsWithNoFindings() throws Exception {
        ValidationReport report = new ValidationReport();

        WeaponHudConfig config = parse(shipped(SHIPPED_HUD), report);

        assertTrue(report.diagnostics().isEmpty(), "the shipped HUD must load cleanly: " + report.diagnostics());
        assertTrue(config.enabled());
        assertEquals("default_pack_ui", config.name());
        assertEquals("arg_pack:default_pack_ui", config.id().toString());
        assertEquals(123, config.width());
        assertEquals(50, config.height());
        assertEquals(4, config.paddingX());
        assertEquals(4, config.paddingY());
        assertEquals(0.0, config.inertia(), 1.0E-9, "the shipped document currently disables the inertia effect");
        assertEquals(Location.BOTTOM_RIGHT, config.location());
        assertEquals("arg_pack:textures/gui/hud/custom_huds/default_pack_ui", config.background().authored());
        assertEquals("arg_pack:textures/gui/hud/custom_huds/default_pack_ui_overlay", config.alphaLayer().authored());
    }

    @Test
    void theShippedReloadingNotificationIsFullyConfigured() throws Exception {
        WeaponHudConfig config = parse(shipped(SHIPPED_HUD), new ValidationReport());

        WeaponHudConfig.TextBlock reloading = config.reloading();
        assertTrue(reloading.enabled());
        assertEquals("RELOADING...", reloading.text());
        assertEquals(Anchor.CENTER, reloading.anchor());
        assertEquals(0.0, reloading.x(), 1.0E-9);
        assertEquals(0.0, reloading.y(), 1.0E-9);
        WeaponHudConfig.TextStyle style = reloading.style();
        assertEquals("my_custom_font", style.font(), "the shipped document selects its custom font through custom_font");
        assertTrue(style.usesCustomFont());
        assertEquals(FontFiltering.NEAREST, style.filtering());
        assertEquals(HudFontRasterization.DEFAULT_RESOLUTION, style.resolutionScale(), 1.0E-9,
                "a custom font that omits resolution_scale gets the documented 2.0");
        assertFalse(style.border());
        assertFalse(style.dropShadow());
        assertFalse(style.italic());
        assertTrue(style.bold());
        assertTrue(style.boltItalic());
        assertEquals(0xFFAD3E9B, style.textColor());
        assertEquals(0xFFADBE9B, style.lowAmmoColor());
    }

    @Test
    void theShippedLowAmmoNotificationCarriesItsConditionAndStyle() throws Exception {
        WeaponHudConfig config = parse(shipped(SHIPPED_HUD), new ValidationReport());

        WeaponHudConfig.LowAmmo warning = config.lowAmmo();
        assertTrue(warning.text().enabled());
        assertEquals("LOW ON AMMO", warning.text().text());
        assertEquals(Anchor.CENTER, warning.text().anchor());
        assertEquals(52.0, warning.text().x(), 1.0E-9);
        assertEquals(34.0, warning.text().y(), 1.0E-9);
        assertEquals("ammoCount < 5", warning.conditionSource());
        assertTrue(warning.conditionIsUsable());
        AmmoCondition.Threshold threshold = assertInstanceOf(AmmoCondition.Threshold.class, warning.condition());
        assertEquals(5, threshold.value());
        assertTrue(threshold.matches(WeaponHudData.of(4, 30, 90, "auto", false)));
        assertFalse(threshold.matches(WeaponHudData.of(5, 30, 90, "auto", false)));
        assertEquals(0xFFAD3E9B, warning.text().style().textColor());
        assertTrue(warning.text().style().bold());
    }

    @Test
    void theShippedElementsMatchTheDesign() throws Exception {
        WeaponHudConfig config = parse(shipped(SHIPPED_HUD), new ValidationReport());

        Element ammo = config.ammoCounter();
        assertTrue(ammo.enabled());
        assertEquals(8.0, ammo.x(), 1.0E-9);
        assertEquals(8.0, ammo.y(), 1.0E-9);
        assertEquals(1.75, ammo.size(), 1.0E-9);
        assertEquals(0xFFFFFFFF, ammo.color());
        assertEquals(0xFFADBE9B, ammo.emptyColor());
        assertEquals(0xFFADBE9B, ammo.lowAmmoColor());
        assertTrue(ammo.bold());
        assertTrue(ammo.digitalStyle());
        assertEquals(HudFontRasterization.DEFAULT_RESOLUTION, ammo.resolutionScale(), 1.0E-9);
        assertEquals(0xFFFFFFFF, ammo.colorFor(false, false), "a loaded magazine uses the normal colour");
        assertEquals(0xFFADBE9B, ammo.colorFor(false, true), "a low magazine uses the low colour");
        assertEquals(0xFFADBE9B, ammo.colorFor(true, false), "an empty magazine uses the empty colour");

        Element reserve = config.reserveAmmo();
        assertTrue(reserve.enabled());
        assertEquals(64.0, reserve.x(), 1.0E-9);
        assertEquals(12.0, reserve.y(), 1.0E-9);
        assertEquals(0xEDBFFFBF, reserve.color());
        assertTrue(reserve.digitalStyle());
        assertFalse(reserve.hideOnReloadText());

        Element fireMode = config.fireMode();
        assertTrue(fireMode.enabled());
        assertEquals(64.0, fireMode.x(), 1.0E-9);
        assertEquals(28.0, fireMode.y(), 1.0E-9);
        assertTrue(fireMode.hideOnReloadText(), "the fire mode hides while reloading");
    }

    @Test
    void theShippedCustomFontDocumentNamesTheShippedFont() throws Exception {
        ValidationReport report = new ValidationReport();

        WeaponHudConfig config = parse(shipped(SHIPPED_FONT_HUD), report);

        assertTrue(report.diagnostics().isEmpty(), "the example must load cleanly: " + report.diagnostics());
        assertEquals(Location.TOP_LEFT, config.location());
        assertEquals("arg_pack:hud/compact", config.ammoCounter().font());
        assertTrue(config.ammoCounter().usesCustomFont());
        assertEquals(FontFiltering.NEAREST, config.ammoCounter().filtering(),
                "the legacy font property has no filtering, so it keeps nearest sampling");
        assertNull(config.background(), "an example without textures draws no background");
        assertNull(config.alphaLayer());
        assertEquals(WeaponHudConfig.DEFAULT_RELOADING_TEXT, config.reloading().text(),
                "an omitted reloading_text takes the documented default");
        assertFalse(config.reloading().enabled(), "and, because the example never describes it, it is not drawn");
    }

    @Test
    void anEmptyDocumentTakesEveryDefault() throws Exception {
        WeaponHudConfig config = parse("{}", new ValidationReport());

        assertTrue(config.enabled());
        assertEquals(WeaponHudConfig.DEFAULT_WIDTH, config.width());
        assertEquals(WeaponHudConfig.DEFAULT_HEIGHT, config.height());
        assertEquals(WeaponHudConfig.DEFAULT_PADDING, config.paddingX());
        assertEquals(WeaponHudConfig.DEFAULT_PADDING, config.paddingY());
        assertEquals(0.0, config.inertia(), 1.0E-9);
        assertEquals(Location.BOTTOM_RIGHT, config.location());
        assertNull(config.background());
        assertNull(config.alphaLayer());
        assertEquals(WeaponHudConfig.DEFAULT_RELOADING_TEXT, config.reloading().text());
        assertEquals(WeaponHudConfig.DEFAULT_LOW_AMMO_TEXT, config.lowAmmo().text().text());
        assertInstanceOf(AmmoCondition.CapacityThreshold.class, config.lowAmmo().condition());
        assertFalse(config.ammoCounter().enabled(), "a document that does not describe an element does not draw it");
        assertFalse(config.reserveAmmo().enabled());
        assertFalse(config.fireMode().enabled(), "fire mode is off unless the pack asks for it");
        assertEquals("SEMI", config.fireModeLabels().get("single"));
        assertEquals("BURST", config.fireModeLabels().get("burst"));
        assertEquals("AUTO", config.fireModeLabels().get("auto"));
    }

    @Test
    void everyElementAndNotificationCanBeSwitchedOff() throws Exception {
        WeaponHudConfig config = parse("""
                {
                  "reloading_text": { "enabled": false },
                  "low_ammo_text_on_crosshair": { "enabled": false },
                  "elements": {
                    "ammo_counter": { "enabled": false },
                    "reserve_ammo": { "enabled": true },
                    "fireModeText": { "enabled": false }
                  }
                }
                """, new ValidationReport());

        assertFalse(config.reloading().enabled());
        assertFalse(config.lowAmmo().text().enabled());
        assertFalse(config.ammoCounter().enabled());
        assertTrue(config.reserveAmmo().enabled());
        assertFalse(config.fireMode().enabled());
    }

    @Test
    void unusableValuesKeepTheDefaultsAndAreReportedAtTheirPointer() throws Exception {
        ValidationReport report = new ValidationReport();

        WeaponHudConfig config = parse("""
                {
                  "hud_size": { "size_by_width": 0, "size_by_height": "wide" },
                  "padding": { "X_axis": -3, "y_axis": 8 },
                  "inertia": -1,
                  "hud_location": "middle",
                  "background_texture": "no-colon",
                  "reloading_text": { "location": "up", "text_color": "#12" },
                  "elements": {
                    "ammo_counter": { "size": 99, "color": "#12", "empty_color": "not a colour" },
                    "reserve_ammo": { "dropShadow": "yes" },
                    "made_up_element": { "enabled": true }
                  },
                  "unknown_root_key": 1
                }
                """, report);

        assertEquals(WeaponHudConfig.DEFAULT_WIDTH, config.width(), "an out-of-range dimension is refused");
        assertEquals(WeaponHudConfig.DEFAULT_HEIGHT, config.height());
        assertEquals(WeaponHudConfig.DEFAULT_PADDING, config.paddingX(), "a negative padding is refused");
        assertEquals(8, config.paddingY(), "the usable property beside it is still read");
        assertEquals(0.0, config.inertia(), 1.0E-9);
        assertEquals(Location.BOTTOM_RIGHT, config.location(), "an unknown location falls back");
        assertNull(config.background(), "an unparseable texture reference is dropped");
        assertEquals(Anchor.CENTER, config.reloading().anchor(), "an unknown text location falls back to center");
        assertEquals(WeaponHudConfig.DEFAULT_COLOR, config.reloading().style().textColor());
        assertEquals(Element.ammoCounter().size(), config.ammoCounter().size(), 1.0E-9);
        assertEquals(WeaponHudConfig.DEFAULT_COLOR, config.ammoCounter().color());
        assertEquals(Element.ammoCounter().emptyColor(), config.ammoCounter().emptyColor());
        assertFalse(config.reserveAmmo().dropShadow(), "a wrongly typed boolean keeps its default");

        String all = report.diagnostics().toString();
        assertTrue(all.contains("$.hud_size.size_by_width"), all);
        assertTrue(all.contains("$.hud_size.size_by_height"), all);
        assertTrue(all.contains("$.padding.X_axis"), all);
        assertTrue(all.contains("$.inertia"), all);
        assertTrue(all.contains("$.hud_location"), all);
        assertTrue(all.contains("$.background_texture"), all);
        assertTrue(all.contains("$.reloading_text.location"), all);
        assertTrue(all.contains("$.reloading_text.text_color"), all);
        assertTrue(all.contains("$.elements.ammo_counter.size"), all);
        assertTrue(all.contains("$.elements.ammo_counter.color"), all);
        assertTrue(all.contains("$.elements.ammo_counter.empty_color"), all);
        assertTrue(all.contains("$.elements.reserve_ammo.dropShadow"), all);
        assertTrue(all.contains("$.unknown_root_key"), all);
        assertTrue(all.contains("$.elements.made_up_element"), all);
    }

    @Test
    void aNonBooleanEnabledHudSwitchesTheWholeHudOff() throws Exception {
        ValidationReport report = new ValidationReport();

        WeaponHudConfig config = parse("{\"enabled_hud\": \"no\"}", report);

        assertFalse(config.enabled(), "a HUD that cannot say whether it is enabled does not draw");
        assertTrue(report.diagnostics().toString().contains("$.enabled_hud"));
    }

    @Test
    void anUnsupportedConditionIsReportedAndNeverShows() throws Exception {
        ValidationReport report = new ValidationReport();

        WeaponHudConfig config = parse("""
                {
                  "low_ammo_text_on_crosshair": { "condition": "reserve < 5" }
                }
                """, report);

        assertEquals("reserve < 5", config.lowAmmo().conditionSource(), "the value is preserved for the creator");
        assertFalse(config.lowAmmo().conditionIsUsable());
        assertTrue(report.diagnostics().toString().contains("$.low_ammo_text_on_crosshair.condition"),
                report.diagnostics().toString());
        assertFalse(config.lowAmmo().condition().matches(WeaponHudData.of(0, 30, 0, null, false)));
    }

    @Test
    void theLegacyWhenSpellingAndTheRetiredSlashAreStillUnderstood() throws Exception {
        ValidationReport report = new ValidationReport();

        WeaponHudConfig config = parse("""
                {
                  "low_ammo_text_on_crosshair": { "when": "low_ammo", "threshold": 3 },
                  "elements": {
                    "reserve_ammo": { "showSlash": true },
                    "ammo_counter": { "emptyColor": "#112233", "drop_shadow": true, "digital_style": false }
                  },
                  "padding": { "x_axis": 6, "Y_axis": 7 }
                }
                """, report);

        assertEquals("low_ammo", config.lowAmmo().conditionSource());
        assertTrue(config.lowAmmo().conditionIsUsable());
        assertTrue(config.lowAmmo().condition().matches(WeaponHudData.of(3, 30, 0, null, false)),
                "threshold 3 is an absolute count");
        assertEquals(6, config.paddingX());
        assertEquals(7, config.paddingY());
        assertEquals(0xFF112233, config.ammoCounter().emptyColor());
        assertTrue(config.ammoCounter().dropShadow());
        assertFalse(config.ammoCounter().digitalStyle());
        String all = report.diagnostics().toString();
        assertTrue(all.contains("$.elements.reserve_ammo.showSlash"), all);
        assertTrue(all.contains("retired"), all);
    }

    @Test
    void theFireModeLabelsCanBeRenamedButOnlyForKnownModes() throws Exception {
        ValidationReport report = new ValidationReport();

        WeaponHudConfig config = parse("""
                {
                  "fire_mode_labels": { "single": "SAFE", "auto": "FULL", "laser": "PEW" }
                }
                """, report);

        assertEquals("SAFE", config.fireModeLabels().get("single"));
        assertEquals("FULL", config.fireModeLabels().get("auto"));
        assertEquals("BURST", config.fireModeLabels().get("burst"), "an unnamed mode keeps its default");
        assertFalse(config.fireModeLabels().containsKey("laser"));
        assertTrue(report.diagnostics().toString().contains("$.fire_mode_labels.laser"));
    }

    @Test
    void aBrokenIdentifierFallsBackToTheFileName() throws Exception {
        ValidationReport report = new ValidationReport();

        WeaponHudConfig config = parse("{\"hud_id\": \"Not A Valid Id\"}", report);

        assertEquals("test_pack:test", config.id().toString());
        assertTrue(report.diagnostics().toString().contains("$.hud_id"));
    }

    // ---------------------------------------------------------------- size, transparency and animation

    @Test
    void theShippedNotificationsCarryTheirOwnSizeOpacityAndAnimation() throws Exception {
        WeaponHudConfig config = parse(shipped(SHIPPED_HUD), new ValidationReport());

        WeaponHudConfig.TextBlock reloading = config.reloading();
        assertEquals(2.0, reloading.size(), 1.0E-9);
        assertEquals(100, reloading.transparency());
        WeaponHudConfig.Animation animation = reloading.animation();
        assertTrue(animation.enabled());
        assertEquals(WeaponHudConfig.AnimationType.BLINKING, animation.type());
        assertEquals(1.0, animation.speed(), 1.0E-9);
        assertEquals(0.25, animation.minimumAlpha(), 1.0E-9);
        assertEquals(1.0, animation.maximumAlpha(), 1.0E-9);

        WeaponHudConfig.TextBlock warning = config.lowAmmo().text();
        assertEquals(2.0, warning.size(), 1.0E-9);
        assertEquals(100, warning.transparency());
        assertEquals(WeaponHudConfig.AnimationType.BLINKING, warning.animation().type());
    }

    @Test
    void theShippedElementsEachKeepTheirOwnSizeAndOpacity() throws Exception {
        WeaponHudConfig config = parse(shipped(SHIPPED_HUD), new ValidationReport());

        assertEquals(1.75, config.ammoCounter().size(), 1.0E-9);
        assertEquals(1.0, config.reserveAmmo().size(), 1.0E-9);
        assertEquals(1.0, config.fireMode().size(), 1.0E-9);
        assertEquals(100, config.ammoCounter().transparency());
        assertEquals(100, config.reserveAmmo().transparency());
        assertEquals(100, config.fireMode().transparency());
        assertTrue(config.ammoCounter().digitalStyle(), "the digital style survives the new properties");
        assertTrue(config.reserveAmmo().digitalStyle());
    }

    @Test
    void everyElementAndNotificationCanDifferInSizeAndOpacity() throws Exception {
        ValidationReport report = new ValidationReport();

        WeaponHudConfig config = parse("""
                {
                  "reloading_text": { "size": 3.0, "transparency": 60 },
                  "low_ammo_text_on_crosshair": { "size": 0.5, "transparency": 20 },
                  "elements": {
                    "ammo_counter": { "size": 2.5, "transparency": 90 },
                    "reserve_ammo": { "size": 0.75, "transparency": 40 },
                    "fireModeText": { "size": 1.25, "transparency": 10 }
                  }
                }
                """, report);

        assertTrue(report.diagnostics().isEmpty(), report.diagnostics().toString());
        assertEquals(3.0, config.reloading().size(), 1.0E-9);
        assertEquals(0.5, config.lowAmmo().text().size(), 1.0E-9);
        assertEquals(2.5, config.ammoCounter().size(), 1.0E-9);
        assertEquals(0.75, config.reserveAmmo().size(), 1.0E-9);
        assertEquals(1.25, config.fireMode().size(), 1.0E-9);
        assertEquals(60, config.reloading().transparency());
        assertEquals(20, config.lowAmmo().text().transparency());
        assertEquals(90, config.ammoCounter().transparency());
        assertEquals(40, config.reserveAmmo().transparency());
        assertEquals(10, config.fireMode().transparency());
    }

    @Test
    void anOmittedSizeAndTransparencyUseTheDocumentedDefaults() throws Exception {
        WeaponHudConfig config = parse("""
                {
                  "reloading_text": { "text": "RELOADING" },
                  "elements": { "ammo_counter": { "x": 1 } }
                }
                """, new ValidationReport());

        assertEquals(1.0, config.reloading().size(), 1.0E-9);
        assertEquals(100, config.reloading().transparency());
        assertTrue(config.reloading().animation().isStatic(), "no animation object means static text");
        assertEquals(100, config.ammoCounter().transparency());
        assertEquals(WeaponHudConfig.Element.ammoCounter().size(), config.ammoCounter().size(), 1.0E-9);
    }

    @Test
    void aTransparencyOutsideTheRangeIsClampedAndReported() throws Exception {
        ValidationReport report = new ValidationReport();

        WeaponHudConfig config = parse("""
                {
                  "reloading_text": { "transparency": 150 },
                  "elements": { "ammo_counter": { "transparency": -5 } }
                }
                """, report);

        assertEquals(100, config.reloading().transparency());
        assertEquals(0, config.ammoCounter().transparency());
        String all = report.diagnostics().toString();
        assertTrue(all.contains("$.reloading_text.transparency"), all);
        assertTrue(all.contains("$.elements.ammo_counter.transparency"), all);
        assertTrue(all.contains("100 is used"), all);
        assertTrue(all.contains("0 is used"), all);
    }

    @Test
    void aTransparencyThatIsNotANumberUsesTheDefault() throws Exception {
        ValidationReport report = new ValidationReport();

        WeaponHudConfig config = parse("{\"elements\": {\"ammo_counter\": {\"transparency\": \"half\"}}}", report);

        assertEquals(100, config.ammoCounter().transparency());
        assertTrue(report.diagnostics().toString().contains("$.elements.ammo_counter.transparency"));
    }

    @Test
    void aSizeOutsideTheRangeFallsBackAndIsReported() throws Exception {
        ValidationReport report = new ValidationReport();

        WeaponHudConfig config = parse("""
                {
                  "reloading_text": { "size": 40 },
                  "elements": { "reserve_ammo": { "size": 0.0 } }
                }
                """, report);

        assertEquals(1.0, config.reloading().size(), 1.0E-9);
        assertEquals(WeaponHudConfig.Element.reserveAmmo().size(), config.reserveAmmo().size(), 1.0E-9);
        String all = report.diagnostics().toString();
        assertTrue(all.contains("$.reloading_text.size"), all);
        assertTrue(all.contains("$.elements.reserve_ammo.size"), all);
    }


    @Test
    void everyAnimationTypeIsUnderstood() throws Exception {
        for (WeaponHudConfig.AnimationType type : WeaponHudConfig.AnimationType.values()) {
            ValidationReport report = new ValidationReport();

            WeaponHudConfig config = parse("{\"reloading_text\": {\"animation\": {\"type\": \"" + type.key()
                    + "\"}}}", report);

            assertTrue(report.diagnostics().isEmpty(), type.key() + ": " + report.diagnostics());
            assertEquals(type, config.reloading().animation().type(), type.key());
            assertTrue(config.reloading().animation().enabled(), type.key());
        }
    }

    @Test
    void anUnknownAnimationFallsBackToStaticText() throws Exception {
        ValidationReport report = new ValidationReport();

        WeaponHudConfig config = parse("""
                {
                  "reloading_text": { "animation": { "enabled": true, "type": "nonce" } }
                }
                """, report);

        assertEquals(WeaponHudConfig.AnimationType.NONE, config.reloading().animation().type());
        assertTrue(config.reloading().animation().isStatic(), "an unusable type never animates the notification");
        String all = report.diagnostics().toString();
        assertTrue(all.contains("$.reloading_text.animation.type"), all);
        assertTrue(all.contains("blinking"), "the diagnostic lists the accepted values: " + all);
    }

    @Test
    void anAnimationCanBeDisabled() throws Exception {
        WeaponHudConfig config = parse("""
                {
                  "low_ammo_text_on_crosshair": {
                    "animation": { "enabled": false, "type": "pulse", "speed": 2.0 }
                  }
                }
                """, new ValidationReport());

        assertTrue(config.lowAmmo().text().animation().isStatic());
        assertEquals(WeaponHudConfig.AnimationType.PULSE, config.lowAmmo().text().animation().type(),
                "the declared type is still stored, only the switch is off");
    }

    @Test
    void theTwoNotificationsAnimateIndependently() throws Exception {
        WeaponHudConfig config = parse("""
                {
                  "reloading_text": {
                    "animation": { "type": "blinking", "speed": 1.0, "minimum_alpha": 0.2, "maximum_alpha": 0.9 }
                  },
                  "low_ammo_text_on_crosshair": {
                    "animation": { "type": "slide", "speed": 3.0, "minimum_alpha": 0.0, "maximum_alpha": 0.5 }
                  }
                }
                """, new ValidationReport());

        WeaponHudConfig.Animation reloading = config.reloading().animation();
        WeaponHudConfig.Animation lowAmmo = config.lowAmmo().text().animation();
        assertEquals(WeaponHudConfig.AnimationType.BLINKING, reloading.type());
        assertEquals(WeaponHudConfig.AnimationType.SLIDE, lowAmmo.type());
        assertEquals(1.0, reloading.speed(), 1.0E-9);
        assertEquals(3.0, lowAmmo.speed(), 1.0E-9);
        assertEquals(0.2, reloading.minimumAlpha(), 1.0E-9);
        assertEquals(0.0, lowAmmo.minimumAlpha(), 1.0E-9);
        assertEquals(0.9, reloading.maximumAlpha(), 1.0E-9);
        assertEquals(0.5, lowAmmo.maximumAlpha(), 1.0E-9);
    }

    @Test
    void anAnimationSpeedOutsideTheRangeIsClamped() throws Exception {
        ValidationReport report = new ValidationReport();

        WeaponHudConfig config = parse("""
                {
                  "reloading_text": { "animation": { "type": "pulse", "speed": 0 } }
                }
                """, report);

        assertEquals(WeaponHudConfig.Animation.MIN_SPEED, config.reloading().animation().speed(), 1.0E-9);
        assertTrue(report.diagnostics().toString().contains("$.reloading_text.animation.speed"));
    }

    @Test
    void animationAlphasAreClampedAndSwappedBackTheRightWayRound() throws Exception {
        ValidationReport report = new ValidationReport();

        WeaponHudConfig config = parse("""
                {
                  "reloading_text": {
                    "animation": { "type": "pulse", "minimum_alpha": 1.4, "maximum_alpha": -0.2 }
                  }
                }
                """, report);

        WeaponHudConfig.Animation animation = config.reloading().animation();
        assertEquals(0.0, animation.minimumAlpha(), 1.0E-9);
        assertEquals(1.0, animation.maximumAlpha(), 1.0E-9);
        assertTrue(report.diagnostics().toString().contains("$.reloading_text.animation.minimum_alpha"));
    }

    @Test
    void anUnknownAnimationPropertyIsReported() throws Exception {
        ValidationReport report = new ValidationReport();

        parse("""
                {
                  "reloading_text": { "animation": { "type": "blinking", "easing": "linear" } }
                }
                """, report);

        assertTrue(report.diagnostics().toString().contains("$.reloading_text.animation.easing"),
                report.diagnostics().toString());
    }

    @Test
    void camelCaseAnimationAliasesAreAcceptedToo() throws Exception {
        ValidationReport report = new ValidationReport();

        WeaponHudConfig config = parse("""
                {
                  "reloading_text": {
                    "animation": { "type": "pulse", "minimumAlpha": 0.3, "maximumAlpha": 0.7 }
                  }
                }
                """, report);

        assertEquals(0.3, config.reloading().animation().minimumAlpha(), 1.0E-9);
        assertEquals(0.7, config.reloading().animation().maximumAlpha(), 1.0E-9);
        assertTrue(report.diagnostics().isEmpty(), report.diagnostics().toString());
    }

    // ---------------------------------------------------------------- ads_visibility

    @Test
    void theShippedNotificationsDeclareTheirOwnAdsVisibility() throws Exception {
        WeaponHudConfig config = parse(shipped(SHIPPED_HUD), new ValidationReport());

        WeaponHudConfig.AdsVisibility reloading = config.reloading().adsVisibility();
        assertEquals(WeaponHudConfig.AdsMode.HIDE, reloading.mode());
        assertEquals(25, reloading.transparency());
        assertEquals(0.15, reloading.transitionSpeed(), 1.0E-9);
        assertTrue(reloading.affectsAiming());

        WeaponHudConfig.AdsVisibility warning = config.lowAmmo().text().adsVisibility();
        assertEquals(WeaponHudConfig.AdsMode.FADE, warning.mode(), "the two notifications are configured independently");
        assertEquals(25, warning.transparency());
        assertEquals(0.15, warning.transitionSpeed(), 1.0E-9);
    }

    @Test
    void aMissingAdsVisibilityLeavesAimingWithoutEffect() throws Exception {
        ValidationReport report = new ValidationReport();

        WeaponHudConfig config = parse("""
                {
                  "reloading_text": { "text": "RELOADING" },
                  "low_ammo_text_on_crosshair": { "low_ammo_text": "LOW" }
                }
                """, report);

        assertTrue(report.diagnostics().isEmpty(), report.diagnostics().toString());
        assertEquals(WeaponHudConfig.AdsMode.SHOW, config.reloading().adsVisibility().mode());
        assertEquals(WeaponHudConfig.AdsMode.SHOW, config.lowAmmo().text().adsVisibility().mode());
        assertFalse(config.reloading().adsVisibility().affectsAiming());
    }

    @Test
    void anInvalidAdsModeFallsBackToShow() throws Exception {
        ValidationReport report = new ValidationReport();

        WeaponHudConfig config = parse("""
                {
                  "reloading_text": { "ads_visibility": { "mode": "invisible" } }
                }
                """, report);

        assertEquals(WeaponHudConfig.AdsMode.SHOW, config.reloading().adsVisibility().mode());
        assertFalse(config.reloading().adsVisibility().affectsAiming(), "a typo must never hide a notification");
        String all = report.diagnostics().toString();
        assertTrue(all.contains("$.reloading_text.ads_visibility.mode"), all);
        assertTrue(all.contains("hide"), "the diagnostic lists the accepted values: " + all);
    }

    @Test
    void anAdsVisibilityThatIsNotAnObjectIsIgnored() throws Exception {
        ValidationReport report = new ValidationReport();

        WeaponHudConfig config = parse("{\"reloading_text\": {\"ads_visibility\": true}}", report);

        assertEquals(WeaponHudConfig.AdsMode.SHOW, config.reloading().adsVisibility().mode());
        assertTrue(report.diagnostics().toString().contains("$.reloading_text.ads_visibility"));
    }

    @Test
    void theAdsTransparencyIsClampedLikeEveryOtherTransparency() throws Exception {
        ValidationReport report = new ValidationReport();

        WeaponHudConfig config = parse("""
                {
                  "reloading_text": { "ads_visibility": { "mode": "fade", "transparency": 150 } },
                  "low_ammo_text_on_crosshair": { "ads_visibility": { "mode": "fade", "transparency": -5 } }
                }
                """, report);

        assertEquals(100, config.reloading().adsVisibility().transparency());
        assertEquals(0, config.lowAmmo().text().adsVisibility().transparency());
        String all = report.diagnostics().toString();
        assertTrue(all.contains("$.reloading_text.ads_visibility.transparency"), all);
        assertTrue(all.contains("$.low_ammo_text_on_crosshair.ads_visibility.transparency"), all);
    }

    @Test
    void anOmittedAdsTransparencyUsesTheDocumentedDefault() throws Exception {
        WeaponHudConfig config = parse("""
                {
                  "reloading_text": { "ads_visibility": { "mode": "fade" } }
                }
                """, new ValidationReport());

        assertEquals(WeaponHudConfig.AdsVisibility.DEFAULT_TRANSPARENCY,
                config.reloading().adsVisibility().transparency());
        assertEquals(0.15, config.reloading().adsVisibility().transitionSpeed(), 1.0E-9);
    }

    @Test
    void anInvalidTransitionSpeedFallsBackToTheDocumentedDefault() throws Exception {
        ValidationReport report = new ValidationReport();

        WeaponHudConfig zero = parse("""
                {"reloading_text": {"ads_visibility": {"mode": "hide", "transition_speed": 0}}}
                """, report);
        WeaponHudConfig text = parse("""
                {"low_ammo_text_on_crosshair": {"ads_visibility": {"mode": "hide", "transition_speed": "fast"}}}
                """, report);

        assertEquals(0.15, zero.reloading().adsVisibility().transitionSpeed(), 1.0E-9);
        assertEquals(0.15, text.lowAmmo().text().adsVisibility().transitionSpeed(), 1.0E-9);
        String all = report.diagnostics().toString();
        assertTrue(all.contains("$.reloading_text.ads_visibility.transition_speed"), all);
        assertTrue(all.contains("$.low_ammo_text_on_crosshair.ads_visibility.transition_speed"), all);
    }

    @Test
    void aTransitionSpeedBeyondTheRangeIsClamped() throws Exception {
        ValidationReport report = new ValidationReport();

        WeaponHudConfig config = parse("""
                {"reloading_text": {"ads_visibility": {"mode": "hide", "transition_speed": 99}}}
                """, report);

        assertEquals(WeaponHudConfig.AdsVisibility.MAX_TRANSITION_SECONDS,
                config.reloading().adsVisibility().transitionSpeed(), 1.0E-9);
        assertTrue(report.diagnostics().toString().contains("$.reloading_text.ads_visibility.transition_speed"));
    }

    @Test
    void anUnknownAdsPropertyIsReportedAndTheCamelCaseAliasIsAccepted() throws Exception {
        ValidationReport report = new ValidationReport();

        WeaponHudConfig config = parse("""
                {
                  "reloading_text": {
                    "ads_visibility": { "mode": "fade", "transitionSpeed": 0.4, "easing": "linear" }
                  }
                }
                """, report);

        assertEquals(0.4, config.reloading().adsVisibility().transitionSpeed(), 1.0E-9);
        String all = report.diagnostics().toString();
        assertTrue(all.contains("$.reloading_text.ads_visibility.easing"), all);
        assertFalse(all.contains("transitionSpeed"), "the documented camelCase alias is known: " + all);
    }

    @Test
    void theAdsObjectDoesNotTouchTheElements() throws Exception {
        ValidationReport report = new ValidationReport();

        WeaponHudConfig config = parse("""
                {
                  "reloading_text": { "ads_visibility": { "mode": "hide" } },
                  "elements": {
                    "ammo_counter": { "x": 8, "y": 8, "size": 1.75, "transparency": 100 },
                    "reserve_ammo": { "x": 64, "y": 12, "size": 1.0, "transparency": 100 },
                    "fireModeText": { "enabled": true, "x": 64, "y": 28, "size": 1.0 }
                  }
                }
                """, report);

        assertTrue(report.diagnostics().isEmpty(), report.diagnostics().toString());
        assertEquals(8.0, config.ammoCounter().x(), 1.0E-9);
        assertEquals(1.75, config.ammoCounter().size(), 1.0E-9);
        assertEquals(100, config.ammoCounter().transparency());
        assertEquals(64.0, config.reserveAmmo().x(), 1.0E-9);
        assertEquals(1.0, config.fireMode().size(), 1.0E-9);
    }

    // ---------------------------------------------------------------- minimal documents

    @Test
    void aMinimalDocumentRendersOnlyTheAmmoCounter() throws Exception {
        ValidationReport report = new ValidationReport();

        WeaponHudConfig config = parse("""
                {
                  "enabled_hud": true,
                  "hud_name": "minimal_hud",
                  "hud_id": "arg_pack:minimal_hud",
                  "hud_size": { "size_by_width": 123, "size_by_height": 50 },
                  "hud_location": "bottom_right",
                  "elements": { "ammo_counter": { "enabled": true, "x": 8, "y": 8 } }
                }
                """, report);

        assertTrue(report.diagnostics().isEmpty(), "a minimal document must load cleanly: " + report.diagnostics());
        assertTrue(config.visible());
        assertTrue(config.ammoCounter().enabled(), "the only element the document names");
        assertEquals(8.0, config.ammoCounter().x(), 1.0E-9);
        assertEquals(8.0, config.ammoCounter().y(), 1.0E-9);
        assertEquals(WeaponHudConfig.Element.ammoCounter().size(), config.ammoCounter().size(), 1.0E-9,
                "an omitted property keeps its documented default");
        assertFalse(config.reserveAmmo().enabled(), "unmentioned elements are not drawn");
        assertFalse(config.fireMode().enabled());
        assertFalse(config.reloading().enabled());
        assertFalse(config.lowAmmo().text().enabled());
    }

    @Test
    void aDocumentWithoutAnElementsObjectDrawsNoElements() throws Exception {
        WeaponHudConfig config = parse("{\"enabled_hud\": true}", new ValidationReport());

        assertTrue(config.visible());
        assertFalse(config.ammoCounter().enabled());
        assertFalse(config.reserveAmmo().enabled());
        assertFalse(config.fireMode().enabled());
        assertEquals(WeaponHudConfig.Element.ammoCounter().size(), config.ammoCounter().size(), 1.0E-9,
                "the defaults behind the switch are still the documented ones");
        assertEquals(64.0, config.reserveAmmo().x(), 1.0E-9);
    }

    @Test
    void anEmptyElementsObjectDrawsNoElements() throws Exception {
        WeaponHudConfig config = parse("{\"elements\": {}}", new ValidationReport());

        assertFalse(config.ammoCounter().enabled());
        assertFalse(config.reserveAmmo().enabled());
        assertFalse(config.fireMode().enabled());
    }

    @Test
    void anElementThatSaysEnabledFalseIsNotDrawn() throws Exception {
        WeaponHudConfig config = parse("""
                {
                  "elements": {
                    "ammo_counter": { "enabled": true },
                    "reserve_ammo": { "enabled": false, "x": 40, "y": 14, "size": 1.5 },
                    "fireModeText": { "enabled": false }
                  }
                }
                """, new ValidationReport());

        assertTrue(config.ammoCounter().enabled());
        assertFalse(config.reserveAmmo().enabled());
        assertFalse(config.fireMode().enabled());
        assertEquals(40.0, config.reserveAmmo().x(), 1.0E-9, "its other properties are still parsed");
        assertEquals(1.5, config.reserveAmmo().size(), 1.0E-9);
    }

    @Test
    void anElementThatExistsWithoutAnEnabledSwitchIsDrawn() throws Exception {
        WeaponHudConfig config = parse("""
                {
                  "elements": {
                    "ammo_counter": { "x": 2, "y": 3 },
                    "reserve_ammo": { "x": 30 },
                    "fireModeText": { "y": 20 }
                  }
                }
                """, new ValidationReport());

        assertTrue(config.ammoCounter().enabled(), "an object that is present is drawn unless it says otherwise");
        assertTrue(config.reserveAmmo().enabled());
        assertFalse(config.fireMode().enabled(),
                "fire mode keeps its own documented default, which is off - only an explicit enabled turns it on");
    }

    @Test
    void missingNotificationsAreNotDrawn() throws Exception {
        WeaponHudConfig config = parse("""
                {
                  "reloading_text": { "enabled": false },
                  "low_ammo_text_on_crosshair": { "enabled": false }
                }
                """, new ValidationReport());

        assertFalse(config.reloading().enabled());
        assertFalse(config.lowAmmo().text().enabled());
        assertEquals(WeaponHudConfig.DEFAULT_RELOADING_TEXT, config.reloading().text(),
                "an explicitly disabled block keeps its documented text");
    }

    @Test
    void aNotificationThatExistsIsDrawn() throws Exception {
        WeaponHudConfig config = parse("""
                {
                  "reloading_text": {},
                  "low_ammo_text_on_crosshair": {}
                }
                """, new ValidationReport());

        assertTrue(config.reloading().enabled());
        assertTrue(config.lowAmmo().text().enabled());
        assertTrue(config.lowAmmo().conditionIsUsable(), "the default condition applies to an existing notification");
    }

    @Test
    void theWholeHudCanBeDisabled() throws Exception {
        WeaponHudConfig config = parse("""
                {
                  "enabled_hud": false,
                  "elements": { "ammo_counter": { "enabled": true } }
                }
                """, new ValidationReport());

        assertFalse(config.visible(), "the master switch wins over every element");
        assertTrue(config.ammoCounter().enabled(), "the element keeps its own switch for when the HUD returns");
    }

    @Test
    void theShippedDocumentStillDrawsEverything() throws Exception {
        WeaponHudConfig config = parse(shipped(SHIPPED_HUD), new ValidationReport());

        assertTrue(config.visible());
        assertTrue(config.ammoCounter().enabled());
        assertTrue(config.reserveAmmo().enabled());
        assertTrue(config.fireMode().enabled());
        assertTrue(config.reloading().enabled());
        assertTrue(config.lowAmmo().text().enabled());
    }

    private static WeaponHudConfig parse(String json, ValidationReport report) throws Exception {
        JsonObject root = JsoncReader.parse(json).getAsJsonObject();
        return WeaponHudConfigParser.parse(root, "test_pack", "hud_ui/test.json",
                new ResourceId("test_pack", "test"), report);
    }

    private static String shipped(String resource) throws Exception {
        InputStream stream = WeaponHudConfigTest.class.getClassLoader().getResourceAsStream(resource);
        if (stream != null) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
        Path path = Path.of("src/main/resources", resource);
        if (!Files.exists(path)) {
            path = Path.of("common/src/main/resources", resource);
        }
        return Files.readString(path, StandardCharsets.UTF_8);
    }
}
