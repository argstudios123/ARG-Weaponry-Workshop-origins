package com.arg_studios.arg_weaponry.weapon.bullettrails;

import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Parsing and defaults for {@code advanced_features → bullet_trails}. */
class BulletTrailConfigTest {

    @Test
    void theDocumentedExampleParsesExactly() {
        BulletTrailConfig config = parse("""
                {
                  "feature_type": "bullet_trails",
                  "enabled": true,
                  "type": "tracer",
                  "lifetime": 3,
                  "start_distance": 1.0,
                  "texture": "arg_weaponry:textures/effects/tracers/default_tracer.png"
                }
                """);

        assertTrue(config.enabled());
        assertEquals(BulletTrailConfig.TYPE_TRACER, config.type());
        assertEquals(3, config.lifetime());
        assertEquals(1.0F, config.startDistance(), 1.0E-6F);
        assertEquals("arg_weaponry:textures/effects/tracers/default_tracer.png", config.texture());
        assertTrue(warnings.isEmpty(), "the documented example must not report anything");
    }

    @Test
    void anEmptyEntryKeepsEveryJavaDefault() {
        BulletTrailConfig config = parse("{ \"feature_type\": \"bullet_trails\" }");

        assertEquals(BulletTrailConfig.defaults(), config);
        assertTrue(warnings.isEmpty());
    }

    @Test
    void theTextureIsTheOnlyAppearancePropertyTheSchemaKnows() {
        assertFalse(BulletTrailConfig.KNOWN_KEYS.contains("color"),
                "the trail takes its colours from the texture, so no colour property exists");

        BulletTrailConfig config = parse("""
                { "feature_type": "bullet_trails", "color": "#FF8A32" }
                """);

        // An obsolete colour is not modelled at all, so it changes nothing and the parser itself stays silent about it.
        assertEquals(BulletTrailConfig.defaults(), config);
        assertTrue(warnings.isEmpty());
    }

    @Test
    void theStartDistanceDefaultsToTheDocumentedValue() {
        // The default is whatever the defaults class documents; only the omission path must produce it.
        assertEquals(BulletTrailDefaults.START_DISTANCE,
                parse("{ \"feature_type\": \"bullet_trails\" }").startDistance(), 1.0E-6F);
        // An explicit zero means the muzzle, whatever the default is.
        assertEquals(0.0F, parse("{ \"feature_type\": \"bullet_trails\", \"start_distance\": 0 }").startDistance(),
                1.0E-6F);
    }

    @Test
    void theStartDistanceIsReadFromTheEntry() {
        BulletTrailConfig config = parse("""
                { "feature_type": "bullet_trails", "start_distance": 2.5 }
                """);

        assertEquals(2.5F, config.startDistance(), 1.0E-6F);
        assertTrue(warnings.isEmpty(), "a valid start distance must not report anything");
    }

