package com.arg_studios.arg_weaponry.client.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.arg_studios.arg_weaponry.client.render.WeaponDisplayCache;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.pack.ContentPackSource;
import com.arg_studios.arg_weaponry.pack.PackMetadata;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.arg_studios.arg_weaponry.weapon.WeaponType;
import com.arg_studios.arg_weaponry.weapon.aiming.AdsConstraint;
import com.arg_studios.arg_weaponry.weapon.animation.MovementState;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponAnimationCache;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;

/**
 * ADS retention during normal and empty reloads.
 *
 * <p>A reload authors an {@code ads_offset} group per clip. The constraint must read that clip's evaluated retention,
 * regardless of whether ADS was already held when the reload started. These tests pin the state-independence directly:
 * the same clip must produce the same retention in both entry orders, interpolate with its own keyframes, and give the
 * idle retention back only after the reload return cross-fade.</p>
 */
class WeaponViewControllerAdsReloadTest {

    private static final String NAMESPACE = "testpack";
    private static final ResourceId DISPLAY = new ResourceId(NAMESPACE, "test/weapon");
    private static final WeaponViewController.Owner OWNER =
            new WeaponViewController.Owner(3, "testpack:test_weapon");
    private static final double TICK = 0.05;

    private static final Vec3 IDLE_ADS_ROTATION = new Vec3(-0.03F, -0.2F, 0.1F);
    private static final Vec3 IDLE_ADS_POSITION = new Vec3(-0.2F, 0.3F, 0.1F);
    private static final Vec3 RELOAD_ADS_ROTATION = new Vec3(-0.03F, -0.04F, 0.02F);
    private static final Vec3 RELOAD_ADS_POSITION = new Vec3(-0.04F, 0.05F, 0.02F);
    private static final Vec3 EMPTY_ADS_ROTATION = new Vec3(-0.02F, -0.05F, 0.04F);
    private static final Vec3 EMPTY_ADS_POSITION = new Vec3(-0.06F, 0.04F, 0.03F);

    private static final WeaponDefinition.AdsConstraint ADS_CONSTRAINT =
            new WeaponDefinition.AdsConstraint(true, false, Double.NaN);

    @TempDir
    Path root;

    private ContentPack pack;
    private WeaponDefinition definition;

    @BeforeEach
    void setUp() throws Exception {
        WeaponDisplayCache.instance().clear();
        WeaponAnimationCache.instance().clear();
        write("assets/" + NAMESPACE + "/display/test/weapon.json", """
                {
                  "animations": "testpack:test/anim",
                  "model": "testpack:test/model",
                  "texture": "testpack:test/texture"
                }
                """);
        write("assets/" + NAMESPACE + "/animations/test/anim.animation.json", animations());
        pack = new ContentPack(NAMESPACE, ContentPackSource.BUNDLED,
                new PackMetadata(null, null, null, NAMESPACE, null, null), root, List.of(NAMESPACE));
        definition = definition();
    }

    @Test
    void aReloadStartedWhileAimingUsesItsOwnAuthoredAdsOffset() {
        WeaponViewController controller = activated();
        tick(controller, 16, true);
        assertVector(IDLE_ADS_ROTATION, pose(controller).bone("ads_offset").rotation(), 1.0E-4,
                "the idle ADS pose is the starting retention");

        assertTrue(controller.playReload(pack, definition, "anim.test.reload", 1.0, 0.0));
        tick(controller, 1, true);

        WeaponPose reload = pose(controller);
        assertNotNull(reload);
        assertVector(RELOAD_ADS_ROTATION, reload.bone("ads_offset").rotation(), 1.0E-4,
                "the reload clip's own rotation retention must win over the last idle sample");
        assertVector(RELOAD_ADS_POSITION, reload.bone("ads_offset").position(), 1.0E-4,
                "the reload clip's own position retention must win as well");
    }

    @Test
    void aReloadStartedBeforeAimingStillUsesTheSameAuthoredAdsOffset() {
        WeaponViewController controller = activated();
        tick(controller, 16, false);
        assertTrue(controller.playReload(pack, definition, "anim.test.reload", 1.0, 0.0));
        tick(controller, 1, false);
        tick(controller, 1, true);

        WeaponPose reload = pose(controller);
        assertNotNull(reload);
        assertVector(RELOAD_ADS_ROTATION, reload.bone("ads_offset").rotation(), 1.0E-4,
                "entering ADS during a reload must produce the same retention as entering it before the reload");
        assertVector(RELOAD_ADS_POSITION, reload.bone("ads_offset").position(), 1.0E-4);
    }

