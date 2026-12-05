package com.arg_studios.arg_weaponry.client.dev;

import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentScreenSession;
import com.arg_studios.arg_weaponry.attachment.connector.ConnectorTransform;
import com.arg_studios.arg_weaponry.client.animation.VisualWeapon;
import com.arg_studios.arg_weaponry.client.animation.VisualWeapons;
import com.arg_studios.arg_weaponry.client.display.WeaponDisplay;
import com.arg_studios.arg_weaponry.client.render.WeaponDisplayCache;
import com.arg_studios.arg_weaponry.client.render.WeaponModelCache;
import com.arg_studios.arg_weaponry.item.WeaponItem;
import com.arg_studios.arg_weaponry.weapon.animation.SampledBone;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import com.arg_studios.arg_weaponry.weapon.grip.GripPoseGeometry;
import com.arg_studios.arg_weaponry.weapon.model.BoneTransformPolicy;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Locale;

/**
 * Development-only in-game verification of the grip composition, driven from the client tick.
 *
 * <p>Inert unless {@code -Darg_weaponry.grip_verify=true} is set on the game JVM. It equips the shipped M100, installs the
 * shipped skeleton grip through the same network request the attachment screen sends, and then plays the idle, the
 * reload, the inspect and the whole attachment-screen sequence while printing the values the renderer actually consumes:
 * the authored arm and the composed arm of every frame, plus the palm both poses place in weapon space.</p>
 *
 * <p>The invariant it reports is the one the fix is about: with the grip installed the composed palm has to be the
 * authored palm translated by one rigid vector, so {@code |composedPalm - authoredPalm|} is constant over the whole clip.
 * The old per-pose solve varied that distance between 1.3 and 19.8 units across the reload.</p>
 */
public final class GripVerifyHarness {

    private static final boolean ENABLED = Boolean.getBoolean("arg_weaponry.grip_verify");
    private static final String WEAPON_ID = "arg_pack:m100_dmr";
    private static final String GRIP_ID = "arg_pack:skeleton_grip";
    /** The weapon connector slot the grip installs into; slot names are lower case (the M100's {@code am_grip}). */
    private static final String GRIP_SLOT = "grip";
    private static final String ARM = "left_hand";

    private static boolean equipped;
    private static WeaponItem item;
    private static WeaponModel model;
    private static int ticks;
    private static int stage;
    private static int stageStart;
    private static double shiftLength = Double.NaN;

    private GripVerifyHarness() {
    }

    /** Called once per client tick, after the weapon timelines advanced. */
    public static void tick(Minecraft minecraft) {
        if (!ENABLED || minecraft == null) {
            return;
        }
        // The harness must never break the run it is measuring: anything it gets wrong is reported and then it stops.
        try {
            step(minecraft);
        } catch (Throwable failure) {
            stage = 6;
            System.out.println("[GRIP-VERIFY] harness stopped: " + failure);
            failure.printStackTrace(System.out);
        }
    }

