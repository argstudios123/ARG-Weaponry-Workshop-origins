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
import com.arg_studios.arg_weaponry.weapon.animation.MovementState;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponAnimationCache;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;

/**
 * The idle layer: a continuously sampled underlying contribution composed with the active animation.
 *
 * <p>The pack's idle clips <em>move</em> ({@code base} travels 0.8 units over two seconds) and own a bone no action clip
 * touches ({@code left_hand}), which is what makes "idle is still moving" and "idle is still contributing" measurable
 * instead of a matter of opinion. The action clips are static, so every change in the composed root belongs to the idle
 * layer alone.</p>
 */
class WeaponViewControllerIdleLayerTest {

    private static final String NAMESPACE = "testpack";
    private static final ResourceId DISPLAY = new ResourceId(NAMESPACE, "test/weapon");
    private static final WeaponViewController.Owner OWNER = new WeaponViewController.Owner(3, "testpack:test_weapon");
    private static final double TICK = 0.05;
    private static final double EPSILON = 1.0E-4;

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
    void theIdleClockKeepsRunningWhileAReloadPlays() {
        WeaponViewController controller = activated();
        assertTrue(controller.playReload(pack, definition, "anim.test.reload", 4.0));
        for (int tick = 0; tick < 6; tick++) {
            controller.tick(pack, definition, 10, TICK);
        }
        double early = rootY(controller, 10);
        for (int tick = 0; tick < 16; tick++) {
            controller.tick(pack, definition, 10, TICK);
        }
        double later = rootY(controller, 10);
        assertTrue(later > early + 0.1,
                "the idle movement keeps travelling during the reload (" + early + " -> " + later + ")");
        assertTrue(later >= 1.0,
                "and the reload's own root is never reduced by the idle layer (" + later + ")");
    }

    @Test
    void idleAddsToAChannelTheActionAlsoAnimates() {
        WeaponViewController controller = activated();
        assertTrue(controller.playReload(pack, definition, "anim.test.reload", 4.0));
        for (int tick = 0; tick < 16; tick++) {
            controller.tick(pack, definition, 10, TICK);
        }
        double composed = rootY(controller, 10);
        assertTrue(composed > 1.0 + EPSILON,
                "the idle movement is composed on top of the reload's own base channel (" + composed + ")");
        assertTrue(composed < 1.8,
                "it is added, never a replacement of the authored keyframes (" + composed + ")");
    }

    @Test
    void idleFillsAChannelTheActionNeverAnimates() {
        WeaponViewController controller = activated();
        assertTrue(controller.playReload(pack, definition, "anim.test.reload", 4.0));
        for (int tick = 0; tick < 8; tick++) {
            controller.tick(pack, definition, 10, TICK);
        }
        WeaponPose pose = controller.poseFor(pack, definition, 10, 0.0F);
        assertNotNull(pose.bone("left_hand"),
                "the idle clip still owns a bone the reload does not animate");
        assertEquals(-2.0, pose.bone("left_hand").position().y(), EPSILON,
                "and it is the idle clip's own authored value");
    }

    @Test
    void noTransformAccumulatesAcrossTicks() {
        WeaponViewController controller = activated();
        assertTrue(controller.playReload(pack, definition, "anim.test.reload", 4.0));
        for (int tick = 0; tick < 10; tick++) {
            controller.tick(pack, definition, 10, TICK);
        }
        double first = rootY(controller, 10);
        assertEquals(first, rootY(controller, 10), EPSILON,
                "sampling the same instant twice returns the same pose: nothing is added twice");
        for (int tick = 0; tick < 40; tick++) {
            controller.tick(pack, definition, 10, TICK);
        }
        double later = rootY(controller, 10);
        assertTrue(later >= 1.0 && later <= 1.8,
                "the idle contribution stays bounded by the idle clip's own amplitude (" + later + ")");
    }

