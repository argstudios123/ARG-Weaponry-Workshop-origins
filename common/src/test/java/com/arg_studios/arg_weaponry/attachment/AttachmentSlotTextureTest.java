package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

/**
 * Every shipped attachment display that names a {@code slot} texture actually ships that PNG.
 */
class AttachmentSlotTextureTest {

    private static final String PACK = "assets/arg_weaponry/weapon_packs/arg_default_pack/assets/arg_pack";

    @Test
    void everyDeclaredAttachmentSlotTextureExistsAndIsSquare() throws Exception {
        URL displayRoot = getClass().getClassLoader().getResource(PACK + "/display/attachments");
        assertNotNull(displayRoot, "the shipped pack's attachment display folder must be on the test classpath");
        Path root = Path.of(displayRoot.toURI());
        int checked = 0;
        try (Stream<Path> files = Files.walk(root)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".json")).toList()) {
                JsonObject document = JsoncReader.parse(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
                if (!document.has("slot")) {
                    continue;
                }
                String slot = document.get("slot").getAsString();
                String[] parts = slot.split(":", 2);
                assertTrue(parts.length == 2, "slot id '" + slot + "' in " + file.getFileName());
                String resource = PACK + "/textures/" + parts[1] + ".png";
                try (InputStream in = getClass().getClassLoader().getResourceAsStream(resource)) {
                    assertNotNull(in, "missing slot texture " + resource + " declared by " + file.getFileName());
                    BufferedImage image = ImageIO.read(in);
                    assertNotNull(image, "unreadable slot texture " + resource);
                    assertTrue(image.getWidth() >= 32 && image.getHeight() >= 32, resource + " is too small for a slot icon");
                    assertTrue(image.getWidth() == image.getHeight(), resource + " must be square");
                    assertTrue(image.getTransparency() != java.awt.Transparency.OPAQUE,
                            resource + " needs an alpha channel");
                }
                checked++;
            }
        }
        assertTrue(checked >= 4, "the default pack declares at least the four shipped attachment slot icons");
    }
}
