package com.arg_studios.arg_weaponry.attachment.modifier;

import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.definition.feature.AttachmentFeature;
import com.arg_studios.arg_weaponry.attachment.definition.feature.WeaponModifierFeature;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.persistence.AttachmentStorage;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRepository;
import net.minecraft.world.item.ItemStack;

import java.util.EnumMap;
import java.util.Map;

/**
 * The <em>effective</em> modifiers of one weapon: every {@code weapon_modifiers} feature of every fitted attachment, folded
 * multiplicatively.
 *
 * <p>Two grips that each cut recoil by ten percent leave {@code 0.81}, which is what a player expects from "a bit less recoil
 * twice"; a missing key is {@code 1.0}, so an attachment that only touches spread never scales damage. A weapon with nothing
 * fitted reads {@link #NONE} and every consumer multiplies by one, so removing an attachment takes effect on the next shot
 * with no state to invalidate.</p>
 *
 * <p>Nothing is cached: the installation is a component write, so the next read already sees the new tree. The
 * {@link AttachmentTree} overloads hold no Minecraft type and are asserted headlessly.</p>
 */
public record WeaponModifiers(Map<ModifierKey, Double> values) {

    /** The modifiers of a weapon with nothing fitted: every statistic is {@code 1.0}. */
    public static final WeaponModifiers NONE = new WeaponModifiers(Map.of());

    public WeaponModifiers {
        values = values == null ? Map.of() : Map.copyOf(values);
    }

    /**
     * @param tree     the installed tree, may be {@code null}
     * @param registry the attachment registry, may be {@code null}
     * @return the folded modifiers of that configuration
     */
    public static WeaponModifiers of(AttachmentTree tree, AttachmentRegistry registry) {
        if (tree == null || tree.isEmpty() || registry == null) {
            return NONE;
        }
        Map<ModifierKey, Double> folded = new EnumMap<>(ModifierKey.class);
        for (AttachmentInstall install : tree.installs()) {
            AttachmentDefinition definition = registry.find(install.attachmentId()).orElse(null);
            if (definition == null) {
                // An id from a pack that is no longer installed contributes nothing, exactly as it renders nothing.
                continue;
            }
            for (AttachmentFeature feature : definition.features()) {
                if (!(feature instanceof WeaponModifierFeature modifiers)) {
                    continue;
                }
                for (Map.Entry<ModifierKey, Double> entry : modifiers.modifiers().entrySet()) {
                    folded.merge(entry.getKey(), entry.getValue(), (left, right) -> left * right);
                }
            }
        }
        return folded.isEmpty() ? NONE : new WeaponModifiers(folded);
    }

    /**
     * @param stack the weapon stack, may be {@code null}
     * @return the folded modifiers of the attachments stored on that stack
     */
    public static WeaponModifiers of(ItemStack stack) {
        return of(AttachmentStorage.tree(stack), AttachmentRepository.registry());
    }

    /**
     * @param feature one fitted feature, may be {@code null}
     * @return these modifiers with that feature applied once, which is how the fold is built and asserted
     */
    public WeaponModifiers with(WeaponModifierFeature feature) {
        if (feature == null || feature.modifiers().isEmpty()) {
            return this;
        }
        Map<ModifierKey, Double> folded = new EnumMap<>(ModifierKey.class);
        folded.putAll(values);
        for (Map.Entry<ModifierKey, Double> entry : feature.modifiers().entrySet()) {
            folded.merge(entry.getKey(), entry.getValue(), (left, right) -> left * right);
        }
        return new WeaponModifiers(folded);
    }

    /**
     * @param key a statistic
     * @return its effective multiplier, {@code 1.0} when nothing modifies it
     */
    public double value(ModifierKey key) {
        return key == null ? ModifierKey.DEFAULT : values.getOrDefault(key, ModifierKey.DEFAULT);
    }

    /** @return the multiplier of the damage of one shot. */
    public double damage() {
        return value(ModifierKey.DAMAGE);
    }

    /** @return the multiplier of the vertical recoil. */
    public double recoil() {
        return value(ModifierKey.RECOIL);
    }

    /** @return the multiplier of the horizontal recoil. */
    public double horizontalRecoil() {
        return value(ModifierKey.HORIZONTAL_RECOIL);
    }

    /** @return the multiplier of the spread. */
    public double spread() {
        return value(ModifierKey.SPREAD);
    }

    /** @return the multiplier of the range. */
    public double rangeCapped() {
        return value(ModifierKey.RANGE);
    }

    /** @return the multiplier of the speed at which the weapon reaches full aim. */
    public double aimSpeed() {
        return value(ModifierKey.AIM_SPEED);
    }
}