    @Test
    void anOutOfRangeStartDistanceFallsBackToTheDefaultAndIsReported() {
        BulletTrailConfig tooFar = parse("""
                { "feature_type": "bullet_trails", "start_distance": 9999 }
                """);
        assertEquals(BulletTrailDefaults.START_DISTANCE, tooFar.startDistance(), 1.0E-6F);
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).startsWith("$.start_distance"));

        BulletTrailConfig negative = parse("{ \"feature_type\": \"bullet_trails\", \"start_distance\": -1 }");
        assertEquals(BulletTrailDefaults.START_DISTANCE, negative.startDistance(), 1.0E-6F);
        assertEquals(1, warnings.size());
    }

    @Test
    void aWronglyTypedStartDistanceFallsBackToTheDefaultAndIsReported() {
        BulletTrailConfig config = parse("""
                { "feature_type": "bullet_trails", "start_distance": "far" }
                """);

        assertEquals(BulletTrailDefaults.START_DISTANCE, config.startDistance(), 1.0E-6F);
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).startsWith("$.start_distance"));
    }

    @Test
    void anOutOfRangeLifetimeFallsBackToTheDefaultAndIsReported() {
        assertEquals(BulletTrailDefaults.LIFETIME,
                parse("{ \"feature_type\": \"bullet_trails\", \"lifetime\": 900 }").lifetime());
        assertEquals(BulletTrailDefaults.LIFETIME,
                parse("{ \"feature_type\": \"bullet_trails\", \"lifetime\": -2 }").lifetime());
        assertFalse(warnings.isEmpty());
    }

    @Test
    void anUnknownTrailTypeKeepsTheTracerStyleAndIsReported() {
        BulletTrailConfig config = parse("""
                { "feature_type": "bullet_trails", "type": "beam" }
                """);

        assertEquals(BulletTrailConfig.TYPE_TRACER, config.type());
        assertEquals(1, warnings.size());
    }

    @Test
    void aTextureThatIsNotAnIdentifierFallsBackToTheBuiltInTracer() {
        BulletTrailConfig config = parse("""
                { "feature_type": "bullet_trails", "texture": "not a texture" }
                """);

        assertEquals(BulletTrailDefaults.TEXTURE, config.texture());
        assertEquals(1, warnings.size());
    }

    @Test
    void aWeaponCanDisableItsTrails() {
        assertFalse(parse("{ \"feature_type\": \"bullet_trails\", \"enabled\": false }").enabled());
    }

    @Test
    void aWronglyTypedEnabledFlagKeepsTheDefaultAndIsReported() {
        assertTrue(parse("{ \"feature_type\": \"bullet_trails\", \"enabled\": \"yes\" }").enabled());
        assertEquals(1, warnings.size());
    }

    @Test
    void theSizeAndLengthMultipliersDefaultToOne() {
        BulletTrailConfig config = parse("{ \"feature_type\": \"bullet_trails\" }");

        assertEquals(1.0F, config.size(), 1.0E-6F);
        assertEquals(1.0F, config.length(), 1.0E-6F);
    }

    @Test
    void theSizeAndLengthMultipliersAreReadFromTheEntry() {
        BulletTrailConfig config = parse("""
                { "feature_type": "bullet_trails", "size": 1.5, "length": 2.0 }
                """);

        assertEquals(1.5F, config.size(), 1.0E-6F);
        assertEquals(2.0F, config.length(), 1.0E-6F);
        assertTrue(warnings.isEmpty(), "valid multipliers must not report anything");
    }

    @Test
    void anOutOfRangeMultiplierFallsBackToTheDefaultAndIsReported() {
        BulletTrailConfig tooBig = parse("{ \"feature_type\": \"bullet_trails\", \"size\": 9 }");
        assertEquals(BulletTrailDefaults.SIZE, tooBig.size(), 1.0E-6F);
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).startsWith("$.size"));

        BulletTrailConfig tooSmall = parse("{ \"feature_type\": \"bullet_trails\", \"length\": 0.05 }");
        assertEquals(BulletTrailDefaults.LENGTH, tooSmall.length(), 1.0E-6F);
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).startsWith("$.length"));
    }

    @Test
    void aWronglyTypedMultiplierFallsBackToTheDefaultAndIsReported() {
        BulletTrailConfig config = parse("{ \"feature_type\": \"bullet_trails\", \"size\": \"big\" }");

        assertEquals(BulletTrailDefaults.SIZE, config.size(), 1.0E-6F);
        assertEquals(1, warnings.size());
    }

    @Test
    void everyDefaultComesFromTheDefaultsClass() {
        BulletTrailConfig config = BulletTrailConfig.defaults();

        assertEquals(BulletTrailDefaults.ENABLED, config.enabled());
        assertEquals(BulletTrailDefaults.TYPE, config.type());
        assertEquals(BulletTrailDefaults.LIFETIME, config.lifetime());
        assertEquals(BulletTrailDefaults.TEXTURE, config.texture());
        assertEquals(BulletTrailDefaults.SIZE, config.size(), 1.0E-6F);
        assertEquals(BulletTrailDefaults.LENGTH, config.length(), 1.0E-6F);
        assertEquals(BulletTrailDefaults.START_DISTANCE, config.startDistance(), 1.0E-6F);
        assertEquals(BulletTrailDefaults.HALO_WIDTH_SCALE, config.haloWidthScale(), 1.0E-6F);
        assertEquals(BulletTrailDefaults.HALO_ALPHA, config.haloAlpha(), 1.0E-6F);

        // An entry that declares nothing must produce exactly that record, so the defaults class is the only source.
        assertEquals(config, parse("{ \"feature_type\": \"bullet_trails\" }"));
    }

    @Test
    void theHaloIsPartOfTheSchema() {
        assertTrue(BulletTrailConfig.KNOWN_KEYS.contains("halo_width_scale"));
        assertTrue(BulletTrailConfig.KNOWN_KEYS.contains("halo_alpha"));
    }

    @Test
    void theHaloIsReadFromTheEntry() {
        BulletTrailConfig config = parse("""
                { "feature_type": "bullet_trails", "halo_width_scale": 3.4, "halo_alpha": 0.65 }
                """);

        assertEquals(3.4F, config.haloWidthScale(), 1.0E-6F);
        assertEquals(0.65F, config.haloAlpha(), 1.0E-6F);
        assertTrue(warnings.isEmpty(), "valid halo values must not report anything");
    }

    @Test
    void theHaloAcceptsItsBoundaryValues() {
        BulletTrailConfig narrowest = parse("""
                { "feature_type": "bullet_trails", "halo_width_scale": 1.0, "halo_alpha": 0.0 }
                """);
        assertEquals(BulletTrailConfig.MIN_HALO_WIDTH_SCALE, narrowest.haloWidthScale(), 1.0E-6F);
        assertEquals(BulletTrailConfig.MIN_HALO_ALPHA, narrowest.haloAlpha(), 1.0E-6F);
        assertTrue(warnings.isEmpty(), "1.0 and 0.0 are the documented ways to switch the halo off");

        BulletTrailConfig widest = parse("""
                { "feature_type": "bullet_trails", "halo_width_scale": 5.0, "halo_alpha": 1.0 }
                """);
        assertEquals(BulletTrailConfig.MAX_HALO_WIDTH_SCALE, widest.haloWidthScale(), 1.0E-6F);
        assertEquals(BulletTrailConfig.MAX_HALO_ALPHA, widest.haloAlpha(), 1.0E-6F);
        assertTrue(warnings.isEmpty());
    }

    @Test
    void anOutOfRangeHaloFallsBackToTheDefaultAndIsReported() {
        BulletTrailConfig tooWide = parse("{ \"feature_type\": \"bullet_trails\", \"halo_width_scale\": 9 }");
        assertEquals(BulletTrailDefaults.HALO_WIDTH_SCALE, tooWide.haloWidthScale(), 1.0E-6F);
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).startsWith("$.halo_width_scale"));
        assertEquals(BulletTrailDefaults.HALO_ALPHA, tooWide.haloAlpha(), 1.0E-6F);

        BulletTrailConfig tooOpaque = parse("{ \"feature_type\": \"bullet_trails\", \"halo_alpha\": 2 }");
        assertEquals(BulletTrailDefaults.HALO_ALPHA, tooOpaque.haloAlpha(), 1.0E-6F);
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).startsWith("$.halo_alpha"));
        assertEquals(BulletTrailDefaults.HALO_WIDTH_SCALE, tooOpaque.haloWidthScale(), 1.0E-6F);

        BulletTrailConfig negative = parse("{ \"feature_type\": \"bullet_trails\", \"halo_width_scale\": -1 }");
        assertEquals(BulletTrailDefaults.HALO_WIDTH_SCALE, negative.haloWidthScale(), 1.0E-6F);
        assertEquals(1, warnings.size());
    }

    @Test
    void aWronglyTypedHaloFallsBackToTheDefaultAndIsReported() {
        BulletTrailConfig config = parse("""
                { "feature_type": "bullet_trails", "halo_width_scale": "wide", "halo_alpha": [] }
                """);

        assertEquals(BulletTrailDefaults.HALO_WIDTH_SCALE, config.haloWidthScale(), 1.0E-6F);
        assertEquals(BulletTrailDefaults.HALO_ALPHA, config.haloAlpha(), 1.0E-6F);
        assertEquals(2, warnings.size());
        assertTrue(warnings.get(0).startsWith("$.halo_width_scale"));
        assertTrue(warnings.get(1).startsWith("$.halo_alpha"));
    }

    @Test
    void theTwentyFiveBlockStartDistanceOfTheDocumentationIsAccepted() {
        BulletTrailConfig config = parse("""
                { "feature_type": "bullet_trails", "start_distance": 25.0 }
                """);

        assertEquals(25.0F, config.startDistance(), 1.0E-6F);
        assertTrue(warnings.isEmpty(), "25 blocks is inside the accepted range and must not be reported");
    }

    @Test
    void theStartDistanceIsMeasuredInMinecraftBlocks() {
        // The documented examples: 0 at the muzzle, 1 one block out, 10 ten blocks out, 25 twenty-five blocks out.
        assertEquals(0.0F, parse("{ \"feature_type\": \"bullet_trails\", \"start_distance\": 0 }").startDistance(),
                1.0E-6F);
        assertEquals(1.0F, parse("{ \"feature_type\": \"bullet_trails\", \"start_distance\": 1 }").startDistance(),
                1.0E-6F);
        assertEquals(10.0F, parse("{ \"feature_type\": \"bullet_trails\", \"start_distance\": 10 }").startDistance(),
                1.0E-6F);
        assertEquals(25.0F, parse("{ \"feature_type\": \"bullet_trails\", \"start_distance\": 25 }").startDistance(),
                1.0E-6F);
        // Fractions of a block are kept as written: nothing rounds, rescales or converts the value.
        assertEquals(1.5F, parse("{ \"feature_type\": \"bullet_trails\", \"start_distance\": 1.5 }").startDistance(),
                1.0E-6F);
    }

    private static final List<String> warnings = new ArrayList<>();

    private static BulletTrailConfig parse(String json) {
        warnings.clear();
        try {
            JsonObject entry = JsoncReader.parse(json).getAsJsonObject();
            return BulletTrailConfig.fromJson(entry, "$", (path, message) -> warnings.add(path));
        } catch (JsoncReader.JsoncException exception) {
            throw new AssertionError("test JSONC must parse", exception);
        }
    }
}
