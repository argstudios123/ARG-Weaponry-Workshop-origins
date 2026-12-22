package com.arg_studios.arg_weaponry.client.audio;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.network.AnimationSoundKeyframeProtocol;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.animation.AnimationInstructions;
import com.arg_studios.arg_weaponry.weapon.animation.AnimationKeyframe;
import com.arg_studios.arg_weaponry.weapon.animation.AnimationKeyframes;
import com.arg_studios.arg_weaponry.client.render.WeaponLocatorPositions;
import com.arg_studios.arg_weaponry.weapon.animation.BedrockAnimation;
import com.arg_studios.arg_weaponry.weapon.animation.ParticleKeyframeSpawn;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import com.arg_studios.arg_weaponry.weapon.molang.MolangScript;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;

import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The client side of the Blockbench effect keyframes: the one listener {@link AnimationKeyframes} reports to.
 *
 * <h2>What it plays</h2>
 * <ul>
 *     <li><b>Sounds</b> - resolved through the client's own sound registry, which is where the content packs' mounted
 *     {@code sounds.json} entries live, and played as a {@code UI} sound exactly like the weapon's other first-person
 *     sounds. The keyframe is then relayed to the server so the players around the sender hear it too (see
 *     {@link AnimationSoundKeyframeProtocol}); the sender is excluded from that broadcast, so no sound is heard twice.</li>
 *     <li><b>Particles</b> - resolved from the game's particle registry, the same place a resource pack's particle
 *     definitions end up, and spawned at the keyframe's {@code locator}: the bone of that name on the weapon model,
 *     at its animated position, with the script's offset and velocity turned by the locator's animated rotation and
 *     scaled by its animated scale - in first person and in third person. The keyframe's {@code pre_effect_script} is
 *     evaluated first as Molang arithmetic (never a command), and the variables it sets choose the count, offset and
 *     velocity of the spawn. A keyframe without a locator - or whose locator the model does not have - spawns at the
 *     player.</li>
 *     <li><b>Instructions</b> - read by {@link AnimationInstructions}, which accepts the small documented set
 *     ({@code noop}, {@code sound <id> [volume] [pitch]}, {@code particle <id> [locator]}) and reports anything else as
 *     unsupported. No timeline text from a pack file is ever evaluated.</li>
 * </ul>
 *
 * <h2>Reporting</h2>
 * <p>A sound or particle identifier that cannot be resolved - malformed, or not registered by any loaded resource pack -
 * is reported once at {@code WARN} level and then ignored, so a missing id never crashes and never floods the log.
 * Nothing here changes the weapon's existing sounds: keyframes are additive.</p>
 */
public final class AnimationKeyframePlayer implements AnimationKeyframes.Listener {

    private static final AnimationKeyframePlayer INSTANCE = new AnimationKeyframePlayer();

    /** Diagnostics already emitted, so each distinct problem is reported once. */
    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    /** The randomness of a particle script's {@code math.random}, the same source the weapon audio uses. */
    private static final RandomSource RANDOM = RandomSource.create();

    private AnimationKeyframePlayer() {
    }

    /** Installs the listener. Safe to call on every tick: it only assigns one reference. */
    public static void install() {
        AnimationKeyframes.listen(INSTANCE);
    }

    /** Forgets what was reported, e.g. when the resource packs reload and a missing sound may now exist. */
    public static void forgetReports() {
        REPORTED.clear();
    }

    @Override
    public void onSound(BedrockAnimation animation, AnimationKeyframe.Sound cue) {
        String origin = "the sound keyframe at " + cue.timeSeconds() + "s of animation '" + animation.name() + "'";
        if (playSound(cue.effect(), cue.volume(), cue.pitch(), origin)) {
            AnimationSoundKeyframeProtocol.relay(cue.effect(), cue.volume(), cue.pitch());
        }
    }

    @Override
    public void onParticle(BedrockAnimation animation, AnimationKeyframe.Particle cue) {
        String origin = "the particle keyframe at " + cue.timeSeconds() + "s of animation '" + animation.name() + "'";
        spawnParticle(cue, origin);
    }

