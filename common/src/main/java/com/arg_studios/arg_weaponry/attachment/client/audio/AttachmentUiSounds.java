package com.arg_studios.arg_weaponry.attachment.client.audio;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.attachment.client.audio.AttachmentUiSoundCues.Action;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Plays the attachment screen's interface sounds.
 *
 * <p>Every cue is a {@code sounds.json} entry in this mod's namespace, resolved through the sound-event registry and played as
 * a UI sound - non-positional, and therefore unaffected by where the player is standing and never confused with a weapon
 * sound. A missing or malformed entry is reported once and then silent: audio is feedback, not a prerequisite, and it must
 * never throw out of a screen frame.</p>
 *
 * <h2>When a sound plays</h2>
 * <p>Only the screen decides, and only for something that actually happened: {@link #hover(String)} is called with the
 * element under the pointer and plays at most once per element entry (the edge trigger lives in
 * {@link AttachmentUiSoundCues.HoverGate}), and the click cues are called from the action that succeeded - never from a
 * refusal and never from a rejected action.</p>
 *
 * <h2>Closing</h2>
 * <p>{@link #reset()} clears the hover gate, so reopening the screen starts silent and a fresh hover is audible. No sound is
 * scheduled after the screen is gone, because every cue is a one-shot fired while the screen is open.</p>
 */
public final class AttachmentUiSounds {

    /** Volume of every cue; deliberately quiet so a click never dominates the game audio. */
    public static final float VOLUME = 0.35F;

    /** The pitch of the hover tick, slightly above the clicks so it reads as the lightest sound. */
    public static final float HOVER_PITCH = 1.15F;

    /** The pitch of the selection and navigation cues. */
    public static final float SELECT_PITCH = 1.0F;

    /** The pitch of the confirmation cues. */
    public static final float CONFIRM_PITCH = 1.0F;

    private static final AttachmentUiSoundCues.HoverGate HOVER = new AttachmentUiSoundCues.HoverGate();

    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    private AttachmentUiSounds() {
    }

    /**
     * Plays the hover cue when the pointer enters a different element.
     *
     * @param elementKey a stable identity for the element under the pointer, empty when nothing is hovered
     */
    public static void hover(String elementKey) {
        if (HOVER.enter(elementKey)) {
            play(AttachmentUiSoundCues.HOVER, HOVER_PITCH);
        }
    }

    /**
     * Plays the cue of one interaction.
     *
     * @param action the interaction, may be {@code null}
     */
    public static void play(Action action) {
        String cue = AttachmentUiSoundCues.cueFor(action);
        if (cue == null) {
            return;
        }
        float pitch = switch (action) {
            case HOVER -> HOVER_PITCH;
            case SELECT, BACK -> SELECT_PITCH;
            case APPLY, REMOVE, PRESET -> CONFIRM_PITCH;
        };
        play(cue, pitch);
    }

    /**
     * Plays one cue by id.
     *
     * @param cue   a {@code sounds.json} key such as {@code ui.attachment_select}
     * @param pitch the pitch
     */
    public static void play(String cue, float pitch) {
        if (cue == null || cue.isBlank()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.getSoundManager() == null) {
            return;
        }
        SoundEvent event = event(cue);
        if (event == null) {
            return;
        }
        try {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, VOLUME));
        } catch (RuntimeException e) {
            reportOnce(cue, "The attachment UI sound '" + cue + "' could not be played: " + e.getMessage());
        }
    }

    /** Forgets the hovered element; called when the screen opens or closes. */
    public static void reset() {
        HOVER.clear();
    }

    /**
     * @param cue a {@code sounds.json} key in this mod's namespace
     * @return the registered sound event, or {@code null} when the pack does not declare it
     */
    private static SoundEvent event(String cue) {
        Identifier id = Identifier.fromNamespaceAndPath(Constants.MOD_ID, cue);
        SoundEvent registered = BuiltInRegistries.SOUND_EVENT.getValue(id);
        if (registered == null) {
            reportOnce(cue, "The attachment UI sound event '" + id + "' is not registered; check"
                    + " assets/arg_weaponry/sounds.json");
            return null;
        }
        return registered;
    }

    private static void reportOnce(String key, String message) {
        if (REPORTED.add(key)) {
            Constants.LOG.warn("[ARG] {}", message);
        }
    }
}
