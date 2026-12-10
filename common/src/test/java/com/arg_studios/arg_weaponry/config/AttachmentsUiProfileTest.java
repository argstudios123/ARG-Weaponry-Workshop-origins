package com.arg_studios.arg_weaponry.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The shipped attachment display profile: the resource the Default button and a first-time install read, and the file
 * the Profile button writes.
 */
class AttachmentsUiProfileTest {

    @TempDir
    Path root;

    @Test
    void theShippedResourceMatchesTheDocumentedDefaults() {
        AttachmentsUiProfile.Values shipped = AttachmentsUiProfile.shipped();

        assertEquals(ArgConfig.DEFAULT_ATTACHMENTS_UI_SCALE, shipped.scale(), 0.0001D);
        assertEquals(ArgConfig.DEFAULT_ATTACHMENTS_ELEMENT_SCALE, shipped.elementScale(), 0.0001D);
        assertEquals(ArgConfig.DEFAULT_ATTACHMENTS_TEXTURE_OPACITY, shipped.textureOpacity(), 0.0001D);
        assertEquals(ArgConfig.DEFAULT_ATTACHMENTS_BACKGROUND_OPACITY, shipped.backgroundOpacity(), 0.0001D);
        assertEquals(ArgConfig.DEFAULT_ATTACHMENTS_ELEMENT_OPACITY, shipped.elementOpacity(), 0.0001D);
        assertEquals(ArgConfig.DEFAULT_ATTACHMENTS_FONT, shipped.font());
        assertEquals(ArgConfig.DEFAULT_ATTACHMENTS_SOUND_VOLUME, shipped.soundVolume(), 0.0001D);
    }

    @Test
    void aFirstTimeInstallUsesTheShippedProfile() {
        ArgConfig config = ArgConfig.defaults();

        assertEquals(0.62D, config.attachmentsUiScaleValue(), 0.0001D);
        assertEquals(1.05D, config.attachmentsElementScaleValue(), 0.0001D);
        assertEquals(0.80D, config.attachmentsTextureOpacityValue(), 0.0001D);
        assertEquals(0.56D, config.attachmentsBackgroundOpacityValue(), 0.0001D);
        assertEquals(0.58D, config.attachmentsElementOpacityValue(), 0.0001D);
        assertEquals("minecraft", config.attachmentsFontValue());
        assertEquals(0.70D, config.attachmentsSoundVolumeValue(), 0.0001D);
    }

    @Test
    void missingKeysInAHandEditedFileKeepTheShippedDefaults() {
        ArgConfig config = ArgConfig.parse("{}");

        assertEquals(ArgConfig.DEFAULT_ATTACHMENTS_UI_SCALE, config.attachmentsUiScaleValue(), 0.0001D);
        assertEquals(ArgConfig.DEFAULT_ATTACHMENTS_ELEMENT_SCALE, config.attachmentsElementScaleValue(), 0.0001D);
        assertEquals(ArgConfig.DEFAULT_ATTACHMENTS_TEXTURE_OPACITY, config.attachmentsTextureOpacityValue(), 0.0001D);
    }

    @Test
    void fromJsonFillsMissingKeysFromTheFallback() {
        JsonObject root = JsonParser.parseString("{\"scale\": 1.2}").getAsJsonObject();
        AttachmentsUiProfile.Values values = AttachmentsUiProfile.Values.fromJson(root);

        assertEquals(1.2D, values.scale(), 0.0001D);
        assertEquals(ArgConfig.DEFAULT_ATTACHMENTS_ELEMENT_SCALE, values.elementScale(), 0.0001D);
        assertEquals(ArgConfig.DEFAULT_ATTACHMENTS_FONT, values.font());
    }

    @Test
    void applyingLiveValuesDoesNotRequireAConfigFile() {
        ArgConfig before = ArgConfig.current();
        try {
            ArgConfig.applyAttachmentsUi(0.7D, 1.1D, 0.3D, 0.4D, 0.5D, ArgConfig.ATTACHMENTS_FONT_ARG_CUSTOM, 0.2D);

            assertEquals(0.7D, ArgConfig.attachmentsUiScale(), 0.0001D);
            assertEquals(1.1D, ArgConfig.attachmentsElementScale(), 0.0001D);
            assertEquals(0.3D, ArgConfig.attachmentsTextureOpacity(), 0.0001D);
            assertEquals(0.4D, ArgConfig.attachmentsBackgroundOpacity(), 0.0001D);
            assertEquals(0.5D, ArgConfig.attachmentsElementOpacity(), 0.0001D);
            assertEquals(ArgConfig.ATTACHMENTS_FONT_ARG_CUSTOM, ArgConfig.attachmentsFont());
            assertEquals(0.2D, ArgConfig.attachmentsSoundVolume(), 0.0001D);
        } finally {
            ArgConfig.applyAttachmentsUi(before.attachmentsUiScaleValue(), before.attachmentsElementScaleValue(),
                    before.attachmentsTextureOpacityValue(), before.attachmentsBackgroundOpacityValue(),
                    before.attachmentsElementOpacityValue(), before.attachmentsFontValue(),
                    before.attachmentsSoundVolumeValue());
        }
    }

    @Test
    void aProfileRoundTripThroughJsonKeepsEveryField() throws Exception {
        AttachmentsUiProfile.Values original = new AttachmentsUiProfile.Values(0.85D, 1.15D, 0.4D, 0.5D, 0.6D,
                ArgConfig.ATTACHMENTS_FONT_ARG_CUSTOM, 0.25D);
        Path file = root.resolve("display_profile.json");
        Files.writeString(file, original.toJson().toString(), StandardCharsets.UTF_8);

        JsonObject parsed = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
        AttachmentsUiProfile.Values read = AttachmentsUiProfile.Values.fromJson(parsed);

        assertEquals(original.scale(), read.scale(), 0.0001D);
        assertEquals(original.elementScale(), read.elementScale(), 0.0001D);
        assertEquals(original.textureOpacity(), read.textureOpacity(), 0.0001D);
        assertEquals(original.backgroundOpacity(), read.backgroundOpacity(), 0.0001D);
        assertEquals(original.elementOpacity(), read.elementOpacity(), 0.0001D);
        assertEquals(original.font(), read.font());
        assertEquals(original.soundVolume(), read.soundVolume(), 0.0001D);
        assertNotEquals(ArgConfig.ATTACHMENTS_FONT_MINECRAFT, read.font());
        assertTrue(parsed.has("font"));
    }
}
