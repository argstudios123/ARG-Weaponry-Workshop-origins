package com.arg_studios.arg_weaponry.weapon.effects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.awt.image.BufferedImage;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

/**
 * Guards the shipped effect documents and sprite lists.
 *
 * <p>These are the files a player actually runs with, and the reference a gunpack creator copies. The test pins the values
 * that make the effects look like vanilla: one foam disk per impact, one sixteen-frame splash animation, individual
 * droplets with real velocity and gravity, a small buoyant bubble, and consecutive animation frames whose PNGs exist.</p>
 */
class ShippedEnvironmentalEffectsTest {

    private static final String PACK_DIRECTORY = "assets/arg_weaponry/weapon_packs/arg_default_pack";
    private static final String EFFECTS_DIRECTORY = "assets/arg_pack/effects/environmental_effects";
    private static final String PARTICLES_DIRECTORY = "assets/arg_pack/particles";

    /** The four 4x4 pixel-art sheets: one droplet sheet and one splash sheet per fluid. */
    private static final List<String> FLUID_SHEETS =
            List.of("water_splash", "water_droplet", "lava_splash", "lava_droplet");

    @Test
    void theShippedWaterSplashIsAFoamDiskAnAnimatedCrownAndDroplets() throws Exception {
        WaterEffects water = EffectDefinitionParser.parseWater("arg_default_pack",
                EFFECTS_DIRECTORY + "/water_effects.json",
                document(packRoot().resolve(EFFECTS_DIRECTORY).resolve("water_effects.json")),
                new ValidationReport());

        WaterEffects.SurfaceImpact surface = water.surfaceImpact();
        ParticleSpec foam = surface.foam();
        assertEquals("arg_pack:water_foam", foam.particle());
        assertEquals(1, foam.count(), "one foam disk per impact");
        assertEquals(0.0D, foam.velocity(), "the disk stays on the surface");
        assertEquals(22, foam.lifetime());
        assertEquals(ParticleSpec.Animation.FIRST, foam.animation(), "the foam sheet is a single static texture");

        ParticleSpec splash = surface.splash();
        assertEquals("arg_pack:water_splash", splash.particle());
        assertEquals(1, splash.count(), "the crown is one sixteen-frame animation");
        assertEquals(0.02D, splash.spread(), "it stays at the impact point");
        assertEquals(0.0D, splash.velocity(), "the animation carries the motion, not the quad");
        assertEquals(2.8D, splash.scale());
        assertEquals(16, splash.lifetime(), "one tick per animation frame");
        assertEquals(0.0D, splash.gravity());
        assertEquals(ParticleSpec.Animation.AGE, splash.animation());

        ParticleSpec droplets = surface.droplets();
        assertEquals("arg_pack:water_droplet", droplets.particle());
        assertEquals(10, droplets.count(), "the splash throws a handful of individual droplets");
        assertEquals(0.65D, droplets.scale(), "droplets are larger than the foam grain but still small");
        assertTrue(droplets.velocity() > 0.0D, "the droplets are thrown up and outward");
        assertTrue(droplets.gravity() > 0.0D, "the droplets fall back down");
        assertEquals(ParticleSpec.Animation.RANDOM, droplets.animation(),
                "every droplet keeps one of the sixteen shapes");
    }

    @Test
    void theShippedBubbleIsSmallAndBuoyant() throws Exception {
        WaterEffects water = EffectDefinitionParser.parseWater("arg_default_pack",
                EFFECTS_DIRECTORY + "/water_effects.json",
                document(packRoot().resolve(EFFECTS_DIRECTORY).resolve("water_effects.json")),
                new ValidationReport());

        WaterEffects.UnderwaterTrail trail = water.underwaterTrail();
        ParticleSpec bubble = trail.bubble();
        assertEquals("arg_pack:underwater_bubble", bubble.particle());
        assertEquals(1, bubble.count(), "one small bubble per sample point");
        assertEquals(0.35D, bubble.scale(), "a bubble is much smaller than an impact particle");
        assertEquals(18, bubble.lifetime());
        assertTrue(bubble.gravity() < 0.0D, "a negative gravity makes the bubble rise");
        assertEquals(0.9D, bubble.friction());
        assertEquals(ParticleSpec.Animation.RANDOM, bubble.animation());

        assertEquals(32, trail.maxParticlesPerShot());
        assertEquals(24.0D, trail.maxTrailLength());
        assertEquals(1.5D, trail.spawnInterval(), "spawn_interval is a distance in blocks");
    }

    @Test
    void theShippedLavaSplashIsAFoamDiskAnAnimatedCrownAndDroplets() throws Exception {
        LavaEffects lava = EffectDefinitionParser.parseLava("arg_default_pack",
                EFFECTS_DIRECTORY + "/lava_effects.json",
                document(packRoot().resolve(EFFECTS_DIRECTORY).resolve("lava_effects.json")),
                new ValidationReport());

        LavaEffects.SurfaceImpact surface = lava.surfaceImpact();
        assertEquals("arg_pack:lava_foam", surface.foam().particle());
        assertEquals(1, surface.foam().count(), "one molten foam disk per impact");
        assertEquals("arg_pack:lava_splash", surface.splash().particle());
        assertEquals(1, surface.splash().count());
        assertEquals(16, surface.splash().lifetime());
        assertEquals(ParticleSpec.Animation.AGE, surface.splash().animation());
        assertEquals("arg_pack:lava_droplet", surface.droplets().particle());
        assertEquals(8, surface.droplets().count(), "lava throws fewer, heavier droplets than water");
        assertEquals(0.72D, surface.droplets().scale(), "molten globs are larger than water spray");
        assertTrue(surface.droplets().velocity() > 0.0D);
        assertTrue(surface.droplets().gravity() > 0.05D, "lava falls back faster than water spray");
        assertEquals(ParticleSpec.Animation.RANDOM, surface.droplets().animation());
        assertFalse(surface.smoke().isUsable(), "there is no lava smoke");
    }