    private static void step(Minecraft minecraft) {
        LocalPlayer player = minecraft.player;
        if (player == null) {
            return;
        }
        ticks++;
        if (ticks < 40) {
            return;
        }
        if (!equipped) {
            equip(player);
            return;
        }
        VisualWeapon weapon = VisualWeapons.instance().active(InteractionHand.MAIN_HAND);
        if (weapon == null) {
            return;
        }
        int local = ticks - stageStart;
        switch (stage) {
            case 0 -> {
                if (local == 20) {
                    begin(1, "reload");
                    weapon.animator().playReload(item.pack(), item.definition(), "anim.model.reload", 2.99);
                }
            }
            case 1 -> {
                if (local == 70) {
                    // The reload holds its last frame until the server reports its end. A development client may never
                    // receive that report, and a reload that owns the weapon refuses an inspection, so end it here the way a
                    // completion would before asking for the inspection.
                    weapon.animator().finishReload(item.pack(), item.definition());
                    begin(2, "inspect");
                    weapon.animator().playInspect(item.pack(), item.definition(), "anim.model.inspect", 11.72);
                }
            }
            case 2 -> {
                if (local == 80) {
                    begin(3, "screen-open");
                    AttachmentScreenSession.requestInstall(GRIP_SLOT, GRIP_ID);
                }
            }
            case 3 -> {
                if (local == 10) {
                    com.arg_studios.arg_weaponry.attachment.client.animation.AttachmentScreenVisuals.open(item);
                }
                if (local == 50) {
                    begin(4, "screen-close");
                    com.arg_studios.arg_weaponry.attachment.client.animation.AttachmentScreenVisuals.close();
                }
            }
            case 4 -> {
                if (local == 30) {
                    begin(5, "idle-after-screen");
                }
                if (local == 60) {
                    System.out.println("[GRIP-VERIFY] DONE");
                    stage = 6;
                }
            }
            default -> {
                return;
            }
        }
        report(weapon);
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
            System.out.println("[GRIP-VERIFY] the M100 is not registered in this pack");
            equipped = true;
            stage = 6;
            return;
        }
        // The grip is installed on the client's own stack as well as requested from the server: a development client may not
        // hold the weapon server-side, and the renderer reads the live stack, which is exactly the path under test.
        ItemStack stack = new ItemStack(item);
        com.arg_studios.arg_weaponry.attachment.weapon.AttachmentDefaults.seed(stack, item.pack(), item.definition());
        com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree tree =
                com.arg_studios.arg_weaponry.attachment.persistence.AttachmentStorage.tree(stack).with(
                        com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall.of(
                                new com.arg_studios.arg_weaponry.weapon.ResourceId("arg_pack", "skeleton_grip"), GRIP_SLOT));
        com.arg_studios.arg_weaponry.attachment.persistence.AttachmentStorage.setTree(stack, tree);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        model = WeaponModelCache.instance().get(item.pack(), WeaponDisplayCache.instance()
                .get(item.pack(), item.definition()).map(WeaponDisplay::model).orElse(null));
        equipped = true;
        stageStart = ticks;
        System.out.println("[GRIP-VERIFY] equipped " + WEAPON_ID + " model=" + (model != null)
                + " grip installed locally at tick " + ticks);
        AttachmentScreenSession.requestInstall(GRIP_SLOT, GRIP_ID);
    }

    private static void begin(int next, String name) {
        stage = next;
        stageStart = ticks;
        System.out.println("[GRIP-VERIFY] === stage " + name);
    }

    private static void report(VisualWeapon weapon) {
        if ((ticks - stageStart) % 4 != 0) {
            return;
        }
        WeaponPose composed = VisualWeapons.instance().poseFor(InteractionHand.MAIN_HAND, 0.0F);
        WeaponPose authored = weapon.animator().poseFor(item.pack(), item.definition(),
                weapon.ammoAtAdoption(), 0.0F);
        if (composed == null || authored == null || model == null) {
            return;
        }
        SampledBone composedArm = composed.bone(ARM);
        SampledBone authoredArm = authored.bone(ARM);
        if (composedArm == null || authoredArm == null) {
            return;
        }
        Vector3f composedPalm = palm(composed);
        Vector3f authoredPalm = palm(authored);
        double distance = composedPalm == null || authoredPalm == null ? Double.NaN
                : composedPalm.distance(authoredPalm);
        if (Double.isNaN(shiftLength) && stage <= 1 && !Double.isNaN(distance)) {
            shiftLength = distance;
        }
        System.out.println(String.format(Locale.ROOT,
                "[GRIP-VERIFY] s%d t=%d authPos=%s authRot=%s authScale=%s | compPos=%s compRot=%s compScale=%s"
                        + " | palm=%s authPalm=%s |shift|=%.4f shiftErr=%.4f",
                stage, ticks - stageStart, fmt(authoredArm.position()), authoredArm.rotation(),
                fmt(authoredArm.scale()), fmt(composedArm.position()), composedArm.rotation(),
                fmt(composedArm.scale()), v(composedPalm), v(authoredPalm), distance,
                Double.isNaN(shiftLength) ? Double.NaN : distance - shiftLength));
    }

    /** @return where the support palm ends up in weapon model space under a pose, or null when it cannot be computed */
    private static Vector3f palm(WeaponPose pose) {
        if (model == null || model.bone(ARM) == null) {
            return null;
        }
        Matrix4f matrix = new Matrix4f();
        for (ModelBone bone : ConnectorTransform.chain(model, ARM)) {
            if (bone.name().equals(ARM)) {
                break;
            }
            matrix.mul(boneMatrix(bone, pose.bone(bone.name())));
        }
        matrix.mul(boneMatrix(model.bone(ARM), pose.bone(ARM)));
        Vector3f local = GripPoseGeometry.palmPoint(model.bone(ARM));
        return local == null ? null : matrix.transformPosition(new Vector3f(local));
    }

    private static Matrix4f boneMatrix(ModelBone bone, SampledBone sampled) {
        Vec3 position = sampled == null ? null : sampled.position();
        Vec3 rotation = sampled == null ? null : sampled.rotation();
        Vec3 scale = sampled == null ? null : sampled.scale();
        Matrix4f matrix = new Matrix4f();
        for (BoneTransformPolicy.Step step : BoneTransformPolicy.steps(bone, position, rotation, scale)) {
            Vec3 value = step.value();
            switch (step.kind()) {
                case TRANSLATE -> matrix.translate(value.x(), value.y(), value.z());
                case ROTATE_Z -> matrix.rotateZ((float) Math.toRadians(value.z()));
                case ROTATE_Y -> matrix.rotateY((float) Math.toRadians(value.y()));
                case ROTATE_X -> matrix.rotateX((float) Math.toRadians(value.x()));
                case SCALE -> matrix.scale(value.x(), value.y(), value.z());
            }
        }
        return matrix;
    }

    private static String fmt(Vec3 value) {
        return value == null ? "null" : String.format(Locale.ROOT, "(%.3f, %.3f, %.3f)", value.x(), value.y(),
                value.z());
    }

    private static String v(Vector3f value) {
        return value == null ? "null" : String.format(Locale.ROOT, "(%.3f, %.3f, %.3f)", value.x, value.y, value.z);
    }
}
