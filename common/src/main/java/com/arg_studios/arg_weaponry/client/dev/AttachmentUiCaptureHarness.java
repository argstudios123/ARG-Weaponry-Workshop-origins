package com.arg_studios.arg_weaponry.client.dev;

import com.arg_studios.arg_weaponry.attachment.client.AttachmentClient;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.persistence.AttachmentStorage;
import com.arg_studios.arg_weaponry.attachment.weapon.AttachmentDefaults;
import com.arg_studios.arg_weaponry.item.WeaponItem;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Development-only in-game capture of the attachment interface.
 *
 * <p>Inert unless {@code -Darg_weaponry.attachment_capture=<directory>} is set on the game JVM. It equips the shipped
 * M100 with the shipped suppressor already installed on the muzzle connector (locally, exactly as the grip harness does,
 * because a development client may not hold the weapon server-side), opens the screen through the production entry point
 * {@link AttachmentClient#openIfHoldingWeapon(Minecraft)}, waits for the open sequence, and then writes one PNG per
 * navigation step into that directory.</p>
 *
 * <p>The point is a screenshot of the <em>shipped</em> interface, not of a mock-up: the same code paths the player runs
 * (layout, artwork, text, animation) are the ones drawn into the frame that is captured. Every step is logged, and any
 * failure stops the harness instead of breaking the run it is measuring.</p>
 */
public final class AttachmentUiCaptureHarness {

    private static final String DIRECTORY = System.getProperty("arg_weaponry.attachment_capture", "");
    private static final boolean ENABLED = !DIRECTORY.isEmpty();
    private static final String WEAPON_ID = "arg_pack:m100_dmr";
    private static final String MUZZLE_ID = "arg_pack:arg_suppressor";
    private static final String MUZZLE_SLOT = "muzzle";
    /** The slot the nested capture walks into, and its attachment: the scope exposes child connectors. */
    private static final String SCOPE_SLOT = "scope";
    private static final String SCOPE_ID = "arg_pack:dmr_default_scope_tooltip.json";
    /** Ticks to wait for the world before touching the player. */
    private static final int WORLD_GRACE = 40;
    /** Ticks between equipping and opening, so the item is in hand before the screen reads it. */
    private static final int EQUIP_SETTLE = 20;
    /** Ticks to wait after opening for the authored open sequence to settle. */
    private static final int OPEN_SETTLE = 40;
    /** Ticks between two navigation steps. */
    private static final int STEP_SETTLE = 12;
    /** How many down presses the capture walks after the first shot. */
    private static final int NAVIGATION_STEPS = 5;

    private static WeaponItem item;
    private static int ticks;
    private static int stage;
    private static int stageStart;
    private static boolean settled;

    private AttachmentUiCaptureHarness() {
    }

    /** Called once per client tick, after the weapon timelines advanced. */
    public static void tick(Minecraft minecraft) {
        if (!ENABLED || minecraft == null) {
            return;
        }
        try {
            step(minecraft);
        } catch (Throwable failure) {
            System.out.println("[ATTACH-SHOT] harness stopped: " + failure);
            failure.printStackTrace(System.out);
            stage = 99;
        }
    }

    private static void step(Minecraft minecraft) {
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.level == null || stage == 99) {
            return;
        }
        ticks++;
        if (ticks < WORLD_GRACE) {
            return;
        }
        switch (stage) {
            case 0 -> {
                equip(player);
                begin(1);
            }
            case 1 -> {
                if (!settled && ticks - stageStart >= EQUIP_SETTLE) {
                    // A level horizon: the reference frames the interface over grass and sky, and the camera should not
                    // decide whether that comparison is possible.
                    player.setYRot(0.0F);
                    player.setXRot(0.0F);
                    AttachmentClient.openIfHoldingWeapon(minecraft);
                    settled = minecraft.gui.screen() != null;
                    if (settled) {
                        System.out.println("[ATTACH-SHOT] screen open at tick " + ticks);
                        begin(2);
                    }
                }
            }
            case 2 -> {
                // The first tick after the screen exists is the opening transition's first frame: capturing it proves the
                // fade and the settle are really drawn, not just described.
                if (ticks - stageStart == 1) {
                    capture(minecraft, "00-arriving");
                }
                if (ticks - stageStart >= OPEN_SETTLE) {
                    capture(minecraft, "01-open");
                    begin(3);
                }
            }
            case 61 -> {
                if (ticks - stageStart >= STEP_SETTLE) {
                    capture(minecraft, "07-empty-slot");
                    begin(70);
                }
            }
            case 70 -> {
                // Font switching, in both directions, through the same entry point the settings control uses.
                if (ticks - stageStart >= STEP_SETTLE) {
                    toggleFont();
                    begin(71);
                }
            }
            case 71 -> {
                if (ticks - stageStart >= STEP_SETTLE) {
                    capture(minecraft, "08-font-custom");
                    toggleFont();
                    begin(72);
                }
            }
            case 72 -> {
                if (ticks - stageStart >= STEP_SETTLE) {
                    capture(minecraft, "09-font-default");
                    toggleFont();
                    begin(73);
                }
            }
            case 73 -> {
                if (ticks - stageStart >= STEP_SETTLE) {
                    capture(minecraft, "10-font-custom-again");
                    toggleFont();
                    begin(74);
                }
            }
            case 74 -> {
                if (ticks - stageStart >= STEP_SETTLE) {
                    // The popover, open, with every slider visible.
                    openSettings(minecraft);
                    begin(75);
                }
            }
            case 75 -> {
                if (ticks - stageStart >= STEP_SETTLE) {
                    capture(minecraft, "11-settings-open");
                    begin(60);
                }
            }
            case 60 -> {
                if (ticks - stageStart >= STEP_SETTLE) {
                    Screen open = minecraft.gui.screen();
                    if (open != null) {
                        open.onClose();
                        System.out.println("[ATTACH-SHOT] close requested");
                        begin(51);
                    }
                }
            }
            case 51 -> {
                // Two ticks into a 160 ms fade: the interface is still there, but visibly on its way out.
                if (ticks - stageStart >= 2) {
                    capture(minecraft, "07-closing");
                    begin(50);
                }
            }
            case 50 -> {
                // Two ticks is longer than the 160 ms close, so the screen must be gone by now.
                if (ticks - stageStart >= 4) {
                    System.out.println("[ATTACH-SHOT] screen closed=" + (minecraft.gui.screen() == null)
                            + " DONE");
                    stage = 99;
                }
            }
            default -> {
                if (ticks - stageStart < STEP_SETTLE) {
                    return;
                }
                int step = stage - 2;
                if (step > NAVIGATION_STEPS) {
                    // Walk back to the first connector - Stock on the shipped M100 - which offers no compatible attachment at
                    // all. That is the empty state the interface has to render as one clean line. The frame is captured a few
                    // ticks later: a capture in the same tick as the key press still holds the *previous* rendered frame.
                    for (int press = 0; press < 8; press++) {
                        pressUp(minecraft);
                    }
                    begin(61);
                    return;
                }
                pressDown(minecraft);
                capture(minecraft, String.format(Locale.ROOT, "%02d-down-%d", step + 1, step));
                begin(stage + 1);
            }
        }
    }

    private static void equip(LocalPlayer player) {
        for (Item candidate : BuiltInRegistries.ITEM) {
            if (candidate instanceof WeaponItem weapon
                    && WEAPON_ID.equals(weapon.definition().authoritativeId().asString())) {
                item = weapon;
                break;
            }
        }
        if (item == null) {
            System.out.println("[ATTACH-SHOT] the M100 is not registered in this pack");
            stage = 99;
            return;
        }
        ItemStack stack = new ItemStack(item);
        AttachmentDefaults.seed(stack, item.pack(), item.definition());
        AttachmentStorage.setTree(stack, AttachmentStorage.tree(stack)
                .with(AttachmentInstall.of(new ResourceId("arg_pack", "arg_suppressor"), MUZZLE_SLOT))
                .with(AttachmentInstall.of(new ResourceId("arg_pack", "dmr_default_scope_tooltip.json"), SCOPE_SLOT)));
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        System.out.println("[ATTACH-SHOT] equipped " + WEAPON_ID + " with " + MUZZLE_ID + " on '" + MUZZLE_SLOT
                + "' and " + SCOPE_ID + " on '" + SCOPE_SLOT + "' at tick " + ticks);
    }

    /** Toggles the interface's font mode through the same preference the settings control writes. */
    private static void toggleFont() {
        com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentGuiPreferences.setFontMode(
                com.arg_studios.arg_weaponry.attachment.client.gui.font.AttachmentFontMode.current().toggled());
        System.out.println("[ATTACH-SHOT] font mode -> "
                + com.arg_studios.arg_weaponry.attachment.client.gui.font.AttachmentFontMode.current().id());
    }

    /**
     * Opens the settings popover the way its button does, without a synthetic pointer.
     *
     * <p>Development harness only: the popover has no public opener, and driving it through the field is the smallest
     * possible intrusion - it changes no production behaviour and is reported if it ever stops working.</p>
     *
     * @param minecraft the client
     */
    private static void openSettings(Minecraft minecraft) {
        Screen screen = minecraft.gui.screen();
        if (screen == null) {
            return;
        }
        try {
            java.lang.reflect.Field field = screen.getClass().getDeclaredField("settingsOpen");
            field.setAccessible(true);
            field.setBoolean(screen, true);
            System.out.println("[ATTACH-SHOT] settings popover opened");
        } catch (Throwable failure) {
            System.out.println("[ATTACH-SHOT] could not open the settings popover: " + failure);
        }
    }

    private static void pressUp(Minecraft minecraft) {
        Screen screen = minecraft.gui.screen();
        if (screen != null) {
            screen.keyPressed(new KeyEvent(InputConstants.KEY_UP, 0, 0));
        }
    }

    private static void pressDown(Minecraft minecraft) {
        Screen screen = minecraft.gui.screen();
        if (screen != null) {
            screen.keyPressed(new KeyEvent(InputConstants.KEY_DOWN, 0, 0));
        }
    }

    private static void capture(Minecraft minecraft, String name) {
        Path path = Path.of(DIRECTORY, name + ".png");
        if (path.getParent() != null) {
            try {
                Files.createDirectories(path.getParent());
            } catch (IOException failure) {
                System.out.println("[ATTACH-SHOT] cannot create " + path.getParent() + ": " + failure);
                return;
            }
        }
        // takeScreenshot copies the framebuffer on the render thread, which is the thread this harness ticks on, so the
        // image is complete when the consumer runs.
        Screenshot.takeScreenshot(minecraft.gameRenderer.mainRenderTarget(), image -> write(path, image));
    }

    private static void write(Path path, NativeImage image) {
        try {
            image.writeToFile(path);
            System.out.println("[ATTACH-SHOT] wrote " + path + " (" + image.getWidth() + "x" + image.getHeight() + ")");
        } catch (IOException failure) {
            System.out.println("[ATTACH-SHOT] failed to write " + path + ": " + failure);
        } finally {
            image.close();
        }
    }

    private static void begin(int next) {
        stage = next;
        stageStart = ticks;
    }
}