    @Test
    void releasingAndReengagingAimDuringAReloadKeepsTheSameRetention() {
        WeaponViewController controller = activated();
        tick(controller, 16, true);
        assertTrue(controller.playReload(pack, definition, "anim.test.reload", 1.0, 0.0));
        tick(controller, 1, true);
        tick(controller, 6, false);
        tick(controller, 1, true);

        WeaponPose reload = pose(controller);
        assertNotNull(reload);
        assertVector(RELOAD_ADS_ROTATION, reload.bone("ads_offset").rotation(), 1.0E-4,
                "releasing ADS and aiming again mid-reload must not switch the constraint to a different value");
        assertVector(RELOAD_ADS_POSITION, reload.bone("ads_offset").position(), 1.0E-4);
    }

    @Test
    void normalAndEmptyReloadsEachKeepTheirOwnRetention() {
        WeaponViewController normal = activated();
        tick(normal, 16, true);
        assertTrue(normal.playReload(pack, definition, "anim.test.reload", 1.0, 0.0));
        tick(normal, 1, true);
        assertVector(RELOAD_ADS_ROTATION, pose(normal).bone("ads_offset").rotation(), 1.0E-4);

        WeaponViewController empty = activated();
        tick(empty, 16, true);
        assertTrue(empty.playReload(pack, definition, "anim.test.reload_empty", 1.0, 0.0));
        tick(empty, 1, true);
        WeaponPose emptyPose = pose(empty);
        assertVector(EMPTY_ADS_ROTATION, emptyPose.bone("ads_offset").rotation(), 1.0E-4,
                "the empty reload has its own authored retention and must not inherit the normal reload's");
        assertVector(EMPTY_ADS_POSITION, emptyPose.bone("ads_offset").position(), 1.0E-4);
    }

    @Test
    void reloadAdsRetentionInterpolatesWithItsOwnKeyframes() {
        WeaponViewController controller = activated();
        tick(controller, 16, true);
        assertTrue(controller.playReload(pack, definition, "anim.test.reload_ramp", 1.0, 0.0));

        tick(controller, 10, true);
        Vec3 halfway = pose(controller).bone("ads_offset").rotation();
        assertEquals(RELOAD_ADS_ROTATION.x() * 0.5, halfway.x(), 0.02,
                "the constraint follows the interpolated reload keyframe, not a latched idle value");

        tick(controller, 12, true);
        assertVector(RELOAD_ADS_ROTATION, pose(controller).bone("ads_offset").rotation(), 1.0E-3,
                "the terminal reload keyframe is reached");
    }

    @Test
    void repeatedReloadsAndTheReturnToIdleAreDeterministic() {
        WeaponViewController controller = activated();
        tick(controller, 16, true);
        assertTrue(controller.playReload(pack, definition, "anim.test.reload", 1.0, 0.0));
        tick(controller, 1, true);
        WeaponPose first = pose(controller);
        assertVector(RELOAD_ADS_ROTATION, first.bone("ads_offset").rotation(), 1.0E-4);

        controller.finishReload(pack, definition);
        tick(controller, 12, true);
        assertVector(IDLE_ADS_ROTATION, pose(controller).bone("ads_offset").rotation(), 1.0E-4,
                "once the reload return fade is over, idle owns the retention again");

        assertTrue(controller.playReload(pack, definition, "anim.test.reload", 1.0, 0.0));
        tick(controller, 1, true);
        WeaponPose second = pose(controller);
        assertVector(RELOAD_ADS_ROTATION, second.bone("ads_offset").rotation(), 1.0E-4,
                "a repeated reload uses the same keyframe retention as the first one");
    }

    @Test
    void theConstraintCorrectsTheReloadBasePoseFromThatRetention() {
        WeaponViewController controller = activated();
        tick(controller, 16, true);
        assertTrue(controller.playReload(pack, definition, "anim.test.reload", 1.0, 0.0));
        tick(controller, 1, true);

        WeaponPose constrained = AdsConstraint.apply(pose(controller), model(), ADS_CONSTRAINT, 1.0);

        // base rotation (10, 20, 30) and reload retention (0.03, 0.04, 0.02) at full ADS.
        var base = constrained.bone("base");
        assertEquals(0.3F, base.rotation().x(), 1.0E-4);
        assertEquals(0.8F, base.rotation().y(), 1.0E-4);
        assertEquals(0.6F, base.rotation().z(), 1.0E-4);
        assertEquals(5.0F * 0.05F, base.position().y(), 1.0E-4,
                "the reload's position retention is applied to the reload's own base translation");
    }

