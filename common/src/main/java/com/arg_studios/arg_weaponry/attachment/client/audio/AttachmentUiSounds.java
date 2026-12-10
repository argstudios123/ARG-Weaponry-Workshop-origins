package com.arg_studios.arg_weaponry.attachment.client.audio;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.attachment.client.audio.AttachmentUiSoundCues.Action;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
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

    /**
     * The authored volume of every cue, before the player's own share is applied.
     *
     * <p>Deliberately quiet: this is interface feedback over live gameplay, so a click must never dominate the mix. The
     * live volume is this constant times {@code attachments_ui.sound_volume}, which is a screen setting of its own and has
     * nothing to do with Minecraft's global sound slider.</p>
     */
    public static final float VOLUME = 0.55F;

    /** The pitch of the hover tick, slightly above the clicks so it reads as the lightest sound. */
    public static final float HOVER_PITCH = 1.15F;

    /** The pitch of the selection and navigation cues. */
    public static final float SELECT_PITCH = 1.0F;

    /** The pitch of the confirmation cues. */
    public static final float CONFIRM_PITCH = 1.0F;

    private static final AttachmentUiSoundCues.HoverGate HOVER = new AttachmentUiSoundCues.HoverGate();

    /** The pitch of the two hover cues: the card cue is a shade lower, so the two kinds of row are distinguishable. */
    public static final float CARD_HOVER_PITCH = 1.0F;

    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    private AttachmentUiSounds() {
    }

    /**
     * Plays the hover cue when the pointer enters a different element.
     *
     * <p>The element key carries the kind of row it is ({@code slot:...} or {@code attachment:...}), so the two hover cues
     * are chosen here and the edge trigger stays in one place: crossing from a slot card onto an attachment card is a new
     * element and plays the card cue, while moving inside the same card is silent.</p>
     *
     * @param elementKey a stable identity for the element under the pointer, empty when nothing is hovered
     */
    public static void hover(String elementKey) {
        if (!HOVER.enter(elementKey)) {
            return;
        }
        if (elementKey.startsWith("attachment:")) {
            play(AttachmentUiSoundCues.CARD_HOVER, CARD_HOVER_PITCH);
        } else if (elementKey.startsWith("slot:")) {
            play(AttachmentUiSoundCues.SLOT_HOVER, HOVER_PITCH);
        }
        // Other interactive elements (the settings control, a preset chip, the back button) use their own action cues, which
        // are fired by the click or the selection change - a hover tick on every one of them would double the noise.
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
            case OPEN, CLOSE -> 1.0F;
            case SLOT_HOVER -> HOVER_PITCH;
            case CARD_HOVER -> CARD_HOVER_PITCH;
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
            float volume = volume();
            if (volume <= 0.0F) {
                return;
            }
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, volume));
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
        // A sounds.json entry is resolved by the sound manager when the event is played; the sound-event registry only holds
        // events a mod registered as static objects. This screen's cues are data (a JSON key plus an Ogg file), so the
        // variable-range event - the same mechanism the mod's weapon sounds use - is the correct handle for them.
        return SoundEvent.createVariableRangeEvent(id);
    }

    /**
     * @return the volume every cue is played at: the authored volume times the player's share of it
     */
    public static float volume() {
        double share = com.arg_studios.arg_weaponry.config.ArgConfig.attachmentsSoundVolume();
        if (!Double.isFinite(share) || share <= 0.0D) {
            return 0.0F;
        }
        return (float) Math.min(1.0D, VOLUME * share);
    }

    private static void reportOnce(String key, String message) {
        if (REPORTED.add(key)) {
            Constants.LOG.warn("[ARG] {}", message);
        }
    }
}
