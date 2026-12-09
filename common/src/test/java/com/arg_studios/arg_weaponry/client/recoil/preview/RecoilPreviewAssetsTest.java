package com.arg_studios.arg_weaponry.client.recoil.preview;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;

/**
 * Every recoil-previewer chrome texture is shipped under the mod namespace, not a content pack.
 */
class RecoilPreviewAssetsTest {

    private static final String ROOT = "assets/arg_weaponry/textures/gui/recoil_previewer/";
    private static final String[] NAMES = {
            "panel", "dropdown", "button", "button_hover", "button_selected", "button_disabled",
            "slider_track", "slider_thumb", "list_highlight", "settings", "settings_hover"
    };

    @Test
    void everyDeclaredTextureIsShippedAndReadable() throws Exception {
        for (String name : NAMES) {
            String resource = ROOT + name + ".png";
            try (InputStream in = getClass().getClassLoader().getResourceAsStream(resource)) {
                assertNotNull(in, "missing GUI texture: " + resource);
                BufferedImage image = ImageIO.read(in);
                assertNotNull(image, "unreadable GUI texture: " + resource);
                assertTrue(image.getWidth() > 0 && image.getHeight() > 0, "empty GUI texture: " + resource);
            }
        }
    }
}
