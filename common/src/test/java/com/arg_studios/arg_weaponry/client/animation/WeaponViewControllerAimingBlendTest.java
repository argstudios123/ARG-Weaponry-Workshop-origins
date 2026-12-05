package com.arg_studios.arg_weaponry.client.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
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
 * ADS blending as the renderer sees it: ADS idle, ADS idle empty, ADS walking and ADS firing share one continuous pose.
 *
 * <p>The pack is built at runtime so every assertion is about a pose a caller renders, not about a flag. The aiming walk in
 * the primary pack deliberately authors no {@code ads_offset} keyframes, while a second pack does - both cases have to work,
 * because the constraint must not depend on an author adding keyframes to the walk clip.</p>
 */
class WeaponViewControllerAimingBlendTest {

    private static final String NAMESPACE = "testpack";
    private static final ResourceId DISPLAY = new ResourceId(NAMESPACE, "test/weapon");
    private static final ResourceId DISPLAY_WITH_AUTHORED_ADS = new ResourceId(NAMESPACE, "test/weapon_authored_ads");
    private static final WeaponViewController.Owner OWNER =
            new WeaponViewController.Owner(3, "testpack:test_weapon");
    private static final double TICK = 0.05;
    private static final int FRAMES_PER_TICK = 4;

    /** The ADS idle retention authored by the fixtures. */
    private static final Vec3 IDLE_ADS_ROTATION = new Vec3(-0.03F, -0.2F, 0.1F);
    private static final Vec3 IDLE_ADS_POSITION = new Vec3(-0.2F, 0.3F, 0.1F);

    /** The retention the firing clip carries on its own; it must not replace the ADS one. */
    private static final Vec3 FIRE_ADS_ROTATION = new Vec3(-0.03F, -0.03F, 0.02F);
    private static final Vec3 FIRE_ADS_POSITION = new Vec3(-0.04F, 0.03F, 0.002F);

    /** The retention a walk clip that authors the bone uses, in the second pack. */
    private static final Vec3 WALK_ADS_ROTATION = new Vec3(-0.02F, -0.1F, 0.05F);
    private static final Vec3 WALK_ADS_POSITION = new Vec3(-0.1F, 0.2F, 0.05F);

    private static final WeaponDefinition.AdsConstraint ADS_CONSTRAINT =
            new WeaponDefinition.AdsConstraint(true, false, Double.NaN);

    private static final MovementState WALKING = new MovementState(1.0, 0.0, false, false);

    @TempDir
    Path root;

