package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.gui.font.AttachmentFontMode;
import com.arg_studios.arg_weaponry.config.ArgConfig;
import org.junit.jupiter.api.Test;

/**
 * The attachment interface's font setting: the two modes, their stored ids, and the rule that an unknown value can never
 * leave the screen without a font.
 *
 * <p>The loading itself needs a game client (FreeType, a texture manager and a jar), so what is asserted here is the part
 * that decides behaviour: which mode a configured string resolves to, and that the mode is a screen-local choice rather
 * than a global font change.</p>
 */
class AttachmentFontModeTest {

    @Test
    void theTwoModesCarryTheConfiguredIds() {
        assertEquals("minecraft", AttachmentFontMode.MINECRAFT.id());
        assertEquals("arg_custom", AttachmentFontMode.ARG_CUSTOM.id());
        assertNotEquals(AttachmentFontMode.MINECRAFT, AttachmentFontMode.ARG_CUSTOM);
    }

    @Test
    void theConfiguredStringResolvesToItsMode() {
        assertEquals(AttachmentFontMode.MINECRAFT, AttachmentFontMode.of("minecraft"));
        assertEquals(AttachmentFontMode.ARG_CUSTOM, AttachmentFontMode.of("arg_custom"));
    }

    @Test
    void caseAndWhitespaceDoNotChangeTheMode() {
        assertEquals(AttachmentFontMode.ARG_CUSTOM, AttachmentFontMode.of("  ARG_Custom "));
        assertEquals(AttachmentFontMode.MINECRAFT, AttachmentFontMode.of("Minecraft\n"));
    }

    @Test
    void anUnknownOrMissingValueFallsBackToTheGameFont() {
        assertEquals(AttachmentFontMode.MINECRAFT, AttachmentFontMode.of(null));
        assertEquals(AttachmentFontMode.MINECRAFT, AttachmentFontMode.of(""));
        assertEquals(AttachmentFontMode.MINECRAFT, AttachmentFontMode.of("comic_sans"));
        assertEquals(AttachmentFontMode.MINECRAFT, AttachmentFontMode.of("arg-custom"));
    }

    @Test
    void theToggleAlternatesAndKeepsTheConfigurationInStep() {
        assertEquals(AttachmentFontMode.ARG_CUSTOM, AttachmentFontMode.MINECRAFT.toggled());
        assertEquals(AttachmentFontMode.MINECRAFT, AttachmentFontMode.ARG_CUSTOM.toggled());
        assertTrue(AttachmentFontMode.MINECRAFT.label().length() > 0);
        assertTrue(AttachmentFontMode.ARG_CUSTOM.label().length() > 0);
        assertNotEquals(AttachmentFontMode.MINECRAFT.label(), AttachmentFontMode.ARG_CUSTOM.label());
    }

    @Test
    void theConfigurationNormalisesWhateverItIsGiven() {
        assertEquals(ArgConfig.ATTACHMENTS_FONT_MINECRAFT, ArgConfig.clampFont(null));
        assertEquals(ArgConfig.ATTACHMENTS_FONT_ARG_CUSTOM, ArgConfig.clampFont(" ARG_CUSTOM "));
        assertEquals(ArgConfig.DEFAULT_ATTACHMENTS_FONT, ArgConfig.clampFont("segoe"));
    }

    @Test
    void theDefaultModeIsTheOneTheScreenHadBeforeTheSettingExisted() {
        assertEquals("minecraft", ArgConfig.DEFAULT_ATTACHMENTS_FONT);
        assertEquals(AttachmentFontMode.MINECRAFT, AttachmentFontMode.of(ArgConfig.DEFAULT_ATTACHMENTS_FONT));
    }
}