    // ---------------------------------------------------------------- helpers

    private WeaponViewController activated() {
        WeaponViewController controller = new WeaponViewController();
        controller.activate(OWNER, pack, definition, 10);
        return controller;
    }

    private WeaponPose pose(WeaponViewController controller) {
        return controller.poseFor(pack, definition, 10, 0.0F);
    }

    private void tick(WeaponViewController controller, int ticks, boolean aiming) {
        for (int tick = 0; tick < ticks; tick++) {
            controller.tick(pack, definition, 10, TICK, MovementState.STILL, aiming);
        }
    }

    private static void assertVector(Vec3 expected, Vec3 actual, double delta, String message) {
        assertNotNull(actual, message);
        assertEquals(expected.x(), actual.x(), delta, message + " (x)");
        assertEquals(expected.y(), actual.y(), delta, message + " (y)");
        assertEquals(expected.z(), actual.z(), delta, message + " (z)");
    }

    private static void assertVector(Vec3 expected, Vec3 actual, double delta) {
        assertVector(expected, actual, delta, "vector");
    }

    private static WeaponModel model() {
        ModelBone base = new ModelBone("base", null, Vec3.ZERO, Vec3.ZERO, List.of(), List.of());
        ModelBone offset = new ModelBone("ads_offset", null, Vec3.ZERO, Vec3.ZERO, List.of(), List.of());
        return new WeaponModel(new ResourceId("test", "model"), "geometry.test", "1.8.0", 64, 64,
                List.of(base, offset), List.of(base, offset), 0, 0);
    }

    private WeaponDefinition definition() {
        return new WeaponDefinition(
                new ResourceId(NAMESPACE, "test/weapon"),
                new ResourceId(NAMESPACE, "test_weapon"),
                "testpack:test_weapon",
                "test_weapon",
                WeaponType.GUN,
                DISPLAY,
                List.of(),
                1.0,
                null,
                List.of(),
                1,
                false,
                WeaponDefinition.DEFAULT_TIME_BETWEEN_BURSTS,
                600,
                null,
                null,
                null,
                new WeaponDefinition.Aiming(true, false, false, 1.25, null, null, 1.0, 1.0, null, null,
                        ADS_CONSTRAINT, WeaponDefinition.AdsReloadZoom.DISABLED),
                List.of(),
                List.of(),
                null,
                Map.of(),
                Map.of(),
                null,
                null,
                List.of(new WeaponDefinition.AnimationSelection("anim.test.idle", 2.0, null)),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                null,
                null,
                null);
    }

    private void write(String path, String content) throws Exception {
        Path file = root.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
    }

    private static String animations() {
        return """
                {
                  "format_version": "1.8.0",
                  "animations": {
                    "anim.test.idle": {
                      "loop": true,
                      "animation_length": 2.0,
                      "bones": {
                        "base": { "position": [0, 0, 0] },
                        "ads_offset": { "rotation": [-0.03, -0.2, 0.1], "position": [-0.2, 0.3, 0.1] }
                      }
                    },
                    "anim.test.reload": {
                      "animation_length": 1.0,
                      "bones": {
                        "base": { "rotation": [10, 20, 30], "position": [0, 5, 0] },
                        "ads_offset": { "rotation": [-0.03, -0.04, 0.02], "position": [-0.04, 0.05, 0.02] }
                      }
                    },
                    "anim.test.reload_empty": {
                      "animation_length": 1.0,
                      "bones": {
                        "base": { "rotation": [10, 20, 30], "position": [0, 5, 0] },
                        "ads_offset": { "rotation": [-0.02, -0.05, 0.04], "position": [-0.06, 0.04, 0.03] }
                      }
                    },
                    "anim.test.reload_ramp": {
                      "animation_length": 1.0,
                      "bones": {
                        "base": { "rotation": [10, 20, 30], "position": [0, 5, 0] },
                        "ads_offset": {
                          "rotation": {
                            "0.0": [0, 0, 0],
                            "1.0": [-0.03, -0.04, 0.02]
                          },
                          "position": {
                            "0.0": [0, 0, 0],
                            "1.0": [-0.04, 0.05, 0.02]
                          }
                        }
                      }
                    }
                  }
                }
                """;
    }
}