    private ContentPack pack;
    private WeaponDefinition definition;
    private WeaponDefinition authoredAdsDefinition;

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
        write("assets/" + NAMESPACE + "/display/test/weapon_authored_ads.json", """
                {
                  "animations": "testpack:test/anim_authored_ads",
                  "model": "testpack:test/model",
                  "texture": "testpack:test/texture"
                }
                """);
        write("assets/" + NAMESPACE + "/animations/test/anim.animation.json", animations(false));
        write("assets/" + NAMESPACE + "/animations/test/anim_authored_ads.animation.json", animations(true));
        pack = new ContentPack(NAMESPACE, ContentPackSource.BUNDLED,
                new PackMetadata(null, null, null, NAMESPACE, null, null), root, List.of(NAMESPACE));
        definition = definition(DISPLAY, "test/weapon");
        authoredAdsDefinition = definition(DISPLAY_WITH_AUTHORED_ADS, "test/weapon_authored_ads");
    }

    @Test
    void adsIdleAndAdsWalkingCrossfadeWithoutAStep() {
        WeaponViewController controller = activated(definition);
        tick(controller, definition, 10, 10, MovementState.STILL, true);

        List<Double> frames = new ArrayList<>();
        frames.addAll(record(controller, definition, 10, 16, MovementState.STILL, true));
        frames.addAll(record(controller, definition, 10, 24, WALKING, true));
        frames.addAll(record(controller, definition, 10, 24, MovementState.STILL, true));

        assertContinuous(frames, 0.25, "ADS idle -> ADS walking -> ADS idle");
        assertTrue(peak(frames) > 0.3, "the aimed gait really moved the pose (" + peak(frames) + ")");
        assertEquals(0.0, frames.get(frames.size() - 1), 0.05,
                "the pose settles back on the ADS idle after the walk ends");
    }

    @Test
    void firingWhileAdsWalkingKeepsTheFiringClipsOwnAdsOffset() {
        WeaponViewController controller = activated(definition);
        tick(controller, definition, 10, 10, MovementState.STILL, true);
        WeaponPose idle = pose(controller, definition, 10);
        assertVector(IDLE_ADS_ROTATION, idle.bone("ads_offset").rotation(), 1.0E-4,
                "the idle phase is the ADS retention reference");

        tick(controller, definition, 10, 24, WALKING, true);
        WeaponPose walking = pose(controller, definition, 10);
        assertVector(IDLE_ADS_ROTATION, walking.bone("ads_offset").rotation(), 1.0E-4,
                "the aiming walk has no ads_offset keyframes, so the ADS idle retention is used");

        assertTrue(controller.playFire(pack, definition, 10));
        // Let the entry cross-fade finish so the firing clip's own ads_offset is fully on screen; the clip lasts 0.6 s, so a
        // few 50 ms ticks stay well inside the shot.
        tick(controller, definition, 10, 4, WALKING, true);
        WeaponPose fired = pose(controller, definition, 10);
        assertNotNull(fired);
        // [Per-animation ADS offset] The firing clip authors ads_offset, so its own keyframes are retained instead of being
        // replaced by the idle retention; the weapon's global all_ads_offset is combined on top of them later, in
        // GlobalAdsOffsetLayer.apply (applied when the pose is drawn), so both sources contribute.
        assertVector(FIRE_ADS_ROTATION, fired.bone("ads_offset").rotation(), 1.0E-4,
                "the firing clip's own ads_offset is retained instead of the idle retention");
        assertVector(FIRE_ADS_POSITION, fired.bone("ads_offset").position(), 1.0E-4,
                "both rotation and position of the firing clip's ads_offset survive the shot");

        // The constraint reads the evaluated pose. With the firing clip's own retention it keeps 3 % of X and Y and 2 % of Z,
        // not the 20 %/10 % the idle retention would have kept.
        WeaponPose constrained = AdsConstraint.apply(fired, model(), ADS_CONSTRAINT, 1.0);
        Vec3 animatedRotation = fired.bone("base").rotation();
        Vec3 animatedPosition = fired.bone("base").position();
        assertVector(new Vec3(animatedRotation.x() * 0.03F, animatedRotation.y() * 0.03F,
                        animatedRotation.z() * 0.02F), constrained.bone("base").rotation(), 1.0E-4,
                "the ADS constraint uses the firing clip's own retention");
        assertVector(new Vec3(animatedPosition.x() * 0.04F, animatedPosition.y() * 0.03F,
                        animatedPosition.z() * 0.002F), constrained.bone("base").position(), 1.0E-4,
                "and it corrects the evaluated base position with the firing clip's own retention");
    }

    @Test
    void theFirstShotStartsFromTheAdsPoseInsteadOfSnappingToTheRawClip() {
        WeaponViewController controller = activated(definition);
        tick(controller, definition, 10, 10, MovementState.STILL, true);
        tick(controller, definition, 10, 24, WALKING, true);
        WeaponPose before = pose(controller, definition, 10);
        assertNotNull(before);
        double adsWalkY = before.bone("base").position().y();
        assertTrue(adsWalkY > 0.3, "the ADS walk pose is on screen before the shot (" + adsWalkY + ")");

        assertTrue(controller.playFire(pack, definition, 10));
        WeaponPose atStart = pose(controller, definition, 10);
        assertNotNull(atStart);
        assertEquals(adsWalkY, atStart.bone("base").position().y(), 0.01,
                "the first frame of the shot is still the ADS pose, not the raw firing clip");

        tick(controller, definition, 10, 1, WALKING, true);
        WeaponPose afterOneTick = pose(controller, definition, 10);
        assertNotNull(afterOneTick);
        double firingY = 2.4 + adsWalkY;
        assertTrue(afterOneTick.bone("base").position().y() > adsWalkY + 0.1,
                "the shot starts moving towards its recoil");
        assertTrue(afterOneTick.bone("base").position().y() < firingY - 0.01,
                "a single 50 ms tick cannot complete the 80 ms cross-fade; it must not snap to " + firingY);
    }


    @Test
    void firingReturnsToTheAimedWalkWithoutAStep() {
        WeaponViewController controller = activated(definition);
        tick(controller, definition, 10, 10, MovementState.STILL, true);
        tick(controller, definition, 10, 24, WALKING, true);
        WeaponPose before = pose(controller, definition, 10);
        assertNotNull(before, "the ADS walk was rendered before the shot");
        assertTrue(controller.playFire(pack, definition, 10));

        List<Double> frames = record(controller, definition, 10, 30, WALKING, true);
        assertContinuous(frames, 0.6, "ADS walk firing and return");
        assertFalse(controller.isFirePlaying(), "the shot finishes and hands playback back");
        WeaponPose end = pose(controller, definition, 10);
        assertNotNull(end);
        assertEquals(0.4, end.bone("base").position().y(), 0.05,
                "playback returns to the aimed gait");
        assertVector(IDLE_ADS_ROTATION, end.bone("ads_offset").rotation(), 1.0E-4,
                "the ADS retention is the same before, during and after the shot");
    }

    @Test
    void anAimingWalkThatAuthorsAdsOffsetUsesItsEvaluatedRetention() {
        WeaponViewController controller = activated(authoredAdsDefinition);
        tick(controller, authoredAdsDefinition, 10, 10, MovementState.STILL, true);
        tick(controller, authoredAdsDefinition, 10, 24, WALKING, true);
        WeaponPose walking = pose(controller, authoredAdsDefinition, 10);
        assertNotNull(walking);
        assertVector(WALK_ADS_ROTATION, walking.bone("ads_offset").rotation(), 1.0E-4,
                "the walk clip's own evaluated retention is used while walking");

        assertTrue(controller.playFire(pack, authoredAdsDefinition, 10));
        tick(controller, authoredAdsDefinition, 10, 1, WALKING, true);
        WeaponPose fired = pose(controller, authoredAdsDefinition, 10);
        assertNotNull(fired);
        assertVector(WALK_ADS_ROTATION, fired.bone("ads_offset").rotation(), 1.0E-4,
                "and the shot preserves that evaluated retention instead of the firing default");
        assertVector(WALK_ADS_POSITION, fired.bone("ads_offset").position(), 1.0E-4,
                "position retention is preserved as well");
    }

    @Test
    void adsIdleEmptyCrossfadesFromAdsIdleAndKeepsTheRetention() {
        WeaponViewController controller = activated(definition);
        tick(controller, definition, 10, 12, MovementState.STILL, true);
        assertEquals(0.0, pose(controller, definition, 10).bone("base").position().y(), 0.01,
                "the full-magazine ADS idle is the starting pose");

        List<Double> frames = record(controller, definition, 0, 24, MovementState.STILL, true);
        assertContinuous(frames, 0.15, "ADS idle -> ADS idle empty");
        assertEquals(-0.1, frames.get(frames.size() - 1), 0.02,
                "the empty-magazine ADS idle is reached");
        assertVector(IDLE_ADS_ROTATION, pose(controller, definition, 0).bone("ads_offset").rotation(), 1.0E-4,
                "the retention is identical between the two idle clips");
    }


    // ---------------------------------------------------------------- helpers

    private WeaponViewController activated(WeaponDefinition weapon) {
        WeaponViewController controller = new WeaponViewController();
        controller.activate(OWNER, pack, weapon, 10);
        return controller;
    }

    private WeaponPose pose(WeaponViewController controller, WeaponDefinition weapon, int ammoCount) {
        return controller.poseFor(pack, weapon, ammoCount, 0.0F);
    }

    private void tick(WeaponViewController controller, WeaponDefinition weapon, int ammoCount, int ticks,
                      MovementState movement, boolean aiming) {
        for (int tick = 0; tick < ticks; tick++) {
            controller.tick(pack, weapon, ammoCount, TICK, movement, aiming);
        }
    }

    /** Records one frame per {@code FRAMES_PER_TICK} of the given number of ticks. */
    private List<Double> record(WeaponViewController controller, WeaponDefinition weapon, int ammoCount, int ticks,
                                MovementState movement, boolean aiming) {
        List<Double> frames = new ArrayList<>();
        for (int tick = 0; tick < ticks; tick++) {
            for (int frame = 0; frame < FRAMES_PER_TICK; frame++) {
                WeaponPose pose = controller.poseFor(pack, weapon, ammoCount, frame / (float) FRAMES_PER_TICK);
                frames.add(pose == null ? Double.NaN : pose.bone("base").position().y());
            }
            controller.tick(pack, weapon, ammoCount, TICK, movement, aiming);
        }
        return frames;
    }

    private static double peak(List<Double> frames) {
        double best = Double.NEGATIVE_INFINITY;
        for (double value : frames) {
            best = Math.max(best, value);
        }
        return best;
    }

    private static void assertContinuous(List<Double> frames, double maxStep, String label) {
        assertFalse(frames.isEmpty(), label + ": frames were recorded");
        double largest = 0.0;
        for (int index = 0; index < frames.size(); index++) {
            assertTrue(Double.isFinite(frames.get(index)), label + ": frame " + index + " drew a pose");
            if (index > 0) {
                largest = Math.max(largest, Math.abs(frames.get(index) - frames.get(index - 1)));
            }
        }
        assertTrue(largest < maxStep, label + ": no frame may step more than " + maxStep + ", but the largest step was "
                + largest + " (" + frames + ")");
    }

    private static void assertVector(Vec3 expected, Vec3 actual, double delta, String message) {
        assertNotNull(actual, message);
        assertEquals(expected.x(), actual.x(), delta, message + " (x)");
        assertEquals(expected.y(), actual.y(), delta, message + " (y)");
        assertEquals(expected.z(), actual.z(), delta, message + " (z)");
    }


    private WeaponDefinition definition(ResourceId display, String identity) {
        return new WeaponDefinition(
                new ResourceId(NAMESPACE, identity),
                new ResourceId(NAMESPACE, "test_weapon"),
                "testpack:test_weapon",
                "test_weapon",
                WeaponType.GUN,
                display,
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
                List.of(new WeaponDefinition.AnimationSelection("anim.test.idle_empty", 2.0, "ammoCount == 0"),
                        new WeaponDefinition.AnimationSelection("anim.test.idle", 2.0, null)),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(new WeaponDefinition.AnimationSelection("anim.test.fire", 0.6, null)),
                null,
                null,
                null);
    }

    private static WeaponModel model() {
        ModelBone base = new ModelBone("base", null, Vec3.ZERO, Vec3.ZERO, List.of(), List.of());
        ModelBone offset = new ModelBone("ads_offset", null, Vec3.ZERO, Vec3.ZERO, List.of(), List.of());
        return new WeaponModel(new ResourceId("test", "model"), "geometry.test", "1.8.0", 64, 64,
                List.of(base, offset), List.of(base, offset), 0, 0);
    }

    /**
     * @param authoredAds whether the aiming walk clip authors {@code ads_offset}
     * @return the animation document used by the temporary pack
     */
    private static String animations(boolean authoredAds) {
        String walkOffset = authoredAds
                ? ", \"ads_offset\": { \"rotation\": [-0.02, -0.1, 0.05], \"position\": [-0.1, 0.2, 0.05] }"
                : "";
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
                    "anim.test.idle_empty": {
                      "loop": true,
                      "animation_length": 2.0,
                      "bones": {
                        "base": { "position": [0, -0.1, 0] },
                        "ads_offset": { "rotation": [-0.03, -0.2, 0.1], "position": [-0.2, 0.3, 0.1] }
                      }
                    },
                    "anim.test.fire": {
                      "animation_length": 0.6,
                      "bones": {
                        "base": { "rotation": [10, 20, 30], "position": [0, 2.4, 0] },
                        "bolt2": { "position": [0, 0, 1] },
                        "ads_offset": { "rotation": [-0.03, -0.03, 0.02], "position": [-0.04, 0.03, 0.002] }
                      }
                    },
                    "anim.test.walk_forward": {
                      "loop": true,
                      "animation_length": 1.0,
                      "bones": { "base": { "position": [0, 0.2, 0] } }
                    },
                    "anim.test.walk_aiming": {
                      "loop": true,
                      "animation_length": 1.0,
                      "bones": { "base": { "position": [0, 0.4, 0] }%s }
                    }
                  }
                }
                """.formatted(walkOffset);
    }

    private void write(String path, String content) throws Exception {
        Path file = root.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
    }
}

