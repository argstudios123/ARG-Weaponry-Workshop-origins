package com.arg_studios.arg_weaponry.mixin.client;

import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Reaches {@code RenderType.create}, which this Minecraft version keeps package-private.
 *
 * <p>A render type is just a pipeline plus its texture bindings, and the scope lens needs two states vanilla has no type
 * for (colour-write-off depth pass, and a depth-less translucent pass - the same two states Point Blank builds for its
 * {@code SEE_THROUGH_MASK} and {@code SEE_THROUGH_OVERLAY} types). Point Blank reaches the factory through a NeoForge
 * access transformer; an invoker works on both loaders and keeps the widening in code, where the compiler checks it.</p>
 */
@Mixin(RenderType.class)
public interface RenderTypeAccessor {

    /**
     * @param name  a diagnostic name for the type
     * @param state the pipeline and its bindings
     * @return the created render type
     */
    @Invoker("create")
    static RenderType argWeaponry$create(String name, RenderSetup state) {
        throw new AssertionError("Mixin invoker was not applied");
    }
}
