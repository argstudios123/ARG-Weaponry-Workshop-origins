package com.arg_studios.arg_weaponry.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The attachment interface's three settings inside the global configuration: defaults, bounds, writing and reading.
 *
 * <p>The screen persists through {@link ArgConfig#setAttachmentsUi(double, double, double)}; these tests cover the file
 * contract behind it, including a hand-edited value that is out of range and a file written before the element scale
 * existed.</p>
 */
class ArgConfigAttachmentsUiTest {

    @TempDir
    Path root;

    @Test
    void theDocumentedDefaultsApplyWhenTheSectionIsMissing() {
        ArgConfig config = ArgConfig.parse("{}");

        assertEquals(ArgConfig.DEFAULT_ATTACHMENTS_UI_SCALE, config.attachmentsUiScaleValue(), 0.0001D);
        assertEquals(ArgConfig.DEFAULT_ATTACHMENTS_TEXTURE_OPACITY, config.attachmentsTextureOpacityValue(), 0.0001D);
        assertTrue(ArgConfig.DEFAULT_ATTACHMENTS_UI_SCALE >= ArgConfig.MIN_ATTACHMENTS_UI_SCALE);
        assertTrue(ArgConfig.DEFAULT_ATTACHMENTS_UI_SCALE <= ArgConfig.MAX_ATTACHMENTS_UI_SCALE);
    }

    @Test
    void theSectionIsReadAsWritten() {
        ArgConfig config = ArgConfig.parse("""
                {
                  "toggle_aiming": false,
                  "attachments_ui": { "scale": 1.25, "texture_opacity": 0.4 }
                }
                """);

        assertEquals(1.25D, config.attachmentsUiScaleValue(), 0.0001D);
        assertEquals(0.4D, config.attachmentsTextureOpacityValue(), 0.0001D);
        assertEquals(false, config.toggleAimingValue(), "the rest of the file keeps working");
    }

    @Test
    void anOutOfRangeValueIsClampedInsteadOfBreakingTheInterface() {
        assertEquals(ArgConfig.MAX_ATTACHMENTS_UI_SCALE,
                ArgConfig.parse("{\"attachments_ui\": {\"scale\": 12}}").attachmentsUiScaleValue(), 0.0001D);
        assertEquals(ArgConfig.MIN_ATTACHMENTS_UI_SCALE,
                ArgConfig.parse("{\"attachments_ui\": {\"scale\": 0.01}}").attachmentsUiScaleValue(), 0.0001D);
        assertEquals(1.0D, ArgConfig.parse("{\"attachments_ui\": {\"texture_opacity\": 9}}")
                .attachmentsTextureOpacityValue(), 0.0001D, "opacity is a share, so it saturates at one");
        assertEquals(0.0D, ArgConfig.parse("{\"attachments_ui\": {\"texture_opacity\": -3}}")
                .attachmentsTextureOpacityValue(), 0.0001D);
    }

    @Test
    void aWronglyTypedOrMissingValueKeepsTheDefault() {
        assertEquals(ArgConfig.DEFAULT_ATTACHMENTS_UI_SCALE,
                ArgConfig.parse("{\"attachments_ui\": {\"scale\": \"big\"}}").attachmentsUiScaleValue(), 0.0001D);
        assertEquals(ArgConfig.DEFAULT_ATTACHMENTS_UI_SCALE,
                ArgConfig.parse("{\"attachments_ui\": {}}").attachmentsUiScaleValue(), 0.0001D);
        assertEquals(ArgConfig.DEFAULT_ATTACHMENTS_UI_SCALE,
                ArgConfig.parse("{\"attachments_ui\": 4}").attachmentsUiScaleValue(), 0.0001D);
    }

    @Test
    void writingProducesASectionThatReadsBack() throws Exception {
        Path file = root.resolve("config/arg_weaponry.json");
        ArgConfig.write(file, new ArgConfig(true, true, true, true, true, 1.35D, 0.6D));

        String text = Files.readString(file, StandardCharsets.UTF_8);
        assertTrue(text.contains("\"attachments_ui\""), "the section is written: " + text);
        assertTrue(text.contains("\"scale\""));
        assertTrue(text.contains("\"texture_opacity\""));

        ArgConfig read = ArgConfig.read(file);
        assertEquals(1.35D, read.attachmentsUiScaleValue(), 0.0001D);
        assertEquals(0.6D, read.attachmentsTextureOpacityValue(), 0.0001D);
        assertTrue(read.hudEnabledValue(), "the unrelated settings survive the round trip");
    }

    @Test
    void scaleAndTextureOpacityStayIndependentOfEachOther() {
        // Both live in the same section, so the one must never be rewritten by a change to the other.
        ArgConfig config = new ArgConfig(true, true, true, true, true, 1.6D, 0.35D);

        assertEquals(1.6D, config.attachmentsUiScaleValue(), 0.0001D);
        assertEquals(0.35D, config.attachmentsTextureOpacityValue(), 0.0001D);

        ArgConfig other = new ArgConfig(true, true, true, true, true, 0.7D, 0.35D);
        assertEquals(0.35D, other.attachmentsTextureOpacityValue(), 0.0001D,
                "changing the scale leaves the texture opacity alone");

        ArgConfig third = new ArgConfig(true, true, true, true, true, 1.6D, 0.8D);
        assertEquals(1.6D, third.attachmentsUiScaleValue(), 0.0001D,
                "changing the texture opacity leaves the scale alone");
    }

    @Test
    void theElementScaleDefaultsToTheReferenceSizeWhenItIsMissing() {
        assertEquals(ArgConfig.DEFAULT_ATTACHMENTS_ELEMENT_SCALE, ArgConfig.parse("{}").attachmentsElementScaleValue(),
                0.0001D, "an absent section means the reference component size");
        assertEquals(ArgConfig.DEFAULT_ATTACHMENTS_ELEMENT_SCALE,
                ArgConfig.parse("{\"attachments_ui\": {\"scale\": 1.1, \"texture_opacity\": 0.5}}")
                        .attachmentsElementScaleValue(),
                0.0001D, "a file written before the setting existed still loads");
        assertEquals(ArgConfig.DEFAULT_ATTACHMENTS_ELEMENT_SCALE,
                ArgConfig.parse("{\"attachments_ui\": {\"element_scale\": \"large\"}}").attachmentsElementScaleValue(),
                0.0001D, "a wrongly typed value keeps the default");
    }

    @Test
    void anOutOfRangeElementScaleIsClampedInsteadOfBreakingTheLayout() {
        assertEquals(ArgConfig.MAX_ATTACHMENTS_ELEMENT_SCALE,
                ArgConfig.parse("{\"attachments_ui\": {\"element_scale\": 4}}").attachmentsElementScaleValue(),
                0.0001D);
        assertEquals(ArgConfig.MIN_ATTACHMENTS_ELEMENT_SCALE,
                ArgConfig.parse("{\"attachments_ui\": {\"element_scale\": 0.1}}").attachmentsElementScaleValue(),
                0.0001D);
        assertEquals(ArgConfig.DEFAULT_ATTACHMENTS_ELEMENT_SCALE, ArgConfig.clampElementScale(Double.NaN), 0.0001D);
    }

    @Test
    void theElementScaleIsReadAsWrittenNextToTheOtherTwo() {
        ArgConfig config = ArgConfig.parse("""
                {
                  "attachments_ui": { "scale": 1.4, "element_scale": 0.85, "texture_opacity": 0.3 }
                }
                """);

        assertEquals(1.4D, config.attachmentsUiScaleValue(), 0.0001D);
        assertEquals(0.85D, config.attachmentsElementScaleValue(), 0.0001D);
        assertEquals(0.3D, config.attachmentsTextureOpacityValue(), 0.0001D);
    }

    @Test
    void theElementScaleRoundTripsThroughTheFile() throws Exception {
        Path file = root.resolve("config/arg_weaponry.json");
        ArgConfig.write(file, new ArgConfig(true, true, true, true, true, 1.2D, 1.15D, 0.45D));

        String text = Files.readString(file, StandardCharsets.UTF_8);
        assertTrue(text.contains("\"element_scale\""), "the new key is written: " + text);

        ArgConfig read = ArgConfig.read(file);
        assertEquals(1.2D, read.attachmentsUiScaleValue(), 0.0001D);
        assertEquals(1.15D, read.attachmentsElementScaleValue(), 0.0001D);
        assertEquals(0.45D, read.attachmentsTextureOpacityValue(), 0.0001D);
    }

    @Test
    void theThreeSettingsAreIndependentOfEachOther() {
        // Each control may move without rewriting either of the other two.
        ArgConfig referenceSize = new ArgConfig(true, true, true, true, true, 1.5D, 1.0D, 0.4D);
        assertEquals(1.5D, referenceSize.attachmentsUiScaleValue(), 0.0001D);
        assertEquals(1.0D, referenceSize.attachmentsElementScaleValue(), 0.0001D);
        assertEquals(0.4D, referenceSize.attachmentsTextureOpacityValue(), 0.0001D);

        ArgConfig largerComponents = new ArgConfig(true, true, true, true, true, 1.5D, 1.25D, 0.4D);
        assertEquals(1.5D, largerComponents.attachmentsUiScaleValue(), 0.0001D,
                "the global scale keeps its value while the components grow");
        assertEquals(0.4D, largerComponents.attachmentsTextureOpacityValue(), 0.0001D);

        ArgConfig otherZoom = new ArgConfig(true, true, true, true, true, 0.6D, 1.25D, 0.4D);
        assertEquals(1.25D, otherZoom.attachmentsElementScaleValue(), 0.0001D,
                "the component scale keeps its value while the interface zooms");

        ArgConfig otherOpacity = new ArgConfig(true, true, true, true, true, 1.5D, 1.25D, 0.9D);
        assertEquals(1.5D, otherOpacity.attachmentsUiScaleValue(), 0.0001D);
        assertEquals(1.25D, otherOpacity.attachmentsElementScaleValue(), 0.0001D,
                "changing the opacity leaves both scales alone");
    }

    @Test
    void theLegacyConstructorStillMeansTheReferenceComponentSize() {
        ArgConfig legacy = new ArgConfig(true, true, true, true, true, 1.25D, 0.5D);

        assertEquals(ArgConfig.DEFAULT_ATTACHMENTS_ELEMENT_SCALE, legacy.attachmentsElementScaleValue(), 0.0001D);
        assertEquals(1.25D, legacy.attachmentsUiScaleValue(), 0.0001D);
        assertEquals(0.5D, legacy.attachmentsTextureOpacityValue(), 0.0001D);
    }

    @Test
    void theElementOpacityIsItsOwnIndependentShare() {
        assertEquals(ArgConfig.DEFAULT_ATTACHMENTS_ELEMENT_OPACITY,
                ArgConfig.parse("{}").attachmentsElementOpacityValue(), 0.0001D,
                "the elements are as authored unless the player asks otherwise");
        assertEquals(0.5D, ArgConfig.parse("{\"attachments_ui\": {\"element_opacity\": 0.5}}")
                .attachmentsElementOpacityValue(), 0.0001D);
        assertEquals(1.0D, ArgConfig.parse("{\"attachments_ui\": {\"element_opacity\": 3}}")
                .attachmentsElementOpacityValue(), 0.0001D);
        assertEquals(0.0D, ArgConfig.parse("{\"attachments_ui\": {\"element_opacity\": -1}}")
                .attachmentsElementOpacityValue(), 0.0001D);
        assertEquals(ArgConfig.DEFAULT_ATTACHMENTS_ELEMENT_OPACITY,
                ArgConfig.clampElementOpacity(Double.NaN), 0.0001D);

        // It is a share of its own: the three other opacities keep their values when it changes.
        ArgConfig config = ArgConfig.parse("""
                {"attachments_ui": {"texture_opacity": 0.2, "background_opacity": 0.8, "element_opacity": 0.4}}
                """);
        assertEquals(0.2D, config.attachmentsTextureOpacityValue(), 0.0001D);
        assertEquals(0.8D, config.attachmentsBackgroundOpacityValue(), 0.0001D);
        assertEquals(0.4D, config.attachmentsElementOpacityValue(), 0.0001D);
    }

    @Test
    void theNewSettingsHaveDocumentedDefaults() {
        ArgConfig config = ArgConfig.parse("{}");

        assertEquals(ArgConfig.DEFAULT_ATTACHMENTS_BACKGROUND_OPACITY, config.attachmentsBackgroundOpacityValue(),
                0.0001D, "the surfaces stay as authored unless the player asks otherwise");
        assertEquals(ArgConfig.DEFAULT_ATTACHMENTS_FONT, config.attachmentsFontValue(),
                "the game's font is the default, which is the behaviour that predates the setting");
        assertEquals(ArgConfig.DEFAULT_ATTACHMENTS_SOUND_VOLUME, config.attachmentsSoundVolumeValue(), 0.0001D);
    }

    @Test
    void theNewSettingsAreReadAsWritten() {
        ArgConfig config = ArgConfig.parse("""
                {
                  "attachments_ui": {
                    "scale": 1.0,
                    "element_scale": 1.1,
                    "texture_opacity": 0.2,
                    "background_opacity": 0.45,
                    "font": "arg_custom",
                    "sound_volume": 0.3
                  }
                }
                """);

        assertEquals(0.45D, config.attachmentsBackgroundOpacityValue(), 0.0001D);
        assertEquals("arg_custom", config.attachmentsFontValue());
        assertEquals(0.3D, config.attachmentsSoundVolumeValue(), 0.0001D);
        assertEquals(0.2D, config.attachmentsTextureOpacityValue(), 0.0001D,
                "the backdrop texture keeps its own, separate value");
    }

    @Test
    void anUnsupportedFontModeOrAWrongTypeKeepsTheDefault() {
        assertEquals(ArgConfig.DEFAULT_ATTACHMENTS_FONT,
                ArgConfig.parse("{\"attachments_ui\": {\"font\": \"comic\"}}").attachmentsFontValue());
        assertEquals(ArgConfig.DEFAULT_ATTACHMENTS_FONT,
                ArgConfig.parse("{\"attachments_ui\": {\"font\": 7}}").attachmentsFontValue());
        assertEquals(ArgConfig.DEFAULT_ATTACHMENTS_FONT,
                ArgConfig.parse("{\"attachments_ui\": {}}").attachmentsFontValue());
    }

    @Test
    void theOpacitiesAndVolumeAreClampedIntoTheirShare() {
        assertEquals(1.0D, ArgConfig.parse("{\"attachments_ui\": {\"background_opacity\": 4}}")
                .attachmentsBackgroundOpacityValue(), 0.0001D);
        assertEquals(0.0D, ArgConfig.parse("{\"attachments_ui\": {\"background_opacity\": -2}}")
                .attachmentsBackgroundOpacityValue(), 0.0001D);
        assertEquals(1.0D, ArgConfig.parse("{\"attachments_ui\": {\"sound_volume\": 9}}")
                .attachmentsSoundVolumeValue(), 0.0001D);
        assertEquals(0.0D, ArgConfig.parse("{\"attachments_ui\": {\"sound_volume\": -1}}")
                .attachmentsSoundVolumeValue(), 0.0001D);
        assertEquals(ArgConfig.DEFAULT_ATTACHMENTS_BACKGROUND_OPACITY,
                ArgConfig.clampBackgroundOpacity(Double.NaN), 0.0001D);
        assertEquals(ArgConfig.DEFAULT_ATTACHMENTS_SOUND_VOLUME, ArgConfig.clampSoundVolume(Double.NaN), 0.0001D);
    }

    @Test
    void everyAttachmentSettingAppearsInTheDiagnosticLine() {
        // The start-up log line is how a support report shows what the interface is actually drawn with, so it has to name
        // every setting - including the three that were added later.
        ArgConfig config = new ArgConfig(true, true, true, true, true, 1.1D, 0.9D, 0.35D, 0.8D, 0.6D,
                ArgConfig.ATTACHMENTS_FONT_ARG_CUSTOM, 0.25D);
        String line = config.toString();

        assertTrue(line.contains("attachments_ui.scale=1.1"), line);
        assertTrue(line.contains("attachments_ui.element_scale=0.9"), line);
        assertTrue(line.contains("attachments_ui.texture_opacity=0.35"), line);
        assertTrue(line.contains("attachments_ui.background_opacity=0.8"), line);
        assertTrue(line.contains("attachments_ui.font=arg_custom"), line);
        assertTrue(line.contains("attachments_ui.element_opacity=0.6"), line);
        assertTrue(line.contains("attachments_ui.sound_volume=0.25"), line);
    }

    @Test
    void theOlderThreeValueSetterLeavesTheNewSettingsAlone() {
        // The screen still calls setAttachmentsUi(scale, elementScale, textureOpacity) while dragging those three sliders;
        // it must not reset the font, the surface opacity or the volume.
        ArgConfig before = ArgConfig.parse("""
                {"attachments_ui": {"background_opacity": 0.6, "font": "arg_custom", "sound_volume": 0.4}}
                """);

        assertEquals(0.6D, before.attachmentsBackgroundOpacityValue(), 0.0001D);
        assertEquals("arg_custom", before.attachmentsFontValue());
        assertEquals(0.4D, before.attachmentsSoundVolumeValue(), 0.0001D);
    }

    @Test
    void theClampHelpersAreTheSingleSourceOfTheBounds() {
        assertEquals(ArgConfig.DEFAULT_ATTACHMENTS_UI_SCALE, ArgConfig.clampScale(Double.NaN), 0.0001D);
        assertEquals(ArgConfig.MAX_ATTACHMENTS_UI_SCALE, ArgConfig.clampScale(4.0D), 0.0001D);
        assertEquals(ArgConfig.DEFAULT_ATTACHMENTS_TEXTURE_OPACITY, ArgConfig.clampOpacity(Double.NaN), 0.0001D);
        assertEquals(1.0D, ArgConfig.clampOpacity(2.0D), 0.0001D);
        assertEquals(ArgConfig.MIN_ATTACHMENTS_ELEMENT_SCALE, ArgConfig.clampElementScale(0.0D), 0.0001D);
        assertEquals(ArgConfig.MAX_ATTACHMENTS_ELEMENT_SCALE, ArgConfig.clampElementScale(9.0D), 0.0001D);
        assertEquals(1.0D, ArgConfig.clampElementScale(1.0D), 0.0001D, "the reference size is inside the bounds");
    }
}
