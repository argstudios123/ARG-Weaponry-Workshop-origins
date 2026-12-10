package com.arg_studios.arg_weaponry.client.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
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
import com.arg_studios.arg_weaponry.weapon.animation.AnimationChannel;
import com.arg_studios.arg_weaponry.weapon.animation.AnimationFile;
import com.arg_studios.arg_weaponry.weapon.animation.BedrockAnimation;
import com.arg_studios.arg_weaponry.weapon.animation.BoneAnimation;
import com.arg_studios.arg_weaponry.weapon.animation.GlobalAdsOffsetLayer;
import com.arg_studios.arg_weaponry.weapon.animation.LoopMode;
import com.arg_studios.arg_weaponry.weapon.animation.MovementState;
import com.arg_studios.arg_weaponry.weapon.animation.SampledBone;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponAnimationCache;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;

/**
 * End-to-end proof of exclusive {@code ads_offset} ownership through the real {@link WeaponViewController}: the composed pose
 * carries the active clip's name, so {@link GlobalAdsOffsetLayer} can tell from clip data that a reload/inspect pose owns the
 * bone (global contributes nothing) while an idle pose that authors no {@code ads_offset} receives the global offset.
 */
class WeaponViewControllerAdsOffsetOwnershipTest {

    private static final String NAMESPACE = "testpack";
    private static final ResourceId DISPLAY = new ResourceId(NAMESPACE, "test/weapon");
    private static final WeaponViewController.Owner OWNER = new WeaponViewController.Owner(3, "testpack:test_weapon");
    private static final double TICK = 0.05;

    private static final String IDLE = "anim.test.idle";
    private static final String RELOAD = "anim.test.reload";
    private static final String INSPECT = "anim.test.inspect";
    private static final String GLOBAL = "anim.model.all_ads_offset";

    private static final Vec3 GLOBAL_ROT = new Vec3(-0.1F, -0.1F, 0.2F);
    private static final Vec3 GLOBAL_POS = new Vec3(-0.1F, 0.2F, 0.2F);
    private static final WeaponDefinition.AdsConstraint FULL_WEIGHT =
            new WeaponDefinition.AdsConstraint(true, true, 0.5, 1.0);

    @TempDir
    Path root;

    private ContentPack pack;
    private WeaponDefinition definition;

    @BeforeEach
    void setUp() throws Exception {
        WeaponDisplayCache.instance().clear();
        WeaponAnimationCache.instance().clear();
        GlobalAdsOffsetLayer.reset();
        write("assets/" + NAMESPACE + "/display/test/weapon.json",
                "{ \"animations\": \"testpack:test/anim\", \"model\": \"testpack:test/model\", \"texture\": \"testpack:test/texture\" }");
        write("assets/" + NAMESPACE + "/animations/test/anim.animation.json", animations());
        pack = new ContentPack(NAMESPACE, ContentPackSource.BUNDLED,
                new PackMetadata(null, null, null, NAMESPACE, null, null), root, List.of(NAMESPACE));
        definition = definition();
    }

    @Test
    void anIdlePoseThatAuthorsNoAdsOffsetReceivesTheGlobalOffset() {
        WeaponViewController controller = aimedAtIdle();
        WeaponPose idle = controller.poseFor(pack, definition, 10, 0.0F);
        assertEquals(IDLE, idle.animationName(), "the composed pose names the active clip");

        bindGlobal();
        WeaponPose applied = GlobalAdsOffsetLayer.apply(idle, FULL_WEIGHT, 1.0, 0.0F);
        assertNotSame(idle, applied, "the global offset was applied to the non-owning idle clip");
        assertNotNull(applied.bone("ads_offset"), "the idle clip received the global ads_offset");
        assertVector(GLOBAL_POS, applied.bone("ads_offset").position(), "the global position was applied to idle");
    }

    @Test
    void aReloadPoseThatAuthorsAdsOffsetOwnsTheBoneAndGetsNoGlobalOffset() {
        WeaponViewController controller = aimedAtIdle();
        WeaponPose idle = controller.poseFor(pack, definition, 10, 0.0F);
        bindGlobal();
        assertNotSame(idle, GlobalAdsOffsetLayer.apply(idle, FULL_WEIGHT, 1.0, 0.0F),
                "sanity: while idle the global applies (idle authors no ads_offset)");

        controller.playReload(pack, definition, RELOAD, 4.0);
        for (int i = 0; i < 8; i++) {
            controller.tick(pack, definition, 10, TICK, MovementState.STILL, true);
            controller.poseFor(pack, definition, 10, 0.0F);
        }
        WeaponPose reload = controller.poseFor(pack, definition, 10, 0.0F);
        assertEquals(RELOAD, reload.animationName(), "the composed pose names the active reload clip");
        assertNotNull(reload.bone("ads_offset"), "the reload authors its own ads_offset");

        WeaponPose applied = GlobalAdsOffsetLayer.apply(reload, FULL_WEIGHT, 1.0, 0.0F);
        assertSame(reload, applied, "the reload owns the bone, so the global offset contributes nothing");
        assertVector(reload.bone("ads_offset").position(), applied.bone("ads_offset").position(),
                "the reload's own ads_offset position is preserved exactly");
    }

