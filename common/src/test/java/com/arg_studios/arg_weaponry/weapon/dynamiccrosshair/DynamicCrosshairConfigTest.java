package com.arg_studios.arg_weaponry.weapon.dynamiccrosshair;

import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Parsing, defaults and mode selection for {@code advanced_features → dynamic_crosshair}. */
class DynamicCrosshairConfigTest {

    @Test
    void anEmptyEntryKeepsEveryJavaDefault() {
        DynamicCrosshairConfig config = parse("{ \"feature_type\": \"dynamic_crosshair\" }");

        assertEquals(DynamicCrosshairConfig.defaults(), config);
        assertTrue(warnings.isEmpty());
        assertTrue(config.enabled());
        assertEquals(DynamicCrosshairDefaults.CROSSHAIR_TYPE, config.crosshairType());
        assertEquals(DynamicCrosshairDefaults.DYNAMIC_TEXTURE, config.dynamicTexture());
        assertEquals(DynamicCrosshairDefaults.STATIC_TEXTURE, config.staticTexture());
        assertEquals(DynamicCrosshairDefaults.STATIC_SIZE, config.staticSize(), 1.0E-6F);
    }

    @Test
    void theDocumentedExampleParsesExactly() {
        DynamicCrosshairConfig config = parse("""
                {
                  "feature_type": "dynamic_crosshair",
                  "enabled": true,
                  "crosshair_type": "dynamic",
                  "dynamic_crosshair_texture": "arg_pack:textures/gui/crosshairs/dynamic_crosshair.png",
                  "static_crosshair_size": 2,
                  "static_crosshair_texture": "arg_pack:textures/gui/crosshairs/static_crosshair.png"
                }
                """);

        assertTrue(config.enabled());
        assertTrue(config.isDynamic());
        assertEquals("arg_pack:textures/gui/crosshairs/dynamic_crosshair.png", config.dynamicTexture());
        assertEquals(2.0F, config.staticSize(), 1.0E-6F);
        assertEquals("arg_pack:textures/gui/crosshairs/static_crosshair.png", config.staticTexture());
        assertTrue(warnings.isEmpty(), "the documented example must not report anything");
    }

    @Test
    void theDynamicModeDrawsTheDynamicTextureAtTheFixedSize() {
        DynamicCrosshairConfig config = parse("""
                { "feature_type": "dynamic_crosshair", "crosshair_type": "dynamic",
                  "dynamic_crosshair_texture": "arg_pack:textures/gui/crosshairs/a.png",
                  "static_crosshair_texture": "arg_pack:textures/gui/crosshairs/b.png",
                  "static_crosshair_size": 8 }
                """);

        assertTrue(config.isDynamic());
        assertFalse(config.isStaticImage());
        assertEquals("arg_pack:textures/gui/crosshairs/a.png", config.selectedTexture());
        assertEquals(DynamicCrosshairDefaults.DYNAMIC_TEXTURE, config.defaultTexture());
        // The static size is parsed but never used by the dynamic mode.
        assertEquals(DynamicCrosshairDefaults.BASE_PIXELS * DynamicCrosshairDefaults.DYNAMIC_SIZE,
                config.drawnSize(), 1.0E-6F);
    }

    @Test
    void theStaticImageModeDrawsTheStaticTextureAtTheConfiguredSize() {
        DynamicCrosshairConfig config = parse("""
                { "feature_type": "dynamic_crosshair", "crosshair_type": "static_image",
                  "dynamic_crosshair_texture": "arg_pack:textures/gui/crosshairs/a.png",
                  "static_crosshair_texture": "arg_pack:textures/gui/crosshairs/b.png",
                  "static_crosshair_size": 3 }
                """);

        assertTrue(config.isStaticImage());
        assertEquals("arg_pack:textures/gui/crosshairs/b.png", config.selectedTexture());
        assertEquals(DynamicCrosshairDefaults.STATIC_TEXTURE, config.defaultTexture());
        assertEquals(DynamicCrosshairDefaults.BASE_PIXELS * 3.0F, config.drawnSize(), 1.0E-6F);
    }

