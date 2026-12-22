package com.arg_studios.arg_weaponry.weapon.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.joml.Matrix4f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.client.render.WeaponLocatorPositions;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import com.arg_studios.arg_weaponry.weapon.molang.MolangScript;

/**
 * The particle keyframe's {@code locator} and {@code pre_effect_script}: where the particle is spawned and what its
 * script decides.
 *
 * <p>The model is built here with two bones ({@code base} and its child {@code muzzle}) and the frame is captured with
 * a known matrix and camera position, so "the particle spawns at the locator's animated position" is an exact
 * assertion and not a rendering check.</p>
 */
class ParticleKeyframeTest {

    private static final double TICK = 0.05;

    /** The name no code knows, so nothing can be special-cased. */
    private static final String UNKNOWN = "anim.model.particle_clip_invented_for_this_test";

    private static final Vec3 MUZZLE_PIVOT = new Vec3(0.0F, 0.0F, -10.0F);

    private static final WeaponModel MODEL = model();

    @AfterEach
    void cleanUp() {
        WeaponLocatorPositions.clear();
        AnimationKeyframes.listen(null);
    }

    // --- the locator ---

    @Test
    void aParticleKeyframeWithALocatorSpawnsAtThatLocator() {
        capture(WeaponPose.NONE);

        WeaponLocatorPositions.Placed placed = WeaponLocatorPositions.place("muzzle");

        assertNotNull(placed, "the model has a bone called muzzle");
        Vec3 position = placed.position();
        assertEquals(100.0, position.x(), 1.0E-4, "camera X plus the locator's model X");
        assertEquals(64.0, position.y(), 1.0E-4);
        assertEquals(-20.0 - 10.0 * UNITS_PER_BLOCK, position.z(), 1.0E-4,
                "camera Z plus the locator's pivot, in blocks");
    }

    @Test
    void theLocatorFollowsTheModelAsItAnimates() {
        capture(WeaponPose.NONE);
        Vec3 rest = WeaponLocatorPositions.place("muzzle").position();

        // The clip moves the locator one model unit up, as an animation's position channel does.
        WeaponPose moved = pose(new SampledBone("muzzle", null, new Vec3(0.0F, 1.0F, 0.0F), null));
        capture(moved);
        Vec3 animated = WeaponLocatorPositions.place("muzzle").position();

        assertEquals(UNITS_PER_BLOCK, animated.y() - rest.y(), 1.0E-4, "the spawn follows the animated position");
        assertEquals(rest.x(), animated.x(), 1.0E-4);
        assertEquals(rest.z(), animated.z(), 1.0E-4);
    }

    @Test
    void theLocatorTurnAndScaleApplyToTheScriptsOffset() {
        capture(WeaponPose.NONE);
        WeaponLocatorPositions.Placed rest = WeaponLocatorPositions.place("muzzle");

        // One block forward along the locator's own Z, at the rest frame: the placement scales model units to blocks.
        Vec3 forward = rest.offsetBlocks(0.0, 0.0, -1.0);
        assertEquals(1.0, Math.sqrt(forward.x() * forward.x() + forward.y() * forward.y()
                + forward.z() * forward.z()), 1.0E-3, "one block stays one block");

        // An animated scale doubles whatever the script asks for.
        WeaponPose scaled = pose(new SampledBone("muzzle", null, null, new Vec3(2.0F, 2.0F, 2.0F)));
        capture(scaled);
        Vec3 doubled = WeaponLocatorPositions.place("muzzle").offsetBlocks(0.0, 0.0, -1.0);
        assertEquals(2.0, Math.sqrt(doubled.x() * doubled.x() + doubled.y() * doubled.y()
                + doubled.z() * doubled.z()), 1.0E-3, "the animated scale applies to the offset");

        // An animated rotation turns the offset with the bone instead of leaving it pointing straight ahead.
        WeaponPose turned = pose(new SampledBone("base", new Vec3(0.0F, 90.0F, 0.0F), null, null));
        capture(turned);
        Vec3 sideway = WeaponLocatorPositions.place("muzzle").offsetBlocks(0.0, 0.0, -1.0);
        assertTrue(Math.abs(sideway.x()) > Math.abs(sideway.z()),
                "a quarter turn about Y points the offset sideways, not forward");
    }

    @Test
    void aLocatorTheModelDoesNotHavePlacesNothingAndTheParticleFallsBackToThePlayer() {
        capture(WeaponPose.NONE);

        assertNull(WeaponLocatorPositions.place("no_such_locator"),
                "an unknown locator must leave the caller to fall back to the player");
        assertNull(WeaponLocatorPositions.place(""));
        assertNotNull(WeaponLocatorPositions.place("muzzle"));

        WeaponLocatorPositions.clear();
        assertNull(WeaponLocatorPositions.place("muzzle"), "no frame means no locator position");
    }