    @Test
    void anInspectPoseThatAuthorsAdsOffsetOwnsTheBoneAndGetsNoGlobalOffset() {
        WeaponViewController controller = aimedAtIdle();
        bindGlobal();
        controller.playInspect(pack, definition, INSPECT, 3.0);
        for (int i = 0; i < 8; i++) {
            controller.tick(pack, definition, 10, TICK, MovementState.STILL, true);
            controller.poseFor(pack, definition, 10, 0.0F);
        }
        WeaponPose inspect = controller.poseFor(pack, definition, 10, 0.0F);
        assertEquals(INSPECT, inspect.animationName(), "the composed pose names the active inspect clip");
        assertSame(inspect, GlobalAdsOffsetLayer.apply(inspect, FULL_WEIGHT, 1.0, 0.0F),
                "the inspect owns the bone, so the global offset contributes nothing");
    }


    // ---------------------------------------------------------------- helpers

    private WeaponViewController aimedAtIdle() {
        WeaponViewController controller = new WeaponViewController();
        controller.activate(OWNER, pack, definition, 10);
        // Render every frame like the game, so the controller captures the idle ADS retention from the composed pose.
        for (int i = 0; i < 12; i++) {
            controller.tick(pack, definition, 10, TICK, MovementState.STILL, true);
            controller.poseFor(pack, definition, 10, 0.0F);
        }
        return controller;
    }

    private void bindGlobal() {
        BedrockAnimation clip = new BedrockAnimation(GLOBAL, 1.0, LoopMode.LOOP, Map.of("ads_offset",
                new BoneAnimation("ads_offset",
                        AnimationChannel.Constant.ofVector(GLOBAL_ROT),
                        AnimationChannel.Constant.ofVector(GLOBAL_POS),
                        null)));
        // The document names the same clips the controller plays; ownership is read from it, per clip.
        Map<String, BedrockAnimation> clips = new LinkedHashMap<>();
        clips.put(IDLE, nonOwner(IDLE));
        clips.put(RELOAD, owner(RELOAD, new Vec3(0.1F, 0.2F, 0.3F), new Vec3(3.0F, 4.0F, 5.0F)));
        clips.put(INSPECT, owner(INSPECT, new Vec3(0.4F, -0.3F, 0.2F), new Vec3(0.5F, 0.25F, -0.15F)));
        AnimationFile document = new AnimationFile(new ResourceId(NAMESPACE, "test/anim"), "1.8.0", clips);
        GlobalAdsOffsetLayer.tick(clip, document, 0.0);
        assertNotNull(GlobalAdsOffsetLayer.clip(), "the global clip is bound");
        assertNotNull(GlobalAdsOffsetLayer.file(), "the ownership document is bound");
    }

    private static BedrockAnimation nonOwner(String name) {
        return new BedrockAnimation(name, 1.0, LoopMode.LOOP, Map.of("base",
                new BoneAnimation("base", null, AnimationChannel.Constant.ofVector(new Vec3(0, 1, 0)), null)));
    }

    private static BedrockAnimation owner(String name, Vec3 position, Vec3 rotation) {
        Map<String, BoneAnimation> bones = new LinkedHashMap<>();
        bones.put("base", new BoneAnimation("base", null, AnimationChannel.Constant.ofVector(new Vec3(0, 1, 0)), null));
        bones.put("ads_offset", new BoneAnimation("ads_offset",
                AnimationChannel.Constant.ofVector(rotation),
                AnimationChannel.Constant.ofVector(position),
                null));
        return new BedrockAnimation(name, 1.0, LoopMode.LOOP, bones);
    }

    private static void assertVector(Vec3 expected, Vec3 actual, String message) {
        assertNotNull(actual, message);
        assertEquals(expected.x(), actual.x(), 1.0E-4F, message + " (x)");
        assertEquals(expected.y(), actual.y(), 1.0E-4F, message + " (y)");
        assertEquals(expected.z(), actual.z(), 1.0E-4F, message + " (z)");
    }

    private void write(String path, String content) throws Exception {
        Path file = root.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
    }

    private static String animations() {
        return """
                { "format_version": "1.8.0", "animations": {
                    "anim.test.idle": { "loop": true, "animation_length": 2.0, "bones": {
                      "base": { "position": [0, 0, 0] } } },
                    "anim.test.reload": { "animation_length": 4.0, "bones": {
                      "base": { "position": [0, 1, 0] },
                      "ads_offset": { "position": [0.1, 0.2, 0.3], "rotation": [3, 4, 5] } } },
                    "anim.test.inspect": { "animation_length": 3.0, "bones": {
                      "base": { "position": [0, 2, 0] },
                      "ads_offset": { "position": [0.4, -0.3, 0.2], "rotation": [0.5, 0.25, -0.15] } } }
                } }
                """;
    }

    private WeaponDefinition definition() {
        return new WeaponDefinition(
                new ResourceId(NAMESPACE, "test/weapon"), new ResourceId(NAMESPACE, "test_weapon"),
                "testpack:test_weapon", "test_weapon", WeaponType.GUN, DISPLAY, List.of(), 1.0, null, List.of(),
                1, false, WeaponDefinition.DEFAULT_TIME_BETWEEN_BURSTS, 600, null, null, null,
                new WeaponDefinition.Aiming(true, false, false, 1.5, "linear", "smooth", 1.0, 1.0, null, null),
                List.of(), List.of(), null, Map.of(), Map.of(), null, null,
                List.of(new WeaponDefinition.AnimationSelection("anim.test.idle", 2.0, null)),
                List.of(), List.of(), List.of(), List.of(), List.of(), null, null, null);
    }
}