    @Override
    public void onInstruction(BedrockAnimation animation, AnimationKeyframe.Instruction cue) {
        AnimationInstructions.Instruction instruction = AnimationInstructions.parse(cue.text());
        String origin = "the instruction keyframe at " + cue.timeSeconds() + "s of animation '" + animation.name()
                + "'";
        switch (instruction.name()) {
            case AnimationInstructions.NOOP, "" -> {
                // A marker keyframe (or an empty one): reached, nothing to do.
            }
            case AnimationInstructions.SOUND -> playInstructionSound(instruction, origin);
            case AnimationInstructions.PARTICLE -> playInstructionParticle(instruction, origin);
            default -> warnOnce("instruction:" + instruction.name(), "[ARG] {} declares the unsupported instruction "
                    + "'{}'; supported instructions are noop, sound and particle - nothing was run", origin, cue.text());
        }
    }

    private void playInstructionSound(AnimationInstructions.Instruction instruction, String origin) {
        ResourceId.Result effect = ResourceId.tryParse(instruction.argument(0));
        if (!effect.isValid()) {
            Constants.LOG.warn("[ARG] {} has a sound instruction without a usable identifier: {} - nothing was "
                    + "played", origin, effect.error());
            return;
        }
        float volume = number(instruction.argument(1), 1.0F);
        float pitch = number(instruction.argument(2), 1.0F);
        if (playSound(effect.id(), volume, pitch, origin)) {
            AnimationSoundKeyframeProtocol.relay(effect.id(), volume, pitch);
        }
    }

    private void playInstructionParticle(AnimationInstructions.Instruction instruction, String origin) {
        ResourceId.Result effect = ResourceId.tryParse(instruction.argument(0));
        if (!effect.isValid()) {
            Constants.LOG.warn("[ARG] {} has a particle instruction without a usable identifier: {} - nothing was "
                    + "spawned", origin, effect.error());
            return;
        }
        spawnParticle(new AnimationKeyframe.Particle(0.0, effect.id(), instruction.argument(1), ""), origin);
    }