    @Test
    void twoWeaponsKeepTheirOwnTextures() {
        DynamicCrosshairConfig first = parse("""
                { "feature_type": "dynamic_crosshair",
                  "dynamic_crosshair_texture": "arg_pack:textures/gui/crosshairs/rifle.png" }
                """);
        DynamicCrosshairConfig second = parse("""
                { "feature_type": "dynamic_crosshair",
                  "dynamic_crosshair_texture": "arg_pack:textures/gui/crosshairs/shotgun.png" }
                """);

        assertEquals("arg_pack:textures/gui/crosshairs/rifle.png", first.selectedTexture());
        assertEquals("arg_pack:textures/gui/crosshairs/shotgun.png", second.selectedTexture());
        assertNotEquals(first, second);
    }

    @Test
    void aMissingTextureFallsBackToTheShippedOne() {
        DynamicCrosshairConfig dynamic = parse("""
                { "feature_type": "dynamic_crosshair", "crosshair_type": "dynamic" }
                """);
        assertEquals(DynamicCrosshairDefaults.DYNAMIC_TEXTURE, dynamic.selectedTexture());

        DynamicCrosshairConfig stat = parse("""
                { "feature_type": "dynamic_crosshair", "crosshair_type": "static_image" }
                """);
        assertEquals(DynamicCrosshairDefaults.STATIC_TEXTURE, stat.selectedTexture());
    }

    @Test
    void anInvalidTextureIdentifierFallsBackToTheShippedOneAndIsReported() {
        DynamicCrosshairConfig config = parse("""
                { "feature_type": "dynamic_crosshair",
                  "dynamic_crosshair_texture": "not a texture",
                  "static_crosshair_texture": "also invalid" }
                """);

        assertEquals(DynamicCrosshairDefaults.DYNAMIC_TEXTURE, config.dynamicTexture());
        assertEquals(DynamicCrosshairDefaults.STATIC_TEXTURE, config.staticTexture());
        assertEquals(2, warnings.size());
        assertTrue(warnings.get(0).startsWith("$.dynamic_crosshair_texture"));
        assertTrue(warnings.get(1).startsWith("$.static_crosshair_texture"));
    }