    @Test
    void theIdleMovementSurvivesWalkingAndAirbornePoses() {
        // A plain idle run over the same ticks is the reference: its sway is the idle contribution that must stay alive
        // under the gait. Movement is additive, so the composed root is the walk pose PLUS the idle sway - not the walk
        // replacing the idle.
        WeaponViewController idleOnly = activated();
        for (int tick = 0; tick < 12; tick++) {
            idleOnly.tick(pack, definition, 10, TICK);
        }
        double idleSway = rootY(idleOnly, 10);
        assertTrue(idleSway > 0.1, "the idle clip really sways over these ticks (" + idleSway + ")");

        WeaponViewController walking = activated();
        MovementState walk = MovementState.of(1.0, 0.0, false, false);
        for (int tick = 0; tick < 12; tick++) {
            walking.tick(pack, definition, 10, TICK, walk);
        }
        WeaponPose walkPose = walking.poseFor(pack, definition, 10, 0.0F);
        assertEquals(5.0 + idleSway, walkPose.bone("base").position().y(), 1.0E-2,
                "movement is additive: the walk root plus the idle sway, so idle never disappears under the gait");
        assertNotNull(walkPose.bone("left_hand"), "and the idle clip still owns the bones the walk leaves alone");

        WeaponViewController airborne = activated();
        MovementState jump = MovementState.of(0.0, 0.0, false, true);
        for (int tick = 0; tick < 12; tick++) {
            airborne.tick(pack, definition, 10, TICK, jump);
        }
        WeaponPose airbornePose = airborne.poseFor(pack, definition, 10, 0.0F);
        assertNotNull(airbornePose.bone("base"), "the airborne pose is composed");
        assertNotNull(airbornePose.bone("left_hand"), "and idle keeps the bones the airborne pose does not animate");
    }

    @Test
    void theEmptyMagazineIdleVariantIsTheOneComposed() {
        WeaponViewController controller = new WeaponViewController();
        controller.activate(OWNER, pack, definition, 0);
        assertEquals("anim.test.idle_empty", controller.idleAnimation(),
                "the ammunition condition selects the empty variant");
        assertTrue(controller.playReload(pack, definition, "anim.test.reload", 4.0));
        for (int tick = 0; tick < 16; tick++) {
            controller.tick(pack, definition, 0, TICK);
        }
        double composed = rootY(controller, 0);
        assertTrue(composed < 1.0 - EPSILON,
                "the empty variant travels downwards, so its movement is the one composed (" + composed + ")");
    }

    // ---------------------------------------------------------------- fixture

    private WeaponViewController activated() {
        WeaponViewController controller = new WeaponViewController();
        controller.activate(OWNER, pack, definition, 10);
        return controller;
    }

    private double rootY(WeaponViewController controller, int ammoCount) {
        WeaponPose pose = controller.poseFor(pack, definition, ammoCount, 0.0F);
        return pose == null || pose.bone("base") == null ? Double.NaN : pose.bone("base").position().y();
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
                    "anim.test.idle": { "loop": true, "animation_length": 2.0,
                      "bones": { "base": { "position": { "0.0": [0, 0, 0], "2.0": [0, 0.8, 0] } },
                                 "left_hand": { "position": [1, -2, 0] } } },
                    "anim.test.idle_empty": { "loop": true, "animation_length": 2.0,
                      "bones": { "base": { "position": { "0.0": [0, 0, 0], "2.0": [0, -0.8, 0] } },
                                 "left_hand": { "position": [1, -2, 0] } } },
                    "anim.test.reload": { "animation_length": 4.0,
                      "bones": { "base": { "position": [0, 1, 0] } } },
                    "anim.test.inspect": { "animation_length": 4.0,
                      "bones": { "base": { "position": [0, 2, 0] } } },
                    "anim.model.walk_forward": { "loop": true, "animation_length": 0.7917,
                      "bones": { "base": { "position": [0, 5, 0] } } }
                  }
                }
                """;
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
                new WeaponDefinition.Aiming(true, false, false, 1.5, "linear", "smooth", 1.0, 1.0, null, null),
                List.of(),
                List.of(),
                null,
                Map.of(),
                Map.of(),
                null,
                null,
                List.of(new WeaponDefinition.AnimationSelection("anim.test.idle_empty", 2.0, "ammoCount == 0"),
                        new WeaponDefinition.AnimationSelection("anim.test.idle", 2.0, null)),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                null,
                null,
                null);
    }
}
