package com.arg_studios.arg_weaponry.attachment.client.input;

import com.arg_studios.arg_weaponry.attachment.client.input.AttachmentMovementState.Intent;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Lets the player keep walking while the attachment screen is open.
 *
 * <h2>Why the screen has to forward input</h2>
 * <p>{@code KeyboardHandler} hands every key to the open screen and never marks a vanilla binding as pressed, and
 * {@code Minecraft} skips {@code handleKeybinds} while a screen is present. The world keeps ticking (the screen reports
 * {@code isPauseScreen() == false}), and {@code LocalPlayer#aiStep} still reads the bindings every tick - so the only thing
 * missing is the binding state itself. This class supplies exactly that: it mirrors the seven movement bindings and nothing
 * else.</p>
 *
 * <h2>What it must not do</h2>
 * <p>No attack, use, reload, fire-mode, inspect or screen binding is mirrored, so a click or a key meant for the interface can
 * never reach a weapon action. The bindings are resolved from {@code Minecraft.options} on every event, so a rebound key
 * works without this class knowing any key code.</p>
 *
 * <h2>Releasing</h2>
 * <p>{@link #releaseAll()} is called when the screen closes, when it is removed, and when the world unloads. A movement key
 * held while the screen disappears is released there, which is what makes a stuck forward key impossible.</p>
 */
public final class AttachmentMovement {

    private static final AttachmentMovementState STATE = new AttachmentMovementState();

    private AttachmentMovement() {
    }

    /**
     * @param event a key event, may be {@code null}
     * @param pressed {@code true} for a press, {@code false} for a release
     * @return whether the key belongs to movement and was forwarded
     */
    public static boolean handle(KeyEvent event, boolean pressed) {
        if (event == null) {
            return false;
        }
        Map<Intent, KeyMapping> bindings = bindings();
        for (Map.Entry<Intent, KeyMapping> entry : bindings.entrySet()) {
            KeyMapping mapping = entry.getValue();
            if (mapping == null || !mapping.matches(event)) {
                continue;
            }
            boolean changed = pressed ? STATE.press(entry.getKey()) : STATE.release(entry.getKey());
            if (changed) {
                mapping.setDown(pressed);
            }
            return true;
        }
        return false;
    }

    /** Releases every forwarded movement binding. */
    public static void releaseAll() {
        Set<Intent> released = STATE.clear();
        if (released.isEmpty()) {
            return;
        }
        Map<Intent, KeyMapping> bindings = bindings();
        for (Intent intent : released) {
            KeyMapping mapping = bindings.get(intent);
            if (mapping != null) {
                mapping.setDown(false);
            }
        }
    }

    /** @return whether anything is being forwarded; for diagnostics and tests. */
    public static boolean isForwarding() {
        return !STATE.isEmpty();
    }

    /**
     * @return the live movement bindings of this client, in a stable order
     */
    private static Map<Intent, KeyMapping> bindings() {
        Map<Intent, KeyMapping> bindings = new LinkedHashMap<>(7);
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.options == null) {
            return bindings;
        }
        bindings.put(Intent.FORWARD, minecraft.options.keyUp);
        bindings.put(Intent.BACKWARD, minecraft.options.keyDown);
        bindings.put(Intent.LEFT, minecraft.options.keyLeft);
        bindings.put(Intent.RIGHT, minecraft.options.keyRight);
        bindings.put(Intent.JUMP, minecraft.options.keyJump);
        bindings.put(Intent.SNEAK, minecraft.options.keyShift);
        bindings.put(Intent.SPRINT, minecraft.options.keySprint);
        return bindings;
    }
}