    @Test
    void anOutOfRangeStaticSizeFallsBackToTheDefaultAndIsReported() {
        DynamicCrosshairConfig tooBig = parse("""
                { "feature_type": "dynamic_crosshair", "static_crosshair_size": 99 }
                """);
        assertEquals(DynamicCrosshairDefaults.STATIC_SIZE, tooBig.staticSize(), 1.0E-6F);
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).startsWith("$.static_crosshair_size"));

        DynamicCrosshairConfig tooSmall = parse("""
                { "feature_type": "dynamic_crosshair", "static_crosshair_size": 0.01 }
                """);
        assertEquals(DynamicCrosshairDefaults.STATIC_SIZE, tooSmall.staticSize(), 1.0E-6F);
        assertEquals(1, warnings.size());
    }

    @Test
    void aWronglyTypedStaticSizeFallsBackToTheDefaultAndIsReported() {
        DynamicCrosshairConfig config = parse("""
                { "feature_type": "dynamic_crosshair", "static_crosshair_size": "big" }
                """);

        assertEquals(DynamicCrosshairDefaults.STATIC_SIZE, config.staticSize(), 1.0E-6F);
        assertEquals(1, warnings.size());
    }

    @Test
    void anUnknownCrosshairTypeFallsBackToTheDefaultAndIsReported() {
        DynamicCrosshairConfig config = parse("""
                { "feature_type": "dynamic_crosshair", "crosshair_type": "hologram" }
                """);

        assertEquals(DynamicCrosshairDefaults.CROSSHAIR_TYPE, config.crosshairType());
        assertTrue(config.isDynamic());
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).startsWith("$.crosshair_type"));
    }

    @Test
    void theCrosshairTypeIsReadCaseInsensitively() {
        assertEquals(DynamicCrosshairConfig.CROSSHAIR_TYPE_STATIC_IMAGE, parse("""
                { "feature_type": "dynamic_crosshair", "crosshair_type": " Static_Image " }
                """).crosshairType());
    }

    @Test
    void aWeaponCanDisableItsCrosshair() {
        DynamicCrosshairConfig config = parse("""
                { "feature_type": "dynamic_crosshair", "enabled": false }
                """);

        assertFalse(config.enabled());
        assertTrue(warnings.isEmpty());
    }

    @Test
    void aWronglyTypedEnabledFlagKeepsTheDefaultAndIsReported() {
        DynamicCrosshairConfig config = parse("""
                { "feature_type": "dynamic_crosshair", "enabled": "yes" }
                """);

        assertTrue(config.enabled());
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).startsWith("$.enabled"));
    }

    @Test
    void theGlobalDefaultExpansionFillsEveryActionThatDeclaresNothing() {
        DynamicCrosshairConfig config = parse("""
                { "feature_type": "dynamic_crosshair", "default_expansion": 5.5 }
                """);

        assertEquals(5.5F, config.defaultExpansion(), 1.0E-6F);
        assertTrue(config.hasDefaultExpansion());
        assertEquals(5.5F, config.movementExpansion(), 1.0E-6F);
        assertEquals(5.5F, config.sprintExpansion(), 1.0E-6F);
        assertEquals(5.5F, config.airborneExpansion(), 1.0E-6F);
        assertEquals(5.5F, config.firingExpansion(), 1.0E-6F);
        assertTrue(warnings.isEmpty(), "a valid global expansion must not report anything");
    }

    @Test
    void theMaximumFiringExpansionNeverInheritsTheGlobalDefault() {
        DynamicCrosshairConfig raised = parse("""
                { "feature_type": "dynamic_crosshair", "default_expansion": 9.0 }
                """);

        assertEquals(9.0F, raised.movementExpansion(), 1.0E-6F, "the actions do inherit the global value");
        assertEquals(DynamicCrosshairDefaults.MAX_FIRING_EXPANSION, raised.maxFiringExpansion(), 1.0E-6F,
                "but the cap is independent of it");

        DynamicCrosshairConfig capped = parse("""
                { "feature_type": "dynamic_crosshair", "default_expansion": 9.0, "max_firing_expansion": 2.5 }
                """);
        assertEquals(9.0F, capped.firingExpansion(), 1.0E-6F);
        assertEquals(2.5F, capped.maxFiringExpansion(), 1.0E-6F);
    }

    @Test
    void explicitActionValuesOverrideTheGlobalDefault() {
        DynamicCrosshairConfig config = parse("""
                { "feature_type": "dynamic_crosshair",
                  "default_expansion": 5.5,
                  "movement_expansion": 1.5,
                  "firing_expansion": 2,
                  "max_firing_expansion": 2.5 }
                """);

        assertEquals(1.5F, config.movementExpansion(), 1.0E-6F, "the action's own value wins");
        assertEquals(5.5F, config.sprintExpansion(), 1.0E-6F, "the others still inherit the global value");
        assertEquals(5.5F, config.airborneExpansion(), 1.0E-6F);
        assertEquals(2.0F, config.firingExpansion(), 1.0E-6F);
        assertEquals(2.5F, config.maxFiringExpansion(), 1.0E-6F);
        assertTrue(warnings.isEmpty());
    }

    @Test
    void theJavaDefaultsApplyWhenNeitherLevelIsDeclared() {
        DynamicCrosshairConfig config = parse("{ \"feature_type\": \"dynamic_crosshair\" }");

        assertFalse(config.hasDefaultExpansion(), "nothing declared a global fallback");
        assertEquals(DynamicCrosshairDefaults.MOVEMENT_EXPANSION, config.movementExpansion(), 1.0E-6F);
        assertEquals(DynamicCrosshairDefaults.SPRINT_EXPANSION, config.sprintExpansion(), 1.0E-6F);
        assertEquals(DynamicCrosshairDefaults.AIRBORNE_EXPANSION, config.airborneExpansion(), 1.0E-6F);
        assertEquals(DynamicCrosshairDefaults.FIRING_IMPULSE, config.firingExpansion(), 1.0E-6F);
        assertEquals(DynamicCrosshairDefaults.MAX_FIRING_EXPANSION, config.maxFiringExpansion(), 1.0E-6F);
        assertEquals(DynamicCrosshairDefaults.DYNAMIC_INERTIA, config.dynamicInertia(), 1.0E-6F);
        assertEquals(DynamicCrosshairDefaults.STATIC_INERTIA, config.staticInertia(), 1.0E-6F);
    }

    @Test
    void anInvalidActionValueInheritsTheGlobalDefaultAndIsReported() {
        DynamicCrosshairConfig config = parse("""
                { "feature_type": "dynamic_crosshair", "default_expansion": 5.5, "movement_expansion": -1 }
                """);

        assertEquals(5.5F, config.movementExpansion(), 1.0E-6F,
                "a rejected value must not drop all the way to the Java default when the global is usable");
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).startsWith("$.movement_expansion"));
    }

    @Test
    void anInvalidGlobalExpansionFallsBackToTheJavaDefaultsAndIsReported() {
        DynamicCrosshairConfig negative = parse("""
                { "feature_type": "dynamic_crosshair", "default_expansion": -2 }
                """);
        assertEquals(DynamicCrosshairDefaults.MOVEMENT_EXPANSION, negative.movementExpansion(), 1.0E-6F);
        assertEquals(DynamicCrosshairDefaults.SPRINT_EXPANSION, negative.sprintExpansion(), 1.0E-6F);
        assertEquals(DynamicCrosshairDefaults.FIRING_IMPULSE, negative.firingExpansion(), 1.0E-6F);
        assertFalse(negative.hasDefaultExpansion());
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).startsWith("$.default_expansion"));

        DynamicCrosshairConfig wrongType = parse("""
                { "feature_type": "dynamic_crosshair", "default_expansion": "wide" }
                """);
        assertEquals(DynamicCrosshairDefaults.AIRBORNE_EXPANSION, wrongType.airborneExpansion(), 1.0E-6F);
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).startsWith("$.default_expansion"));
    }

    @Test
    void bothInertiasAreReadAndEachModeKeepsItsOwn() {
        DynamicCrosshairConfig heavy = parse("""
                { "feature_type": "dynamic_crosshair",
                  "dynamic_crosshair_inertia": 5,
                  "static_crosshair_inertia": 1 }
                """);

        assertEquals(5.0F, heavy.dynamicInertia(), 1.0E-6F);
        assertEquals(1.0F, heavy.staticInertia(), 1.0E-6F);
        assertTrue(warnings.isEmpty());

        DynamicCrosshairConfig light = parse("""
                { "feature_type": "dynamic_crosshair", "dynamic_crosshair_inertia": 0 }
                """);
        assertEquals(0.0F, light.dynamicInertia(), 1.0E-6F, "zero is a valid, fully responsive inertia");
        assertEquals(DynamicCrosshairDefaults.STATIC_INERTIA, light.staticInertia(), 1.0E-6F,
                "the untouched setting keeps its own default");
    }

    @Test
    void inertiaOutsideTheAcceptedRangeFallsBackAndIsReported() {
        DynamicCrosshairConfig tooHeavy = parse("""
                { "feature_type": "dynamic_crosshair", "dynamic_crosshair_inertia": 6 }
                """);
        assertEquals(DynamicCrosshairDefaults.DYNAMIC_INERTIA, tooHeavy.dynamicInertia(), 1.0E-6F);
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).startsWith("$.dynamic_crosshair_inertia"));

        DynamicCrosshairConfig negative = parse("""
                { "feature_type": "dynamic_crosshair", "static_crosshair_inertia": -1 }
                """);
        assertEquals(DynamicCrosshairDefaults.STATIC_INERTIA, negative.staticInertia(), 1.0E-6F);
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).startsWith("$.static_crosshair_inertia"));

        DynamicCrosshairConfig wrongType = parse("""
                { "feature_type": "dynamic_crosshair", "dynamic_crosshair_inertia": "heavy" }
                """);
        assertEquals(DynamicCrosshairDefaults.DYNAMIC_INERTIA, wrongType.dynamicInertia(), 1.0E-6F);
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).startsWith("$.dynamic_crosshair_inertia"));
    }

    @Test
    void expansionsMustBeNonNegativeFiniteAndInsideTheAcceptedRange() {
        DynamicCrosshairConfig negative = parse("""
                { "feature_type": "dynamic_crosshair", "movement_expansion": -0.5 }
                """);
        assertEquals(DynamicCrosshairDefaults.MOVEMENT_EXPANSION, negative.movementExpansion(), 1.0E-6F);
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).startsWith("$.movement_expansion"));

        DynamicCrosshairConfig wrongType = parse("""
                { "feature_type": "dynamic_crosshair", "sprint_expansion": "wide" }
                """);
        assertEquals(DynamicCrosshairDefaults.SPRINT_EXPANSION, wrongType.sprintExpansion(), 1.0E-6F);
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).startsWith("$.sprint_expansion"));

        DynamicCrosshairConfig enormous = parse("""
                { "feature_type": "dynamic_crosshair", "airborne_expansion": 1000000,
                  "max_firing_expansion": 1000000 }
                """);
        assertEquals(DynamicCrosshairDefaults.AIRBORNE_EXPANSION, enormous.airborneExpansion(), 1.0E-6F,
                "an implausible expansion must not push the arms off the screen");
        assertEquals(DynamicCrosshairDefaults.MAX_FIRING_EXPANSION, enormous.maxFiringExpansion(), 1.0E-6F);
        assertEquals(2, warnings.size());
        assertTrue(warnings.get(0).startsWith("$.airborne_expansion"));
        assertTrue(warnings.get(1).startsWith("$.max_firing_expansion"));
    }

    @Test
    void zeroExpansionIsAccepted() {
        DynamicCrosshairConfig config = parse("""
                { "feature_type": "dynamic_crosshair", "movement_expansion": 0, "sprint_expansion": 0 }
                """);

        assertEquals(0.0F, config.movementExpansion(), 1.0E-6F, "zero means the action opens nothing");
        assertEquals(0.0F, config.sprintExpansion(), 1.0E-6F);
        assertTrue(warnings.isEmpty());
    }

    @Test
    void anEntryWrittenAgainstTheOldSchemaKeepsEveryNewDefault() {
        DynamicCrosshairConfig config = parse("""
                { "feature_type": "dynamic_crosshair", "enabled": true, "crosshair_type": "static_image",
                  "static_crosshair_size": 3, "static_crosshair_texture": "arg_pack:textures/gui/crosshairs/b.png" }
                """);

        assertTrue(config.isStaticImage());
        assertEquals(3.0F, config.staticSize(), 1.0E-6F);
        assertEquals(DynamicCrosshairDefaults.DYNAMIC_INERTIA, config.dynamicInertia(), 1.0E-6F);
        assertEquals(DynamicCrosshairDefaults.STATIC_INERTIA, config.staticInertia(), 1.0E-6F);
        assertEquals(DynamicCrosshairDefaults.MOVEMENT_EXPANSION, config.movementExpansion(), 1.0E-6F);
        assertEquals(DynamicCrosshairDefaults.MAX_FIRING_EXPANSION, config.maxFiringExpansion(), 1.0E-6F);
        assertTrue(warnings.isEmpty(), "nothing in an old entry became invalid");
    }

    @Test
    void theInertiaAndExpansionSchemaOfTheTaskParsesExactly() {
        DynamicCrosshairConfig config = parse("""
                {
                  "feature_type": "dynamic_crosshair",
                  "enabled": true,
                  "crosshair_type": "dynamic",
                  "dynamic_crosshair_texture": "arg_pack:textures/gui/crosshairs/dynamic_crosshair.png",
                  "dynamic_crosshair_inertia": 2,
                  "default_expansion": 3.0,
                  "movement_expansion": 4.0,
                  "sprint_expansion": 3.0,
                  "airborne_expansion": 3.0,
                  "firing_expansion": 4.0,
                  "max_firing_expansion": 6.0,
                  "static_crosshair_size": 2,
                  "static_crosshair_texture": "arg_pack:textures/gui/crosshairs/static_crosshair.png",
                  "static_crosshair_inertia": 2
                }
                """);

        assertEquals(2.0F, config.dynamicInertia(), 1.0E-6F);
        assertEquals(2.0F, config.staticInertia(), 1.0E-6F);
        assertEquals(3.0F, config.defaultExpansion(), 1.0E-6F);
        assertEquals(4.0F, config.movementExpansion(), 1.0E-6F);
        assertEquals(3.0F, config.sprintExpansion(), 1.0E-6F);
        assertEquals(3.0F, config.airborneExpansion(), 1.0E-6F);
        assertEquals(4.0F, config.firingExpansion(), 1.0E-6F);
        assertEquals(6.0F, config.maxFiringExpansion(), 1.0E-6F);
        assertTrue(warnings.isEmpty(), "the documented schema must not report anything");
    }

    @Test
    void cameraInertiaIsOptionalDefaultsToZeroAndIsIndependentOfTheOtherInertias() {
        DynamicCrosshairConfig defaults = parse("{ \"feature_type\": \"dynamic_crosshair\" }");
        assertEquals(DynamicCrosshairDefaults.CAMERA_INERTIA, defaults.cameraInertia(), 1.0E-6F,
                "a weapon that never declares it must keep the effect off");
        assertEquals(0.0F, defaults.cameraInertia(), 1.0E-6F);

        DynamicCrosshairConfig declared = parse("""
                { "feature_type": "dynamic_crosshair", "camera_inertia": 3,
                  "dynamic_crosshair_inertia": 5, "static_crosshair_inertia": 1 }
                """);
        assertEquals(3.0F, declared.cameraInertia(), 1.0E-6F);
        assertEquals(5.0F, declared.dynamicInertia(), 1.0E-6F, "the expansion inertia keeps its own value");
        assertEquals(1.0F, declared.staticInertia(), 1.0E-6F, "the static inertia keeps its own value");
        assertTrue(warnings.isEmpty());

        DynamicCrosshairConfig cameraOnly = parse("""
                { "feature_type": "dynamic_crosshair", "camera_inertia": 2 }
                """);
        assertEquals(2.0F, cameraOnly.cameraInertia(), 1.0E-6F);
        assertEquals(DynamicCrosshairDefaults.DYNAMIC_INERTIA, cameraOnly.dynamicInertia(), 1.0E-6F,
                "setting the camera level must not touch the expansion response");
        assertEquals(DynamicCrosshairDefaults.MOVEMENT_EXPANSION, cameraOnly.movementExpansion(), 1.0E-6F);
    }

    @Test
    void cameraInertiaOutsideTheAcceptedRangeFallsBackAndIsReported() {
        DynamicCrosshairConfig tooStrong = parse("""
                { "feature_type": "dynamic_crosshair", "camera_inertia": 6 }
                """);
        assertEquals(DynamicCrosshairDefaults.CAMERA_INERTIA, tooStrong.cameraInertia(), 1.0E-6F);
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).startsWith("$.camera_inertia"));

        DynamicCrosshairConfig negative = parse("""
                { "feature_type": "dynamic_crosshair", "camera_inertia": -1 }
                """);
        assertEquals(DynamicCrosshairDefaults.CAMERA_INERTIA, negative.cameraInertia(), 1.0E-6F);
        assertEquals(1, warnings.size());

        DynamicCrosshairConfig wrongType = parse("""
                { "feature_type": "dynamic_crosshair", "camera_inertia": "high" }
                """);
        assertEquals(DynamicCrosshairDefaults.CAMERA_INERTIA, wrongType.cameraInertia(), 1.0E-6F);
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).startsWith("$.camera_inertia"));

        DynamicCrosshairConfig strongest = parse("""
                { "feature_type": "dynamic_crosshair", "camera_inertia": 5 }
                """);
        assertEquals(5.0F, strongest.cameraInertia(), 1.0E-6F, "the top level is valid");
        assertTrue(warnings.isEmpty());
    }

    private static final List<String> warnings = new ArrayList<>();

    private static DynamicCrosshairConfig parse(String json) {
        warnings.clear();
        try {
            JsonObject entry = JsoncReader.parse(json).getAsJsonObject();
            return DynamicCrosshairConfig.fromJson(entry, "$", (path, message) -> warnings.add(path));
        } catch (JsoncReader.JsoncException exception) {
            throw new AssertionError("test JSONC must parse", exception);
        }
    }
}