    @Test
    void aKeyframeWithoutALocatorHasAnEmptyLocatorName() {
        assertTrue(new AnimationKeyframe.Particle(0.5, id("arg_pack:test"), "", "").locator().isEmpty());
        assertTrue(new AnimationKeyframe.Particle(0.5, id("arg_pack:test"), null, null).locator().isEmpty());
    }

    // --- the script ---

    @Test
    void thePreEffectScriptIsEvaluatedBeforeTheSpawn() {
        MolangScript.Result script = MolangScript.evaluate(
                "variable.count = 3; variable.ox = 0.5; variable.oy = -0.25; variable.vx = 0.1;"
                        + " temp.t = variable.ox * 2; variable.vz = temp.t;");

        assertTrue(script.isValid(), script.error());
        ParticleKeyframeSpawn spawn = ParticleKeyframeSpawn.from(script);
        assertEquals(3, spawn.count(), "variable.count decides how many particles are spawned");
        assertEquals(0.5, spawn.offsetX(), 1.0E-9);
        assertEquals(-0.25, spawn.offsetY(), 1.0E-9);
        assertEquals(0.1, spawn.velocityX(), 1.0E-9);
        assertEquals(1.0, spawn.velocityZ(), 1.0E-9, "temp.* is scratch and the arithmetic still applies");
    }

    @Test
    void theScriptLanguageIsMolangArithmetic() {
        assertEquals(1.0, MolangScript.evaluate("variable.x = 3 > 2 ? 1 : 0").number("x", -1.0), 1.0E-9);
        assertEquals(4.0, MolangScript.evaluate("variable.x = math.max(2, 4)").number("x", -1.0), 1.0E-9);
        assertEquals(0.5, MolangScript.evaluate("variable.x = math.clamp(5, 0, 0.5)").number("x", -1.0), 1.0E-9);
        assertEquals(2.0, MolangScript.evaluate("variable.x = -(-2)").number("x", -1.0), 1.0E-9);
        assertEquals(0.5, MolangScript.evaluate("variable.x = 1; variable.x += 0.5; variable.x -= 1")
                .number("x", -1.0), 1.0E-9, "the compound assignments accumulate on the variable");
        assertEquals(1.5, MolangScript.evaluate("variable.x = query.anim_time", 1.5, () -> 0.0)
                .number("x", -1.0), 1.0E-9, "query.anim_time is the keyframe's own time");
        assertEquals(0.0, MolangScript.evaluate("variable.x = math.random(0, 1)").number("x", -1.0), 1.0E-9,
                "math.random with no random source is deterministic");
    }

    @Test
    void aScriptThatCannotBeEvaluatedLeavesTheSpawnAtItsDefaults() {
        MolangScript.Result broken = MolangScript.evaluate("variable.count = ");

        assertFalse(broken.isValid());
        assertNotNull(broken.error());
        assertTrue(broken.variables().isEmpty());
        assertEquals(ParticleKeyframeSpawn.DEFAULT, ParticleKeyframeSpawn.from(broken),
                "the particle is still spawned, with the defaults");
        assertEquals(ParticleKeyframeSpawn.DEFAULT, ParticleKeyframeSpawn.from(null));
    }

    @Test
    void unsafeScriptTextIsNeverRun() {
        for (String text : new String[] {"/kill @e", "summon minecraft:tnt ~ ~ ~", "run_command(\"rm -rf\")",
                "variable.x = 1; tellraw @a hi", "execute as @a run function evil:boom"}) {
            MolangScript.Result result = MolangScript.evaluate(text);
            assertFalse(result.isValid(), "must be refused: " + text);
            assertTrue(result.variables().isEmpty(), "nothing may be assigned by: " + text);
        }
    }

    @Test
    void aScriptCannotAskForAnUnboundedSpawn() {
        ParticleKeyframeSpawn spawn = ParticleKeyframeSpawn.from(MolangScript.evaluate(
                "variable.count = 100000; variable.vx = 999; variable.ox = 999;"));

        assertEquals(ParticleKeyframeSpawn.MAX_COUNT, spawn.count());
        assertEquals(ParticleKeyframeSpawn.MAX_VELOCITY, spawn.velocityX(), 1.0E-9);
        assertEquals(ParticleKeyframeSpawn.MAX_OFFSET, spawn.offsetX(), 1.0E-9);
    }

    // --- parsing, and any animation ---

