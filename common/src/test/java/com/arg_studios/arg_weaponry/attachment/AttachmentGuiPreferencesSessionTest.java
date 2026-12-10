package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentGuiPreferences;
import com.arg_studios.arg_weaponry.attachment.client.gui.font.AttachmentFontMode;
import com.arg_studios.arg_weaponry.config.ArgConfig;
import com.arg_studios.arg_weaponry.config.AttachmentsUiProfile;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Save, Default and Reset on the display-settings popover: sliders preview live, Save persists, Reset restores the last
 * saved snapshot, Default applies the shipped profile.
 */
class AttachmentGuiPreferencesSessionTest {

    private ArgConfig previous;

    @BeforeEach
    void capture() {
        previous = ArgConfig.current();
        ArgConfig.applyAttachmentsUi(0.9D, 1.0D, 0.2D, 0.3D, 0.4D, ArgConfig.ATTACHMENTS_FONT_MINECRAFT, 0.5D);
        AttachmentGuiPreferences.beginSession();
    }

    @AfterEach
    void restore() {
        ArgConfig.applyAttachmentsUi(previous.attachmentsUiScaleValue(), previous.attachmentsElementScaleValue(),
                previous.attachmentsTextureOpacityValue(), previous.attachmentsBackgroundOpacityValue(),
                previous.attachmentsElementOpacityValue(), previous.attachmentsFontValue(),
                previous.attachmentsSoundVolumeValue());
        AttachmentGuiPreferences.beginSession();
    }

    @Test
    void aSliderEditIsLiveAndMarkedUnsaved() {
        AttachmentGuiPreferences.setScale(0.7F);

        assertEquals(0.7D, ArgConfig.attachmentsUiScale(), 0.0001D);
        assertTrue(AttachmentGuiPreferences.unsaved());
    }

    @Test
    void resetRestoresTheValuesCapturedWhenTheScreenOpened() {
        AttachmentGuiPreferences.setScale(0.55F);
        AttachmentGuiPreferences.setElementOpacity(0.2F);
        AttachmentGuiPreferences.reset();

        assertEquals(0.9D, ArgConfig.attachmentsUiScale(), 0.0001D);
        assertEquals(0.4D, ArgConfig.attachmentsElementOpacity(), 0.0001D);
        assertFalse(AttachmentGuiPreferences.unsaved());
    }

    @Test
    void defaultAppliesTheShippedProfileWithoutClearingTheSavedSnapshot() {
        AttachmentsUiProfile.Values shipped = AttachmentsUiProfile.shipped();
        AttachmentGuiPreferences.setScale(0.55F);
        AttachmentGuiPreferences.applyDefaults();

        assertEquals(shipped.scale(), ArgConfig.attachmentsUiScale(), 0.0001D);
        assertEquals(shipped.elementScale(), ArgConfig.attachmentsElementScale(), 0.0001D);
        assertEquals(shipped.textureOpacity(), ArgConfig.attachmentsTextureOpacity(), 0.0001D);
        assertEquals(shipped.backgroundOpacity(), ArgConfig.attachmentsBackgroundOpacity(), 0.0001D);
        assertEquals(shipped.elementOpacity(), ArgConfig.attachmentsElementOpacity(), 0.0001D);
        assertEquals(shipped.font(), ArgConfig.attachmentsFont());
        assertEquals(shipped.soundVolume(), ArgConfig.attachmentsSoundVolume(), 0.0001D);
        assertTrue(AttachmentGuiPreferences.unsaved(), "Default is a preview until Save");

        AttachmentGuiPreferences.reset();
        assertEquals(0.9D, ArgConfig.attachmentsUiScale(), 0.0001D);
    }

    @Test
    void saveMakesTheLiveValuesTheNewResetTarget() {
        AttachmentGuiPreferences.setScale(0.75F);
        AttachmentGuiPreferences.save();

        assertFalse(AttachmentGuiPreferences.unsaved());
        AttachmentGuiPreferences.setScale(0.55F);
        AttachmentGuiPreferences.reset();
        assertEquals(0.75D, ArgConfig.attachmentsUiScale(), 0.0001D);
    }

    @Test
    void discardUnsavedRestoresTheLastSavedValues() {
        AttachmentGuiPreferences.setFontMode(AttachmentFontMode.ARG_CUSTOM);
        assertEquals(ArgConfig.ATTACHMENTS_FONT_ARG_CUSTOM, ArgConfig.attachmentsFont());
        AttachmentGuiPreferences.discardUnsaved();

        assertEquals(ArgConfig.ATTACHMENTS_FONT_MINECRAFT, ArgConfig.attachmentsFont());
        assertFalse(AttachmentGuiPreferences.unsaved());
    }
}