    @Test
    void theShippedDefaultImpactIsSmallAndFalls() throws Exception {
        EnvironmentalEffectsData.DefaultEffects defaults = EffectDefinitionParser.parseDefault("arg_default_pack",
                EFFECTS_DIRECTORY + "/default_effects.json",
                document(packRoot().resolve(EFFECTS_DIRECTORY).resolve("default_effects.json")),
                new ValidationReport());

        ParticleSpec impact = defaults.effects().defaultImpact();
        assertEquals("arg_pack:bullet_impact", impact.particle());
        assertEquals(0.5D, impact.scale());
        assertEquals(8, impact.lifetime());
        assertEquals(0.08D, impact.gravity());
        assertEquals(ParticleSpec.Animation.RANDOM, impact.animation());
        assertEquals("minecraft:block", defaults.effects().blockDebris().particle());
        assertEquals(4, defaults.effects().surfaceOverrides().size(), "stone, wood, metal and glass are shipped");
        assertTrue(defaults.effects().tagOverrides().containsKey("c:ores"));
    }

    @Test
    void everyFluidSheetIsOneFourByFourSpriteList() throws Exception {
        for (String name : FLUID_SHEETS) {
            JsonObject document = document(packRoot().resolve(PARTICLES_DIRECTORY).resolve(name + ".json"));
            JsonArray textures = document.getAsJsonArray("textures");
            assertEquals(1, textures.size(), name + " must reference one sheet texture");
            String sprite = textures.get(0).getAsString();
            assertTrue(sprite.endsWith("/" + name), name + " must reference its own sheet, not another fluid's");
            String path = sprite.substring(sprite.indexOf(':') + 1);
            Path png = packRoot().resolve("assets/arg_pack/textures/particle").resolve(path + ".png");
            assertTrue(Files.isRegularFile(png), "missing sheet texture: " + png);
            BufferedImage image = ImageIO.read(png.toFile());
            assertTrue(image != null, "the sheet must be a readable PNG");
            assertEquals(image.getWidth(), image.getHeight(), name + " sheet must be square");
            assertEquals(0, image.getWidth() % 4, name + " sheet must split into a 4x4 grid");
            assertEquals(128, image.getWidth(), name + " sheet must be 4 x 32px frames");
        }
    }

    @Test
    void everyFluidSheetShipsSingleFrameAtlasMetadata() throws Exception {
        for (String name : FLUID_SHEETS) {
            String folder = name.startsWith("water") ? "water" : "lava";
            Path png = packRoot().resolve("assets/arg_pack/textures/particle/effects")
                    .resolve(folder).resolve(name + ".png");
            Path mcmeta = png.resolveSibling(name + ".png.mcmeta");
            assertTrue(Files.isRegularFile(mcmeta), "missing animation metadata: " + mcmeta);
            JsonObject animation = document(mcmeta).getAsJsonObject("animation");
            assertTrue(animation != null, "the metadata must declare an animation section");
            // A 128x128 sheet with no explicit frame size is one full-sheet frame, so the atlas never animates it
            // globally. The particle selects the 4x4 cell itself.
            int frameWidth = animation.has("width") ? animation.get("width").getAsInt() : 128;
            int frameHeight = animation.has("height") ? animation.get("height").getAsInt() : 128;
            assertEquals(128, frameWidth, name + " metadata must keep the full sheet as one frame");
            assertEquals(128, frameHeight, name + " metadata must keep the full sheet as one frame");
        }
    }

    @Test
    void everySpriteListHasExistingTextures() throws Exception {
        Path particles = packRoot().resolve(PARTICLES_DIRECTORY);
        List<Path> files;
        try (Stream<Path> children = Files.list(particles)) {
            files = children.filter(path -> path.getFileName().toString().endsWith(".json")).sorted().toList();
        }
        assertFalse(files.isEmpty(), "the bundled pack must ship particle sprite lists");

        for (Path file : files) {
            JsonObject document = document(file);
            JsonElement texturesElement = document.get("textures");
            assertTrue(texturesElement != null && texturesElement.isJsonArray(),
                    file + " must declare a textures array");
            JsonArray textures = texturesElement.getAsJsonArray();
            assertFalse(textures.isEmpty(), file + " must list at least one texture");
            for (int index = 0; index < textures.size(); index++) {
                String sprite = textures.get(index).getAsString();
                if (textures.size() > 1) {
                    assertTrue(sprite.endsWith("_" + index),
                            file.getFileName() + " frame " + index + " is not consecutive: " + sprite);
                }
                String path = sprite.substring(sprite.indexOf(':') + 1);
                Path png = packRoot().resolve("assets/arg_pack/textures/particle").resolve(path + ".png");
                assertTrue(Files.isRegularFile(png), "missing sprite texture: " + png);
            }
        }
    }

    private static JsonObject document(Path file) throws Exception {
        JsonElement root = JsoncReader.parse(Files.readString(file, StandardCharsets.UTF_8));
        assertTrue(root.isJsonObject(), file + " must contain a JSON object");
        return root.getAsJsonObject();
    }

    private static Path packRoot() throws Exception {
        URL url = ShippedEnvironmentalEffectsTest.class.getClassLoader().getResource(PACK_DIRECTORY);
        if (url != null && "file".equals(url.getProtocol())) {
            return Path.of(url.toURI());
        }
        Path fallback = Path.of("src/main/resources").resolve(PACK_DIRECTORY);
        assertTrue(Files.isDirectory(fallback), "the bundled content pack must be reachable from the test");
        return fallback;
    }
}

