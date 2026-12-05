package com.arg_studios.arg_weaponry.attachment.client.animation;

import com.arg_studios.arg_weaponry.weapon.animation.BedrockAnimation;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The animation clips the attachment screen uses, by name.
 *
 * <h2>Authored, not generated</h2>
 * <p>Every clip here is created by a content creator in Blockbench and shipped inside the weapon's animation document.
 * The shipped M100 DMR already declares the three screen clips, which is why these names are not invented:</p>
 * <pre>
 * anim.model.attachments_screen_position_start
 * anim.model.attachments_screen_position_loop
 * anim.model.attachments_screen_position_end
 * </pre>
 *
 * <h2>The per-slot pose (provisional)</h2>
 * <p>For the creator-authored inspection pose of one slot the convention is
 * {@link #SLOT_PREFIX} + the slot name, for example {@code anim.model.attachments_screen_slot_scope} or
 * {@code anim.model.attachments_screen_slot_magazine}. This is a <em>clip name</em> convention, not a new JSON schema:
 * the clip lives in the weapon's existing animation document like every other clip, and a weapon that does not author it
 * simply keeps the loop pose. The convention is documented as provisional because the task leaves the final
 * naming/transition design open; changing it later means renaming clips in content, not changing code.</p>
 */
public final class AttachmentScreenClips {

    /** The clip played when the screen opens. */
    public static final String START = "anim.model.attachments_screen_position_start";

    /** The clip looped while the screen stays open. */
    public static final String LOOP = "anim.model.attachments_screen_position_loop";

    /** The clip played when the screen closes. */
    public static final String END = "anim.model.attachments_screen_position_end";

    /**
     * The dedicated jump clip played once at take-off, while the attachment screen is open.
     *
     * <p>Optional content: a weapon that authors none of the three jump clips keeps its locomotion pose for the whole jump,
     * and the gameplay jump clips are deliberately <em>not</em> used as fallbacks - they are authored for the weapon's own
     * gamplay pose, not for the customization pose the screen holds.</p>
     */
    public static final String JUMP_START = "attachments_screen_jump_start";

    /** The dedicated jump clip looped while the player is airborne with the screen open; see {@link #JUMP_START}. */
    public static final String JUMP_LOOP = "attachments_screen_jump_loop";

    /** The dedicated landing clip played once when the player touches down with the screen open; see {@link #JUMP_START}. */
    public static final String JUMP_END = "attachments_screen_jump_end";

    /**
     * The dedicated off-ground clip looped while the player is airborne <em>without</em> a jump transition of its own, while
     * the attachment screen is open.
     *
     * <p>Creative flight is the ordinary case: the player never took off with a jump and is not going to land on one, so the
     * jump ladder would play a reaction to nothing. The clip is the screen's own airborne pose, the counterpart of the
     * gameplay {@code off_ground} clip, and it is optional content like {@link #JUMP_START}.</p>
     */
    public static final String OFF_GROUND = "attachments_screen_off_ground";

    /** The three reserved jump clips, by the suffix they are resolved with. */
    public static final List<String> JUMP_CLIPS = List.of(JUMP_START, JUMP_LOOP, JUMP_END);

    /** The reserved airborne clips, by the suffix they are resolved with: the jump ladder and the off-ground pose. */
    public static final List<String> AIRBORNE_CLIPS = List.of(JUMP_START, JUMP_LOOP, JUMP_END, OFF_GROUND);

    /**
     * @param clip a clip name from the weapon's animation document
     * @return whether it is one of the three reserved jump clips, matched by suffix so both {@code attachments_screen_jump_loop}
     *         and {@code anim.model.attachments_screen_jump_loop} are recognised
     */
    public static boolean isJumpClip(String clip) {
        return clip != null && JUMP_CLIPS.stream().anyMatch(suffix -> clip.equals(suffix) || clip.endsWith("." + suffix));
    }

    /**
     * @param animations the clips of one animation document, may be {@code null}
     * @param suffix     one of {@link #AIRBORNE_CLIPS}
     * @return the clip authored for that suffix, or {@code null} when the weapon authors none
     */
    public static BedrockAnimation jumpClip(Map<String, BedrockAnimation> animations, String suffix) {
        if (animations == null || suffix == null) {
            return null;
        }
        BedrockAnimation exact = animations.get(suffix);
        if (exact != null) {
            return exact;
        }
        BedrockAnimation best = null;
        String bestName = null;
        for (Map.Entry<String, BedrockAnimation> entry : animations.entrySet()) {
            String name = entry.getKey();
            if (name == null || !name.endsWith("." + suffix)) {
                continue;
            }
            if (bestName == null || name.length() < bestName.length()) {
                best = entry.getValue();
                bestName = name;
            }
        }
        return best;
    }

    /** The prefix of the optional per-slot pose clip. */
    public static final String SLOT_PREFIX = "anim.model.attachments_screen_slot_";

    /** A slot name as it may appear in a clip: lower case letters, digits and underscores. */
    private static final Pattern SLOT_PATTERN = Pattern.compile("[a-z0-9_]{1,40}");

    private AttachmentScreenClips() {
    }

    /**
     * @param slotName a connector slot name, for example {@code scope} or {@code scope_accessory}
     * @return the clip name for that slot, or {@code null} when the slot name cannot be part of a clip name
     */
    public static String slot(String slotName) {
        if (slotName == null || slotName.isBlank()) {
            return null;
        }
        String normalised = slotName.trim().toLowerCase(Locale.ROOT)
                .replace('-', '_')
                .replace('.', '_')
                .replace('/', '_');
        return SLOT_PATTERN.matcher(normalised).matches() ? SLOT_PREFIX + normalised : null;
    }

    /**
     * @param clip a clip name of this convention
     * @return whether it is one of the three screen position clips
     */
    public static boolean isScreenClip(String clip) {
        return START.equals(clip) || LOOP.equals(clip) || END.equals(clip);
    }
}