    @Test
    void aParticleKeyframeInAnAnimationNothingNamesCarriesItsLocatorAndScript() throws Exception {
        AnimationFile file = BedrockAnimationParser.parse("arg_default_pack", new ResourceId("arg_pack", "particles"),
                "particles.animation.json", JsoncReader.parse("""
                        {
                          "format_version": "1.8.0",
                          "animations": {
                            "%s": {
                              "animation_length": 0.5,
                              "loop": false,
                              "bones": {},
                              "particle_effects": {
                                "0.25": { "effect": "arg_pack:test_smoke", "locator": "muzzle",
                                          "pre_effect_script": "variable.count = 2; variable.oz = -0.1;" }
                              }
                            }
                          }
                        }
                        """.formatted(UNKNOWN)).getAsJsonObject(), new ValidationReport());

        BedrockAnimation animation = file.animation(UNKNOWN);
        assertNotNull(animation);
        assertEquals(1, animation.particleCues().size());
        AnimationKeyframe.Particle cue = animation.particleCues().get(0);
        assertEquals("muzzle", cue.locator());
        assertEquals("variable.count = 2; variable.oz = -0.1;", cue.script());

        // Played through the controller: the cue arrives with its locator and script.
        List<AnimationKeyframe.Particle> heard = new ArrayList<>();
        AnimationKeyframes.listen(new AnimationKeyframes.Listener() {
            @Override
            public void onSound(BedrockAnimation animation, AnimationKeyframe.Sound sound) {
            }

            @Override
            public void onParticle(BedrockAnimation animation, AnimationKeyframe.Particle particle) {
                heard.add(particle);
            }

            @Override
            public void onInstruction(BedrockAnimation animation, AnimationKeyframe.Instruction instruction) {
            }
        });
        WeaponAnimationController controller = new WeaponAnimationController();
        assertTrue(controller.play(animation));
        for (int index = 0; index < 8; index++) {
            controller.tick(TICK);
        }
        assertEquals(1, heard.size());
        assertEquals("muzzle", heard.get(0).locator());

        // The spawn it plans: the script's count and offset, at the locator the model has.
        capture(WeaponPose.NONE);
        ParticleKeyframeSpawn spawn = ParticleKeyframeSpawn.from(MolangScript.evaluate(heard.get(0).script()));
        WeaponLocatorPositions.Placed placed = WeaponLocatorPositions.place(heard.get(0).locator());
        assertNotNull(placed);
        assertEquals(2, spawn.count());
        assertEquals(-0.1, spawn.offsetZ(), 1.0E-9);
        assertEquals(100.0, placed.position().x(), 1.0E-4, "the particle is spawned at the muzzle locator");
        assertEquals(-20.0 - 10.0 * UNITS_PER_BLOCK, placed.position().z(), 1.0E-4,
                "the particle is spawned at the muzzle locator");
    }

    // --- helpers ---

    /** The first-person view scale, in blocks per model unit: {@code ViewBoneTransform.SCALE / 16}. */
    private static final double UNITS_PER_BLOCK = 0.42 / 16.0;

    private static void capture(WeaponPose pose) {
        WeaponLocatorPositions.advanceTick();
        // The placement the first-person pass draws a model with no view anchor with: the global scale and the Bedrock
        // X handedness conversion, which is what turns model units into blocks.
        Matrix4f modelToCamera = new Matrix4f()
                .scale((float) UNITS_PER_BLOCK, (float) UNITS_PER_BLOCK, (float) UNITS_PER_BLOCK)
                .scale(-1.0F, 1.0F, 1.0F);
        WeaponLocatorPositions.captureFirstPerson(MODEL, pose, modelToCamera, new Vec3(100.0F, 64.0F, -20.0F));
    }

    private static WeaponPose pose(SampledBone... bones) {
        Map<String, SampledBone> map = new LinkedHashMap<>();
        for (SampledBone bone : bones) {
            map.put(bone.boneName(), bone);
        }
        return new WeaponPose("anim.model.anything", 0.25, map, List.of());
    }

    private static WeaponModel model() {
        ModelBone muzzle = new ModelBone("muzzle", "base", MUZZLE_PIVOT, Vec3.ZERO, List.of(), List.of());
        ModelBone base = new ModelBone("base", null, Vec3.ZERO, Vec3.ZERO, List.of(), List.of(muzzle));
        return new WeaponModel(new ResourceId("test", "model/particles"), "geometry.test", "1.8.0", 64, 64,
                List.of(base, muzzle), List.of(base), 0, 0);
    }

    private static ResourceId id(String raw) {
        return ResourceId.tryParse(raw).id();
    }
}
