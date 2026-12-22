package com.arg_studios.arg_weaponry.client.audio;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.network.AnimationSoundKeyframeProtocol;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.animation.AnimationInstructions;
import com.arg_studios.arg_weaponry.weapon.animation.AnimationKeyframe;
import com.arg_studios.arg_weaponry.weapon.animation.AnimationKeyframes;
import com.arg_studios.arg_weaponry.weapon.animation.BedrockAnimation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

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
 *     definitions end up, and spawned at the local player. The {@code locator} and {@code pre_effect_script} fields are
 *     parsed and kept on the cue, but this build has no script interpreter and no per-bone view-model anchor for world
 *     particles, so they do not move or script the spawn.</li>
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
        spawnParticle(cue.effect(), origin);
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
        spawnParticle(effect.id(), origin);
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
     * Spawns one particle from the game's particle registry at the local player.
     *
     * @param effect the identifier the keyframe names
     * @param origin what reached it, for the diagnostic
     * @return {@code true} when a particle was spawned
     */
    public static boolean spawnParticle(ResourceId effect, String origin) {
        Identifier location = Identifier.tryParse(effect.asString());
        if (location == null) {
            warnOnce("particle:" + effect.asString(), "[ARG] {} names the particle '{}', which is not a usable game "
                    + "identifier; nothing was spawned", origin, effect.asString());
            return false;
        }
        Minecraft client = Minecraft.getInstance();
        ClientLevel level = client == null ? null : client.level;
        LocalPlayer player = client == null ? null : client.player;
        if (level == null || player == null) {
            return false;
        }
        if (!BuiltInRegistries.PARTICLE_TYPE.containsKey(location)) {
            warnOnce("particle:" + effect.asString(), "[ARG] {} names the particle '{}', which no loaded resource pack "
                    + "registers; nothing was spawned", origin, effect.asString());
            return false;
        }
        ParticleType<?> type = BuiltInRegistries.PARTICLE_TYPE.getValue(location);
        if (!(type instanceof ParticleOptions options)) {
            warnOnce("particle:" + effect.asString(), "[ARG] {} names the particle '{}', which carries data this "
                    + "engine cannot build; nothing was spawned", origin, effect.asString());
            return false;
        }
        level.addParticle(options, player.getX(), player.getEyeY() - 0.2, player.getZ(), 0.0, 0.0, 0.0);
        return true;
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