    /**
     * Plays one sound through the client's sound registry.
     *
     * @param effect the identifier the keyframe names
     * @param volume the declared volume
     * @param pitch  the declared pitch
     * @param origin what reached it, for the diagnostic
     * @return {@code true} when a sound instance was started
     */
    public static boolean playSound(ResourceId effect, float volume, float pitch, String origin) {
        Identifier location = Identifier.tryParse(effect.asString());
        if (location == null) {
            warnOnce("sound:" + effect.asString(), "[ARG] {} names the sound '{}', which is not a usable game "
                    + "identifier; nothing was played", origin, effect.asString());
            return false;
        }
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.getSoundManager() == null) {
            // Headless (a test, or a dedicated server): there is nothing to play with.
            return false;
        }
        if (client.getSoundManager().getSoundEvent(location) == null) {
            warnOnce("sound:" + effect.asString(), "[ARG] {} names the sound '{}', which no loaded resource pack "
                    + "registers in its sounds.json; nothing was played", origin, effect.asString());
            return false;
        }
        client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(location),
                AnimationKeyframe.pitch(pitch), AnimationKeyframe.volume(volume)));
        return true;
    }

    /**
     * Spawns the particles one particle keyframe asks for.
     *
     * <h2>The order of the three parts</h2>
     * <ol>
     *     <li>The keyframe's {@code pre_effect_script} is evaluated first - Molang arithmetic only, never a command -
     *     which is what Bedrock does: the variables the script sets are what the spawn then uses.</li>
     *     <li>The keyframe's {@code locator} places the spawn: the particle appears at the locator's animated position
     *     on the weapon model, with the script's offset and velocity turned by the locator's animated rotation and
     *     scaled by its animated scale, in first person and in third person. A keyframe without a locator spawns at
     *     the player; a locator the model does not have does the same and is reported once.</li>
     *     <li>The particle itself is resolved from the game's particle registry and spawned by the level.</li>
     * </ol>
     *
     * @param cue    the keyframe
     * @param origin what reached it, for the diagnostics
     * @return {@code true} when at least one particle was spawned
     */
    public static boolean spawnParticle(AnimationKeyframe.Particle cue, String origin) {
        Identifier location = Identifier.tryParse(cue.effect().asString());
        if (location == null) {
            warnOnce("particle:" + cue.effect().asString(), "[ARG] {} names the particle '{}', which is not a usable "
                    + "game identifier; nothing was spawned", origin, cue.effect().asString());
            return false;
        }
        Minecraft client = Minecraft.getInstance();
        ClientLevel level = client == null ? null : client.level;
        LocalPlayer player = client == null ? null : client.player;
        if (level == null || player == null) {
            return false;
        }
        if (!BuiltInRegistries.PARTICLE_TYPE.containsKey(location)) {
            warnOnce("particle:" + cue.effect().asString(), "[ARG] {} names the particle '{}', which no loaded resource "
                    + "pack registers; nothing was spawned", origin, cue.effect().asString());
            return false;
        }
        ParticleType<?> type = BuiltInRegistries.PARTICLE_TYPE.getValue(location);
        if (!(type instanceof ParticleOptions options)) {
            warnOnce("particle:" + cue.effect().asString(), "[ARG] {} names the particle '{}', which carries data this "
                    + "engine cannot build; nothing was spawned", origin, cue.effect().asString());
            return false;
        }

        ParticleKeyframeSpawn spawn = spawnFor(cue, origin);
        double x = player.getX();
        double y = player.getEyeY() - 0.2;
        double z = player.getZ();
        double velocityX = spawn.velocityX();
        double velocityY = spawn.velocityY();
        double velocityZ = spawn.velocityZ();
        if (!cue.locator().isEmpty()) {
            WeaponLocatorPositions.Placed placed = WeaponLocatorPositions.place(cue.locator());
            if (placed != null) {
                Vec3 position = placed.position();
                Vec3 offset = placed.offsetBlocks(spawn.offsetX(), spawn.offsetY(), spawn.offsetZ());
                Vec3 velocity = placed.offsetBlocks(spawn.velocityX(), spawn.velocityY(), spawn.velocityZ());
                x = position.x() + offset.x();
                y = position.y() + offset.y();
                z = position.z() + offset.z();
                velocityX = velocity.x();
                velocityY = velocity.y();
                velocityZ = velocity.z();
            } else {
                warnOnce("locator:" + cue.locator(), "[ARG] {} names the locator '{}', which the weapon model has no "
                        + "bone for; the particle is spawned at the player instead", origin, cue.locator());
            }
        }
        for (int index = 0; index < spawn.count(); index++) {
            level.addParticle(options, x, y, z, velocityX, velocityY, velocityZ);
        }
        return true;
    }

    /**
     * Evaluates a keyframe's {@code pre_effect_script} into the spawn it asks for.
     *
     * @param cue    the keyframe
     * @param origin what reached it, for the diagnostic
     * @return the spawn parameters; {@link ParticleKeyframeSpawn#DEFAULT} when the keyframe has no script or the script
     *         could not be evaluated - the particle is spawned either way
     */
    static ParticleKeyframeSpawn spawnFor(AnimationKeyframe.Particle cue, String origin) {
        if (cue.script().isEmpty()) {
            return ParticleKeyframeSpawn.DEFAULT;
        }
        MolangScript.Result script = MolangScript.evaluate(cue.script(), cue.timeSeconds(), RANDOM::nextDouble);
        if (!script.isValid()) {
            warnOnce("script:" + cue.script(), "[ARG] {} has a pre_effect_script that could not be evaluated ({}); "
                    + "the particle is still spawned with its defaults", origin, script.error());
            return ParticleKeyframeSpawn.DEFAULT;
        }
        return ParticleKeyframeSpawn.from(script);
    }

    private static float number(String token, float fallback) {
        if (token == null || token.isBlank()) {
            return fallback;
        }
        try {
            float value = Float.parseFloat(token);
            return Float.isFinite(value) ? value : fallback;
        } catch (NumberFormatException exception) {
            return fallback;
        }
    }

    private static void warnOnce(String key, String message, Object... arguments) {
        if (REPORTED.add(key.toLowerCase(Locale.ROOT))) {
            Constants.LOG.warn(message, arguments);
        }
    }
}
